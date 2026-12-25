import { el, mount } from "./dom.js";
import { compute, countsIn, hardestUe, isAbsent, isUnder, open as openOf, pending as pendingOf, realNote, solve, weights } from "./sim.js";
import { actions, fmt, fmtDate, grade, num, state } from "./state.js";

export const signed = (d) => (d >= 0 ? "+" : "−") + fmt(Math.abs(d));

export function deltaText(main, base) {
  if (main == null || base == null) return "Pas encore de note";
  const d = main - base;
  if (Math.abs(d) < 0.005) return `= tes notes actuelles (${fmt(base)})`;
  return `${d > 0 ? "▲" : "▼"} ${signed(d)} par rapport à maintenant (${fmt(base)})`;
}

export function verdict(ueValues) {
  if (!ueValues.length) return "Pas encore assez de notes pour un verdict.";
  const failing = ueValues.filter((v) => isUnder(v, 10)).length;
  return failing === 0 ? "Toutes les UE notées sont au-dessus de 10." : `${failing} UE sous 10 dans ce scénario.`;
}

export function needText(need, { done = false, inUe = false } = {}) {
  if (need.kind === "safe") return done ? "C'est bon avec ces notes" : "Déjà assuré, même avec 0 partout";
  if (need.kind === "nothing") return inUe ? "Pas encore d'évaluation dans cette UE" : "Pas encore d'évaluation ce semestre";
  if (need.kind === "atLeast") return "À avoir en moyenne sur ce qui reste";
  if (need.note != null) return `Impossible\u00A0: il faudrait ${fmt(need.note)}/20`;
  return done ? "Pas atteint avec ces notes" : "Impossible avec les évals qui restent";
}

export function partialData(r, focus) {
  const official = focus ? num(((r.ues || []).find((u) => u.code === focus) || {}).moyenne?.value) : num(r.moyenne && r.moyenne.value);
  const own = compute(r, {}, { calibrate: false });
  const ownBase = focus ? own.ues[focus] : own.general;
  return official != null && ownBase != null && Math.abs(official - ownBase) > 0.05;
}

const effort = (need) => (need <= 10 ? "ok" : need <= 14 ? "warn" : "low");
const half = (v) => Math.round(v * 2) / 2;
const ueColor = (v) => (v == null ? "none" : v >= 10 ? "ok" : v >= 8 ? "warn" : "low");

let target = null;

function put(key, value, overReal) {
  state.simNotes[key] = value;
  state.simTried.delete(key);
  if (overReal) state.simOverReal.add(key);
}
function remove(keys) {
  for (const k of keys) {
    delete state.simNotes[k];
    state.simTried.delete(k);
    state.simOverReal.delete(k);
  }
}
export const forgetSimulated = () => remove(Object.keys(state.simNotes));
export function keepSimulated(r) {
  const graded = new Set((r.modules || []).flatMap((m) => m.evals.filter((e) => realNote(e) != null).map((e) => e.key)));
  remove(Object.keys(state.simNotes).filter((k) => graded.has(k) && !state.simOverReal.has(k)));
}
function tryOut(keys, value) {
  remove([...state.simTried]);
  for (const k of keys) {
    state.simNotes[k] = value;
    state.simTried.add(k);
  }
}
const typedNotes = () => Object.fromEntries(Object.entries(state.simNotes).filter(([k]) => !state.simTried.has(k)));

function slider(value, label, onInput) {
  return el("input", {
    type: "range", min: 0, max: 20, step: 0.5, value: String(value), "aria-label": label,
    on: { input: (ev) => onInput(Number(ev.target.value)) },
  });
}

