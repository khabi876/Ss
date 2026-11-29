package com.example.notifications

import android.util.Log
import com.example.model.SchoolClasses
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class SchoolMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Refreshed FCM registration token")
        NotificationHelper.subscribeToAllStudentTopics()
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

        if (title.isNotBlank() || body.isNotBlank()) {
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
