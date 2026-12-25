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

### Stage 5 — Rule & Swipe Fixes + On-Device GGUF Model Pipeline (`enhanced/`)
- Removed manual user rescheduling from `ReadTopicScreen`, `AppNavHost`, and `TopicRepository` to honor the original MVP rule (`AddAndRetrieveTopic.updateScheduleIfNotCovered()`): schedules advance automatically only when a revision is missed.
- Fixed `FullScreenImageViewerDialog` gesture handling (`awaitEachGesture`) so users can swipe cleanly between images at `1x` zoom and when panning past left/right edges while zoomed, plus added double-tap zoom (`1x` / `2.5x`) and automatic reset when switching pages.
- Added OkHttp `4.12.0` and declared `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` with WorkManager `SystemForegroundService` (`dataSync`) in `AndroidManifest.xml`.
- Standardized on one target runtime binding (`io.github.ljcamargo:llamacpp-kotlin:0.4.0`) behind `GgufRuntimeBridge` in `AiInferenceProvider.kt`.
- Added `LocalModelCatalog.kt` (HTTPS guard, GGUF magic header check, optional SHA-256 comparison, storage headroom check, filename sanitizer, 64-bit ABI support check, Qwen/Gemma prompt formatter) and `LocalModelCatalogTest.kt`.
- Added `LocalModelManager.kt` (offline SAF `.gguf` import, validation, ABI/storage checks, safe deletion), `ModelDownloadWorker.kt` (OkHttp streaming progress, cooperative cancellation, verification), and `"model_downloads"` notification channel in `NotificationHelper.kt`.
- Added the **On-Device AI Model (Offline)** section to `SettingsScreen` (device compatibility, free space, download/cancel with live progress bar, offline `.gguf` import, and delete confirmation).

### Stage 6 — Optional Remote Cloud AI Offload Client (`enhanced/`)
- Added `CloudAiContract.kt` (HTTPS-only URL normalization, credential/whitespace rejection, `/v1/summarize` & `/health` URL builders, schema-versioned JSON request serializer, and strict bounded response parser).
- Replaced the stub provider with `RemoteCloudAiProvider.kt` using OkHttp `4.12.0` (strict timeouts, redirects disabled, 256 KB response limit, JSON `Content-Type` validation, and `testConnection()` health check).
- Updated `AiInferenceCoordinator` in `AiInferenceProvider.kt` so `LOCAL_ONLY` never makes network requests and `PREFER_CLOUD_OFFLOAD` falls back automatically to offline mode with an explicit reason when the remote server is unreachable or errors.
- Updated `SettingsScreen` with inline HTTPS URL validation and a **Test Server** button, and updated `ReadTopicScreen` with a busy spinner and summary source label on the read-only Assistant Note card.
- Added `CloudAiContractTest.kt` covering URL validation, JSON contract parsing/clamping, and offline-first coordinator fallback behavior.

### Stage 7 — Release Quality, Hardening & Verification (`enhanced/`)
- Hardened `app/proguard-rules.pro` for R8/ProGuard release builds (Room, WorkManager, `AppWidgetProvider`, OkHttp, stacktrace line numbers).
- Cleaned `app/src/main/res/xml/backup_rules.xml` so Auto Backup includes only the Room DB and preferences (excluding large `.gguf` files cleanly).
- Extracted pure `RevisionWidgetState.kt` and hardened `RevisionWidgetProvider.kt` (hides `<`/`>` buttons and clears stale `PendingIntent`s when `<= 1` actionable item exists; cleans up per-widget SharedPreferences in `onDeleted`).
- Extracted pure `DailyRevisionWorker.computeInitialDelayMinutes(...)` helper with `0..23` hour clamping.
- Added `RevisionWidgetStateTest.kt` and `DailyRevisionWorkerTest.kt` (JVM JUnit), and added trash-restore/duplicate-title/revision-history tests to `DatabaseIntegrityTest.kt`.
- Added `documentation/RELEASE_CHECKLIST.md` for pre-release verification across API 26–35.

### Post-Stage 7 — Debug Widget Test Helper & Runtime Clarification (`enhanced/` + `documentation/`)
- Added `seedDebugWidgetTestTopics(...)` and `clearDebugWidgetTestTopics()` in `TopicRepository.kt`, wired into a `BuildConfig.DEBUG`-only **Debug Testing** card in `SettingsScreen` so developers can insert 3 due/overdue sample topics (`1 overdue + 2 due today`) to test the widget `<` / `>` controls immediately without affecting release builds or Trash.
- Added matching instrumented test in `DatabaseIntegrityTest.kt`.
- Corrected `ORIGINAL_PROJECT_ANALYSIS.md`: `org.nehuatl.llamacpp.LlamaAndroid` is the package namespace shipped inside `io.github.ljcamargo:llamacpp-kotlin:0.4.0` (not a separate incompatible library).

