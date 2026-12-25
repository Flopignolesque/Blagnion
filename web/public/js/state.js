export const state = {
  releve: null,
  fetchedAt: null,
  fresh: new Set(),
  dist: {},
  distLoading: false,
  tab: "accueil",
  stack: [],
  busy: false,
  error: null,
  offline: false,
  netDown: false,
  hasSealed: false,
  keep: false,
  login: false,
  simNotes: {},
  simTried: new Set(),
  simOverReal: new Set(),
};

let renderFn = () => {};
let waiting = false;
let sliding = null;
export const setRender = (fn) => (renderFn = fn);
export const rerender = () => {
  waiting = false;
  renderFn();
};

const handsBusy = () => sliding != null || !!document.activeElement?.matches("#app input:not([type=checkbox]):not([type=range]), #app select");
export function rerenderLater() {
  if (handsBusy()) waiting = true;
  else rerender();
}
const settle = () => waiting && !handsBusy() && rerender();
if (typeof document !== "undefined") {
  document.addEventListener("focusout", () => setTimeout(settle));
  document.addEventListener("change", (e) => e.target.matches("#app select") && e.target.blur(), true);
  document.addEventListener("input", (e) => {
    if (e.target.type !== "range") return;
    clearTimeout(sliding);
    sliding = setTimeout(() => {
      sliding = null;
      settle();
    }, 800);
  });
}

export const num = (s) => {
  if (s == null) return null;
  const n = parseFloat(String(s).replace(",", "."));
  return Number.isFinite(n) ? n : null;
};
export const isPending = (x) => String(x ?? "").trim().toUpperCase() === "ATT";
export const isExcused = (x) => String(x ?? "").trim().toUpperCase() === "EXC";
export const isReal = (x) => x != null && !["", "~", "-", "NA", "ATT"].includes(String(x).trim().toUpperCase());

export function fmt(x) {
  const n = typeof x === "number" ? x : num(x);
  if (n == null) return isReal(x) ? String(x) : "–";
  return n.toFixed(2).replace(/0+$/, "").replace(/\.$/, "").replace(".", ",");
}

export function fmtDate(d) {
  const m = String(d || "").match(/^(\d{4})-(\d{2})-(\d{2})/);
  return m ? `${m[3]}/${m[2]}` : "";
}

export function fmtDay(d) {
  const m = String(d || "").match(/^(\d{4})-(\d{2})-(\d{2})/);
  if (!m) return d || "";
  const dt = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  return dt.toLocaleDateString("fr-FR", { weekday: "long", day: "numeric", month: "long" });
}

export function grade(n) {
  if (n == null) return "none";
  if (n >= 14) return "high";
  if (n >= 10) return "ok";
  if (n >= 8) return "warn";
  return "low";
}

const DAY = 864e5;
const midnight = (ms) => new Date(ms).setHours(0, 0, 0, 0);
export function stamp(ms, now = Date.now()) {
  const d = new Date(ms);
  const days = Math.round((midnight(now) - midnight(ms)) / DAY);
  const day =
    days <= 0 ? "aujourd'hui" : days === 1 ? "hier" : days < 7 ? d.toLocaleDateString("fr-FR", { weekday: "long" }) : "le " + d.toLocaleDateString("fr-FR", { day: "numeric", month: "long" }).replace(/^1 /, "1er ");
  return `${day} à ${d.getHours()}h${String(d.getMinutes()).padStart(2, "0")}`;
}

export const plural = (n, one, many) => `${n} ${n > 1 ? many : one}`;

const semName = (titre) => {
  const t = String(titre).replace(/bachelor universitaire de technologie/i, "BUT").replace(/\s+/g, " ").trim();
  const m = t.match(/^(.+?)[\s,-]*semestre\s+(\d+)(.*)$/i);
  return m ? `Semestre ${m[2]} · ${m[1]}${m[3]}` : t;
};

export function semNames(sems) {
  const short = new Map((sems || []).map((s) => [s.id, semName(s.titre)]));
  const all = [...short.values()];
  const twice = (name) => all.indexOf(name) !== all.lastIndexOf(name);
  return new Map(
    (sems || []).map((s) => {
      const name = short.get(s.id);
      const year = /^\d{4}$/.test(s.annee || "") ? `${s.annee}-${Number(s.annee) + 1}` : s.annee;
      return [s.id, twice(name) && year ? `${name} (${year})` : name];
    }),
  );
}

export function notesCount(m) {
  const excused = m.evals.filter((e) => isExcused(e.note && e.note.value)).length;
  const total = m.evals.length - excused;
  const graded = m.evals.filter((e) => e.note && isReal(e.note.value) && !isExcused(e.note.value)).length;
  if (total === 0) return excused ? "Absence excusée" : "Aucune évaluation";
  if (graded === 0) return "Pas encore de note";
  return graded === total ? plural(total, "note", "notes") : `${plural(graded, "note", "notes")} sur ${total}`;
}

export const actions = {
  go: () => {},
  back: () => {},
  refresh: async () => {},
  loadDist: async () => {},
};

export const registry = { settings: [], views: {} };
