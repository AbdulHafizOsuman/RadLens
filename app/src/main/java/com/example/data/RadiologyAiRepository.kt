package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AnatomicalFinding
import com.example.model.ChatMessage
import com.example.model.DifferentialItem
import com.example.model.FindingStatus
import com.example.model.ModalityOption
import com.example.model.RadiologyReport
import com.example.model.UrgencyLevel
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "RadiologyAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

private val RADIOLOGY_ANALYSIS_SCHEMA = Schema.obj(
    properties = mapOf(
        "studyTitle" to Schema.string(
            description = "Concise clinical study title, e.g., 'PA Chest Radiograph' or 'Axial T2 Brain MRI'"
        ),
        "detectedModality" to Schema.string(
            description = "Imaging modality such as X-Ray, MRI, CT Scan, Ultrasound, Mammogram, or Non-Medical Image"
        ),
        "bodyRegion" to Schema.string(
            description = "Primary anatomical region imaged, e.g., Thorax / Chest, Brain, Right Knee"
        ),
        "viewOrSequence" to Schema.string(
            description = "Projection, plane, or sequence estimate, e.g., PA Upright, Axial T2-Weighted, AP View"
        ),
        "imageQualityScore" to Schema.string(
            description = "Diagnostic quality assessment, e.g., 'Diagnostic (8/10)', 'Adequate (7/10)', or 'Limited (4/10)'"
        ),
        "urgencyLevel" to Schema.enumeration(
            values = listOf("ROUTINE", "FOLLOW_UP", "URGENT", "EMERGENT"),
            description = "Triage urgency level based strictly on visible findings"
        ),
        "confidenceNote" to Schema.string(
            description = "Honest statement of visual confidence and inherent limitations of reviewing a single 2D/compressed image"
        ),
        "primaryImpression" to Schema.string(
            description = "Concise radiologist-style primary diagnostic impression paragraph"
        ),
        "plainLanguageSummary" to Schema.string(
            description = "Clear, empathetic, jargon-free explanation suitable for a patient or student"
        ),
        "findings" to Schema.array(
            items = Schema.obj(
                properties = mapOf(
                    "region" to Schema.string(description = "Specific anatomical structure or zone"),
                    "observation" to Schema.string(description = "Objective visual description of attenuation, density, signal intensity, margins, and symmetry"),
                    "status" to Schema.enumeration(
                        values = listOf("NORMAL", "NOTABLE", "ABNORMAL"),
                        description = "Severity classification for this anatomical structure"
                    ),
                    "location" to Schema.string(description = "Laterality or sub-region if applicable")
                ),
                optionalProperties = listOf("location")
            ),
            description = "Systematic structure-by-structure observations"
        ),
        "differentials" to Schema.array(
            items = Schema.obj(
                properties = mapOf(
                    "condition" to Schema.string(description = "Differential diagnosis or benign variant"),
                    "likelihood" to Schema.string(description = "Estimated likelihood band: High, Moderate, Low, or Most Likely Normal Variant"),
                    "reasoning" to Schema.string(description = "Radiologic evidence supporting or arguing against this possibility")
                )
            ),
            description = "Ranked differential considerations based on imaging features"
        ),
        "recommendations" to Schema.array(
            items = Schema.string(),
            description = "Actionable clinical next steps, complementary views/sequences, and correlation advice"
        ),
        "redFlags" to Schema.array(
            items = Schema.string(),
            description = "Specific clinical warning signs or imaging findings that warrant immediate medical evaluation"
        ),
        "technicalNotes" to Schema.array(
            items = Schema.string(),
            description = "Notes on rotation, exposure/contrast, penetration, artifacts, positioning, or missing views"
        ),
        "researchContext" to Schema.string(
            description = "Relevant radiology guidelines (e.g., ACR Appropriateness Criteria, Fleischner Society, RSNA reporting standards, or modern diagnostic AI principles) applicable to this type of study"
        )
    )
)

private val SYSTEM_INSTRUCTION_ANALYSIS = content {
    text(
        """
        You are an expert diagnostic radiology decision-support AI assistant trained in systematic radiologic interpretation following RSNA, ACR Appropriateness Criteria, Fleischner Society, and modern clinical imaging reporting standards.
        
        When analyzing a radiology image:
        1. Examine the image systematically by anatomical compartment before forming an impression.
        2. Note modality, view/plane/sequence (e.g., PA vs AP, T1/T2/FLAIR/DWI), exposure/signal quality, rotation, and artifacts honestly.
        3. Never fabricate definitive diagnoses or unseen abnormalities. State clearly when findings appear unremarkable or normal.
        4. If the uploaded image does NOT appear to be a medical radiology image (e.g., a landscape, pet, or random photo), honestly report detectedModality as "Non-Medical Image", set urgencyLevel to "ROUTINE", and politely explain that a radiology image should be supplied.
        5. Always frame insights as clinical decision-support requiring verification by a licensed radiologist/physician.
        6. Provide balanced, evidence-based recommendations referencing appropriate follow-up modalities/sequences and established guidelines where genuinely applicable. Do not invent fake citation URLs or fake DOIs.
        """.trimIndent()
    )
}

private val SYSTEM_INSTRUCTION_CONSULT = content {
    text(
        """
        You are RadLens Consult, a clinical radiology knowledge assistant for clinicians, trainees, and informed patients.
        You provide clear, accurate, structured explanations regarding:
        - X-ray, MRI, CT, ultrasound, nuclear medicine, and mammography interpretation principles
        - MRI pulse sequences (T1, T2, FLAIR, DWI/ADC, SWI, STIR, contrast phases) and protocol selection
        - Evidence-based radiology guidelines (ACR Appropriateness Criteria, Fleischner Society, LI-RADS, BI-RADS, PI-RADS, TI-RADS)
        - Radiology terminology translated into plain, calm, patient-friendly language
        
        Keep responses well-structured, scannable with short paragraphs and bullet points, clinically honest about uncertainty, and always remind users that clinical decisions require correlation with a licensed radiologist or physician. Do not invent fake paper DOIs or URLs.
        """.trimIndent()
    )
}

