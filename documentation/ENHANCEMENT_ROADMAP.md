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

### Stage 5 — On-Device GGUF Engine Hardening *(Verified on emulator)*
- Image viewer zooming/swiping, fixed no-manual-reschedule rule, offline `.gguf` SAF import (model name + size readout), and all JVM unit tests (`LocalModelCatalogTest`, `RevisionScheduleCalculatorTest`, `LocalBackupManagerTest`) verified passing on emulator/Android Studio.
- Single runtime target (`io.github.ljcamargo:llamacpp-kotlin:0.4.0`) was cleanly staged behind `GgufRuntimeBridge` in Stage 5 and wired live in Stage 8.

### Stage 6 — Optional Remote Cloud AI Offload *(Verified on emulator)*
- `CloudAiContractTest` passed; **Test Server** handled an unreachable dummy HTTPS URL gracefully; **AI Summary** fell back automatically to offline mode with an explicit explanation.

### Stage 7 — Release Quality & Verification *(Implemented — ready for final release checks)*
- Hardened `app/proguard-rules.pro` for R8 release builds (Room entities/DAOs, WorkManager workers, `AppWidgetProvider`, OkHttp warnings, readable crash line numbers).
- Cleaned `app/src/main/res/xml/backup_rules.xml` so API 26–30 Auto Backup explicitly includes only the database and preferences (excluding large `.gguf` model files by omission).
- Extracted pure Kotlin `RevisionWidgetState.kt` and hardened `RevisionWidgetProvider.kt` (hides `<`/`>` buttons and clears stale `PendingIntent`s when `<= 1` actionable topic exists; deletes per-widget preferences in `onDeleted(...)`).
- Extracted pure `DailyRevisionWorker.computeInitialDelayMinutes(...)` helper with `0..23` hour clamping.
- Added `RevisionWidgetStateTest.kt`, `DailyRevisionWorkerTest.kt`, and expanded `DatabaseIntegrityTest.kt` (trash restore, duplicate-title protection, revision history logging).
- Added `documentation/RELEASE_CHECKLIST.md` for final release, R8, Doze, widget, and offline verification.

### Stage 8 — Live On-Device Offline AI Generation *(Implemented — ready to verify on emulator/device)*
- Added the proven `io.github.ljcamargo:llamacpp-kotlin:0.4.0` runtime dependency (`org.nehuatl.llamacpp.LlamaAndroid`) via version catalog and hardened `app/proguard-rules.pro` for release builds.
- Added `LlamaCppRuntimeBridge.kt` implementing `GgufRuntimeBridge`, serializing all native engine calls onto a single daemon thread behind a coroutine `Mutex` with detached-FD leak cleanup, OOM guards, and safe context release before model deletion.
- Added `LocalModelCatalog.cleanGeneratedSummary(...)` and unit test coverage in `LocalModelCatalogTest.kt`.
- Wired `LlamaCppRuntimeBridge` into `MindReminderApp.kt`, `AppNavHost.kt`, and `SettingsScreen` (safe release-before-delete).

### Stage 9 — Release-Readiness Bug Fixes & Polish *(Implemented — ready to test on emulator/device)*
- Fixed stale `today` across midnight, overdue-completion **Done Today** stats, `AddTopicDialog` rotation loss, `EditTopicScreen` Back-button image leak & composition-time `onBack()`, stale download status banners, and raw ISO date in Trash.
- Persisted AI summaries in Room v1 (auto-invalidated on note edit, with **Clear** / **Cancel**), added `onTrimMemory()` model unloading, active `.gguf` model selector, orphaned temp-file cleanup, custom vector notification icon, daily reminder toggle/time controls with Android 13+ permission link, Dashboard **Undo** Snackbar, **About & Privacy** card, and `2.0.0-rc1` version bump.
- Added matching JVM and Room integrity tests covering overdue completions, invalid backup dates, summary persistence/invalidation, and completion undo.
