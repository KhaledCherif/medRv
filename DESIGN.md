---
name: MediRDV
description: Prenez soin de votre temps. Calm, reassuring appointment booking for patients and doctors.
colors:
  navy: "#073b6f"
  navy-deep: "#062d56"
  teal: "#08b9b4"
  teal-dark: "#009b9a"
  teal-ink: "#007a78"
  mist: "#eef8fc"
  white: "#ffffff"
  slate-text: "#475569"
  slate-muted: "#64748b"
  sky-hairline: "#e0f2fe"
  sky-border: "#bae6fd"
  amber-wash: "#fffbeb"
  amber-ink: "#78350f"
  red-wash: "#fef2f2"
  red-ink: "#b91c1c"
typography:
  display:
    fontFamily: "Inter, ui-sans-serif, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "3.75rem"
    fontWeight: 900
    lineHeight: 1.25
    letterSpacing: "-0.025em"
  headline:
    fontFamily: "Inter, ui-sans-serif, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "1.875rem"
    fontWeight: 900
    lineHeight: 1.2
  title:
    fontFamily: "Inter, ui-sans-serif, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "1.25rem"
    fontWeight: 700
    lineHeight: 1.4
  body:
    fontFamily: "Inter, ui-sans-serif, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "1rem"
    fontWeight: 400
    lineHeight: 1.75
  label:
    fontFamily: "Inter, ui-sans-serif, system-ui, -apple-system, Segoe UI, sans-serif"
    fontSize: "0.875rem"
    fontWeight: 700
    lineHeight: 1.25rem
rounded:
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "24px"
  full: "9999px"
spacing:
  xs: "8px"
  sm: "12px"
  md: "20px"
  lg: "28px"
  xl: "32px"
  section: "64px"
components:
  button-primary:
    backgroundColor: "{colors.teal-ink}"
    textColor: "{colors.white}"
    typography: "{typography.label}"
    rounded: "{rounded.md}"
    padding: "12px 20px"
    height: "48px"
  button-primary-hover:
    backgroundColor: "{colors.navy}"
  button-secondary:
    backgroundColor: "{colors.white}"
    textColor: "{colors.navy}"
    rounded: "{rounded.md}"
    padding: "8px 16px"
  button-dark:
    backgroundColor: "{colors.navy}"
    textColor: "{colors.white}"
    rounded: "{rounded.md}"
    padding: "8px 16px"
  input:
    backgroundColor: "{colors.white}"
    textColor: "{colors.navy}"
    rounded: "{rounded.md}"
    padding: "12px 16px"
  card-panel:
    backgroundColor: "{colors.white}"
    rounded: "{rounded.xl}"
    padding: "28px"
  chip-neutral:
    backgroundColor: "{colors.mist}"
    textColor: "{colors.navy}"
    rounded: "{rounded.full}"
    padding: "4px 12px"
  chip-accent:
    backgroundColor: "{colors.mist}"
    textColor: "{colors.teal-ink}"
    rounded: "{rounded.full}"
    padding: "4px 12px"
  notice-warning:
    backgroundColor: "{colors.amber-wash}"
    textColor: "{colors.amber-ink}"
    rounded: "{rounded.md}"
    padding: "12px 16px"
  notice-error:
    backgroundColor: "{colors.red-wash}"
    textColor: "{colors.red-ink}"
    rounded: "{rounded.md}"
    padding: "12px 16px"
---

# Design System: MediRDV

## Overview

**Creative North Star: "The Calm Waiting Room"**

MediRDV should feel like a quiet, well-lit waiting room where someone has already told you what happens next. Surfaces are white and pale mist, ink is a deep navy, and teal marks what matters: the next action, the current status, the thing you were looking for. Nothing startles. Panels are generously rounded and lifted on a soft, navy-tinted shadow, so the page reads as a few calm, separate cards rather than a dense grid.

