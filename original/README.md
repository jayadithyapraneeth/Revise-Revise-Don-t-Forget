# Revise & Revise - Don't Forget

**Revise & Revise - Don't Forget** is a feature-rich native Android application designed to help users retain knowledge through spaced repetition scheduling, on-device local AI summarization, cloud sync, and interactive home screen widgets.

---

## ðŸš€ Key Features

* **ðŸ“… Spaced Repetition System (SRS):** Automatically schedules 1st, 2nd, and 3rd revisions for every topic created, tracking progress and ensuring topics are reviewed at optimal intervals.
* **ðŸ§  Local On-Device AI Summarization:** Integrates `llama.cpp` (`LlamaAndroid`) to generate AI-powered summaries of topics and daily revision workloads using lightweight GGUF models (`Qwen2.5-1.5B-Instruct-Q4_K_M` / `Gemma-2B`) entirely offline without external API costs.
* **ðŸ’¾ Local SQLite Storage:** Uses custom `SQLiteOpenHelper` database schema storing topic titles, content, bullet points, revision schedules, attached images, and AI summaries.
* **â˜ï¸ Firebase Realtime Database Sync:** Provides seamless backup and sync across devices for revision content and schedule metadata.
* **ðŸ–¼ï¸ App Widget Support:** Home screen widget allows users to view today's due revision topics, cycle through them, and open topic details directly.
* **ðŸ”” Daily Background Scheduling & Notifications:** Uses `AlarmManager`, `WorkManager`, and `BroadcastReceiver` (`DailyUpdateReceiver`, `BootReceiver`) to trigger daily revision reminders and system notifications.
* **ðŸ“· Image Attachments:** Attach image snapshots to topics, stored in local database tables and previewable with full-screen zoom dialogs.

---

## ðŸ“ Architecture & Tech Stack

```
+-------------------------------------------------------------------------+
|                              Presentation Layer                         |
|   MainActivity1  *  ReadTopic  *  EditTopic  *  ManageTopics            |
|   AppWidgetProvider  *  ImageDialogHelper  *  Material Design 3       |
+------------------------------------+------------------------------------+
                                     |
+------------------------------------+------------------------------------+
|                               Domain & Services                         |
|   GgufService (Local LLM Inference via LlamaAndroid)                    |
|   ModelDownloader (Automatic GGUF Model Downloader)                     |
|   AlarmScheduler  *  DailyUpdateReceiver  *  UpdateWorker               |
+------------------------------------+------------------------------------+
                                     |
+------------------------------------+------------------------------------+
|                              Data Storage Layer                         |
|   AddAndRetrieveTopic (SQLiteOpenHelper - TopicTitle.db)               |
|   Firebase Realtime Database (Cloud Sync & Backup)                      |
+-------------------------------------------------------------------------+
```

### Stack Components
* **Language:** Java 17 / 21
* **UI Framework:** Android View System, Material Design 3 (`com.google.android.material`)
* **Local Database:** SQLite (`AddAndRetrieveTopic.java`)
* **Local AI Engine:** `LlamaAndroid` (`org.nehuatl.llamacpp:llama-android`), executing `.gguf` models
* **Cloud Sync:** Firebase Realtime Database (`com.google.firebase:firebase-database`)
* **Background Processing:** `WorkManager` (`androidx.work`), `AlarmManager`, `ForegroundService`
* **Image Management:** Glide (`com.github.bumptech.glide`), PhotoView (`com.github.chrisbanes:PhotoView`)

---

## ðŸ—‚ï¸ Database Schema (`TopicTitle.db`)

The app manages local data using `AddAndRetrieveTopic.java` with versioned migration strategies across six primary tables:

1. `RevisionContent`: Stores topic ID, title, bullet points, topic summary, summary status, created date, and flags.
2. `RevisionSchedule`: Tracks scheduled dates and completion statuses (`status1`, `status2`, `status3`) for 1st, 2nd, and 3rd revisions.
3. `TopicImages`: Stores topic image attachments as BLOB entries linked via `topicID`.
4. `AISummaries`: Caches aggregated daily and topic-level AI summaries.
5. `DeletedContent`: Keeps track of deleted items for sync synchronization.
6. `DailyStats`: Stores historical completion data and statistics.

