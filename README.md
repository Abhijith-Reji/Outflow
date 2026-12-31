<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/design/new-brand/outflow-logo-dark-bg.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/design/new-brand/outflow-logo-light-bg.svg">
    <img src="docs/design/new-brand/outflow-logo-light-bg.svg" alt="Outflow" width="220">
  </picture>
</h1>

An offline-first, encrypted Android expense tracker for India—built with Kotlin, Jetpack Compose, Room + SQLCipher, and INR accounting.

- **Display name:** `Outflow`
- **Developer:** Abhijith Reji
- **Application ID:** `io.github.abhijithreji.outflow`
- **Backup format:** `.etbackup` (AES-256-GCM encrypted) and plain JSON (`.xlsx` / `.csv` are export-only reports)
- **License:** [MIT](LICENSE)
- **Status:** Phases `0`, `1`, `2`, `3A`, `3B`, and `4` implemented locally; preparing **Phase 5 (Signed v1.0 Release)** and device verification sweep.

## What you can do

| Screen | What it helps you do |
| --- | --- |
| Home | Check your salary, spending, savings, upcoming dues, and **Safe to spend** for the selected month. See category cap progress, card dues, and earlier overdue items separately. |
| Ledger | Record, search, filter, and correct transactions. Track payments made by UPI, cash, card, or bank transfer. Delete with Undo and edit linked payments directly. |
| Commitments | Track loan EMIs, gold loans (part-payments & maturity renewal), recurring deposits, credit card statements, and custom bills. Opt into local due-date reminders. |
| Reports | Review category spending (Vico donut chart + accessible list) and compare six months. Export a 3-sheet Excel (`.xlsx`) report or an RFC 4180 CSV ledger via SAF. |
| Settings & Security | Manage monthly salary, categories, reminders, App Lock (auto-unlock 4–6 digit PIN, strong biometric, device-credential recovery, lockout), screenshot blocking, appearance, Malayalam labels, Backup & Restore, and About Outflow. |

Amounts are in Indian rupees. The interface is in English, with optional Malayalam names for categories.

## How the monthly budget works

**Safe to spend = Salary − Spent − Saved − Still due.** For example, ₹50,000 in salary, ₹28,000 spent, ₹3,000 saved, and ₹1,500 still due leaves **₹17,500**. An RD contribution moves from Still due to Saved when paid in its due month. Card purchases count when recorded. Paying a statement is a settlement, and the amount due on the card is shown separately. Earlier overdue obligations also appear separately. Safe to spend is a budget estimate based on the records you enter.

## Where your data goes

Outflow works without an account, a server, ads, analytics, or bank access (**`android.permission.INTERNET` is excluded from release builds** and enforced in CI). Your data lives in an encrypted SQLCipher Room database on the device (`no_backup/outflow_encrypted.db`). You can optionally enable App Lock and save a passphrase-protected `.etbackup` file to a location you choose via Android's Storage Access Framework (SAF). Plain JSON is also available for backup. Excel (`.xlsx`) and CSV are export-only reports for viewing or analysis. A portable backup is what you use to restore data on another device or after reinstalling.

> **Permission transparency:** AndroidX WorkManager merges `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, and `FOREGROUND_SERVICE` for local due-reminder scheduling. Without `INTERNET` permission, Android blocks the app from opening network connections.

## Tech stack

| Layer | Choice |
| --- | --- |
| Language & Build | Kotlin `2.3.21`, KSP `2.3.16`, AGP `9.5.3`, Gradle `9.6.1` (`minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`) |
| UI & Navigation | Jetpack Compose, Material 3 (`compose-bom 2026.09.00`), Navigation Compose `2.10.2` |
| Architecture | Single Gradle app module, Hilt `2.61` (`hilt-work 1.4.0`), ViewModels (`StateFlow`), Coroutines `1.11.0` & Flow, WorkManager `2.12.0` |
| Storage & Security | Room `2.8.5` (KSP, exported schemas), Zetetic `sqlcipher-android 4.22.0`, Preferences DataStore `1.3.0`, AndroidX Biometric `1.4.0`, Android Keystore, `FLAG_SECURE`, SAF |
| Serialization | `kotlinx.serialization` (`1.11.0`, versioned backup DTOs) |
| Charts & Exports | Vico Compose `3.4.0` (Donut & Cartesian), `org.dhatim:fastexcel 0.20.4` (Apache-2.0, `.xlsx`), streaming RFC 4180 Kotlin CSV writer |
| Typography | Inter (`tabular-nums`) with Noto Sans Malayalam fallback |
| Tests & CI | JUnit 4, Coroutines Test, Room migration tests, GitHub Actions |

## Offline build prerequisites

To build and verify locally:

- **Android Studio** (with bundled JDK or JDK 21+) and **Android SDK Platform 37** + **Build-Tools 37.x** + **Command-line Tools (latest)**
- **Environment variables:** `ANDROID_HOME` pointing to your Android SDK, `JAVA_HOME` pointing to your JDK, with `platform-tools`, `emulator`, `cmdline-tools/latest/bin`, and `JAVA_HOME/bin` on `Path`
- **Build & test:** `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug processReleaseMainManifest` (Windows) or `./gradlew ...` (macOS/Linux)

No cloud accounts, API keys, or remote services are required.

## Brand assets

Updated brand SVGs live in [`docs/design/new-brand/`](docs/design/new-brand/) (`outflow-app-icon.svg`, `outflow-app-icon-light.svg`, `outflow-logo-dark-bg.svg`, `outflow-logo-light-bg.svg`).

## Project documents

| Document | Contents |
| --- | --- |
| [Product requirements](docs/PRD.md) | Scope, accounting rules, screens, acceptance criteria, and delivery phases. |
| [Architecture](docs/ARCHITECTURE.md) | Android app structure, data ownership, transactions, and test boundaries. |
| [Feature tracker](docs/FEATURE_TRACKER.md) | Features, delivery phase, verification targets, and progress status. |
| [Lifecycle](docs/LIFECYCLE.md) | First use, app lock, monthly rollover, payments, reminders, backup, and upgrade flows. |
| [Design](docs/design/README.md) | App icon, wordmarks, Stitch reference notes, and prototype prompts. |
| [Security](SECURITY.md) | Offline threat model, encryption design, and vulnerability reporting. |
| [Agent guidelines](AGENTS.md) | Repository invariants, locked stack, and phased execution rules. |

## License

Released under the [MIT License](LICENSE) © Abhijith Reji.
