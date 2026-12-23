# Release Checklist (`enhanced/` Only)

Use this checklist before shipping or distributing a release build of **Revise & Revise – Don't Forget (`enhanced/`)**.

## 1. Original Project Protection
- [ ] Run `sha256sum -c documentation/ORIGINAL_CHECKSUMS.sha256` from the repo root — all 74 files in `original/` must pass unchanged.
- [ ] Confirm `enhanced/` has zero imports or dependencies on `original/` (`com.example.reviserevise_dontforget`).

## 2. Automated Tests (Android Studio / Gradle)
- [ ] JVM unit tests (`./gradlew testDebugUnitTest`):
  - `RevisionScheduleCalculatorTest` (exact `+2/+6/+13` inclusive offsets & overdue rollover)
  - `LocalBackupManagerTest` (JSON export/import validation)
  - `LocalModelCatalogTest` (HTTPS, GGUF magic header, SHA-256, ABI, storage, prompts)
  - `CloudAiContractTest` (HTTPS normalization, JSON contract, offline fallback)
  - `RevisionWidgetStateTest` (actionable filtering, index wrapping, nav visibility)
  - `DailyRevisionWorkerTest` (daily reminder delay math & hour clamping)
- [ ] Instrumented Room tests (`./gradlew connectedDebugAndroidTest`):
  - `DatabaseIntegrityTest` (FK cascades, duplicate-title check, multi-day rollover, backup restore, trash restore, revision history logging)

## 3. Release Build & R8/ProGuard
- [ ] Build minified release APK/AAB (`./gradlew assembleRelease` or `bundleRelease`) with `isMinifyEnabled = true` and `isShrinkResources = true`.
- [ ] Verify no missing-class warnings for Room, WorkManager, OkHttp, or `RevisionWidgetProvider` (`app/proguard-rules.pro`).
- [ ] Store signing keystore and passwords strictly outside Git (never commit `*.jks`, `*.keystore`, or `keystore.properties`).

## 4. Manual Device / Emulator Verification (API 26–35)
- [ ] **Core schedule rule:** Confirm newly added topics schedule Day 3 (`+2`), Day 7 (`+6`), Day 14 (`+13`) with **no** manual reschedule option; missed revisions roll over automatically as Overdue.
- [ ] **Home & browsing:** Check **Browse All Topics**, **Recently Added**, search, filter chips, sort chips (`Newest`, `Oldest`, `Title A–Z`, `Next Due`).
- [ ] **Images:** Attach multiple photos, open full-screen viewer, swipe left/right at `1x`, double-tap to zoom, pan, swipe past edge to switch images, delete topic and confirm image files are removed from storage.
- [ ] **Recovery & history:** Delete a topic (confirmation dialog), restore it from **Deleted Topics**, verify duplicate-title rejection, and check completed stages appear under **Revision History**.
- [ ] **Backup & restore:** Export JSON backup via SAF, restore it, confirm duplicate titles are skipped without overwriting existing notes.
- [ ] **Widget:** Add widget to home screen; confirm `<` / `>` buttons hide when `<= 1` due/overdue topic exists, tapping cycles cleanly when `2+` exist, tapping the card opens the app, and removing the widget clears its state cleanly.
- [ ] **Offline & Doze:** Confirm notifications use channel `"revision_reminders"` (no `USE_EXACT_ALARM`), reminders survive app restart/reboot, and turning on Airplane Mode keeps every core feature working.
- [ ] **AI options:** Confirm offline `.gguf` import works cleanly, optional Cloud AI rejects `http://`, **Test Server** reports unreachable hosts gracefully, and **AI Summary** falls back to offline mode when cloud fails (never modifying saved notes).

## 5. Repository Hygiene
- [ ] Keep repository Private (per author decision) with no `LICENSE` file until you choose one.
- [ ] Confirm `.gitignore` excludes `local.properties`, keystores, `google-services.json`, `*.gguf`, and build outputs.
- [ ] Verify live on-device AI summary generation with an imported `.gguf` model using `io.github.ljcamargo:llamacpp-kotlin:0.4.0` (wired behind `GgufRuntimeBridge` via `LlamaCppRuntimeBridge`) on a 64-bit Android device or emulator.
