/*
 * Copyright (C) 2024 Samsung Electronics Co., Ltd. All rights reserved
 */
package com.samsung.android.health.sdk.sample.healthdiary.utils

import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers

object AppConstants {
    const val SUCCESS = "SUCCESS"
    const val WAITING = "WAITING"
    const val NO_PERMISSION = "NO PERMISSION"

    const val SKIN_TEMP_UNIT = "\u2103"
    const val BLOOD_OXYGEN_UNIT = "\u0025"
    const val BODY_TEMP_UNIT = "\u2103"
    const val BLOOD_PRESSURE_UNIT = "mmHg"
    const val BLOOD_GLUCOSE_UNIT = "mg/dL"
    const val BODY_FAT_PERCENT_UNIT = "\u0025"
    const val BODY_WATER_PERCENT_UNIT = "\u0025"
    const val FLOOR_COUNT_UNIT = "floors"
    const val DURATION_UNIT = "min"
    const val WATER_VOLUME_UNIT = "mL"
    const val CALORIES_UNIT = "kcal"
    const val SCORE_UNIT = "pts"
    val minimumDate: LocalDateTime = LocalDateTime.of(1900, 1, 1, 0, 0)
    val currentDate: LocalDateTime = LocalDateTime.now().with(LocalTime.MIDNIGHT)
    val SCOPE_IO_DISPATCHERS = Dispatchers.IO
    const val AUTO_AUTH_FALLBACK_PASSWORD = "HealthDiary!123"
    const val BUNDLE_KEY_MEAL_TYPE = "MEAL_TYPE"
    const val BUNDLE_KEY_INSERT_DATE = "INSERT_DATE"
    const val BUNDLE_KEY_NUTRITION_DATA = "NUTRITION_DATA"
    const val NO_WRITE_PERMISSION = -1
    const val APP_ID = "com.samsung.android.health.sdk.sample.healthdiary"
}
