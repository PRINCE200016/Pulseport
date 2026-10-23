package com.pulseport.app.health

import androidx.health.connect.client.records.ExerciseSessionRecord

/**
 * Health Connect exercise type constants by their names, as the backend maps them to workout types
 * (HealthSyncService); anything else is sent as OTHER_WORKOUT and logged as "Other".
 */
object ExerciseTypes {

    private val NAMES = mapOf(
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING to "WALKING",
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING to "RUNNING",
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL to "RUNNING_TREADMILL",
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING to "BIKING",
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY to "BIKING_STATIONARY",
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL to "SWIMMING_POOL",
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER to "SWIMMING_OPEN_WATER",
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA to "YOGA",
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES to "PILATES",
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING to "STRENGTH_TRAINING",
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING to "WEIGHTLIFTING",
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING to "HIGH_INTENSITY_INTERVAL_TRAINING",
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL to "ELLIPTICAL",
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE to "ROWING_MACHINE",
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING to "STRETCHING",
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING to "DANCING",
        ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON to "BADMINTON",
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING to "HIKING",
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING to "STAIR_CLIMBING",
        ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS to "CALISTHENICS",
    )

    fun name(type: Int): String = NAMES[type] ?: "OTHER_WORKOUT"
}
