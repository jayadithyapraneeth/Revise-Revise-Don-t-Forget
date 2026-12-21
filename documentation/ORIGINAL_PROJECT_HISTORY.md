# Original Project History

**Revise & Revise – Don't Forget** (`Mind Reminder`) started as a personal learning project written by hand in Java using native Android Views and SQLite.

## Origins & Learning Philosophy
The project grew out of a straightforward study principle: rather than re-reading and memorising notes every single day, revisit a concept at spaced intervals so retention lasts longer.

The original implementation captures four exposures using 1-based inclusive counting:
- **Day 1 (`+0 days`):** First study session.
- **Day 3 (`+2 days`):** First revision.
- **Day 7 (`+6 days`):** Second revision.
- **Day 14 (`+13 days`):** Third revision.

## Early MVP & Evolution
1. **Prototype (`MainActivity.java`):** Early single-screen form that echoed a title and bullet points into a `TextView`, plus early commented-out branching logic testing `status1`, `status2`, and `status3`.
2. **Core SQLite Design (`AddAndRetrieveTopic.java`):** Author-designed relational schema growing across 16 database versions (`RevisionContent`, `RevisionSchedule`, `TopicImages`, `AISummaries`, `DeletedContent`, `DailyStats`), including migrating legacy inline BLOBs into a dedicated `TopicImages` table at v7.
3. **Working MVP (`MainActivity1`, `ReadTopic`, `EditTopic`, `ManageTopics`):** Topic creation, reading, editing, image attachments, dashboard counters, midnight alarms, notification channel, and a home-screen widget.
4. **AI-Assisted Additions:** Integration experiments for on-device GGUF summarization (`GgufService`, `ModelDownloader`), structured daily summary aggregation, Firebase quote banner, and an instrumented SQLite test suite (`AppFunctionalityTest.java`).

## Preservation Commitment
The complete exported source of this MVP is permanently preserved unmodified under `original/`, with SHA-256 verification recorded in `documentation/ORIGINAL_CHECKSUMS.sha256`. It is intentionally kept as an independent, read-only Java + Views Android Studio project.