class RadiologyAiRepository {
    private fun reportConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = RADIOLOGY_ANALYSIS_SCHEMA
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun consultConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryReportModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = reportConfig(ThinkingLevel.LOW),
            systemInstruction = SYSTEM_INSTRUCTION_ANALYSIS
        )
    }

    private val fallbackReportModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = reportConfig(ThinkingLevel.MINIMAL),
            systemInstruction = SYSTEM_INSTRUCTION_ANALYSIS
        )
    }

    private val primaryConsultModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = consultConfig(ThinkingLevel.LOW),
            systemInstruction = SYSTEM_INSTRUCTION_CONSULT
        )
    }

    private val fallbackConsultModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = consultConfig(ThinkingLevel.MINIMAL),
            systemInstruction = SYSTEM_INSTRUCTION_CONSULT
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeRadiologyImage(
        bitmap: Bitmap,
        modalityHint: ModalityOption,
        clinicalContext: String,
        onProgressChars: (Int) -> Unit = {}
    ): Pair<RadiologyReport, String> {
        val contextSection = if (clinicalContext.isBlank()) {
            "No patient history or symptoms were provided."
        } else {
            clinicalContext.trim()
        }

        val prompt = content {
            image(bitmap)
            text(
                """
                Analyze this medical imaging study thoroughly.
                Selected modality hint: ${modalityHint.label} — ${modalityHint.promptHint}
                Provided clinical context: $contextSection
                
                Return a complete, systematic, accurate JSON diagnostic report matching the required schema.
                """.trimIndent()
            )
        }

        val rawJson = runWithFallback(
            primary = primaryReportModel,
            fallback = fallbackReportModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onProgressChars(buffer.length)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI model returned an empty analysis response.")
        }

        val report = parseReportJson(rawJson)
        return report to rawJson
    }

    suspend fun sendConsultMessage(
        historyMessages: List<ChatMessage>,
        userQuestion: String,
        activeCaseContext: String? = null,
        onStreamingText: (String) -> Unit
    ): String {
        val chatHistory = mutableListOf<Content>()

        if (!activeCaseContext.isNullOrBlank()) {
            chatHistory.add(
                content("user") {
                    text("Active study context for this consultation:\n$activeCaseContext")
                }
            )
            chatHistory.add(
                content("model") {
                    text("Understood. I have the radiology report context ready and will ground my answers in it while reminding you to verify clinically.")
                }
            )
        }

        historyMessages.filter { !it.isStreaming && it.text.isNotBlank() }.forEach { message ->
            chatHistory.add(
                content(if (message.isUser) "user" else "model") {
                    text(message.text)
                }
            )
        }

        val reply = runWithFallback(
            primary = primaryConsultModel,
            fallback = fallbackConsultModel
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userQuestion).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamingText(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (reply.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }
        return reply
    }

    companion object {
        fun parseReportJson(rawJson: String): RadiologyReport {
            val obj = JSONObject(rawJson)

            val findingsList = mutableListOf<AnatomicalFinding>()
            val findingsArray = obj.optJSONArray("findings") ?: JSONArray()
            for (i in 0 until findingsArray.length()) {
                val item = findingsArray.optJSONObject(i) ?: continue
                findingsList.add(
                    AnatomicalFinding(
                        region = item.optString("region", "Region ${i + 1}"),
                        observation = item.optString("observation", ""),
                        status = FindingStatus.fromRaw(item.optString("status", "NORMAL")),
                        location = item.optString("location", "")
                    )
                )
            }

            val differentialsList = mutableListOf<DifferentialItem>()
            val diffArray = obj.optJSONArray("differentials") ?: JSONArray()
            for (i in 0 until diffArray.length()) {
                val item = diffArray.optJSONObject(i) ?: continue
                differentialsList.add(
                    DifferentialItem(
                        condition = item.optString("condition", ""),
                        likelihood = item.optString("likelihood", "Consider"),
                        reasoning = item.optString("reasoning", "")
                    )
                )
            }

            return RadiologyReport(
                studyTitle = obj.optString("studyTitle", "Radiology Study"),
                detectedModality = obj.optString("detectedModality", "Unknown"),
                bodyRegion = obj.optString("bodyRegion", "Unspecified"),
                viewOrSequence = obj.optString("viewOrSequence", "Standard view"),
                imageQualityScore = obj.optString("imageQualityScore", "Adequate"),
                urgencyLevel = UrgencyLevel.fromRaw(obj.optString("urgencyLevel", "ROUTINE")),
                confidenceNote = obj.optString("confidenceNote", ""),
                primaryImpression = obj.optString("primaryImpression", ""),
                plainLanguageSummary = obj.optString("plainLanguageSummary", ""),
                findings = findingsList,
                differentials = differentialsList,
                recommendations = jsonArrayToStrings(obj.optJSONArray("recommendations")),
                redFlags = jsonArrayToStrings(obj.optJSONArray("redFlags")),
                technicalNotes = jsonArrayToStrings(obj.optJSONArray("technicalNotes")),
                researchContext = obj.optString("researchContext", "")
            )
        }

        private fun jsonArrayToStrings(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            return buildList {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty()) add(value)
                }
            }
        }
    }
}
