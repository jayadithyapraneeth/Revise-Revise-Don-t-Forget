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

### Stage 4 — Complete Core UX, Image Picker Fix & Revision History *(Verified on emulator; follow-up fixes applied in Stage 5)*
- Image attachment fix, Home **"Browse All Topics"** card, **"Recently Added"** section, and `ManageTopicsScreen` sorting chips verified working on emulator.
- Follow-up corrections applied in Stage 5:
  - Removed manual user rescheduling to match original `AddAndRetrieveTopic.updateScheduleIfNotCovered()` rule (uncompleted stages advance automatically as Overdue only).
  - Fixed `FullScreenImageViewerDialog` swipe blocking so images swipe cleanly at `1x` zoom and when panning past image edges while zoomed (plus double-tap zoom).

### Stage 5 — On-Device GGUF Engine Hardening *(Implemented — ready to test on emulator)*
- Resolved the original `LlamaAndroid` vs `llamacpp-kotlin` mismatch by standardizing on one target binding: `io.github.ljcamargo:llamacpp-kotlin:0.5.3` (kept behind `GgufRuntimeBridge` until native AAR integration is opted in).
- Added `LocalModelCatalog` (pure Kotlin HTTPS, GGUF magic header, optional SHA-256, free-space headroom, filename sanitization, 64-bit ABI support, and Qwen/Gemma prompt-builder helpers) + `LocalModelCatalogTest.kt`.
- Added `LocalModelManager` for offline SAF `.gguf` import (streaming copy + SHA-256 digest + magic-byte check + safe delete).
- Added `ModelDownloadWorker` (OkHttp `4.12.0` + WorkManager `dataSync` foreground service, HTTPS-only, live progress bar, cooperative cancellation, partial `.tmp` cleanup, GGUF magic + optional SHA-256 check).
- Added dedicated `"model_downloads"` notification channel in `NotificationHelper` and an **On-Device AI Model (Offline)** management card in `SettingsScreen`.
- Kept AI summaries strictly non-destructive (never overwriting user notes).

### Stage 6 — Optional Remote Cloud AI Offload (When Server Exists)
- Implement HTTP client inside `RemoteCloudAiProvider` (configured by user in Settings with HTTPS enforcement, timeout, and automatic fallback to local on-device AI or graceful "offline" message).
- Keep zero API keys or hardcoded server URLs in source control.

### Stage 7 — Release Quality & Verification
- Instrumented Compose UI tests, widget tests, background WorkManager tests, R8/ProGuard release rules, and battery/Doze checks across API 26–35.
