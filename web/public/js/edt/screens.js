import { el, mount } from "../dom.js";
import { actions, registry, rerender, rerenderLater, state } from "../state.js";
import { icon, registerTab } from "../tabs.js";
import * as vault from "../vault.js";
import * as L from "./logic.js";

const TTL = 5 * 60_000;
const MAX_COPIES = 16;
const TUTORS = "api/user/tutor/";
const PERSISTED = ["api/fetch/scheduledcourses/", "api/fetch/constraints/", "api/groups/structural/tree/", "api/groups/transversal/", TUTORS];
const mem = new Map();
const stale = new Map();
const flying = new Map();
let copies = null;
let gen = 0;

class FlopError extends Error {
  constructor(network) {
    super(network ? "flopEDT injoignable" : "Réponse inattendue de flopEDT");
    this.network = network;
  }
}

const api = (path, params) => "api/" + path + "?" + new URLSearchParams(params).toString();
const coursesPath = (d, w) => api("fetch/scheduledcourses/", { dept: d, week: w.week, year: w.year, work_copy: 0 });
const constraintsPath = (d) => api("fetch/constraints/", { dept: d });
const treePath = (d) => api("groups/structural/tree/", { dept: d });
const transversalPath = (d) => api("groups/transversal/", { dept: d });
const tutorsPath = (d) => api("user/tutor/", { dept: d });
const checked = (s) => (JSON.parse(s), s);

async function loadCopies() {
  if (!copies) copies = (await vault.loadPref("edt-copies").catch(() => null)) || {};
  return copies;
}
async function saveCopy(path, body, g) {
  if (g !== gen) return;
  const c = await loadCopies();
  if (g !== gen) return;
  c[path] = { at: Date.now(), body };
  const mine = (k) => Number(new URLSearchParams(k.split("?")[1]).get("dept") === prefs.dept);
  const keys = Object.keys(c).sort((a, b) => mine(b) - mine(a) || c[b].at - c[a].at);
  for (const k of keys.slice(MAX_COPIES)) delete c[k];
  await vault.savePref("edt-copies", c).catch(() => {});
}
async function stored(path, parse) {
  const copy = (await loadCopies())[path];
  try {
    return copy ? { at: copy.at, value: parse(copy.body) } : null;
  } catch {
    return null;
  }
}

async function fetchText(path) {
  let r;
  try {
    r = await fetch("/api/edt/" + path, { credentials: "same-origin", cache: "no-store" });
  } catch {
    throw new FlopError(true);
  }
  if (!r.ok) throw new FlopError(r.status !== 404);
  return r.text();
}

function once(key, run) {
  if (!flying.has(key)) {
    const p = run().finally(() => flying.get(key) === p && flying.delete(key));
    flying.set(key, p);
  }
  return flying.get(key);
}

const cached = (path, parse) => once(path, () => load(path, parse));

async function load(path, parse) {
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
  if (persisted && !stale.has(path)) saveCopy(path, path.startsWith(TUTORS) ? L.tutorsToKeep(body) : body, g);
  return value;
}

export const client = {
  offlineSince: (path) => stale.get(path) ?? null,
  constraints: (d) => cached(constraintsPath(d), L.parseConstraints),
  async courses(d, w) {
    const durations = await this.constraints(d).catch(() => ({}));
    return cached(coursesPath(d, w), (s) => L.normalizeCourses(s, d, w, durations));
  },
  async storedCourses(d, w) {
    const durations = await stored(constraintsPath(d), L.parseConstraints);
    return stored(coursesPath(d, w), (s) => L.normalizeCourses(s, d, w, durations ? durations.value : {}));
  },
  async groupIndex(d) {
    const tree = await cached(treePath(d), checked);
    const trans = await cached(transversalPath(d), checked).catch(() => null);
    return L.buildGroupIndex(tree, trans);
  },
  async storedIndex(d) {
    const tree = await stored(treePath(d), checked);
    const trans = await stored(transversalPath(d), checked);
    return tree && L.buildGroupIndex(tree.value, trans && trans.value);
  },
  tutors: (d) => cached(tutorsPath(d), L.parseTutors),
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
  async departmentsOf(t, d) {
    const tutors = t.kind === "tutor" ? await this.tutors(d).catch(() => []) : [];
    const all = t.kind === "room" ? await this.departments() : [];
    return L.departmentsForTarget(t, d, tutors, all);
  },
  async roomsSharing(id, depts) {
    const sets = await Promise.all(depts.map((d) => this.rooms(d).then((r) => L.roomsSharing(id, r.groups)).catch(() => new Set([id]))));
    return new Set(sets.flatMap((s) => [...s]));
  },
  icsLinks: (d) => cached(`ics/${d}/`, L.parseIcsLinks),
  crousMenu: () =>
    once("crous", async () => {
      const hit = mem.get("crous");
      if (hit && Date.now() - hit.at < TTL) return hit.value;
      try {
        const r = await fetch("/api/crous", { credentials: "same-origin", cache: "no-store" });
        const value = r.ok ? await r.json() : [];
        if (!Array.isArray(value) || !value.length) return [];
        mem.set("crous", { at: Date.now(), value });
        return value;
      } catch {
        return [];
      }
    }),
};

