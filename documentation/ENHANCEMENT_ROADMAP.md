# Enhancement Roadmap (`enhanced/` Only)

> `original/` is permanently **READ-ONLY**. All improvements happen exclusively inside `enhanced/`.

## Confirmed Product Decisions
1. **Exact Schedule Preserved:** Keep the original 1-based inclusive offsets: **Day 1 (`+0`), Day 3 (`+2`), Day 7 (`+6`), Day 14 (`+13`)**.
2. **Local-First Primary Experience:** Full functionality works offline with zero account login or mandatory cloud server.
3. **Optional Cloud AI Offload (Future, Not Auth):** Cloud integration is specifically for **lower-latency AI inference on a higher-compute remote server** when the user configures one — never mandatory, no server currently deployed, and no Firebase authentication required.
4. **Repository Visibility:** Private.
5. **License:** None specified yet.

---

## Phased Stages

### Stage 1 — Preserve `original/` & Documentation *(Current)*
- Extract all 74 exported source/config/resource files verbatim into `original/`.
- Save SHA-256 checksum manifest (`documentation/ORIGINAL_CHECKSUMS.sha256`).
- Document real technical findings, README discrepancies, history, architecture, and changelog.

### Stage 2 — Independent `enhanced/` Foundation *(Current)*
- Standalone Android Studio project (`com.reviserevise.enhanced`).
- Kotlin + Jetpack Compose + Material 3 + Room + Coroutines/Flow + WorkManager.
- Portable Gradle configuration (no hardcoded Windows JDK path, no `USE_EXACT_ALARM`, no cleartext IP allowlist, no unused dependencies).
- Core domain schedule engine (`RevisionScheduleCalculator`), AI provider abstraction (`AiInferenceProvider`), Room schema/DAOs, local repository, local backup contract, Compose screens, WorkManager reminder, widget foundation, and JUnit unit tests.

### Stage 3 — Full Image Pipeline, SAF Backup & Database Integrity Tests *(Verified on emulator)*
- Added `TopicImageStore` storing downscaled (≤1600px), EXIF-rotated JPEGs inside app-private `filesDir/topic_images/` with atomic writes and path-safe deletion (no SQLite BLOBs).
- Added pure Compose `TopicImageStrip` + full-screen pinch-to-zoom `FullScreenImageViewerDialog` (no Fragment `Bundle` `Bitmap` passing).
- Added adaptive vector launcher icon (`ic_launcher.xml`).
- Upgraded `LocalBackupManager` with strict JSON parsing/validation and wired Android SAF Export/Restore directly in `SettingsScreen` (local-first, zero cloud required).
- Added `LocalBackupManagerTest` (JVM) and `DatabaseIntegrityTest` (Room in-memory instrumented tests — passed on emulator).

### Stage 4 — Complete Core UX, Image Picker Fix & Revision History *(Implemented — ready to test on emulator)*
- **Image Picker Fix:** Updated `TopicImageStore` to read the picked `Uri` stream once into a local temp file, fall back to `ImageDecoder` on API 28+ (for HEIC/WebP/emulator photos), apply all EXIF orientations, handle `renameTo` copy fallback, log errors, and return specific error messages via `ImportImageResult`. Added `isImportingImage` progress indicator and `rememberSaveable` draft retention in `AddTopicDialog` and `EditTopicScreen`.
- **Home Screen Discovery:** Added a prominent **"Browse All Topics"** card (with total topic count) and a **"Recently Added"** section (up to 5 newest topics) directly on `DashboardScreen` so newly added topics are immediately easy to open.
- **Sorting & Recovery:** Added `Newest` / `Oldest` / `Title A–Z` / `Next Due` sorting chips and Trash badge in `ManageTopicsScreen`, plus a new `DeletedTopicsScreen` (reachable from Manage Topics and Settings) to restore deleted notes or delete permanently. Added a Delete confirmation dialog in `EditTopicScreen`.
- **History & Rescheduling:** Added a **Revision History** timeline and per-stage Material 3 `DatePickerDialog` **Reschedule** controls on `ReadTopicScreen`.
- Next on your machine: re-run `enhanced/` on your emulator and verify image attachment, Home browsing/recently added, sorting, rescheduling, history timeline, and trash recovery.

### Stage 5 — On-Device GGUF Engine Hardening
- Pick **one** maintained `llama.cpp` Android binding (resolve the original `LlamaAndroid` vs `llamacpp-kotlin` mismatch).
- Implement lifecycle-safe foreground `WorkManager` / `dataSync` service with OkHttp streaming progress, SHA-256 verification, free-space checks, clean cooperative cancellation, and unsupported-device fallbacks.
- Keep AI summaries strictly non-destructive (never overwriting user notes).

### Stage 6 — Optional Remote Cloud AI Offload (When Server Exists)
- Implement HTTP client inside `RemoteCloudAiProvider` (configured by user in Settings with HTTPS enforcement, timeout, and automatic fallback to local on-device AI or graceful "offline" message).
- Keep zero API keys or hardcoded server URLs in source control.

### Stage 7 — Release Quality & Verification
- Instrumented Compose UI tests, widget tests, background WorkManager tests, R8/ProGuard release rules, and battery/Doze checks across API 26–35.
