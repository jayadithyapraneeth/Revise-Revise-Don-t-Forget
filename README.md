# Revise & Revise – Don't Forget

**Repository Visibility:** Private  
**License:** No license currently specified (all rights reserved by the author).

This repository preserves the original Android MVP alongside its independently engineered successor as **two separate, self-contained Android Studio projects**.

---

## Repository Layout

```text
Revise-Revise-Don't-Forget/
├── original/         # READ-ONLY preserved original Java + XML Views MVP (com.example.reviserevise_dontforget)
├── enhanced/         # Independent Kotlin + Jetpack Compose + Room successor (com.reviserevise.enhanced)
├── documentation/
│   ├── ORIGINAL_PROJECT_ANALYSIS.md
│   ├── ORIGINAL_PROJECT_HISTORY.md
│   ├── ENHANCEMENT_ROADMAP.md
│   ├── ARCHITECTURE.md
│   ├── CHANGELOG.md
│   └── ORIGINAL_CHECKSUMS.sha256
└── .gitignore
```

---

## Core Learning Philosophy (Preserved in Both Projects)

Instead of daily rote memorisation, each studied topic is revisited at structured inclusive intervals (matching the original application's exact date math):

| Exposure | Inclusive Day | Offset from Study Date |
|---|---|---|
| Initial Study | Day 1 | `+0 days` |
| 1st Revision | Day 3 | `+2 days` |
| 2nd Revision | Day 7 | `+6 days` (`+4` after 1st) |
| 3rd Revision | Day 14 | `+13 days` (`+7` after 2nd) |

---

## `original/` vs. `enhanced/`

| Aspect | `original/` (Preserved MVP) | `enhanced/` (Independent Successor) |
|---|---|---|
| Status | **READ-ONLY — never modified** | Active incremental development |
| Application ID | `com.example.reviserevise_dontforget` | `com.reviserevise.enhanced` |
| Language & UI | Java 21, Android Views, Material 3 | Kotlin, Jetpack Compose, Material 3 |
| Local DB | Custom `SQLiteOpenHelper` (`TopicTitle.db`, v16) | Room (SQLite) with enforced FKs, UUIDs, indexes & file-based image storage |
| AI Architecture | Unbound `GgufService` (on-device) | Offline-first `AiInferenceProvider` (local on-device GGUF primary; optional future remote HTTP Cloud AI offload for lower latency — disabled by default, no server required) |
| Cloud Usage | Single Firebase RTDB read (`todayquote`) | No mandatory cloud or auth dependency; local JSON backup/restore planned |
| Verification Tag | `original-mvp-preserved` | Tagged per completed stage |

> **Completeness note for `original/`:** All 74 text/source/config/XML files from the Android Studio export are preserved verbatim inside `original/`. Binary assets (`*.png`, `*.webp`, `*.jpg`, `gradle-wrapper.jar`) and sensitive/local files (`local.properties`, `app/google-services.json`, `keystore.properties`) were omitted by the exporter and should be restored directly from your local project folder if building `original/` standalone. See `documentation/ORIGINAL_PROJECT_ANALYSIS.md` for details.

---

## Preserving `original/` Before Every Commit

```bash
# Verify every preserved file against its original SHA-256 checksum
sha256sum -c documentation/ORIGINAL_CHECKSUMS.sha256

# Create the preservation tag on your local Git repository
git tag -a original-mvp-preserved -m "Preserved original Java/Views MVP"
```
