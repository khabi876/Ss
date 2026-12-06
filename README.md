# Saqib Public High School — Android Application

Official Android application for **Saqib Public High School**, built with Kotlin, Jetpack Compose (Material 3), Firebase Cloud Firestore (real-time updates), Firebase Authentication (Google Sign-In via Jetpack Credential Manager), and Firebase Storage (diary image uploads).

---

## Features

- **Opening Portal Selection**: Clean light-theme entry screen with **Teacher Panel** and **Student Panel** buttons.
- **Student Panel (No Login Required)**:
  1. **Announcements** (newest first, school-wide & class-specific)
  2. **Attendance** (13 classes, class-wise absent student list & date, `"Attendance not uploaded yet."` empty state)
  3. **Diary** (text diary, uploaded image diary with in-app fullscreen viewer, additional notes)
  4. **Test Schedules** (upcoming & previous tests sorted by date, `"No test scheduled."` empty state)
  5. **Syllabus** (subject-wise organized syllabus, independent of Test Schedules)
  6. **Results** (published results only, grouped by subject & exam with percentage calculation)
  7. **Notes** (class & subject-wise readable study notes)
- **Teacher Panel**:
  - Protected by an initial development passcode gate (`admin123`, verified via salted SHA-256 digest via `TeacherAccessGate` so it can be replaced with server-side teacher accounts) plus **Google Sign-In** for authorized Firebase writes.
  - Full create, edit, and delete management for all 7 modules.
- **Standardized School Classes**:
  `Play`, `Nursery`, `Prep`, `One`, `Two`, `Three`, `Four`, `Five`, `Six`, `Seven`, `Pre-Ninth`, `Ninth`, `Tenth`.

---

## 1. Opening the Project in Android Studio

1. Clone or download the repository.
2. Open **Android Studio** (Ladybug / Meerkat or newer with JDK 17).
3. Select **File > Open** and choose the repository root directory.
4. Wait for Gradle Sync to finish.

---

## 2. Configuring Firebase

