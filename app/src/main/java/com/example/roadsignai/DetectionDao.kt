package com.example.roadsignai

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DetectionDao {
    @Insert
    suspend fun insert(detection: DetectionEntity)

    @Query("SELECT * FROM detection_history ORDER BY timestamp DESC")
    fun getAllHistory(): Flow<List<DetectionEntity>>

    @Query("DELETE FROM detection_history")
    suspend fun clearHistory()
}

@Dao
interface DetectionFeedbackDao {
    @Insert
    suspend fun insert(feedback: DetectionFeedbackEntity)

    @Query("SELECT * FROM detection_feedback ORDER BY timestamp DESC")
    fun getAllFeedback(): Flow<List<DetectionFeedbackEntity>>
}