# FindIt — Smart Lost & Found

FindIt (`com.findit.app`) is an offline-first, multi-user Android application for reporting lost and found items, discovering explainable smart matches, verifying ownership through two-party recovery workflows, and receiving real-time notifications.

---

## 1. Project Overview

FindIt solves the campus and community lost-and-found coordination problem with a privacy-first, offline-capable architecture:

- All UI screens read directly from a local Room SQLite database so browsing, searching, creating, and editing reports work immediately even without internet access.
- When Firebase is configured (`app/google-services.json`), authenticated users synchronize reports, photos, recovery requests, notifications, and match preferences with Cloud Firestore and Firebase Storage, with WorkManager retrying offline changes automatically.
- When Firebase is not configured (or when using **Guest Demo**), FindIt operates safely in local mode without crashing or leaking guest data to the cloud.

---

## 2. Main Features

- **Authentication & Session Management**
  - Email/password registration and login with inline validation and password-strength evaluation.
  - Password reset email support via Firebase Authentication.
  - Salted bcrypt (`cost = 12`) hashing for local fallback accounts (`AuthServiceImpl`) and verified local-to-Firebase account migration (`HybridAuthService` transfers local records only after verifying the local password hash).
  - Persistent 30-day session restoration and clean logout cleanup (clears session state and unregisters the active FCM device token).
  - Isolated **Guest Demo** mode with two local demo personas (`Alex (Guest Demo)` and `Sam (Demo User 2)`) for single-device demonstration.
- **Lost & Found Reporting**
  - Create, edit, resolve/reopen, and delete Lost and Found reports with categories, location, event date, identifying characteristics, optional reward (Lost items), and compressed JPEG photos (max 1600px in app-private storage).
  - Home dashboard with quick actions, open report counts, sync status badge, category chips, and live search.
  - Explore feed with Lost/Found segmented filtering, category chips, Open/Resolved status filters, and keyword search across title, description, and location.
  - My Reports screen scoped strictly to the active user's submissions.
- **Smart Matching (`ReportMatchingEngine`)**
  - Pure Kotlin, deterministic, explainable scoring engine pairing `OPEN` Lost and Found reports across different owners.
  - Evaluates category compatibility, title/description keyword overlap, identifying characteristics, color/brand attributes, date proximity, and location overlap.
  - Produces match levels (`STRONG` ≥ 70, `POSSIBLE` ≥ 45, `LOW` ≥ 30) and human-readable explanation reasons, with per-user match dismissal.
- **Two-Party Recovery & Ownership Verification**
  - Claimants submit recovery requests with an ownership explanation and **private verification details** visible only to the requester and the item reporter.
  - Self-claims and self-approvals are blocked both client-side and in Firestore rules.
  - Two-party handover completion: reporter approves (`PENDING -> APPROVED`), reporter confirms return (`reporterConfirmedRecovery`), requester acknowledges receipt (`requesterAcknowledgedRecovery`), and only when both confirm does the request become `COMPLETED` and the parent report become `RESOLVED`.
- **Notifications & Alerts**
  - Recipient-isolated in-app notifications for potential matches, new recovery requests, approvals, rejections, handover updates, item recovery completion, and report status changes.
  - Duplicate event suppression via `(recipientId, eventKey)` unique indexing, unread badge counts, mark-read / mark-all-read, and clear-all confirmation.
  - Per-user **Match & Recovery Alerts** toggle and **System / Light / Dark** theme selector.

---

## 3. Technologies Used

