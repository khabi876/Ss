const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { getStorage } = require("firebase-admin/storage");
const logger = require("firebase-functions/logger");
const crypto = require("node:crypto");

initializeApp();

const DATABASE_ID = "ai-studio-android-saqibpub-5070705a-5e51-4d48-813f-95b21ce5090e";
const SCHOOL_TOPIC = "school_announcements";
const teacherPasscodeSecret = defineSecret("TEACHER_PASSCODE");

const VALID_CLASSES = new Set([
  "Play",
  "Nursery",
  "Prep",
  "One",
  "Two",
  "Three",
  "Four",
  "Five",
  "Six",
  "Seven",
  "Pre-Ninth",
  "Ninth",
  "Tenth",
]);

const VALID_ANNOUNCEMENT_TARGETS = new Set(["All Classes", ...VALID_CLASSES]);
const VALID_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;
const TOKEN_TTL_MS = 12 * 60 * 60 * 1000;
const RATE_WINDOW_MS = 5 * 60 * 1000;
const MAX_FAILED_ATTEMPTS = 10;
const failedAuthAttempts = new Map();

function sanitizeTopicSegment(value) {
  return String(value || "all")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9_-]/g, "_");
}

function getClientIp(req) {
  const forwarded = req.headers["x-forwarded-for"];
  if (typeof forwarded === "string" && forwarded.length > 0) {
    return forwarded.split(",")[0].trim();
  }
  return req.ip || "unknown";
}

function isRateLimited(ip) {
  const now = Date.now();
  const entry = failedAuthAttempts.get(ip);
  if (!entry) return false;
  if (now - entry.windowStart > RATE_WINDOW_MS) {
    failedAuthAttempts.delete(ip);
    return false;
  }
  return entry.count >= MAX_FAILED_ATTEMPTS;
}

function recordFailedAttempt(ip) {
  const now = Date.now();
  const entry = failedAuthAttempts.get(ip);
  if (!entry || now - entry.windowStart > RATE_WINDOW_MS) {
    failedAuthAttempts.set(ip, { count: 1, windowStart: now });
  } else {
    entry.count += 1;
  }
}

function clearFailedAttempts(ip) {
  failedAuthAttempts.delete(ip);
}

function sha256Buffer(value) {
  return crypto.createHash("sha256").update(String(value), "utf8").digest();
}

function verifyPasscode(candidate, expectedSecret) {
  if (typeof candidate !== "string" || candidate.length === 0) return false;
  if (typeof expectedSecret !== "string" || expectedSecret.length === 0) return false;
  const a = sha256Buffer(candidate.trim());
  const b = sha256Buffer(expectedSecret.trim());
  return crypto.timingSafeEqual(a, b);
}

function issueSessionToken(secret) {
  const expiresAt = Date.now() + TOKEN_TTL_MS;
  const nonce = crypto.randomBytes(16).toString("hex");
  const payload = `${expiresAt}.${nonce}`;
  const sig = crypto.createHmac("sha256", secret).update(payload).digest("hex");
  return { token: `${payload}.${sig}`, expiresAt };
}

function verifySessionToken(token, secret) {
  if (typeof token !== "string" || !secret) return false;
  const parts = token.split(".");
  if (parts.length !== 3) return false;
  const [expStr, nonce, sigHex] = parts;
  const exp = Number(expStr);
  if (!Number.isFinite(exp) || exp <= Date.now()) return false;
  if (!/^[a-f0-9]{32}$/.test(nonce) || !/^[a-f0-9]{64}$/.test(sigHex)) return false;
  const expectedHex = crypto
    .createHmac("sha256", secret)
    .update(`${expStr}.${nonce}`)
    .digest("hex");
  return crypto.timingSafeEqual(Buffer.from(sigHex, "hex"), Buffer.from(expectedHex, "hex"));
}

function assertString(val, label, minLen, maxLen) {
  if (typeof val !== "string") {
    throw new HttpError(400, `${label} must be text.`);
  }
  const trimmed = val.trim();
  if (trimmed.length < minLen || trimmed.length > maxLen) {
    throw new HttpError(400, `${label} must be between ${minLen} and ${maxLen} characters.`);
  }
  return trimmed;
}

function assertOptionalString(val, label, maxLen) {
  if (val == null) return "";
  if (typeof val !== "string") {
    throw new HttpError(400, `${label} must be text.`);
  }
  const trimmed = val.trim();
  if (trimmed.length > maxLen) {
    throw new HttpError(400, `${label} must be at most ${maxLen} characters.`);
  }
  return trimmed;
}

function assertClassName(val) {
  if (typeof val !== "string" || !VALID_CLASSES.has(val)) {
    throw new HttpError(400, "Invalid class name.");
  }
  return val;
}

