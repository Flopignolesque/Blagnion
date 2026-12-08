// Onglet emploi du temps, portage de ui/edt (Timetable, GroupPicker, CourseSheet, MenuCard, Search, Lister,
// EdtSettings). Les données de flopEDT et le menu du Crous passent par le Worker web (/api/edt/…, /api/crous) :
// le navigateur ne peut pas les lire directement. Données publiques, aucune donnée personnelle.
import { el } from "../dom.js";
import { actions, registry, rerender, state } from "../state.js";
import { registerTab } from "../tabs.js";
import * as vault from "../vault.js";
import * as L from "./logic.js";

// ---------------------------------------------------------------------------
// Client flopEDT (FlopClient.kt) : cache mémoire 5 min, copie hors ligne des semaines et des groupes
// ---------------------------------------------------------------------------

const TTL = 5 * 60_000;
const MAX_COPIES = 12;
const PERSISTED = ["api/fetch/scheduledcourses/", "api/fetch/constraints/", "api/groups/structural/tree/", "api/groups/transversal/"];
const mem = new Map(); // chemin -> { at, value }
const stale = new Map(); // chemin -> date de la copie hors ligne utilisée
let copies = null; // chemin -> { at, body }
let gen = 0; // change à chaque « tout effacer » : une réponse arrivée après n'écrit plus rien

class FlopError extends Error {
  constructor(network) {
    super(network ? "flopEDT injoignable" : "Réponse inattendue de flopEDT");
    this.network = network;
  }
}

const api = (path, params) => "api/" + path + "?" + new URLSearchParams(params).toString();
const coursesPath = (d, w) => api("fetch/scheduledcourses/", { dept: d, week: w.week, year: w.year, work_copy: 0 });

async function loadCopies() {
  if (!copies) copies = (await vault.loadPref("edt-copies").catch(() => null)) || {};
  return copies;
}
async function saveCopy(path, body, g) {
  if (g !== gen) return;
  const c = await loadCopies();
  if (g !== gen) return;
  c[path] = { at: Date.now(), body };
  const keys = Object.keys(c).sort((a, b) => c[b].at - c[a].at);
  for (const k of keys.slice(MAX_COPIES)) delete c[k];
  await vault.savePref("edt-copies", c).catch(() => {});
}

async function fetchText(path) {
  let r;
  try {
    r = await fetch("/api/edt/" + path, { credentials: "same-origin", cache: "no-store" });
  } catch {
    throw new FlopError(true);
  }
  if (!r.ok) throw new FlopError(r.status === 502 || r.status === 0);
  return r.text();
}

async function cached(path, parse) {
  const g = gen;
  const hit = mem.get(path);
  if (hit && Date.now() - hit.at < TTL && !stale.has(path)) return hit.value;
  const persisted = PERSISTED.some((p) => path.startsWith(p));
  let body;
  try {
    body = await fetchText(path);
    stale.delete(path);
  } catch (e) {
    const copy = e.network && persisted ? (await loadCopies())[path] : null;
    if (!copy) throw e;
    stale.set(path, copy.at);
    body = copy.body;
  }
  let value;
  try {
    value = parse(body);
  } catch {
    throw new FlopError(false);
  }
  mem.set(path, { at: Date.now(), value });
  if (g !== gen) throw new FlopError(false);
  if (persisted && !stale.has(path)) saveCopy(path, body, g);
  return value;
}

export const client = {
  offlineSince: (path) => stale.get(path) ?? null,
  constraints: (d) => cached(api("fetch/constraints/", { dept: d }), L.parseConstraints),
  async courses(d, w) {
    const durations = await this.constraints(d).catch(() => ({}));
    return cached(coursesPath(d, w), (s) => L.normalizeCourses(s, d, w, durations));
  },
  async groupIndex(d) {
    const tree = await cached(api("groups/structural/tree/", { dept: d }), (s) => (JSON.parse(s), s));
    const trans = await cached(api("groups/transversal/", { dept: d }), (s) => (JSON.parse(s), s)).catch(() => null);
    return L.buildGroupIndex(tree, trans);
  },
  tutors: (d) => cached(api("user/tutor/", { dept: d }), L.parseTutors),
  modules: (d) => cached(`edt/${d}/fetch_all_modules_with_desc`, L.parseModules),
  rooms: (d) => cached(api("rooms/all/", { dept: d }), L.parseRooms),
  async departments() {
    try {
      const list = await cached("", L.parseDepartments);
      return list.length ? list : L.FALLBACK_DEPARTMENTS;
    } catch {
      return L.FALLBACK_DEPARTMENTS;
    }
  },
  icsLinks: (d) => cached(`ics/${d}/`, L.parseIcsLinks),
  /** Menu du Resto U' ; vide en cas de souci (la carte est un bonus). */
  async crousMenu() {
    const hit = mem.get("crous");
    if (hit && Date.now() - hit.at < TTL) return hit.value;
    try {
      const r = await fetch("/api/crous", { credentials: "same-origin", cache: "no-store" });
      const value = r.ok ? await r.json() : [];
      mem.set("crous", { at: Date.now(), value: Array.isArray(value) ? value : [] });
      return mem.get("crous").value;
    } catch {
      return [];
    }
  },
};

// ---------------------------------------------------------------------------
// Réglages (Prefs.kt) : gardés dans le coffre chiffré de l'appareil, effacés avec tout le reste
// ---------------------------------------------------------------------------

export const prefs = { dept: null, group: null, compact: false, showMenu: true };
let prefsReady = null;
const loadPrefs = () =>
  (prefsReady ||= vault
    .loadPref("edt")
    .then((p) => p && Object.assign(prefs, p))
    .catch(() => {}));
const savePrefs = () => vault.savePref("edt", { ...prefs }).catch(() => {});

// ---------------------------------------------------------------------------
// Petits morceaux d'interface
// ---------------------------------------------------------------------------

