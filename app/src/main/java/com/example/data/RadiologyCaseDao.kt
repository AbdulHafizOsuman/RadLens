package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RadiologyCaseDao {
    @Query("SELECT * FROM radiology_cases ORDER BY createdAt DESC")
    fun observeAllCases(): Flow<List<RadiologyCaseEntity>>

    @Query("SELECT * FROM radiology_cases WHERE id = :id LIMIT 1")
    suspend fun getCaseById(id: Long): RadiologyCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCase(entity: RadiologyCaseEntity): Long

    @Query("DELETE FROM radiology_cases WHERE id = :id")
    suspend fun deleteCaseById(id: Long)
}
