# Outflow feature tracker

The [PRD](PRD.md) defines v1 scope and acceptance. This tracker records delivery status and the evidence needed to close each feature. The workspace currently contains planning documents, so Android implementation items start as **Planned**.

Use **Planned**, **In progress**, **Blocked**, or **Verified**. When work starts, add the issue or change link in the last column. For a blocked item, record the blocker there. Move an item to **Verified** after its PRD acceptance cases pass and link the test, artifact, or manual verification record.

## Phase 0 · Setup and references

| ID | Feature or prerequisite | Evidence to close | Status |
| --- | --- | --- | --- |
| SET-01 | Android toolchain and pinned dependencies | Gradle `9.6.1`, AGP `9.5.3`, OpenJDK `25.0.4.1`, Kotlin `2.3.21`, KSP `2.3.16`, `compileSdk`/`targetSdk = 37`, `minSdk = 26`, `compose-bom 2026.09.00` (M3 `1.4.0`), Room `2.8.5`, `sqlcipher-android 4.22.0`, Hilt `2.61`, `kotlinx-serialization-json 1.11.0`, Vico `3.4.0`, `fastexcel 0.20.4` (Apache-2.0). Local `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and `processReleaseMainManifest` (no `INTERNET`) passed; `.github/workflows/android-ci.yml` added. | Verified |
| SET-02 | Minified API 26 compatibility | Verified on R8-minified `app-release.apk` (`9.2 MB`, no `INTERNET` permission) on **`Pixel_6` API 37 (`PAGE_SIZE=16384` / 16 KB)**: `sqlcipher-android 4.22.0` + Room `2.8.5` encrypted write/header-check/close/reopen passed; `kotlinx.serialization` round-trip (`പലചരക്ക്`, escaped quotes/newlines) passed; `org.dhatim:fastexcel 0.20.4` (`Apache-2.0`, no desugaring or extra R8 rules) 3-sheet `.xlsx` verified via XML parser (typed `LocalDate`, numeric INR, Malayalam glyphs `പലചരക്ക്`, `വായ്പ`, `സ്വർണ്ണ വായ്പ പലിശ`). **API 26 runtime check still pending** (local API 26 AVD skipped to save disk space; run on physical API 29 phone or CI API 26 emulator before closing). | In progress |

## Phase 1 · Core ledger

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| CORE-01 | App identity, navigation, and onboarding | Permanent `applicationId` `io.github.abhijithreji.outflow` locked. Verified on `Pixel_6` API 37: onboarding completed, 4-tab shell + Settings + Categories verified, status bar icons dynamic via `SystemBarStyle.dark/light`, nested `TopAppBar` inset fixed, Calm Blue selection roles applied. Commits `5b6a062`..`2a83470`. | Verified |
| CORE-02 | Encrypted storage and offline manifest | Verified on `Pixel_6` API 37 (`PAGE_SIZE=16384` / 16 KB): `no_backup/outflow_encrypted.db` header bytes `77 75 03 dc e1 ab c5 14 9a 06 8b c1 c3 58 50 cd` (not plaintext SQLite); persisted across force-stop/reopen; `processReleaseMainManifest` verified no `android.permission.INTERNET`; Room schema `1.json` exported and tracked (no `fallbackToDestructiveMigration()`). | Verified |
| CORE-03 | Monthly salary and history | Unit-tested in `MonthKeyTest` / `MonthlySummaryCalculatorTest` (missing vs explicit `₹0` distinct, inheritance, edit isolation). Runtime on `Pixel_6` verified `January 2027` inherited `₹50,000` from `December 2026`. Manual edit-Feb-retains-Jan tap check pending before closing. | In progress |
| CORE-04 | Quick Add and ledger | Runtime on `Pixel_6`: saved offline entry (`₹125.50`, `Groceries (പലചരക്ക്)`, `UPI`), Home updated to `Spent ₹125.50` / `Safe to spend ₹49,874.50`, persisted across force-stop & reopen, Ledger showed `1 entry` with plain positive `₹125.50` (no `−` prefix), Edit sheet opened with `₹125.50`. Manual UI tap checks for combined filters, cross-month edit, and delete + Undo pending on a non-lagging device/phone. | In progress |
| CORE-05 | Categories, caps, and Malayalam labels | Unit-tested 80% / 100% cap thresholds (`MoneyTest`, `MonthlySummaryCalculatorTest`). Runtime on `Pixel_6`: `CategoriesScreen` loaded 15 active starter categories in a single SQL query with crisp unclipped Malayalam glyphs (`പലചരക്ക്`, `ഭക്ഷണം`, `ഇന്ധനം`, `യൂട്ടിലിറ്റി ബില്ലുകൾ`, `ഷോപ്പിംഗ്`). Manual UI checks for archive-referenced category and visual amber/red cap bars pending. | In progress |
| CORE-06 | Home summary | Verified integer paise math in unit tests (`MonthlySummaryCalculatorTest`: negative budget, explicit `₹0`, unset salary, empty month) and on `Pixel_6` (`₹50,000 − ₹125.50 = ₹49,874.50` matching Ledger `Spent ₹125.50`, `Saved ₹0`; `January 2027` empty month `₹50,000`). Commitment-related cases to be added in Phase 3. | Verified |
| CORE-07 | Screenshot protection | Verified on `Pixel_6` API 37 via `dumpsys window windows` + `screencap`: `FLAG_SECURE` (`SECURE`) active on both `MainActivity` and `Quick Add` `SecureModalBottomSheet` windows when enabled (both screenshots blacked out); toggling Screenshot blocking OFF in Settings visibly allowed captures (`home_v4.png`, `settings_v5.png`, `categories_v5.png`), then re-enabled ON. Recents visual check & API 26/30 sweep tracked in `LOCK-02`. | Verified |

## Phase 2 · Backup and restore

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| BACKUP-01 | Encrypted `.etbackup` and plain JSON | Implemented (`36afbbf`, `dd6ef75`, `ecb7af5`). Unit-verified (`BackupCodecTest`, JDK 25, `0.676 s` full 600k-iter encrypt+decrypt, `0.002 s` plain JSON): versioned Room-independent DTOs, AES-256-GCM (12B nonce, 128-bit tag, canonical AAD), `PBKDF2WithHmacSHA256` 600,000 iterations + 16B salt, non-ASCII UTF-8 match vs RFC 2898 (`പലചരക്ക്-₹-🔐`), SAF `CreateDocument` launchers with plaintext warning & unrecoverable-passphrase checkbox, `no android.permission.INTERNET` verified. Pending: live SAF export test and latency benchmark on physical Android 10 (API 29) / representative low-end API 26 device. | In progress |
| BACKUP-02 | Restore and first-run recovery | Implemented (`36afbbf`..`ecb7af5`): bounded 20 MB SAF read, preview counts/timestamp before Replace all, Onboarding & `DatabaseRecoveryScreen` entry points (archives unreadable DB untouched under `.unreadable.<ts>`). Unit-verified rejection of wrong passphrase, tampered ciphertext, bad iterations/salt/nonce/version before KDF, future schema v2, broken category FK, mismatched `monthKey`, and schema-v1 non-null `opening_card_template_id`. Pending: clean second-install runtime restore test of both formats and recovery flow on device/emulator (extended Phase 3A/3B fixtures added in those phases). | In progress |
| BACKUP-03 | Safety Snapshots and clear data | Implemented (`dd6ef75`, `ecb7af5`): separate Keystore AES-256-GCM key (`outflow_safety_snapshot_key_v1`) in backup-excluded `noBackupFilesDir/safety_snapshots/`, shared `OutflowWriteGate` mutex across repositories & backup ops, single Room transaction (`PRAGMA foreign_keys = ON`) restoring records + portable settings together, 2-stage Clear all returning to onboarding. Unit-verified (`SafetySnapshotFileManagerTest`): last-2 retention, decrypt-failure / out-of-space preservation with zero leftover `.tmp` files, fresh-install skip. Pending: on-device replace/clear + snapshot rollback and injected DB write-failure rollback test. | In progress |

Complete the Phase 2 acceptance gate before using real financial data. [Backup and restore requirements](PRD.md#6-backup-restore-and-clear-data)

## Phase 3A · Core commitments

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| DUE-01 | Scheduling and template lifecycle | Implemented (`548b30e`, `5f70fdf`, `5ce5050`). Unit-verified (`ScheduleEngineTest`): day-31 clamping (Feb 28 2026 / Feb 29 2028 / Mar 31), `CUSTOM_DAYS` fixed interval, terms-edit boundary preserving past/paid/overridden rows, initial first-due validation. Exported Room schema `2.json` and verified live encrypted **`MIGRATION_1_2`** in-place upgrade on `Pixel_6` (preserved `₹50,000` salary & `₹125.50` entry); `Commitments` empty state rendered cleanly. Pending: manual on-device form/archive/delete tap checks. | In progress |
| DUE-02 | Loan EMIs and reducing-balance estimates | Implemented (`548b30e`, `5ce5050`). Unit-verified (`ScheduleEngineTest`, `EmiCalculatorTest`): 10/24 ongoing loan starts at `inst_11` and stops at `inst_24`; half-up paise interest formula; lender opening balance override; insufficient-EMI & residual-after-final flags without capitalizing interest; manual split reconciliation checks. Pending: live EMI create/post/override UI check on device. | In progress |
| DUE-03 | RDs and custom bills | Implemented (`5f70fdf`, `5ce5050`): strict category-type enforcement (`RD` → `SAVINGS`; `CUSTOM` → `COMMITMENT` or `SAVINGS`), live `Still due` + `Earlier overdue` wiring into `HomeScreen` and `MonthlySummaryCalculator`. Pending: live same-month RD Still due → Saved & Safe to spend invariance tap check on device. | In progress |
| DUE-04 | Linked payments and Undo | Implemented (`5f70fdf`, `5ce5050`): atomic `markAsPaid` / `updateLinkedPayment` / `deleteLinkedPayment` / `undoDeleteLinkedPayment` under `OutflowWriteGate`, unique `(template_id, occurrence_key)` and unique `expense_id`, conflict detection on Undo, archived-due reopen without restarting recurrence, cross-month payment-method fetch fix, linked edit routing from both Ledger and Commitment Detail. Pending: live duplicate-tap, cross-month late payment, delete + Undo tap checks. | In progress |
| DUE-05 | Commitments backup coverage | Implemented (`0253ddc`). Unit-verified (`BackupCodecTest`): backup `data_schema_version = 2` with `templates` + `payments`, in-memory `v1 → v2` migration, reverse-delete / dependency-order restore, two-pass gold parent-link checks rejecting cross-template & part-as-parent links, unsupported future schema rejection. Pending: on-device v2 export/restore round-trip check. | In progress |

## Phase 3B · Cards, gold loans, and reminders

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| CARD-01 | Card cycles, opening balance, and settlement | Implemented (`88ff8f1`, `aa231a7`, `8b87dd8`). Unit-verified (`CardCycleEngineTest`); `HomeScreen` shows `cardDueKnownPaise` + `cardUnknownCount` outside Safe to spend; `CardDetailScreen` + `CardStatementEditDialog` + `CardSettleSheet` (`SETTLEMENT` row or `₹0` no-row) + `OpeningCardBalanceSheet` wired; `Commitments → Add` shows `Credit Card` on `Pixel_6`. Pending: live device tap checks for cross-month statements, unknown/zero statements, opening balance uniqueness, and settlement exclusion from totals. | In progress |
| GOLD-01 | Gold loan renewal | Implemented (`88ff8f1`, `aa231a7`, `8b87dd8`). Unit-verified (`GoldLoanEngineTest`): in-place renewal preserving principal/open dues/history, nominal `dueDay` clamping + `CUSTOM_DAYS` interval retention; `GoldRenewMaturitySheet` with `SelectableDates` clamping enforcement and schedule preview wired. Pending: live device tap check for full renewal flow and updated Detail. | In progress |
| GOLD-02 | Gold loan part-payments | Implemented (`88ff8f1`, `aa231a7`, `8b87dd8`). Unit-verified (`GoldLoanEngineTest`): split validation, scaled interest recomputation, zero-principal behavior, explicit same-template/`GOLD_LOAN`/scheduled-interest-due checks alongside DB `ON DELETE RESTRICT` FK, later-allocation guard, Undo child branch; `GoldLoanDetailScreen` + `GoldPartPaymentSheet` (edit + delete + Undo) + `CorrectGoldInterestDialog` wired; `CommitmentsScreen` & `AppRootViewModel` compute remaining interest & exclude part-payment rows from dues. Pending: live device tap checks for partial interest, multi-due split guidance, delete + Undo, and invalid-parent guards. | In progress |
| REM-01 | Local reminders | Implemented (`aa231a7`, `e3aad9f`, `8b87dd8`). Unit-verified (`ReminderEvaluatorTest`); `DueReminderWorker` (`@HiltWorker`, generic `VISIBILITY_PRIVATE`, opaque `EXTRA_TEMPLATE_ID` only), `ReminderScheduler`, `ReminderStateStore` (outside portable backups), `POST_NOTIFICATIONS` present in merged release manifest (still zero `INTERNET`). `Settings → Due reminders` verified rendered on `Pixel_6`. Pending: live notification delivery/dedup/suppression/blocked-permission checks on device, and locked notification entry with `LOCK-01` in Phase 4. | In progress |
| DUE-06 | Card and gold backup coverage | Backup `data_schema_version = 2` (`0253ddc`) already includes card statement/settlement fields, gold renewal fields, and two-pass gold parent-link rejection checks (cross-template & part-as-parent) verified in `BackupCodecTest`. Pending: live on-device round-trip export/restore of populated card + renewed gold loan + part-payment records. | In progress |

## Phase 4 · App lock and reports

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| LOCK-01 | PIN, biometric unlock, and recovery | Verify PIN fallback, lockout across restart, timeout, successful and cancelled system credential recovery, and locked notification entry. | Planned |
| LOCK-02 | Sensitive window coverage | Verify screenshots and Recents for Quick Add, sensitive popups, and app PIN surfaces on representative API 26, 30, and 37 devices or emulators. | Planned |
| REP-01 | Monthly and six-month reports | Compare totals with Home. Verify empty and single-category charts, accessible chart values, category caps, and card cash due. | Planned |
| REP-02 | Excel and CSV exports | Open both files, compare totals and rows to the selected month, and verify typed XLSX cells, spreadsheet-safe CSV text, and cancellation handling. | Planned |
| UI-01 | Settings and accessibility | Verify theme, font scale, Malayalam labels, reminder permission state, About and licenses, TalkBack labels, and color-independent status cues. | Planned |

## Phase 5 · Signed release

| ID | Feature or release check | Evidence to close | Status |
| --- | --- | --- | --- |
| REL-01 | CI and database migrations | CI passes unit tests, lint, build, and manifest checks. Run encrypted instrumentation upgrades from each shipped schema where an earlier version exists. | Planned |
| REL-02 | APK signing and upgrade | Back up signing credentials outside the repository. Run a signed in-place upgrade and verify financial data survives. | Planned |
| REL-03 | Release readiness | Verify applicable distribution rules, mock-only release assets, licenses, offline runtime, and actual export and restore on the release build. | Planned |

The [delivery roadmap](PRD.md#9-delivery-and-release-checks) lists phase exit criteria. Work outside v1 is listed in [product scope](PRD.md#1-product-scope).
