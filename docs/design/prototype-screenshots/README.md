# Outflow · Lovable preview review

> **Note:** The legacy `.jpg` captures referenced below are gitignored locally (`docs/design/prototype-screenshots/*.jpg`), and `57-onboarding.jpg` was removed to avoid keeping a personal name in the repository. Keep this review log as a record of issues verified and fixed in Stitch and native Android.

I visited or attempted all 13 screen areas in [PRD v2.3](../../PRD.md) using the in-app browser and sample data. The 73 captures include different states of the same screen. Some show errors where a requested screen should have opened. Captures 62–73 have extra browser margins. The [prototype prompt](../LOVABLE_PROMPT.md) describes the intended mock experience.

## Fix before using these flows as design references

| Priority | Reproduction and result | Expected behavior |
| --- | --- | --- |
| Blocker | [Gold loan](13-gold-detail.jpg) → [Record part-payment](15-part-payment.jpg) or [Mark as paid](16-gold-payment.jpg) opens “Commitment not found.” | Open the correct form with the selected loan. Show principal reduction separately from interest. Verify updated balances and Ledger after saving. |
| Blocker | [Card](20-card.jpg) → [Mark statement paid](21-card-payment.jpg) fails with the same error. Pay statement from the list also fails. | Record a settlement, remove the cash-due badge and leave Spent, Saved, caps and Safe to spend unchanged for already counted purchases. |
| High | [Renew maturity](14-renewal.jpg) displays placeholder text. | Show the renewed schedule, first due date and maturity for confirmation. |
| High | [January](66-january.jpg) carries salary forward but has zero Still due despite active [loan](17-loan.jpg) and [RD](18-rd.jpg) plans at 11/24 and 8/24. This may be a demo data limitation. | Verify next-month schedule generation before relying on the available amount. Show the next due date on active plans. |
| High | [Card editor](22-card-edit.jpg) says the amount counts as December spending on an ordinary statement. | Limit that explanation to eligible opening balances. Verify ordinary statement edits never duplicate purchases. |
| High | [Home](01-home.jpg) shows 80% for ₹6,200 of ₹7,000. The add button covers the gold interest amount at 390 px width. | Show 88.6% or 89% and reserve space for the button at every scroll position. |
| High | [Light Home](38-home-light.jpg) has faint bottom navigation. The largest text setting produced little visible change compared with [dark Home](01-home.jpg). | Test selected and unselected labels against both surfaces and verify type scaling on Android. |

## Other gaps

- [Quick Add](02-quick-add.jpg) occupies the full page. The brief specifies a sheet. [Ledger filters](05-ledger-filters.jpg) lacked a visible date range and showed “Show 1 entries” for one match.
- Check the duplicated first statement date on [Add card](11-add-card.jpg), missing visible cadence on [Add gold loan](09-add-gold.jpg) and expense choices on [Custom](12-add-custom.jpg). Restrict custom plans to commitment or savings categories.
- [Reports](25-reports.jpg) and [monthly totals](29-report-totals.jpg) did not show a cap summary or Safe to spend. Onboarding welcome (excluded `57-onboarding.jpg`) repeated the setup action. [Licenses](49-licenses.jpg) contains placeholder content.
- [Safety Snapshots](44-snapshots.jpg) opened the same mock picker as Restore. [Wrong passphrase](47-restore-wrong.jpg) gave no clear immediate feedback. Simulated [PIN recovery](53-pin-recovery.jpg) did not establish a successful PIN reset.

## Functional checks

