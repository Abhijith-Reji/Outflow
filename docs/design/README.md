# Outflow design

## Brand assets

| Asset | Use |
| --- | --- |
| [App icon (dark)](brand/outflow-app-icon.svg) | Square, 512 × 512 SVG artwork for the dark launcher icon and standalone mark (`#121316` background, `#E6E8EC` ring, `#8AB4F8` quarter-arc). |
| [App icon (light)](brand/outflow-app-icon-light.svg) | Square, 512 × 512 light variant (`#FFFFFF` background, `#121316` ring, `#0B57D0` quarter-arc). |
| [Wordmark for dark backgrounds](brand/outflow-logo-dark-bg.svg) | Neutral light lettering (`#E6E8EC`) with calm blue quarter-arc (`#8AB4F8`) on a transparent background. |
| [Wordmark for light backgrounds](brand/outflow-logo-light-bg.svg) | Neutral charcoal lettering (`#121316`) with deep Material blue quarter-arc (`#0B57D0`) on a transparent background. |

The active brand assets use the geometric ring-and-arc mark aligned to the **Material 3 Neutral Charcoal + Calm Blue** design system (`#121316` / `#E6E8EC` / `#8AB4F8` dark; `#F7F8FA` / `#121316` / `#0B57D0` light). Legacy brand SVGs were removed and replaced in commit `65e86db`.

## Mobile prototype & Stitch reference

See the [Outflow browser review notes](prototype-screenshots/README.md) for tested Lovable flows, issues, and Android checks (legacy `.jpg` captures are gitignored locally; `57-onboarding.jpg` was removed).

The Stitch reference project (`projects/1336964014766237258`) holds the Material 3 screens, including the latest refinements implemented in commit `9b45703`:
- `08-05b About Outflow — Option B (Grouped List)`
- `08-03 Settings — Security & Auto-Lock`
- `05-02 Mark as Paid (Light Mode)`
- `01-03 App Lock — PIN & Biometric` (exact-length auto-unlock keypad)
- `07-01 Reports (December 2026)`

See [STITCH_PROMPT.md](STITCH_PROMPT.md) and [LOVABLE_PROMPT.md](LOVABLE_PROMPT.md) for historical prompts. The [PRD](../PRD.md) defines the production screens and behavior.