function evalCard(m, e, realValue, onChange) {
  const val = el("span", { class: "sim-val" });
  const meta = el("span", { class: "meta" });
  const clearBtn = el("button", { class: "icon-btn", type: "button", "aria-label": "Effacer", text: "✕" });
  const card = el(
    "div",
    { class: "card sim-eval" + (realValue != null ? " is-graded" : ""), "data-k": e.key },
    el(
      "div",
      { class: "sim-eval-top" },
      el("span", { class: "row-main" }, el("span", { class: "row-title", text: `${m.code} · ${e.desc || "Évaluation"}` }), meta),
      val,
      clearBtn,
    ),
  );
  const range = slider(state.simNotes[e.key] ?? realValue ?? 10, `Note simulée\u00A0: ${m.code} ${e.desc || ""}`, (v) => {
    put(e.key, half(v), realValue != null);
    onChange();
  });
  card.appendChild(range);
  clearBtn.addEventListener("click", () => {
    remove([e.key]);
    onChange();
  });
  card.refresh = (impact) => {
    const v = state.simNotes[e.key];
    const shown = v ?? realValue;
    val.textContent = shown == null ? "—" : fmt(shown);
    val.className = "sim-val g-" + (v != null ? grade(v) : "none");
    card.classList.toggle("is-set", v != null);
    clearBtn.hidden = v == null;
    if (v == null) range.value = String(realValue ?? 10);
    meta.textContent = [fmtDate(e.date), e.coef != null ? "coef " + fmt(e.coef) : null, realValue != null ? (isAbsent(e) ? "réel ABS (compte comme 0)" : "réel " + fmt(realValue)) : null, impact]
      .filter(Boolean)
      .join(" · ");
  };
  return card;
}

function top(r, f, clear) {
  return el(
    "header",
    { class: "detail-head" },
    el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => actions.back() } }),
    el("div", { class: "block-head" }, el("h1", { class: "page-title", text: f ? `Simulateur · ${f}` : "Simulateur" }), clear),
    r.titreSemestre ? el("p", { class: "meta", text: r.titreSemestre }) : null,
  );
}

