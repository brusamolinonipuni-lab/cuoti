package com.example.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class VariantQuestion(
    val id: Int,
    val title: String,
    val question: String,
    val solution: String,
    val errorPitfalls: String,
    val errorKeywords: List<String> = emptyList()
)

@Entity(tableName = "mistakes")
data class MistakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val knowledgePoint: String,
    val originalQuestion: String,
    val imageUri: String? = null,
    val wrongAnalysis: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val variantsJson: String = "[]"
)

data class RecognitionResult(
    val subject: String,
    val knowledgePoint: String,
    val originalQuestionText: String,
    val wrongAnalysis: String,
    val variants: List<VariantQuestion>
)