- **Language & UI**: Kotlin `2.2.10`, Jetpack Compose (BOM `2025.12.01`), Material 3, Navigation Compose `2.8.5`
- **Architecture & Concurrency**: MVVM, `StateFlow` / `Flow`, Kotlin Coroutines `1.11.0`, lifecycle-aware `collectAsStateWithLifecycle`
- **Local Persistence & Background Work**: Room `2.8.5` (schema version `6` with non-destructive migrations `1->2->3->4->5->6`), SharedPreferences, WorkManager `2.10.0`, `at.favre.lib:bcrypt` `0.10.2`
- **Backend / Cloud (Optional via `google-services.json`)**: Firebase BOM `33.12.0` (Firebase Auth, Cloud Firestore, Firebase Storage, Firebase Cloud Messaging)
- **Build & Tooling**: Android Gradle Plugin `9.1.1`, KSP `2.3.16`, `compileSdk = 36`, `minSdk = 26`, `targetSdk = 36`

---

## 4. Architecture Overview

FindIt follows Clean Architecture + MVVM with strict repository boundaries:

- **`domain/`**: Pure Kotlin models (`Report`, `RecoveryRequest`, `AppNotification`, `ReportMatchCandidate`, `User`, `AuthState`, `SyncModels`), repository/service interfaces, `AuthValidator`, and `ReportMatchingEngine`.
- **`data/`**:
  - `local/`: `FindItDatabase` (Room v6), DAOs, entities, `LocalReportImageStorage`, `SharedPrefsSessionStorage`, `SharedPrefsUserPreferencesRepository`.
  - `remote/`: `CloudDataSources` interfaces, `FirebaseRuntimeConfig`, and `firebase/` implementations (`FirebaseAuthDataSourceImpl`, `FirestoreDataSources`, `FirebaseStorageImageServiceImpl`, `FindItFirebaseMessagingService`).
  - `repository/`: Owner- and recipient-enforced implementations (`ReportRepositoryImpl`, `RecoveryRequestRepositoryImpl`, `MatchRepositoryImpl`, `NotificationRepositoryImpl`, `UserRepositoryImpl`).
  - `sync/`: `CloudSyncManager`, `SyncConflictResolver`, `FindItSyncWorker`, `AndroidNetworkMonitor`, `WorkManagerSyncScheduler`.
  - `service/`: `AuthServiceImpl` (local Room + bcrypt) and `HybridAuthService` (Firebase Auth + verified local migration + Guest Demo).
- **`di/`**: `AppContainer` wires dependencies and initializes session restoration cleanly on startup.
- **`presentation/`**: Compose screens, `ViewModel`s, `UiState` classes, Material 3 theme (`LightColorScheme`, `DarkColorScheme`, `FindItStatusColors`), and `FindItNavHost`.

### Conflict Resolution & Sync Guarantees

- **Room as Immediate Source of Truth**: UI flows observe Room directly.
- **Deterministic Conflict Resolution (`SyncConflictResolver`)**:
  - Remote soft-deletions (`isDeleted == true`) always win so deleted reports never reappear.
  - Pending local edits win only when `local.updatedAtEpochMillis > remote.updatedAtEpochMillis`.
  - Recovery confirmations (`reporterConfirmedRecovery`, `requesterAcknowledgedRecovery`) are monotonic (`local || remote`), and terminal states (`COMPLETED`, `REJECTED`) cannot be downgraded.
  - When a `COMPLETED` recovery request is synced to the report owner's device, `CloudSyncManager` resolves the parent report locally and pushes `RESOLVED` to Firestore.

---

## 5. Firebase Setup

The repository intentionally omits `app/google-services.json` and private API keys. When `app/google-services.json` is absent, FindIt compiles cleanly and runs in local offline/Guest Demo mode.

To connect a live Firebase backend:

