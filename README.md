# Outflow

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/design/brand/outflow-logo-dark-bg.svg">
  <source media="(prefers-color-scheme: light)" srcset="docs/design/brand/outflow-logo-light-bg.svg">
  <img src="docs/design/brand/outflow-logo-light-bg.svg" alt="Outflow wordmark" width="220">
</picture>

Outflow is a planned offline Android app for personal expense tracking in India. It helps you see how much of your monthly salary is available after recorded spending, savings, and upcoming commitments. You enter your transactions and dues manually and keep your records on your device.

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

Outflow is designed to work without an account, a server, or bank access. The app stores your data in an encrypted database on the device. You can optionally enable app lock and save a passphrase-protected backup to a location you choose. Plain JSON is also available for backup. Excel and CSV are reports for viewing or analysis. A portable backup is what you use to restore data on another device or after reinstalling.

## Project documents

The workspace currently contains planning documents. The Android app and signed APK are planned.

| Document | Contents |
| --- | --- |
| [Product requirements](docs/PRD.md) | Scope, accounting rules, screens, acceptance criteria, and delivery phases. |
| [Architecture](docs/ARCHITECTURE.md) | Android app structure, data ownership, transactions, and test boundaries. |
| [Feature tracker](docs/FEATURE_TRACKER.md) | Planned features, delivery phase, verification targets, and progress status. |
| [Lifecycle](docs/LIFECYCLE.md) | First use, app lock, monthly rollover, payments, reminders, backup, and upgrade flows. |
| [Design](docs/design/README.md) | App icon, wordmarks, and the Lovable mobile prototype prompt. |
