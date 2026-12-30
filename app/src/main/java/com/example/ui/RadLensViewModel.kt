package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ImageStorageHelper
import com.example.data.RadLensDatabase
import com.example.data.RadLensRepository
import com.example.data.RadiologyAiRepository
import com.example.model.ChatMessage
import com.example.model.ModalityOption
import com.example.model.RadiologyReport
import com.example.model.SampleStudy
import com.example.model.SavedCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "RadLensViewModel"

sealed interface AnalysisUiState {
    data object Idle : AnalysisUiState
    data class Analyzing(
        val phaseLabel: String,
        val streamedChars: Int = 0
    ) : AnalysisUiState
    data class Success(val savedCase: SavedCase) : AnalysisUiState
    data class Error(val message: String) : AnalysisUiState
}

class RadLensViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: RadLensRepository

    init {
        val db = RadLensDatabase.getInstance(application)
        val storage = ImageStorageHelper(application)
        val ai = RadiologyAiRepository()
        repository = RadLensRepository(db.radiologyCaseDao(), storage, ai)
    }

    private val _darkTheme = MutableStateFlow(true)
    val darkTheme: StateFlow<Boolean> = _darkTheme.asStateFlow()

    private val _selectedModality = MutableStateFlow(ModalityOption.AUTO)
    val selectedModality: StateFlow<ModalityOption> = _selectedModality.asStateFlow()

    private val _clinicalContext = MutableStateFlow("")
    val clinicalContext: StateFlow<String> = _clinicalContext.asStateFlow()

    private val _pendingImagePath = MutableStateFlow<String?>(null)
    val pendingImagePath: StateFlow<String?> = _pendingImagePath.asStateFlow()

    private val _pendingBitmap = MutableStateFlow<Bitmap?>(null)
    val pendingBitmap: StateFlow<Bitmap?> = _pendingBitmap.asStateFlow()

    private val _pendingLabel = MutableStateFlow<String?>(null)
    val pendingLabel: StateFlow<String?> = _pendingLabel.asStateFlow()

    private val _viewerImagePath = MutableStateFlow<String?>(null)
    val viewerImagePath: StateFlow<String?> = _viewerImagePath.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _activeCase = MutableStateFlow<SavedCase?>(null)
    val activeCase: StateFlow<SavedCase?> = _activeCase.asStateFlow()

    private val _studyQaMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val studyQaMessages: StateFlow<List<ChatMessage>> = _studyQaMessages.asStateFlow()

    private val _studyQaBusy = MutableStateFlow(false)
    val studyQaBusy: StateFlow<Boolean> = _studyQaBusy.asStateFlow()

    private val _studyQaError = MutableStateFlow<String?>(null)
    val studyQaError: StateFlow<String?> = _studyQaError.asStateFlow()

    private val _consultMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val consultMessages: StateFlow<List<ChatMessage>> = _consultMessages.asStateFlow()

    private val _consultBusy = MutableStateFlow(false)
    val consultBusy: StateFlow<Boolean> = _consultBusy.asStateFlow()

    private val _consultError = MutableStateFlow<String?>(null)
    val consultError: StateFlow<String?> = _consultError.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val savedCases: StateFlow<List<SavedCase>> = repository.savedCases
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private var activeAnalysisJob: Job? = null
    private var activeContextForRetry: String = ""
    private var activeModalityForRetry: ModalityOption = ModalityOption.AUTO

    fun toggleTheme() {
        _darkTheme.value = !_darkTheme.value
    }

    fun selectModality(modality: ModalityOption) {
        _selectedModality.value = modality
    }

    fun updateClinicalContext(text: String) {
        _clinicalContext.value = text
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun createCameraCaptureUri(): Uri = repository.imageStorage.createCameraCaptureUri()

    fun onImageSelected(uri: Uri) {
        viewModelScope.launch {
            try {
                val (bitmap, path) = repository.imageStorage.loadAndPersistFromUri(uri)
                _pendingBitmap.value = bitmap
                _pendingImagePath.value = path
                _pendingLabel.value = "Imported Study"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read selected image URI", e)
                _snackbarMessage.value = e.localizedMessage ?: "Could not load the selected image."
            }
        }
    }

    fun clearPendingImage() {
        _pendingBitmap.value = null
        _pendingImagePath.value = null
        _pendingLabel.value = null
    }

    fun runAnalysisForPending(onNavigateToViewer: () -> Unit) {
        val bitmap = _pendingBitmap.value
        val imagePath = _pendingImagePath.value
        if (bitmap == null || imagePath == null) {
            _snackbarMessage.value = "Select or capture a radiology image first."
            return
        }
        val modality = _selectedModality.value
        val contextText = _clinicalContext.value
        onNavigateToViewer()
        executeAnalysis(bitmap, imagePath, modality, contextText)
    }

    fun analyzeSampleStudy(sample: SampleStudy, onNavigateToViewer: () -> Unit) {
        val contextApp = getApplication<Application>()
        val title = contextApp.getString(sample.titleRes)
        _selectedModality.value = sample.modality
        _pendingLabel.value = title
        onNavigateToViewer()
        activeAnalysisJob?.cancel()
        activeAnalysisJob = viewModelScope.launch {
            _activeCase.value = null
            _studyQaMessages.value = emptyList()
            _studyQaError.value = null
            _analysisState.value = AnalysisUiState.Analyzing("Loading reference study…", 0)
            try {
                val (bitmap, path) = repository.imageStorage.loadAndPersistFromDrawable(
                    sample.drawableRes,
                    sample.id
                )
                _pendingBitmap.value = bitmap
                _pendingImagePath.value = path
                _viewerImagePath.value = path
                runAiAnalysisInternal(bitmap, path, sample.modality, sample.defaultContext)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to analyze sample study", e)
                _analysisState.value = AnalysisUiState.Error(
                    e.localizedMessage ?: "Could not analyze sample study."
                )
            }
        }
    }

    fun retryLastAnalysis() {
        val bitmap = _pendingBitmap.value
        val path = _viewerImagePath.value ?: _pendingImagePath.value
        if (bitmap != null && path != null) {
            executeAnalysis(bitmap, path, activeModalityForRetry, activeContextForRetry)
        } else if (path != null) {
            viewModelScope.launch {
                val loaded = repository.imageStorage.loadBitmapFromPath(path)
                if (loaded != null) {
                    executeAnalysis(loaded, path, activeModalityForRetry, activeContextForRetry)
                } else {
                    _analysisState.value = AnalysisUiState.Error("Image file is no longer available on this device.")
                }
            }
        }
    }

    fun reanalyzeActiveCase() {
        val current = _activeCase.value ?: return
        viewModelScope.launch {
            val loaded = repository.imageStorage.loadBitmapFromPath(current.imagePath)
            if (loaded != null) {
                val modality = ModalityOption.entries.firstOrNull {
                    current.modality.contains(it.label, ignoreCase = true)
                } ?: ModalityOption.AUTO
                executeAnalysis(loaded, current.imagePath, modality, current.clinicalContext)
            } else {
                _snackbarMessage.value = "Original scan image could not be loaded for re-analysis."
            }
        }
    }

    private fun executeAnalysis(
        bitmap: Bitmap,
        imagePath: String,
        modality: ModalityOption,
        contextText: String
    ) {
        activeAnalysisJob?.cancel()
        _activeCase.value = null
        _viewerImagePath.value = imagePath
        _studyQaMessages.value = emptyList()
        _studyQaError.value = null
        activeAnalysisJob = viewModelScope.launch {
            runAiAnalysisInternal(bitmap, imagePath, modality, contextText)
        }
    }

    private suspend fun runAiAnalysisInternal(
        bitmap: Bitmap,
        imagePath: String,
        modality: ModalityOption,
        contextText: String
    ) {
        activeContextForRetry = contextText
        activeModalityForRetry = modality
        _analysisState.value = AnalysisUiState.Analyzing("Assessing scan modality & image quality…", 0)
        try {
            val (report, rawJson) = repository.aiRepository.analyzeRadiologyImage(
                bitmap = bitmap,
                modalityHint = modality,
                clinicalContext = contextText,
                onProgressChars = { count ->
                    val phase = when {
                        count < 250 -> "Evaluating anatomical landmarks…"
                        count < 700 -> "Synthesizing density & signal findings…"
                        count < 1300 -> "Ranking differential considerations…"
                        else -> "Finalizing clinical recommendations…"
                    }
                    _analysisState.value = AnalysisUiState.Analyzing(phase, count)
                }
            )
            val saved = repository.saveAnalyzedCase(
                report = report,
                reportJson = rawJson,
                imagePath = imagePath,
                clinicalContext = contextText
            )
            _activeCase.value = saved
            _analysisState.value = AnalysisUiState.Success(saved)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Radiology analysis timed out", e)
            _analysisState.value = AnalysisUiState.Error(
                "Analysis timed out after trying primary and fallback models. Please check your connection and retry."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Radiology analysis failed", e)
            _analysisState.value = AnalysisUiState.Error(
                e.localizedMessage ?: "Failed to analyze radiology image."
            )
        }
    }

    fun openSavedCase(caseId: Long, onNavigateToViewer: () -> Unit) {
        viewModelScope.launch {
            val item = repository.getCaseById(caseId)
            if (item != null) {
                activeAnalysisJob?.cancel()
                _activeCase.value = item
                _viewerImagePath.value = item.imagePath
                _analysisState.value = AnalysisUiState.Success(item)
                _studyQaMessages.value = emptyList()
                _studyQaError.value = null
                onNavigateToViewer()
            } else {
                _snackbarMessage.value = "Case could not be found."
            }
        }
    }

    fun deleteCase(caseItem: SavedCase, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteCase(caseItem)
            if (_activeCase.value?.id == caseItem.id) {
                _activeCase.value = null
                _analysisState.value = AnalysisUiState.Idle
            }
            _snackbarMessage.value = "Case removed from device library."
            onDeleted()
        }
    }

    fun askAboutActiveStudy(question: String) {
        val trimmed = question.trim()
        val currentCase = _activeCase.value ?: return
        if (trimmed.isEmpty() || _studyQaBusy.value) return

        val historySnapshot = _studyQaMessages.value
        val userMsg = ChatMessage(UUID.randomUUID().toString(), isUser = true, text = trimmed)
        val assistantId = UUID.randomUUID().toString()
        val placeholderMsg = ChatMessage(assistantId, isUser = false, text = "", isStreaming = true)

        _studyQaError.value = null
        _studyQaBusy.value = true
        _studyQaMessages.value = historySnapshot + userMsg + placeholderMsg

        viewModelScope.launch {
            try {
                val contextSummary = buildReportContextForChat(currentCase.report, currentCase.clinicalContext)
                val finalReply = repository.aiRepository.sendConsultMessage(
                    historyMessages = historySnapshot,
                    userQuestion = trimmed,
                    activeCaseContext = contextSummary,
                    onStreamingText = { partial ->
                        _studyQaMessages.value = _studyQaMessages.value.map { msg ->
                            if (msg.id == assistantId) msg.copy(text = partial, isStreaming = true) else msg
                        }
                    }
                )
                _studyQaMessages.value = _studyQaMessages.value.map { msg ->
                    if (msg.id == assistantId) msg.copy(text = finalReply, isStreaming = false) else msg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Study Q&A timed out", e)
                _studyQaMessages.value = _studyQaMessages.value.filterNot { it.id == assistantId }
                _studyQaError.value = "Response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Study Q&A failed", e)
                _studyQaMessages.value = _studyQaMessages.value.filterNot { it.id == assistantId }
                _studyQaError.value = e.localizedMessage ?: "Failed to answer question."
            } finally {
                _studyQaBusy.value = false
            }
        }
    }

    fun sendConsultQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _consultBusy.value) return

        val historySnapshot = _consultMessages.value
        val userMsg = ChatMessage(UUID.randomUUID().toString(), isUser = true, text = trimmed)
        val assistantId = UUID.randomUUID().toString()
        val placeholderMsg = ChatMessage(assistantId, isUser = false, text = "", isStreaming = true)

        _consultError.value = null
        _consultBusy.value = true
        _consultMessages.value = historySnapshot + userMsg + placeholderMsg

        viewModelScope.launch {
            try {
                val finalReply = repository.aiRepository.sendConsultMessage(
                    historyMessages = historySnapshot,
                    userQuestion = trimmed,
                    activeCaseContext = null,
                    onStreamingText = { partial ->
                        _consultMessages.value = _consultMessages.value.map { msg ->
                            if (msg.id == assistantId) msg.copy(text = partial, isStreaming = true) else msg
                        }
                    }
                )
                _consultMessages.value = _consultMessages.value.map { msg ->
                    if (msg.id == assistantId) msg.copy(text = finalReply, isStreaming = false) else msg
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Consult chat timed out", e)
                _consultMessages.value = _consultMessages.value.filterNot { it.id == assistantId }
                _consultError.value = "Response timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Consult chat failed", e)
                _consultMessages.value = _consultMessages.value.filterNot { it.id == assistantId }
                _consultError.value = e.localizedMessage ?: "Failed to reach radiology assistant."
            } finally {
                _consultBusy.value = false
            }
        }
    }

    fun clearConsultChat() {
        _consultMessages.value = emptyList()
        _consultError.value = null
    }

    fun buildFormattedShareReport(savedCase: SavedCase): String {
        val r = savedCase.report
        return buildString {
            appendLine("RADLENS — AI RADIOLOGY DECISION-SUPPORT SUMMARY")
            appendLine("Study: ${r.studyTitle}")
            appendLine("Modality: ${r.detectedModality} | Region: ${r.bodyRegion}")
            appendLine("View/Sequence: ${r.viewOrSequence} | Quality: ${r.imageQualityScore}")
            appendLine("Triage Level: ${r.urgencyLevel.displayName}")
            appendLine()
            appendLine("PRIMARY IMPRESSION:")
            appendLine(r.primaryImpression)
            appendLine()
            appendLine("PLAIN-LANGUAGE SUMMARY:")
            appendLine(r.plainLanguageSummary)
            if (r.findings.isNotEmpty()) {
                appendLine()
                appendLine("SYSTEMATIC FINDINGS:")
                r.findings.forEach { f ->
                    val loc = if (f.location.isNotBlank()) " (${f.location})" else ""
                    appendLine("- [${f.status.displayName}] ${f.region}$loc: ${f.observation}")
                }
            }
            if (r.differentials.isNotEmpty()) {
                appendLine()
                appendLine("DIFFERENTIAL CONSIDERATIONS:")
                r.differentials.forEach { d ->
                    appendLine("- ${d.condition} (${d.likelihood}): ${d.reasoning}")
                }
            }
            if (r.recommendations.isNotEmpty()) {
                appendLine()
                appendLine("RECOMMENDED NEXT STEPS:")
                r.recommendations.forEach { rec -> appendLine("- $rec") }
            }
            if (r.redFlags.isNotEmpty()) {
                appendLine()
                appendLine("URGENT RED FLAGS:")
                r.redFlags.forEach { flag -> appendLine("! $flag") }
            }
            if (r.researchContext.isNotBlank()) {
                appendLine()
                appendLine("GUIDELINES & LITERATURE CONTEXT:")
                appendLine(r.researchContext)
            }
            appendLine()
            appendLine("Disclaimer: Decision-support summary generated by AI. Must be verified by a licensed radiologist or physician.")
        }
    }

    private fun buildReportContextForChat(report: RadiologyReport, clinicalContext: String): String {
        return buildString {
            appendLine("Study: ${report.studyTitle} (${report.detectedModality}, ${report.bodyRegion}, ${report.viewOrSequence})")
            appendLine("Quality: ${report.imageQualityScore} | Triage: ${report.urgencyLevel.displayName}")
            if (clinicalContext.isNotBlank()) appendLine("Provided Clinical Context: $clinicalContext")
            appendLine("Primary Impression: ${report.primaryImpression}")
            appendLine("Findings:")
            report.findings.forEach { f -> appendLine("- ${f.region} [${f.status.displayName}]: ${f.observation}") }
            appendLine("Differentials: ${report.differentials.joinToString("; ") { "${it.condition} (${it.likelihood})" }}")
            appendLine("Recommendations: ${report.recommendations.joinToString("; ")}")
            if (report.researchContext.isNotBlank()) appendLine("Guidelines: ${report.researchContext}")
        }
    }
}
