// Moteur des moyennes, portage de app/.../data/Simulation.kt (mêmes règles, mêmes tests).
//
// Règles (BUT, ScoDoc) :
// - module dans une UE = Σ note × coef × poids de l'éval dans cette UE / Σ coef × poids,
//   sur les évals ayant une note (ABS = 0, EXC/ATT ne comptent pas) ;
// - rattrapage : remplace la moyenne du module s'il est meilleur ; session 2 : la remplace toujours ;
//   éval bonus : points ajoutés selon le poids dans l'UE ;
// - UE = Σ moyenne du module dans l'UE × coef / Σ coef, + bonus − malus, bornée à [0, 20] ;
// - générale = moyenne des UE pondérée par leurs ECTS (moyenne simple si un ECTS manque).
// Le relevé ne montre pas tout : le résultat est calé sur les moyennes de ScoDoc, plus l'effet des notes simulées.

export const NORMALE = 0;
export const RATTRAPAGE = 1;
export const SESSION2 = 2;
export const BONUS = 3;

const toD = (x) => {
  if (x == null) return null;
  const n = parseFloat(String(x).replace(",", ".").trim());
  return Number.isFinite(n) ? n : null;
};
const clamp = (x) => Math.min(20, Math.max(0, x));

/** Note saisie (chiffre, ABS, EXC…), par opposition à « pas encore saisie » (~, -, NA, ATT). */
export function hasNote(e) {
  const v = e.note && e.note.value;
  if (v == null) return false;
  const t = String(v).trim().toUpperCase();
  return t !== "" && !["~", "-", "NA", "ATT"].includes(t);
}

const poidsIn = (e, ue) => (e.poids ? e.poids[ue] ?? 0 : 1);
const coefOf = (e) => (e.coef == null ? 1 : e.coef);
const typeOf = (e) => e.type ?? NORMALE;
const inTime = (e, until) => until == null || (e.date != null && String(e.date).slice(0, 10) <= until);

/** Note qui entre dans les moyennes : simulée, sinon réelle ; ABS compte 0. */
function noteOf(e, notes) {
  if (Object.prototype.hasOwnProperty.call(notes, e.key)) return notes[e.key];
  if (!hasNote(e)) return null;
  const n = toD(e.note.value);
  if (n != null) return n;
  return String(e.note.value).trim().toUpperCase() === "ABS" ? 0 : null;
}

/** « R1.2 » < « R1.10 » : les nombres sont comparés comme des nombres, le reste sans casse. */
export function naturalCompare(a, b) {
  const ta = String(a).match(/\d+|\D+/g) || [];
  const tb = String(b).match(/\d+|\D+/g) || [];
  for (let i = 0; i < Math.min(ta.length, tb.length); i++) {
    const x = ta[i];
    const y = tb[i];
    let c;
    if (/^\d/.test(x) && /^\d/.test(y)) {
      const xs = x.replace(/^0+/, "");
      const ys = y.replace(/^0+/, "");
      c = xs.length - ys.length || (xs < ys ? -1 : xs > ys ? 1 : 0);
    } else {
      const xl = x.toLowerCase();
      const yl = y.toLowerCase();
      c = xl < yl ? -1 : xl > yl ? 1 : 0;
    }
    if (c !== 0) return c;
  }
  return ta.length - tb.length;
}

/** Ordre des matières : ressources (R1.01, R1.02… R1.10) puis SAÉ. */
export const moduleOrder = (a, b) => Number(!!a.sae) - Number(!!b.sae) || naturalCompare(a.code, b.code);

const moduleByCode = (r, code) => (r.modules || []).find((m) => m.code === code) || null;

/** UE où le module compte (coef > 0). */
const countingUes = (r, code) =>
  (r.ues || []).filter((u) => (u.modules || []).some((x) => x.code === code && (x.coef || 0) > 0)).map((u) => u.code);

/** Évals normales pas encore notées qui comptent dans au moins une UE, par matière. */
export function pending(r) {
  return [...(r.modules || [])].sort(moduleOrder).flatMap((m) => {
    const ues = countingUes(r, m.code);
    return (m.evals || [])
      .filter((e) => typeOf(e) === NORMALE && !hasNote(e) && coefOf(e) > 0 && ues.some((u) => poidsIn(e, u) > 0))
      .map((e) => ({ module: m, eval: e }));
  });
}

