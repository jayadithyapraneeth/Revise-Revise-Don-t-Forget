
# Mind Reminder
**An Android-based spaced-revision and knowledge-retention application that automatically schedules topic revisions using a predefined 1–3–7–14 day cycle, supported by structured notes, image references, and AI-assisted summarisation.**

Mind Reminder helps learners organise study topics, preserve concise revision notes, attach reference images, and revisit previously learned material through a structured revision schedule. The project evolved from an independently developed Java Android application into an enhanced Kotlin implementation with a more modular architecture and expanded productivity features.

The repository preserves both implementations:

- **Original application (`/original`)** — Java, Android Views, and SQLite.
- **Enhanced application (`/enhanced`)** — Kotlin, Jetpack Compose, Room, WorkManager, and an extensible AI inference layer.


## 1. Project Motivation

Mind Reminder was built around a simple learning principle: **remembering what you learn requires revisiting it at the right intervals.**

Conventional reminder applications generally allow users to create reminders or define their own schedules. However, learners often do not know how frequently they should revisit a topic to retain it over time. Defining and maintaining individual revision schedules can itself become an unnecessary task.

Mind Reminder addresses this problem through a predefined spaced-revision approach. Every newly learned topic automatically follows a fixed **1–3–7–14 day revision cycle**, without requiring the user to configure individual reminders or manually calculate revision dates.

The application follows this default progression:

| Revision stage | Scheduled day | Interval |
|---|---:|---:|
| Initial learning | Day 1 | — |
| First revision | Day 3 | +2 days |
| Second revision | Day 7 | +4 days |
| Third revision | Day 14 | +7 days |

The intention is to make revision a natural part of the learning process rather than another scheduling responsibility. Users concentrate on learning and recording important information, while the application manages when topics should return for revision.

Beyond scheduling, Mind Reminder provides a structured space to preserve topic notes, attach visual references, track revision progress, and use AI-assisted summarisation to support recall.

## 2. Original Java Application

The original version was developed using Java and traditional Android Views/XML layouts.

### Core Features

- Create, edit, read, and manage learning topics.
- Organise topic notes using bullet-point content.
- Attach images to topics for additional reference.
- **Image attachments:** Attach visual references, diagrams, screenshots, or other supporting images to individual learning topics, keeping relevant study material together with the corresponding notes.
- Maintain revision schedules and track revision status.
- Display dashboard statistics and daily revision information.
- Provide daily reminders and a home-screen widget.
- Generate structured AI-assisted summaries using an integrated local GGUF model workflow.


### Revision Schedule

The original revision cycle uses the following intervals:

| Stage | Scheduled day | Interval from previous stage |
|---|---:|---:|
| Initial learning | Day 1 | — |
| First revision | Day 3 | +2 days |
| Second revision | Day 7 | +6 days |
| Third revision | Day 14 | +13 days |

The schedule is based on the topic's initial learning date and subsequent revision stages.

### Original Database Design

The Java application uses SQLite through `SQLiteOpenHelper`. Its database is organised around six tables:

- `RevisionContent`
- `RevisionSchedule`
- `TopicImages`
- `AISummaries`
- `DeletedContent`
- `DailyStats`

The original implementation also contains database-version migration logic to evolve the schema as the application developed.

## 3. Enhanced Kotlin Application

The enhanced version expands the original application's functionality and adopts a more modular Android architecture.

### Technology Stack

- Kotlin
- Jetpack Compose
- Room Persistence Library
- WorkManager
- Android Jetpack components
- Local GGUF model integration
- Optional remote AI inference provider

### Architecture and Data Management

The enhanced application uses Room with entities, DAOs, repositories, relationships, indexes, and foreign-key constraints to organise persistence.

Revision scheduling is separated into domain logic through `RevisionScheduleCalculator.kt`. This preserves the original revision intervals while handling overdue revisions and schedule progression.

### Revision and Productivity Features

- Topic management and structured revision content.
- Revision history and completion tracking.
- Undo support for completed revision actions.
- Soft deletion with a trash/recovery workflow.
- Search, filtering, and sorting of topics.
- Background revision maintenance and reminder scheduling through WorkManager.  
- **Home-screen widget:** Provides revision information directly on the Android home screen, reducing the need to open the application repeatedly. The enhanced implementation supports different widget display modes, including pinned topics and topics due for revision, with background refresh coordinated through the application's scheduling workflow.
   
The revision workflow is designed around the application's predefined 1–3–7–14 schedule. Topics progress through their revision stages as the learner completes reviews. The application also manages overdue revisions and maintains revision status, allowing learners to track their progress without manually creating or procastinating individual reminders.



### Image Attachments and Storage

