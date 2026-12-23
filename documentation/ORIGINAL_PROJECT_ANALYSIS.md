# Original Project Technical Analysis

**Project:** `Revise&Revise-DonotForget` (display name: `Mind Reminder`)  
**Package / Application ID:** `com.example.reviserevise_dontforget`  
**Source of Truth:** 74 exported text files preserved verbatim in `original/` (all 18 `.java` files, Gradle build files, `AndroidManifest.xml`, 48 XML resource/layout files, and generated `README.md`).

> **Files not in the text export:** Binary assets (`icons8_back_100.png`, `win_20250807_21_54_00_pro.jpg`, `example_appwidget_preview.png`, mipmap `.webp` icons, `gradle-wrapper.jar`), `.gitignore` files, `AndroidManifest.txt`, and excluded sensitive/local files (`local.properties`, `app/google-services.json`, `keystore.properties`).

---

## 1. Build & Platform Configuration
- **AGP:** `8.9.1` | **Gradle Wrapper:** `8.14.5` | **Java:** `21`
- **SDK:** `minSdk = 26` (Android 8.0), `targetSdk = 35` (Android 15), `compileSdk = 36`
- **UI Toolkit:** Android View System + Material 3 (`viewBinding = true`, `compose = false`)
- **Versioning:** `versionCode = 1`, `versionName = "1.0"`
- **Portability issue:** `original/gradle.properties` hardcodes `org.gradle.java.home=C:/Program Files/Java/jdk-21`.
- **Network config:** `network_security_config.xml` permits cleartext HTTP to `10.0.2.2` and `192.168.0.6`.
- **Unused / questionable deps:** `firebase-crashlytics-buildtools` (build tool artifact included as `implementation`), `glide` (never imported), `okhttp` (never used), `gson` (unused), `navigation-*` (references missing fragments in `mobile_navigation.xml`), deprecated `localbroadcastmanager`.

---

## 2. Actual Architecture
Direct Activity-to-`SQLiteOpenHelper` architecture (every screen, receiver, service, widget, and worker constructs `new AddAndRetrieveTopic(context)` directly):
- **Launcher:** `MainActivity1` (`homescreen.xml`)
- **Screens:** `ReadTopic`, `EditTopic`, `ManageTopics` (all `exported="false"`)
- **Legacy prototype:** `MainActivity` (`activity_main.xml`) — **not declared in `AndroidManifest.xml`**; contains early echo prototype and commented-out `status1`/`status2`/`status3` decision logic.
- **Background:** `AlarmScheduler` → `DailyUpdateReceiver` → `NotificationHelper` + `BootReceiver`. `UpdateWorker` is **never enqueued**.
- **On-device AI:** `GgufService` (unbound `Service` using `LocalBroadcastManager`) + `ModelDownloader` (`AsyncTask` + `HttpURLConnection`).
- **Widget:** `AppWidgetProvider` (`ACTION_READ`, `ACTION_NEXT`, `ACTION_PREVIOUS`).
- **Firebase:** Single read-only RTDB listener on node `"todayquote"` in `MainActivity1`.

---

## 3. SQLite Database Schema (`TopicTitle.db`, version `16`)
Six tables managed by `AddAndRetrieveTopic.java`:

1. **`RevisionContent`**: `topicID` (TEXT PK), `TopicTitle` (TEXT NOT NULL UNIQUE), `BulletPoints` (TEXT NOT NULL), `TopicSummary` (legacy), `SummarizedContent` (legacy), `TopicHash` (INTEGER — receives `String.valueOf(hash)`), `summary_text`, `assignments`, `pending_tasks`, `subjects`, `summary_status` (0=none, 1=generating, 2=ready, 3=error), `summary_generated_at`, `summary_version` (INTEGER), `blobImages` (legacy BLOB), `date` (TEXT NOT NULL), `addedtoday` (unused).
2. **`RevisionSchedule`**: `dateadded`, `topicID` (TEXT PK, no FK), `firstrevision`, `status1`, `secondrevision`, `status2`, `thirdrevision`, `status3`.
3. **`TopicImages`**: `imgID` (INTEGER PK AUTOINCREMENT), `topicID` (FK → `RevisionContent` `ON DELETE CASCADE`), `imgData` (BLOB). *Note: `PRAGMA foreign_keys = ON` is never enabled; cascade deletion is handled manually inside `deleteTopic()`.*
4. **`AISummaries`**: `summaryType` (TEXT PK: `'added_today'` / `'revision_today'`), `summaryText`, `lastTopicId` (stores composite state key `"v7:count:sumHash:sumVer:deletedCount"`), `lastUpdated`.
5. **`DeletedContent`**: `topicID` (TEXT PK), `TopicTitle`, `BulletPoints`. Populated on delete, never read or cleared anywhere.
6. **`DailyStats`**: `date` (TEXT PK), `revision_done` (INTEGER DEFAULT 0).

**Migrations:** Incremental v4–v16 (including legacy `blobImages` migration into `TopicImages` at v7). `oldVersion < 16` is empty; migration exceptions are silently ignored.

