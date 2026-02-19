package com.superprof.calorielens.data

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CalorieTotals(
    val daily: Int,
    val weekly: Int,
    val monthly: Int,
    val yearly: Int
)

class DailyCaloriesStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTotals(): CalorieTotals {
        syncPeriodBoundaries()
        return readTotals()
    }

    fun addCalories(calories: Int): CalorieTotals {
        syncPeriodBoundaries()
        val safeCalories = calories.coerceAtLeast(0)

        prefs.edit()
            .putInt(KEY_TOTAL_DAILY, prefs.getInt(KEY_TOTAL_DAILY, 0) + safeCalories)
            .putInt(KEY_TOTAL_WEEKLY, prefs.getInt(KEY_TOTAL_WEEKLY, 0) + safeCalories)
            .putInt(KEY_TOTAL_MONTHLY, prefs.getInt(KEY_TOTAL_MONTHLY, 0) + safeCalories)
            .putInt(KEY_TOTAL_YEARLY, prefs.getInt(KEY_TOTAL_YEARLY, 0) + safeCalories)
            .apply()

        return readTotals()
    }

    fun resetToday(): CalorieTotals {
        syncPeriodBoundaries()
        prefs.edit()
            .putString(KEY_DAY_ID, currentDayId())
            .putInt(KEY_TOTAL_DAILY, 0)
            .apply()
        return readTotals()
    }

    private fun syncPeriodBoundaries() {
        val dayId = currentDayId()
        val weekId = currentWeekId()
        val monthId = currentMonthId()
        val yearId = currentYearId()

        val editor = prefs.edit()

        if (prefs.getString(KEY_DAY_ID, null) != dayId) {
            editor.putString(KEY_DAY_ID, dayId)
            editor.putInt(KEY_TOTAL_DAILY, 0)
        }
        if (prefs.getString(KEY_WEEK_ID, null) != weekId) {
            editor.putString(KEY_WEEK_ID, weekId)
            editor.putInt(KEY_TOTAL_WEEKLY, 0)
        }
        if (prefs.getString(KEY_MONTH_ID, null) != monthId) {
            editor.putString(KEY_MONTH_ID, monthId)
            editor.putInt(KEY_TOTAL_MONTHLY, 0)
        }
        if (prefs.getString(KEY_YEAR_ID, null) != yearId) {
            editor.putString(KEY_YEAR_ID, yearId)
            editor.putInt(KEY_TOTAL_YEARLY, 0)
        }

        editor.apply()
    }

    private fun readTotals(): CalorieTotals = CalorieTotals(
        daily = prefs.getInt(KEY_TOTAL_DAILY, 0),
        weekly = prefs.getInt(KEY_TOTAL_WEEKLY, 0),
        monthly = prefs.getInt(KEY_TOTAL_MONTHLY, 0),
        yearly = prefs.getInt(KEY_TOTAL_YEARLY, 0)
    )

    private fun currentDayId(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun currentWeekId(): String =
        SimpleDateFormat("YYYY-'W'ww", Locale.US).format(Date())

    private fun currentMonthId(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    private fun currentYearId(): String =
        SimpleDateFormat("yyyy", Locale.US).format(Date())

    private companion object {
        const val PREFS_NAME = "calorie_totals"

        const val KEY_DAY_ID = "key_day_id"
        const val KEY_WEEK_ID = "key_week_id"
        const val KEY_MONTH_ID = "key_month_id"
        const val KEY_YEAR_ID = "key_year_id"

        const val KEY_TOTAL_DAILY = "key_total_daily"
        const val KEY_TOTAL_WEEKLY = "key_total_weekly"
        const val KEY_TOTAL_MONTHLY = "key_total_monthly"
        const val KEY_TOTAL_YEARLY = "key_total_yearly"
    }
}
