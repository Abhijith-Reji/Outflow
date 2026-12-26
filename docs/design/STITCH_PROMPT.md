# Outflow · Stitch prompt

Attach [PRD v2.3](../PRD.md) and the screenshots you want Stitch to use. Start with Home, Quick Add, Ledger, Commitments, Gold Loan Detail, Card Detail, Reports, Settings, and Welcome. The [gallery](prototype-screenshots/README.md) has all 73 captures, including secondary screens, empty states, and examples of broken prototype routes. Paste the prompt below. If the first generation covers only part of the inventory, continue with the remaining numbered flows in the same project.

---

Design **Outflow**, a native Android personal finance app for India. Create named mobile screens, sheets, dialogs, and state variants for the complete inventory below. Use the attached PRD v2.3 as the authority for product behavior. Use the Lovable screenshots for hierarchy, content density, and navigation reference. Where a Lovable route fails or shows placeholder copy, create the intended screen and its real validation states from this brief. Use fictional, internally consistent data.

## Visual system

Use a dark-first Material 3 design with deep navy backgrounds and mint green primary actions. Start with these suggested tokens and adjust for contrast.

| Role | Value |
| --- | --- |
| Background | #0B1424 |
| Surface | #132136 |
| Raised surface | #1B2C46 |
| Primary and selected | #63E6B0 |
| Text on primary | #08251C |
| Main text | #F1F5FA |
| Secondary text | #B1C0D4 |
| Warning | #FFC76A |
| Error and overdue | #FF8F9C |

Use mint sparingly for primary actions, selection, and positive emphasis. Distinguish savings, due, overdue, paid, and estimated values with words or icons as well as color. Show light equivalents for Home, Ledger, and a payment form using pale navy-tinted surfaces and deep teal actions. Keep color roles reusable across the rest of the app. Use Inter, tabular numerals for amounts, and Noto Sans Malayalam for optional category labels. Keep charts simple and pair them with a text breakdown. Use the Outflow wordmark on Welcome if an asset is attached. Keep financial views free of decorative illustrations and gradients.

Design at a common Android phone width with a 360 dp narrow-width check. Account for system bars, edge-to-edge insets, the keyboard, and large text. Use 48 dp minimum touch targets, readable bottom navigation, visible input errors, and descriptive icons and labels. Keep floating actions clear of amounts and row controls. Add brief accessibility notes for chart summaries, focus order, TalkBack labels, and large-text behavior.

## Navigation and sample data

Home, Ledger, Commitments, and Reports are the four bottom tabs. Home opens Settings. Home and Ledger open the Quick Add sheet. Home, Ledger, and Reports share the selected month. Dues on Home open the relevant commitment or payment. Back and Cancel return to the expected screen and discard unsaved financial changes. Show a destructive confirmation only where specified below.

Use December 2026 as the main demo month. Salary ₹50,000, Spent ₹28,000, Saved ₹3,000, and Still due ₹1,500 yield **Safe to spend ₹17,500**. Show the ₹4,300 unpaid card statement and ₹750 of older overdue obligations in separate sections outside that calculation. Groceries ₹6,200 of ₹7,000 is about 89% and amber. Shopping ₹2,500 of ₹2,000 is over cap and red. Use Indian grouping such as ₹1,23,456.50. Keep the same starting totals across main screens, and label alternate scenarios.

## Screen and state inventory

### 1. Onboarding and App Lock

- Welcome with **Set up Outflow** and **Restore from backup** before financial records are created. Design the salary entry or skip step, starter category review, optional reminders, optional lock setup, and completion. Preserve progress when stepping back.
- Lock enrollment with Android screen lock prerequisite, 4–6 digit PIN and confirmation, optional strong biometric enrollment, and an explanation of recovery. Include masked unlock, biometric affordance when available, wrong PIN, countdown and Forgot PIN.
- Show recovery through Android device credential confirmation, successful challenge followed by creating a new PIN, cancellation and failure returning to the locked screen, and the missing system screen lock state. Add Settings views for changing and disabling lock with current authentication and choosing the auto-lock timeout.

