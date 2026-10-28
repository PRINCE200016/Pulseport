package com.pulseport.app.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.pulseport.app.R

/**
 * Push support of the Android app (#16); the JS contract is frontend/src/native/pulsePush.ts. The
 * Capacitor PushNotifications plugin does the FCM work; this one only tells whether this build has
 * Firebase (a google-services.json at build time, docs/ANDROID.md) and owns the notification channel.
 */
@CapacitorPlugin(name = "PulsePush")
class PulsePushPlugin : Plugin() {

    override fun load() {
        createChannel(context)
    }

    @PluginMethod
    fun isAvailable(call: PluginCall) {
        call.resolve(JSObject().put("available", hasFirebase(context)))
    }

    companion object {
        /** The channel FCM uses (AndroidManifest default_notification_channel_id). */
        const val CHANNEL_ID = "syno_updates"

        /** The Google services plugin writes google_app_id only when a google-services.json was there. */
        fun hasFirebase(context: Context): Boolean =
            context.resources.getIdentifier("google_app_id", "string", context.packageName) != 0

        fun createChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.push_channel_name), NotificationManager.IMPORTANCE_HIGH)
            channel.description = context.getString(R.string.push_channel_description)
            manager.createNotificationChannel(channel)
        }
    }
}