const isDark = () => document.documentElement.classList.contains("mode-dark");
const PAL = {
  muted: (d) => (d ? "#9AA4B1" : "#5F6977"),
  exam: (d) => (d ? { bg: "#7A1F1A", fg: "#FDE8E6", accent: "#FF8A80" } : { bg: "#F4C7C3", fg: "#3B0D0A", accent: "#B42318" }),
};
const SHORT = { m: "Lun", tu: "Mar", w: "Mer", th: "Jeu", f: "Ven", sa: "Sam", su: "Dim" };
const SHORT_LOWER = { m: "lun.", tu: "mar.", w: "mer.", th: "jeu.", f: "ven.", sa: "sam.", su: "dim." };
const tkey = (t) => `${t.kind}:${t.id}`;
const btn = (cls, text, onClick, extra = {}) => el("button", { class: cls, type: "button", text, on: { click: onClick }, ...extra });
const link = (text, onClick) => el("button", { class: "edt-link", type: "button", text, on: { click: onClick } });

function skeletons() {
  return el("div", { class: "edt-skel", "aria-busy": "true", "aria-label": "Chargement" }, [0, 1, 2].map(() => el("div", { class: "edt-skel-row" })));
}
function stateBox(...children) {
  return el("div", { class: "edt-state" }, ...children);
}
function errorState(onRetry) {
  return stateBox(el("strong", { text: "Impossible de joindre flopEDT" }), el("p", { class: "meta", text: "Vérifie ta connexion, puis réessaie." }), btn("btn small", "Réessayer", onRetry));
}

/** Glissement horizontal (60 px) : -1 vers la droite (précédent), +1 vers la gauche (suivant). */
function swipe(node, onSwipe) {
  let x0 = null;
  let y0 = 0;
  node.addEventListener("pointerdown", (e) => {
    x0 = e.clientX;
    y0 = e.clientY;
  });
  node.addEventListener("pointerup", (e) => {
    if (x0 == null) return;
    const dx = e.clientX - x0;
    const dy = e.clientY - y0;
    x0 = null;
    if (Math.abs(dx) > 60 && Math.abs(dx) > Math.abs(dy)) onSwipe(dx < 0 ? 1 : -1);
  });
  node.addEventListener("pointercancel", () => (x0 = null));
  return node;
}

function courseCard(c, { showGroups, state: st, compact = false, showTime = false, onOpen, vars = null }) {
  const dark = isDark();
  const col = L.isExam(c) ? PAL.exam(dark) : L.moduleColor(c.moduleAbbrev, dark);
  const cls = ["edt-course", compact ? "compact" : "", st ? "is-" + st : ""].filter(Boolean).join(" ");
  const room = c.room || "Distanciel";
  const label = `${c.moduleAbbrev} ${c.moduleName}, ${L.formatTime(c.start)}–${L.formatTime(c.end)}, ${room}`;
  const body = compact
    ? [el("span", { class: "c-abbr", text: c.moduleAbbrev }), el("span", { class: "c-room", text: room })]
    : [
        el("span", { class: "c-head" }, el("span", { class: "c-abbr", text: c.moduleAbbrev }), " ", el("span", { class: "c-name", text: c.moduleName })),
        el(
          "span",
          { class: "c-meta" },
          [
            showTime ? `${L.formatTime(c.start)}–${L.formatTime(c.end)}` : null,
            L.courseTypeLabel(c.type),
            room,
            c.tutors.join(", ") || "—",
            showGroups ? c.groups.map((g) => g.name).join(", ") : null,
          ]
            .filter((x) => x != null)
            .map((m) => el("span", { text: m })),
        ),
      ];
  return el(
    "button",
    { class: cls, type: "button", "aria-label": label, vars: { "--c-bg": col.bg, "--c-fg": col.fg, "--c-acc": col.accent, ...(vars || {}) }, on: { click: () => onOpen(c) } },
    ...body,
  );
}

const MAIN = /traditionnel|plat/i;
/** Menu du Resto U' (plats principaux ; entrées et desserts dépliables). */
function menuCard(day, ui) {
  const open = ui.menuOpen === day.date;
  return el(
    "section",
    { class: "edt-menu", "aria-label": "Menu du Resto U'" },
    day.meals.map((meal) => {
      const main = meal.sections.filter((s) => MAIN.test(s.title));
      const all = open || !main.length;
      const shown = all ? meal.sections : main;
      const hasMore = main.length > 0 && main.length < meal.sections.length;
      return el(
        "div",
        { class: "edt-meal" },
        el("p", { class: "edt-meal-head" }, el("strong", { text: "🍽 Resto U' Blagnac" }), " ", el("span", { class: "meta", text: meal.title })),
        shown.map((s) => el("div", {}, all ? el("p", { class: "edt-meal-sec", text: s.title }) : null, el("ul", { class: "edt-meal-items" }, s.items.map((i) => el("li", { text: i }))))),
        open && meal.subjectToChange ? el("p", { class: "meta", text: "Sous réserve de changement." }) : null,
        hasMore
          ? btn("btn ghost", open ? "Masquer entrées et desserts" : "Voir entrées et desserts", () => {
              ui.menuOpen = open ? null : day.date;
              rerender();
            })
          : null,
      );
    }),
  );
}