export const prefs = { dept: null, group: null, compact: false, showMenu: true };
let prefsReady = null;
const loadPrefs = () =>
  (prefsReady ||= vault
    .loadPref("edt")
    .then((p) => p && Object.assign(prefs, p))
    .catch(() => {}));
const savePrefs = () => vault.savePref("edt", { ...prefs }).catch(() => {});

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

const names = (c, tutors) => c.tutors.map((t) => L.tutorName(tutors.get(t), t)).join(", ");

function gridLines(c, kind) {
  const room = c.room || "Salle\u00A0?";
  const groups = c.groups.map((g) => g.name).join(", ");
  const who = c.tutors.join(", ");
  return (kind === "group" ? [room, who] : kind === "room" ? [groups, who] : [room, groups]).filter(Boolean);
}

function courseCard(c, { showGroups, state: st, compact = null, showTime = false, tutors = new Map(), alone = null, onOpen, vars = null }) {
  const dark = isDark();
  const col = L.isExam(c) ? PAL.exam(dark) : L.moduleColor(c.moduleAbbrev, dark);
  const cls = ["edt-course", compact ? "compact" : "", st ? "is-" + st : ""].filter(Boolean).join(" ");
  const room = c.room || L.NO_ROOM;
  const groups = c.groups.map((g) => g.name).join(", ");
  const who = c.tutors.length === 1 && c.tutors[0] === alone ? "" : names(c, tutors);
  const label = [
    st === "now" ? "En cours" : st === "past" ? "Terminé" : "", L.formatLongDay(c.date), `de ${L.formatTime(c.start)} à ${L.formatTime(c.end)}`,
    `${c.moduleAbbrev} ${c.moduleName}`.trim(), L.courseTypeLabel(c.type), c.room ? `salle ${c.room}` : L.NO_ROOM, names(c, tutors), groups,
  ].filter(Boolean).join(", ");
  const body = compact
    ? [el("span", { class: "c-abbr", text: c.moduleAbbrev }), ...gridLines(c, compact).map((x) => el("span", { class: "c-line", text: x }))]
    : [
        el("span", { class: "c-head" }, el("span", { class: "c-abbr", text: c.moduleAbbrev }), " ", el("span", { class: "c-name", text: c.moduleName })),
        el(
          "span",
          { class: "c-meta" },
          st === "now" ? el("strong", { class: "c-now", text: "En cours" }) : null,
          [
            showTime ? `${L.formatTime(c.start)}–${L.formatTime(c.end)}` : "",
            L.courseTypeLabel(c.type),
            room,
            showGroups ? groups : "",
            who,
          ]
            .filter(Boolean)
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

function courseSheet(c, tutors, { onClose, onTimetable, onLister }) {
  const rooms = L.roomParts(c.room);
  const line = (label, ...content) => el("div", { class: "sheet-line" }, el("span", { class: "sheet-label", text: label }), el("span", { class: "sheet-val" }, ...content));
  const sheet = el(
    "div",
    { class: "edt-sheet-wrap", on: { click: (e) => e.target === e.currentTarget && onClose() } },
    el(
      "div",
      { class: "edt-sheet", role: "dialog", "aria-label": c.moduleName || c.moduleAbbrev },
      el("div", { class: "sheet-grip", "aria-hidden": "true" }),
      el("p", { class: "meta", text: [L.courseTypeLabel(c.type), c.moduleAbbrev].filter(Boolean).join(" · ") }),
      el("h2", { class: "sheet-title", text: c.moduleName || c.moduleAbbrev }),
      el("p", { class: "meta", text: `${L.formatLongDay(c.date)}, ${L.formatTime(c.start)}–${L.formatTime(c.end)}` }),
      line("Prof", ...(c.tutors.length ? c.tutors.map((t) => link(L.tutorName(tutors.get(t), t), () => onTimetable({ kind: "tutor", id: t }))) : ["—"])),
      line("Salle", ...(rooms.length ? rooms.map((r) => link(r, () => onTimetable({ kind: "room", id: r }))) : [L.NO_ROOM])),
      line(c.groups.length > 1 ? "Groupes" : "Groupe", ...c.groups.map((g) => link(g.name, () => onTimetable({ kind: "group", id: g.key })))),
      line(
        "Matière",
        ...(c.moduleAbbrev
          ? [link(c.moduleAbbrev, () => onTimetable({ kind: "module", id: c.moduleAbbrev })), link("Prochains cours", () => onLister({ kind: "module", id: c.moduleAbbrev }))]
          : ["—"]),
      ),
      btn("btn ghost sheet-close", "Fermer", onClose),
    ),
  );
  return sheet;
}

class Timetable {
  constructor() {
    this.dept = null;
    this.target = null;
    this.meta = { status: "loading", index: null, tutors: new Map() };
    this.guests = new Map();
    this.rooms = null;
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
    this.today = L.localDate(new Date());
  }

  get courses() {
    const t = this.target;
    if (!t || this.data.status !== "ready") return [];
    if (t.kind === "group") return this.meta.index ? L.filterCourses(this.data.courses, { kind: "group", key: t.id, index: this.meta.index }) : [];
    return L.filterCourses(this.data.courses, t.kind === "room" && this.rooms ? { ...t, names: this.rooms } : t);
  }
  get tutors() {
    return new Map([...this.guests, ...this.meta.tutors]);
  }
  get days() {
    return L.weekDays(this.courses);
  }

  bind(dept, target, week, day = null) {
    if (this.dept === dept && this.target && tkey(this.target) === tkey(target)) return;
    const deptChanged = this.dept !== dept;
    this.dept = dept;
    this.target = target;
    if (deptChanged || this.meta.status === "error") this.loadMeta();
    this.goWeek(week || L.displayWeekFor(L.localDate(new Date())), day);
    this.loadMenu();
  }

  loadMeta() {
    const d = this.dept;
    this.meta = { status: "loading", index: null, tutors: new Map() };
    (async () => {
      const known = await client.storedIndex(d).catch(() => null);
      if (d !== this.dept) return;
      if (known && this.meta.status === "loading") {
        this.meta = { status: "ready", index: known, tutors: new Map() };
        rerenderLater();
      }
      try {
        const [index, tutors] = await Promise.all([client.groupIndex(d), client.tutors(d).catch(() => [])]);
        if (d === this.dept) this.meta = { status: "ready", index, tutors: new Map(tutors.map((t) => [t.username, t])) };
      } catch {
        if (d === this.dept && this.meta.status !== "ready") this.meta = { status: "error", index: null, tutors: new Map() };
      }
      rerenderLater();
    })();
  }

  loadMenu() {
    if (!prefs.showMenu || !this.target || this.target.kind !== "group") {
      this.menu = [];
      return;
    }
    client.crousMenu().then((m) => {
      this.menu = m;
      rerenderLater();
    });
  }

  goWeek(w, nextDay = null) {
    this.today = L.localDate(new Date());
    const a = L.dateOf(w, "m");
    const b = L.dateOf(this.week, "m");
    this.dir = a < b ? -1 : a > b ? 1 : 0;
    this.anim = true;
    this.week = w;
    this.pendingDay = nextDay;
    this.day = nextDay || L.defaultDay(w, L.weekDays([]), this.today);
    this.load(w, false);
  }

  selectDay(d) {
    this.dir = this.days.indexOf(d) >= this.days.indexOf(this.day) ? 1 : -1;
    this.anim = true;
    this.day = d;
    if (this.data.status === "loading") this.pendingDay = d;
    rerender();
  }

  swipeDay(step) {
    const days = this.days;
    const i = days.indexOf(this.day) + step;
    if (i >= 0 && i < days.length) {
      this.dir = step;
      this.anim = true;
      this.day = days[i];
      if (this.data.status === "loading") this.pendingDay = this.day;
      rerender();
    } else this.goWeek(L.addWeeks(this.week, step), step > 0 ? "m" : "f");
  }

  load(w, silent) {
    const d = this.dept;
    const t = this.target;
    const seq = ++this.seq;
    let placed = silent;
    const show = (courses, offlineSince, missing = false) => {
      this.data = { status: "ready", courses, offlineSince, missing };
      if (!placed) {
        placed = true;
        const next = this.pendingDay;
        this.pendingDay = null;
        const days = this.days;
        this.day = next && days.includes(next) ? next : L.defaultDay(w, days, L.localDate(new Date()));
      }
      rerenderLater();
    };
    if (!silent) {
      this.data = { status: "loading", courses: [], offlineSince: null };
      rerender();
    }
    (async () => {
      const copy = silent ? null : await client.storedCourses(d, w).catch(() => null);
      if (seq !== this.seq) return;
      if (copy) show(copy.value, null);
      try {
        const depts = await client.departmentsOf(t, d);
        const [rooms, weeks] = await Promise.all([
          t.kind === "room" ? client.roomsSharing(t.id, depts) : null,
          Promise.all(depts.map((x) => client.courses(x, w).catch((e) => (x === d ? Promise.reject(e) : null)))),
        ]);
        if (seq !== this.seq) return;
        this.rooms = rooms;
        const missing = weeks.includes(null);
        const byId = new Map(weeks.filter(Boolean).flat().map((c) => [c.id, c]));
        const old = depts.map((x) => client.offlineSince(coursesPath(x, w))).filter(Boolean);
        if (!old.length && !missing) this.loadedAt = Date.now();
        show([...byId.values()].sort(L.courseOrder), old.length ? Math.min(...old) : null, missing);
        await this.nameGuests(depts.filter((x) => x !== d));
      } catch {
        if (seq !== this.seq) return;
        if (copy) this.data = { ...this.data, offlineSince: copy.at };
        else if (this.data.status !== "ready") this.data = { status: "error", courses: [], offlineSince: null };
        rerenderLater();
      }
    })();
  }

  async nameGuests(depts) {
    const known = this.tutors;
    if (!depts.length || this.courses.every((c) => c.tutors.every((u) => known.has(u)))) return;
    const lists = await Promise.all(depts.map((x) => client.tutors(x).catch(() => [])));
    this.guests = new Map(lists.flat().map((x) => [x.username, x]));
    rerenderLater();
  }

  retry() {
    if (this.meta.status === "error") this.loadMeta();
    this.load(this.week, false);
  }

  refreshIfOld() {
    if (!this.dept) return;
    if (this.meta.status === "error") this.loadMeta();
    const today = L.localDate(new Date());
    if (this.today !== today) this.goWeek(L.displayWeekFor(today));
    else if (this.data.status === "error") this.load(this.week, false);
    else if (this.data.status === "ready" && Date.now() - this.loadedAt > TTL) this.load(this.week, true);
    if (!this.menu.length && prefs.showMenu) this.loadMenu();
  }
}

function timetableView(tt, { onChangeTarget, onOpenTimetable, onOpenLister }) {
  const target = tt.target;
  const now = new Date();
  const today = L.localDate(now);
  const isGroup = target.kind === "group";
  const node = isGroup && tt.meta.index ? tt.meta.index.nodes.get(target.id) : null;
  const several = !!node && node.children.length > 0;
  const compact = prefs.compact && !(several && node.depth === 0);
  const menu = prefs.showMenu && isGroup ? tt.menu : [];
  const tutors = tt.tutors;
  const loading = tt.data.status === "loading" || (isGroup && tt.meta.status === "loading");
  const error = tt.data.status === "error" || (isGroup && tt.meta.status === "error");
  const courses = tt.courses;
  const days = tt.days;
  const current = L.displayWeekFor(today);
  const title = L.targetTitle(target, tt.meta.index, tutors, tt.data.courses);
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
      el("button", { class: "icon-btn edt-search-btn", type: "button", "aria-label": "Chercher un prof, une matière ou une salle", on: { click: () => actions.go({ type: "edtSearch" }) } }, icon("search")),
    ),
    el(
      "div",
      { class: "edt-week-row" },
      el("button", { class: "icon-btn", type: "button", "aria-label": "Semaine précédente", "data-k": "prev", text: "‹", on: { click: () => tt.goWeek(L.addWeeks(tt.week, -1)) } }),
      el("span", { class: "edt-week-label", "aria-live": "polite", text: L.formatWeekLabel(tt.week, days[days.length - 1]) }),
      el("button", { class: "icon-btn", type: "button", "aria-label": "Semaine suivante", "data-k": "next", text: "›", on: { click: () => tt.goWeek(L.addWeeks(tt.week, 1)) } }),
    ),
  );

  const extras = [];
  if (!isGroup) extras.push(btn("btn small ghost edt-lister-btn", "Lister les prochains cours", () => onOpenLister(target)));
  if (tt.data.offlineSince) extras.push(el("p", { class: "meta edt-offline", text: `Pas à jour : copie du ${L.formatStamp(tt.data.offlineSince)}` }));
  if (tt.data.missing) extras.push(el("p", { class: "meta edt-offline", text: "Peut-être incomplet\u00A0: un département ne répond pas." }));

  let strip = null;
  if (!compact && !error) {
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
    content = el("div", {}, weekGrid(tt.week, days, courses, now, several ? "several" : target.kind, tutors, (c) => openSheet(tt, c)), m && L.sameWeek(L.isoWeekOf(today), tt.week) ? menuCard(m, tt.ui) : null);
  } else {
    const date = L.dateOf(tt.week, tt.day);
    const cards = { showGroups: !isGroup || several, tutors, alone: target.kind === "tutor" ? target.id : null, onOpen: (c) => openSheet(tt, c) };
    content = dayView(date, courses.filter((c) => c.day === tt.day), now, cards, L.menuFor(menu, date), tt.ui);
  }
  const anim = tt.anim && tt.dir ? (tt.dir > 0 ? " slide-next" : " slide-prev") : tt.anim ? " fade-in" : "";
  tt.anim = false;
  const body = swipe(el("div", { class: "edt-body" + anim }, content), (d) => {
    if (compact || (!loading && !courses.length)) tt.goWeek(L.addWeeks(tt.week, d));
    else tt.swipeDay(d);
  });

  const sheet = tt.open
    ? courseSheet(tt.open, tutors, {
        onClose: () => {
          tt.open = null;
          rerender();
        },
        onTimetable: (t) => {
          const c = tt.open;
          tt.open = null;
          onOpenTimetable(t, c);
        },
        onLister: (t) => {
          const c = tt.open;
          tt.open = null;
          onOpenLister(t, c.dept);
        },
      })
    : null;
  return [head, ...extras, strip, body, sheet];
}

function openSheet(tt, c) {
  tt.open = c;
  rerender();
}

function dayView(date, courses, now, cards, menu, ui) {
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
        courseCard(c, { ...cards, state: L.courseState(c, now) }),
      ),
    ]),
    menu ? menuCard(menu, ui) : null,
  );
}

