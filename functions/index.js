const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");

initializeApp();

const DATABASE_ID = "ai-studio-android-saqibpub-5070705a-5e51-4d48-813f-95b21ce5090e";
const SCHOOL_TOPIC = "school_announcements";

function sanitizeTopicSegment(value) {
  return String(value || "all")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9_-]/g, "_");
}

exports.notifyStudentsOnAnnouncementCreated = onDocumentCreated(
  {
    document: "announcements/{announcementId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }

    const data = snapshot.data();
    if (!data || data.notifyStudents === false) {
      logger.info("Announcement created with notifyStudents=false; skipping push.", {
        id: event.params.announcementId,
      });
      return;
    }

    const title = String(data.title || "New School Announcement").slice(0, 150);
    const body = String(data.message || "").slice(0, 300);
    const targetClass = String(data.targetClass || "All Classes");
    const date = String(data.date || "");

    const topic =
      targetClass === "All Classes"
        ? SCHOOL_TOPIC
        : `class_${sanitizeTopicSegment(targetClass)}`;

    const payload = {
      topic,
      notification: {
        title: targetClass === "All Classes" ? title : `[${targetClass}] ${title}`,
        body,
      },
      data: {
        announcementId: event.params.announcementId,
        targetClass,
        date,
        title,
        body,
      },
      android: {
        priority: "high",
        notification: {
          channelId: "announcements_channel",
        },
      },
    };

    try {
      const messageId = await getMessaging().send(payload);
      logger.info("Sent announcement notification", {
        announcementId: event.params.announcementId,
        topic,
        messageId,
      });
    } catch (error) {
      logger.error("Failed to send FCM announcement notification", error);
    }
  }
);