/** Fiche d'un cours ; prof, salle, groupe et module ouvrent leur emploi du temps. */
function courseSheet(c, tutors, { onClose, onTimetable, onLister }) {
  const rooms = c.room ? c.room.split("+") : [];
  const line = (label, ...content) => el("div", { class: "sheet-line" }, el("span", { class: "sheet-label", text: label }), el("span", { class: "sheet-val" }, ...content));
  const sheet = el(
    "div",
    { class: "edt-sheet-wrap", on: { click: (e) => e.target === e.currentTarget && onClose() } },
    el(
      "div",
      { class: "edt-sheet", role: "dialog", "aria-label": c.moduleName || c.moduleAbbrev },
      el("div", { class: "sheet-grip", "aria-hidden": "true" }),
      el("p", { class: "meta", text: `${L.courseTypeLabel(c.type)} · ${c.moduleAbbrev}` }),
      el("h2", { class: "sheet-title", text: c.moduleName || c.moduleAbbrev }),
      el("p", { class: "meta", text: `${L.formatLongDay(c.date)}, ${L.formatTime(c.start)}–${L.formatTime(c.end)}` }),
      line("Prof", ...(c.tutors.length ? c.tutors.map((t) => link(L.tutorName(tutors.get(t), t), () => onTimetable({ kind: "tutor", id: t }))) : ["—"])),
      line("Salle", ...(rooms.length ? rooms.map((r) => link(r, () => onTimetable({ kind: "room", id: r }))) : ["Distanciel"])),
      line("Groupes", ...c.groups.map((g) => link(g.name, () => onTimetable({ kind: "group", id: g.key })))),
      line(
        "Module",
        ...(c.moduleAbbrev
          ? [link(c.moduleAbbrev, () => onTimetable({ kind: "module", id: c.moduleAbbrev })), link("Prochains cours", () => onLister({ kind: "module", id: c.moduleAbbrev }))]
          : ["—"]),
      ),
      line("Type", c.type || "—"),
      btn("btn ghost sheet-close", "Fermer", onClose),
    ),
  );
  return sheet;
}

// ---------------------------------------------------------------------------
// Un emploi du temps affiché (EdtViewModel.kt)
// ---------------------------------------------------------------------------

class Timetable {
  constructor() {
    this.dept = null;
    this.target = null;
    this.meta = { status: "loading", index: null, tutors: new Map() };
    this.week = L.displayWeekFor(L.localDate(new Date()));
    this.day = "m";
    this.data = { status: "loading", courses: [], offlineSince: null };
    this.menu = [];
    this.dir = 0;
    this.anim = false;
    this.open = null;
    this.ui = { menuOpen: null };
    this.pendingDay = null;
    this.seq = 0;
    this.loadedAt = 0;
  }

  get courses() {
    const t = this.target;
    if (!t || this.data.status !== "ready") return [];
    if (t.kind === "group") return this.meta.index ? L.filterCourses(this.data.courses, { kind: "group", key: t.id, index: this.meta.index }) : [];
    return L.filterCourses(this.data.courses, t);
  }
  get days() {
    return L.weekDays(this.courses);
  }

  bind(dept, target, week) {
    if (this.dept === dept && this.target && tkey(this.target) === tkey(target)) return;
    const deptChanged = this.dept !== dept;
    this.dept = dept;
    this.target = target;
    if (deptChanged || this.meta.status === "error") this.loadMeta();
    this.goWeek(week || L.displayWeekFor(L.localDate(new Date())));
    this.loadMenu();
  }

  loadMeta() {
    const d = this.dept;
    this.meta = { status: "loading", index: null, tutors: new Map() };
    (async () => {
      try {
        const index = await client.groupIndex(d);
        const tutors = await client.tutors(d).catch(() => []);
        if (d === this.dept) this.meta = { status: "ready", index, tutors: new Map(tutors.map((t) => [t.username, t])) };
      } catch {
        if (d === this.dept) this.meta = { status: "error", index: null, tutors: new Map() };
      }
      rerender();
    })();
  }

  loadMenu() {
    if (!prefs.showMenu) {
      this.menu = [];
      return;
    }
    client.crousMenu().then((m) => {
      this.menu = m;
      rerender();
    });
  }

  goWeek(w, nextDay = null) {
    const a = L.dateOf(w, "m");
    const b = L.dateOf(this.week, "m");
    this.dir = a < b ? -1 : a > b ? 1 : 0;
    this.anim = true;
    this.week = w;
    this.pendingDay = nextDay;
    this.load(w, false);
  }

  selectDay(d) {
    this.dir = this.days.indexOf(d) >= this.days.indexOf(this.day) ? 1 : -1;
    this.anim = true;
    this.day = d;
    rerender();
  }

  /** Glissement d'un jour ; au bord de la semaine, on passe à la semaine voisine. */
  swipeDay(step) {
    const days = this.days;
    const i = days.indexOf(this.day) + step;
    if (i >= 0 && i < days.length) {
      this.dir = step;
      this.anim = true;
      this.day = days[i];
      rerender();
    } else this.goWeek(L.addWeeks(this.week, step), step > 0 ? "m" : "f");
  }

  load(w, silent) {
    const d = this.dept;
    const seq = ++this.seq;
    if (!silent) this.data = { status: "loading", courses: [], offlineSince: null };
    rerender();
    (async () => {
      try {
        const list = await client.courses(d, w);
        if (seq !== this.seq) return;
        this.data = { status: "ready", courses: list, offlineSince: client.offlineSince(coursesPath(d, w)) };
        this.loadedAt = Date.now();
        if (!silent) {
          const next = this.pendingDay;
          this.pendingDay = null;
          const days = this.days;
          this.day = next && days.includes(next) ? next : L.defaultDay(w, days, L.localDate(new Date()));
        }
      } catch {
        if (seq !== this.seq) return;
        if (!silent || this.data.status !== "ready") this.data = { status: "error", courses: [], offlineSince: null };
      }
      rerender();
    })();
  }

  retry() {
    if (this.meta.status === "error") this.loadMeta();
    this.load(this.week, false);
  }

  /** Au retour sur l'onglet : recharge en douce si les données ont plus de 5 min. */
  refreshIfOld() {
    if (!this.dept) return;
    if (this.meta.status === "error") this.loadMeta();
    if (this.data.status === "error") this.load(this.week, false);
    else if (this.data.status === "ready" && Date.now() - this.loadedAt > TTL) this.load(this.week, true);
    if (!this.menu.length && prefs.showMenu) this.loadMenu();
  }
}

