package com.pulseport.app.health

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.result.ActivityResult
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.ActivityCallback
import com.getcapacitor.annotation.CapacitorPlugin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The PulseHealth plugin of the Android app (M7.12, D49, D55); the JS contract is
 * frontend/src/native/pulseHealth.ts.
 */
@CapacitorPlugin(name = "PulseHealth")
class PulseHealthPlugin : Plugin() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    @PluginMethod
    fun isAvailable(call: PluginCall) {
        val reason = HealthReader.unavailableReason(context)
        call.resolve(JSObject().put("available", reason == null).apply { if (reason != null) put("reason", reason) })
    }

    @PluginMethod
    fun hasPermissions(call: PluginCall) {
        val client = HealthReader.client(context) ?: return call.resolve(permissions(emptySet()))
        scope.launch {
            try {
                call.resolve(permissions(HealthReader.granted(client)))
            } catch (e: Exception) {
                call.reject(e.message ?: "Could not read Health Connect permissions", e)
            }
        }
    }

    @PluginMethod
    override fun requestPermissions(call: PluginCall) {
        val client = HealthReader.client(context) ?: return call.reject("Health Connect is not available", "NOT_AVAILABLE")
        val intent = PermissionController.createRequestPermissionResultContract().createIntent(context, HealthReader.toRequest(client))
        startActivityForResult(call, intent, "onPermissionsResult")
    }

    @ActivityCallback
    fun onPermissionsResult(call: PluginCall?, result: ActivityResult) {
        if (call == null) return
        hasPermissions(call)
    }

    @PluginMethod
    fun readDays(call: PluginCall) {
        val days = (call.getInt("days") ?: HealthSync.DAYS).coerceIn(1, HealthSync.DAYS)
        val client = HealthReader.client(context) ?: return call.reject("Health Connect is not available", "NOT_AVAILABLE")
        scope.launch {
            try {
                val list = HealthReader.readDays(client, days)
                call.resolve(JSObject().put("days", JSArray().apply { list.forEach { put(it) } }))
            } catch (e: SecurityException) {
                call.reject("Health Connect permission missing", "PERMISSION_DENIED", e)
            } catch (e: Exception) {
                call.reject(e.message ?: "Could not read Health Connect", e)
            }
        }
    }

    @PluginMethod
    fun setBackgroundSync(call: PluginCall) {
        if (call.getBoolean("enabled", false) == true) {
            val token = call.getString("token")
            val baseUrl = call.getString("baseUrl")
            if (token.isNullOrBlank() || baseUrl.isNullOrBlank()) return call.reject("token and baseUrl are required", "INVALID")
            HealthSync.enable(context, token, baseUrl)
        } else {
            HealthSync.disable(context)
        }
        call.resolve()
    }

    @PluginMethod
    fun openHealthConnect(call: PluginCall) {
        val intent = when {
            HealthReader.unavailableReason(context) == null ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")
                else Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)
            else -> Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${HealthReader.PROVIDER}&url=healthconnect%3A%2F%2Fonboarding"))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            call.resolve()
        } catch (e: Exception) {
            call.reject("Could not open Health Connect", e)
        }
    }

    override fun handleOnDestroy() {
        scope.cancel()
        super.handleOnDestroy()
    }

    private fun permissions(granted: Set<String>): JSObject =
        JSObject()
            .put("allGranted", granted.containsAll(HealthReader.READ_PERMISSIONS))
            .put("granted", JSArray().apply { granted.sorted().forEach { put(it) } })
}