| Flow | Observed result |
| --- | --- |
| December Home | ₹50,000 − ₹28,000 − ₹3,000 − ₹1,500 = ₹17,500. The ₹4,300 card due and ₹750 prior overdue were separate. |
| Add and find | Invalid input disabled saving. Saving ₹12.50 for Test tea via UPI raised Spent to ₹28,012.50 and reduced Safe to spend to ₹17,487.50. TEA found one entry, Cash filtered it out and Clear all brought it back. I deleted the test entry. |
| Linked RD | Ledger → Monthly RD → Delete linked payment → Confirm moved ₹3,000 from Saved into Still due, bringing it to ₹4,500. Undo restored ₹3,000 saved and ₹1,500 due. Safe to spend stayed at ₹17,500. |
| Monthly salary | January inherited ₹50,000. Editing it to ₹51,000 left December at ₹50,000. The ₹20,000 scenario showed −₹12,500. Zero salary and skipped salary had distinct states. |
| Commitments | Opened five creation forms, details and status tabs. Every N days revealed an interval field. Moved the card due date forward one day and back before saving. Creation of all five types and subsequent scheduling remain unverified. |
| Reports and files | Six spending categories totaled ₹28,000. Viewed July–December comparison, export choices and simulated failure. Encrypted backup gated confirmation, JSON showed a warning and the corrupt sample produced an error. Stopped before replacing or clearing data. |
| Setup and lock | Navigated all setup steps and changed reminders. Wrong PIN showed an error and the demo PIN unlocked Home. Checked empty Ledger, Commitments and Reports. |

These checks cover the rendered prototype. Category editing, actual files, encryption, restore integrity, system authentication, background locking and notification delivery remain unverified.

## Next Android test pass

1. Repeat both gold actions and both card payment entry points. Check the linked Ledger row, Home totals and Undo after each successful payment.
2. Create a short recurring plan due on the 31st. Check February, March and reopening the app for missing or duplicate dues.
3. Use large system text, light and dark themes, the keyboard and Android Back. Check bottom navigation, amounts, action buttons and form scrolling.
4. With dummy data only, check permission denial, reminders, lock after backgrounding and recovery. Test real file round trips and screenshot protection once the native build implements them.

## Stitch wireframe brief

Start with grayscale Android wireframes using [Welcome](70-blank.jpg), [Home](01-home.jpg), [Quick Add](02-quick-add.jpg), [Ledger](04-ledger.jpg), [Commitments](07-commitments.jpg), [Gold](13-gold-detail.jpg), [Card](20-card.jpg), [Reports](25-reports.jpg) and [Settings](30-settings.jpg). Keep the four tabs, Indian currency grouping, prominent Safe to spend and separate card cash due. Use the gallery below for secondary flows. Omit browser margins, demo controls and personalized sample names.

Draw the missing payment, settlement and renewal forms from the PRD. Include review, validation, success, cancellation and reversal states. Show empty, overdue, negative budget, permission denied and recovery states. Keep every amount readable at narrow widths and large text sizes.

Define changeable roles for surface, text, muted text, primary action, savings, warning and error. Use labels and icons alongside color. Compare light and dark versions of the same screens before choosing a palette. The current brown and apricot colors are provisional.

## Screenshot gallery

### Home and Ledger

| | | |
| --- | --- | --- |
| [01 Home](01-home.jpg)<br><a href="01-home.jpg"><img src="01-home.jpg" width="192" alt="Capture 1"></a> | [02 Quick Add](02-quick-add.jpg)<br><a href="02-quick-add.jpg"><img src="02-quick-add.jpg" width="192" alt="Capture 2"></a> | [03 Category Picker](03-category-picker.jpg)<br><a href="03-category-picker.jpg"><img src="03-category-picker.jpg" width="192" alt="Capture 3"></a> |
| [04 Ledger](04-ledger.jpg)<br><a href="04-ledger.jpg"><img src="04-ledger.jpg" width="192" alt="Capture 4"></a> | [05 Ledger Filters](05-ledger-filters.jpg)<br><a href="05-ledger-filters.jpg"><img src="05-ledger-filters.jpg" width="192" alt="Capture 5"></a> | [06 Edit Expense](06-edit-expense.jpg)<br><a href="06-edit-expense.jpg"><img src="06-edit-expense.jpg" width="192" alt="Capture 6"></a> |

### Commitments and payment attempts

