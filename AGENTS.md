# Outflow Agent Guidelines

## Single Source of Truth

- **`docs/PRD.md`** (exact casing: lowercase `docs/`, uppercase `PRD.md`) is the sole authority for scope, accounting rules, security, backup invariants, and acceptance criteria.
- Companion references: `docs/ARCHITECTURE.md`, `docs/LIFECYCLE.md`, `docs/FEATURE_TRACKER.md`.
- Visual references only: Stitch screens (`projects/1336964014766237258`, Material 3 Neutral Charcoal + Calm Blue) and `docs/design/`. Never override PRD behavior from a screenshot or prototype.
- Checkpoint target: ship a stable, MIT-licensed **v1 GitHub Release** with all PRD v2.3 screens and flows verified working end-to-end.

## Identity & Locked Stack

- **Display name:** `Outflow`
- **Permanent `applicationId`:** `io.github.abhijithreji.outflow` (never change after Phase 1 kickoff; required for in-place upgrades)
- **Backup extension:** `.etbackup` (encrypted) and `.json` (plain); `.xlsx`/`.csv` are export-only
- **Platform:** Single Gradle app module, Kotlin, Jetpack Compose, Material 3, Navigation Compose, `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`
- **DI & async:** Hilt (`hilt-work`), ViewModels with `StateFlow`, Coroutines & Flow, WorkManager
- **Persistence:** Room (KSP, exported schemas under `schemas/`), `net.zetetic:sqlcipher-android`, Preferences DataStore, Android Keystore, SAF
- **Serialization:** `kotlinx.serialization` (pinned in lockstep with Kotlin/KSP; stable versioned DTO field names independent of Room entities)
- **Charts & export:** Vico Compose `>= 3.1.0`; `org.dhatim:fastexcel` writer (subject to Phase 0 `SET-02` minified API 26 smoke test) and Kotlin streaming RFC 4180 CSV writer
- **Fonts:** Inter (`tabular-nums` for amounts) with Noto Sans Malayalam fallback for optional Malayalam category labels

## Non-Negotiable Engineering Invariants

1. **Money & dates:** All stored amounts and domain math use signed Kotlin `Long` paise with overflow-checked arithmetic. Use local calendar dates and derived `YYYY-MM` month keys. Missing salary stays distinct from explicit `₹0`.
2. **Accounting buckets:** `STANDARD` vs `SETTLEMENT` entries stay strictly separate. Card purchases count in `Spent`; card statements and settlements stay outside `Safe to spend`. Paid RDs count in `Saved`; full EMI and gold loan payments (including principal) count in `Spent`.
3. **No network permission:** The merged release manifest must never contain `android.permission.INTERNET`. Enforced in CI.
4. **No destructive migrations:** `fallbackToDestructiveMigration()` is prohibited. Commit every exported Room schema JSON and test explicit encrypted migrations from prior shipped versions.
5. **Screen protection wrappers:** Enable `FLAG_SECURE` by default on activities and route all sensitive app-owned `Dialog`, `Popup`, and `ModalBottomSheet` windows through shared secure wrappers (`core/designsystem/`) applying `SecureFlagPolicy.SecureOn` when screenshot blocking is enabled and `SecureOff` when opted out.
6. **Gold part-payment parent FK invariants:** Keep the single-column `ON DELETE RESTRICT` FK on the optional parent ID **and** enforce in both the payment repository write transaction and backup-import validation that any referenced parent belongs to the **same template**, is a **`GOLD_LOAN`** template, and is a **scheduled interest due** (never another loan's due or another part-payment row). Validate on create, edit, and Undo.
7. **Atomic financial writes & Safety Snapshots:** Linked postings, edits, deletes, Undos, renewals, and Replace All / Clear All run in serialized single Room transactions with FK enforcement active. Verify an encrypted Safety Snapshot before replacing or clearing existing user data.
8. **Secrets & mock data:** Never commit signing keystores, `local.properties`, `.etbackup` files, real financial data, or personal names. Use mock data only in tests, fixtures, and screenshots.
9. **Design & UX conventions:**
   - **Commitment Detail:** Stacked **Due & Upcoming** (soonest/overdue first) and **Payment History** (newest first, collapsible).
   - **Ledger:** Plain positive amounts on standard rows (no `−` prefix); reserve `−₹` for negative calculated totals (e.g., negative `Safe to spend`).
   - **Renew maturity UI:** Explicitly confirm the `Renew maturity` UI behavior (extending the existing template in place, preserving open dues/principal/history, nominal `dueDay` clamping rules) with the user before implementing Phase 3B.

## Phase Order & Workflow

Follow strictly in order: **`0 → 1 → 2 → 3A → 3B → 4 → 5`**.

- Plan, verify, test, and commit each phase/step separately in small commits.
- Keep `docs/FEATURE_TRACKER.md` updated only with verified evidence (tests, artifacts, manual checks).
- Complete Phase 2 backup/restore acceptance gate before entering real financial data.
- Before modifying `docs/PRD.md`, confirm any scope or behavior change with the user.
