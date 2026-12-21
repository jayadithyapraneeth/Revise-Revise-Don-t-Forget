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

*(Note: Android Gradle compilation and JUnit execution must be run locally in Android Studio / CI, as this environment does not include the Android SDK or JDK.)*
