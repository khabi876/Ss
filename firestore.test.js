const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_1";
const TEACHER_UID = "teacher_uid_2";
const STUDENT_UID = "random_user_3";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "malikkhubaib702@gmail.com",
    email_verified: true,
  });
}

function unverifiedEmailAdminSpoofContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: "malikkhubaib702@gmail.com",
    email_verified: false,
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Public Student Panel reads succeed without auth, while writes fail", async () => {
  const now = new Date(Date.now() - 2000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("announcements").doc("ann_1").set({
      title: "Winter Timing",
      message: "School starts at 8:30 AM.",
      targetClass: "All Classes",
      date: "2026-11-29",
      notifyStudents: true,
      authorUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("results").doc("res_pub").set({
      className: "Tenth",
      subjectName: "Mathematics",
      examName: "Midterm",
      examDate: "2026-11-20",
      studentName: "Ayesha",
      obtainedMarks: 92,
      maximumMarks: 100,
      percentage: 92,
      published: true,
      authorUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("results").doc("res_draft").set({
      className: "Tenth",
      subjectName: "Mathematics",
      examName: "Midterm",
      examDate: "2026-11-20",
      studentName: "Bilal",
      obtainedMarks: 80,
      maximumMarks: 100,
      percentage: 80,
      published: false,
      authorUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(unauthDb.collection("announcements").get());
  await assertSucceeds(
    unauthDb.collection("results").where("className", "==", "Tenth").where("published", "==", true).get()
  );
  // Unpublished result must be denied to unauthenticated students
  await assertFails(unauthDb.collection("results").doc("res_draft").get());
  await assertFails(unauthDb.collection("results").where("className", "==", "Tenth").get());

  // Unauthenticated writes must always fail
  await assertFails(
    unauthDb.collection("announcements").doc("ann_bad").set({
      title: "Fake",
      message: "Fake",
      targetClass: "All Classes",
      date: "2026-11-29",
      notifyStudents: true,
      authorUid: "someone",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Email spoofing & unauthorized user writes are rejected", async () => {
  const now = new Date(Date.now() - 2000);
  const spoofDb = unverifiedEmailAdminSpoofContext().firestore();
  await assertFails(
    spoofDb.collection("announcements").doc("ann_spoof").set({
      title: "Spoof",
      message: "Should fail",
      targetClass: "All Classes",
      date: "2026-11-29",
      notifyStudents: true,
      authorUid: "spoof_uid",
      createdAt: now,
      updatedAt: now,
    })
  );

  const studentDb = testEnv.authenticatedContext(STUDENT_UID, { email: "student@example.com", email_verified: true }).firestore();
  await assertFails(
    studentDb.collection("notes").doc("note_1").set({
      className: "Ninth",
      subjectName: "Physics",
      title: "Ch 1",
      content: "Notes",
      date: "2026-11-29",
      authorUid: STUDENT_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authorized teacher CRUD across all 7 collections mirrors Kotlin payloads", async () => {
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);
  const adminDb = adminContext().firestore();

  // Register a second teacher role via admin
  await assertSucceeds(
    adminDb.collection("teachers").doc(TEACHER_UID).set({
      displayName: "Mr. Tariq",
      active: true,
      createdAt: created,
    })
  );

  const teacherDb = testEnv.authenticatedContext(TEACHER_UID, {
    email: "teacher@school.edu",
    email_verified: true,
  }).firestore();

  // 1. Announcements create + partial update + reject ghost field
  await assertSucceeds(
    teacherDb.collection("announcements").doc("ann_1").set({
      title: "PTM Notice",
      message: "Parent teacher meeting on Saturday.",
      targetClass: "All Classes",
      date: "2026-11-29",
      notifyStudents: true,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    teacherDb.collection("announcements").doc("ann_1").update({
      title: "PTM Rescheduled",
      updatedAt: updated,
    })
  );
  await assertFails(
    teacherDb.collection("announcements").doc("ann_shadow").set({
      id: "ann_shadow",
      title: "Bad",
      message: "Has @DocumentId field",
      targetClass: "All Classes",
      date: "2026-11-29",
      notifyStudents: true,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  const expiresIn1Day = new Date(Date.now() + 24 * 60 * 60 * 1000);
  const expiresIn7Days = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000);

  // 2. Attendance
  await assertSucceeds(
    teacherDb.collection("attendance").doc("One_2026-11-29").set({
      className: "One",
      date: "2026-11-29",
      absentStudents: ["Ali Raza", "Sara Khan"],
      expiryDays: 1,
      expiresAt: expiresIn1Day,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    teacherDb.collection("attendance").doc("BadClass_2026-11-29").set({
      className: "Eleventh",
      date: "2026-11-29",
      absentStudents: [],
      expiryDays: 1,
      expiresAt: expiresIn1Day,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    teacherDb.collection("attendance").doc("BadExpiry_0").set({
      className: "One",
      date: "2026-11-29",
      absentStudents: [],
      expiryDays: 0,
      expiresAt: expiresIn1Day,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    teacherDb.collection("attendance").doc("MissingExpiry").set({
      className: "One",
      date: "2026-11-29",
      absentStudents: [],
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 3. Diary (TEXT without imageUrl, and IMAGE with imageUrl)
  await assertSucceeds(
    teacherDb.collection("diary").doc("diary_text").set({
      className: "Play",
      title: "Alphabet Practice",
      diaryType: "TEXT",
      content: "Trace letters A to E.",
      additionalNotes: "Bring colored pencils.",
      date: "2026-11-29",
      expiryDays: 1,
      expiresAt: expiresIn1Day,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    teacherDb.collection("diary").doc("diary_img").set({
      className: "Nursery",
      title: "Board Photo",
      diaryType: "IMAGE",
      content: "",
      imageUrl: "https://firebasestorage.googleapis.com/example.jpg",
      additionalNotes: "Revise page 4.",
      date: "2026-11-29",
      expiryDays: 7,
      expiresAt: expiresIn7Days,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    teacherDb.collection("diary").doc("diary_bad_expiry").set({
      className: "Play",
      title: "Invalid Expiry",
      diaryType: "TEXT",
      content: "Should fail",
      additionalNotes: "",
      date: "2026-11-29",
      expiryDays: 500,
      expiresAt: expiresIn7Days,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 4. Test Schedules
  await assertSucceeds(
    teacherDb.collection("testSchedules").doc("test_1").set({
      className: "Pre-Ninth",
      subjectName: "Biology",
      testDate: "2026-12-05",
      syllabus: "Chapter 1 and 2",
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 5. Syllabus
  await assertSucceeds(
    teacherDb.collection("syllabus").doc("syl_1").set({
      className: "Ninth",
      subjectName: "Chemistry",
      title: "First Term Syllabus",
      content: "Chapters 1 to 4",
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 6. Results (valid and invalid marks)
  await assertSucceeds(
    teacherDb.collection("results").doc("res_1").set({
      className: "Tenth",
      subjectName: "English",
      examName: "Monthly Test",
      examDate: "2026-11-25",
      studentName: "Hamza",
      obtainedMarks: 45,
      maximumMarks: 50,
      percentage: 90,
      published: true,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    teacherDb.collection("results").doc("res_invalid").set({
      className: "Tenth",
      subjectName: "English",
      examName: "Monthly Test",
      examDate: "2026-11-25",
      studentName: "Hamza",
      obtainedMarks: 60,
      maximumMarks: 50,
      percentage: 120,
      published: true,
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  // 7. Notes
  await assertSucceeds(
    teacherDb.collection("notes").doc("note_1").set({
      className: "Seven",
      subjectName: "Science",
      title: "Force and Motion",
      content: "Key definitions and formulas.",
      date: "2026-11-29",
      authorUid: TEACHER_UID,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(teacherDb.collection("notes").doc("note_1").delete());
});

test("Different teachers with any verified Google account can self-enroll permanently and collaborate", async () => {
  const created = new Date(Date.now() - 4000);
  const updated = new Date(Date.now() - 1000);

  const teacherAId = "google_teacher_a";
  const teacherBId = "google_teacher_b";

  const teacherADb = testEnv.authenticatedContext(teacherAId, {
    email: "teacher.ayesha@gmail.com",
    email_verified: true,
  }).firestore();

  const teacherBDb = testEnv.authenticatedContext(teacherBId, {
    email: "teacher.bilal@yahoo.com",
    email_verified: true,
  }).firestore();

  // Unverified user cannot enroll themselves as teacher
  const unverifiedDb = testEnv.authenticatedContext("unverified_uid", {
    email: "unverified@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    unverifiedDb.collection("teachers").doc("unverified_uid").set({
      displayName: "Unverified",
      active: true,
      createdAt: created,
    })
  );

  // Teacher A cannot enroll with active: false or enroll another UID
  await assertFails(
    teacherADb.collection("teachers").doc(teacherAId).set({
      displayName: "Ms. Ayesha",
      active: false,
      createdAt: created,
    })
  );
  await assertFails(
    teacherADb.collection("teachers").doc(teacherBId).set({
      displayName: "Mr. Bilal",
      active: true,
      createdAt: created,
    })
  );

  // Teacher A and Teacher B each self-enroll with their own Google account
  await assertSucceeds(
    teacherADb.collection("teachers").doc(teacherAId).set({
      displayName: "Ms. Ayesha",
      active: true,
      createdAt: created,
    })
  );
  await assertSucceeds(
    teacherBDb.collection("teachers").doc(teacherBId).set({
      displayName: "Mr. Bilal",
      active: true,
      createdAt: created,
    })
  );

  // Teacher A creates an announcement; Teacher B can also create and update school announcements
  await assertSucceeds(
    teacherADb.collection("announcements").doc("ann_teacher_a").set({
      title: "Morning Assembly",
      message: "Assembly starts at 8:00 AM sharp.",
      targetClass: "All Classes",
      date: "2026-12-01",
      notifyStudents: true,
      authorUid: teacherAId,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    teacherBDb.collection("announcements").doc("ann_teacher_a").update({
      title: "Morning Assembly Updated",
      updatedAt: updated,
    })
  );

  // Admin can deactivate a teacher and deactivated teacher cannot write or re-enable themselves
  const adminDb = adminContext().firestore();
  await assertSucceeds(
    adminDb.collection("teachers").doc(teacherBId).update({
      active: false,
    })
  );
  await assertFails(
    teacherBDb.collection("teachers").doc(teacherBId).update({
      active: true,
    })
  );
  await assertFails(
    teacherBDb.collection("announcements").doc("ann_teacher_b").set({
      title: "Blocked",
      message: "Should fail after deactivation",
      targetClass: "All Classes",
      date: "2026-12-01",
      notifyStudents: true,
      authorUid: teacherBId,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Diary PDF, Note PDF, and Result Sheet PDFs follow strict validation and student privacy", async () => {
  const created = new Date(Date.now() - 4000);
  const teacherId = "pdf_teacher_1";
  const teacherDb = testEnv.authenticatedContext(teacherId, {
    email: "pdf.teacher@gmail.com",
    email_verified: true,
  }).firestore();
  const studentDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    teacherDb.collection("teachers").doc(teacherId).set({
      displayName: "Ms. Sana",
      active: true,
      createdAt: created,
    })
  );

  const expiresIn1Day = new Date(Date.now() + 24 * 60 * 60 * 1000);

  // Diary PDF
  await assertSucceeds(
    teacherDb.collection("diary").doc("diary_pdf_1").set({
      className: "Ten".replace("Ten", "Tenth"),
      title: "Weekend Homework PDF",
      diaryType: "PDF",
      content: "",
      pdfUrl: "https://firebasestorage.googleapis.com/diary.pdf",
      pdfFileName: "homework.pdf",
      additionalNotes: "Solve questions 1-5",
      date: "2026-12-06",
      expiryDays: 1,
      expiresAt: expiresIn1Day,
      authorUid: teacherId,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Note with PDF and empty text succeeds; empty text without PDF fails
  await assertSucceeds(
    teacherDb.collection("notes").doc("note_pdf_1").set({
      className: "Ninth",
      subjectName: "Physics",
      title: "Chapter 3 PDF Notes",
      content: "",
      pdfUrl: "https://firebasestorage.googleapis.com/physics_ch3.pdf",
      pdfFileName: "physics_ch3.pdf",
      date: "2026-12-06",
      authorUid: teacherId,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    teacherDb.collection("notes").doc("note_empty_bad").set({
      className: "Ninth",
      subjectName: "Physics",
      title: "Empty Note",
      content: "",
      date: "2026-12-06",
      authorUid: teacherId,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Result PDFs: published visible to students, draft hidden from students
  await assertSucceeds(
    teacherDb.collection("resultPdfs").doc("rpdf_pub").set({
      className: "Tenth",
      examName: "Final Term",
      subjectName: "All Subjects",
      examDate: "2026-12-05",
      pdfUrl: "https://firebasestorage.googleapis.com/final_result.pdf",
      pdfFileName: "final_result.pdf",
      published: true,
      authorUid: teacherId,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    teacherDb.collection("resultPdfs").doc("rpdf_draft").set({
      className: "Tenth",
      examName: "Final Draft",
      subjectName: "Mathematics",
      examDate: "2026-12-05",
      pdfUrl: "https://firebasestorage.googleapis.com/draft.pdf",
      pdfFileName: "draft.pdf",
      published: false,
      authorUid: teacherId,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    studentDb.collection("resultPdfs").where("className", "==", "Tenth").where("published", "==", true).get()
  );
  await assertFails(studentDb.collection("resultPdfs").doc("rpdf_draft").get());
  await assertFails(studentDb.collection("resultPdfs").where("className", "==", "Tenth").get());
  await assertFails(studentDb.collection("resultPdfs").doc("rpdf_pub").delete());
});

test("Firestore cloud media files and chunks enforce teacher writes, 20 MB cap, and student get-only reads", async () => {
  const created = new Date(Date.now() - 4000);
  const teacherId = "media_teacher_1";
  const teacherDb = testEnv.authenticatedContext(teacherId, {
    email: "media.teacher@gmail.com",
    email_verified: true,
  }).firestore();
  const studentDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    teacherDb.collection("teachers").doc(teacherId).set({
      displayName: "Mr. Bilal",
      active: true,
      createdAt: created,
    })
  );

  const mediaId = "9f1d2e3a-4b5c-6d7e-8f90-1234567890ab";
  const mediaRef = teacherDb.collection("mediaFiles").doc(mediaId);

  // Teacher can write ordered chunks + metadata header up to 20 MB
  await assertSucceeds(
    mediaRef.collection("chunks").doc("0").set({
      index: 0,
      data: "JVBERi0xLjQK",
      authorUid: teacherId,
    })
  );
  await assertSucceeds(
    mediaRef.set({
      fileName: "physics_notes.pdf",
      mimeType: "application/pdf",
      totalBytes: 20 * 1024 * 1024,
      chunkCount: 1,
      folder: "notes_pdfs",
      className: "Ninth",
      authorUid: teacherId,
      createdAt: created,
    })
  );

  // Teacher can reference firestore-media:// in diary, notes, and resultPdfs
  await assertSucceeds(
    teacherDb.collection("notes").doc("note_cloud_pdf").set({
      className: "Ninth",
      subjectName: "Physics",
      title: "Cloud Fallback PDF",
      content: "",
      pdfUrl: `firestore-media://${mediaId}`,
      pdfFileName: "physics_notes.pdf",
      date: "2026-12-07",
      authorUid: teacherId,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Student can read specific media doc & list its chunks, but cannot enumerate /mediaFiles or write
  await assertSucceeds(studentDb.collection("mediaFiles").doc(mediaId).get());
  await assertSucceeds(
    studentDb.collection("mediaFiles").doc(mediaId).collection("chunks").orderBy("index").get()
  );
  await assertFails(studentDb.collection("mediaFiles").get());
  await assertFails(
    studentDb.collection("mediaFiles").doc("fake_media_id").set({
      fileName: "bad.pdf",
      mimeType: "application/pdf",
      totalBytes: 100,
      chunkCount: 1,
      folder: "notes_pdfs",
      className: "Ninth",
      authorUid: teacherId,
      createdAt: created,
    })
  );

  // Exceeding 20 MB cap or uploading disallowed MIME type fails
  await assertFails(
    teacherDb.collection("mediaFiles").doc("oversize_media_1").set({
      fileName: "huge.pdf",
      mimeType: "application/pdf",
      totalBytes: 20 * 1024 * 1024 + 1,
      chunkCount: 46,
      folder: "result_pdfs",
      className: "Tenth",
      authorUid: teacherId,
      createdAt: created,
    })
  );
  await assertFails(
    teacherDb.collection("mediaFiles").doc("bad_mime_1").set({
      fileName: "script.exe",
      mimeType: "application/x-msdownload",
      totalBytes: 1024,
      chunkCount: 1,
      folder: "notes_pdfs",
      className: "Ninth",
      authorUid: teacherId,
      createdAt: created,
    })
  );
});