export function simulatorScreen(v = {}) {
  const r = state.releve;
  if (!(r.ues || []).length) {
    return el("main", { class: "screen simulator" }, top(r, null, null), el("p", { class: "card info", text: "ScoDoc ne donne aucune UE pour ce semestre\u00A0: il n'y a pas de moyenne à simuler." }));
  }
  const known = (c) => !!c && r.ues.some((u) => u.code === c);
  if (!("focus" in v)) v.focus = v.ue;
  if (!known(v.focus)) v.focus = null;
  const f = v.focus;
  const pend = pendingOf(r);
  const real = compute(r);
  const partial = partialData(r, f);
  if (target == null) target = Math.min(18, Math.max(10, Math.ceil(real.general ?? 10)));

  const clear = el("button", {
    class: "btn ghost sim-clear", type: "button", text: "Effacer",
    on: { click: () => confirm("Effacer toutes tes notes simulées\u00A0?") && (remove(mine()), actions.rerender()) },
  });
  const head = el("section", { class: "card sim-headcard" });
  const goals = el("section", { class: "card sim-goals" });
  const counts = (p, ue) => ue == null || countsIn(r, p, ue);
  const here = new Set((r.modules || []).flatMap((m) => m.evals.map((e) => e.key)));
  const mine = () => Object.keys(state.simNotes).filter((k) => here.has(k));
  const shown = pend.filter((p) => counts(p, f));
  const cards = [];
  const update = () => {
    const notes = state.simNotes;
    const sim = compute(r, notes);
    const w = weights(r, notes);
    clear.hidden = !mine().length;
    renderHead(head, r, real, sim, f, partial);
    renderGoals(goals, r, sim, f, (ue) => openOf(r, typedNotes()).filter((p) => counts(p, ue)).map((p) => p.eval.key));
    for (const c of cards) {
      if (c.graded) c.card.refresh(null);
      else {
        const x = w[c.key];
        const weight = f ? (x && x.ues[f]) ?? 0 : (x && x.general) ?? 0;
        c.card.refresh(`1 point ici = ${signed(weight)} sur ${f ? "l'" + f : "la générale"}`);
      }
    }
    const changed = gradedList.filter((g) => g.e.key in notes).length;
    if (gradedSub) gradedSub.textContent = changed > 0 ? `${changed} note${changed > 1 ? "s" : ""} modifiée${changed > 1 ? "s" : ""}` : "Change une note déjà reçue pour voir ce que ça aurait donné";
    if (resetReal) resetReal.hidden = changed === 0;
  };

  const pendCards = shown.map((p) => {
    const card = evalCard(p.module, p.eval, null, update);
    cards.push({ key: p.eval.key, card });
    return card;
  });

  const focusUe = f ? r.ues.find((u) => u.code === f) : null;
  const gradedList = (r.modules || [])
    .filter((m) => !focusUe || (focusUe.modules || []).some((x) => x.code === m.code && (x.coef || 0) > 0))
    .flatMap((m) => (m.evals || []).map((e) => ({ m, e, real: realNote(e) })).filter((g) => g.real != null))
    .sort((a, b) => String(b.e.date || "").localeCompare(String(a.e.date || "")));
  let gradedSub = null;
  let resetReal = null;
  let gradedBlock = null;
  if (gradedList.length) {
    gradedSub = el("span", { class: "meta" });
    resetReal = el("button", {
      class: "btn ghost", type: "button", text: "Remettre les vraies notes",
      on: { click: () => (remove(gradedList.map((g) => g.e.key)), actions.rerender()) },
    });
    const gradedCards = gradedList.map((g) => {
      const card = evalCard(g.m, g.e, g.real, update);
      cards.push({ key: g.e.key, card, graded: true });
      return card;
    });
    gradedBlock = el(
      "details",
      { class: "sim-graded", open: !!v.gradedOpen, on: { toggle: (ev) => (v.gradedOpen = ev.target.open) } },
      el("summary", {}, el("h2", { text: `Et si j'avais eu… (${gradedList.length} note${gradedList.length > 1 ? "s reçues" : " reçue"})` }), gradedSub),
      resetReal,
      gradedCards,
    );
  }

  const empty = !(r.modules || []).some((m) => (m.evals || []).length);
  const screen = el(
    "main",
    { class: "screen simulator" },
    top(r, f, clear),
    head,
    r.ues.length > 1
      ? el(
          "div",
          { class: "chips", role: "tablist", "aria-label": "Portée" },
          [{ k: "all", label: "Tout le semestre", code: null }, ...r.ues.map((u) => ({ k: u.code, label: u.code, code: u.code }))].map((c) =>
            el("button", {
              class: "chip sim-chip", type: "button", role: "tab", "data-k": c.k, "aria-selected": String(f === c.code), text: c.label,
              on: { click: () => { v.focus = c.code; actions.rerender(); } },
            }),
          ),
        )
      : null,
    empty
      ? el("p", { class: "card info", text: "ScoDoc n'a encore aucune évaluation pour ce semestre. Le simulateur servira dès qu'un prof en ajoutera une." })
      : [
          el("h2", { text: "Objectifs" }),
          goals,
          el("h2", { text: shown.length ? "Évals restantes · par matière" : "Évals restantes" }),
          shown.length
            ? pendCards
            : el("p", {
                class: "card info",
                text: pend.length ? "Aucune éval restante dans cette UE." : "Toutes les évaluations présentes sur ScoDoc sont notées. Si un prof en ajoute une, elle apparaîtra ici.",
              }),
          gradedBlock,
        ],
    el("p", {
      class: "meta sim-foot",
      text:
        "Calcul\u00A0: moyenne de chaque matière pondérée par les coefs des évals, puis UE pondérées par les coefs de l'UE (+ bonus − malus), " +
        "puis moyenne générale pondérée par les ECTS. Une ABS compte comme 0, une EXC ne compte pas. Seule la moyenne affichée par ScoDoc fait foi.",
    }),
  );
  update();
  return screen;
}

function renderHead(node, r, real, sim, f, partial) {
  const main = f ? sim.ues[f] : sim.general;
  const base = f ? real.ues[f] : real.general;
  const d = main != null && base != null ? main - base : null;
  mount(
    node,
    el(
      "div",
      { class: "sim-top" },
      el(
        "div",
        { class: "row-main" },
        el("span", { class: "meta", text: f ? `Moyenne simulée · ${f}` : "Moyenne générale simulée" }),
        el("span", { class: "sim-delta " + (d == null || Math.abs(d) < 0.005 ? "" : d > 0 ? "up" : "down"), text: deltaText(main, base) }),
      ),
      el("strong", { class: "sim-main g-" + grade(main), text: main == null ? "—" : fmt(main) }),
    ),
    el(
      "div",
      { class: "sim-ues" },
      r.ues.map((u) => {
        const x = sim.ues[u.code];
        return el("span", { class: "sim-ue u-" + ueColor(x) + (f === u.code ? " is-focus" : "") }, el("span", { class: "meta", text: u.code }), el("strong", { text: x == null ? "—" : fmt(x) }));
      }),
    ),
    el("p", { class: "sim-verdict", text: verdict(r.ues.map((u) => sim.ues[u.code]).filter((x) => x != null)) }),
    partial
      ? el("p", {
          class: "meta sim-partial",
          text: "Une partie des notes n'est pas encore visible dans ton relevé\u00A0: la simulation part des moyennes de ScoDoc, l'effet des notes simulées reste une estimation.",
        })
      : null,
  );
}