### Stage 8 — Live On-Device Offline AI Generation (`enhanced/`)
- Added `io.github.ljcamargo:llamacpp-kotlin:0.4.0` to `gradle/libs.versions.toml` and `app/build.gradle.kts`, and added `-keep`/`-dontwarn` rules for `org.nehuatl.llamacpp.**` in `app/proguard-rules.pro`.
- Added `data/ai/LlamaCppRuntimeBridge.kt` implementing `GgufRuntimeBridge` with the verified `LlamaAndroid` `0.4.0` API, single-threaded `Mutex` serialization (preventing native `SIGSEGV` races), detached-FD cleanup on load failure, OOM guards, and non-destructive read-only summaries.
- Added `LocalModelCatalog.cleanGeneratedSummary(raw, stopToken)` (and updated `CHOSEN_RUNTIME_COORDINATE` to `0.4.0`) with unit test `cleanGeneratedSummary_stripsStopTokensAndPrefixes` in `LocalModelCatalogTest.kt`.
- Wired `LlamaCppRuntimeBridge` into `MindReminderApp.kt` and added `onReleaseModel` in `AppNavHost.kt` / `SettingsScreen` so deleting a loaded `.gguf` safely releases its native context before removing the file.
- Upgraded `agp` to `8.12.3`, `kotlin` to `2.3.20`, `ksp` to `2.3.16`, and `room` to `2.7.2` in `gradle/libs.versions.toml` and migrated `app/build.gradle.kts` from `kotlinOptions` to `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }` to match `llamacpp-kotlin:0.4.0`'s Kotlin `2.3.0` metadata and `ksp 2.3.16`'s minimum AGP `8.12.0` requirement.

### Stage 9 — Release-Readiness Bug Fixes & Polish (`enhanced/`)
- **Midnight date refresh:** `AppNavHost` now observes `Lifecycle.Event.ON_RESUME` to refresh `today`, overdue rollovers, and the home-screen widget if the app stays open past midnight.
- **Overdue completion stats fix:** `RevisionScheduleCalculator` (`badgeFor`, `computeDashboardStats`) and `TopicRepository` now include today's `revision_history` entries so overdue revisions completed today accurately show **Done today** and count toward **Done Today** / **All Done**.
- **Persisted AI summaries, Cancel & low-memory safety:** Wired existing `topics.summary_text` / `summary_updated_date` columns (no DB schema migration), auto-clears stale summaries on note edit, adds **Clear** and **Cancel** buttons in `ReadTopicScreen`, adds `requestCancel()` and `releaseAllIfIdle()` in `LlamaCppRuntimeBridge`, and overrides `MindReminderApp.onTrimMemory(...)`.
- **Active `.gguf` model selector & temp cleanup:** Added persistent active-model radio selection in `LocalModelManager` / `SettingsScreen`, removed developer Gradle coordinate text from Settings, fixed stale download status banners, and added startup cleanup for orphaned `.tmp` / `import_*.src` files.
- **Daily Reminders controls & notification polish:** Added **Enable daily digest notification** switch, hour stepper (`0–23`), `ExistingPeriodicWorkPolicy.UPDATE` rescheduling, Android 13+ blocked-permission warning + **Open Notification Settings** link, custom vector notification icon (`ic_notification_revise.xml`), singular/plural digest phrasing, and `runCatching` guard around `notify()`.
- **UI/lifecycle fixes:** Added **Undo** Snackbar for Dashboard completion taps, `rememberSaveable` on `showAddDialog`, `BackHandler` image cleanup + `LaunchedEffect` null-item guard in `EditTopicScreen`, formatted `dd MMM yyyy` dates in `DeletedTopicsScreen`, `OutOfMemoryError`/corrupt-file guard in `TopicImageStore.decodeDownsampled`, per-topic date validation errors in `LocalBackupManager`, **About & Privacy** card in `SettingsScreen`, and bumped `versionName` to `2.0.0-rc1`.
- **Tests:** Added unit/instrumented tests for overdue completion tracking, invalid backup dates, AI summary persistence/invalidation, and completion undo.

