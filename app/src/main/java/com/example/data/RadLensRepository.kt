package com.example.data

import com.example.model.RadiologyReport
import com.example.model.SavedCase
import com.example.model.UrgencyLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RadLensRepository(
    private val dao: RadiologyCaseDao,
    val imageStorage: ImageStorageHelper,
    val aiRepository: RadiologyAiRepository
) {
    val savedCases: Flow<List<SavedCase>> = dao.observeAllCases().map { list ->
        list.mapNotNull { entity -> entity.toDomainOrNull() }
    }

    suspend fun saveAnalyzedCase(
        report: RadiologyReport,
        reportJson: String,
        imagePath: String,
        clinicalContext: String
    ): SavedCase {
        val now = System.currentTimeMillis()
        val entity = RadiologyCaseEntity(
            title = report.studyTitle,
            modality = report.detectedModality,
            bodyRegion = report.bodyRegion,
            urgencyLevel = report.urgencyLevel.name,
            primaryImpression = report.primaryImpression,
            imagePath = imagePath,
            clinicalContext = clinicalContext,
            reportJson = reportJson,
            createdAt = now
        )
        val newId = dao.insertCase(entity)
        return SavedCase(
            id = newId,
            title = entity.title,
            modality = entity.modality,
            bodyRegion = entity.bodyRegion,
            urgencyLevel = report.urgencyLevel,
            primaryImpression = entity.primaryImpression,
            imagePath = entity.imagePath,
            clinicalContext = entity.clinicalContext,
            report = report,
            createdAt = now
        )
    }

    suspend fun getCaseById(id: Long): SavedCase? {
        return dao.getCaseById(id)?.toDomainOrNull()
    }

    suspend fun deleteCase(caseItem: SavedCase) {
        dao.deleteCaseById(caseItem.id)
        imageStorage.deleteLocalImage(caseItem.imagePath)
    }

    private fun RadiologyCaseEntity.toDomainOrNull(): SavedCase? {
        return try {
            val report = RadiologyAiRepository.parseReportJson(reportJson)
            SavedCase(
                id = id,
                title = title,
                modality = modality,
                bodyRegion = bodyRegion,
                urgencyLevel = UrgencyLevel.fromRaw(urgencyLevel),
                primaryImpression = primaryImpression,
                imagePath = imagePath,
                clinicalContext = clinicalContext,
                report = report,
                createdAt = createdAt
            )
        } catch (_: Exception) {
            null
        }
    }
}
