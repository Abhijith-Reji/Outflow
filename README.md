# Outflow

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/design/brand/outflow-logo-dark-bg.svg">
  <source media="(prefers-color-scheme: light)" srcset="docs/design/brand/outflow-logo-light-bg.svg">
  <img src="docs/design/brand/outflow-logo-light-bg.svg" alt="Outflow wordmark" width="220">
</picture>

An offline-first, encrypted Android expense tracker for India—built with Kotlin, Jetpack Compose, Room + SQLCipher, and INR accounting.

- **Display name:** `Outflow`
- **Application ID:** `io.github.abhijithreji.outflow`
- **Backup format:** `.etbackup` (AES-256-GCM encrypted) and plain JSON (`.xlsx` / `.csv` are export-only reports)
- **License:** [MIT](LICENSE)
- **v1 target:** Ship a stable MIT-licensed **v1.0 GitHub Release** once all PRD v2.3 screens, flows, security checks, and signed-upgrade tests pass.

## What you can do

| Screen | What it helps you do |
| --- | --- |
| Home | Check your salary, spending, savings, upcoming dues, and **Safe to spend** for the selected month. See when spending approaches a category cap. |
| Ledger | Record, search, filter, and correct transactions. Track payments made by UPI, cash, card, or bank transfer. |
| Commitments | Track loan EMIs, gold loans, recurring deposits, card statements, and custom bills. Record payments and opt into local due-date reminders. |
| Reports | Review category spending and compare six months. Export a monthly Excel report or a CSV ledger. |
| Settings | Set salary and category preferences, manage app lock and reminders, and back up or restore your records. |

Amounts are in Indian rupees. The interface is in English, with optional Malayalam names for categories.

## How the monthly budget works

**Safe to spend = Salary − Spent − Saved − Still due.** For example, ₹50,000 in salary, ₹28,000 spent, ₹3,000 saved, and ₹1,500 still due leaves **₹17,500**. An RD contribution moves from Still due to Saved when paid in its due month. Card purchases count when recorded. Paying a statement is a settlement, and the amount due on the card is shown separately. Earlier overdue obligations also appear separately. Safe to spend is a budget estimate based on the records you enter.

## Where your data goes

Outflow is designed to work without an account, a server, or bank access (`android.permission.INTERNET` is excluded from release builds). The app stores your data in an encrypted SQLCipher Room database on the device. You can optionally enable app lock and save a passphrase-protected `.etbackup` file to a location you choose via Android's Storage Access Framework (SAF). Plain JSON is also available for backup. Excel (`.xlsx`) and CSV are reports for viewing or analysis. A portable backup is what you use to restore data on another device or after reinstalling.

## Tech stack

| Layer | Choice |
| --- | --- |
| Language & UI | Kotlin, Jetpack Compose, Material 3, Navigation Compose (`minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`) |
| Architecture | Single Gradle app module, Hilt, ViewModels (`StateFlow`), Coroutines & Flow, WorkManager (`hilt-work`) |
| Storage & Security | Room (KSP, exported schemas), Zetetic `sqlcipher-android`, Preferences DataStore, Android Keystore, Biometric / `KeyguardManager`, `FLAG_SECURE`, SAF |
| Serialization | `kotlinx.serialization` (versioned backup DTOs) |
| Charts & Exports | Vico Compose `>= 3.1.0`, `org.dhatim:fastexcel` writer (`.xlsx`, pending Phase 0 API 26 check), Kotlin streaming RFC 4180 CSV writer |
| Typography | Inter (`tabular-nums`) with Noto Sans Malayalam fallback |
| Build & CI | Gradle version catalog (`gradle/libs.versions.toml`), JUnit, Coroutines Test, Room migration & Compose UI tests, GitHub Actions |

## Offline build prerequisites

The Android app project is being scaffolded in Phase 0 (`SET-01` / `SET-02`). To build and verify locally:

- **Android Studio** (with bundled JDK or JDK 21+) and **Android SDK Platform 37** + **Build-Tools 37.x** + **Command-line Tools (latest)**
- **Environment variables:** `ANDROID_HOME` pointing to your Android SDK, `JAVA_HOME` pointing to your JDK, with `platform-tools`, `emulator`, `cmdline-tools/latest/bin`, and `JAVA_HOME/bin` on `Path`
- **Devices / emulators:** API 26 phone AVD (for Phase 0 minified smoke test & backup benchmark), API 37 16 KB page-size AVD (for SQLCipher 16 KB check), and optionally a physical API 26–29 device for `KeyguardManager` recovery testing

No cloud accounts, API keys, or remote services are required.

## Project documents

| Document | Contents |
| --- | --- |
| [Product requirements](docs/PRD.md) | Scope, accounting rules, screens, acceptance criteria, and delivery phases. |
| [Architecture](docs/ARCHITECTURE.md) | Android app structure, data ownership, transactions, and test boundaries. |
| [Feature tracker](docs/FEATURE_TRACKER.md) | Planned features, delivery phase, verification targets, and progress status. |
| [Lifecycle](docs/LIFECYCLE.md) | First use, app lock, monthly rollover, payments, reminders, backup, and upgrade flows. |
| [Design](docs/design/README.md) | App icon, wordmarks, Stitch reference notes, and prototype prompts. |
| [Security](SECURITY.md) | Offline threat model, encryption design, and vulnerability reporting. |
| [Agent guidelines](AGENTS.md) | Repository invariants, locked stack, and phased execution rules. |

## License

Released under the [MIT License](LICENSE).