function assertDocId(val, label = "Document ID") {
  if (typeof val !== "string" || !VALID_ID_REGEX.test(val)) {
    throw new HttpError(400, `Invalid ${label}.`);
  }
  return val;
}

function assertNumber(val, label, min, max) {
  if (typeof val !== "number" || !Number.isFinite(val) || val < min || val > max) {
    throw new HttpError(400, `${label} must be between ${min} and ${max}.`);
  }
  return val;
}

function detectImageExtension(buffer, mimeType) {
  if (buffer.length < 12) return null;
  // JPEG: FF D8 FF
  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return { ext: "jpg", mime: "image/jpeg" };
  }
  // PNG: 89 50 4E 47 0D 0A 1A 0A
  if (
    buffer[0] === 0x89 &&
    buffer[1] === 0x50 &&
    buffer[2] === 0x4e &&
    buffer[3] === 0x47
  ) {
    return { ext: "png", mime: "image/png" };
  }
  // WEBP: RIFF....WEBP
  if (
    buffer.subarray(0, 4).toString("ascii") === "RIFF" &&
    buffer.subarray(8, 12).toString("ascii") === "WEBP"
  ) {
    return { ext: "webp", mime: "image/webp" };
  }
  if (mimeType === "image/jpeg" || mimeType === "image/png" || mimeType === "image/webp") {
    return null;
  }
  return null;
}

class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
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