### Post-Stage 9 — Delete Freeze Fix, Hour:Minute Reminders & Reminder Test Helper (`enhanced/`)
- **Fixed blank/unresponsive screen when deleting from `EditTopicScreen`:** Tracked `isDeleting` before triggering `onDelete()`, replaced raw blank early-return with proper loading/empty `Scaffold`s, guarded all `popBackStack` calls in `AppNavHost` (`safePopFrom` + route check on `popBackStack(Routes.DASHBOARD, false)`), executed Room deletion on `Dispatchers.IO`, and moved file/widget cleanup onto `MindReminderApp.cleanupDeletedTopicArtifacts(...)` (`appScope`).
- **Hour + minute daily reminder scheduling:** Added `reminder_minute` persistence in `MindReminderApp`, added `DailyRevisionWorker.computeInitialDelaySeconds(...)`, switched `schedulePeriodic` to second-precision initial delay with `ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE` on user changes, and replaced the hour-only stepper in `SettingsScreen` with a Material 3 `TimePicker` dialog respecting 12h/24h device format.
- **Reminder accuracy & in-app preview:** Passed `completedTodayIds` when computing digest stats in `DailyRevisionWorker.doWork()`, changed `NotificationHelper.showDailyDigest(...)` to return `Boolean`, added a **Preview Notification Now** button inside the `BuildConfig.DEBUG`-only **Debug Testing** card in `SettingsScreen` (so you can test notifications directly without `androidTest` uninstalling the app), expanded `DailyRevisionWorkerTest.kt` for minute/second precision and clamping, and converted `ReminderNotificationTest.kt` to a self-contained in-memory Room test.

### Stage 10 — Home Inline Composer, Two AI Digests, Async Queue, Widget Pin/Copy & UX Polish (`enhanced/`)
- **Two home-screen AI digest cards (`New Topics AI` / `Revisions AI`):** Added `SummaryDigestEngine` with scoped cache keys (`added_today`, `revision_today` = due today + overdue), instant aggregation of saved per-topic summaries via existing `AiSummaryEntity` / `SummaryDao` (no DB migration), and a **Generate Missing** trigger backed by a serialized `appScope` queue that survives in-app navigation and discards stale results if a topic is edited or deleted mid-run.
- **Settings AI summary preferences:** Added **Auto-summarize on save/edit** toggle (default OFF) and 3-way **Summary Style** selector (**Auto (Smart)** keyword routing, **Concise**, **Structured 4-Section** with resilient heading parser and `"None"` stripping). Raised `LlamaCppRuntimeBridge.MAX_PREDICT_TOKENS` from `200` to `260`.
- **Compact inline Home composer:** Replaced the bottom `+` FAB on `DashboardScreen` with a collapsible **Add New Topic** card right after Snapshot + AI digests and before Browse All Topics / Due & Overdue Revisions.
- **Habit-focused reading UI:** Removed **Revision Schedule** and **Revision History** cards from `ReadTopicScreen` and dropped `"• Next dd MMM yyyy"` dates from Home/Manage cards (showing only status and added date). Renamed `NEXT_DUE` sort to `DUE_FIRST` (`"Due First"`).
- **Topic pinning & home widget updates:** Added **Pin / Unpin** toggle in `ReadTopicScreen` (persisted in `revise_enhanced_prefs`), pin indicator in `ManageTopicsScreen`, and **Pin Mode** toggle (`Due` vs `Pinned`) plus **Copy** button (text-only `title + content`) on `RevisionWidgetProvider` / `revision_widget.xml` with `setImageAlpha` compatibility.
- **Scoped Copy & Share with image checkbox:** Added separate **Copy** icon buttons on `ReadTopicScreen` for **Topic Content** (user text only) and **AI Summary** (summary text only), plus a **Share** top action opening a dialog with an **"Include attached images (N)"** checkbox using `FileProvider` (`res/xml/file_paths.xml`).
- **Dynamic Camera capture:** Added **Camera** capture alongside **Gallery** in both the Home inline **Add New Topic** card and `EditTopicScreen` via `ActivityResultContracts.TakePicture()` + `FileProvider` (no `CAMERA` permission required, with `tempFile` URI fallback across process recreation).
- **Terminology cleanup & tests:** Replaced user-facing `"Notes"` / `"notes"` headings and messages (including `LocalBackupManager` validation text) with **topic** / **topic content** phrasing (keeping internal `bulletPoints` and `CloudAiContract` wire JSON key intact). Added `SummaryDigestEngineTest.kt`, expanded `RevisionWidgetStateTest.kt` and `LocalModelCatalogTest.kt`. Kept existing Material 3 theme colors unchanged.

