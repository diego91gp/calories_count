package com.superprof.calorielens.data

import android.util.Base64
import com.superprof.calorielens.BuildConfig
import com.superprof.calorielens.Result
import com.superprof.calorielens.domain.CalorieResult
import com.superprof.calorielens.util.parseModelOutput
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class CalorieEstimatorRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(45, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    fun estimateCalories(photoFile: File): Result {
        return try {
            val apiKey = BuildConfig.GEMINI_API_KEY
            if (apiKey.isBlank()) {
                return Result.Error("Configura GEMINI_API_KEY en local.properties")
            }

            val base64 = Base64.encodeToString(photoFile.readBytes(), Base64.NO_WRAP)
            val response = callVisionModel(base64, apiKey)
            val text = extractResponseText(response)
            val parsed = parseModelOutput(text)

            if (parsed == null) {
                val preview = text.take(200).ifBlank { "(respuesta vacia)" }
                Result.Error("No se pudo interpretar la respuesta del modelo: $preview")
            } else {
                Result.Success(parsed)
            }
        } catch (e: Exception) {
            Result.Error("Fallo de análisis: ${e.message}")
        }
    }

    private fun callVisionModel(base64Image: String, apiKey: String): String {
        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(
                                JSONObject().put(
                                    "text",
                                    "Analiza este plato y devuelve SOLO JSON con este schema exacto: {\"totalCalories\": number, \"confidence\": number, \"summary\": string}. El campo summary debe estar siempre en espanol."
                                )
                            )
                            .put(
                                JSONObject().put(
                                    "inline_data",
                                    JSONObject()
                                        .put("mime_type", "image/jpeg")
                                        .put("data", base64Image)
                                )
                            )
                    )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("response_mime_type", "application/json")
            )

        val request = Request.Builder()
            .url(
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    "gemini-2.5-flash:generateContent?key=$apiKey"
            )
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${response.body?.string()}")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun extractResponseText(rawResponse: String): String {
        val json = JSONObject(rawResponse)
        val candidates = json.optJSONArray("candidates") ?: return ""
        for (i in 0 until candidates.length()) {
            val candidate = candidates.optJSONObject(i) ?: continue
            val content = candidate.optJSONObject("content") ?: continue
            val parts = content.optJSONArray("parts") ?: continue
            for (j in 0 until parts.length()) {
                val part = parts.optJSONObject(j) ?: continue
                val text = part.optString("text")
                if (text.isNotBlank()) return text
            }
        }
        return ""
    }
}