function weekGrid(week, days, courses, now, kind, tutors, onOpen) {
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
              compact: kind,
              tutors,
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

function newPicker(initialDept) {
  const p = { depts: null, dept: initialDept, index: null, failed: false, promo: null, path: [], seq: 0 };
  client.departments().then((d) => {
    p.depts = d;
    rerenderLater();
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
    .finally(rerenderLater);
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
  const out = [el("h1", { class: "page-title", text: "Ton emploi du temps" }), el("p", { class: "lede", text: "Choisis ton groupe une seule fois, il reste enregistré." })];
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
    out.push(stateBox(el("strong", { text: "Impossible de charger les groupes" }), btn("btn small", "Réessayer", () => (loadPickerIndex(p), rerender()))));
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
  out.push(selected ? btn("btn ghost", `Tout le groupe ${selected.name}`, () => onPick(p.dept, selected.key)) : btn("btn ghost", `Toute la promo ${root.label}`, () => onPick(p.dept, root.root)));
  return out;
}

const own = { tt: new Timetable(), picker: null, picking: null, seenAt: 0 };

function edtTab() {
  if (!own.prefsLoaded) {
    loadPrefs().then(() => {
      own.prefsLoaded = true;
      rerenderLater();
    });
    return el("main", { class: "screen edt" }, skeletons());
  }
  const hasSaved = !!(prefs.dept && prefs.group);
  if (own.picking == null) own.picking = !hasSaved;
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
  else if (Date.now() - own.seenAt > 60_000) {
    own.seenAt = Date.now();
    own.tt.refreshIfOld();
  }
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
      onOpenTimetable: (t, c) => actions.go({ type: "edtTimetable", dept: c.dept, target: t, week: c.week, day: c.day }),
      onOpenLister: (t, d) => actions.go({ type: "edtLister", dept: d || own.tt.dept, target: t }),
    }),
  );
}

