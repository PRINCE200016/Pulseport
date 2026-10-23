package com.pulseport.app.health

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.Period
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.reflect.KClass

/**
 * Reads Health Connect for PulsePort (M7.12, D49, D55): availability, permissions and daily totals
 * in the shape of the backend's HealthSyncDay (dates in the phone's time zone). Values outside the
 * backend's ranges are left out rather than failing the whole day.
 */
object HealthReader {

    const val PROVIDER = "com.google.android.apps.healthdata"
    const val BACKGROUND_PERMISSION = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    private const val MAX_EXERCISES = 20

    /** The read permissions every sync needs. */
    val READ_PERMISSIONS: Set<String> = setOf(
        read(StepsRecord::class),
        read(SleepSessionRecord::class),
        read(RestingHeartRateRecord::class),
        read(ActiveCaloriesBurnedRecord::class),
        read(ExerciseSessionRecord::class),
        read(WeightRecord::class),
    )

    private fun read(type: KClass<out Record>) = HealthPermission.getReadPermission(type)

    /** null when available, else NOT_INSTALLED, UPDATE_REQUIRED or NOT_SUPPORTED. */
    fun unavailableReason(context: Context): String? =
        when (HealthConnectClient.getSdkStatus(context, PROVIDER)) {
            HealthConnectClient.SDK_AVAILABLE -> null
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !installed(context)) "NOT_INSTALLED" else "UPDATE_REQUIRED"
            else -> "NOT_SUPPORTED"
        }

    private fun installed(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PROVIDER, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun client(context: Context): HealthConnectClient? =
        if (unavailableReason(context) == null) HealthConnectClient.getOrCreate(context) else null

    /** The permissions to ask for: the reads, plus background reading where this Health Connect supports it. */
    fun toRequest(client: HealthConnectClient): Set<String> =
        if (backgroundSupported(client)) READ_PERMISSIONS + BACKGROUND_PERMISSION else READ_PERMISSIONS

    fun backgroundSupported(client: HealthConnectClient): Boolean =
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

    suspend fun granted(client: HealthConnectClient): Set<String> = client.permissionController.getGrantedPermissions()

    /** Today and the days before it, oldest first; days with nothing are still listed with only the date. */
    suspend fun readDays(client: HealthConnectClient, days: Int, zone: ZoneId = ZoneId.systemDefault()): List<JSONObject> {
        val today = LocalDate.now(zone)
        val first = today.minusDays((days - 1).toLong())
        val from = first.atStartOfDay(zone).toInstant()
        val to = today.plusDays(1).atStartOfDay(zone).toInstant()
        val out = linkedMapOf<LocalDate, JSONObject>()
        for (i in 0 until days) {
            val date = first.plusDays(i.toLong())
            out[date] = JSONObject().put("date", date.toString())
        }

        // Steps and calories through aggregation, so overlapping sources are not counted twice
        val totals = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(first.atStartOfDay(), today.plusDays(1).atStartOfDay()),
                timeRangeSlicer = Period.ofDays(1),
            ),
        )
        for (group in totals) {
            val day = out[group.startTime.toLocalDate()] ?: continue
            group.result[StepsRecord.COUNT_TOTAL]?.let { if (it in 0..100_000) day.put("steps", it.toInt()) }
            group.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.let {
                val kcal = it.inKilocalories.roundToInt()
                if (kcal in 0..20_000) day.put("activeCalories", kcal)
            }
        }

        // Resting heart rate and weight: the latest reading of each day
        records(client, RestingHeartRateRecord::class, from, to)
            .groupBy { LocalDate.ofInstant(it.time, zone) }
            .forEach { (date, list) ->
                val bpm = list.maxBy { it.time }.beatsPerMinute
                if (bpm in 20..250) out[date]?.put("restingHeartRate", bpm.toInt())
            }
        records(client, WeightRecord::class, from, to)
            .groupBy { LocalDate.ofInstant(it.time, zone) }
            .forEach { (date, list) ->
                val kg = Math.round(list.maxBy { it.time }.weight.inKilograms * 10) / 10.0
                if (kg in 20.0..300.0) out[date]?.put("weightKg", kg)
            }

        // Sleep: the longest session ending on the day (a night that started the evening before counts)
        records(client, SleepSessionRecord::class, from.minus(Duration.ofDays(1)), to)
            .groupBy { LocalDate.ofInstant(it.endTime, zone) }
            .forEach { (date, list) ->
                val day = out[date] ?: return@forEach
                val night = list.maxBy { Duration.between(it.startTime, it.endTime) }
                val minutes = Duration.between(night.startTime, night.endTime).toMinutes()
                if (minutes in 0..1440) {
                    day.put("sleepStart", iso(night.startTime, zone))
                    day.put("sleepEnd", iso(night.endTime, zone))
                    day.put("sleepMinutes", minutes.toInt())
                }
            }

        // Exercise sessions by the day they started
        records(client, ExerciseSessionRecord::class, from, to)
            .groupBy { LocalDate.ofInstant(it.startTime, zone) }
            .forEach { (date, list) ->
                val day = out[date] ?: return@forEach
                val sessions = JSONArray()
                list.sortedBy { it.startTime }.take(MAX_EXERCISES).forEach { s ->
                    sessions.put(
                        JSONObject()
                            .put("id", s.metadata.id.take(100))
                            .put("type", ExerciseTypes.name(s.exerciseType))
                            .put("start", iso(s.startTime, zone))
                            .put("end", iso(s.endTime, zone)),
                    )
                }
                day.put("exercises", sessions)
            }
        return out.values.toList()
    }

    private suspend fun <T : Record> records(client: HealthConnectClient, type: KClass<T>, from: Instant, to: Instant): List<T> {
        val all = mutableListOf<T>()
        var token: String? = null
        do {
            val page = client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(from, to), pageToken = token))
            all += page.records
            token = page.pageToken
        } while (!token.isNullOrEmpty())
        return all
    }

    private fun iso(instant: Instant, zone: ZoneId): String = OffsetDateTime.ofInstant(instant, zone).toString()
}