The system is built for the least confident patient. Type is bold and large, with labels in heavy weights, buttons that are big and obvious, and one decision per panel. Calm here is never vagueness: every status is spelled out in words, every error says what to do, and contrast meets WCAG 2.1 AA.

Density is low on patient screens and moderate on doctor screens, where lists of requests and slots need scanning. Both sides share the same tokens and vocabulary, because they describe the same appointment.

**Key Characteristics:**
- White and mist surfaces, navy ink, teal reserved for action and status.
- Soft, pillowy geometry: 12px controls, 24px panels, full pills for chips.
- One soft navy-tinted shadow for panels; small flat shadows for minor cards.
- Heavy type (700–900) with generous line height; every heading stands on its own, with no label above it.
- Everything AA: teal as text or as a button fill uses the darker Teal Ink.

## Colors

A cool, clinical-but-gentle palette: deep navy ink on white and sky-tinted mist, with a single teal family carrying all emphasis.

### Primary
- **Lagoon Teal** (#08b9b4): the brand accent. Use it for decorative fills, icons, spinners, tinted backgrounds (at 10% alpha), and large display text. It fails AA as small text and under white text, so never use it for either.
- **Deep Lagoon** (#009b9a): retired from text and fills. It reaches only 3.4:1 on white, so if it returns it is limited to bold text 18.66px and larger, borders, and icons.
- **Teal Ink** (#007a78): the AA-safe teal at 5.2:1 on white and 4.8:1 on mist. Required for primary button fills under white text, for teal links, status text at body or label size, selected states, and focus rings (Lagoon Teal is only 2.4:1, below the 3:1 a focus indicator needs). Available as `teal-ink` in `tailwind.config.js`; the shared `.focus-ring` class in `styles.css` applies the ring.

### Secondary
- **Harbour Navy** (#073b6f): the ink of the whole system, at 11.3:1 on white. Headlines, body headings, nav links, dark buttons, and the footer background.
- **Night Harbour** (#062d56): the deeper navy, used only as the second stop of the navy call-to-action band and for dark-surface depth.

### Neutral
- **Clean White** (#ffffff): page and panel background.
- **Morning Mist** (#eef8fc): alternate section background, hover fill for menu items, and chip background.
- **Slate Text** (#475569): secondary body copy and descriptions.
- **Slate Muted** (#64748b): hints and helper text. It's the lightest grey allowed for text on white.
- **Sky Hairline** (#e0f2fe): header rule, nav borders, and quiet card borders.
- **Sky Border** (#bae6fd): input and secondary-button strokes.

### Status
- **Amber Wash / Amber Ink** (#fffbeb / #78350f): pending, waiting, and logout warnings.
- **Red Wash / Red Ink** (#fef2f2 / #b91c1c): errors and declined or failed states.

### Named Rules
**The Teal Ink Rule.** Any teal that carries text or sits under white text is Teal Ink (#007a78). Lagoon Teal is for fills, icons, rings, and display sizes only.

**The Teal Means Next Rule.** Teal marks the next action or the current status. If an element is neither, it is navy, slate, or mist.

## Typography

**Display Font:** Inter (falling back to the system UI stack)
**Body Font:** Inter (same stack)

**Character:** A single humanist sans used at heavy weights. Black (900) headlines and bold (700) labels give a warm, confident voice that stays legible for older readers. *Inter is declared but not loaded, so the app currently renders in the system UI font (Segoe UI on Windows). Load Inter or drop it from the stack; don't leave the mismatch.*

### Hierarchy
- **Display** (900, 2.25rem at mobile rising to 3.75rem, line-height 1.25, tracking -0.025em): the landing hero only.
- **Headline** (900, 1.875rem rising to 2.25rem): page and section titles.
- **Title** (700, 1.25rem, line-height 1.4): panel and card headings.
- **Body** (400, 1rem, line-height 1.75, Slate Text): descriptions and explanations, capped around 42rem (`max-w-2xl`).
- **Label** (700, 0.875rem): buttons, chips, form labels, and metadata.

### Named Rules
**The Heading Speaks Rule.** No eyebrow, kicker or overline above a heading, in any style. The headline names the page by itself; where a page needs context ("Espace patient"), the back link and the active nav carry it.

**The Never Below 14 Rule.** No readable text smaller than 0.875rem (14px). Use 0.75rem only for decorative tags that repeat information shown elsewhere.

## Layout

The content column is centered at max 80rem (`max-w-7xl`) with 20px side gutters (32px at `lg`). Task screens narrow to 36rem for forms and 42–56rem for lists and detail views. Spacing follows Tailwind's 4px scale. Controls use 12px by 20px padding, panels 28–40px, gaps between stacked panels 32px, and landing sections 64px of vertical rhythm.

Layouts are single-column on mobile and open into 2–4 column grids at `md` and `lg`. The main nav collapses into a "Menu" toggle below `xl` (1280px). Breakpoints are Tailwind defaults: sm 640, md 768, lg 1024, xl 1280.

## Elevation & Depth

A gentle hybrid. Primary panels float on one soft, wide, navy-tinted shadow. Minor cards sit on a near-flat hairline shadow or a border alone. The header uses a 95% white backdrop blur when it sticks. Depth expresses grouping, never urgency.

### Shadow Vocabulary
- **Soft Lift** (`box-shadow: 0 14px 40px rgba(7, 59, 111, 0.12)`): main task panels, the account menu, the landing search, and CTA blocks.
- **Hairline** (`box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05)`): small cards in grids and list items.

### Named Rules
**The One Lift Rule.** A screen has one layer of Soft Lift. Don't stack lifted panels inside lifted panels.

## Shapes

Soft and pillowy throughout. Controls such as buttons, inputs and menu items use a 12px radius. Primary panels use 24px. Medium cards and the landing search shell use 16px. Status chips, badges, avatars and step numbers are full pills or circles. Borders are 1px sky hairlines; strong 1px Teal Ink borders mark outlined actions. No sharp corners anywhere.

## Components

### Buttons
Big, soft, and obvious. A patient should never wonder what to press.
- **Shape:** gently rounded (12px), at least 48px tall in practice (12px vertical padding plus bold label).
- **Primary:** Teal Ink fill with white bold label, 12px by 20px padding. Full width on mobile forms, auto width from `sm`. No gradients.
- **Hover / Focus:** hover deepens to navy. Focus shows a 2px Teal Ink ring with a 2px offset (`.focus-ring`); anything without its own ring still gets the global 2px Teal Ink `:focus-visible` outline from `styles.css`. Disabled sits at 50–60% opacity with a not-allowed cursor. A *busy* button is different: it keeps full opacity, shows a spinner, uses `aria-disabled` and `aria-busy` so it keeps focus, and keeps its label readable ("Envoi en cours…").
- **Secondary:** white with a Sky Border stroke and navy bold label, filling with mist on hover.
- **Dark:** navy fill with white label, for in-panel actions on doctor screens.
- **Text link action:** bold Teal Ink underlined text for low-stakes actions ("Modifier", "Réessayer").
- **Pill CTA:** a full-pill Teal Ink button, only in the header "S’inscrire" and landing CTA band.

### Chips
- **Style:** full pill, 4px by 12px, bold 14px label. Neutral chips are mist with navy text; accent chips are mist (or teal at 10%) with Teal Ink text; warning chips are Amber Wash with Amber Ink.
- **State:** a chip always carries a word ("En attente", "Confirmé"), never color alone.

### Cards / Containers
- **Corner Style:** 24px for panels, 16px for grid cards.
- **Background:** white on white pages, white on Morning Mist sections, navy for the one emphasized summary panel.
- **Shadow Strategy:** Soft Lift for the main panel, Hairline for grid cards (see Elevation & Depth).
- **Border:** optional Sky Hairline on grid cards.
- **Internal Padding:** 28px on mobile, 32–40px from `sm`.

### Inputs / Fields
- **Style:** white field with a 1px Sky Border, 12px radius, 12px by 16px padding, navy text, and the label above in bold 14px navy.
- **Focus:** the border turns Teal Ink (5.2:1) with a 2px Teal Ink ring at 30% alpha around it. Never remove the outline without this replacement.
- **Placeholder:** Slate Muted (#64748b), set globally in `styles.css`; the browser's default grey is only 2.5:1.
- **Error / Disabled:** the error message sits below the field in Red Ink text, inside a Red Wash notice for form-level errors. The OTP or MFA code field uses 18px tracked-wide text.

### Navigation
- **Style:** sticky white header (95% opacity, backdrop blur) with a Sky Hairline bottom rule. Logo at 48–56px tall on the left; semibold navy links that turn Teal Ink on hover.
- **Account menu:** pill trigger ("Mon compte") with a Sky Hairline border, opening a white 16px-radius panel on Soft Lift with mist-hover rows.
- **Mobile:** a "Menu" text button below 1280px reveals a stacked column of the same links.
- **Footer:** navy band with sky-tinted links and the logo on a white rounded plate.

### Icons
Drawn inline SVG in one style: 24px grid, 2–2.25px round stroke in `currentColor`, `aria-hidden="true"` beside a visible label. Back links pair a left arrow with their text ("Retour à mes rendez-vous"). Never use typed characters (←, ✓, ✉) as icons.

### Status Notice (signature)
Inline notices that explain state in plain French: warnings and pending in Amber Wash, errors in Red Wash, neutral info in mist, all with a 12px radius and `role="alert"` or `role="status"`. This is how the system keeps the "never ambiguous" promise without raising its voice. Status notices describe a lasting state (a pending decision, a form error, a page that cannot load); the result of an action goes in a toast.

### Toasts
The result of an action (saved, confirmed, refused, could not be verified) appears in one stack: bottom-right on desktop (26rem wide), full width along the bottom on phones, at most three. A toast is a white card with a 16px radius, a soft shadow and a hairline border coloured by its kind: slate for success, red-200 for failure and amber-300 for an uncertain outcome. The icon matches the kind (Teal Ink check, red-700 alert, amber-700 clock). Titles are short, in sentence case and without a full stop; an optional detail line says what to do next, and an optional underlined Teal Ink action ("Réessayer", "Actualiser") runs it. Success closes itself after 6 s, paused while hovered or focused; failure and uncertain stay until closed with the 44px close button. A newer result for the same action replaces the earlier toast, and a full stack drops the oldest success before any failure. Logging out clears the stack. While it shows toasts, the stack is a landmark named "Messages récents". Failures are announced assertively and success politely, focus never moves on its own (closing a focused toast hands focus to the next one, or back), and the 180ms rise is removed under reduced motion. Field validation stays next to its field, and a recovery that must survive navigation stays inline as a Status Notice. Built with `ToastService` (`success`, `error`, `uncertain`) and the `app-toasts` host in the app shell.

## Do's and Don'ts

### Do:
- **Do** use Teal Ink (#007a78) for every teal button fill under white text and every teal text below 18.66px bold.
- **Do** keep navy (#073b6f) as the default ink for headings, labels and nav.
- **Do** give every status a word as well as a color (chip label, notice text).
- **Do** keep controls at a 12px radius and panels at 24px, and keep targets at least 44px tall.
- **Do** use one Soft Lift panel per screen to carry the main task.
- **Do** let a black-weight headline name the page or section on its own.

### Don't:
- **Don't** put white text on Lagoon Teal (#08b9b4) or Deep Lagoon (#009b9a). Both fail AA (2.4:1 and 3.4:1).
- **Don't** use grey lighter than Slate Muted (#64748b) for any text on white.
- **Don't** set readable text below 14px.
- **Don't** use sharp corners or hard, dark shadows. They break the calm.
- **Don't** convey status by color alone, or use red for anything other than errors and declines.
- **Don't** put an eyebrow, kicker or small tracked label above a heading.
- **Don't** use typed characters or emoji as icons.
