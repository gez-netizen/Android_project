package com.findit.app.data.remote.firebase

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.findit.app.FindItApp
import com.findit.app.MainActivity
import com.findit.app.R
import com.findit.app.domain.model.AppNotification
import com.findit.app.domain.model.NotificationDestination
import com.findit.app.domain.model.NotificationType
import com.findit.app.domain.model.SyncState
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles FCM token refresh and incoming push notification payloads.
 * Respects per-user Match Alerts preferences and persists deduplicated alerts into Room.
 */
class FindItFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = application as? FindItApp ?: return
        serviceScope.launch {
            app.container.cloudSyncManager.onNewFcmToken(token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val app = application as? FindItApp ?: return
        val data = message.data
        val activeUserId = app.container.userPreferencesRepository.preferences.value.activeUserId
        val recipientId = data["recipientId"]?.takeIf { it.isNotBlank() } ?: activeUserId
        if (recipientId.isBlank() || recipientId != activeUserId) {
            return
        }

        val type = NotificationType.fromStorageName(data["type"])
        if (type == NotificationType.POTENTIAL_MATCH &&
            !app.container.userPreferencesRepository.isMatchAlertsEnabledForUser(recipientId)
        ) {
            return
        }

        val title = message.notification?.title ?: data["title"] ?: "FindIt Update"
        val body = message.notification?.body ?: data["message"] ?: "You have a new update."
        val eventKey = data["eventKey"]
        val cloudId = data["cloudId"] ?: eventKey
        val destination = NotificationDestination.fromStorageName(data["destination"])

        serviceScope.launch {
            app.container.notificationRepository.createNotification(
                AppNotification(
                    recipientId = recipientId,
                    destination = destination,
                    eventKey = eventKey,
                    type = type,
                    title = title,
                    message = body,
                    isUnread = true,
                    createdAtEpochMillis = System.currentTimeMillis(),
                    cloudId = cloudId,
                    syncState = SyncState.SYNCED,
                ),
            )
        }

        showSystemNotification(title, body, eventKey ?: cloudId ?: title)
    }

    private fun showSystemNotification(title: String, body: String, notificationKey: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "FindIt Alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Recovery requests, match suggestions, and handover updates."
        }
        manager.createNotificationChannel(channel)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_findit_pin)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(notificationKey.hashCode(), notification)
    }

    private companion object {
        const val CHANNEL_ID = "findit_cloud_alerts"
    }
}