| | | |
| --- | --- | --- |
| [07 Commitments](07-commitments.jpg)<br><a href="07-commitments.jpg"><img src="07-commitments.jpg" width="192" alt="Capture 7"></a> | [08 Add Loan](08-add-loan.jpg)<br><a href="08-add-loan.jpg"><img src="08-add-loan.jpg" width="192" alt="Capture 8"></a> | [09 Add Gold](09-add-gold.jpg)<br><a href="09-add-gold.jpg"><img src="09-add-gold.jpg" width="192" alt="Capture 9"></a> |
| [10 Add RD](10-add-rd.jpg)<br><a href="10-add-rd.jpg"><img src="10-add-rd.jpg" width="192" alt="Capture 10"></a> | [11 Add Card](11-add-card.jpg)<br><a href="11-add-card.jpg"><img src="11-add-card.jpg" width="192" alt="Capture 11"></a> | [12 Add Custom](12-add-custom.jpg)<br><a href="12-add-custom.jpg"><img src="12-add-custom.jpg" width="192" alt="Capture 12"></a> |
| [13 Gold Detail](13-gold-detail.jpg)<br><a href="13-gold-detail.jpg"><img src="13-gold-detail.jpg" width="192" alt="Capture 13"></a> | [14 Renewal](14-renewal.jpg)<br><a href="14-renewal.jpg"><img src="14-renewal.jpg" width="192" alt="Capture 14"></a> | [15 Part Payment](15-part-payment.jpg)<br><a href="15-part-payment.jpg"><img src="15-part-payment.jpg" width="192" alt="Capture 15"></a> |
| [16 Gold Payment](16-gold-payment.jpg)<br><a href="16-gold-payment.jpg"><img src="16-gold-payment.jpg" width="192" alt="Capture 16"></a> | [17 Loan](17-loan.jpg)<br><a href="17-loan.jpg"><img src="17-loan.jpg" width="192" alt="Capture 17"></a> | [18 RD](18-rd.jpg)<br><a href="18-rd.jpg"><img src="18-rd.jpg" width="192" alt="Capture 18"></a> |
| [19 Custom](19-custom.jpg)<br><a href="19-custom.jpg"><img src="19-custom.jpg" width="192" alt="Capture 19"></a> | [20 Card](20-card.jpg)<br><a href="20-card.jpg"><img src="20-card.jpg" width="192" alt="Capture 20"></a> | [21 Card Payment](21-card-payment.jpg)<br><a href="21-card-payment.jpg"><img src="21-card-payment.jpg" width="192" alt="Capture 21"></a> |
| [22 Card Edit](22-card-edit.jpg)<br><a href="22-card-edit.jpg"><img src="22-card-edit.jpg" width="192" alt="Capture 22"></a> | [23 Completed](23-completed.jpg)<br><a href="23-completed.jpg"><img src="23-completed.jpg" width="192" alt="Capture 23"></a> | [24 Archived](24-archived.jpg)<br><a href="24-archived.jpg"><img src="24-archived.jpg" width="192" alt="Capture 24"></a> |

### Reports and export

| | | |
| --- | --- | --- |
| [25 Reports](25-reports.jpg)<br><a href="25-reports.jpg"><img src="25-reports.jpg" width="192" alt="Capture 25"></a> | [26 Export](26-export.jpg)<br><a href="26-export.jpg"><img src="26-export.jpg" width="192" alt="Capture 26"></a> | [27 CSV](27-csv.jpg)<br><a href="27-csv.jpg"><img src="27-csv.jpg" width="192" alt="Capture 27"></a> |
| [28 Export Error](28-export-error.jpg)<br><a href="28-export-error.jpg"><img src="28-export-error.jpg" width="192" alt="Capture 28"></a> | [29 Report Totals](29-report-totals.jpg)<br><a href="29-report-totals.jpg"><img src="29-report-totals.jpg" width="192" alt="Capture 29"></a> |  |

### Settings and appearance