/** Écran d'un emploi du temps (barre du haut + jour ou semaine + fiche cours). */
function timetableView(tt, { onChangeTarget, onOpenTimetable, onOpenLister }) {
  const target = tt.target;
  const now = new Date();
  const today = L.localDate(now);
  const compact = prefs.compact;
  const menu = prefs.showMenu ? tt.menu : [];
  const isGroup = target.kind === "group";
  const loading = tt.data.status === "loading" || (isGroup && tt.meta.status === "loading");
  const error = tt.data.status === "error" || (isGroup && tt.meta.status === "error");
  const courses = tt.courses;
  const days = tt.days;
  const current = L.displayWeekFor(today);
  const title = L.targetTitle(target, tt.meta.index, tt.meta.tutors, tt.data.courses);
  const isCurrent = L.sameWeek(tt.week, current);

  const head = el(
    "header",
    { class: "edt-top" },
    el(
      "div",
      { class: "edt-title-row" },
      onChangeTarget
        ? el("button", { class: "edt-title", type: "button", "aria-label": `${title} — changer de groupe`, on: { click: onChangeTarget } }, el("span", { class: "ellipsis", text: title }), el("span", { class: "caret", "aria-hidden": "true", text: "▾" }))
        : el("h1", { class: "edt-title", text: title }),
      isCurrent ? null : btn("btn ghost edt-today", "Aujourd'hui", () => tt.goWeek(current)),
      el("button", { class: "icon-btn edt-search-btn", type: "button", "aria-label": "Chercher un prof, un module ou une salle", text: "⌕", on: { click: () => actions.go({ type: "edtSearch" }) } }),
    ),
    el(
      "div",
      { class: "edt-week-row" },
      el("button", { class: "icon-btn", type: "button", "aria-label": "Semaine précédente", "data-k": "prev", text: "‹", on: { click: () => tt.goWeek(L.addWeeks(tt.week, -1)) } }),
      el("span", { class: "edt-week-label", "aria-live": "polite", text: L.formatWeekLabel(tt.week) }),
      el("button", { class: "icon-btn", type: "button", "aria-label": "Semaine suivante", "data-k": "next", text: "›", on: { click: () => tt.goWeek(L.addWeeks(tt.week, 1)) } }),
    ),
  );

  const extras = [];
  if (!isGroup) extras.push(btn("btn small ghost edt-lister-btn", "Lister les prochains cours", () => onOpenLister(target)));
  if (tt.data.offlineSince) extras.push(el("p", { class: "meta edt-offline", text: `Hors ligne — données du ${L.formatStamp(tt.data.offlineSince)}` }));

  let strip = null;
  if (!compact && !error && !loading) {
    const busy = new Set(courses.map((c) => c.day));
    strip = swipe(
      el(
        "div",
        { class: "edt-days", role: "tablist", "aria-label": "Jours" },
        days.map((d) => {
          const date = L.dateOf(tt.week, d);
          const sel = d === tt.day;
          return el(
            "button",
            { class: "edt-day" + (date === today ? " is-today" : ""), type: "button", role: "tab", "data-k": d, "aria-selected": sel ? "true" : "false", on: { click: () => tt.selectDay(d) } },
            el("span", { class: "d-name", text: SHORT[d] }),
            el("span", { class: "d-num", text: String(Number(date.slice(8))) }),
            el("span", { class: "d-dot" + (busy.has(d) ? " on" : ""), "aria-hidden": "true" }),
          );
        }),
      ),
      (s) => tt.goWeek(L.addWeeks(tt.week, s)),
    );
  }

  let content;
  if (error) content = errorState(() => tt.retry());
  else if (loading) content = skeletons();
  else if (!courses.length) content = stateBox(el("strong", { text: "Pas de cours cette semaine" }), btn("btn small ghost", "Voir la semaine suivante", () => tt.goWeek(L.addWeeks(tt.week, 1))));
  else if (compact) {
    const m = L.menuFor(menu, today);
    content = el("div", {}, weekGrid(tt.week, days, courses, now, (c) => openSheet(tt, c)), m && L.sameWeek(L.isoWeekOf(today), tt.week) ? menuCard(m, tt.ui) : null);
  } else {
    const date = L.dateOf(tt.week, tt.day);
    content = dayView(date, courses.filter((c) => c.day === tt.day), !isGroup, now, (c) => openSheet(tt, c), L.menuFor(menu, date), tt.ui);
  }
  const anim = tt.anim && tt.dir ? (tt.dir > 0 ? " slide-next" : " slide-prev") : tt.anim ? " fade-in" : "";
  tt.anim = false;
  const body = swipe(el("div", { class: "edt-body" + anim }, content), (d) => {
    if (compact || !courses.length) tt.goWeek(L.addWeeks(tt.week, d));
    else tt.swipeDay(d);
  });

  const sheet = tt.open
    ? courseSheet(tt.open, tt.meta.tutors, {
        onClose: () => {
          tt.open = null;
          rerender();
        },
        onTimetable: (t) => {
          const w = tt.open.week;
          tt.open = null;
          onOpenTimetable(t, w);
        },
        onLister: (t) => {
          tt.open = null;
          onOpenLister(t);
        },
      })
    : null;
  return [head, ...extras, strip, body, sheet];
}

function openSheet(tt, c) {
  tt.open = c;
  rerender();
}

function dayView(date, courses, showGroups, now, onOpen, menu, ui) {
  const sorted = L.sortDay(courses);
  const gaps = L.gapsBefore(sorted);
  return el(
    "div",
    { class: "edt-dayview" },
    el("h2", { class: "edt-day-title", text: L.formatLongDay(date) }),
    sorted.length ? null : stateBox(el("strong", { text: "Pas de cours ce jour" }), el("p", { class: "meta", text: "Glisse ou touche un autre jour." })),
    sorted.flatMap((c, i) => [
      gaps[i] > 0 ? el("p", { class: "edt-gap", text: `Pause ${L.formatGap(gaps[i])}` }) : null,
      el(
        "div",
        { class: "edt-slot" },
        el("div", { class: "edt-time" }, el("strong", { text: L.formatTime(c.start) }), el("span", { text: L.formatTime(c.end) })),
        courseCard(c, { showGroups, state: L.courseState(c, now), onOpen }),
      ),
    ]),
    menu ? menuCard(menu, ui) : null,
  );
}

