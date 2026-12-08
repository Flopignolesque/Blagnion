// Simulateur de moyennes (page dédiée), portage de ui/SimulatorScreen.kt : même mise en page, mêmes textes.
import { el, mount } from "./dom.js";
import { compute, hasNote, pending as pendingOf, scenario, solve, weights } from "./sim.js";
import { actions, fmt, fmtDate, grade, num, state } from "./state.js";

// ---------------------------------------------------------------------------
// Textes (purs, testés)
// ---------------------------------------------------------------------------

export const signed = (d) => (d >= 0 ? "+" : "−") + fmt(Math.abs(d));

export function deltaText(main, base) {
  if (main == null || base == null) return "Pas encore de note";
  const d = main - base;
  if (Math.abs(d) < 0.005) return `= tes notes actuelles (${fmt(base)})`;
  return `${d > 0 ? "▲" : "▼"} ${signed(d)} par rapport à maintenant (${fmt(base)})`;
}

export function verdict(ueValues) {
  if (!ueValues.length) return "Pas encore assez de notes pour un verdict.";
  const failing = ueValues.filter((v) => v < 10).length;
  if (failing === 0) return "✅ Toutes les UE notées sont au-dessus de 10.";
  return `⚠️ ${failing} UE sous 10 dans ce scénario.`;
}

export function needText(need) {
  if (need.kind === "safe") return "✅ Déjà assuré, même avec 0 partout";
  if (need.kind === "atLeast") return `Il te faut au moins ${fmt(need.note)} de moyenne sur ce qui reste`;
  return need.note != null ? `❌ Impossible : il faudrait ${fmt(need.note)}/20` : "❌ Impossible avec les évals qui restent";
}

/** Le relevé ne suffit pas à retrouver la moyenne de ScoDoc (notes pas encore publiées…) : l'effet simulé est une estimation. */
export function partialData(r, focus) {
  const official = focus ? num(((r.ues || []).find((u) => u.code === focus) || {}).moyenne?.value) : num(r.moyenne && r.moyenne.value);
  const own = compute(r, {}, { calibrate: false });
  const ownBase = focus ? own.ues[focus] : own.general;
  return official != null && ownBase != null && Math.abs(official - ownBase) > 0.05;
}

// ---------------------------------------------------------------------------
// Écran
// ---------------------------------------------------------------------------

const half = (v) => Math.round(v * 2) / 2;
const ueColor = (v) => (v == null ? "none" : v >= 10 ? "ok" : v >= 8 ? "warn" : "low");
const realNote = (e) => (hasNote(e) ? num(e.note.value) : null);

let target = null; // objectif de moyenne générale, gardé le temps de la visite

function notesOf() {
  if (!state.simNotes) state.simNotes = {};
  return state.simNotes;
}

function slider(value, label, onInput, cls = "") {
  return el("input", {
    type: "range", class: cls || null, min: 0, max: 20, step: 0.5, value: String(value), "aria-label": label,
    on: { input: (ev) => onInput(Number(ev.target.value)) },
  });
}

/** Carte d'une éval avec son curseur. realValue : note reçue (section « Et si j'avais eu… »). */
function evalCard(m, e, realValue, onChange) {
  const notes = notesOf();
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
  const range = slider(notes[e.key] ?? realValue ?? 10, `Note simulée : ${m.code} ${e.desc || ""}`, (v) => {
    notes[e.key] = half(v);
    onChange();
  });
  card.appendChild(range);
  clearBtn.addEventListener("click", () => {
    delete notes[e.key];
    onChange();
  });
  card.refresh = (impact) => {
    const v = notes[e.key];
    const shown = v ?? realValue;
    val.textContent = shown == null ? "—" : fmt(shown);
    val.className = "sim-val g-" + (v != null ? grade(v) : "none");
    card.classList.toggle("is-set", v != null);
    clearBtn.hidden = v == null;
    if (v == null) range.value = String(realValue ?? 10);
    meta.textContent = [fmtDate(e.date), e.coef != null ? "coef " + fmt(e.coef) : null, realValue != null ? "réel " + fmt(realValue) : null, impact]
      .filter(Boolean)
      .join(" · ");
  };
  return card;
}