### 2. Home

- Month picker and previous/next actions. Show salary with edit, Safe to spend with calculation help, Spent, Saved, Still due, category caps, upcoming dues, card amounts due plus a count of unknown amounts, and earlier overdue items. Explain which dues fall outside Safe to spend.
- Design populated, negative budget, explicit ₹0 salary, salary unset with a Set salary action, no dues, and first-use states. Show the negative sign and the warning together. A new month can copy the latest earlier salary, and an edit applies only to that month.

### 3. Quick Add and Ledger

- Use a modal Quick Add sheet with numeric keypad, currency amount, category chips with type labels and full picker, title, UPI/Cash/Credit Card/Debit Card/Bank Transfer, date defaulted to today, optional note, and Save. Show invalid input, disabled Save, submission and success. A card purchase is a normal expense.
- Group Ledger entries newest first by transaction date with daily Spent and Saved for shown entries. Include search for title or note and combined filters for date range within the selected month, category, type, method and settlements. Settlements are included by default and labeled. Show empty and no-results states with relevant actions.
- Include manual edit, date moving a row between months, delete with Undo, and linked payment editing from both Ledger and Commitment Detail. For linked deletion, show confirmation and an Undo snackbar. Indicate the resulting reopened due or recomputed principal. Include feedback when later principal allocations block a correction or a newer edit prevents Undo.

### 4. Commitments and schedule management

- List Active, Completed and Archived, with next due, overdue, payment progress, and relevant actions. Keep paid and remaining amounts clear and show upcoming dues across month boundaries. Add empty states.
- Create separate Detail and Add/Edit designs for Loan EMI, Gold Loan, RD, Credit Card, and Custom recurring bill. Details show type-specific terms, next due, chronological schedule and payment history, progress, edit, payment, and lifecycle actions. Show pending, partial, paid, overdue and cancelled rows as applicable.
- All forms need title, appropriate category, optional institution and first tracked date or statement month. EMI adds original principal, annual rate, lender EMI, tenure, due day, prior installment count and optional lender opening balance or prior split. RD adds contribution, tenure, due day, prior installments and optional stated maturity. Gold adds principal, rate, lender interest amount, cadence, first due and optional maturity. Card adds issuer, first statement month, statement day and due day. Custom adds amount and cadence with a positive interval for Every N days, and limits categories to commitment or savings.
- Gold and Custom support monthly, quarterly, half-yearly, yearly and fixed-day intervals. Explain month-end clamping. Design terms-edit preview showing the first affected due and revised dates while keeping past, posted, partial and manually overridden occurrences intact. Show close/archive confirmation and the effect on open dues and history. Show delete only for eligible unused templates.

### 5. Payment and settlement flows

- **Mark as paid** for EMI, RD and Custom opens a review with selected due, amount, original due date, actual payment date through today, method, and submit. Include adjustment or linked edit when eligible, busy state and success with the resulting Ledger entry. EMI shows estimated principal and interest and allows lender figures that reconcile to the total. Show an insufficient-EMI or remaining-principal warning with a correction action.
- In the due month, an RD payment moves its amount from Still due to Saved. EMI and other commitment-category payments move it to Spent. Safe to spend stays the same when the amount already due is paid in that month. Include a late-payment example showing the due cleared in its original month and spending recorded on the actual payment date.
- **Card statement** shows unknown amount, zero balance, unpaid known amount, and paid states. Include amount entry and correction of the actual due date. Unknown amounts cannot be paid. A zero statement settles without a ledger row. A ₹4,300 settlement from either the list or detail asks for the payment date and method. On success show a Settlement row and clear that statement's card cash due. Keep Spent, Saved, Still due, category caps and Safe to spend unchanged for purchases already counted.
- **Opening card balance** is a separate, optional first-statement flow for older purchases missing from Ledger. Collect the missing amount, expense category and date. Show the month where this one-time amount counts as spending. The full statement can still be settled separately.

### 6. Gold loan payments and renewal