| | | |
| --- | --- | --- |
| [30 Settings](30-settings.jpg)<br><a href="30-settings.jpg"><img src="30-settings.jpg" width="192" alt="Capture 30"></a> | [31 Salary](31-salary.jpg)<br><a href="31-salary.jpg"><img src="31-salary.jpg" width="192" alt="Capture 31"></a> | [32 Categories](32-categories.jpg)<br><a href="32-categories.jpg"><img src="32-categories.jpg" width="192" alt="Capture 32"></a> |
| [33 Category actions](33-category-edit.jpg)<br><a href="33-category-edit.jpg"><img src="33-category-edit.jpg" width="192" alt="Capture 33"></a> | [34 Reminders](34-reminders.jpg)<br><a href="34-reminders.jpg"><img src="34-reminders.jpg" width="192" alt="Capture 34"></a> | [35 Security](35-security.jpg)<br><a href="35-security.jpg"><img src="35-security.jpg" width="192" alt="Capture 35"></a> |
| [36 Appearance](36-appearance.jpg)<br><a href="36-appearance.jpg"><img src="36-appearance.jpg" width="192" alt="Capture 36"></a> | [37 Light Large](37-light-large.jpg)<br><a href="37-light-large.jpg"><img src="37-light-large.jpg" width="192" alt="Capture 37"></a> | [38 Home Light](38-home-light.jpg)<br><a href="38-home-light.jpg"><img src="38-home-light.jpg" width="192" alt="Capture 38"></a> |
| [39 Display Light](39-display-light.jpg)<br><a href="39-display-light.jpg"><img src="39-display-light.jpg" width="192" alt="Capture 39"></a> |  |  |

### Backup and restore

| | | |
| --- | --- | --- |
| [40 Backup](40-backup.jpg)<br><a href="40-backup.jpg"><img src="40-backup.jpg" width="192" alt="Capture 40"></a> | [41 Backup Restore](41-backup-restore.jpg)<br><a href="41-backup-restore.jpg"><img src="41-backup-restore.jpg" width="192" alt="Capture 41"></a> | [42 Encrypted](42-encrypted.jpg)<br><a href="42-encrypted.jpg"><img src="42-encrypted.jpg" width="192" alt="Capture 42"></a> |
| [43 JSON](43-json.jpg)<br><a href="43-json.jpg"><img src="43-json.jpg" width="192" alt="Capture 43"></a> | [44 Snapshot picker](44-snapshots.jpg)<br><a href="44-snapshots.jpg"><img src="44-snapshots.jpg" width="192" alt="Capture 44"></a> | [45 Corrupt](45-corrupt.jpg)<br><a href="45-corrupt.jpg"><img src="45-corrupt.jpg" width="192" alt="Capture 45"></a> |
| [46 Restore Preview](46-restore-preview.jpg)<br><a href="46-restore-preview.jpg"><img src="46-restore-preview.jpg" width="192" alt="Capture 46"></a> | [47 Wrong passphrase attempt](47-restore-wrong.jpg)<br><a href="47-restore-wrong.jpg"><img src="47-restore-wrong.jpg" width="192" alt="Capture 47"></a> |  |

### About, demo controls and lock

| | | |
| --- | --- | --- |
| [48 About](48-about.jpg)<br><a href="48-about.jpg"><img src="48-about.jpg" width="192" alt="Capture 48"></a> | [49 Licenses](49-licenses.jpg)<br><a href="49-licenses.jpg"><img src="49-licenses.jpg" width="192" alt="Capture 49"></a> | [50 Demo controls](50-controls.jpg)<br><a href="50-controls.jpg"><img src="50-controls.jpg" width="192" alt="Capture 50"></a> |
| [51 Lock](51-lock.jpg)<br><a href="51-lock.jpg"><img src="51-lock.jpg" width="192" alt="Capture 51"></a> | [52 Wrong PIN](52-wrong-pin.jpg)<br><a href="52-wrong-pin.jpg"><img src="52-wrong-pin.jpg" width="192" alt="Capture 52"></a> | [53 PIN Recovery](53-pin-recovery.jpg)<br><a href="53-pin-recovery.jpg"><img src="53-pin-recovery.jpg" width="192" alt="Capture 53"></a> |