export function simulatorScreen(v = {}) {
  const r = state.releve;
  const known = (c) => !!c && (r.ues || []).some((u) => u.code === c);
  if (!("focus" in v)) v.focus = known(v.ue) ? v.ue : null;
  if (!known(v.focus)) v.focus = null;
  const f = v.focus;
  const notes = notesOf();
  const pend = pendingOf(r);
  const real = compute(r);
  const partial = partialData(r, f);
  if (target == null) target = Math.min(18, Math.max(10, Math.ceil(real.general ?? 10)));

  const head = el("section", { class: "card sim-headcard" });
  const goals = el("section", { class: "card sim-goals" });
  const cards = [];
  const update = () => {
    const sim = compute(r, notes);
    const w = weights(r, notes);
    renderHead(head, r, real, sim, f, partial);
    renderGoals(goals, r, notes, pend, sim, f, update);
    for (const c of cards) {
      if (c.graded) c.card.refresh(null);
      else {
        const x = w[c.key];
        const weight = f ? (x && x.ues[f]) ?? 0 : (x && x.general) ?? 0;
        c.card.refresh(`1 pt ici = ${signed(weight)} sur ${f || "la générale"}`);
      }
    }
    const changed = gradedList.filter((g) => g.e.key in notes).length;
    if (gradedSub) gradedSub.textContent = changed > 0 ? `${changed} note${changed > 1 ? "s" : ""} modifiée${changed > 1 ? "s" : ""}` : "Change une note déjà reçue pour voir ce que ça aurait donné";
    if (resetReal) resetReal.hidden = changed === 0;
  };

  // Évals restantes de la vue (toutes, ou celles qui comptent dans l'UE choisie).
  const w0 = weights(r, notes);
  const shown = pend.filter((p) => !f || ((w0[p.eval.key] && w0[p.eval.key].ues[f]) ?? 0) > 1e-9);
  const pendCards = shown.map((p) => {
    const card = evalCard(p.module, p.eval, null, update);
    cards.push({ key: p.eval.key, card });
    return card;
  });

  // « Et si j'avais eu… » : notes déjà reçues, modifiables.
  const focusUe = f ? (r.ues || []).find((u) => u.code === f) : null;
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
      on: { click: () => { for (const g of gradedList) delete notes[g.e.key]; actions.rerender(); } },
    });
    const gradedCards = gradedList.map((g) => {
      const card = evalCard(g.m, g.e, g.real, update);
      cards.push({ key: g.e.key, card, graded: true });
      return card;
    });
    gradedBlock = el(
      "details",
      { class: "sim-graded", open: !!v.gradedOpen, on: { toggle: (ev) => (v.gradedOpen = ev.target.open) } },
      el("summary", {}, el("h2", { text: `Et si j'avais eu… (${gradedList.length} notes reçues)` }), gradedSub),
      resetReal,
      gradedCards,
    );
  }

  const fillScenario = (values) => {
    for (const p of pend) delete notes[p.eval.key];
    Object.assign(notes, values);
    actions.rerender();
  };
  const scen = [
    ["catastrophe", "💀 Catastrophe (6)"],
    ["habituel", "😐 Comme d'hab"],
    ["promo", "👥 Comme la promo"],
    ["top", "🔥 Gros carton (16)"],
  ];

  const screen = el(
    "main",
    { class: "screen simulator" },
    el(
      "header",
      { class: "detail-head" },
      el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => actions.back() } }),
      el("h1", { class: "page-title", text: f ? `Simulateur · ${f}` : "Simulateur" }),
      r.titreSemestre ? el("p", { class: "meta", text: r.titreSemestre }) : null,
    ),
    head,
    (r.ues || []).length > 1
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
    pend.length
      ? [
          el("h2", { text: "Remplir ce qui reste" }),
          el(
            "div",
            { class: "chips" },
            scen.map(([k, label]) => el("button", { class: "chip sim-scen", type: "button", "data-k": k, text: label, on: { click: () => fillScenario(scenario(r, k)) } })),
            el("button", { class: "chip sim-scen", type: "button", "data-k": "clear", text: "↺ Tout effacer", on: { click: () => { state.simNotes = {}; actions.rerender(); } } }),
          ),
          el("p", { class: "meta", text: "« Comme d'hab » = ta moyenne actuelle dans chaque matière · « Comme la promo » = la moyenne de la promo aux évals déjà passées." }),
        ]
      : null,
    el("h2", { text: "Objectifs" }),
    goals,
    el("h2", { text: shown.length ? "Évals restantes · par matière" : "Évals restantes" }),
    shown.length
      ? pendCards
      : el("p", {
          class: "card info",
          text: pend.length ? "Aucune éval restante dans cette UE." : "Toutes les évaluations du semestre sont notées : la moyenne ne bougera plus (sauf rattrapage).",
        }),
    gradedBlock,
    el("p", {
      class: "meta sim-foot",
      text:
        "Calcul : moyenne de chaque ressource/SAÉ pondérée par les coefs des évals, puis UE pondérées par les coefs de l'UE (+ bonus − malus), " +
        "puis moyenne générale pondérée par les ECTS. Les ABS/EXC ne comptent pas. Seule la moyenne affichée par ScoDoc fait foi.",
    }),
  );
  update();
  return screen;
}

