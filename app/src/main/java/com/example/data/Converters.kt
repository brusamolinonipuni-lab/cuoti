package com.example.data

import androidx.room.TypeConverter
import com.example.model.VariantQuestion
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class Converters {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    
    private val type = Types.newParameterizedType(List::class.java, VariantQuestion::class.java)
    private val adapter = moshi.adapter<List<VariantQuestion>>(type)

    @TypeConverter
    fun fromVariantList(list: List<VariantQuestion>?): String {
        if (list == null) return "[]"
        return adapter.toJson(list)
    }

    @TypeConverter
    fun toVariantList(json: String?): List<VariantQuestion> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            adapter.fromJson(json) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
}
