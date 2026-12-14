package com.example.fuckoff.data

data class ScheduleModel(
    val id: String,
    val name: String,
    val startHour: Int, // 0-23
    val startMinute: Int, // 0-59
    val endHour: Int,
    val endMinute: Int,
    val isEnabled: Boolean = true
)