### Post-Stage 10 — Original-Inspired Sticky Home Dock & High-Contrast Add Topic Toggle (`enhanced/`)
- **Sticky elevated bottom dock (`HomeBottomDock`):** Moved **Browse All Topics** and the two AI summary triggers out of the scrollable body into a single elevated `Scaffold.bottomBar` dock modeled on `original/homescreen.xml`'s `manageTopicsCard`. **Browse All Topics** dominates the left (`weight(1f)`, full dock height, `primaryContainer`), paired with two compact stacked labeled AI buttons (`Added` and `Revisions`, `108.dp × 36.dp`, count badge + spinner when generating) on the right in the thumb zone. Dock stays anchored when the keyboard opens; `LazyColumn` uses `consumeWindowInsets(padding).imePadding()` for smooth scrolling without extra blank gap.
- **Taller, higher-contrast `InlineAddTopicCard`:** Kept **Today's Snapshot**, **Add New Topic**, **Due & Overdue Revisions**, and **Recently Added** scrollable. Upgraded the **Add New Topic** header to `minHeight = 68.dp`, `secondaryContainer` strip, `1.5.dp` primary border, circular `+` icon badge, and bold title so it stands out distinctly from revision list cards (without altering the existing Material 3 theme palette).
- **Snapshot & dock elevation polish:** Replaced the flat `Today's Snapshot` card with a shadowed `Surface` (`shadowElevation = 8.dp`, `tonalElevation = 4.dp`, subtle border, centered bold header) echoing `original/homescreen.xml`'s `dashboardCard`. Added a matching `1.5.dp` primary border to `HomeBottomDock` and switched all three dock buttons (`Browse All Topics`, `Added`, `Revisions`) to `Surface(onClick = ...)` with `shadowElevation = 5.dp` and increased spacing so shadows render cleanly without clipping.
- **Stronger shadows, multi-image picker & per-image captions:** Upgraded `Today's Snapshot` (`14.dp`), `HomeBottomDock` (`18.dp`), and all three dock buttons (`6.dp`) to explicit `Modifier.shadow(..., ambientColor, spotColor)` for crisp visibility on Android 9+ skins (`InlineAddTopicCard` and `ReadTopicScreen` styling left untouched). Upgraded Gallery pickers in `InlineAddTopicCard` and `EditTopicScreen` to `ActivityResultContracts.PickMultipleVisualMedia()` with `Attaching X/Y...` progress and partial-error reporting. Added offline per-image captions persisted by image filename in `TopicImageStore` (`topic_image_captions` prefs, auto-cleaned on image delete, zero DB migration), displayed with a transparent shadowed overlay below the title bar in `FullScreenImageViewerDialog` and edited via a transparent pencil icon (`Icons.Default.Edit`) using `ImeAction.Done` (keyboard tick/Enter) to save. Added `TopicImageStoreTest.kt`.
- **`ReadTopicScreen` visual contrast layout:** Styled `TopAppBar` with subtle `surfaceVariant` tint + bottom divider, converted Status & Added Date into pill/chip badges, elevated **Topic Content** with a `primaryContainer` header strip + Copy icon + explicit shadow (`8.dp`), grouped thumbnails inside a bordered **Attached Images (N)** surface (`"Tap to zoom & add caption"`), aligned **Mark Revision Complete** (`Button`) with **AI Summary** / **Cancel** (`FilledTonalButton`, `44.dp`), and distinguished **AI Summary** with a `secondaryContainer` card, `1.2.dp` secondary border, sparkle icon header, and subtle shadow (existing Material 3 theme colors unchanged).
- **Home scroll performance & image caption fix:** Replaced custom `ambientColor`/`spotColor` `Modifier.shadow` calls on `Today's Snapshot` (`shadowElevation = 4.dp`), `HomeBottomDock` (`8.dp`), and the 3 dock buttons (`3.dp`) with lightweight native `Surface(shadowElevation = ...)` matching `original/homescreen.xml`. Fixed `FullScreenImageViewerDialog` caption editing (switched from `BasicTextField` + `Shadow` to transparent Material 3 `TextField` backed by `TextFieldValue` so typing & cursor track accurately, handles both `ImeAction.Done` and newline Enter to save, sets `decorFitsSystemWindows = false` with `imePadding()`/`navigationBarsPadding()`), moved the caption overlay to the bottom, and removed `maxLines` truncation so long captions display in full (scrollable if very tall).

*(Note: Android Gradle compilation, emulator execution, and JUnit/Room tests must be run locally in Android Studio / CI, as this environment does not include the Android SDK or JDK.)*
