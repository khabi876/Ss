package com.example.notifications

import android.util.Log
import com.example.data.StudentPreferencesStore
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.StudentNotificationItem
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SchoolMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Refreshed FCM registration token")
        val marked = StudentPreferencesStore(applicationContext).markedClasses.value
        NotificationHelper.syncMarkedClassTopics(marked)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val data = remoteMessage.data
        val title = remoteMessage.notification?.title
            ?: data["title"]
            ?: "New School Announcement"
        val body = remoteMessage.notification?.body
            ?: data["body"]
            ?: ""
        val targetClass = data["targetClass"] ?: SchoolClasses.ALL_CLASSES
        val announcementId = data["announcementId"] ?: System.currentTimeMillis().toString()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        if (title.isNotBlank() || body.isNotBlank()) {
            val prefs = StudentPreferencesStore(applicationContext)
            val marked = prefs.markedClasses.value
            if (marked.isEmpty() || targetClass == SchoolClasses.ALL_CLASSES || targetClass in marked) {
                prefs.recordNotification(
                    StudentNotificationItem(
                        id = "ann_$announcementId",
                        title = title,
                        message = body,
                        targetClass = targetClass,
                        section = SchoolSection.ANNOUNCEMENTS,
                        date = today,
                        timestampMillis = System.currentTimeMillis(),
                        isRead = false
                    )
                )
            }

            NotificationHelper.showAnnouncementNotification(
                context = applicationContext,
                title = title,
                body = body,
                targetClass = targetClass,
                announcementId = announcementId
            )
        }
    }

    private companion object {
        const val TAG = "SchoolFCMService"
    }
}