function weekGrid(week, days, courses, now, onOpen) {
  const first = Math.min(480, ...courses.map((c) => c.start));
  const last = Math.max(1080, ...courses.map((c) => c.end));
  const from = Math.floor(first / 60) * 60;
  const to = Math.ceil(last / 60) * 60;
  const PPM = 0.75;
  const px = (m) => `${(m - from) * PPM}px`;
  const today = L.localDate(now);
  const nowMin = now.getHours() * 60 + now.getMinutes();
  const hours = [];
  for (let m = from; m <= to; m += 60) hours.push(el("span", { class: "g-hour", text: `${m / 60}h`, vars: { "--y": px(m) } }));
  return el(
    "div",
    { class: "edt-grid", vars: { "--days": days.length, "--h": `${(to - from) * PPM}px` } },
    el(
      "div",
      { class: "g-head" },
      el("span", {}),
      days.map((d) => {
        const date = L.dateOf(week, d);
        return el("span", { class: "g-dayname" + (date === today ? " is-today" : ""), text: `${SHORT_LOWER[d]} ${Number(date.slice(8))}` });
      }),
    ),
    el(
      "div",
      { class: "g-body" },
      el("div", { class: "g-hours" }, hours),
      days.map((d) => {
        const date = L.dateOf(week, d);
        const placed = L.layoutDay(courses.filter((c) => c.day === d));
        return el(
          "div",
          { class: "g-col" + (date === today ? " is-today" : "") },
          placed.map((p) =>
            courseCard(p.course, {
              showGroups: false,
              state: L.courseState(p.course, now),
              compact: true,
              onOpen,
              vars: { "--top": px(p.course.start), "--len": `${(p.course.end - p.course.start) * PPM}px`, "--col": p.col, "--cols": p.cols },
            }),
          ),
          date === today && nowMin >= from && nowMin <= to ? el("span", { class: "g-now", vars: { "--top": px(nowMin) } }) : null,
        );
      }),
    ),
  );
}

// ---------------------------------------------------------------------------
// Choix du groupe (GroupPicker.kt)
// ---------------------------------------------------------------------------

function newPicker(initialDept) {
  const p = { depts: null, dept: initialDept, index: null, failed: false, promo: null, path: [], seq: 0 };
  client.departments().then((d) => {
    p.depts = d;
    rerender();
  });
  if (p.dept) loadPickerIndex(p);
  return p;
}
function loadPickerIndex(p) {
  const seq = ++p.seq;
  p.index = null;
  p.failed = false;
  client
    .groupIndex(p.dept)
    .then((i) => seq === p.seq && (p.index = i))
    .catch(() => seq === p.seq && (p.failed = true))
    .finally(rerender);
}

function pickerView(p, { onPick, onCancel }) {
  const level = (t) => el("h2", { class: "edt-level", text: t });
  const back = () => {
    if (p.path.length) p.path = p.path.slice(0, -1);
    else if (p.promo != null) p.promo = null;
    else if (p.dept != null) p.dept = null;
    else if (onCancel) return onCancel();
    rerender();
  };
  const out = [el("h1", { class: "page-title", text: "Ton emploi du temps" }), el("p", { class: "lede", text: "Choisis ton groupe une fois, il est retenu pour la prochaine visite." })];
  if (p.dept == null) {
    out.push(el("div", { class: "edt-level-row" }, onCancel ? btn("back", "‹ Retour", onCancel) : null, level("Ton département")));
    if (!p.depts) out.push(skeletons());
    else
      out.push(
        el(
          "div",
          { class: "btn-col" },
          p.depts.map((d) =>
            el(
              "button",
              { class: "edt-choice", type: "button", "data-k": d.code, on: { click: () => ((p.dept = d.code), (p.promo = null), (p.path = []), loadPickerIndex(p), rerender()) } },
              el("span", { text: d.name }),
              el("span", { class: "meta", text: d.code }),
            ),
          ),
        ),
      );
    return out;
  }
  const deptName = (p.depts || []).find((d) => d.code === p.dept)?.name || p.dept;
  out.push(el("div", { class: "edt-level-row" }, btn("back", "‹ Retour", back), el("strong", { text: deptName })));
  if (p.failed) {
    out.push(stateBox(el("strong", { text: "Impossible de charger les groupes" }), btn("btn small", "Réessayer", () => loadPickerIndex(p))));
    return out;
  }
  const idx = p.index;
  if (!idx) {
    out.push(skeletons());
    return out;
  }
  if (p.promo == null) {
    out.push(level("Ton année"));
    out.push(
      el(
        "div",
        { class: "btn-col" },
        idx.promos.map((pr) => el("button", { class: "edt-choice", type: "button", "data-k": pr.promo, text: pr.label, on: { click: () => ((p.promo = pr.promo), (p.path = []), rerender()) } })),
      ),
    );
    return out;
  }
  const root = idx.promos.find((x) => x.promo === p.promo);
  if (!root) {
    p.promo = null;
    return pickerView(p, { onPick, onCancel });
  }
  out.push(level(root.label));
  // Un niveau de puces par profondeur, jusqu'au dernier groupe choisi
  let cur = idx.nodes.get(root.root);
  let depth = 0;
  while (cur && cur.children.length) {
    const parent = cur;
    const dpt = depth;
    out.push(level(dpt === 0 ? "Ton groupe" : `Dans ${parent.name}`));
    out.push(
      el(
        "div",
        { class: "edt-chips" },
        parent.children.map((k) => {
          const node = idx.nodes.get(k);
          return el("button", {
            class: "sim-chip",
            type: "button",
            "data-k": node.name,
            "aria-selected": p.path[dpt] === k ? "true" : "false",
            text: node.name,
            on: {
              click: () => {
                if (!node.children.length) onPick(p.dept, k);
                else {
                  p.path = [...p.path.slice(0, dpt), k];
                  rerender();
                }
              },
            },
          });
        }),
      ),
    );
    const next = p.path[depth];
    if (!next) break;
    cur = idx.nodes.get(next);
    depth++;
  }
  const selected = p.path.length ? idx.nodes.get(p.path[p.path.length - 1]) : null;
  out.push(selected ? btn("btn primary", `Tout le groupe ${selected.name}`, () => onPick(p.dept, selected.key)) : btn("btn primary", `Toute la promo ${root.label}`, () => onPick(p.dept, root.root)));
  return out;
}

