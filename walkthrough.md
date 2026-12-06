# Security Summary

**Reviewed Files**: 26
**Issues Resolved**: 3

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Sensitive Error Logging | `app/src/main/java/com/example/data/FirestoreErrorHandler.kt` | 31 | Firestore failure logs wrote user email addresses and authentication provider details to device logcat even in release builds. | Medium | Fixed | Removed email PII from error logs and restricted detailed UID diagnostics to debug builds (`BuildConfig.DEBUG`). |
| Unconfigured Backup Exclusions | `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml` | 1 | Cloud backup and device-transfer rule files contained only commented placeholders while `android:allowBackup="true"` was enabled, allowing local preferences and cached databases to be backed up by default. | Medium | Fixed | Added explicit `<exclude>` directives for `sharedpref`, `database`, and `no_backup` domains in both XML rule files. |
| Unused Large Dependency Surface | `app/build.gradle.kts` | 94 | `material-icons-core` and `material-icons-extended` were still compiled into the APK despite zero usages after migrating to `LucideIcons`, inflating DEX size. | Low | Fixed | Commented out both unused Material Icon dependencies to reduce APK size and unnecessary bytecode surface. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Cloud Database Access Control | `firestore.rules` | Uses default-deny rules; public Student reads are restricted (only `published == true` results are readable), and all teacher creates/updates/deletes require a verified Firebase Auth Google session (`isTeacher()` / `isAdmin()`) with strict field-level validation. |
| Cloud Storage Access Control | `storage.rules` | Diary image uploads require verified admin authentication, enforce a 5 MB file size limit, and restrict content types to `image/*`. |
| Media Selection Privacy | `app/src/main/java/com/example/ui/screens/TeacherManagePart1Screens.kt` | Uses the zero-permission Android Photo Picker (`PickVisualMedia`) instead of broad `READ_EXTERNAL_STORAGE` or `READ_MEDIA_IMAGES` permissions. |
| Notification Permissions | `app/src/main/java/com/example/ui/screens/StudentDashboardScreen.kt` | Requests `POST_NOTIFICATIONS` explicitly at runtime on Android 13+ and handles granted/denied states gracefully. |
| Cloud Function Input Hygiene | `functions/index.js` | Sanitizes FCM topic segments with a strict alphanumeric regex and bounds notification title/body lengths before dispatching pushes. |
| Dynamic Code & Cleartext Safety | `app/src/main/AndroidManifest.xml`, `app/src/main/java/` | Zero dynamic code loading (`DexClassLoader`), zero shell command execution, zero WebView JavaScript bridges, and zero cleartext `http://` endpoints. |

## PoC Verification

### Sensitive Email PII Exposure in Device Logs

#### Summary
| Field | Value |
|---|---|
| Issue Type | Sensitive Data Exposure in Logs |
| Impact | Medium |
| Affected File | `app/src/main/java/com/example/data/FirestoreErrorHandler.kt:19` |
| Test Scenario | A `FirebaseFirestoreException` (`PERMISSION_DENIED`) is caught during a write to `announcements` while a signed-in user session exists on a release build (`BuildConfig.DEBUG == false`). |

#### How It Was Fixed
Removed email fields from `handleFirestoreError` completely and gated detailed UID/JSON logging behind `BuildConfig.DEBUG`, emitting only the operation type, collection path, and Firestore error code in release builds.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | A failed write invokes `handleFirestoreError(e, OperationType.CREATE, "announcements")` in `SchoolRepository.kt`. | Error enters handler |
| 2 | `FirestoreErrorHandler.kt` checks `BuildConfig.DEBUG` before constructing `providerInfoList` and `authInfoJson`. | Email fields are never serialized |
| 3 | In non-debug builds, `Log.w` logs only `Firestore create failed (PERMISSION_DENIED) at announcements`. | **Handled Safely** |

#### Conclusion
**Fix Verified** - Teacher email addresses and account identifiers are no longer exposed in production logcat output.

### Unscoped Cloud Backup of Local Preferences & Cache

#### Summary
| Field | Value |
|---|---|
| Issue Type | Unprotected Local Storage Backup |
| Impact | Medium |
| Affected File | `app/src/main/res/xml/data_extraction_rules.xml:1` |
| Test Scenario | Android Auto Backup or device-to-device transfer runs while `android:allowBackup="true"` is configured in `AndroidManifest.xml`. |

#### How It Was Fixed
Populated `backup_rules.xml` and `data_extraction_rules.xml` (`<cloud-backup>` and `<device-transfer>`) with explicit `<exclude>` rules for `sharedpref`, `database`, and `no_backup`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Android backup agent reads `android:fullBackupContent` and `android:dataExtractionRules` from `AndroidManifest.xml`. | Rules loaded |
| 2 | `<exclude>` rules match `sharedpref`, `database`, and `no_backup` domains. | Local cache and preference files excluded |
| 3 | Backup transfer completes without copying local preferences or Firestore/Auth caches. | **Handled Safely** |

#### Conclusion
**Fix Verified** - Local app preferences and cached database/auth directories are excluded from unencrypted cloud backups and device transfers.