function detailHead(title) {
  return el("header", { class: "detail-head" }, el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => actions.back() } }), title ? el("p", { class: "meta", text: title }) : null);
}

function timetableScreen(v) {
  v.tt ||= new Timetable();
  v.tt.bind(v.dept, v.target, v.week, v.day);
  return el(
    "main",
    { class: "screen edt" },
    detailHead("Emploi du temps"),
    ...timetableView(v.tt, {
      onChangeTarget: null,
      onOpenTimetable: (t, c) => actions.go({ type: "edtTimetable", dept: c.dept, target: t, week: c.week, day: c.day }),
      onOpenLister: (t, d) => actions.go({ type: "edtLister", dept: d || v.dept, target: t }),
    }),
  );
}

const KINDS = [
  { k: "tutor", label: "Profs", placeholder: "Nom ou initiales du prof" },
  { k: "module", label: "Matières", placeholder: "Code ou nom de la matière" },
  { k: "room", label: "Salles", placeholder: "Nom de la salle" },
];
const fr = new Intl.Collator("fr");

async function loadItems(dept, kind) {
  if (kind === "tutor")
    return (await client.tutors(dept))
      .map((t) => {
        const name = `${t.lastName} ${t.firstName}`.trim();
        return { target: { kind, id: t.username }, title: name || t.username, sub: t.username, hay: L.foldSearch(`${name} ${t.username}`) };
      })
      .sort((a, b) => fr.compare(a.title, b.title));
  if (kind === "room") return (await client.rooms(dept)).names.map((r) => ({ target: { kind, id: r }, title: r, sub: "", hay: L.foldSearch(r) }));
  const seen = new Set();
  return (await client.modules(dept))
    .filter((m) => !seen.has(m.abbrev) && seen.add(m.abbrev))
    .map((m) => ({ target: { kind, id: m.abbrev }, title: `${m.abbrev} · ${m.name}`, sub: m.promo, hay: L.foldSearch(`${m.abbrev} ${m.name}`) }))
    .sort((a, b) => L.naturalCompare(a.title, b.title));
}

