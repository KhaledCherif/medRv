# Success and failure toasts — design

Status: approved in conversation on 2026-12-14 ("replace them, sounds right, run with it").

## Intent

When someone saves, confirms, cancels or deletes something, MediRDV currently prints the result as a coloured box somewhere on the page. The box is often above the fold, disappears on reload, and looks different on every page. Toasts give every action result one consistent place, look and voice, without moving focus.

## Goals

- One toast system for action results across the app.
- Toasts **replace** inline result messages; nothing is said twice.
- Success: white card, Teal Ink check icon, short title, optional one-line detail. Closes itself after 6 s; the timer pauses while the toast is hovered or focused.
- Failure: red icon, what happened and what to do, optional action (for example "Réessayer"). Stays until closed.
- Uncertain outcome (connection lost mid-action, response cannot be verified): amber icon, stays until closed, optional action.
- Stacked bottom-right on desktop, full width along the bottom on phones, at most 3 visible (the oldest is dropped).
- Accessibility: announced through permanent live regions (polite for success, assertive for failure and uncertain), focus never moves, close button at least 44 px, no motion under `prefers-reduced-motion`.

## Non-goals

- Field validation errors stay inline next to their fields (schedule form validation, MFA code errors, insurance-number errors on the patient profile).
- Full-page outcomes stay pages (booking review "Demande envoyée", load failures, signed-out, forbidden, profile-required).
- Recovery panels tied to a persisted attempt stay inline, because they outlive navigation and carry the retry that a toast cannot keep (schedule "Vérification nécessaire", doctor request "Décision à vérifier", doctor appointment completion/cancellation uncertain and conflict, the patient cancel dialog).

## Anti-goals

- A toast that steals focus or traps keyboard users.
- A failure that silently vanishes before it can be read.
- Toast actions that run against a page the person already left.

## Approaches considered

1. **Root `ToastService` + one `<app-toasts>` host in the app shell (chosen).** Pages call `toasts.success(...)`; the host renders the stack. Matches the NgModule app, no dependency, easy to test.
2. A third-party toast library (ngx-toastr and similar). Fast to wire, but its markup, motion and live-region behaviour fight the design system and the accessibility rules above.
3. Per-page toast components. Each page owns its stack; duplicates timers and live regions, and results are lost on navigation.

## Design

- `core/toast/toast.service.ts`: `success(title, detail?)`, `error(title, detail?, action?)`, `uncertain(title, detail?, action?)`, `dismiss(id)`, `pause(id)`, `resume(id)`, `dropActionable()`; `toasts` list and `changes` observable. Action = `{ label, run }`; running it also closes the toast.
- `shared` host component `app-toasts`, placed once in `app.component.html`. Two permanent lists: assertive (failure, uncertain) and polite (success).
- On navigation start, toasts that carry an action are dropped (anti-goal: actions against a page you left). Toasts without actions survive navigation.
- Entry motion: 180 ms rise and fade; none under reduced motion.
- Added after the final review:
  - Each toast carries a key naming the action it reports on (for example `schedule`, `decision:<id>`, `patient-profile`). Trying the action again, or a newer result for it, replaces the earlier toast, so a failure never sits next to the success that followed it.
  - When the stack is full, the oldest success is dropped first; a failure goes only when every visible toast is a failure.
  - A result that arrives after the person left the page still shows, but without an action.
  - Hover and focus pause the timer independently.
  - Closing a focused toast moves focus to the next toast, or back to where it was before.

## Conversions

| Page | Becomes a toast | Stays inline |
|---|---|---|
| Header (logout) | uncertain: server logout not verified | — |
| Doctor schedule | success saved / deleted; errors 409, SLOT_IN_PAST, other refusals | form validation; "Vérification nécessaire" panel (5xx/0 shows only the panel) |
| Doctor requests | success confirmed / declined; 409 changed; uncertain (no action, the panel keeps "Réessayer cette décision") | "Décision à vérifier" panel |
| Doctor appointment detail | success completed / cancelled | uncertain and conflict panels |
| Patient profile, doctor profile editor | success "Votre profil est à jour."; generic "cannot confirm" → uncertain with "Actualiser" | insurance-number errors |
| MFA settings | success enabled / disabled; configuration unavailable / invalid | code errors; QR unavailable note |
| Notifications | mark-read failure → error with "Réessayer"; unverifiable → uncertain with "Actualiser" | — |
| Registration | submit failure → error | — |

## Left to the builder

Exact class names, icon paths, the action button style, and the wording of toast titles (short, French, sentence case, no full stop in titles).
