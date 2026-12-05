# VIDYASAGAR ATTENDANCE APP (Flutter — Android, iPhone, iPad & Web)

Unified cross-platform Flutter application for **VIDYASAGAR ATTENDANCE APP**, reusing the exact same Firebase project, named Cloud Firestore database, Firebase Security Rules (`firestore.rules`), Firebase Storage bucket, and Role/OTP/Factory Reset architecture across **Android**, **iPhone (iOS)**, **iPad**, and **Web** (Vercel).

## Shared Firebase Backend (Unchanged)

- **Firebase Project ID**: `gen-lang-client-0599956093` (`992149417896`)
- **Named Firestore Database ID**: `ai-studio-android-vidyasag-76ba9523-150c-4825-a43a-5b74033fb2c4`
- **Firebase Storage Bucket**: `gen-lang-client-0599956093.firebasestorage.app`
- **Collections Reused**:
  - `admins`
  - `teachers`
  - `students`
  - `classes`
  - `attendance_sessions`
  - `attendance_records`
  - `attendance_reports`
  - `settings`
  - `system_state`

## Preserved Feature Set

- **Google Sign-In + Role Setup**: Native Google Sign-In on Android/iOS and Firebase Google Auth popup flow on Web (`IndexedDB` session persistence), with first-install Admin bootstrap (`SHA-256` access code verification).
- **Role Management**: Admin directory for promoting Student -> Teacher, Teacher -> Admin, demoting Admin -> Teacher, adding/removing Admins and Teachers.
- **Class Architecture & Isolation**:
  - **Junior Classes (1–8)**: Manual Present / Absent roll call, student add/edit/delete, and teacher photo uploads.
  - **Senior Classes (9–12)**: Daily 4-digit OTP generation, session closing with automatic Absent marking for unmarked students, and student OTP check-in with live `[OtpDiagnostics]`.
  - Strict class isolation (`classId` filtering per class screen).
- **Student Profile & Analytics**:
  - Full photo/avatar with JPG, JPEG, PNG, WEBP, HEIC/HEIF handling, compression, Firebase Storage upload + Firestore compressed DataURL fallback.
  - Present Today / Absent Today status indicator.
  - `< 75%` Low Attendance warning indicator across Student, Teacher, and Admin views.
  - Interactive Attendance Calendar (`table_calendar`), per-class Leaderboard, and PDF + Excel (`.xlsx`) export (system share/save on Android & iOS; direct browser download/Web Share on Web).
- **Production Audit & 4-Step Factory Reset**:
  - Database audit & auto-repair tool.
  - Admin-only Settings -> Factory Reset with 4-step verification (`RESET` keyword -> Admin Access Code -> final confirmation -> Verification Diagnostics overlay).
- **Themes & Responsive Layouts**:
  - Light, Dark, and System theme modes synced to Firestore & `SharedPreferences`.
  - Phone (`NavigationBar`), Tablet/iPad (`NavigationRail`), and Desktop Web responsive breakpoints (`900px`+ two-column Auth screen, wide adaptive dashboard framing).

## Build & Deployment Instructions

### 1. Automated Vercel Deployment (GitHub Integration)

This repository is pre-configured so Vercel installs Flutter `stable` and compiles `flutter_app/build/web` automatically on every push.

Use these exact **Vercel Project Settings**:

- **Framework Preset:** `Other`
- **Root Directory:** `flutter_app`
- **Build Command:** `bash scripts/vercel_build.sh`
- **Output Directory:** `build/web`

*(A root `/vercel.json` fallback is also included if **Root Directory** is left empty at `.` — using `cd flutter_app && bash scripts/vercel_build.sh` and output directory `flutter_app/build/web`.)*

### 2. Local Web Build

```bash
cd flutter_app
flutter pub get
flutter test
flutter build web --release
```

This generates the production output folder at **`flutter_app/build/web/`** (`index.html`, `flutter.js`, `flutter_bootstrap.js`, `main.dart.js`, `manifest.json`, `assets/`).

- **Required Firebase Console Step for Web Auth & Storage:**
  1. In **Firebase Console → Authentication → Settings → Authorized domains**, add your `*.vercel.app` domain.
  2. *(Optional)* If you register a dedicated Web App in Firebase Project Settings, add `WEB_FIREBASE_APP_ID` as a Vercel Environment Variable (or pass `--dart-define=WEB_FIREBASE_APP_ID=...`).
  3. *(Optional)* To allow direct browser PUT uploads to Firebase Storage from your Vercel origin (otherwise automatic compressed Firestore photo sync takes over seamlessly), configure Storage bucket CORS for your Vercel origin via `gsutil cors set`.

### 2. Android Build

```bash
cd flutter_app
flutter pub get
flutter build apk --release
```

`android/app/google-services.json` is already bundled for `com.aistudio.vidyasagar.kqmzxp`.

### 3. iPhone (iOS) & iPad Build (on macOS with Xcode & CocoaPods)

1. In Firebase Console for project **`gen-lang-client-0599956093`**, add an iOS app with Bundle ID **`com.aistudio.vidyasagar.kqmzxp`**.
2. Place your downloaded `GoogleService-Info.plist` at `flutter_app/ios/Runner/GoogleService-Info.plist` (see `ios/Runner/GoogleService-Info.plist.template`).
3. Update `GIDClientID` and `CFBundleURLSchemes` in `ios/Runner/Info.plist`.
4. Build:
   ```bash
   cd flutter_app
   flutter pub get
   cd ios && pod install && cd ..
   flutter build ios --release
   ```
