# Blagnion Web Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Bring the old Blagnion PWA up to parity with the Android app (v1.0.80): same look, same 10 themes, same screens, same notifications, and deploy it through CI.

**Architecture:** Merge branch `claude/beautiful-lovelace-m8q5sc` (folders `web/`, `auth/`, `server/`, `docs/web/`) into the default branch. Keep 2 Cloudflare Workers: `scodocprime-web` serves the PWA, relays `/api` and owns the D1 database `scodocprime` (sessions, push subscriptions); `scodocprime-auth` alone talks to the CAS and ScoDoc. The old betting Worker `scodocprime-paris` is no longer deployed: only its D1 database and migrations are kept, moved to `web/migrations/`. Port each missing Android screen from the Kotlin sources named per task into vanilla JS modules under `web/public/js/`.

**Tech Stack:** HTML/CSS/JS with no runtime dependency and no CDN, Cloudflare Workers + D1, Web Push (VAPID), Node 20 test scripts (`node --test` for unit tests, the existing `web/test/run.mjs` for end-to-end), Playwright (preinstalled) for iPhone emulation.

**Spec:** `docs/superpowers/specs/2026-12-08-blagnion-web-design.md`

## Global Constraints

- Android sources are the reference: each task names the `.kt` files it ports; copy, colors, sizes and timings come from there, not from memory.
- No runtime dependency, no CDN, no external font host: everything is served by the `web` Worker (`npm run build` embeds `web/public/`).
- Target Safari iOS 16.4+ as a home-screen PWA; layouts must hold from 375 px wide (iPhone SE) with safe areas (`env(safe-area-inset-*)`), and never scroll horizontally.
- The 10 theme ids, in order: `auto, kawaii, casino, noiror, aquarium, cosmos, arcenciel, neant, divin, bureau98`. Theme data is generated from Kotlin by `web/scripts/extract-themes.py` and never edited by hand.
- Bottom bar labels are fixed for every theme: `Accueil, Notes, EDT, Mails, Plus`; Plus entries: `Absences, Iris, Nouveautés, Paramètres`.
- Mail opens `https://mail.univ-tlse2.fr`, Iris opens `https://iris.univ-tlse2.fr`, in Safari. Never proxied.
- Upstream hosts allowed for the Workers: `authc.univ-toulouse.fr`, `scodocetudiant.iut-blagnac.fr` (auth only), `flopedt.iut-blagnac.fr`, `www.crous-toulouse.fr` (web only). Anything else is refused.
- Every rule of `docs/web/SECURITE.md` stays true; the canary-password check in `web/test/run.mjs` must keep passing.
- All UI copy in French. Commit after each task; push to `ccr-ff913d09-a3fhhx` only.

## Review Focus

- Session expired or ENT password changed while the PWA is open → login screen with a clear message, never a blank screen (Task 7).
- PWA opened offline → last relevé from cache with the theme's `vocab.offline` banner, like Android (Task 7).
- iPhone SE width and notch → no horizontal scroll on any screen, tab bar above the home indicator (Task 7, checked again in Task 15).
- `prefers-reduced-motion` or hidden tab → theme decorations stop animating (Task 8).
- Semester with no grades yet, or an evaluation with no note → empty states, simulator shows nothing pending rather than NaN (Tasks 4 and 5).

---

### Task 1: One branch, tests green

**Files:**
- Merge: `origin/claude/beautiful-lovelace-m8q5sc` into `ccr-ff913d09-a3fhhx`
- Modify: `.github/workflows/build.yml` (conflict)
- Modify: `web/package.json` (add `"test:unit": "node --test test/unit/"`, and run it first in `"test"`)
- Create: `web/test/unit/smoke.test.mjs`

**Interfaces:**
- Produces: the `web/test/unit/` folder, run by `npm test` in `web/`, which every later task adds tests to.

- [ ] **Step 1:** `git merge --no-ff origin/claude/beautiful-lovelace-m8q5sc`. In `build.yml` keep the current APK job unchanged; drop the old `server` job. Move `server/migrations/` to `web/migrations/` (`migrations_dir = "migrations"` on the D1 binding of `web/wrangler.toml`), delete the rest of `server/`, and point `web/test/run.mjs` at the new migrations folder.
- [ ] **Step 2:** Write `smoke.test.mjs` asserting that `web/public/index.html` exists and that `git ls-files app/` is unchanged by the merge (`git diff --quiet HEAD~1 -- app/` exit 0).
- [ ] **Step 3:** In `web/` run `npm ci && npm test`. Expected: all ok, including the canary check. Fix only what the merge broke.
- [ ] **Step 4:** Commit `Site web : ramené sur la branche principale`.

