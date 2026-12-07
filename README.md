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