function searchScreen(v) {
  if (!v.s) {
    v.s = { depts: [], dept: prefs.dept || "RT", kind: "tutor", q: "", items: null, failed: false, seq: 0, paint: () => {} };
    client.departments().then((d) => {
      v.s.depts = d;
      if (!v.s.q) rerenderLater();
    });
    reloadSearch(v.s);
  }
  const s = v.s;
  const kind = KINDS.find((k) => k.k === s.kind);
  const list = el("ul", { class: "rows edt-results" });
  const status = el("div", { class: "edt-search-status" });
  s.paint = () => {
    const words = L.foldSearch(s.q).split(/\s+/).filter(Boolean);
    const results = (s.items || []).filter((i) => words.every((w) => i.hay.includes(w)));
    mount(
      status,
      s.failed
        ? [el("p", { text: "Impossible de charger la liste. Vérifie ta connexion, puis réessaie." }), btn("btn small", "Réessayer", () => reloadSearch(s))]
        : s.items == null
          ? skeletons()
          : results.length
            ? null
            : el("p", { text: s.q.trim() ? `Aucun résultat pour «\u00A0${s.q.trim()}\u00A0».` : "Rien à afficher pour ce département." }),
    );
    mount(
      list,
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
  };
  s.paint();
  const pick = (change) => {
    Object.assign(s, change);
    reloadSearch(s);
    rerender();
  };
  return el(
    "main",
    { class: "screen edt" },
    detailHead(null),
    el("h1", { class: "page-title", text: "Chercher" }),
    el("p", { class: "lede", text: "Un prof, une matière ou une salle\u00A0: vois sa semaine ou ses prochains cours." }),
    s.depts.length > 1
      ? el(
          "div",
          { class: "edt-chips" },
          s.depts.map((d) =>
            el("button", { class: "sim-chip", type: "button", "data-k": d.code, "aria-selected": d.code === s.dept ? "true" : "false", text: d.code, on: { click: () => pick({ dept: d.code }) } }),
          ),
        )
      : null,
    el(
      "div",
      { class: "seg edt-kinds", role: "radiogroup", "aria-label": "Chercher parmi" },
      KINDS.map((k) => el("button", { class: "seg-btn", type: "button", role: "radio", "data-k": k.k, "aria-checked": k.k === s.kind ? "true" : "false", text: k.label, on: { click: () => pick({ kind: k.k }) } })),
    ),
    el("input", {
      class: "search", type: "search", value: s.q, placeholder: kind.placeholder, "aria-label": kind.placeholder, autocomplete: "off", spellcheck: "false", enterkeyhint: "search",
      on: { input: (e) => ((s.q = e.target.value), s.paint()) },
    }),
    status,
    list,
  );
}
function reloadSearch(s) {
  const seq = ++s.seq;
  s.items = null;
  s.failed = false;
  s.paint();
  loadItems(s.dept, s.kind)
    .then((items) => seq === s.seq && (s.items = items))
    .catch(() => seq === s.seq && (s.failed = true))
    .finally(() => seq === s.seq && s.paint());
}

const LISTER_WEEKS = 4;

const MAX_PARALLEL = 4;

function newLister(v) {
  const l = { weeks: LISTER_WEEKS, loaded: new Map(), queue: [], running: 0, depts: null, rooms: null, tutors: new Map(), index: null, noIndex: false, wide: null, open: null };
  (async () => {
    l.depts = await client.departmentsOf(v.target, v.dept);
    if (v.target.kind === "room") l.rooms = await client.roomsSharing(v.target.id, l.depts);
    rerenderLater();
    const lists = await Promise.all(l.depts.map((d) => client.tutors(d).catch(() => [])));
    l.tutors = new Map(lists.flat().map((t) => [t.username, t]));
    rerenderLater();
  })();
  if (v.target.kind === "group" || prefs.group)
    client
      .groupIndex(v.dept)
      .then((i) => (l.index = i))
      .catch(() => (l.noIndex = true))
      .finally(rerenderLater);
  return l;
}

function pump(l) {
  while (l.running < MAX_PARALLEL && l.queue.length) {
    const j = l.queue.shift();
    l.running++;
    client
      .courses(j.d, j.w)
      .then((c) => l.loaded.set(j.key, { ok: c }))
      .catch(() => l.loaded.set(j.key, { failed: true }))
      .finally(() => {
        l.running--;
        pump(l);
        rerenderLater();
      });
  }
}

function listerScreen(v) {
  const l = (v.l ||= newLister(v));
  const t = v.target;
  const now = new Date();
  const start = L.isoWeekOf(L.localDate(now));
  const jobs = [];
  for (let i = 0; i < l.weeks; i++) {
    const w = L.addWeeks(start, i);
    for (const d of l.depts || []) jobs.push({ d, w, key: `${d}/${w.year}-${w.week}` });
  }
  for (const j of jobs) {
    if (l.loaded.has(j.key)) continue;
    l.loaded.set(j.key, null);
    l.queue.push(j);
  }
  pump(l);
  const own = t.kind !== "group" && prefs.dept === v.dept && prefs.group && !l.noIndex ? prefs.group : null;
  const results = jobs.map((j) => l.loaded.get(j.key));
  const pending = !l.depts || results.some((r) => !r) || (own != null && !l.index);
  const failed = results.some((r) => r && r.failed);
  const all = [...new Map(results.flatMap((r) => (r && r.ok) || []).map((c) => [`${c.id} ${c.date}`, c])).values()];
  const inGroup = (key) => ({ kind: "group", key, index: l.index });
  const filter = t.kind === "group" ? l.index && inGroup(t.id) : t.kind === "room" && l.rooms ? { ...t, names: l.rooms } : t;
  const everyone = filter ? L.upcoming(L.filterCourses(all, filter), now) : [];
  const mine = own == null ? everyone : l.index ? L.filterCourses(everyone, inGroup(own)) : [];
  if (l.wide == null && !pending && !mine.length && everyone.length) l.wide = true;
  const showAll = !!l.wide;
  const list = showAll ? everyone : mine;
  const byDay = new Map();
  for (const c of list) {
    const k = L.formatLongDay(c.date);
    if (!byDay.has(k)) byDay.set(k, []);
    byDay.get(k).push(c);
  }
  const chip = (wide, text) =>
    el("button", { class: "sim-chip", type: "button", "data-k": wide ? "tous" : "moi", "aria-selected": String(showAll === wide), text, on: { click: () => ((l.wide = wide), rerender()) } });
  const open = (c) => {
    l.open = c;
    rerender();
  };
  return el(
    "main",
    { class: "screen edt" },
    detailHead("Prochains cours"),
    el("h1", { class: "page-title", text: L.targetTitle(t, l.index, l.tutors, all) }),
    el("p", { class: "meta", text: pending ? "Chargement…" : `${list.length} cours sur les ${l.weeks} prochaines semaines` }),
    el(
      "div",
      { class: "edt-chips" },
      own != null ? [chip(false, L.targetTitle({ kind: "group", id: own }, l.index, new Map(), [])), chip(true, "Tous les groupes")] : null,
      btn("btn small ghost", "Voir la semaine", () => actions.go({ type: "edtTimetable", dept: v.dept, target: t, week: null })),
    ),
    failed
      ? stateBox(
          el("strong", { text: "Certaines semaines n'ont pas pu être chargées" }),
          btn("btn small ghost", "Réessayer", () => {
            for (const [k, r] of l.loaded) if (r && r.failed) l.loaded.delete(k);
            rerender();
          }),
        )
      : null,
    pending && !list.length ? skeletons() : null,
    !pending && !list.length && !failed
      ? stateBox(
          el("strong", { text: "Aucun cours prévu" }),
          el("p", { class: "meta", text: `Rien${everyone.length ? " pour ton groupe" : ""} sur les ${l.weeks} prochaines semaines.` }),
        )
      : null,
    [...byDay].map(([label, cs]) =>
      el("section", { class: "edt-lister-day" }, el("h2", { class: "edt-day-title", text: label }), cs.map((c) => courseCard(c, { showGroups: true, state: null, showTime: true, tutors: l.tutors, onOpen: open }))),
    ),
    btn("btn small ghost", `Charger ${LISTER_WEEKS} semaines de plus`, () => ((l.weeks += LISTER_WEEKS), rerender()), { disabled: pending }),
    l.open
      ? courseSheet(l.open, l.tutors, {
          onClose: () => ((l.open = null), rerender()),
          onTimetable: (x) => {
            const c = l.open;
            l.open = null;
            actions.go({ type: "edtTimetable", dept: c.dept, target: x, week: c.week, day: c.day });
          },
          onLister: (x) => {
            const c = l.open;
            l.open = null;
            actions.go({ type: "edtLister", dept: c.dept, target: x });
          },
        })
      : null,
  );
}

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
    if (!k) return rerenderLater();
    const d = prefs.dept;
    const g = prefs.group;
    Promise.all([client.groupIndex(d).catch(() => null), client.icsLinks(d).catch(() => null)]).then(([idx, ics]) => {
      if (settingsUi.key !== k) return;
      settingsUi.label = L.targetTitle({ kind: "group", id: g }, idx, new Map(), []);
      settingsUi.ics = ics ? ics.groups.get(g.slice(g.indexOf("|") + 1)) || null : null;
      settingsUi.icsLoaded = true;
      rerenderLater();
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
      toggle("Semaine entière, les 5 jours côte à côte", "compact"),
      toggle("Menu du Resto U' de Blagnac sous les cours du jour", "showMenu", () => own.tt.loadMenu()),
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
              el("strong", { text: "Tes cours dans ton agenda" }),
              el("span", {
                class: "meta",
                text: settingsUi.ics
                  ? "Copie le lien, puis colle-le dans ton agenda\u00A0: calendrier avec abonnement sur iPhone, «\u00A0À partir de l'URL\u00A0» dans Google Agenda sur ordinateur."
                  : settingsUi.icsLoaded
                    ? "Lien indisponible pour ce groupe"
                    : "Chargement…",
              }),
            ),
            settingsUi.ics
              ? btn("btn small ghost", settingsUi.copied ? "Lien copié" : "Copier le lien", () => {
                  navigator.clipboard?.writeText(settingsUi.ics).then(() => {
                    settingsUi.copied = true;
                    rerender();
                    setTimeout(() => ((settingsUi.copied = false), rerenderLater()), 2000);
                  });
                })
              : null,
          )
        : null,
      el("p", { class: "meta", text: "Données : flopEDT (flopedt.iut-blagnac.fr), relayées par notre serveur sans rien de personnel." }),
    ),
  );
}

registerTab({ id: "edt", screen: edtTab });
registry.views.edtTimetable = timetableScreen;
registry.views.edtLister = listerScreen;
registry.views.edtSearch = searchScreen;
registry.settings[3] = edtSettings;

const tick = () => {
  const top = state.stack[state.stack.length - 1];
  const onEdt = top ? /^edt/.test(top.type) : state.tab === "edt";
  if (onEdt && !document.hidden) rerenderLater();
};
setInterval(tick, 30_000);
document.addEventListener("visibilitychange", tick);

const prevWipe = actions.beforeWipe;
actions.beforeWipe = async () => {
  gen++;
  Object.assign(prefs, { dept: null, group: null, compact: false, showMenu: true });
  mem.clear();
  stale.clear();
  flying.clear();
  copies = {};
  own.tt = new Timetable();
  own.picker = null;
  own.picking = null;
  settingsUi.key = null;
  if (prevWipe) await prevWipe();
};