// ---------------------------------------------------------------------------
// Onglet EDT (EdtScreens.kt) et vues empilées
// ---------------------------------------------------------------------------

const own = { tt: new Timetable(), picker: null, picking: null, seenAt: 0 };

function edtTab() {
  if (!own.prefsLoaded) {
    loadPrefs().then(() => {
      own.prefsLoaded = true;
      rerender();
    });
    return el("main", { class: "screen edt" }, skeletons());
  }
  const hasSaved = !!(prefs.dept && prefs.group);
  if (own.picking == null) own.picking = !hasSaved;
  // Groupe enregistré disparu de l'arbre flopEDT (nouvelle année…) : on redemande.
  const idx = own.tt.meta.index;
  if (!own.picking && idx && own.tt.target?.id === prefs.group && L.savedGroupOrNull(idx, prefs.group) == null) own.picking = true;

  if (own.picking) {
    own.picker ||= newPicker(prefs.dept);
    return el(
      "main",
      { class: "screen edt" },
      ...pickerView(own.picker, {
        onPick: (d, k) => {
          prefs.dept = d;
          prefs.group = k;
          savePrefs();
          own.picking = false;
          own.picker = null;
          own.tt.bind(d, { kind: "group", id: k }, null);
        },
        onCancel: hasSaved
          ? () => {
              own.picking = false;
              own.picker = null;
              rerender();
            }
          : null,
      }),
    );
  }
  if (!own.tt.target || own.tt.target.id !== prefs.group || own.tt.dept !== prefs.dept) own.tt.bind(prefs.dept, { kind: "group", id: prefs.group }, null);
  else if (Date.now() - own.seenAt > 60_000) own.tt.refreshIfOld();
  own.seenAt = Date.now();
  return el(
    "main",
    { class: "screen edt" },
    ...timetableView(own.tt, {
      onChangeTarget: () => {
        own.picking = true;
        own.picker = null;
        rerender();
      },
      onOpenTimetable: (t, w) => actions.go({ type: "edtTimetable", dept: own.tt.dept, target: t, week: w }),
      onOpenLister: (t) => actions.go({ type: "edtLister", dept: own.tt.dept, target: t }),
    }),
  );
}

function detailHead(title) {
  return el("header", { class: "detail-head" }, el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => actions.back() } }), title ? el("p", { class: "meta", text: title }) : null);
}

function timetableScreen(v) {
  v.tt ||= new Timetable();
  v.tt.bind(v.dept, v.target, v.week);
  return el(
    "main",
    { class: "screen edt" },
    detailHead("Emploi du temps"),
    ...timetableView(v.tt, {
      onChangeTarget: null,
      onOpenTimetable: (t, w) => actions.go({ type: "edtTimetable", dept: v.dept, target: t, week: w }),
      onOpenLister: (t) => actions.go({ type: "edtLister", dept: v.dept, target: t }),
    }),
  );
}

// ---------------------------------------------------------------------------
// Recherche (Search.kt)
// ---------------------------------------------------------------------------

const KINDS = [
  { k: "tutor", label: "Profs", placeholder: "Nom ou initiales du prof" },
  { k: "module", label: "Modules", placeholder: "Code ou nom du module" },
  { k: "room", label: "Salles", placeholder: "Nom de la salle" },
];
const fr = new Intl.Collator("fr");

async function loadItems(dept, kind) {
  if (kind === "tutor")
    return (await client.tutors(dept))
      .map((t) => {
        const name = `${t.firstName} ${t.lastName}`.trim();
        return { target: { kind, id: t.username }, title: name || t.username, sub: t.username, hay: L.foldSearch(`${name} ${t.username}`) };
      })
      .sort((a, b) => fr.compare(a.title, b.title));
  if (kind === "room") return (await client.rooms(dept)).map((r) => ({ target: { kind, id: r }, title: r, sub: "", hay: L.foldSearch(r) }));
  const seen = new Set();
  return (await client.modules(dept))
    .filter((m) => !seen.has(m.abbrev) && seen.add(m.abbrev))
    .map((m) => ({ target: { kind, id: m.abbrev }, title: `${m.abbrev} · ${m.name}`, sub: m.promo, hay: L.foldSearch(`${m.abbrev} ${m.name}`) }))
    .sort((a, b) => L.naturalCompare(a.title, b.title));
}