### A. Create / Select a Firebase Project
1. Go to the [Firebase Console](https://console.firebase.google.com/).
2. Create a Firebase project (or select your existing project).
3. Add an **Android app** with package name matching `applicationId` in `app/build.gradle.kts` (`com.aistudio.saqibschool.mqtzkp`).
4. Register your **SHA-1** and **SHA-256** signing certificate fingerprints in **Project Settings > Your Apps** (required for Google Sign-In).

### B. Add `google-services.json`
1. Download `google-services.json` from Firebase Console.
2. Place it inside `app/google-services.json`.
3. Ensure `app/src/main/res/values/firebase_applet_config.xml` contains your provisioned Firestore database ID (`firestore_database_id`).

### C. Configure Cloud Firestore & Security Rules
1. In Firebase Console, enable **Cloud Firestore**.
2. Collections used by the app (see `firebase-blueprint.json`):
   - `announcements`
   - `attendance`
   - `diary`
   - `testSchedules`
   - `syllabus`
   - `results`
   - `notes`
   - `teachers` (map of authorized teacher Firebase Auth UIDs with `{ displayName, active, createdAt }`)
3. Deploy the rules from `firestore.rules` using Firebase CLI:
   ```bash
   firebase deploy --only firestore:rules
   ```
   To run the automated Firestore rules test suite locally against the emulator:
   ```bash
   firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
   ```

### D. Configure Firebase Storage (for Image Diary Uploads)
1. In Firebase Console, open **Build > Storage** and click **Get Started**.
2. Deploy `storage.rules` using Firebase CLI:
   ```bash
   firebase deploy --only storage
   ```
3. Teachers select images using the zero-permission Android Photo Picker (`PickVisualMedia`); images are uploaded to `diary_images/{className}/` and only the download URL is stored in Firestore.

### E. Enable Google Sign-In
1. In Firebase Console, go to **Authentication > Sign-in method** and enable **Google**.
2. Add authorized teacher UIDs to `/teachers/{uid}` in Firestore (`active: true`) or sign in as the configured admin account.

### F. Firebase Cloud Messaging (FCM) & Announcement Push Notifications
The app integrates **Firebase Cloud Messaging** (`SchoolMessagingService` & `NotificationHelper`) and includes a Cloud Function in `functions/index.js`:
- Students opening the **Student Panel** are subscribed to the school-wide topic (`school_announcements`) and all 13 class topics (`class_play`, `class_nursery`, ..., `class_tenth`). On Android 13+, the app prompts for `POST_NOTIFICATIONS` permission.
- Teachers can toggle **Notify Students (FCM Push)** when publishing an announcement.
- The Cloud Function `notifyStudentsOnAnnouncementCreated` triggers whenever a document is created in `announcements/{announcementId}` on the provisioned Firestore database (`ai-studio-android-saqibpub-5070705a-5e51-4d48-813f-95b21ce5090e`) and sends an FCM topic message when `notifyStudents` is `true`.

To deploy the Cloud Function (requires the Firebase **Blaze** plan):
```bash
cd functions
npm install
firebase deploy --only functions
```
Ensure **Firebase Cloud Messaging API (V1)** is enabled in your Google Cloud / Firebase project.

### G. Firestore Offline Persistence & Automatic Sync
- `SchoolFirestoreProvider` enables `PersistentCacheSettings` with unlimited local disk cache on the provisioned Firestore instance.
- `ConnectivityMonitor` watches network state (`ConnectivityManager`) and pairs with Firestore `MetadataChanges.INCLUDE` snapshots.
- Both Student and Teacher screens display a clear **Offline Mode** / **Syncing Queued Updates** banner when disconnected or syncing.
- Teacher edits made offline are saved locally, marked with a **Pending sync** badge, and automatically uploaded to Firestore once internet connectivity returns. (Image uploads for Photo Diary require an active internet connection.)

---

## 3. Building the APK Locally

### Using Android Studio
- Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
- Output path: `app/build/outputs/apk/debug/app-debug.apk`.

### Using Command Line
```bash
# If Gradle wrapper script is generated:
./gradlew assembleDebug

# Or with system Gradle 9.3.1+:
gradle assembleDebug
```

---

## 4. GitHub Actions APK Build & Download

The workflow in `.github/workflows/build.yml` runs automatically on every `push` to `main`, `pull_request` targeting `main`, and manual `workflow_dispatch`.

### Required GitHub Secret (if `app/google-services.json` is not committed)
- `GOOGLE_SERVICES_JSON` (or `GOOGLE_SERVICES_JSON_BASE64`): Contents of `app/google-services.json` (raw JSON or base64-encoded).

### Downloading the Debug APK
1. Push your repository to GitHub (`main` branch).
2. Open your repository on GitHub and click the **Actions** tab.
3. Select the **Build Android APK** workflow (or click **Run workflow** manually).
4. Once the job finishes, scroll down to **Artifacts** and download **`Saqib-Public-High-School-APK`**.

### Optional Signed Release APK with GitHub Secrets
Never commit `.jks` keystores, passwords, or service account keys to GitHub. To build a signed release APK in CI (`Saqib-Public-High-School-Release-APK`):
1. Encode your upload keystore (with alias `upload`, matching `signingConfigs.release` in `app/build.gradle.kts`): `base64 -w 0 my-upload-key.jks`
2. Add GitHub Repository Secrets (**Settings > Secrets and variables > Actions**):
   - `ANDROID_KEYSTORE_BASE64`
   - `ANDROID_KEYSTORE_PASSWORD`
   - `ANDROID_KEY_ALIAS` (expected: `upload`)
   - `ANDROID_KEY_PASSWORD`
3. Run the **Build Android APK** workflow; when all required release secrets are present, `app/build/outputs/apk/release/app-release.apk` is built, verified with `apksigner`, and uploaded automatically.