### Budget scenarios and onboarding

| | | |
| --- | --- | --- |
| [54 Over Budget](54-over-budget.jpg)<br><a href="54-over-budget.jpg"><img src="54-over-budget.jpg" width="192" alt="Capture 54"></a> | [55 Zero Salary](55-zero-salary.jpg)<br><a href="55-zero-salary.jpg"><img src="55-zero-salary.jpg" width="192" alt="Capture 55"></a> | [56 Next Month](56-next-month.jpg)<br><a href="56-next-month.jpg"><img src="56-next-month.jpg" width="192" alt="Capture 56"></a> |
| 57 Onboarding *(removed — personal name)* | [58 Setup Salary](58-setup-salary.jpg)<br><a href="58-setup-salary.jpg"><img src="58-setup-salary.jpg" width="192" alt="Capture 58"></a> | [59 Setup Categories](59-setup-categories.jpg)<br><a href="59-setup-categories.jpg"><img src="59-setup-categories.jpg" width="192" alt="Capture 59"></a> |
| [60 Setup Reminders](60-setup-reminders.jpg)<br><a href="60-setup-reminders.jpg"><img src="60-setup-reminders.jpg" width="192" alt="Capture 60"></a> | [61 Setup Lock](61-setup-lock.jpg)<br><a href="61-setup-lock.jpg"><img src="61-setup-lock.jpg" width="192" alt="Capture 61"></a> | [62 After onboarding](62-setup-result.jpg)<br><a href="62-setup-result.jpg"><img src="62-setup-result.jpg" width="192" alt="Capture 62"></a> |

### Linked payments and month changes

| | | |
| --- | --- | --- |
| [63 Ledger Seed](63-ledger-seed.jpg)<br><a href="63-ledger-seed.jpg"><img src="63-ledger-seed.jpg" width="192" alt="Capture 63"></a> | [64 RD Editor](64-rd-editor.jpg)<br><a href="64-rd-editor.jpg"><img src="64-rd-editor.jpg" width="192" alt="Capture 64"></a> | [65 RD Confirm](65-rd-confirm.jpg)<br><a href="65-rd-confirm.jpg"><img src="65-rd-confirm.jpg" width="192" alt="Capture 65"></a> |
| [66 January](66-january.jpg)<br><a href="66-january.jpg"><img src="66-january.jpg" width="192" alt="Capture 66"></a> | [67 Empty Report](67-empty-report.jpg)<br><a href="67-empty-report.jpg"><img src="67-empty-report.jpg" width="192" alt="Capture 67"></a> |  |

### Clear data and empty states

| | | |
| --- | --- | --- |
| [68 Clear Confirm](68-clear-confirm.jpg)<br><a href="68-clear-confirm.jpg"><img src="68-clear-confirm.jpg" width="192" alt="Capture 68"></a> | [69 Clear Review](69-clear-review.jpg)<br><a href="69-clear-review.jpg"><img src="69-clear-review.jpg" width="192" alt="Capture 69"></a> | [70 Welcome](70-blank.jpg)<br><a href="70-blank.jpg"><img src="70-blank.jpg" width="192" alt="Capture 70"></a> |
| [71 No Salary](71-no-salary.jpg)<br><a href="71-no-salary.jpg"><img src="71-no-salary.jpg" width="192" alt="Capture 71"></a> | [72 Empty Ledger](72-empty-ledger.jpg)<br><a href="72-empty-ledger.jpg"><img src="72-empty-ledger.jpg" width="192" alt="Capture 72"></a> | [73 Empty Commitments](73-empty-commitments.jpg)<br><a href="73-empty-commitments.jpg"><img src="73-empty-commitments.jpg" width="192" alt="Capture 73"></a> |
