import { contrast } from "../color.js";

export const FLOP_BASE = "https://flopedt.iut-blagnac.fr";
export const DAYS = ["m", "tu", "w", "th", "f", "sa", "su"];
const WEEKDAYS = DAYS.slice(0, 5);
export const DEFAULT_DURATION = 90;

const pad = (n) => String(n).padStart(2, "0");
const toUtc = (iso) => {
  const [y, m, d] = iso.split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, d));
};
const fromUtc = (dt) => `${dt.getUTCFullYear()}-${pad(dt.getUTCMonth() + 1)}-${pad(dt.getUTCDate())}`;
const plusDays = (iso, n) => {
  const dt = toUtc(iso);
  dt.setUTCDate(dt.getUTCDate() + n);
  return fromUtc(dt);
};
const dow = (iso) => (toUtc(iso).getUTCDay() + 6) % 7;
export const localDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

export const dayRefOf = (code) => (DAYS.includes(code) ? code : null);
export const dayOfDate = (iso) => DAYS[dow(iso)];

export function isoWeekOf(iso) {
  const thursday = plusDays(iso, 3 - dow(iso));
  const year = Number(thursday.slice(0, 4));
  const week = Math.floor((toUtc(thursday) - toUtc(`${year}-01-01`)) / 864e5 / 7) + 1;
  return { year, week };
}
const week1Monday = (year) => plusDays(`${year}-01-04`, -dow(`${year}-01-04`));
export const dateOf = (w, day) => plusDays(week1Monday(w.year), (w.week - 1) * 7 + DAYS.indexOf(day));
export const addWeeks = (w, n) => isoWeekOf(plusDays(dateOf(w, "m"), 7 * n));
export const sameWeek = (a, b) => a.year === b.year && a.week === b.week;
export function displayWeekFor(iso) {
  const w = isoWeekOf(iso);
  return dow(iso) >= 5 ? addWeeks(w, 1) : w;
}

export const formatTime = (min) => `${Math.floor(min / 60)}h${pad(min % 60)}`;
const LONG_DAYS = ["Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche"];
const MONTHS = ["janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre"];
const SHORT_MONTHS = ["janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc."];
const parts = (iso) => iso.split("-").map(Number);
const dayNumber = (d) => (d === 1 ? "1er" : String(d));
export const formatLongDay = (iso) => `${LONG_DAYS[dow(iso)]} ${dayNumber(parts(iso)[2])} ${MONTHS[parts(iso)[1] - 1]}`;
export function formatWeekLabel(w, lastDay = "f") {
  const [, am, ad] = parts(dateOf(w, "m"));
  const [, bm, bd] = parts(dateOf(w, lastDay));
  const range = am === bm ? `${dayNumber(ad)}–${bd} ${SHORT_MONTHS[bm - 1]}` : `${ad} ${SHORT_MONTHS[am - 1]} – ${dayNumber(bd)} ${SHORT_MONTHS[bm - 1]}`;
  return `Semaine ${w.week} · ${range}`;
}

export const groupKey = (promo, name) => `${promo}|${name}`;

export function buildGroupIndex(treeJson, transversalJson) {
  const nodes = new Map();
  const promos = [];
  const visit = (raw, promo, label, parent, depth) => {
    const key = groupKey(promo, raw.name);
    const node = { key, promo, promoLabel: label, name: raw.name, parent, children: [], depth };
    nodes.set(key, node);
    for (const c of raw.children || []) node.children.push(visit(c, promo, label, key, depth + 1));
    return key;
  };
  for (const root of JSON.parse(treeJson)) {
    const promo = root.promo || root.name;
    const label = root.promotxt || root.buttxt || promo;
    promos.push({ promo, label, root: visit(root, promo, label, null, 0) });
  }
  const transversal = [];
  if (transversalJson) {
    for (const t of JSON.parse(transversalJson)) {
      transversal.push({ key: groupKey(t.train_prog, t.name), promo: t.train_prog, name: t.name, conflicts: (t.conflicting_groups || []).map((c) => groupKey(t.train_prog, c.name)) });
    }
  }
  return { promos, nodes, transversal };
}

