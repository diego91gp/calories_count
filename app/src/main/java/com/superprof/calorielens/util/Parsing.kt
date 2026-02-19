package com.superprof.calorielens.util

import com.superprof.calorielens.domain.CalorieResult
import org.json.JSONObject

fun parseModelOutput(text: String): CalorieResult? {
    val clean = text
        .replace("```json", "")
        .replace("```", "")
        .trim()

    return try {
        val start = clean.indexOf('{')
        val end = clean.lastIndexOf('}')
        val jsonPayload = if (start >= 0 && end > start) {
            clean.substring(start, end + 1)
        } else {
            clean
        }

        val json = JSONObject(jsonPayload)
        val calories = json.optInt("totalCalories", json.optInt("total_calories", -1))
            .takeIf { it > 0 } ?: json.optString("totalCalories").toIntOrNull()
            ?: json.optString("total_calories").toIntOrNull()
            ?: -1
        val rawConfidence = when {
            json.has("confidence") -> json.optDouble("confidence", Double.NaN)
            json.has("confidence_score") -> json.optDouble("confidence_score", Double.NaN)
            else -> Double.NaN
        }
        val confidence = when {
            !rawConfidence.isNaN() && rawConfidence in 0.0..1.0 -> (rawConfidence * 100).toInt()
            !rawConfidence.isNaN() && rawConfidence > 1.0 -> rawConfidence.toInt()
            else -> json.optString("confidence").toIntOrNull() ?: 0
        }
        val summary = json.optString("summary", json.optString("description", "")).trim()

        CalorieResult(
            totalCalories = calories,
            confidence = confidence.coerceIn(0, 100),
            summary = summary
        ).takeIf { it.totalCalories > 0 && it.summary.isNotBlank() }
    } catch (_: Exception) {
        null
    }
}
