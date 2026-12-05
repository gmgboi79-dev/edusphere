# EduSphere — Deployment, Testing & Production Setup Guide

## 1. Firebase & Environment Configuration
- Provisioned Firebase project (`com.aistudio.edusphere.mrxqkp`) with **Google Sign-In** (Jetpack `CredentialManager`), **Cloud Firestore** (named database `@string/firestore_database_id`), **Firebase App Check** (**Play Integrity** in release builds, **Debug** provider in debug builds), and **Firebase AI Logic**.
- **Secrets Management**: Keep third-party keys/tokens strictly in the **AI Studio Secrets panel** (injected via `.env` / `BuildConfig`). Never commit `.env`, `.jks` keystores, or API keys to source control.
- **Composite Indexes & Rules**: Deploy `/firestore.indexes.json` alongside `/firestore.rules`:
  ```bash
  firebase deploy --only firestore:rules,firestore:indexes
  ```

## 2. Role Hierarchy & Security Controls
- **5-Tier RBAC**: `Super Admin -> Principal -> Teacher -> Parent -> Student`
- **Permanent Super Admin Bootstrap**: `Neuroforge3@gmail.com` and `gmg4750@gmail.com` automatically receive `SUPER_ADMIN` (`ACTIVE`) access on first Google Sign-In.
- **Super Admin Vault**: PBKDF2-HMAC-SHA256 salted password authentication with:
  - 12+ character complexity enforcement
  - Mandatory password rotation (`mustChangePassword`) after first login or Super Admin reset
  - Brute-force protection (5 failed attempts triggers a 5-minute cooldown)
  - 15-minute inactivity auto-lock
- **Zero UI Role Switching**: Roles and permissions (`allowTeacherDelegationPolicy`, `canCreateTeachers`, `linkedStudentIds`) are enforced by Firestore Security Rules (`firestore.rules`) and `RbacMiddleware`.

## 3. Face Recognition & Lost & Found Workflows
- **5-Photo Student Registration & Profile Edit**: ML Kit detects landmarks/bounding boxes and computes live quality checks (size, centering, head tilt) alongside a Photo Picker option, saving `faceEncodings`, `faceMetadata`, and `faceRegisteredAt`.
- **Attendance Guardrails**: Scores below `SchoolSettings.faceMatchThreshold` (default `85%`) are rejected as unknown faces; duplicate same-day attendance records are prevented by `dateLabel + studentProfileId + subject`.
- **Lost & Found Lifecycle**: Supports `LOST` / `FOUND -> CLAIMED -> RETURNED` with claimant verification proof dialogs and automatic idempotent migration of legacy `OPEN` items.

## 4. Download Installable APK, Play Bundle (AAB) & Full Source Code

### Option A — Directly from AI Studio (Recommended)
1. **Download Signed Installable `.apk` or Play Store `.aab`**:
   - Open the **Settings** menu (gear/menu icon in the top bar of AI Studio).
   - Select **Generate APK** (for direct sideload installation on Android phones) or **Generate AAB** (for uploading to Google Play Console).
   - AI Studio compiles the release build with R8 shrinking enabled and signs it using the release keystore configuration, then provides a direct download link for the `.apk` / `.aab`.
2. **Download Full Source Code**:
   - Open the **Settings / Export** menu in AI Studio.
   - Choose **Export Project as ZIP** to download the complete source tree (Android app, Gradle build files, `firestore.rules`, and tests), **or** choose **Push to GitHub** to sync the full repository to your GitHub account.

### Option B — Build Locally from Exported Source Code
After extracting the exported ZIP or cloning from GitHub:
- **Unit & Robolectric Tests**:
  ```bash
  gradle :app:testDebugUnitTest
  ```
- **Firestore Security Rules Emulator Tests**:
  ```bash
  FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  ```
- **Build Debug APK** (output: `app/build/outputs/apk/debug/app-debug.apk`):
  ```bash
  gradle :app:assembleDebug
  ```
- **Build Signed Release APK & Play Store AAB** (requires `KEYSTORE_PATH` or `my-upload-key.jks`, plus `STORE_PASSWORD` and `KEY_PASSWORD` environment variables with key alias `upload`):
  ```bash
  gradle :app:assembleRelease
  gradle :app:bundleRelease
  ```
  - Release APK output: `app/build/outputs/apk/release/app-release.apk`
  - Play Store AAB output: `app/build/outputs/bundle/release/app-release.aab`

## 5. Pre-Publish Firebase & Google Play Checklist
1. **Register Release & Play App Signing Fingerprints**:
   - Copy the **SHA-1** and **SHA-256** fingerprints from your upload keystore (and from **Google Play Console -> Release -> Setup -> App integrity -> Play App Signing** once uploaded).
   - Add them under **Firebase Console -> Project Settings -> Your Android App (`com.aistudio.edusphere.mrxqkp`)** so Google Sign-In (`CredentialManager`) works in release builds.
2. **Link Play Integrity for App Check**:
   - In **Firebase Console -> App Check -> Apps**, register your Android app with **Play Integrity** (and link your Google Cloud project in Play Console under **App integrity**).
3. **Install on Android Device**:
   - Transfer the `.apk` to your phone, tap it in **Files**, enable *Install unknown apps* if prompted, and launch **EduSphere**.