function searchScreen(v) {
  if (!v.s) {
    v.s = { depts: [], dept: prefs.dept || "RT", kind: "tutor", q: "", items: null, failed: false, seq: 0 };
    client.departments().then((d) => ((v.s.depts = d), rerender()));
    reloadSearch(v.s);
  }
  const s = v.s;
  const words = L.foldSearch(s.q).split(/\s+/).filter(Boolean);
  const results = (s.items || []).filter((i) => words.every((w) => i.hay.includes(w))).slice(0, 60);
  const kind = KINDS.find((k) => k.k === s.kind);
  const list = el(
    "ul",
    { class: "rows edt-results" },
    results.map((r) =>
      el(
        "li",
        {},
        el(
          "button",
          { class: "row row-btn", type: "button", on: { click: () => actions.go({ type: "edtTimetable", dept: s.dept, target: r.target, week: null }) } },
          el("span", { class: "row-title", text: r.title }),
          r.sub ? el("span", { class: "meta", text: r.sub }) : null,
        ),
      ),
    ),
  );
  const status = el("div", { class: "edt-search-status" });
  const paint = () => {
    status.replaceChildren(
      s.failed ? el("p", { text: "Impossible de charger la liste depuis flopEDT." }) : s.items == null ? skeletons() : null,
      s.items && !s.items.filter((i) => words.every((w) => i.hay.includes(w))).length ? el("p", { text: `Aucun résultat pour « ${s.q} ».` }) : null,
    );
  };
  paint();
  const input = el("input", {
    class: "search",
    type: "search",
    value: s.q,
    placeholder: kind.placeholder,
    "aria-label": kind.placeholder,
    autocomplete: "off",
    spellcheck: "false",
    on: {
      input: (e) => {
        s.q = e.target.value;
        // Pas de re-rendu complet pendant la frappe (le champ garderait mal le focus) : on refait la liste seule.
        const ws = L.foldSearch(s.q).split(/\s+/).filter(Boolean);
        const rs = (s.items || []).filter((i) => ws.every((w) => i.hay.includes(w))).slice(0, 60);
        list.replaceChildren(
          ...rs.map((r) =>
            el(
              "li",
              {},
              el(
                "button",
                { class: "row row-btn", type: "button", on: { click: () => actions.go({ type: "edtTimetable", dept: s.dept, target: r.target, week: null }) } },
                el("span", { class: "row-title", text: r.title }),
                r.sub ? el("span", { class: "meta", text: r.sub }) : null,
              ),
            ),
          ),
        );
        status.replaceChildren(s.items && !rs.length ? el("p", { text: `Aucun résultat pour « ${s.q} ».` }) : s.items == null && !s.failed ? skeletons() : "");
      },
    },
  });
  return el(
    "main",
    { class: "screen edt" },
    detailHead(null),
    el("h1", { class: "page-title", text: "Chercher" }),
    el("p", { class: "lede", text: "Un prof, un module ou une salle : vois sa semaine ou ses prochains cours." }),
    s.depts.length > 1
      ? el(
          "div",
          { class: "edt-chips" },
          s.depts.map((d) =>
            el("button", { class: "sim-chip", type: "button", "data-k": d.code, "aria-selected": d.code === s.dept ? "true" : "false", text: d.code, on: { click: () => ((s.dept = d.code), reloadSearch(s)) } }),
          ),
        )
      : null,
    el(
      "div",
      { class: "seg edt-kinds", role: "radiogroup", "aria-label": "Chercher parmi" },
      KINDS.map((k) => el("button", { class: "seg-btn", type: "button", role: "radio", "data-k": k.k, "aria-checked": k.k === s.kind ? "true" : "false", text: k.label, on: { click: () => ((s.kind = k.k), reloadSearch(s)) } })),
    ),
    input,
    status,
    list,
  );
}
function reloadSearch(s) {
  const seq = ++s.seq;
  s.items = null;
  s.failed = false;
  rerender();
  loadItems(s.dept, s.kind)
    .then((items) => seq === s.seq && (s.items = items))
    .catch(() => seq === s.seq && (s.failed = true))
    .finally(rerender);
}

// ---------------------------------------------------------------------------
// Prochains cours (Lister.kt)
// ---------------------------------------------------------------------------

const LISTER_WEEKS = 4;

function listerScreen(v) {
  if (!v.l) {
    v.l = { weeks: LISTER_WEEKS, loaded: new Map(), tutors: [], index: null, open: null, started: new Set() };
    client.tutors(v.dept).then((t) => ((v.l.tutors = t), rerender())).catch(() => {});
    if (v.target.kind === "group") client.groupIndex(v.dept).then((i) => ((v.l.index = i), rerender())).catch(() => {});
  }
  const l = v.l;
  const now = new Date();
  const start = L.isoWeekOf(L.localDate(now));
  const depts = L.departmentsForTarget(v.target, v.dept, l.tutors);
  const jobs = [];
  for (let i = 0; i < l.weeks; i++) {
    const w = L.addWeeks(start, i);
    for (const d of depts) jobs.push({ d, w, key: `${d}/${w.year}-${w.week}` });
  }
  for (const j of jobs) {
    if (l.started.has(j.key)) continue;
    l.started.add(j.key);
    client
      .courses(j.d, j.w)
      .then((c) => l.loaded.set(j.key, { ok: c }))
      .catch(() => l.loaded.set(j.key, { failed: true }))
      .finally(rerender);
  }
  const results = jobs.map((j) => l.loaded.get(j.key));
  const pending = results.some((r) => !r);
  const failed = results.some((r) => r && r.failed);
  const all = results.filter((r) => r && r.ok).flatMap((r) => r.ok);
  const t = v.target;
  const filter = t.kind === "group" ? (l.index ? { kind: "group", key: t.id, index: l.index } : null) : t;
  const list = filter ? L.upcoming(L.filterCourses(all, filter), now) : [];
  const byDay = new Map();
  for (const c of list) {
    const k = L.formatLongDay(c.date);
    if (!byDay.has(k)) byDay.set(k, []);
    byDay.get(k).push(c);
  }
  const tutors = new Map(l.tutors.map((x) => [x.username, x]));
  const title = L.targetTitle(t, l.index, tutors, all);
  const open = (c) => {
    l.open = c;
    rerender();
  };
  return el(
    "main",
    { class: "screen edt" },
    detailHead(null),
    el("h1", { class: "page-title", text: `Prochains cours de ${title}` }),
    el(
      "p",
      { class: "meta" },
      pending ? "Chargement…" : `${list.length} cours sur les ${l.weeks} prochaines semaines`,
      " · ",
      link("Voir la semaine", () => actions.go({ type: "edtTimetable", dept: v.dept, target: t, week: null })),
    ),
    failed
      ? stateBox(
          el("strong", { text: "Certaines semaines n'ont pas pu être chargées" }),
          btn("btn small ghost", "Réessayer", () => {
            for (const [k, r] of l.loaded) if (r.failed) (l.loaded.delete(k), l.started.delete(k));
            rerender();
          }),
        )
      : null,
    pending && !list.length ? skeletons() : null,
    !pending && !list.length && !failed ? stateBox(el("strong", { text: "Aucun cours prévu" }), el("p", { class: "meta", text: `Rien sur les ${l.weeks} prochaines semaines.` })) : null,
    [...byDay].map(([label, cs]) => el("section", { class: "edt-lister-day" }, el("h2", { class: "edt-day-title", text: label }), cs.map((c) => courseCard(c, { showGroups: true, state: null, showTime: true, onOpen: open })))),
    btn("btn small ghost", `Charger ${LISTER_WEEKS} semaines de plus`, () => ((l.weeks += LISTER_WEEKS), rerender()), { disabled: pending }),
    l.open
      ? courseSheet(l.open, tutors, {
          onClose: () => ((l.open = null), rerender()),
          onTimetable: (x) => {
            const w = l.open.week;
            l.open = null;
            actions.go({ type: "edtTimetable", dept: v.dept, target: x, week: w });
          },
          onLister: (x) => ((l.open = null), actions.go({ type: "edtLister", dept: v.dept, target: x })),
        })
      : null,
  );
}

