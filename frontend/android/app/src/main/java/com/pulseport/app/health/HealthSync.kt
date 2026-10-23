package com.pulseport.app.health

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * The background sync (M7.12, D49): every hour with a network, and once when it is turned on, it
 * reads the last 7 days and posts them to {baseUrl}/api/v1/device/health-sync with the device
 * token. The token and base URL live in private preferences; a 401 forgets the token and stops.
 */
object HealthSync {

    private const val PREFS = "pulse_health_sync"
    private const val KEY_TOKEN = "token"
    private const val KEY_BASE_URL = "baseUrl"
    private const val PERIODIC = "pulse-health-sync"
    private const val ONCE = "pulse-health-sync-now"
    const val DAYS = 7

    fun enable(context: Context, token: String, baseUrl: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_TOKEN, token).putString(KEY_BASE_URL, baseUrl.trimEnd('/')).apply()
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val work = WorkManager.getInstance(context)
        work.enqueueUniquePeriodicWork(
            PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<HealthSyncWorker>(60, TimeUnit.MINUTES).setConstraints(network).build(),
        )
        work.enqueueUniqueWork(
            ONCE,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<HealthSyncWorker>().setConstraints(network).build(),
        )
    }

    fun disable(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        WorkManager.getInstance(context).run {
            cancelUniqueWork(PERIODIC)
            cancelUniqueWork(ONCE)
        }
    }

    internal fun credentials(context: Context): Pair<String, String>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null) ?: return null
        val baseUrl = prefs.getString(KEY_BASE_URL, null) ?: return null
        return token to baseUrl
    }
}

class HealthSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val (token, baseUrl) = HealthSync.credentials(applicationContext) ?: return Result.success()
        val client = HealthReader.client(applicationContext) ?: return Result.success()
        if (!HealthReader.granted(client).containsAll(HealthReader.READ_PERMISSIONS)) return Result.success()
        val days = try {
            HealthReader.readDays(client, HealthSync.DAYS)
        } catch (e: SecurityException) {
            // Background reading not allowed on this phone: the app syncs when it is opened instead
            Log.w(TAG, "Health Connect read refused in the background", e)
            return Result.success()
        }
        val body = JSONObject().put("source", "HEALTH_CONNECT").put("days", JSONArray(days))
        return try {
            when (val status = post("$baseUrl/api/v1/device/health-sync", token, body)) {
                in 200..299 -> Result.success()
                401 -> {
                    HealthSync.disable(applicationContext)
                    Result.success()
                }
                in 500..599, 429 -> Result.retry()
                else -> {
                    Log.w(TAG, "Health sync refused with HTTP $status")
                    Result.failure()
                }
            }
        } catch (e: IOException) {
            Result.retry()
        }
    }

    private suspend fun post(url: String, token: String, body: JSONObject): Int = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("X-Device-Token", token)
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "PulseHealth"
    }
}
