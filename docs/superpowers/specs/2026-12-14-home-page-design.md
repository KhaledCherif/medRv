# Home page redesign — design

Date: 2026-12-14 · Status: awaiting approval · Size: small change

## Intent

The current home page feels generic: decorative glows, a "Rendez-vous simplifié" card, four interchangeable benefit cards with typed-character icons. It could belong to any booking site. The new page tells a visitor who isn't signed in three things, by showing rather than claiming:

1. you can book a doctor;
2. you can follow all your rendez-vous in one place;
3. you save time.

It serves both audiences in PRODUCT.md: Tunisian patients (many older or not comfortable with technology) and the university jury watching the demo.

## Goals

- The hero shows MediRDV working: a doctor card with slots (one selected), a request marked "En attente", and a "Rendez-vous confirmé" notification.
- The search box and specialty shortcuts actually take you to matching search results.
- Signed-in patients never see the marketing page; signed-in doctors don't either.
- Every claim on the page is something MediRDV does today.

## Non-goals

- Insurance is not part of the pitch (user decision).
- No section addressed to doctors (user decision: removed).
- No change to the visual world in DESIGN.md (navy, teal, mist, rounded panels).
- Other screens are out of scope, apart from the small search addition below.

## Anti-goals

- A preview that could be mistaken for a real doctor or real availability.
- A hero that is empty or stuck loading when the backend has no data or is slow.
- Fabricated testimonials, statistics or partner claims.

## Constraints

- Angular 16 + Tailwind; French UI; WCAG 2.1 AA (Teal Ink `#007a78` for teal text and fills under white text, `.focus-ring` for focus).
- Craft rules from this project's Impeccable setup: no eyebrow labels above headings, no typed characters as icons, no decorative glows.

## Approaches considered

**Direction of the page** (chosen: A)
- A. Show the real product in the hero. Chosen: it shows "book" and "track" working, which is the message.
- B. Search-tool page with almost no marketing. Fastest for older patients, but plain for a demo. Its specialty shortcuts are borrowed into A.
- C. Before/after contrast with phoning the practice. Persuasive, but long, and it pushes search down.

**How the preview is built** (chosen: A)
- A. Built in code with fixed sample data, labelled "Exemple". Chosen: always renders, works with an empty database, responsive, readable by screen readers. Cost: update it by hand if the booking screens change.
- B. Live doctor and slots from the API. Rejected: empty or slow in a demo.
- C. Screenshot. Rejected: goes stale, blurry, not responsive, invisible to screen readers.

## The page, top to bottom (as approved in the sketch)

1. **Header** — unchanged (logo, Trouver un médecin, Connexion, S'inscrire).
2. **Hero** — left: "Prenez rendez-vous avec un médecin, sans appeler le cabinet.", the line "Choisissez un créneau libre, envoyez votre demande, et suivez la réponse du médecin au même endroit.", a working search box, and one-tap specialty shortcuts (e.g. Médecine générale, Pédiatrie, Cardiologie). Right: the sample product preview described in Goals, labelled "Exemple". On phones the search comes first and the preview follows.
3. **"Tous vos rendez-vous au même endroit"** — a short explanation (each request shows its state; a notification and an e-mail for each answer from the doctor) beside a sample list with three states: Confirmé, En attente, Terminé.
4. **"Gagnez du temps"** — three concrete points: *À toute heure* (book evenings and weekends), *Sans relancer* (the doctor answers in MediRDV), *Annulation en ligne* (up to 24 h before).
5. **Footer** — unchanged, apart from the mobile logo stretch fix.

## Decided how (builder's calls, stated to the user)

- Move the home page out of `app.component.html` into its own page component on the empty route.
- Signed-in visitors are redirected: patients to `/patient`, doctors to `/doctor`.
- The home search sends `/doctors?q=…`; a shortcut sends `/doctors?specialty=…`. The doctor search page reads these on arrival and runs the search.

## Left to the builder

- Final French wording of supporting lines, within the facts above.
- How the redirect is wired (route guard or component), and the rule for an account holding both roles (proposal: patient space first).
- Whether shortcuts pass a specialty id or name, given the specialties catalog the search page already loads.
- Exact sample names, dates and times (clearly synthetic).
- Motion, if any: at most one restrained moment, such as the notification appearing, respecting reduced motion.