- **Record part-payment** opens a form from Gold Loan Detail with amount, payment date, method, interest and principal, and a selected scheduled interest due from this loan when interest is included. Validate that the split matches the amount, principal fits the outstanding balance, and interest fits the selected due's remaining amount. Allow principal-only with no selected due. Display prior and projected outstanding principal, paid interest and remaining due. Example: ₹10,000 split into ₹1,500 interest and ₹8,500 principal reduces ₹1,00,000 principal to ₹91,500.
- **Mark interest as paid** opens the same posting path with remaining interest prefilled and the selected due shown. Include a partial-interest state where ₹500 leaves ₹1,000 due from ₹1,500, a lender amount correction, and guidance to record one allocation per due for a single payment covering multiple dues. Preview and post each allocation once. Show linked Ledger and History results, future interest estimates, and zero-principal behavior with prior open interest still payable.
- **Renew maturity** opens a dedicated flow for a gold loan with an existing maturity date and positive outstanding principal. Show old maturity, current principal, existing cadence and open interest. Ask for a later maturity and first renewed interest due after the old maturity and on or before the new one. For calendar cadences, offer only dates matching the existing nominal due day clamped to month-end. If the nominal day is 10, February 10 is eligible within range and February 15 is disabled. With day 31, a February 28, 2026 anchor leads to March 31 on a monthly schedule. For Every N days, accept any first due in range and retain the interval.
- Include renewal schedule preview, validation, confirmation, success and updated Detail. Retain principal, overdue dues and payment history. Route a lender-driven due-day change through Schedule Edit with preview. A replacement loan is a separate template after the original is reconciled.

### 7. Reports and exports

- Include selected-month totals matching Home, donut and accessible category list, six-month comparison ending in the selected month, saved amounts, cap usage, and separate card settlement information. Design no-data and missing-salary states.
- Create Excel and CSV export choices, a financial-data notice, Android file destination handoff, saving, success, cancellation and retryable failure. Excel includes Monthly Summary, Daily Expense Log and Commitments & Schedules. CSV exports the selected-month ledger including entry kind.

### 8. Settings and Categories

- Settings includes month-specific salary, Categories, reminder lead time and current permission, App Lock, auto-lock timeout, screenshot blocking on by default, dark/light/system appearance, font scale, Malayalam label toggle, export shortcuts, Backup & Restore, Clear all data, About and Licenses.
- Design permission opt-in, denied/blocked reminder states and Open Android settings. Keep reminder previews generic on the lock screen and route taps through unlock when enabled.
- Categories includes create, edit, sort, archive, unarchive, and delete when unused. Form has name, type, icon, color, optional cap and optional Malayalam label. Show duplicate warnings and explain why a referenced category can be archived and why its type is fixed.

### 9. Backup, restore and recovery

- Backup & Restore shows last successful backup and prefers portable encrypted .etbackup. Include passphrase confirmation, visibility toggle, unrecoverable-passphrase acknowledgment, progress and result. Plain JSON needs a plaintext warning. CSV is exported from Reports.
- Restore from local file or app-private Safety Snapshot. Include file picker handoff, encrypted passphrase, validating, and preview with backup timestamp and counts for salaries, categories, ledger entries, commitments and payments. Show wrong passphrase, corrupt file, unsupported version and invalid linked data. Require Replace all confirmation and show Safety Snapshot progress before changes. If preflight or snapshot fails, show that current data is intact.
- Design snapshot list with timestamps, a recovery entry point for unreadable local data, and the two-stage Clear all data confirmation. Explain that a successful clear returns to onboarding and that local Safety Snapshots are installation-bound. Preserve a path to restore a portable backup during setup.

## Output and review

Group screens in the numbered order above and give each frame a descriptive name. Link key prototype interactions where available. Demonstrate Quick Add through Ledger, gold interest and part-payment through History, gold renewal through the next due, card settlement through Home and Ledger, and restore preview through success or error. Include a screen inventory mapping each numbered flow to its frames. If generation has to be split, keep the established component styles, theme and navigation across batches and identify any screens still pending.