exports.teacherApi = onRequest(
  {
    region: "us-central1",
    secrets: [teacherPasscodeSecret],
    maxInstances: 10,
  },
  async (req, res) => {
    res.set("X-Content-Type-Options", "nosniff");
    res.set("Cache-Control", "no-store");

    if (req.method !== "POST") {
      return res.status(405).json({ error: "Method not allowed." });
    }

    const secret = teacherPasscodeSecret.value();
    if (!secret || !secret.trim()) {
      logger.error("TEACHER_PASSCODE secret is not configured.");
      return res.status(503).json({
        error: "Teacher passcode secret is not configured on the server yet.",
      });
    }

    const body = req.body;
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return res.status(400).json({ error: "Invalid JSON request body." });
    }

    const action = body.action;
    const ip = getClientIp(req);

    if (action === "verifyPasscode") {
      if (isRateLimited(ip)) {
        return res.status(429).json({
          error: "Too many incorrect passcode attempts. Please wait a few minutes.",
        });
      }
      if (!verifyPasscode(body.passcode, secret)) {
        recordFailedAttempt(ip);
        return res.status(401).json({ error: "Incorrect passcode. Please try again." });
      }
      clearFailedAttempts(ip);
      const { token, expiresAt } = issueSessionToken(secret.trim());
      return res.status(200).json({ ok: true, token, expiresAt });
    }

    const authHeader = req.headers.authorization || "";
    const bearer = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
    if (!verifySessionToken(bearer, secret.trim())) {
      return res.status(401).json({ error: "Teacher session expired or unauthorized. Please re-enter the passcode." });
    }

    const db = getFirestore(DATABASE_ID);
    const authorUid = "teacher_portal";

    try {
      switch (action) {
        case "saveAnnouncement": {
          const title = assertString(body.title, "Title", 1, 150);
          const message = assertString(body.message, "Message", 1, 4000);
          const targetClass = body.targetClass;
          if (typeof targetClass !== "string" || !VALID_ANNOUNCEMENT_TARGETS.has(targetClass)) {
            throw new HttpError(400, "Invalid target class.");
          }
          const date = assertString(body.date, "Date", 1, 30);
          const notifyStudents = Boolean(body.notifyStudents);

          if (body.existingId) {
            const docId = assertDocId(body.existingId, "announcement ID");
            await db.collection("announcements").doc(docId).update({
              title,
              message,
              targetClass,
              date,
              notifyStudents,
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: docId });
          } else {
            const ref = db.collection("announcements").doc();
            await ref.set({
              title,
              message,
              targetClass,
              date,
              notifyStudents,
              authorUid,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: ref.id });
          }
        }

        case "deleteAnnouncement": {
          const docId = assertDocId(body.id, "announcement ID");
          await db.collection("announcements").doc(docId).delete();
          return res.status(200).json({ ok: true });
        }

        case "publishAttendance": {
          const className = assertClassName(body.className);
          const date = assertString(body.date, "Date", 1, 30);
          if (!Array.isArray(body.absentStudents) || body.absentStudents.length > 200) {
            throw new HttpError(400, "Absent students list must have at most 200 entries.");
          }
          const absentStudents = body.absentStudents
            .map((name) => (typeof name === "string" ? name.trim() : ""))
            .filter((name) => name.length > 0)
            .slice(0, 200);

          const rawDocId = body.existingId
            ? String(body.existingId)
            : `${className.replace(/-/g, "_")}_${date}`.replace(/[^a-zA-Z0-9_-]/g, "_");
          const docId = assertDocId(rawDocId, "attendance ID");
          const docRef = db.collection("attendance").doc(docId);
          const existing = await docRef.get();

          if (existing.exists) {
            await docRef.update({
              className,
              date,
              absentStudents,
              updatedAt: FieldValue.serverTimestamp(),
            });
          } else {
            await docRef.set({
              className,
              date,
              absentStudents,
              authorUid,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          }
          return res.status(200).json({ ok: true, id: docId });
        }

        case "deleteAttendance": {
          const docId = assertDocId(body.id, "attendance ID");
          await db.collection("attendance").doc(docId).delete();
          return res.status(200).json({ ok: true });
        }

        case "uploadDiaryImage": {
          const className = assertClassName(body.className);
          if (typeof body.imageBase64 !== "string" || body.imageBase64.length === 0) {
            throw new HttpError(400, "Image data is required.");
          }
          if (body.imageBase64.length > 7_500_000) {
            throw new HttpError(400, "Image file must be smaller than 5 MB.");
          }
          const buffer = Buffer.from(body.imageBase64, "base64");
          if (buffer.length === 0 || buffer.length > 5 * 1024 * 1024) {
            throw new HttpError(400, "Image file must be smaller than 5 MB.");
          }
          const detected = detectImageExtension(buffer, body.mimeType);
          if (!detected) {
            throw new HttpError(400, "Only JPEG, PNG, or WebP images are supported.");
          }

          const safeClass = className.replace(/-/g, "_");
          const filePath = `diary_images/${safeClass}/${crypto.randomUUID()}.${detected.ext}`;
          const downloadToken = crypto.randomUUID();
          const bucket = getStorage().bucket();
          const file = bucket.file(filePath);

          await file.save(buffer, {
            resumable: false,
            metadata: {
              contentType: detected.mime,
              metadata: {
                firebaseStorageDownloadTokens: downloadToken,
              },
            },
          });

          const url = `https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/${encodeURIComponent(
            filePath
          )}?alt=media&token=${downloadToken}`;
          return res.status(200).json({ ok: true, imageUrl: url });
        }

        case "saveDiaryEntry": {
          const className = assertClassName(body.className);
          const title = assertString(body.title, "Diary title", 1, 150);
          const diaryType = body.diaryType;
          if (diaryType !== "TEXT" && diaryType !== "IMAGE") {
            throw new HttpError(400, "Invalid diary type.");
          }
          const content = assertOptionalString(body.content, "Diary content", 5000);
          const imageUrl = assertOptionalString(body.imageUrl, "Image URL", 1000);
          const additionalNotes = assertOptionalString(body.additionalNotes, "Additional notes", 2000);
          const date = assertString(body.date, "Date", 1, 30);

          if (diaryType === "TEXT" && content.length === 0) {
            throw new HttpError(400, "Diary content is required.");
          }
          if (diaryType === "IMAGE" && imageUrl.length === 0) {
            throw new HttpError(400, "Diary image URL is required.");
          }

          if (body.existingId) {
            const docId = assertDocId(body.existingId, "diary ID");
            const updates = {
              className,
              title,
              diaryType,
              content,
              additionalNotes,
              date,
              updatedAt: FieldValue.serverTimestamp(),
            };
            if (imageUrl) updates.imageUrl = imageUrl;
            await db.collection("diary").doc(docId).update(updates);
            return res.status(200).json({ ok: true, id: docId });
          } else {
            const ref = db.collection("diary").doc();
            const payload = {
              className,
              title,
              diaryType,
              content,
              additionalNotes,
              date,
              authorUid,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            };
            if (imageUrl) payload.imageUrl = imageUrl;
            await ref.set(payload);
            return res.status(200).json({ ok: true, id: ref.id });
          }
        }

        case "deleteDiaryEntry": {
          const docId = assertDocId(body.id, "diary ID");
          await db.collection("diary").doc(docId).delete();
          return res.status(200).json({ ok: true });
        }

        case "saveTestSchedule": {
          const className = assertClassName(body.className);
          const subjectName = assertString(body.subjectName, "Subject name", 1, 100);
          const testDate = assertString(body.testDate, "Test date", 1, 30);
          const syllabus = assertString(body.syllabus, "Test syllabus", 1, 3000);

          if (body.existingId) {
            const docId = assertDocId(body.existingId, "test schedule ID");
            await db.collection("testSchedules").doc(docId).update({
              className,
              subjectName,
              testDate,
              syllabus,
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: docId });
          } else {
            const ref = db.collection("testSchedules").doc();
            await ref.set({
              className,
              subjectName,
              testDate,
              syllabus,
              authorUid,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: ref.id });
          }
        }

        case "deleteTestSchedule": {
          const docId = assertDocId(body.id, "test schedule ID");
          await db.collection("testSchedules").doc(docId).delete();
          return res.status(200).json({ ok: true });
        }

        case "saveSyllabus": {
          const className = assertClassName(body.className);
          const subjectName = assertString(body.subjectName, "Subject name", 1, 100);
          const title = assertString(body.title, "Syllabus title", 1, 150);
          const content = assertString(body.content, "Syllabus content", 1, 8000);

          if (body.existingId) {
            const docId = assertDocId(body.existingId, "syllabus ID");
            await db.collection("syllabus").doc(docId).update({
              className,
              subjectName,
              title,
              content,
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: docId });
          } else {
            const ref = db.collection("syllabus").doc();
            await ref.set({
              className,
              subjectName,
              title,
              content,
              authorUid,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: ref.id });
          }
        }

        case "deleteSyllabus": {
          const docId = assertDocId(body.id, "syllabus ID");
          await db.collection("syllabus").doc(docId).delete();
          return res.status(200).json({ ok: true });
        }

        case "publishResultBatch": {
          const className = assertClassName(body.className);
          const subjectName = assertString(body.subjectName, "Subject name", 1, 100);
          const examName = assertString(body.examName, "Exam name", 1, 120);
          const examDate = assertString(body.examDate, "Exam date", 1, 30);
          const maximumMarks = assertNumber(body.maximumMarks, "Maximum marks", 0.0001, 100000);
          const published = Boolean(body.published);

          if (!Array.isArray(body.rows) || body.rows.length === 0 || body.rows.length > 200) {
            throw new HttpError(400, "Provide between 1 and 200 student rows.");
          }

          const batch = db.batch();
          for (const row of body.rows) {
            if (!row || typeof row !== "object") {
              throw new HttpError(400, "Invalid student result row.");
            }
            const studentName = assertString(row.studentName, "Student name", 1, 120);
            const obtainedMarks = assertNumber(row.obtainedMarks, "Obtained marks", 0, maximumMarks);
            const percentage = Math.round((obtainedMarks / maximumMarks) * 10000) / 100;
            const docRef = db.collection("results").doc();
            batch.set(docRef, {
              className,
              subjectName,
              examName,
              examDate,
              studentName,
              obtainedMarks,
              maximumMarks,
              percentage,
              published,
              authorUid,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          }
          await batch.commit();
          return res.status(200).json({ ok: true });
        }

        case "updateResultRecord": {
          const docId = assertDocId(body.resultId, "result ID");
          const className = assertClassName(body.className);
          const subjectName = assertString(body.subjectName, "Subject name", 1, 100);
          const examName = assertString(body.examName, "Exam name", 1, 120);
          const examDate = assertString(body.examDate, "Exam date", 1, 30);
          const studentName = assertString(body.studentName, "Student name", 1, 120);
          const maximumMarks = assertNumber(body.maximumMarks, "Maximum marks", 0.0001, 100000);
          const obtainedMarks = assertNumber(body.obtainedMarks, "Obtained marks", 0, maximumMarks);
          const percentage = Math.round((obtainedMarks / maximumMarks) * 10000) / 100;
          const published = Boolean(body.published);

          await db.collection("results").doc(docId).update({
            className,
            subjectName,
            examName,
            examDate,
            studentName,
            obtainedMarks,
            maximumMarks,
            percentage,
            published,
            updatedAt: FieldValue.serverTimestamp(),
          });
          return res.status(200).json({ ok: true, id: docId });
        }

        case "deleteResultRecord": {
          const docId = assertDocId(body.id, "result ID");
          await db.collection("results").doc(docId).delete();
          return res.status(200).json({ ok: true });
        }

        case "saveNote": {
          const className = assertClassName(body.className);
          const subjectName = assertString(body.subjectName, "Subject name", 1, 100);
          const title = assertString(body.title, "Note title", 1, 150);
          const content = assertString(body.content, "Note content", 1, 10000);
          const date = assertString(body.date, "Upload date", 1, 30);

          if (body.existingId) {
            const docId = assertDocId(body.existingId, "note ID");
            await db.collection("notes").doc(docId).update({
              className,
              subjectName,
              title,
              content,
              date,
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: docId });
          } else {
            const ref = db.collection("notes").doc();
            await ref.set({
              className,
              subjectName,
              title,
              content,
              date,
              authorUid,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
            return res.status(200).json({ ok: true, id: ref.id });
          }
        }

        case "deleteNote": {
          const docId = assertDocId(body.id, "note ID");
          await db.collection("notes").doc(docId).delete();
          return res.status(200).json({ ok: true });
        }

        default:
          return res.status(400).json({ error: "Unsupported teacher action." });
      }
    } catch (error) {
      if (error instanceof HttpError) {
        return res.status(error.status).json({ error: error.message });
      }
      logger.error("teacherApi operation failed", { action, message: error?.message });
      return res.status(500).json({ error: "Server write failed. Please try again." });
    }
  }
);
