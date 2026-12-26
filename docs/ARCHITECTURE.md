# Outflow architecture

This is the proposed Android design for [PRD v2.3](PRD.md). Start with a single Gradle app module organized into feature packages and shared data and domain packages. It gives v1 one build and one dependency graph while keeping the financial rules testable outside the Android UI.

## Components and dependencies

```mermaid
flowchart TD
    UI[Compose screens] --> VM[Screen ViewModels]
    VM --> OPS[Application operations]
    WORK[WorkManager reminder worker] --> OPS
    OPS --> RULES[Budget and scheduling rules]
    OPS --> REPO[Repositories]
    REPO --> DB[Room and SQLCipher]
    OPS --> FILES[Backup and report file adapters]
    OPS --> SEC[App lock and key management]
    SEC --> KS[Android Keystore and private DataStore]
    FILES --> SAF[Storage Access Framework]
```

| Area | Responsibilities |
| --- | --- |
| App and navigation | Set up Hilt and the Compose navigation host, choose the startup destination, gate financial screens on app lock, and share the selected month across Home, Ledger, and Reports. |
| Feature UI | Organize Home, Ledger, Commitments, Reports, and Settings by feature. ViewModels expose immutable state via `StateFlow`, receive user actions, and hand off work. Compose renders state and forwards events. |
| Financial rules | Keep budget calculations, checked paise arithmetic, local calendar recurrence, and estimated loan splits in plain Kotlin. Pass dates and the current time in at the boundary so edge cases can be tested deterministically. |
| Application operations and repositories | Reuse the same entry points for writes made through different screens or by a worker. Repositories own database reads and write transactions. Use a dedicated application operation when a flow coordinates several concerns, such as restore or posting a payment. |
| Android and file adapters | Handle Room/SQLCipher, Android Keystore, DataStore, WorkManager, system credentials, SAF, backup serialization, and report encoding. Keep Android and file types out of the financial calculations. |

Screen packages query through repositories and application operations. They do not write to DAOs directly. Hilt assembles dependencies. Use the stack and SDK settings in the [implementation contracts](PRD.md#8-implementation-contracts), including Navigation Compose, Material 3, `kotlinx.serialization`, and Vico. FastExcel remains subject to the combined minified API 26 smoke test in Phase 0.

## Data ownership

| Store | Contents | Recovery |
| --- | --- | --- |
| Encrypted Room database | Monthly salaries, categories, ledger entries, commitment templates, payments, and portable settings. Keep reminder delivery bookkeeping local. | Restore financial records and portable settings together from a portable backup. |
| App-private DataStore | Wrapped database passphrase and its metadata, PIN verifier, app lock enrollment, and attempt cooldown. | Keep this state on the current installation. A new installation uses its own lock settings and keys. |
| Android Keystore | Database wrapping key and the separate Safety Snapshot encryption key. | Preserve existing data if a key is unavailable. Enter the explicit recovery flow in the PRD. |
| App-private Safety Snapshots | The last two successful encrypted rollback copies created before replacing or clearing active data. | Restore on the same installation through the normal preview and confirmation flow. |
| Files selected through SAF | Portable `.etbackup` or plain JSON backups, plus `.xlsx` and CSV reports. | A portable backup can be restored on a different installation. Reports are export-only. |

Use versioned backup DTOs with stable serialized field names. Keep the backup envelope version independent of the data schema version. Map between backup DTOs and Room records after validation so database changes do not silently redefine the portable format.

## Financial read and write paths

### Read model

Build one monthly summary from consistent repository inputs and reuse it in Home, Reports, and Excel. Aggregate amounts in `Long` paise and preserve a missing salary separately from ₹0. Keep transaction month, scheduled due month, and card statement month distinct. The calculator uses transaction dates for Spent and Saved and due dates for Still due. Chart formatting and display rounding live outside that calculation.

Selecting a month may initialize a salary row from the latest prior month. Trend reads can resolve a missing row without creating it. Generate any required schedule occurrences before taking the report snapshot. Once the snapshot is captured, render the export off the UI thread without holding the read transaction open while the file is written.

### Writes that must commit together

| Operation | Transaction boundary |
| --- | --- |
| Post a regular payment or card settlement | Check pending state, link the ledger entry, and update the scheduled occurrence in one transaction. The occurrence identity and unique ledger link prevent duplicate postings. |
| Post a gold part-payment | Validate the allocation and its parent, post one linked ledger entry, and update affected due status and estimates together. Apply the same rules when editing, deleting, or undoing the payment. |
| Regenerate or renew a schedule | Preserve protected occurrences and apply the anchor, generation boundary, and regenerated pending rows together. A calendar renewal keeps the nominal `dueDay`. |
| Delete or undo a linked payment | Change the ledger, payment link, due state, and affected balances together. Recheck for conflicts before Undo commits. |
| Replace or clear data | Serialize against UI and background writers. Verify a Safety Snapshot before changing active data. Replace the records and portable settings together in a single Room transaction. |

The gold part-payment FK keeps a referenced parent from being deleted. The payment repository and backup validator both check that the parent is a scheduled gold interest due on the same template. Posting and correction also check the due balance and principal allocation before changing any rows.

## Security, background work, and failure handling

- Initialize the encrypted Room database with the Keystore-wrapped SQLCipher passphrase. Surface key failures as recovery states. The app lock independently gates financial screens and notification navigation. Apply the screenshot policy before showing sensitive content.
- Run backup authentication and validation before showing a restore preview. Apply the import with FK enforcement active. Keep existing records if the backup, Safety Snapshot, or transaction fails. After success, refresh the visible state and reconcile notifications against the new dues. See [restore requirements](PRD.md#replace-all-and-clear-all).
- Use WorkManager and the foreground refresh to check the same schedule and reminder rules. Work reads the current payment and permission state before sending. Use the occurrence, due date, and stage for deduplication. Send a generic lock-screen notification and pass only the opaque destination identifier to navigation.
- Keep data operations local. App reports and backups use user-selected SAF destinations. The merged release manifest must exclude `android.permission.INTERNET`, and system backup rules must exclude private storage.

## Verification boundaries

| Level | What to verify |
| --- | --- |
| Kotlin unit tests | Salary carry-forward, exact paise totals, settlements and RD accounting, overdue and cross-month payments, clamping, renewals, and estimated splits. |
| Persistence and file tests | Duplicate posting prevention, conflicting Undo, gold parent-link validation, encrypted database reopening and upgrades, portable backup round-trips, and restore rollback. |
| Android integration and UI | Navigation and lock gating, screenshot and Recents behavior, notification permissions and worker retries, SAF cancellation, and required API and 16 KB page-size checks. |
| Release-equivalent builds | Phase 0 minified dependency smoke test, merged permissions, signed in-place upgrade preserving seeded data, and actual export and restore. |

Phase and feature-level acceptance are tracked in the [feature tracker](FEATURE_TRACKER.md). The [lifecycle](LIFECYCLE.md) describes what the user sees as these operations progress.
