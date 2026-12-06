package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.SchoolClasses
import com.google.firebase.messaging.FirebaseMessaging

object NotificationHelper {
    const val CHANNEL_ID = "announcements_channel"
    const val SCHOOL_TOPIC = "school_announcements"
    private const val TAG = "SchoolNotifications"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "School Announcements",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Real-time announcements published by teachers of Saqib Public High School"
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun subscribeToStudentTopics(selectedClass: String? = null) {
        try {
            val messaging = FirebaseMessaging.getInstance()
            messaging.subscribeToTopic(SCHOOL_TOPIC)
                .addOnFailureListener { e ->
                    Log.w(TAG, "Topic subscription failed for $SCHOOL_TOPIC: ${e.message}")
                }
            if (selectedClass != null && selectedClass in SchoolClasses.classes) {
                val classTopic = "class_${sanitizeTopic(selectedClass)}"
                messaging.subscribeToTopic(classTopic)
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Topic subscription failed for $classTopic: ${e.message}")
                    }
            }
        } catch (e: Exception) {
            Log.w(TAG, "FCM unavailable on device: ${e.message}")
        }
    }

    fun subscribeToAllStudentTopics() {
        subscribeToStudentTopics(null)
        SchoolClasses.classes.forEach { cls ->
            subscribeToStudentTopics(cls)
        }
    }

    fun syncMarkedClassTopics(markedClasses: Set<String>) {
        if (markedClasses.isEmpty()) {
            subscribeToAllStudentTopics()
            return
        }
        try {
            val messaging = FirebaseMessaging.getInstance()
            messaging.subscribeToTopic(SCHOOL_TOPIC)
            SchoolClasses.classes.forEach { cls ->
                val classTopic = "class_${sanitizeTopic(cls)}"
                if (cls in markedClasses) {
                    messaging.subscribeToTopic(classTopic)
                } else {
                    messaging.unsubscribeFromTopic(classTopic)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "FCM marked-topic sync failed: ${e.message}")
        }
    }

    fun showAnnouncementNotification(
        context: Context,
        title: String,
        body: String,
        targetClass: String,
        announcementId: String
    ) {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_student_panel", true)
            putExtra("announcement_id", announcementId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            announcementId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val formattedTitle = if (targetClass.isNotBlank() && targetClass != SchoolClasses.ALL_CLASSES) {
            "[$targetClass] $title"
        } else {
            title
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_school)
            .setContentTitle(formattedTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(
                announcementId.ifBlank { title }.hashCode(),
                notification
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing POST_NOTIFICATIONS permission: ${e.message}")
        }
    }

    private fun sanitizeTopic(value: String): String =
        value.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")
}