export function ancestorsOf(index, key) {
  const out = [];
  for (let cur = key; cur != null && index.nodes.has(cur); cur = index.nodes.get(cur).parent) out.push(cur);
  return out;
}
export function descendantsOf(index, key) {
  const out = [];
  const stack = [...((index.nodes.get(key) || {}).children || [])];
  while (stack.length) {
    const k = stack.pop();
    out.push(k);
    stack.push(...((index.nodes.get(k) || {}).children || []));
  }
  return out;
}
export function naturalCompare(a, b) {
  const ra = a.match(/\d+|\D+/g) || [];
  const rb = b.match(/\d+|\D+/g) || [];
  for (let i = 0; i < Math.min(ra.length, rb.length); i++) {
    const x = ra[i];
    const y = rb[i];
    let c;
    if (/^\d/.test(x) && /^\d/.test(y)) c = BigInt(x) < BigInt(y) ? -1 : BigInt(x) > BigInt(y) ? 1 : 0;
    else c = x.toLowerCase() < y.toLowerCase() ? -1 : x.toLowerCase() > y.toLowerCase() ? 1 : 0;
    if (c) return c;
  }
  return ra.length - rb.length;
}
export function leavesOf(index, promo) {
  const p = index.promos.find((x) => x.promo === promo);
  if (!p) return [];
  return [p.root, ...descendantsOf(index, p.root)].filter((k) => !index.nodes.get(k).children.length).sort(naturalCompare);
}
export function relevantGroupKeys(index, key) {
  const anc = ancestorsOf(index, key);
  const family = new Set([...(anc.length ? anc : [key]), ...descendantsOf(index, key)]);
  return new Set([...family, ...index.transversal.filter((t) => t.conflicts.some((c) => family.has(c))).map((t) => t.key)]);
}

export const courseOrder = (a, b) => (a.date < b.date ? -1 : a.date > b.date ? 1 : a.start - b.start || a.id - b.id);

export function parseConstraints(json) {
  const o = JSON.parse(json);
  const out = {};
  for (const [k, v] of Object.entries(o)) if (v && typeof v === "object" && "duration" in v) out[k] = Number(v.duration);
  return out;
}
const str = (v) => (v == null || v === "" ? null : String(v));

export function normalizeCourses(json, dept, week, durations) {
  const out = [];
  for (const r of JSON.parse(json)) {
    const c = r.course || {};
    const day = dayRefOf(r.day);
    if (!day || r.start_time == null) continue;
    const type = c.type || "";
    const tutors = new Set();
    if (str(r.tutor)) tutors.add(str(r.tutor));
    for (const s of c.supp_tutor || []) if (s && str(s.username)) tutors.add(str(s.username));
    const module = c.module && typeof c.module === "object" ? c.module : null;
    out.push({
      id: Number(r.id),
      dept,
      week,
      day,
      date: dateOf(week, day),
      start: Number(r.start_time),
      end: Number(r.start_time) + (durations[type] ?? DEFAULT_DURATION),
      moduleAbbrev: (module && module.abbrev) || "",
      moduleName: (module && module.name) || "",
      type,
      tutors: [...tutors],
      room: (r.room && str(r.room.name)) || null,
      groups: (c.groups || []).map((g) => ({ key: groupKey(g.train_prog, g.name), promo: g.train_prog, name: g.name, structural: !!g.is_structural })),
      graded: !!c.is_graded,
    });
  }
  return out.sort(courseOrder);
}

export const NO_ROOM = "Salle non précisée";
export const roomParts = (room) => (room ? room.split(/\s*\+\s*|-(?=\p{L}\d)/u).filter((x) => x.trim()) : []);
const inRooms = (room, names) => names.has(room) || roomParts(room).some((x) => names.has(x));

export function filterCourses(courses, f) {
  if (f.kind === "group") {
    const keys = relevantGroupKeys(f.index, f.key);
    return courses.filter((c) => c.groups.some((g) => keys.has(g.key)));
  }
  if (f.kind === "tutor") return courses.filter((c) => c.tutors.includes(f.id));
  if (f.kind === "room") return courses.filter((c) => inRooms(c.room, f.names || new Set([f.id])));
  return courses.filter((c) => c.moduleAbbrev === f.id);
}