1. **Create a Firebase Project** in the [Firebase Console](https://console.firebase.google.com/).
2. **Register the Android App** using the exact package name:
   ```
   com.findit.app
   ```
   (Optionally add your debug SHA-1 fingerprint from `.\gradlew.bat signingReport`.)
3. **Add `google-services.json`** at:
   ```
   app/google-services.json
   ```
   This path is listed in `.gitignore` and must never be committed. `app/build.gradle.kts` automatically applies `com.google.gms.google-services` when the file is present.
4. **Enable Authentication**: **Build -> Authentication -> Sign-in method -> Email/Password**.
5. **Create Cloud Firestore**: **Build -> Firestore Database -> Create database -> Start in production mode**.
   - `users/{uid}` — user profile (`uid`, `fullName`, `email`, `matchAlertsEnabled`, timestamps)
   - `users/{uid}/devices/{deviceId}` — registered FCM device tokens
   - `users/{uid}/match_preferences/{pairKey}` — user-specific dismissed match pairs
   - `users/{uid}/notifications/{cloudId}` — recipient-scoped in-app alerts
   - `reports/{cloudId}` — Lost & Found reports (`ownerId`, `kind`, `status`, `isDeleted`, metadata, `cloudImagePath`)
   - `recovery_requests/{cloudId}` — ownership claims and private verification details (`participants`, `status`, handover flags)
6. **Enable Firebase Storage**: **Build -> Storage -> Get started -> Start in production mode**.
7. **Enable FCM**: Ensure **Cloud Messaging API (V1)** is enabled in **Project Settings -> Cloud Messaging**. On Android 13+ (API 33+), grant `POST_NOTIFICATIONS` when prompted.

---

## 6. Firestore & Storage Rules Deployment

Security rules and composite indexes live in `firebase/`:

- `firebase/firestore.rules`
- `firebase/firestore.indexes.json`
- `firebase/storage.rules`

Install the Firebase CLI (`npm install -g firebase-tools`), authenticate (`firebase login`), and deploy from `firebase/`:

```bash
cd firebase
firebase use --add
firebase deploy --only firestore:rules,firestore:indexes,storage
```

### Server-Side Guarantees Enforced by the Rules

- **Reports**: Authenticated reads; `ownerId == request.auth.uid` on create; `ownerId`, `kind`, and `reportedAtEpochMillis` immutable on update; only the owner can edit or delete.
- **Recovery Requests**: Readable and updatable **only** by `requesterId` or `reporterId` (`allow delete: if false`); self-claims blocked; `message`, `privateVerificationDetails`, `additionalNote`, and `participants` immutable after creation; only `reporterId` can approve/reject `PENDING` claims; handover flags are monotonic and terminal states cannot be reversed.
- **Notifications & User Data**: Only `users/{uid}` owner can read, update, or delete notifications, devices, and match preferences. Cross-user notification creation is restricted to `isUnread == true` and requires an authorized link to a recovery request (sender & recipient in `participants`) or an existing report.
- **Storage**: `report_images/{ownerId}/{imageFile}` allows authenticated reads and restricts writes/deletes to `request.auth.uid == ownerId`, `< 5 MB`, and safe raster image MIME types (`image/(jpeg|jpg|png|webp)`).

---

## 7. Emulator Testing

Configured local emulator ports in `firebase/firebase.json`:

- **Auth Emulator**: `127.0.0.1:9099`
- **Firestore Emulator**: `127.0.0.1:8080`
- **Storage Emulator**: `127.0.0.1:9199`
- **Emulator UI**: `127.0.0.1:4000`

Start the emulators:

```bash
cd firebase
firebase emulators:start
```

On an Android emulator, call `FirebaseRuntimeConfig.useEmulatorIfNeeded(host = "10.0.2.2")` before authenticating (with a debug `app/google-services.json` configured). Verify both allowed operations and denied cross-user access attempts against `firestore.rules` and `storage.rules`.

---

## 8. Build Instructions

### Prerequisites

- Android Studio (Ladybug or newer) or JDK 17+ and Android SDK (`compileSdk = 36`, `minSdk = 26`).
- On Windows, run commands from the project root using `.\gradlew.bat`.

### Run Unit & Integration Tests

```powershell
.\gradlew.bat testDebugUnitTest --console=plain
```

### Run Android Lint

```powershell
.\gradlew.bat lintDebug --console=plain
```

---

## 9. APK Generation

### Debug APK (For University Demonstration)

Build the debug APK and run all unit tests:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug --console=plain
```

Exact debug APK output path:

```
app/build/outputs/apk/debug/app-debug.apk
```

Install on a connected Android device or emulator via ADB:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Signed Release APK / Android App Bundle (AAB)

Do **not** commit keystores or signing passwords to source control. To generate a release build after configuring a real Firebase project and testing rules:

1. Create an upload keystore locally (stored outside the repo):
   ```powershell
   keytool -genkey -v -keystore findit-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias findit
   ```
2. Configure `signingConfigs.release` in `app/build.gradle.kts` reading keystore path/passwords from environment variables or a gitignored `keystore.properties` file, and enable `isMinifyEnabled = true` in `release` once ProGuard/R8 rules are verified.
3. Build the signed release APK or Play Store App Bundle:
   ```powershell
   .\gradlew.bat assembleRelease --console=plain
   .\gradlew.bat bundleRelease --console=plain
   ```
   Outputs will be created under `app/build/outputs/apk/release/` and `app/build/outputs/bundle/release/`.

---

## 10. Demo Instructions

### Option A — Single-Device Guest Demo (Works Without Firebase)

1. Launch **FindIt** -> complete or skip onboarding -> tap **Continue as Guest Demo**.
2. On **Home**, tap **Report Lost** to create a Lost report (add category, location, date, optional photo, and identifying details).
3. Open **Profile** -> switch **Demo Persona** to **Sam (Demo User 2)**.
4. Create a matching **Found** report from **Home -> Report Found**.
5. Switch back to **Alex (Guest Demo)** in **Profile**:
   - Observe the **Potential Matches** count on **Home** and inspect the score + explanation reasons.
   - Tap **Request Recovery** on Sam's Found report and enter private verification details.
6. Switch to **Sam (Demo User 2)**:
   - Open **Alerts**, tap the incoming claim notification, review private details, and tap **Approve Request** -> **Confirm Item Returned**.
7. Switch to **Alex (Guest Demo)** -> open **Alerts** -> tap the approval/handover alert -> tap **Acknowledge Recovery**.
8. Confirm the request transitions to **Completed** and the report status becomes **Resolved**.

### Option B — Two-Device Cloud Demo (Requires `google-services.json` & Firebase Setup)

1. Place your project's `app/google-services.json` in `app/` and deploy `firebase/firestore.rules`, `firebase/firestore.indexes.json`, and `firebase/storage.rules`.
2. Install `app-debug.apk` on two devices/emulators.
3. Register User A on Device 1 and post a Lost report with a photo.
4. Register User B on Device 2 and post a matching Found report.
5. Verify User A receives the smart match suggestion, submits a recovery request, User B approves and confirms handover, and User A acknowledges recovery to resolve the item on both devices.

---

## 11. Known Limitations

- **Firebase Project Not Included**: `app/google-services.json` is omitted from the repository, so live cloud sync, Firebase Auth, Firebase Storage, and FCM push delivery require connecting your own Firebase project.
- **Firebase Emulator Suite & Two-Device Live Run**: Client-side sync, conflict resolution, and authorization logic have been verified through JVM unit and integration tests using fake data sources; live Firebase Emulator Suite rule evaluation and two-device real-network testing still need to be executed after adding `google-services.json`.
- **Automatic Background Push Dispatch**: Storing FCM tokens and handling incoming data payloads are implemented on-device (`FindItFirebaseMessagingService`), while automatic server-side push dispatch on Firestore document creation requires deploying a Firebase Cloud Function triggered by `users/{uid}/notifications/{notificationId}`.
- **Signed Release Build**: The debug APK is ready for university demonstration; before Play Store / production release, add `google-services.json`, execute live Firebase security rule tests, enable R8 minification (`isMinifyEnabled = true`), and configure a private release signing keystore.
