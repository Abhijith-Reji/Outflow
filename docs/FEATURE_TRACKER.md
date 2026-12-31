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
| CORE-01 | App identity, navigation, and onboarding | Set the permanent `applicationId`. Verify the navigation shell for all four tabs and Settings. Complete new-user salary and category setup. | Planned |
| CORE-02 | Encrypted storage and offline manifest | Reopen seeded data, verify the database is unreadable with standard SQLite, and check the merged manifest. Verify packaged SQLCipher and an actual open on a 16 KB device or emulator. | Planned |
| CORE-03 | Monthly salary and history | A new month inherits the most recent earlier salary. Editing February retains January. Missing salary and a salary of ₹0 display distinctly. | Planned |
| CORE-04 | Quick Add and ledger | Save and find an offline expense after restart. Filter by combined search criteria. Edit the date across months and delete and undo an unlinked entry. | Planned |
| CORE-05 | Categories, caps, and Malayalam labels | Manage all three category types. Archive a referenced category while retaining its history. Verify 80% and 100% cap thresholds and readable Malayalam labels. | Planned |
| CORE-06 | Home summary | Verify integer paise math, negative Safe to spend, an empty month, and consistency with ledger totals. Add commitment-related cases as Phase 3 ships. | Planned |
| CORE-07 | Screenshot protection | Verify the Home activity and Quick Add sheet in screenshots and Recents with blocking enabled and opted out. | Planned |

## Phase 2 · Backup and restore

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| BACKUP-01 | Encrypted `.etbackup` and plain JSON | Export through SAF with the appropriate warnings. Verify salary history, portable settings, and non-ASCII passphrase handling. Record backup and restore latency on a representative low-end API 26 device. | Planned |
| BACKUP-02 | Restore and first-run recovery | Restore both formats on a fresh installation. Confirm preview counts, consistent data and preferences, and rejection of wrong passphrases, corrupt files, invalid headers, and unsupported versions. | Planned |
| BACKUP-03 | Safety Snapshots and clear data | Replace or clear, then restore the previous snapshot. Verify snapshot failure and an injected database write failure preserve current data. | Planned |

Complete the Phase 2 acceptance gate before using real financial data. [Backup and restore requirements](PRD.md#6-backup-restore-and-clear-data)

## Phase 3A · Core commitments

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| DUE-01 | Scheduling and template lifecycle | Verify date clamping, custom intervals, schedule edits, archiving, regeneration without duplicates, and overdue visibility. | Planned |
| DUE-02 | Loan EMIs and reducing-balance estimates | An existing 24-installment loan with 10 paid starts at installment 11. Estimated and lender-entered splits remain consistent with the posted amount. | Planned |
| DUE-03 | RDs and custom bills | A same-month RD moves from Still due to Saved. A custom bill posts to the correct budget bucket for its category. | Planned |
| DUE-04 | Linked payments and Undo | Verify duplicate-tap prevention, early and late payment math, linked edit and delete, Undo, and behavior when a newer write conflicts with Undo. | Planned |
| DUE-05 | Commitments backup coverage | Round-trip schedules, paid history, ledger links, and outstanding balances from this phase. | Planned |

## Phase 3B · Cards, gold loans, and reminders

| ID | Feature | Evidence to close | Status |
| --- | --- | --- | --- |
| CARD-01 | Card cycles, opening balance, and settlement | Verify cross-month statement dates, unknown and zero statements, opening balance uniqueness, fees as spending, and settlement exclusion from budget totals. | Planned |
| GOLD-01 | Gold loan renewal | Extend a loan while preserving principal, open dues, and history. Verify the nominal due day is retained, short months clamp correctly, and later months return to the nominal day. | Planned |
| GOLD-02 | Gold loan part-payments | Post principal and interest, split a bank payment across dues, reopen on deletion, and reject a parent on another template or a part-payment row used as a parent. | Planned |
| REM-01 | Local reminders | Verify denied or blocked notifications leave dues visible, repeated checks deduplicate delivery, and payments suppress reminders. Verify locked notification entry with LOCK-01 in Phase 4. | Planned |
| DUE-06 | Card and gold backup coverage | Round-trip cycles, settlements, renewed schedules, and parent links. Reject both invalid gold parent-link cases before changing existing data. | Planned |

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