export function layoutDay(courses) {
  const sorted = [...courses].sort((a, b) => a.start - b.start || b.end - a.end);
  const out = [];
  let cluster = [];
  let clusterEnd = -1;
  let colEnds = [];
  const flush = () => {
    for (const i of cluster) out[i].cols = colEnds.length;
    cluster = [];
    colEnds = [];
  };
  for (const c of sorted) {
    if (c.start >= clusterEnd) {
      flush();
      clusterEnd = -1;
    }
    let col = colEnds.findIndex((e) => e <= c.start);
    if (col === -1) {
      col = colEnds.length;
      colEnds.push(c.end);
    } else colEnds[col] = c.end;
    cluster.push(out.length);
    out.push({ course: c, col, cols: 1 });
    clusterEnd = Math.max(clusterEnd, c.end);
  }
  flush();
  return out;
}

export function courseTypeLabel(type) {
  if (/^exam/i.test(type)) return "Examen";
  const name = type.replace(/\d+$/, "").trim();
  if (/^(CM|TD|TP)$/i.test(name)) return name.toUpperCase();
  if (/^CTRL$/i.test(name)) return "Contrôle";
  return name.length < 2 ? "" : name;
}
export const isExam = (c) => c.graded || /^exam/i.test(c.type);

export const weekDays = (courses) => [...WEEKDAYS, ...["sa", "su"].filter((d) => courses.some((c) => c.day === d))];

export function defaultDay(week, days, todayIso) {
  if (sameWeek(isoWeekOf(todayIso), week)) {
    const d = dayOfDate(todayIso);
    if (days.includes(d)) return d;
  }
  return days[0];
}

export const savedGroupOrNull = (index, saved) => (saved != null && index.nodes.has(saved) ? saved : null);

export function targetTitle(t, index, tutors, courses) {
  if (t.kind === "group") {
    const key = t.id ?? t.key;
    const node = index && index.nodes.get(key);
    const i = key.indexOf("|");
    const promo = i >= 0 ? key.slice(0, i) : key;
    const name = i >= 0 ? key.slice(i + 1) : "";
    if (!node) return `${promo} · ${name}`;
    return node.depth > 0 ? `${node.promoLabel} · ${node.name}` : node.promoLabel;
  }
  if (t.kind === "tutor") return tutorName(tutors.get(t.id), t.id);
  if (t.kind === "room") return `Salle ${t.id}`;
  const c = courses.find((x) => x.moduleAbbrev === t.id && x.moduleName);
  return c ? `${t.id} · ${c.moduleName}` : t.id;
}

export function formatGap(min) {
  const h = Math.floor(min / 60);
  const m = min % 60;
  return h > 0 ? `${h}h${m > 0 ? pad(m) : ""}` : `${m} min`;
}

export function courseState(c, now) {
  const today = localDate(now);
  if (c.date < today) return "past";
  if (c.date > today) return null;
  const m = now.getHours() * 60 + now.getMinutes();
  return m >= c.end ? "past" : m >= c.start ? "now" : null;
}

export function formatStamp(ms) {
  const d = new Date(ms);
  return `${pad(d.getDate())}/${pad(d.getMonth() + 1)} à ${d.getHours()}h${pad(d.getMinutes())}`;
}

export const sortDay = (courses) => [...courses].sort((a, b) => a.start - b.start || a.end - b.end);

export function gapsBefore(sorted) {
  let lastEnd = -1;
  return sorted.map((c) => {
    const gap = lastEnd >= 0 ? c.start - lastEnd : 0;
    lastEnd = Math.max(lastEnd, c.end);
    return gap >= 30 ? gap : 0;
  });
}

export const menuFor = (menu, iso) => menu.find((d) => d.date === iso) || null;

export function upcoming(courses, now) {
  const today = localDate(now);
  const m = now.getHours() * 60 + now.getMinutes();
  return courses.filter((c) => c.date > today || (c.date === today && c.end > m)).sort(courseOrder);
}

export function departmentsForTarget(t, dept, tutors, all) {
  const others = t.kind === "tutor" ? (tutors.find((x) => x.username === t.id) || {}).departments || [] : t.kind === "room" ? all.map((d) => d.code) : [];
  return [...new Set([dept, ...others])];
}

