package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "radiology_cases")
data class RadiologyCaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val modality: String,
    val bodyRegion: String,
    val urgencyLevel: String,
    val primaryImpression: String,
    val imagePath: String,
    val clinicalContext: String,
    val reportJson: String,
    val createdAt: Long = System.currentTimeMillis()
)
