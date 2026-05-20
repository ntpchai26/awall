package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "topics")
data class TopicEntity(
    @PrimaryKey val id: String,
    val courseName: String,
    val imageUrl: String,
    val question: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctAnswer: String
)

@Entity(tableName = "user_progress")
data class UserProgressEntity(
    @PrimaryKey val id: Int = 1,
    val selectedCourse: String = "Class 10 History",
    val streak: Int = 0,
    val points: Int = 0,
    val activeTopicId: String? = null,
    val lastAnsweredStatus: String? = null, // "CORRECT", "INCORRECT", null
    val lastAnsweredOption: String? = null, // "A", "B", "C", "D"
    val lastAnsweredTime: Long = 0,
    val lastSyncTime: Long = 0,
    val currentUserId: String? = null,
    val currentUserEmail: String? = null
)