function needRow(label, need, note, done, inUe, onApply) {
  const text = need.kind === "atLeast" && note ? null : needText(need, { done, inUe });
  return el(
    "div",
    { class: "need" },
    el("span", { class: "row-main" }, el("strong", { text: label }), text ? el("span", { class: "meta need-" + need.kind, text }) : null, note ? el("span", { class: "meta", text: note }) : null),
    need.kind === "atLeast"
      ? [
          el("strong", { class: "need-n g-" + effort(need.note), text: fmt(need.note) }),
          el("button", { class: "btn ghost small", type: "button", text: "Tester", on: { click: () => onApply(need.note) } }),
        ]
      : null,
  );
}

function renderGoals(node, r, sim, f, free) {
  const typed = typedNotes();
  const n = free(f).length;
  const none = !free(null).length;
  const wrote = Object.keys(typed).length > 0;
  if (none && !wrote) return mount(node, el("p", { text: "Aucune évaluation à venir pour l'instant." }));
  const apply = (keys) => (x) => {
    tryOut(keys, x);
    actions.rerender();
  };
  const ueRow = (code) => needRow(`${code} ≥ 10`, solve(r, typed, { kind: "ue", code, value: 10 }), null, !free(code).length, true, apply(free(code)));
  const all = () => {
    const need = solve(r, typed, { kind: "allUes", value: 10 });
    const hardest = hardestUe(r, typed, 10);
    return needRow("Valider toutes les UE (≥ 10)", need, hardest && `${need.kind === "impossible" ? "L'UE qui bloque" : "L'UE qui demande le plus"}\u00A0: ${hardest}`, none, false, apply(free(null)));
  };
  const genRow = el("div");
  const drawGen = () =>
    mount(genRow, needRow(`Moyenne générale ≥ ${fmt(target)}`, solve(r, typed, { kind: "general", value: target }), "Une UE faible peut être compensée par les autres", none, false, apply(free(null))));
  drawGen();
  const say = n === 0 ? (wrote ? "Avec les notes que tu as mises" : "Plus d'évaluation à venir dans cette UE") : n === 1 ? "Note minimale à la dernière évaluation" : `Note minimale à chaque évaluation restante (${n})`;
  mount(
    node,
    n > 0 || f == null || sim.ues[f] != null ? el("p", { class: "meta", text: say }) : null,
    f == null ? all() : ueRow(f),
    r.ues.filter((u) => u.code !== f && isUnder(sim.ues[u.code], 10)).map((u) => ueRow(u.code)),
    genRow,
    el(
      "div",
      { class: "goal-range" },
      el("span", { class: "meta", text: "8" }),
      el("input", {
        type: "range", min: 8, max: 18, step: 0.5, value: String(target), "aria-label": "Moyenne générale visée",
        on: { input: (ev) => { target = Number(ev.target.value); drawGen(); } },
      }),
      el("span", { class: "meta", text: "18" }),
    ),
  );
}

export function simulatorButton(ue = null, title = "Simulateur", subtitle = "Joue avec tes notes pour simuler ta moyenne") {
  return el(
    "button",
    { class: "card sim-open", type: "button", on: { click: () => actions.go({ type: "simulateur", ue }) } },
    el("span", { class: "row-main" }, el("strong", { text: title }), el("span", { class: "meta", text: subtitle })),
    el("span", { class: "chev", "aria-hidden": "true", text: "›" }),
  );
}