**Key DB defects:**
- `topicID` uses `System.currentTimeMillis()` (collision risk on rapid inserts).
- No explicit secondary indexes.
- Shared `SQLiteOpenHelper` connections closed inside some methods while other methods return open `Cursor`s.
- Raw JPEG-70 BLOB storage without downscaling (risks `CursorWindow` ~2 MB limit / `SQLiteBlobTooBigException`).
- Silent `catch (Exception ignored)` hides duplicate-title and SQL failures.

---

## 4. Spaced-Repetition Schedule (Verified Exact Code Math)
In `AddAndRetrieveTopic.insertNewTopic()`:
- **Day 1 (initial study):** `today` (`+0 days`)
- **Day 3 (1st revision):** `today + 2 days` (`cal.add(DATE, 2)`)
- **Day 7 (2nd revision):** `today + 6 days` (`cal.add(DATE, 4)` after 1st)
- **Day 14 (3rd revision):** `today + 13 days` (`cal.add(DATE, 7)` after 2nd)

This is **1-based inclusive counting** (preserved verbatim by user decision in `enhanced/`).

**Confirmed bugs in original scheduling & status code:**
1. `updateScheduleIfNotCovered()` only checks **yesterday** (`-1 day`), stranding missed topics after 2+ day gaps; it is also never invoked when `MainActivity1` opens.
2. `markAsRead()` silently returns `0` if an overdue topic was not rolled forward to today.
3. `MainActivity1.loadRevisionList()` computes `allDone = !topicIDs.isEmpty()`, but `setupDashboard()` filters out `status == 1`, so `allDone` is `false` when every topic is completed.
4. `EditTopic.updateRevisionStatusBadge()` checks `status.contains("done")` (lowercase), while `getTopicRevisionStatusText()` returns `"Done today"` (capital `D`), preventing the green badge.
5. `getTopicRevisionStatusText()` checks whether all 3 stages are complete rather than whether today's scheduled stage is complete.

---

## 5. Local AI Findings
1. **Library identity (verified):** `GgufService.java` imports `org.nehuatl.llamacpp.LlamaAndroid`, which is actually the package namespace shipped inside `io.github.ljcamargo:llamacpp-kotlin:0.4.0` (declared in `app/build.gradle.kts`). *(Corrected from earlier review note.)*
2. **Native crash risk:** Comments acknowledge `SIGSEGV` when Java `Future.cancel(true)` interrupts waiting while native completion continues using the context.
3. **Android 14/15 service gap:** `GgufService` declares no `foregroundServiceType`, never calls `startForeground()`, and uses deprecated `LocalBroadcastManager`.
4. **Model download UX:** `ModelDownloader` uses deprecated `AsyncTask`, ignores `okhttp`, and both callers leave `onProgress(int)` empty. No checksum or free-space verification.
5. **Double dialog bug:** `EditTopic` invokes `generateAISummary()` and `checkModelAndPromptManual()` back-to-back, stacking two model prompts.
6. **Destructive cleanup:** `MainActivity1` (`summaries_cleared_v10`) deletes saved summaries and the downloaded `Qwen2.5-1.5B-Instruct-Q4_K_M.gguf` file once.
7. **Summary cache bug:** `getDataStateKey(isAddedToday)` filters by `date = today` even for `"revision_today"`.
8. **Code duplication:** Model picker/copy/download/`isGGUF()` logic is duplicated across `MainActivity1` and `EditTopic`.

---

## 6. Background, Notifications, Widget & Images
- **Background:** `AlarmScheduler` fires at midnight (`00:00:00`) using `USE_EXACT_ALARM` (Play Store policy risk). `UpdateWorker` is never enqueued and posts ongoing notifications to non-existent channel `"REVISION-REMAINDER"`.
- **Widget:** Uses `getTodayTopics()` (misses `status >= 2` overdue topics and includes `status == 1` done topics), leaks `dbHelper`, does not clear stale `topic_*` keys, and leaves `gototopic` unclickable.
- **Image Viewer:** `ImageDialogHelper` passes raw `Bitmap` objects inside Fragment `Bundle` args (`TransactionTooLargeException` risk over ~1 MB Binder limit). No image downscaling prior to compression.
- **Encoding artifacts:** Mojibake strings present in exported Java/XML files (`"â€¢ "`, `"â ³"`, `"â€”"`).

---

## 7. Firebase & README Discrepancies
| Generated README Claim | Actual Code Reality |
|---|---|
| Full Firebase backup & topic/schedule sync | Single read-only `"todayquote"` listener in `MainActivity1` |
| `org.nehuatl.llamacpp:llama-android` | Gradle declares `io.github.ljcamargo:llamacpp-kotlin:0.4.0` (Maven coordinate for the same `org.nehuatl.llamacpp` library) |
| `ModelDownloader` progress tracking | `onProgress()` empty in both callers; deprecated `AsyncTask` |
| `UpdateWorker` periodic sync & notifications | Dead code (never enqueued); wrong channel ID; no sync |
| `EditTopic` edits schedule dates | Title, content, images, summary only |
| `ReadTopic` shows AI summaries | AI summary bottom sheet lives in `EditTopic` only |
| `ManageTopics` filters topics | Static chronological groups only; no search/filter |
| Glide image management | Dependency declared, never imported |
| `minSdk 24` / Gradle `8.11.1` | `minSdk 26` / Gradle `8.14.5` |
| MIT License (`LICENSE` file) | No `LICENSE` file exists |
