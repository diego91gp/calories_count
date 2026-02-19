package com.superprof.calorielens.domain

data class CalorieResult(
    val totalCalories: Int,
    val confidence: Int,
    val summary: String
)
