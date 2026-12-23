# Changelog

## [Unreleased]

### Stage 1 — Original MVP Preservation & Documentation
- Extracted all 74 exported source, config, layout, and resource files verbatim into `original/`.
- Generated `documentation/ORIGINAL_CHECKSUMS.sha256` to verify ongoing immutability of `original/`.
- Authored `ORIGINAL_PROJECT_ANALYSIS.md` documenting verified database schema, exact `+2/+6/+13` scheduling math, bugs, security/portability findings, and all discrepancies between the generated README and actual source code.
- Authored `ORIGINAL_PROJECT_HISTORY.md`, `ENHANCEMENT_ROADMAP.md`, `ARCHITECTURE.md`, and root `README.md`.
- Updated `.gitignore` to exclude Gradle/Android build outputs, sensitive configs (`google-services.json`, `local.properties`, keystores), and large `.gguf` binaries.
- Left repository without a `LICENSE` file per author decision.

### Stage 2 — Independent `enhanced/` Foundation (`com.reviserevise.enhanced`)
- Created standalone Kotlin + Jetpack Compose + Room + WorkManager Android Studio project under `enhanced/` (zero shared dependencies on `original/`).
- Preserved exact 1-based inclusive spaced-repetition offsets (`Day 1: +0`, `Day 3: +2`, `Day 7: +6`, `Day 14: +13`) in pure Kotlin `RevisionScheduleCalculator` with multi-day overdue rollover and fixed completion/badge logic.
- Added comprehensive JUnit unit tests (`RevisionScheduleCalculatorTest.kt`) covering offsets, month/year/leap-year boundaries, multi-day overdue gaps, completion tracking, and badge status consistency.
- Added Room schema with enforced foreign keys, UUID primary keys, secondary indexes, revision history table, soft-delete recovery table, and file-path-based image references (eliminating BLOB and Binder `Bitmap` risks).
- Added offline-first `AiInferenceProvider` abstraction (`LocalGgufAiProvider` default + `OptionalCloudAiProvider` stub for optional future remote compute offload; no cloud server or Firebase auth required).
- Added local JSON backup schema manager (`LocalBackupManager`).
- Added portable Gradle config (removed hardcoded Windows JDK path, `USE_EXACT_ALARM`, cleartext IP allowlist, and unused libraries).
- Added Compose UI foundation for Dashboard, Read Topic, Edit Topic, Manage Topics (with live search & filter), and Settings (reminder hour, AI mode, optional server endpoint, local backup info).
- Added `DailyRevisionWorker`, single-channel `NotificationHelper`, and fixed `RevisionWidgetProvider`.

### Stage 3 — File-Based Image Pipeline, SAF Backup/Restore & DB Integrity Tests (`enhanced/`)
- Added `TopicImageStore` (downsampling to max 1600px, EXIF rotation via `androidx.exifinterface`, atomic temp-file writes, path-traversal-safe deletion inside `filesDir/topic_images/`).
- Added pure Compose `TopicImageStrip` and full-screen pinch-to-zoom `FullScreenImageViewerDialog` (eliminating `TransactionTooLargeException` risks).
- Wired `PickVisualMedia` image attachment/removal/orphan cleanup across Add, Read, Edit, and Delete flows.
- Added adaptive launcher vector icon (`ic_launcher.xml`) and scrollable Edit/Settings/Add dialog layouts.
- Extended `LocalBackupManager` with strict JSON parsing & validation and wired SAF `CreateDocument` / `OpenDocument` Export & Restore in `SettingsScreen`.
- Added `TopicRepository.restoreFromBackup(...)` (transactional, skips duplicate titles without overwriting existing notes) and orphaned image path return on delete.
- Added `LocalBackupManagerTest.kt` (JVM JUnit, with `org.json:json` test dependency) and `DatabaseIntegrityTest.kt` (in-memory Room instrumented tests).

### Stage 4 — Image Picker Fix, Home Topic Discovery, History, Rescheduling & Recovery (`enhanced/`)
- Fixed `TopicImageStore.importFromUri(...)` to read picker `Uri` streams once into a local temp file, added API 28+ `ImageDecoder` fallback (without double-rotating EXIF), handled all EXIF flip/rotate orientations, added `renameTo` copy fallback, added `Log.e` diagnostics, and returned sealed `ImportImageResult` with user-readable failure reasons.
- Added `isImportingImage` progress spinners and `rememberSaveable` draft retention in `AddTopicDialog` and `EditTopicScreen`, plus a delete confirmation dialog in `EditTopicScreen`.
- Added a prominent **"Browse All Topics"** card (showing total saved count) and a **"Recently Added"** section on `DashboardScreen` for immediate one-tap access to new topics.
- Added `TopicSortOrder` chips (`Newest`, `Oldest`, `Title A–Z`, `Next Due`), result empty state, and a Trash badge button in `ManageTopicsScreen`.
- Added `DeletedTopicsScreen` (wired from `ManageTopicsScreen` and `SettingsScreen`) backed by `TopicRepository.restoreDeletedTopic(...)` and `permanentlyDeleteFromTrash(...)`.
- Added `RevisionHistory` timeline and per-stage Material 3 `DatePickerDialog` rescheduling on `ReadTopicScreen` (refreshing overdue statuses and the home widget immediately).
- Added pure `RevisionScheduleCalculator.stageLabel(...)` and `nextPendingDate(...)` helpers with matching JUnit coverage in `RevisionScheduleCalculatorTest.kt`.

*(Note: Android Gradle compilation, emulator execution, and JUnit/Room tests must be run locally in Android Studio / CI, as this environment does not include the Android SDK or JDK.)*