function fnv1a(s) {
  let h = 2166136261;
  for (let i = 0; i < s.length; i++) {
    h ^= s.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}
function hslHex(h, s0, l0) {
  const s = s0 / 100;
  const l = l0 / 100;
  const k = (n) => (n + h / 30) % 12;
  const a = s * Math.min(l, 1 - l);
  const f = (n) => l - a * Math.max(-1, Math.min(k(n) - 3, Math.min(9 - k(n), 1)));
  const ch = (x) => Math.min(255, Math.max(0, Math.round(x * 255))).toString(16).padStart(2, "0").toUpperCase();
  return `#${ch(f(0))}${ch(f(8))}${ch(f(4))}`;
}
function accentOn(bg, h, from, step) {
  let l = from;
  while (contrast(hslHex(h, 45, l), bg) < 4.5) l += step;
  return hslHex(h, 45, l);
}
export function moduleHue(abbrev) {
  const number = Number(abbrev.replace(/\D/g, "").slice(0, 9)) || 0;
  return (fnv1a(abbrev.replace(/\d/g, "")) + number * 68) % 360;
}
export function moduleColor(abbrev, dark) {
  const h = moduleHue(abbrev || "");
  const bg = dark ? hslHex(h, 22, 21) : hslHex(h, 45, 93);
  return dark ? { bg, fg: "#E4E8EE", accent: accentOn(bg, h, 65, 3) } : { bg, fg: "#1C2430", accent: accentOn(bg, h, 45, -3) };
}

export const FALLBACK_DEPARTMENTS = [
  { code: "INFO", name: "Informatique" },
  { code: "CS", name: "Carrières Sociales" },
  { code: "GIM", name: "Génie Industriel et Maintenance" },
  { code: "RT", name: "Réseaux et Télécommunications" },
  { code: "LPMA", name: "LP Maintenance Aéronautique" },
];

export const decodeEntities = (s) =>
  s
    .replace(/&#(\d+);/g, (_, n) => String.fromCharCode(Number(n)))
    .replace(/&quot;/g, '"')
    .replace(/&#x27;|&apos;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&amp;/g, "&");

export function parseDepartments(html) {
  const out = [];
  for (const m of html.matchAll(/goTo\('\/[a-z]{2}\/edt\/([^/']+)\/'\);?"\s*>\s*([^<]+?)\s*</g)) {
    if (!out.some((d) => d.code === m[1])) out.push({ code: m[1], name: decodeEntities(m[2]) });
  }
  return out;
}

export const tutorsToKeep = (body) =>
  JSON.stringify(JSON.parse(body).map(({ username, first_name, last_name, departments }) => ({ username, first_name, last_name, departments })));
export const parseTutors = (json) =>
  JSON.parse(json).map((o) => ({ username: o.username, firstName: o.first_name || "", lastName: o.last_name || "", departments: (o.departments || []).map((d) => d && d.abbrev).filter(Boolean) }));
export const tutorName = (t, fallback) => (t && `${t.firstName} ${t.lastName}`.trim()) || fallback;
export const parseModules = (json) => JSON.parse(json).map((o) => ({ abbrev: o.abbrev, name: o.name || "", promo: o.promo || "" }));
export function parseRooms(json) {
  const o = JSON.parse(json);
  const names = new Set(Object.values(o.roomtypes || {}).flatMap((list) => list || []));
  return { names: [...names].sort(new Intl.Collator("fr").compare), groups: o.roomgroups || {} };
}
export function roomsSharing(id, groups) {
  const mine = new Set([...(groups[id] || []), id]);
  return new Set([...mine, ...Object.keys(groups).filter((k) => (groups[k] || []).some((r) => mine.has(r)))]);
}

export function parseIcsLinks(html) {
  const maps = { structural_group: new Map(), tutor: new Map(), room: new Map() };
  const ambiguous = new Set();
  for (const m of html.matchAll(/href="(\/[a-z]{2}\/ics\/[^/"]+\/(structural_group|tutor|room)\/\d+\.ics)"\s*>\s*Copier ce lien - ([^<]+?)\s*</g)) {
    const [, href, kind, raw] = m;
    const name = decodeEntities(raw);
    const map = maps[kind];
    const tag = `${kind}|${name}`;
    if (map.has(name) || ambiguous.has(tag)) {
      map.delete(name);
      ambiguous.add(tag);
      continue;
    }
    map.set(name, FLOP_BASE + href);
  }
  return { groups: maps.structural_group, tutors: maps.tutor, rooms: maps.room };
}

export const foldSearch = (s) => s.normalize("NFD").replace(/\p{M}+/gu, "").toLowerCase().trim();