function moduleInUe(m, ue, notes, until) {
  let sum = 0;
  let w = 0;
  for (const e of m.evals || []) {
    if (typeOf(e) !== NORMALE || !inTime(e, until)) continue;
    const c = coefOf(e) * poidsIn(e, ue);
    if (c <= 0) continue;
    const n = noteOf(e, notes);
    if (n == null) continue;
    sum += clamp(n) * c;
    w += c;
  }
  let avg = w > 0 ? sum / w : null;
  const special = (m.evals || []).filter((e) => typeOf(e) !== NORMALE && inTime(e, until));
  const rats = special.filter((e) => typeOf(e) === RATTRAPAGE).map((e) => noteOf(e, notes)).filter((n) => n != null);
  if (rats.length) {
    const rat = Math.max(...rats);
    if (avg == null || rat > avg) avg = clamp(rat);
  }
  const s2 = special.filter((e) => typeOf(e) === SESSION2).map((e) => noteOf(e, notes)).filter((n) => n != null);
  if (s2.length) avg = clamp(s2[s2.length - 1]);
  const bonus = special.filter((e) => typeOf(e) === BONUS).reduce((s, e) => s + (noteOf(e, notes) ?? 0) * poidsIn(e, ue), 0);
  return avg == null ? null : clamp(avg + bonus);
}

function plainModule(m, notes, until) {
  let sum = 0;
  let w = 0;
  for (const e of m.evals || []) {
    if (typeOf(e) !== NORMALE || !inTime(e, until)) continue;
    const n = noteOf(e, notes);
    if (n == null) continue;
    const c = coefOf(e);
    if (c <= 0) continue;
    sum += clamp(n) * c;
    w += c;
  }
  return w > 0 ? sum / w : null;
}

function own(r, notes, until) {
  const modules = {};
  for (const m of r.modules || []) modules[m.code] = plainModule(m, notes, until);
  const ues = {};
  for (const ue of r.ues || []) {
    let sum = 0;
    let w = 0;
    for (const um of ue.modules || []) {
      const c = um.coef || 0;
      if (c <= 0) continue;
      const m = moduleByCode(r, um.code);
      const avg = m ? moduleInUe(m, ue.code, notes, until) : until == null ? um.moyenne : null;
      if (avg == null) continue;
      sum += avg * c;
      w += c;
    }
    ues[ue.code] = w > 0 ? clamp(sum / w + (toD(ue.bonus) ?? 0) - (toD(ue.malus) ?? 0)) : null;
  }
  return { modules, ues, general: general(r, ues) };
}

const official = (n) => (n ? toD(n.value) : null);

function anchor(r, sim, real) {
  const ues = {};
  const realUes = {};
  for (const ue of r.ues || []) {
    const off = official(ue.moyenne);
    const s = sim.ues[ue.code];
    const b = real.ues[ue.code];
    realUes[ue.code] = off ?? b;
    if (off == null) ues[ue.code] = s;
    else if (s != null && b != null) ues[ue.code] = clamp(off + s - b);
    else ues[ue.code] = s ?? off;
  }
  const off = official(r.moyenne);
  const g = general(r, ues);
  const g0 = general(r, realUes);
  const gen = off != null && g != null && g0 != null ? clamp(off + g - g0) : g ?? off;
  return { modules: sim.modules, ues, general: gen };
}

function general(r, ueAvg) {
  const present = (r.ues || []).filter((u) => ueAvg[u.code] != null);
  if (!present.length) return null;
  const ects = present.map((u) => u.ectsTotal);
  if (ects.every((x) => x != null && x > 0)) {
    return present.reduce((s, u, i) => s + ueAvg[u.code] * ects[i], 0) / ects.reduce((a, b) => a + b, 0);
  }
  return present.reduce((s, u) => s + ueAvg[u.code], 0) / present.length;
}

/**
 * Toutes les moyennes : { modules, ues, general }.
 * notes : notes simulées par clé d'éval. until : date ISO, seules les évals jusqu'à ce jour (sans calage).
 * calibrate : caler sur les moyennes de ScoDoc (false = calcul du site seul).
 */