function renderHead(node, r, real, sim, f, partial) {
  const main = f ? sim.ues[f] : sim.general;
  const base = f ? real.ues[f] : real.general;
  const d = main != null && base != null ? main - base : null;
  const ues = r.ues || [];
  const graded = ues.map((u) => sim.ues[u.code]).filter((x) => x != null);
  mount(
    node,
    el(
      "div",
      { class: "sim-top" },
      el(
        "div",
        { class: "row-main" },
        el("span", { class: "meta", text: f ? `Moyenne simulée de ${f}` : "Moyenne générale simulée" }),
        el("span", { class: "sim-delta " + (d == null || Math.abs(d) < 0.005 ? "" : d > 0 ? "up" : "down"), text: deltaText(main, base) }),
      ),
      el("strong", { class: "sim-main g-" + grade(main), text: main == null ? "—" : fmt(main) }),
    ),
    ues.length
      ? [
          el(
            "div",
            { class: "sim-ues" },
            ues.map((u) => {
              const x = sim.ues[u.code];
              return el("span", { class: "sim-ue u-" + ueColor(x) + (f === u.code ? " is-focus" : "") }, el("span", { class: "meta", text: u.code }), el("strong", { text: x == null ? "—" : fmt(x) }));
            }),
          ),
          el("p", { class: "sim-verdict", text: verdict(graded) }),
        ]
      : null,
    partial
      ? el("p", {
          class: "meta sim-partial",
          text: "ℹ️ Une partie des notes n'est pas encore visible dans ton relevé : la simulation part des moyennes de ScoDoc, l'effet des notes simulées reste une estimation.",
        })
      : null,
  );
}

function needRow(label, need, onApply) {
  return el(
    "div",
    { class: "need" },
    el("span", { class: "row-main" }, el("strong", { text: label }), el("span", { class: "meta need-" + need.kind, text: needText(need) })),
    need.kind === "atLeast"
      ? [
          el("strong", { class: "need-n g-" + grade(need.note), text: fmt(need.note) }),
          el("button", { class: "btn ghost small", type: "button", text: "Tester", on: { click: () => onApply(need.note) } }),
        ]
      : null,
  );
}

function renderGoals(node, r, notes, pend, sim, f, update) {
  const n = pend.length;
  if (!n) return mount(node, el("p", { text: "Plus aucune éval à venir : rien à viser." }));
  const fillAll = (x) => {
    const v = Math.min(20, Math.max(0, Math.ceil(x * 2) / 2)); // demi-point supérieur : l'objectif est bien atteint
    for (const p of pend) notes[p.eval.key] = v;
    actions.rerender();
  };
  const rows = [];
  if (!f) rows.push(["Valider toutes les UE (≥ 10)", solve(r, notes, { kind: "allUes", value: 10 })]);
  else rows.push([`${f} ≥ 10`, solve(r, notes, { kind: "ue", code: f, value: 10 })]);
  for (const u of r.ues || []) if (u.code !== f && (sim.ues[u.code] ?? 99) < 10) rows.push([`${u.code} ≥ 10`, solve(r, notes, { kind: "ue", code: u.code, value: 10 })]);
  const genRow = el("div");
  const drawGen = () => mount(genRow, needRow(`Moyenne générale ≥ ${fmt(target)}`, solve(r, notes, { kind: "general", value: target }), fillAll));
  drawGen();
  const range = el("input", {
    type: "range", min: 8, max: 18, step: 0.5, value: String(target), "aria-label": "Objectif de moyenne générale",
    on: { input: (ev) => { target = Number(ev.target.value); drawGen(); } },
  });
  mount(
    node,
    el("p", { class: "meta", text: `Note minimum à avoir PARTOUT sur les ${n} éval${n > 1 ? "s" : ""} restante${n > 1 ? "s" : ""}` }),
    rows.map(([label, need]) => needRow(label, need, fillAll)),
    genRow,
    range,
  );
}

/** Bouton d'accès au simulateur (accueil, onglet Notes, détail d'une UE). */
export function simulatorButton(ue = null, title = "🧮 Simulateur", subtitle = "Ce qu'il te faut pour valider, et l'effet de chaque éval") {
  return el(
    "button",
    { class: "card sim-open", type: "button", on: { click: () => actions.go({ type: "simulateur", ue }) } },
    el("span", { class: "row-main" }, el("strong", { text: title }), el("span", { class: "meta", text: subtitle })),
    el("span", { class: "chev", "aria-hidden": "true", text: "›" }),
  );
}
