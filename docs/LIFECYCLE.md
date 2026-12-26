# Outflow lifecycle

This document describes the planned app and data lifecycle from first launch through everyday use, recovery, and upgrades. The [PRD](PRD.md) defines the required behavior. The [architecture](ARCHITECTURE.md) defines the storage and transaction boundaries.

## First launch and app lock

```mermaid
flowchart TD
    OPEN[Open app or tap a notification] --> START[Show protected startup screen]
    START --> READY{Can local data open?}
    READY -->|No| RECOVERY[Show recovery options]
    READY -->|Yes| LOCKED{App lock required?}
    LOCKED -->|Yes| UNLOCK[Request authentication]
    LOCKED -->|No| SETUP{Onboarding complete?}
    UNLOCK -->|Success| SETUP
    UNLOCK -->|Cancelled or failed| UNLOCK
    SETUP -->|No| NEW[Set up salary or restore a backup]
    SETUP -->|Yes| DEST[Open Home or a valid notification destination]
    NEW -->|Setup or restore completed| DEST
```

| Event | What the user sees | Data and security state |
| --- | --- | --- |
| First install | Set salary, review starter categories, and choose whether to enable reminders and app lock when available. An existing user can select **Restore from backup** during onboarding. | Create the encrypted local database and the installation's own key material. Finalize a new setup when onboarding completes. |
| Cold launch | App Lock appears when enabled. An unlocked user returns to the app or opens a valid notification target. | Authentication from a previous process does not survive process death. Financial content appears only after access is granted. |
| Return after backgrounding | Resume the previous screen within the configured window. Show App Lock if the interval has elapsed. | Measure the interval with elapsed realtime. Keep financial views covered when the app requires authentication. |
| Failed or forgotten PIN | Show a cooldown when required. **Forgot PIN** opens the Android system credential challenge. | Persist failed-attempt state. A successful system challenge can reset the PIN while retaining financial records. Cancellation leaves the app locked. |
| Database key unavailable | Show the recovery state and the option to provide a portable backup. | Preserve the existing database. A recovery import requires explicit confirmation. |

## Everyday accounting

1. **Select a month.** Home, Ledger, and Reports share the selection. If the selected month has no salary, initialize it from the nearest earlier saved month when one exists. Editing an initialized month affects that month's salary only.
2. **Record a transaction.** Quick Add starts with today's local date. A committed row updates the ledger and the relevant monthly totals. Editing the date can move that amount between months. The selected category and entry kind determine which total includes it.
3. **Review commitments.** Schedule generation fills the visible period and keeps earlier unpaid dues available. An overdue item retains its original due date. The app shows earlier overdue amounts and card cash dues separately from the selected month's Safe to spend.
4. **Record a payment.** Use the actual paid date for the ledger and preserve the original due date for the occurrence. A same-month RD moves from Still due to Saved. A late non-card payment clears or reduces the old due and posts spending or savings in the paid month. A card settlement clears the statement and leaves budget totals unchanged.
5. **Correct a payment.** Ledger and Commitment Detail route linked payments through the same write rules. A delete reopens the due or reverses the allocation in the same transaction. Undo restores the link and totals when the action is still valid.

### Commitment states

| Record | Lifecycle |
| --- | --- |
| Template | Active templates generate occurrences within the schedule. Completed and archived templates stop generating. A gold loan renewal extends the existing template and preserves its open dues, history, and principal. |
| Scheduled due | A pending occurrence may become paid or be cancelled. A partially paid gold interest due stays open for the balance. A deleted linked payment can reopen its due. |
| Card statement | An unentered amount stays unknown. A known positive statement can be paid through a settlement. A zero statement closes without a ledger entry. |
| Gold part-payment | A posted allocation applies interest to one scheduled due on the same loan. Principal payments reduce the outstanding balance. Deleting or undoing a posting rechecks the later principal allocations before changing data. |

## Reminders and notification entry

1. The user opts into reminders. Android permission and channel settings determine whether Outflow can deliver notifications. Due information remains visible in the app if notifications are blocked.
2. WorkManager and foreground refresh check pending dues using the local date. Notifications are best effort. Successful delivery is recorded locally by occurrence, due date, and reminder stage so a routine retry does not repeat it.
3. If the user pays, cancels, or changes a due date, refresh its reminder state. After restore, reconcile pending work and shown notifications against the restored records.
4. When the user taps a reminder, run the startup and app-lock checks before showing the destination. Resolve the target against current data because the obligation may have changed since the notification was posted.

## Backup, restore, and clear data

| Flow | Sequence | Result |
| --- | --- | --- |
| Export a backup | Choose encrypted `.etbackup` or plain JSON, acknowledge the relevant warning, and choose a destination. Export a consistent snapshot. | A successful file includes financial history and portable settings. The app updates the last successful backup time only after the export succeeds. |
| Restore from file | Choose a supported backup, enter its passphrase if encrypted, review the validated preview, and confirm Replace all. | When current user data exists, verify an encrypted Safety Snapshot first. Replace records and portable settings in one transaction. Keep the destination installation's security state. |
| Clear all data | Confirm the reset twice. Verify a Safety Snapshot before clearing current data. | Return to onboarding and retain the installation's Safety Snapshots and device security credentials. Files already exported to a user-selected destination remain available there. |
| Roll back from a Safety Snapshot | Choose a local snapshot, review its preview, and confirm replacement. | The same restore flow applies. The snapshot is readable on its original installation while its encryption key is available. |
| Export a report | Select a month and format, review the financial-data notice, and choose a destination. | Excel contains the monthly summary, ledger, and commitment schedules. CSV contains the month's ledger. These files are for reading and analysis. |

If the user cancels before committing, or validation or the safety copy fails, active data stays in place. A write failure during restore rolls back the full change. See the [restore acceptance criteria](PRD.md#replace-all-and-clear-all).

## Update, reinstall, and support

| Event | Expected outcome |
| --- | --- |
| In-place upgrade | The same `applicationId` and signing identity preserve the app installation. Explicit encrypted Room migrations preserve data through schema changes. Verify with a seeded signed upgrade. |
| Migration or database open fails | Preserve the database file and surface the recovery state. Destructive schema fallback is prohibited. |
| Reinstall or move to another phone | Configure the new installation and restore a portable backup. Re-enroll app lock on that device, and check notification permissions there. |

Delivery starts with a release-equivalent dependency check, then core ledger, backup, commitments, app lock and reports, and signed release. The [feature tracker](FEATURE_TRACKER.md) shows the verification gate for each phase.