### Task 2: Deploy auth and web from CI

**Files:**
- Modify: `.github/workflows/build.yml`

- [ ] **Step 1:** Add jobs `auth` and `web`, gated like the old `server` job (skip when `secrets.CLOUDFLARE_API_TOKEN` is empty). `auth`: `npm ci` in `auth/` if it has a package.json (else `npx wrangler@4.42.0`), `node scripts/ensure-secrets.mjs` (creates missing Worker secrets without printing them), `wrangler d1 migrations apply scodocprime-auth --remote`, `wrangler deploy`. `web`: `needs: auth`, `npm ci && npm run build && npx wrangler d1 migrations apply scodocprime --remote && npx wrangler deploy` in `web/`. Pin every action by commit SHA as in commit `e18cfd9` of the old branch, the APK job's actions too.
- [ ] **Step 2:** Validate the YAML: `python3 -c "import yaml,sys;yaml.safe_load(open('.github/workflows/build.yml'))"` and `npx wrangler deploy --dry-run` in `web/` and `auth/`. Expected: no error.
- [ ] **Step 3:** Commit `CI : déploiement du site et du Worker auth`.

### Task 3: Relevé with weights and evaluation types

**Files:**
- Modify: `auth/src/releve.js` (`modules()`; `ue()`)
- Test: `web/test/unit/releve.test.mjs`
- Create: `web/test/fixtures/releve-sim.json` (the ScoDoc-format fixture of `app/src/test/java/fr/scodocprime/app/data/SimulationTest.kt`, converted to JSON)

