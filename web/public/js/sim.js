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

export function hasNote(e) {
  const v = e.note && e.note.value;
  if (v == null) return false;
  const t = String(v).trim().toUpperCase();
  return t !== "" && !["~", "-", "NA", "ATT"].includes(t);
}

const poidsIn = (e, ue) => (e.poids ? e.poids[ue] ?? 0 : 1);
const coefOf = (e) => (e.coef == null ? 1 : e.coef);
const typeOf = (e) => e.type ?? NORMALE;

export const isAbsent = (e) => String(e.note?.value ?? "").trim().toUpperCase() === "ABS";

export function realNote(e) {
  if (!hasNote(e)) return null;
  return isAbsent(e) ? 0 : toD(e.note.value);
}

function noteOf(e, notes) {
  if (Object.prototype.hasOwnProperty.call(notes, e.key)) return notes[e.key];
  return realNote(e);
}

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

export const moduleOrder = (a, b) => Number(!!a.sae) - Number(!!b.sae) || naturalCompare(a.code, b.code);

const moduleByCode = (r, code) => (r.modules || []).find((m) => m.code === code) || null;

const countingUes = (r, code) =>
  (r.ues || []).filter((u) => (u.modules || []).some((x) => x.code === code && (x.coef || 0) > 0)).map((u) => u.code);

export const countsIn = (r, p, ue) => poidsIn(p.eval, ue) > 0 && countingUes(r, p.module.code).includes(ue);

export const isUnder = (avg, goal) => avg != null && avg < goal - 1e-9;

export function pending(r) {
  return [...(r.modules || [])].sort(moduleOrder).flatMap((m) => {
    const ues = countingUes(r, m.code);
    return (m.evals || [])
      .filter((e) => typeOf(e) === NORMALE && !hasNote(e) && coefOf(e) > 0 && ues.some((u) => poidsIn(e, u) > 0))
      .map((e) => ({ module: m, eval: e }));
  });
}

function moduleInUe(m, ue, notes) {
  let sum = 0;
  let w = 0;
  for (const e of m.evals || []) {
    if (typeOf(e) !== NORMALE) continue;
    const c = coefOf(e) * poidsIn(e, ue);
    if (c <= 0) continue;
    const n = noteOf(e, notes);
    if (n == null) continue;
    sum += clamp(n) * c;
    w += c;
  }
  let avg = w > 0 ? sum / w : null;
  const special = (m.evals || []).filter((e) => typeOf(e) !== NORMALE);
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

function plainModule(m, notes) {
  let sum = 0;
  let w = 0;
  for (const e of m.evals || []) {
    if (typeOf(e) !== NORMALE) continue;
    const n = noteOf(e, notes);
    if (n == null) continue;
    const c = coefOf(e);
    if (c <= 0) continue;
    sum += clamp(n) * c;
    w += c;
  }
  return w > 0 ? sum / w : null;
}

function own(r, notes) {
  const modules = {};
  for (const m of r.modules || []) modules[m.code] = plainModule(m, notes);
  const ues = {};
  for (const ue of r.ues || []) {
    let sum = 0;
    let w = 0;
    for (const um of ue.modules || []) {
      const c = um.coef || 0;
      if (c <= 0) continue;
      const m = moduleByCode(r, um.code);
      const avg = m ? moduleInUe(m, ue.code, notes) : um.moyenne;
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

export function compute(r, notes = {}, { calibrate = true } = {}) {
  const sim = own(r, notes);
  if (!calibrate) return sim;
  return anchor(r, sim, Object.keys(notes).length ? own(r, {}) : sim);
}

export const open = (r, notes) => pending(r).filter((p) => !(p.eval.key in notes));

const MAX_CENTS = 2000;

export function solve(r, notes, target) {
  const free = open(r, notes).map((p) => p.eval.key);
  const real = own(r, {});
  const results = new Map();
  const at = (cents) => {
    if (!results.has(cents)) results.set(cents, anchor(r, own(r, { ...notes, ...Object.fromEntries(free.map((k) => [k, cents / 100])) }), real));
    return results.get(cents);
  };
  const one = (t, value) => {
    const g0 = value(at(0));
    const g20 = value(at(MAX_CENTS));
    if (g0 == null || g20 == null) return { kind: "nothing" };
    if (g0 >= t - 1e-9) return { kind: "safe" };
    if (g20 < t - 1e-9) {
      const slope = g20 - (value(at(MAX_CENTS - 100)) ?? g20);
      return { kind: "impossible", note: slope <= 1e-9 ? null : Math.ceil((20 + (t - g20) / slope) * 100 - 1e-6) / 100 };
    }
    let below = 0;
    let above = MAX_CENTS;
    while (above - below > 1) {
      const mid = Math.trunc((below + above) / 2);
      if ((value(at(mid)) ?? 0) >= t - 1e-9) above = mid;
      else below = mid;
    }
    return { kind: "atLeast", note: above / 100 };
  };
  if (target.kind === "general") return one(target.value, (x) => x.general);
  if (target.kind === "ue") return one(target.value, (x) => x.ues[target.code]);
  const needs = (r.ues || []).map((u) => one(target.value ?? 10, (x) => x.ues[u.code])).filter((n) => n.kind !== "nothing");
  if (!needs.length) return { kind: "nothing" };
  const out = needs.filter((n) => n.kind === "impossible");
  if (out.length) return { kind: "impossible", note: out.some((n) => n.note == null) ? null : Math.max(...out.map((n) => n.note)) };
  if (needs.every((n) => n.kind === "safe")) return { kind: "safe" };
  return { kind: "atLeast", note: Math.max(...needs.filter((n) => n.kind === "atLeast").map((n) => n.note)) };
}

export function hardestUe(r, notes, value) {
  const needs = (r.ues || []).map((u) => ({ code: u.code, need: solve(r, notes, { kind: "ue", code: u.code, value }) })).filter((x) => x.need.kind === "atLeast" || x.need.kind === "impossible");
  const weight = (n) => n.note ?? Infinity;
  return needs.reduce((a, b) => (a == null || weight(b.need) > weight(a.need) ? b : a), null)?.code ?? null;
}

export function weights(r, notes) {
  const base = {};
  for (const p of pending(r)) base[p.eval.key] = notes[p.eval.key] ?? 10;
  for (const [k, v] of Object.entries(notes)) if (!(k in base)) base[k] = v;
  const real = own(r, {});
  const ref = anchor(r, own(r, base), real);
  const out = {};
  for (const p of pending(r)) {
    const k = p.eval.key;
    const cur = base[k] ?? 10;
    const step = cur <= 19 ? 1 : -1;
    const moved = anchor(r, own(r, { ...base, [k]: cur + step }), real);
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