---

## âš™ï¸ Key Classes & Modules

| Class Name | Description |
|---|---|
| [`MainActivity1`](app/src/main/java/com/example/reviserevise_dontforget/MainActivity1.java) | Main entry point; handles topic creation, daily revision lists, summary cards, and manual sync triggers. |
| [`AddAndRetrieveTopic`](app/src/main/java/com/example/reviserevise_dontforget/AddAndRetrieveTopic.java) | Central SQLite helper managing tables, database migrations, CRUD operations, and schedule status updates. |
| [`GgufService`](app/src/main/java/com/example/reviserevise_dontforget/GgufService.java) | Background service running local LLM inference using GGUF models with watchdog timeout protection. |
| [`ModelDownloader`](app/src/main/java/com/example/reviserevise_dontforget/ModelDownloader.java) | Downloads GGUF model files over HTTP with progress tracking and retry logic. |
| [`AppWidgetProvider`](app/src/main/java/com/example/reviserevise_dontforget/AppWidgetProvider.java) | Implements home screen app widget updates, topic navigation (Next/Previous), and detail launches. |
| [`AlarmScheduler`](app/src/main/java/com/example/reviserevise_dontforget/AlarmScheduler.java) | Schedules daily midnight alarms using `AlarmManager` to refresh revision queues. |
| [`DailyUpdateReceiver`](app/src/main/java/com/example/reviserevise_dontforget/DailyUpdateReceiver.java) | Handles midnight broadcast events to update revision statuses and post notifications. |
| [`UpdateWorker`](app/src/main/java/com/example/reviserevise_dontforget/UpdateWorker.java) | WorkManager periodic task responsible for background data sync and notification management. |
| [`EditTopic`](app/src/main/java/com/example/reviserevise_dontforget/EditTopic.java) | Activity for viewing, editing, and updating existing topics and schedule dates. |
| [`ReadTopic`](app/src/main/java/com/example/reviserevise_dontforget/ReadTopic.java) | Full-screen view for reading topic content, images, and AI summaries. |
| [`ManageTopics`](app/src/main/java/com/example/reviserevise_dontforget/ManageTopics.java) | Lists and filters all stored topics for management or deletion. |
| [`NotificationHelper`](app/src/main/java/com/example/reviserevise_dontforget/NotificationHelper.java) | Utility for building and displaying Android system notifications for scheduled revisions. |
| [`ImageDialogHelper`](app/src/main/java/com/example/reviserevise_dontforget/ImageDialogHelper.java) | Displays dialogs for full-size topic image viewing and zoom operations. |

---

## ðŸ› ï¸ Build & Setup Instructions

### Prerequisites
* **Android Studio:** 2024.1+ (Ladybug / Meerkat or newer)
* **JDK:** Java 21 (JetBrains Runtime 21 recommended)
* **Gradle:** 8.11.1
* **Android Gradle Plugin (AGP):** 8.9.1
* **Target SDK:** 35 (Android 15) | **Min SDK:** 24 (Android 7.0)

### Getting Started

1. **Clone the Repository:**
   ```bash
   git clone https://github.com/your-username/ReviseReviseDontForget.git
   cd ReviseReviseDontForget
   ```

2. **Configure Local AI Model (Optional for AI Summaries):**
   * Download a compatible `.gguf` model file (e.g., `Qwen2.5-1.5B-Instruct-Q4_K_M.gguf`).
   * Place the `.gguf` file into the app's internal files directory (`/data/data/com.example.reviserevise_dontforget/files/`), or trigger the model prompt inside the app to let `ModelDownloader` download it automatically.

3. **Firebase Setup (Optional for Sync):**
   * Place your `google-services.json` configuration file into the `app/` module directory.

4. **Build & Run:**
   * Open the project in Android Studio.
   * Sync Gradle dependencies (`gradle_sync`).
   * Run the app on an Android device or emulator running Android 7.0 (API 24) or higher.

---

## ðŸ“„ License

This project is licensed under the MIT License - see the LICENSE file for details.
