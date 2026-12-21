# Enhanced Application Architecture (`enhanced/`)

## Why Kotlin + Jetpack Compose + Room + Coroutines?
| Change from `original/` | Concrete Benefit | Trade-off |
|---|---|---|
| **Kotlin** instead of Java | Null-safety, concise data classes, first-class Coroutines & Compose | New syntax for Java-only readers (kept straightforward & commented) |
| **Jetpack Compose** instead of XML Views | Declarative UI removes `findViewById`, duplicated layouts, and `LinearLayout`-in-`ScrollView` scaling limits | Different UI mental model from XML |
| **Room** instead of raw `SQLiteOpenHelper` | Compile-time SQL checks, enforced foreign keys, safe migrations, reactive `Flow` queries, eliminates leaked `Cursor` / premature `db.close()` bugs | Annotation/KSP build setup |
| **File-based image storage** instead of BLOBs | Avoids SQLite `CursorWindow` (~2 MB) limits and `TransactionTooLargeException` Binder crashes | Must delete orphaned image files alongside topic cleanup |
| **WorkManager** instead of midnight `AlarmManager` | Play-policy safe (no `USE_EXACT_ALARM`), survives reboots & Doze cleanly | Inexact delivery window (appropriate for daily study reminders) |
| **`AiInferenceProvider` interface** | Cleanly decouples UI from local GGUF inference and future optional low-latency Cloud AI server offload | Small extra interface layer |

No unnecessary frameworks (no Hilt/Dagger boilerplate, no Firebase auth, no remote backend required). Simple manual dependency wiring in `MindReminderApp` keeps the entire codebase easy to read, learn, and maintain.

---

## Package Structure (`com.reviserevise.enhanced`)

```text
com.reviserevise.enhanced/
├── MindReminderApp.kt                     # App container: Room DB, Repository, AI providers, WorkManager
├── MainActivity.kt                        # Edge-to-edge Compose host & notification permission prompt
├── domain/
│   ├── model/Models.kt                    # Topic, RevisionSchedule, RevisionStage, RevisionStatus, AiSummary
│   ├── schedule/RevisionScheduleCalculator.kt  # Pure Kotlin: +2/+6/+13 offsets, multi-day rollover, stats
│   └── ai/AiInferenceProvider.kt          # Provider interface + LocalGgufAiProvider + OptionalCloudAiProvider
├── data/
│   ├── local/
│   │   ├── Entities.kt                    # 7 Room entities with real FKs & indexes
│   │   ├── Daos.kt                        # TopicDao, ScheduleDao, SummaryDao, StatsDao
│   │   └── EnhancedRevisionDatabase.kt    # Room DB definition (v1, foreign_keys enforced by Room)
│   ├── repository/TopicRepository.kt      # Local-first CRUD, duplicate-title handling, soft delete & restore
│   └── backup/LocalBackupManager.kt       # Local JSON export/import snapshot schema (no cloud required)
├── background/
│   ├── NotificationHelper.kt              # Single consistent channel ("revision_reminders")
│   └── DailyRevisionWorker.kt             # WorkManager daily rollover + reminder + widget refresh
├── widget/
│   └── RevisionWidgetProvider.kt          # Direct PendingIntent.getActivity, due + overdue filter
└── ui/
    ├── theme/Theme.kt                     # Material 3 Light/Dark theme
    ├── navigation/AppNavHost.kt           # Dashboard, ReadTopic, EditTopic, ManageTopics, Settings
    └── screens/                           # Clean, readable Compose screens
```

---

## AI Inference Strategy (Offline-First + Optional Cloud Offload)

```text
User requests summary
        │
        ▼
AiInferenceCoordinator
        ├── Mode: LOCAL_ONLY (default)  ──► LocalGgufAiProvider (on-device, works offline)
        └── Mode: PREFER_CLOUD_OFFLOAD  ──► OptionalCloudAiProvider (user-configured HTTPS server)
                  (if enabled & online)          │ (timeout / offline / no server configured)
                                                 └──► Fallback to LocalGgufAiProvider
```

- **Cloud AI is strictly optional and stateless** — used only to offload heavy LLM compute for lower latency on lower-end phones when a remote server exists.
- **No user account, no Firebase auth, and no hardcoded server URL or API key.**
- AI output is stored separately in `ai_summaries` and `revision_topics` summary metadata — **never mutating or replacing the learner's original notes**.
