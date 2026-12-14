package com.example.fuckoff.data

import android.content.Context
import android.content.SharedPreferences
import java.util.Calendar

class ScheduleManager private constructor(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("focus_lock_schedules", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_BEDTIME_ENABLED = "bedtime_enabled"
        private const val KEY_BEDTIME_START_HOUR = "bedtime_start_hour"
        private const val KEY_BEDTIME_START_MIN = "bedtime_start_min"
        private const val KEY_BEDTIME_END_HOUR = "bedtime_end_hour"
        private const val KEY_BEDTIME_END_MIN = "bedtime_end_min"

        private const val KEY_STUDY_ENABLED = "study_enabled"
        private const val KEY_STUDY_START_HOUR = "study_start_hour"
        private const val KEY_STUDY_START_MIN = "study_start_min"
        private const val KEY_STUDY_END_HOUR = "study_end_hour"
        private const val KEY_STUDY_END_MIN = "study_end_min"

        @Volatile
        private var INSTANCE: ScheduleManager? = null

        fun getInstance(context: Context): ScheduleManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ScheduleManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    fun isBedtimeScheduleEnabled(): Boolean = prefs.getBoolean(KEY_BEDTIME_ENABLED, false)

    fun setBedtimeScheduleEnabled(enabled: Boolean, ruleStore: RuleStore): Boolean {
        if (!enabled && isBedtimeActiveNow() && ruleStore.isStrictModeConfigured()) {
            return false
        }
        prefs.edit().putBoolean(KEY_BEDTIME_ENABLED, enabled).apply()
        return true
    }

    fun getBedtimeStartHour(): Int = prefs.getInt(KEY_BEDTIME_START_HOUR, 22)
    fun getBedtimeStartMin(): Int = prefs.getInt(KEY_BEDTIME_START_MIN, 0)
    fun getBedtimeEndHour(): Int = prefs.getInt(KEY_BEDTIME_END_HOUR, 7)
    fun getBedtimeEndMin(): Int = prefs.getInt(KEY_BEDTIME_END_MIN, 0)

    fun setBedtimeTime(startHour: Int, startMin: Int, endHour: Int, endMin: Int, ruleStore: RuleStore): Boolean {
        if (startHour !in 0..23 || startMin !in 0..59 || endHour !in 0..23 || endMin !in 0..59) {
            return false
        }
        if (startHour * 60 + startMin == endHour * 60 + endMin) {
            return false
        }
        if (isBedtimeActiveNow() && ruleStore.isStrictModeConfigured()) {
            return false
        }
        prefs.edit()
            .putInt(KEY_BEDTIME_START_HOUR, startHour)
            .putInt(KEY_BEDTIME_START_MIN, startMin)
            .putInt(KEY_BEDTIME_END_HOUR, endHour)
            .putInt(KEY_BEDTIME_END_MIN, endMin)
            .apply()
        return true
    }

    fun isStudyScheduleEnabled(): Boolean = prefs.getBoolean(KEY_STUDY_ENABLED, false)

    fun setStudyScheduleEnabled(enabled: Boolean, ruleStore: RuleStore): Boolean {
        if (!enabled && isStudyActiveNow() && ruleStore.isStrictModeConfigured()) {
            return false
        }
        prefs.edit().putBoolean(KEY_STUDY_ENABLED, enabled).apply()
        return true
    }

    fun getStudyStartHour(): Int = prefs.getInt(KEY_STUDY_START_HOUR, 14)
    fun getStudyStartMin(): Int = prefs.getInt(KEY_STUDY_START_MIN, 0)
    fun getStudyEndHour(): Int = prefs.getInt(KEY_STUDY_END_HOUR, 17)
    fun getStudyEndMin(): Int = prefs.getInt(KEY_STUDY_END_MIN, 0)

    fun setStudyTime(startHour: Int, startMin: Int, endHour: Int, endMin: Int, ruleStore: RuleStore): Boolean {
        if (startHour !in 0..23 || startMin !in 0..59 || endHour !in 0..23 || endMin !in 0..59) {
            return false
        }
        if (startHour * 60 + startMin == endHour * 60 + endMin) {
            return false
        }
        if (isStudyActiveNow() && ruleStore.isStrictModeConfigured()) {
            return false
        }
        prefs.edit()
            .putInt(KEY_STUDY_START_HOUR, startHour)
            .putInt(KEY_STUDY_START_MIN, startMin)
            .putInt(KEY_STUDY_END_HOUR, endHour)
            .putInt(KEY_STUDY_END_MIN, endMin)
            .apply()
        return true
    }

    fun isBedtimeActiveNow(): Boolean {
        if (!isBedtimeScheduleEnabled()) return false
        val now = Calendar.getInstance()
        val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val startMins = getBedtimeStartHour() * 60 + getBedtimeStartMin()
        val endMins = getBedtimeEndHour() * 60 + getBedtimeEndMin()
        return isTimeInWindow(nowMins, startMins, endMins)
    }

    fun isStudyActiveNow(): Boolean {
        if (!isStudyScheduleEnabled()) return false
        val now = Calendar.getInstance()
        val nowMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val startMins = getStudyStartHour() * 60 + getStudyStartMin()
        val endMins = getStudyEndHour() * 60 + getStudyEndMin()
        return isTimeInWindow(nowMins, startMins, endMins)
    }

    fun isScheduleActiveNow(): Boolean {
        return isBedtimeActiveNow() || isStudyActiveNow()
    }

    private fun isTimeInWindow(nowMins: Int, startMins: Int, endMins: Int): Boolean {
        if (startMins == endMins) return false
        return if (startMins < endMins) {
            nowMins in startMins until endMins
        } else {
            nowMins >= startMins || nowMins < endMins
        }
    }
}