The enhanced application allows users to attach multiple visual references to individual learning topics. Each attached image can also have its own **caption**, enabling users to record relevant explanations, context, observations, or important information associated with that particular image.

This makes image attachments more than passive references: users can preserve the reason an image matters alongside the topic's written revision material.

The enhanced implementation also improves image storage compared with the original database-oriented approach. Instead of storing image data directly as SQLite BLOBs, it uses app-private file storage, keeping image files separate from the structured Room database records.

The image-management workflow includes:
- Importing and attaching images to topics.
- Adding relevant captions to individual images.
- Downsampling and compression to manage storage requirements.
- EXIF orientation correction to preserve the intended image orientation.
- Safe file-path handling and cleanup of stored image files.


### Backup and Restore

The enhanced application includes local backup and restoration through `LocalBackupManager.kt`.

The backup workflow serialises and restores supported application data, including topic content, AI summaries, and revision schedules/statuses.

**Current limitation:** Attached image files and revision-history records are not included in the current backup payload. A restored backup therefore does not represent a complete copy of every item stored by the application.

## 4. AI-Assisted Summarisation

AI-assisted summarisation is available in both generations of the application.

The original Java version integrates local GGUF inference through its model-management and inference components.

The enhanced version introduces an `AiInferenceProvider` abstraction. It supports local inference as the offline-oriented path and an optional remote provider, with fallback to local inference when the remote service is unavailable or fails.

The summarisation workflow produces structured learning information, such as:

- Subject or topic information.
- Assignments and pending tasks.
- Important points to retain for later revision.

The enhanced implementation also includes summary caching and invalidation when the underlying topic notes change.

Model management includes checks such as GGUF header validation, SHA-256 verification, available-storage checks, and ABI compatibility validation.

The project integrates with an inference runtime; it does not claim to implement the underlying native model-inference engine.

## 5. Background Work and Notifications

The enhanced version uses WorkManager for scheduled background maintenance rather than relying exclusively on an exact-midnight alarm approach.

The daily worker coordinates revision-state updates, overdue-topic handling, reminder-related work, and widget refreshes.

This separates recurring maintenance from the application's foreground UI lifecycle.

## 6. Testing

The enhanced project includes tests covering important application logic and persistence behaviour.

The test coverage includes:

- Revision scheduling and overdue rollover.
- Backup parsing, validation, and restoration.
- AI inference contracts and summary-related behaviour.
- Model validation.
- Widget and background-scheduling logic.
- Room database integrity and relationship behaviour.
- Duplicate-title rejection and foreign-key cascade behaviour.
- Deleted-topic recovery and revision-completion undo workflows.

The repository contains both JVM unit tests and Android instrumented tests. Test presence documents the intended verification coverage; it should not be interpreted as a claim that every test has passed on every environment.

## 7. Project Evolution

The project demonstrates an evolution from a Java-based Android application with direct SQLite management into a more modular Kotlin application.

| Area | Original implementation | Enhanced implementation |
|---|---|---|
| Language | Java | Kotlin |
| UI | Android Views/XML | Jetpack Compose |
| Persistence | SQLiteOpenHelper | Room |
| Revision logic | Original scheduling implementation | Dedicated schedule calculator |
| Background work | Original reminder approach | WorkManager |
| Image storage | Database-oriented storage | App-private files |
| AI integration | Local GGUF workflow | Provider abstraction, local inference, optional remote provider |
| Data recovery | Original data-management workflow | Local backup, restore, trash, and undo features |

The enhanced version preserves the original spaced-revision concept while extending the application's architecture and user workflows.

## 8. Repository Structure

```text
Mind-Reminder/
├── original/                 # Original Java Android application
├── enhanced/                 # Enhanced Kotlin Android application
└── documentation/             # Project architecture, history, and roadmap
```

The repository also contains project-generation and development-support files. The Android applications are the primary deliverables.

## 9. Documentation

The `documentation/` directory contains supporting material covering the application's architecture, original implementation, project history, enhancement roadmap, and release considerations.

These documents provide additional context on how the project evolved and why particular implementation decisions were made.

## 10. Scope and Limitations

Mind Reminder is an evolving personal learning and revision application. Some capabilities have implementation-specific limitations, including the current backup exclusions described above.

The local AI workflow depends on compatible model files and device resources. Remote inference availability depends on the configured provider and network connectivity.

## 11. Project Ownership and Development

The original Java Android application and its local AI integration were developed independently.

The enhanced Kotlin version was developed through an AI-assisted workflow. The application direction, feature requirements, architecture decisions, and iterative verification were guided through hands-on development and testing.

The two implementations are preserved to show the project's progression rather than presenting the enhanced version as an unrelated replacement.

---

**Repository:** [Mind Reminder](https://github.com/jayadithyapraneeth/Revise-Revise-Don-t-Forget)