export function compute(r, notes = {}, { until = null, calibrate = true } = {}) {
  const sim = own(r, notes, until);
  if (until != null || !calibrate) return sim;
  return anchor(r, sim, Object.keys(notes).length ? own(r, {}, null) : sim);
}

function fillPending(r, notes, x) {
  const out = { ...notes };
  for (const p of pending(r)) out[p.eval.key] = x;
  return out;
}

/**
 * Note uniforme minimale sur toutes les évals restantes pour atteindre la cible.
 * target : { kind: "general", value } | { kind: "ue", code, value } | { kind: "allUes", value = 10 }.
 * Réponse : { kind: "atLeast", note } | { kind: "safe" } | { kind: "impossible", note: number|null }.
 */
export function solve(r, notes, target) {
  const lo = compute(r, fillPending(r, notes, 0));
  const hi = compute(r, fillPending(r, notes, 20));
  const one = (g0, g20, t) => {
    if (g0 == null || g20 == null) return { kind: "impossible", note: null };
    if (g0 >= t - 1e-9) return { kind: "safe" };
    const slope = g20 - g0;
    if (slope <= 1e-12) return { kind: "impossible", note: null };
    const x = ((t - g0) / slope) * 20;
    const rounded = Math.ceil(x * 100 - 1e-6) / 100;
    return x > 20 + 1e-9 ? { kind: "impossible", note: rounded } : { kind: "atLeast", note: clamp(rounded) };
  };
  if (target.kind === "general") return one(lo.general, hi.general, target.value);
  if (target.kind === "ue") return one(lo.ues[target.code], hi.ues[target.code], target.value);
  const value = target.value ?? 10;
  const needs = (r.ues || [])
    .filter((u) => lo.ues[u.code] != null || hi.ues[u.code] != null)
    .map((u) => one(lo.ues[u.code], hi.ues[u.code], value));
  if (!needs.length) return { kind: "impossible", note: null };
  const imp = needs.filter((n) => n.kind === "impossible");
  if (imp.length) {
    const notes2 = imp.map((n) => n.note).filter((n) => n != null);
    return { kind: "impossible", note: notes2.length ? Math.max(...notes2) : null };
  }
  if (needs.every((n) => n.kind === "safe")) return { kind: "safe" };
  return { kind: "atLeast", note: Math.max(...needs.filter((n) => n.kind === "atLeast").map((n) => n.note)) };
}

/**
 * Poids de chaque éval restante : de combien bouge la générale (et chaque UE) pour 1 point sur cette éval,
 * les autres évals restantes posées à 10 (ou à leur note simulée). { [key]: { general, ues: { [ue]: number } } }
 */
export function weights(r, notes) {
  const base = {};
  for (const p of pending(r)) base[p.eval.key] = notes[p.eval.key] ?? 10;
  for (const [k, v] of Object.entries(notes)) if (!(k in base)) base[k] = v;
  const ref = compute(r, base);
  const out = {};
  for (const p of pending(r)) {
    const k = p.eval.key;
    const cur = base[k] ?? 10;
    const step = cur <= 19 ? 1 : -1;
    const moved = compute(r, { ...base, [k]: cur + step });
    const g = ref.general != null && moved.general != null ? (moved.general - ref.general) / step : 0;
    const ues = {};
    for (const ue of r.ues || []) {
      const a = ref.ues[ue.code];
      const b = moved.ues[ue.code];
      ues[ue.code] = a != null && b != null ? (b - a) / step : 0;
    }
    out[k] = { general: g, ues };
  }
  return out;
}

/** Scénarios « en 1 tap » : "catastrophe" | "habituel" | "promo" | "top". */
export function scenario(r, s) {
  const real = compute(r);
  const out = {};
  for (const p of pending(r)) {
    let v;
    if (s === "catastrophe") v = 6;
    else if (s === "top") v = 16;
    else if (s === "habituel") v = real.modules[p.module.code] ?? real.general ?? 10;
    else {
      const promo = (p.module.evals || []).filter(hasNote).map((e) => toD(e.note.moy)).filter((x) => x != null);
      v = promo.length ? promo.reduce((a, b) => a + b, 0) / promo.length : 10;
    }
    out[p.eval.key] = Math.round(v * 2) / 2;
  }
  return out;
}