**Interfaces:**
- Produces: each evaluation of `releve(...)` gains `poids: {[ueCode]: number} | null` and `type: 0|1|2|3` (0 normal, 1 rattrapage, 2 session 2, 3 bonus, from `evaluation_type`); `coef` becomes a number or `null`. Each `ue.modules[]` keeps `{code, coef, moyenne}` (the module's average inside that UE) and `ue.ects` keeps `{acquis, total}`.

- [ ] **Step 1:** Test: `releve(fixture)` gives evaluation `R1.01|3` with `type === 0` and `poids` equal to the fixture's object; the resit evaluation has `type === 1` and `coef === null`; an evaluation without `poids` gives `poids === null`.
- [ ] **Step 2:** Run `node --test test/unit/releve.test.mjs`, expect FAIL, implement, expect PASS.
- [ ] **Step 3:** Commit.

### Task 4: Simulator engine

**Files:**
- Create: `web/public/js/sim.js`
- Test: `web/test/unit/sim.test.mjs`

**Interfaces:**
- Consumes: the relevé shape of Task 3.
- Produces: `compute(r, notes, {until = null, calibrate = true} = {}) -> {ues: {[ueCode]: number|null}, general: number|null}`, `pending(r) -> Evaluation[]`, `naturalCompare(a, b) -> number`, `moduleOrder(a, b) -> number` (R… before SAÉ, then natural order of codes). `notes` is `{[evalKey]: number}`.

- [ ] **Step 1:** Port the six tests of `SimulationTest.kt` with the same numbers: own calculation UE1.1 = 12.4, UE1.2 = 8, general = 10.2 (`calibrate: false`); anchored 13.0 / 9.1 / 11.05; with the simulated note 14.2 / 9.1 / 11.65; `pending` keys `["R1.01|3"]`; order `R1.01, R1.02, R1.2, R1.10, SAÉ1.01, SAÉ1.02`. Add: a relevé with no evaluations gives `pending = []` and `general === null` (never NaN).
- [ ] **Step 2:** Run, expect FAIL. Port `data/Simulation.kt` (`noteOf`, `moduleInUe`, `plainModule`, `anchor`, `general` weighted by total ECTS, resit replaces the module average if better, session 2 always replaces it, bonus added weighted by poids, ABS counts 0). Run, expect PASS.
- [ ] **Step 3:** Commit.

### Task 5: Simulator screen

**Files:**
- Create: `web/public/js/simulator.js` (port of `ui/SimulatorScreen.kt`)
- Modify: `web/public/js/notes.js` (remove the old slider simulator of `ueScreen`, link to the new screen), `web/public/js/app.js` (register the view `simulateur`)
- Test: `web/test/unit/simulator.test.mjs` (pure helpers), e2e scenario in `web/test/e2e.test.mjs`

**Interfaces:**
- Consumes: `compute`, `pending`, `moduleOrder` from Task 4.
- Produces: `simulatorScreen() -> HTMLElement` registered as `registry.views.simulateur`.

- [ ] **Step 1:** e2e test: with the fake ScoDoc relevé, open the simulator; section title is `Évals restantes · par matière`; rows follow `moduleOrder`; entering 20 on one row changes the general average; when `compute(r, {}, {calibrate:false})` differs from ScoDoc by more than 0.05 the note `Une partie des notes n'est pas encore visible` is shown.
- [ ] **Step 2:** Run, FAIL; implement copying layout and copy from `SimulatorScreen.kt`; run, PASS.
- [ ] **Step 3:** Commit.

### Task 6: Themes from Kotlin

**Files:**
- Modify: `web/scripts/extract-themes.py` (read current `ui/Themes.kt`, plus `ScreenTexts` from `ui/Style2.kt`), `web/scripts/write-themes.mjs`
- Regenerate: `web/public/js/themes-data.js`
- Modify: `web/public/js/themes.js` (remove shop, gacha, ownership: every theme is available, as in `ui/ThemesScreen.kt`)
- Modify: `.github/workflows/build.yml` (web job: regenerate and `git diff --exit-code web/public/js/themes-data.js`)
- Test: `web/test/unit/themes.test.mjs`

**Interfaces:**
- Produces: `THEMES` entries `{id, name, colors:{…}, vocab:{moyenne, rang, offline, comment, emptyNews, notifTitle, notifText}, screens:{…}, deco}`, where `notifTitle`/`notifText` are template strings with `{code}`, `{desc}`, `{v}`; `applyTheme(id)`; `themeById(id)` falling back to `auto`.

- [ ] **Step 1:** Test: ids equal the 10 ids of Global Constraints in that order; `themeById("terminal").id === "auto"`; `kawaii` notif title for code R1.01 is `Kyaaa~ nouvelle nowote en R1.01 ✨`.
- [ ] **Step 2:** Run, FAIL; update the extractor and themes.js; regenerate; run, PASS.
- [ ] **Step 3:** Commit.

### Task 7: Look, bottom bar and home screen

**Files:**
- Modify: `web/public/css/app.css` (tokens from `ui/Theme.kt`, `ui/Components.kt`: colors, radii, typography, cards)
- Create: `web/public/js/tabs.js` (port of `ui/BottomTabs.kt`, `ui/Tabs.kt`: home, Plus menu), `web/public/js/mails.js` (Mails tab: card with the button `Ouvrir la messagerie`)
- Modify: `web/public/js/app.js` (tabs `accueil, notes, edt, mails, plus`), `web/public/index.html`
- Test: `web/test/e2e.test.mjs`, `web/test/ui/layout.mjs` (Playwright, iPhone SE and iPhone 15 emulation)

**Interfaces:**
- Produces: `registerTab({id, label, icon, screen})`, `registerPlusEntry({id, label, icon, open})`, used by Tasks 9, 12, 13 and 14.

- [ ] **Step 1:** Tests: the bar shows exactly `Accueil, Notes, EDT, Mails, Plus` for every theme; Plus lists `Absences, Iris, Nouveautés, Paramètres`; Iris and the Mails button are `<a target="_blank" rel="noopener">` to the two URLs of Global Constraints; `document.documentElement.scrollWidth <= innerWidth` on every tab at 375 px; with the auth Worker answering 401, the login screen shows a message; with the network cut after a first load, the cached relevé shows with the `vocab.offline` banner.
- [ ] **Step 2:** Run, FAIL; implement; run, PASS. Take one screenshot per tab for the final review (`web/test/ui/shots/`, gitignored).
- [ ] **Step 3:** Commit.

### Task 8: Decoration framework and common decorations

**Files:**
- Create: `web/public/js/deco/index.js`, `web/public/js/deco/common.js` (port of `ui/Decorations.kt`: the effects used by the 10 themes), `web/public/js/deco/kawaii.js` (port of `ui/Kawaii.kt`, mascot from `res/drawable/kawaii_mascot.xml` as inline SVG)
- Test: `web/test/unit/deco.test.mjs`

**Interfaces:**
- Produces: `mountDeco(themeId, container) -> () => void` (unmount). Each theme module exports `mount(container) -> () => void`, plus optional `cardClass`, `headerBackdrop(el)`, `moyenneStyle`, used by Tasks 9 to 11.

- [ ] **Step 1:** Test (fake DOM objects): `mountDeco` returns a function; animation loop does not start when `matchMedia('(prefers-reduced-motion: reduce)').matches`; it pauses on `visibilitychange` to hidden and resumes on visible.
- [ ] **Step 2:** Run, FAIL; implement with one `<canvas>` behind the content and `requestAnimationFrame`; run, PASS.
- [ ] **Step 3:** Commit.

### Task 9: Legendary decorations, part 1

**Files:** Create `web/public/js/deco/aquarium.js` (from `ui/LegendAquarium.kt`), `web/public/js/deco/cosmos.js` (from `ui/LegendCosmos.kt`).

- [ ] **Step 1:** For each: background decor, card style, header backdrop and average style, as `ui/Legendary.kt` dispatches them. Check with a Playwright screenshot per theme at 390 px (home and notes), compared side by side with the Compose code's shapes and colors.
- [ ] **Step 2:** `deco.test.mjs`: each module's `mount` returns a function and draws at least one frame on a 390×844 canvas without throwing.
- [ ] **Step 3:** Commit.

### Task 10: Legendary decorations, part 2

**Files:** Create `web/public/js/deco/divin.js` (`ui/LegendDivine.kt`), `web/public/js/deco/noiror.js` (`ui/LegendNoirOr.kt`). Same steps as Task 9.

### Task 11: Legendary decorations, part 3

**Files:** Create `web/public/js/deco/arcenciel.js` (`ui/LegendRainbow.kt`), `web/public/js/deco/neant.js` (`ui/LegendVoid.kt`). Same steps as Task 9.

### Task 12: EDT and Crous through the Worker

**Files:**
- Modify: `web/src/worker.js` (routes `GET /api/edt/*` and `GET /api/crous`)
- Create: `web/src/upstream.js` (`edtFetch(path, params)`, `crousMenu()`), port of `edt/FlopClient.kt` paths and `edt/Crous.kt` parsing
- Test: `web/test/unit/upstream.test.mjs`, fake flopEDT and Crous in `web/test/fake-upstream.mjs`

**Interfaces:**
- Produces: `GET /api/edt/<path>?…` relays only the paths listed in `FlopClient.kt` (`fetch/scheduledcourses/`, `fetch/constraints/`, `groups/structural/tree/`, `groups/transversal/`, `user/tutor/`, `rooms/all/`, `fetch_all_modules_with_desc`, `ics/<dept>/`, `/`), cached 10 min in the Cache API; `GET /api/crous -> [{date, meals:[{name, items:[string]}]}]`, cached 1 h.

- [ ] **Step 1:** Tests: an allowed path is relayed; `/api/edt/admin/` and a path containing `..` or another host are refused with 404; the Crous fixture page parses to the same days and dishes as `edt/Crous.kt` would; session cookie required (401 without it).
- [ ] **Step 2:** Run, FAIL; implement; run, PASS.
- [ ] **Step 3:** Commit.

### Task 13: EDT screens

**Files:**
- Create: `web/public/js/edt/logic.js` (port of `edt/Week.kt`, `edt/Groups.kt`, `edt/Courses.kt`, `edt/EdtLogic.kt`, `edt/Colors.kt`, `edt/Directory.kt`), `web/public/js/edt/screens.js` (port of `ui/edt/Timetable.kt`, `Search.kt`, `GroupPicker.kt`, `CourseSheet.kt`, `MenuCard.kt`, `EdtSettings.kt`, `Lister.kt`, `EdtScreens.kt`, `EdtStyle.kt`)
- Test: `web/test/unit/edt.test.mjs`, e2e scenario

**Interfaces:**
- Consumes: Task 12 routes, `registerTab` from Task 7.
- Produces: the `edt` tab.

- [ ] **Step 1:** Unit tests ported from the Kotlin EDT tests if any (`app/src/test/.../edt/`), else: ISO week of 2026-12-08 is 2026-W50; a course from the flopEDT fixture lands on the right day and hour; group filtering keeps the parent groups' courses.
- [ ] **Step 2:** e2e: pick a group, see the week, swipe or tap to the next week, open a course sheet, see the Crous menu card.
- [ ] **Step 3:** Run, FAIL; implement; run, PASS; commit.

### Task 14: Notifications like Android, and News

**Files:**
- Create: `web/migrations/0005_push_prefs.sql` (`ALTER TABLE push_subs ADD freq_min INTEGER NOT NULL DEFAULT 30; … quiet INTEGER NOT NULL DEFAULT 0; quiet_start INTEGER NOT NULL DEFAULT 22; quiet_end INTEGER NOT NULL DEFAULT 7; tz_offset INTEGER NOT NULL DEFAULT 60; theme TEXT NOT NULL DEFAULT 'auto'`)
- Modify: `web/src/worker.js` (`cron`: due when `now - last_notes_check >= freq_min` minutes; during quiet hours hold and send at `quiet_end`; title and text from the theme's `notifTitle`/`notifText`; route `POST /api/push/prefs`), `web/wrangler.toml` (`crons = ["*/5 * * * *"]`)
- Modify: `web/public/js/notify.js` (settings as in `ui/SettingsScreen.kt`: `Nouvelles notes`, `Vérifier toutes les` 15 min / 30 min / 1 h, `Heures calmes` with hours, `Vérifier maintenant`; the iPhone hint to add the site to the home screen when push is unavailable)
- Create: `web/public/js/news.js` (Nouveautés: feed of new grades, empty text = theme's `emptyNews`)
- Test: `web/test/notify.test.mjs`

**Interfaces:**
- Consumes: `THEMES` vocab from Task 6 (the web Worker imports the generated data).

- [ ] **Step 1:** Tests: with `freq_min = 15`, a subscription checked 14 min ago is not due and one checked 16 min ago is; a new grade at 23:00 with quiet hours 22–7 is delivered at 7:00 and not before; the kawaii subscriber gets `Kyaaa~ nouvelle nowote en R1.01 ✨`; prefs outside 15/30/60 or hours outside 0–23 are refused with 400.
- [ ] **Step 2:** Run, FAIL; implement; run, PASS; commit.

### Task 15: Lock, logo, settings and wrap-up

**Files:**
- Create: `web/public/js/lock.js` (Face ID lock via WebAuthn platform authenticator, off by default, delay options from `ui/SettingsScreen.kt`; credential id stored locally, assertion with `userVerification: "required"`)
- Create: `web/scripts/icons.mjs` (renders the calendar of `res/drawable/ic_launcher_foreground.xml` on the Synthwave gradient `#14002B → #00E5FF`, 315°, to `icons/apple-touch-icon.png` 180, `icon-192.png`, `icon-512.png`, `icon-maskable-512.png` with Playwright)
- Modify: `web/public/manifest.webmanifest` (`name` and `short_name`: `Blagnion`), `docs/web/SECURITE.md` (EDT/Crous relay, push prefs, lock), `README.md` (web section: how to install on iPhone)
- Test: `web/test/ui/lock.mjs` (Playwright CDP `WebAuthn.addVirtualAuthenticator`), `web/test/ui/layout.mjs` rerun on all tabs and all 10 themes

- [ ] **Step 1:** Lock tests: enabling registers a credential; reopening after the delay shows the lock; a successful assertion unlocks; a failed one keeps it locked.
- [ ] **Step 2:** Run, FAIL; implement; run, PASS.
- [ ] **Step 3:** Generate icons; check the PNG sizes; full `npm test` and the layout run (10 themes × 5 tabs at 375 px, no horizontal scroll).
- [ ] **Step 4:** Commit, push, wait for CI: APK built, `auth`, `web` jobs deployed (or skipped with the reason shown). Report the site URL from the `web` job log, and tell the user they can delete the `scodocprime-paris` Worker (not its D1 database).