// ---------------------------------------------------------------------------
// Réglages (EdtSettings.kt)
// ---------------------------------------------------------------------------

const settingsUi = { key: null, label: null, ics: null, icsLoaded: false, copied: false };

function toggle(label, key, onChange) {
  return el(
    "label",
    { class: "check edt-toggle" },
    el("input", {
      type: "checkbox",
      checked: prefs[key],
      on: {
        change: (e) => {
          prefs[key] = e.target.checked;
          savePrefs();
          onChange && onChange();
        },
      },
    }),
    el("span", { text: label }),
  );
}

function edtSettings() {
  loadPrefs().then(() => {
    const k = prefs.dept && prefs.group ? `${prefs.dept}/${prefs.group}` : null;
    if (k === settingsUi.key) return;
    settingsUi.key = k;
    settingsUi.label = null;
    settingsUi.ics = null;
    settingsUi.icsLoaded = false;
    if (!k) return rerender();
    const d = prefs.dept;
    const g = prefs.group;
    Promise.all([client.groupIndex(d).catch(() => null), client.icsLinks(d).catch(() => null)]).then(([idx, ics]) => {
      if (settingsUi.key !== k) return;
      settingsUi.label = L.targetTitle({ kind: "group", id: g }, idx, new Map(), []);
      settingsUi.ics = ics ? ics.groups.get(g.slice(g.indexOf("|") + 1)) || null : null;
      settingsUi.icsLoaded = true;
      rerender();
    });
  });
  const has = prefs.dept && prefs.group;
  return el(
    "section",
    { class: "edt-settings", "aria-label": "Emploi du temps" },
    el("h2", { class: "sub", text: "Emploi du temps" }),
    el(
      "div",
      { class: "card prose" },
      toggle("Semaine compacte (5 jours côte à côte)", "compact"),
      toggle("Menu du Resto U' Blagnac sous les cours", "showMenu", () => own.tt.loadMenu()),
      has
        ? el(
            "div",
            { class: "edt-set-row" },
            el("span", { class: "row-main" }, el("strong", { text: "Mon groupe" }), el("span", { class: "meta", text: `${prefs.dept} · ${settingsUi.label || prefs.group.replace("|", " · ")}` })),
            btn("btn small ghost", "Changer", () => {
              own.picking = true;
              own.picker = null;
              actions.setTab("edt");
            }),
          )
        : el("p", { class: "meta", text: "Mon groupe : pas encore choisi. Ouvre l'onglet EDT." }),
      has
        ? el(
            "div",
            { class: "edt-set-row" },
            el(
              "span",
              { class: "row-main" },
              el("strong", { text: "Agenda du téléphone" }),
              el("span", { class: "meta ellipsis", text: settingsUi.ics || (settingsUi.icsLoaded ? "Lien indisponible pour ce groupe" : "Chargement…") }),
            ),
            settingsUi.ics
              ? btn("btn small ghost", settingsUi.copied ? "Lien copié" : "Copier le lien", () => {
                  navigator.clipboard?.writeText(settingsUi.ics).then(() => {
                    settingsUi.copied = true;
                    rerender();
                    setTimeout(() => ((settingsUi.copied = false), rerender()), 2000);
                  });
                })
              : null,
          )
        : null,
      el("p", { class: "meta", text: "Données : flopEDT (flopedt.iut-blagnac.fr), relayées par notre serveur sans rien de personnel." }),
    ),
  );
}

// ---------------------------------------------------------------------------
// Branchements
// ---------------------------------------------------------------------------

registerTab({ id: "edt", screen: edtTab });
registry.views.edtTimetable = timetableScreen;
registry.views.edtLister = listerScreen;
registry.views.edtSearch = searchScreen;
registry.settings.push(edtSettings);

// Heure courante : l'emploi du temps se redessine toutes les 30 s (cours en cours, trait de l'heure)
// seulement s'il est affiché et que personne n'est en train d'écrire.
setInterval(() => {
  const top = state.stack[state.stack.length - 1];
  const onEdt = top ? /^edt/.test(top.type) : state.tab === "edt";
  const typing = document.activeElement && /INPUT|TEXTAREA/.test(document.activeElement.tagName);
  if (onEdt && !typing && !document.hidden) rerender();
}, 30_000);

// « Tout effacer » : on oublie aussi le groupe, les réglages et les copies gardées en mémoire.
const prevWipe = actions.beforeWipe;
actions.beforeWipe = async () => {
  gen++;
  Object.assign(prefs, { dept: null, group: null, compact: false, showMenu: true });
  mem.clear();
  stale.clear();
  copies = {}; // pas de relecture : la base vient d'être supprimée
  own.tt = new Timetable();
  own.picker = null;
  own.picking = null;
  settingsUi.key = null;
  if (prevWipe) await prevWipe();
};
