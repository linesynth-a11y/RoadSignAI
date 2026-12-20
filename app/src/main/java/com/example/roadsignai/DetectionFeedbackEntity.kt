package com.example.roadsignai

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "detection_feedback")
data class DetectionFeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val classId: Int,
    val score: Float,
    val isCorrect: Boolean,
    val correctedClassId: Int = classId,
    val imagePath: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
