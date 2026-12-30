package com.example.model

import androidx.annotation.DrawableRes
import com.example.R

enum class ModalityOption(val label: String, val promptHint: String) {
    AUTO("Auto-Detect", "Auto-detect the exact imaging modality and anatomical region."),
    XRAY("X-Ray", "Plain radiograph (X-ray). Assess projection, osseous structures, soft tissue, air/fluid densities, and alignment."),
    MRI("MRI", "Magnetic resonance imaging (MRI). Identify likely weighting (T1/T2/FLAIR/DWI/STIR), plane, signal intensity abnormalities, and anatomy."),
    CT("CT Scan", "Computed tomography (CT). Assess windowing (bone/soft tissue/lung/brain), attenuation differences, midline/symmetry, and acute pathology."),
    ULTRASOUND("Ultrasound", "Diagnostic ultrasonography. Assess echogenicity, acoustic shadowing/enhancement, boundaries, and vascularity cues if Doppler is shown.")
}

enum class UrgencyLevel(val displayName: String) {
    ROUTINE("Routine"),
    FOLLOW_UP("Follow-Up"),
    URGENT("Urgent"),
    EMERGENT("Emergent");

    companion object {
        fun fromRaw(raw: String): UrgencyLevel = when (raw.trim().lowercase()) {
            "emergent", "critical", "stat", "emergency" -> EMERGENT
            "urgent", "high" -> URGENT
            "follow_up", "follow-up", "followup", "moderate", "non-urgent" -> FOLLOW_UP
            else -> ROUTINE
        }
    }
}

enum class FindingStatus(val displayName: String) {
    NORMAL("Normal"),
    NOTABLE("Notable"),
    ABNORMAL("Abnormal");

    companion object {
        fun fromRaw(raw: String): FindingStatus = when (raw.trim().lowercase()) {
            "abnormal", "critical", "positive" -> ABNORMAL
            "notable", "equivocal", "indeterminate", "borderline" -> NOTABLE
            else -> NORMAL
        }
    }
}

data class SampleStudy(
    val id: String,
    @DrawableRes val drawableRes: Int,
    val titleRes: Int,
    val subtitleRes: Int,
    val modality: ModalityOption,
    val defaultContext: String
)

val ReferenceSampleStudies = listOf(
    SampleStudy(
        id = "sample_chest_xray",
        drawableRes = R.drawable.img_sample_chest_xray,
        titleRes = R.string.sample_chest_title,
        subtitleRes = R.string.sample_chest_subtitle,
        modality = ModalityOption.XRAY,
        defaultContext = "Reference educational PA chest radiograph. Perform complete systematic thoracic interpretation (ABCDEFGH/airway, breathing, cardiac, diaphragm, effusion, fields, bones)."
    ),
    SampleStudy(
        id = "sample_brain_mri",
        drawableRes = R.drawable.img_sample_brain_mri,
        titleRes = R.string.sample_brain_title,
        subtitleRes = R.string.sample_brain_subtitle,
        modality = ModalityOption.MRI,
        defaultContext = "Reference educational axial T2-weighted brain MRI slice. Evaluate ventricles, midline shift, cortex, deep gray matter, white matter signal, and extra-axial spaces."
    ),
    SampleStudy(
        id = "sample_knee_xray",
        drawableRes = R.drawable.img_sample_knee_xray,
        titleRes = R.string.sample_knee_title,
        subtitleRes = R.string.sample_knee_subtitle,
        modality = ModalityOption.XRAY,
        defaultContext = "Reference educational AP knee radiograph. Evaluate osseous integrity, joint space symmetry, patellar alignment, tibial spine, and surrounding soft tissues."
    )
)

data class AnatomicalFinding(
    val region: String,
    val observation: String,
    val status: FindingStatus,
    val location: String = ""
)

data class DifferentialItem(
    val condition: String,
    val likelihood: String,
    val reasoning: String
)

data class RadiologyReport(
    val studyTitle: String,
    val detectedModality: String,
    val bodyRegion: String,
    val viewOrSequence: String,
    val imageQualityScore: String,
    val urgencyLevel: UrgencyLevel,
    val confidenceNote: String,
    val primaryImpression: String,
    val plainLanguageSummary: String,
    val findings: List<AnatomicalFinding>,
    val differentials: List<DifferentialItem>,
    val recommendations: List<String>,
    val redFlags: List<String>,
    val technicalNotes: List<String>,
    val researchContext: String
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

data class SavedCase(
    val id: Long,
    val title: String,
    val modality: String,
    val bodyRegion: String,
    val urgencyLevel: UrgencyLevel,
    val primaryImpression: String,
    val imagePath: String,
    val clinicalContext: String,
    val report: RadiologyReport,
    val createdAt: Long
)
