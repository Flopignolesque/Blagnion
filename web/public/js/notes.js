// Écrans des notes : accueil, onglet Notes, détail d'un module (répartition de la promo), détail d'une UE, absences.
import { el, safeColor } from "./dom.js";
import { decoOf } from "./deco/index.js";
import { kawaiiMascot } from "./deco/kawaii.js";
import { animateMoyenne } from "./moyenne.js";
import { simulatorButton } from "./simulator.js";
import { comment, themeById } from "./theme-spec.js";
import { actions, fmt, fmtDate, fmtDay, grade, isReal, num, state, timeAgo } from "./state.js";

// ---------------------------------------------------------------------------
// Petits composants
// ---------------------------------------------------------------------------

export function pill(note) {
  const v = note && note.value;
  const real = isReal(v);
  return el("span", { class: "pill g-" + (real ? grade(num(v)) : "none"), text: real ? fmt(v) : "—" });
}

function backBar(title, sub) {
  return el(
    "header",
    { class: "detail-head" },
    el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => actions.back() } }),
    el("h1", { class: "page-title", text: title }),
    sub ? el("p", { class: "meta", text: sub }) : null,
  );
}

/** Barre min / moyenne / max de la promo, avec ta note. */
function promoBar(note) {
  const pts = { min: num(note.min), moy: num(note.moy), max: num(note.max), me: num(note.value) };
  if (pts.min == null && pts.moy == null && pts.max == null) return null;
  const pos = (v) => `${Math.max(0, Math.min(100, (v / 20) * 100))}%`;
  const mark = (cls, v, label) =>
    v == null ? null : el("span", { class: "pb-mark " + cls, vars: { "--x": pos(v) }, title: label }, el("span", { class: "pb-label", text: `${label} ${fmt(v)}` }));
  return el(
    "div",
    { class: "promobar", role: "img", "aria-label": `Promo : min ${fmt(pts.min)}, moyenne ${fmt(pts.moy)}, max ${fmt(pts.max)} ; toi ${fmt(pts.me)}` },
    el("span", { class: "pb-track" }),
    pts.min != null && pts.max != null ? el("span", { class: "pb-range", vars: { "--a": pos(pts.min), "--b": pos(pts.max) } }) : null,
    mark("is-min", pts.min, "min"),
    mark("is-moy", pts.moy, "moy"),
    mark("is-max", pts.max, "max"),
    pts.me != null ? el("span", { class: "pb-me g-" + grade(pts.me), vars: { "--x": pos(pts.me) }, title: "toi" }) : null,
  );
}

/** Histogramme : une colonne par point (0 à 20), ta colonne en couleur. */
export function histogram(bins, mine, n) {
  const cols = bins.length;
  const max = Math.max(1, ...bins);
  const myBin = mine == null ? -1 : Math.min(cols - 1, Math.max(0, Math.trunc(mine)));
  const W = 210;
  const H = 64;
  const bw = W / cols;
  const svg = el(
    "svg",
    { class: "histo", viewBox: `0 0 ${W} ${H + 12}`, role: "img", "aria-label": `Répartition de la promo${n ? ` (${n} notes)` : ""}`, focusable: "false" },
    bins.map((c, i) => {
      const h = c === 0 ? 0 : Math.max(2, (c / max) * H);
      return el("rect", { class: i === myBin ? "h-bar is-me" : "h-bar", x: i * bw + 1, y: H - h, width: Math.max(1, bw - 2), height: h, rx: 1.5 });
    }),
    el("line", { class: "h-axis", x1: 0, y1: H + 0.5, x2: W, y2: H + 0.5 }),
    [0, 5, 10, 15, 20].map((t) => el("text", { class: "h-tick", x: Math.min(cols - 1, t) * bw + bw / 2, y: H + 10, "text-anchor": "middle", text: String(t) })),
  );
  return el("figure", { class: "histo-wrap" }, svg, el("figcaption", { class: "meta", text: n ? `Répartition de la promo (${n} notes)` : "Répartition de la promo" }));
}

// ---------------------------------------------------------------------------
// Accueil (ui/Tabs.kt : homeTab, HeaderCard)
// ---------------------------------------------------------------------------

const theme = () => (actions.theme ? actions.theme() : themeById("auto"));

/** Moyenne générale et chiffres du semestre, posés sur le fond du thème (sans carte colorée). */
function hero(r) {
  const t = theme();
  const moy = r.moyenne && r.moyenne.value;
  const n = num(moy);
  const said = comment(t, n);
  const sub = [r.titreSemestre, r.formation].filter(Boolean).join(" · ");
  const stats = [
    r.rang ? [t.vocab.rang, r.rang] : null,
    r.moyenne && r.moyenne.moy != null ? ["Promo", fmt(r.moyenne.moy)] : null,
    r.ects ? ["ECTS", r.ects] : null,
    r.absTotal != null ? ["Abs.", `${r.absTotal} (${r.absInjust ?? 0} inj.)`] : null,
  ].filter(Boolean);
  const legend = decoOf(t.id);
  const backdrop = legend && legend.headerBackdrop;
  const big = el("span", { class: "avg-n g-" + grade(n) + (backdrop ? " moy-" + t.id : ""), text: fmt(moy) });
  animateMoyenne(big, moy, t.moyAnim, t.id);
  const mascot = t.id === "kawaii";
  const section = el(
    "section",
    { class: "hero" + (t.colors.light || t.colors.dark ? " themed" : "") + (mascot ? " has-mascot" : "") + (backdrop ? " legend" : "") },
    mascot ? kawaiiMascot() : null,
    el("p", { class: "who" }, r.nom ? el("strong", { text: r.nom }) : null, sub ? el("span", { text: sub }) : null),
    el("p", { class: "avg-label", text: t.vocab.moyenne }),
    el("p", { class: "avg", "aria-label": `${t.vocab.moyenne} ${fmt(moy)} sur 20` }, big, el("span", { class: "avg-d", text: "/20" })),
    said ? el("p", { class: "avg-comment", text: said }) : null,
    stats.length ? el("dl", { class: "stats" }, stats.map(([k, v]) => el("div", {}, el("dt", { text: k }), el("dd", { text: v })))) : null,
    r.moyenne && (r.moyenne.min != null || r.moyenne.max != null)
      ? el("p", { class: "meta", text: `Promo : min ${fmt(r.moyenne.min)} · max ${fmt(r.moyenne.max)}` })
      : null,
    r.situation ? el("p", { class: "situation", text: String(r.situation).replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim() }) : null,
  );
  // Décor Légendaire derrière l'en-tête : monté une fois l'en-tête à l'écran (taille connue) ;
  // il s'arrête de lui-même quand l'en-tête est remplacé.
  if (backdrop) {
    requestAnimationFrame(() => {
      if (!section.isConnected) return;
      // Centre du gros chiffre, en coordonnées de l'en-tête : l'astre, la bulle ou l'auréole s'y placent.
      const hb = section.getBoundingClientRect();
      const nb = big.getBoundingClientRect();
      backdrop(section, window, r, { x: nb.left + nb.width / 2 - hb.left, y: nb.top + nb.height / 2 - hb.top });
    });
  }
  return section;
}

function rowButton(onClick, ...children) {
  return el("li", { class: "row-li" }, el("button", { class: "row row-btn", type: "button", on: { click: onClick } }, ...children));
}

const newBadge = () => el("span", { class: "new-badge", text: theme().vocab.newBadge });

/** Dernières notes : les nouvelles d'abord (badge du thème), sinon les 3 plus récentes. */
function latest(r) {
  const out = [];
  for (const m of r.modules || []) for (const e of m.evals) if (e.note && isReal(e.note.value)) out.push({ m, e });
  out.sort((a, b) => String(b.e.date || "").localeCompare(String(a.e.date || "")));
  const fresh = out.filter((x) => state.fresh.has(x.e.key));
  const list = (fresh.length ? fresh : out).slice(0, 3);
  return el(
    "section",
    { class: "block" },
    el(
      "div",
      { class: "block-head" },
      el("h2", { text: "Dernières notes" }),
      el("button", { class: "btn ghost", type: "button", text: "Tout voir", on: { click: () => actions.go({ type: "news" }) } }),
    ),
    list.length
      ? el(
          "ul",
          { class: "cards" },
          list.map(({ m, e }) =>
            el(
              "li",
              {},
              el(
                "button",
                { class: "card recent", type: "button", on: { click: () => actions.go({ type: "module", code: m.code }) } },
                el(
                  "span",
                  { class: "row-main" },
                  el("span", { class: "code-line" }, el("span", { class: "code", text: m.code }), state.fresh.has(e.key) ? newBadge() : null),
                  el("span", { class: "row-title ellipsis", text: e.desc }),
                  e.date ? el("span", { class: "meta", text: fmtDate(e.date) }) : null,
                ),
                pill(e.note),
              ),
            ),
          ),
        )
      : el("p", { class: "card info", text: "Pas encore de note ce semestre." }),
  );
}

/** Carte d'UE : liseré de sa couleur, code, titre, rang / ECTS / promo, moyenne. */
function ueCard(u) {
  const n = num(u.moyenne && u.moyenne.value);
  const details = [u.rang ? "Rang " + u.rang : null, u.ects ? "ECTS " + u.ects : null, u.moyenne && u.moyenne.moy != null ? "Promo " + fmt(u.moyenne.moy) : null].filter(Boolean);
  return el(
    "li",
    { class: "ue" },
    el(
      "button",
      { class: "card ue-card", type: "button", vars: { "--c": safeColor(u.color, "var(--accent)") }, on: { click: () => actions.go({ type: "ue", code: u.code }) } },
      el(
        "span",
        { class: "row-main" },
        el("span", { class: "code ue-code", text: u.code }),
        el("span", { class: "row-title", text: u.titre }),
        details.length ? el("span", { class: "meta", text: details.join(" · ") }) : null,
      ),
      el("span", { class: "big g-" + grade(n), text: fmt(u.moyenne && u.moyenne.value) }),
    ),
  );
}

function uesBlock(r) {
  if (!r.ues || !r.ues.length) return null;
  return el("section", { class: "block" }, el("h2", { text: "Compétences" }), el("ul", { class: "cards" }, r.ues.map(ueCard)));
}

export function homeScreen() {
  const r = state.releve;
  return el(
    "main",
    { class: "screen home" },
    statusBar(),
    actions.extraTop ? actions.extraTop() : null,
    hero(r),
    semesterPicker(r),
    (r.modules || []).length ? simulatorButton() : null,
    latest(r),
    uesBlock(r),
  );
}

// ---------------------------------------------------------------------------
// Onglet Notes (ui/Tabs.kt : notesTab) : recherche, filtres, tri, matières
// ---------------------------------------------------------------------------

const SORTS = [
  ["code", "Code"],
  ["moyenne", "Moyenne"],
  ["recent", "Récent"],
];
const notesView = { q: "", filter: "all", sort: "code" };

function moduleRow(m) {
  const graded = m.evals.filter((e) => e.note && isReal(e.note.value));
  const hasNew = m.evals.some((e) => state.fresh.has(e.key));
  const avg = moduleAverage(m);
  return el(
    "li",
    {},
    el(
      "button",
      { class: "card module-row" + (hasNew ? " has-new" : ""), type: "button", on: { click: () => actions.go({ type: "module", code: m.code }) } },
      el(
        "span",
        { class: "row-main" },
        el("span", { class: "code-line" }, el("span", { class: "code", text: m.code }), m.sae ? el("span", { class: "sae", text: "SAÉ" }) : null, hasNew ? newBadge() : null),
        el("span", { class: "row-title", text: m.titre }),
        el("span", { class: "meta", text: `${graded.length} note${graded.length > 1 ? "s" : ""} sur ${m.evals.length}` }),
      ),
      avg == null ? el("span", { class: "pill g-none", text: "—" }) : el("span", { class: "pill soft g-" + grade(avg), text: fmt(avg) }),
    ),
  );
}

function filteredModules(r) {
  const q = notesView.q.trim().toLowerCase();
  const ue = (r.ues || []).find((u) => u.code === notesView.filter);
  const inUe = ue ? new Set((ue.modules || []).map((x) => x.code)) : null;
  const lastDate = (m) => m.evals.reduce((d, e) => (String(e.date || "") > d ? String(e.date) : d), "");
  const list = (r.modules || [])
    .filter((m) => (notesView.filter === "all" ? true : notesView.filter === "res" ? !m.sae : notesView.filter === "sae" ? m.sae : inUe ? inUe.has(m.code) : true))
    .filter((m) => !q || m.code.toLowerCase().includes(q) || String(m.titre).toLowerCase().includes(q) || m.evals.some((e) => String(e.desc || "").toLowerCase().includes(q)));
  if (notesView.sort === "moyenne") return list.sort((a, b) => (moduleAverage(b) ?? -1) - (moduleAverage(a) ?? -1));
  if (notesView.sort === "recent") return list.sort((a, b) => lastDate(b).localeCompare(lastDate(a)));
  return list.sort((a, b) => Number(a.sae) - Number(b.sae) || String(a.code).localeCompare(String(b.code), "fr", { numeric: true }));
}

export function notesScreen() {
  const r = state.releve;
  const box = el("ul", { class: "cards notes-list" });
  const draw = () => {
    const list = filteredModules(r);
    while (box.firstChild) box.removeChild(box.firstChild);
    if (!list.length) box.appendChild(el("li", {}, el("p", { class: "card info", text: "Aucune matière ne correspond." })));
    for (const m of list) box.appendChild(moduleRow(m));
  };
  draw();
  const opts = [["all", "Tout"], ["res", "Ressources"], ["sae", "SAÉ"], ...(r.ues || []).map((u) => [u.code, u.code])];
  return el(
    "main",
    { class: "screen" },
    el("h1", { class: "page-title", text: "Notes" }),
    el("input", {
      class: "search", type: "search", placeholder: "Rechercher une matière, un DS…", "aria-label": "Rechercher", value: notesView.q, enterkeyhint: "search",
      on: { input: (ev) => { notesView.q = ev.target.value; draw(); } },
    }),
    (r.modules || []).length ? simulatorButton((r.ues || []).some((u) => u.code === notesView.filter) ? notesView.filter : null) : null,
    el(
      "div",
      { class: "chips scroll", role: "tablist", "aria-label": "Filtrer" },
      opts.map(([k, label]) =>
        el("button", { class: "chip sim-chip", type: "button", role: "tab", "data-k": k, "aria-selected": String(notesView.filter === k), text: label, on: { click: () => { notesView.filter = k; actions.rerender(); } } }),
      ),
    ),
    el(
      "label",
      { class: "sort" },
      el("span", { text: "Tri :" }),
      el("select", { on: { change: (ev) => { notesView.sort = ev.target.value; draw(); } } }, SORTS.map(([k, label]) => el("option", { value: k, selected: notesView.sort === k, text: label }))),
    ),
    box,
  );
}

/** Moyenne indicative d'un module, pondérée par les coefs des évaluations notées. */
export function moduleAverage(m) {
  let sum = 0;
  let w = 0;
  for (const e of m.evals) {
    const n = num(e.note && e.note.value);
    if (n == null || !isReal(e.note.value)) continue;
    const c = num(e.coef) ?? 1;
    if (c <= 0) continue;
    sum += n * c;
    w += c;
  }
  return w > 0 ? sum / w : null;
}

function statusBar() {
  const parts = [];
  if (state.busy) parts.push(el("span", { class: "spin", "aria-hidden": "true" }), el("span", { text: "Actualisation…" }));
  else if (state.offline) {
    const why = state.netDown ? theme().vocab.offline : state.error || "Hors ligne";
    parts.push(el("span", { text: `${why}. Notes du ${timeAgo(state.fetchedAt)}.` }));
  } else if (state.fetchedAt) parts.push(el("span", { text: "À jour, " + timeAgo(state.fetchedAt) }));
  return el(
    "div",
    { class: "status" + (state.offline ? " is-off" : ""), role: "status", "aria-live": "polite" },
    ...parts,
    el("button", { class: "btn ghost", type: "button", disabled: state.busy, text: "Actualiser", on: { click: () => actions.refresh() } }),
  );
}

function semesterPicker(r) {
  if (!r.semestres || r.semestres.length < 2) return null;
  return el(
    "label",
    { class: "sem" },
    el("span", { text: "Semestre" }),
    el(
      "select",
      { on: { change: (ev) => actions.refresh(ev.target.value) } },
      r.semestres.map((s) => el("option", { value: s.id, selected: r.semestre && s.id === r.semestre.id, text: s.titre + (s.annee ? " (" + s.annee + ")" : "") })),
    ),
  );
}

// ---------------------------------------------------------------------------
// Détail d'un module
// ---------------------------------------------------------------------------

function distBlock(e) {
  const d = state.dist[e.id];
  const mine = num(e.note && e.note.value);
  if (d && d.bins) return histogram(d.bins, mine, d.n);
  if (d && d.few) return el("p", { class: "meta", text: "Pas assez d'étudiants pour afficher la répartition." });
  if (e.repartition) return histogram(e.repartition, mine, null);
  if (state.distLoading) return el("p", { class: "meta" }, el("span", { class: "spin", "aria-hidden": "true" }), " Chargement de la répartition…");
  return null;
}

export function moduleScreen(code) {
  const r = state.releve;
  const m = (r.modules || []).find((x) => x.code === code);
  if (!m) return el("main", { class: "screen" }, backBar("Module introuvable"));
  const ues = (r.ues || []).flatMap((u) => u.modules.filter((x) => x.code === code && x.coef).map((x) => ({ u, x })));
  const avg = moduleAverage(m);
  const needDist = m.evals.some((e) => e.note && isReal(e.note.value) && !(e.id in state.dist) && !e.repartition);
  return el(
    "main",
    { class: "screen" },
    backBar(m.code + (m.sae ? " · SAÉ" : ""), m.titre),
    el(
      "section",
      { class: "summary-card" },
      el("div", {}, el("span", { class: "meta", text: "Moyenne indicative" }), el("strong", { class: "big g-" + grade(avg), text: avg == null ? "—" : fmt(avg) })),
      ues.length
        ? el("ul", { class: "chips" }, ues.map(({ u, x }) => el("li", { class: "chip", vars: { "--c": safeColor(u.color, "var(--accent)") }, text: `${u.code} · coef ${fmt(x.coef)}` })))
        : null,
    ),
    needDist && !state.hasSealed
      ? el("p", { class: "note-info", text: "Pour voir la répartition de la promo, reconnecte-toi en cochant « Rester connecté »." })
      : null,
    el("h2", { text: "Évaluations" }),
    m.evals.length
      ? m.evals.map((e) =>
          el(
            "article",
            { class: "eval-card" + (state.fresh.has(e.key) ? " is-new" : "") },
            el(
              "div",
              { class: "eval-top" },
              el(
                "div",
                { class: "row-main" },
                el("span", { class: "row-title", text: e.desc }),
                el("span", { class: "meta", text: [fmtDate(e.date), e.coef != null ? "coef " + fmt(e.coef) : null].filter(Boolean).join(", ") }),
              ),
              pill(e.note),
            ),
            e.note && isReal(e.note.value) ? promoBar(e.note) : null,
            e.note && isReal(e.note.value) ? distBlock(e) : null,
          ),
        )
      : el("p", { class: "meta", text: "Aucune évaluation pour l'instant." }),
  );
}

// ---------------------------------------------------------------------------
// Détail d'une UE
// ---------------------------------------------------------------------------

export function ueScreen(code) {
  const r = state.releve;
  const ue = (r.ues || []).find((x) => x.code === code);
  if (!ue) return el("main", { class: "screen" }, backBar("Compétence introuvable"));
  const mods = ue.modules.filter((x) => (x.coef || 0) > 0);
  const total = mods.reduce((s, x) => s + x.coef, 0);
  const color = safeColor(ue.color, "var(--accent)");
  const titleOf = (c) => ((r.modules || []).find((m) => m.code === c) || {}).titre || c;

  return el(
    "main",
    { class: "screen" },
    backBar(ue.code, ue.titre),
    el(
      "section",
      { class: "summary-card", vars: { "--c": color } },
      el("div", {}, el("span", { class: "meta", text: "Moyenne de l'UE" }), el("strong", { class: "big g-" + grade(num(ue.moyenne && ue.moyenne.value)), text: fmt(ue.moyenne && ue.moyenne.value) })),
      el("p", { class: "meta", text: [ue.rang ? "Rang " + ue.rang : null, ue.ects ? ue.ects + " ECTS" : null, ue.moyenne && ue.moyenne.moy ? "promo " + fmt(ue.moyenne.moy) : null].filter(Boolean).join(", ") }),
    ),
    mods.length
      ? [
          el("h2", { text: "Ce qui compte dans cette UE" }),
          el(
            "ul",
            { class: "rows" },
            mods
              .slice()
              .sort((a, b) => b.coef - a.coef)
              .map((x) =>
                rowButton(
                  () => actions.go({ type: "module", code: x.code }),
                  el(
                    "span",
                    { class: "row-main" },
                    el("span", { class: "code", text: x.code }),
                    el("span", { class: "row-title", text: titleOf(x.code) }),
                    el("span", { class: "meta", text: `coef ${fmt(x.coef)}, ${Math.round((x.coef / total) * 100)} % de l'UE` }),
                    el("span", { class: "share", vars: { "--w": `${(x.coef / total) * 100}%`, "--c": color } }),
                  ),
                  el("span", { class: "pill soft g-" + grade(x.moyenne), text: x.moyenne == null ? "—" : fmt(x.moyenne) }),
                ),
              ),
          ),
          simulatorButton(ue.code, `🧮 Simuler ${ue.code}`, "Ce qu'il te faut pour la valider, et le poids de chaque éval"),
        ]
      : el("p", { class: "meta", text: "Aucun coefficient connu pour cette UE." }),
  );
}

// ---------------------------------------------------------------------------
// Absences
// ---------------------------------------------------------------------------

export function absencesScreen() {
  const r = state.releve;
  const list = r.absences || [];
  const byDay = new Map();
  for (const a of list) {
    const k = a.date || "Date inconnue";
    if (!byDay.has(k)) byDay.set(k, []);
    byDay.get(k).push(a);
  }
  const justified = list.filter((a) => a.justifie).length;
  return el(
    "main",
    { class: "screen" },
    backBar("Absences"),
    el(
      "dl",
      { class: "abs-stats" },
      el("div", {}, el("dt", { text: "Injustifiées" }), el("dd", { class: "g-" + (Number(r.absInjust) > 0 ? "warn" : "high"), text: r.absInjust ?? String(list.length - justified) })),
      el("div", {}, el("dt", { text: "Total" }), el("dd", { text: r.absTotal ?? String(list.length) })),
      el("div", {}, el("dt", { text: "Unité" }), el("dd", { text: r.absMetrique || "—" })),
    ),
    list.length
      ? [...byDay].map(([day, items]) =>
          el(
            "section",
            { class: "block" },
            el("h2", { class: "day", text: fmtDay(day) }),
            el(
              "ul",
              { class: "rows" },
              items.map((a) =>
                el(
                  "li",
                  { class: "row" },
                  el(
                    "div",
                    { class: "row-main" },
                    el("span", { class: "row-title", text: a.matiere || "Matière non précisée" }),
                    el("span", { class: "meta", text: [a.debut && a.fin ? `${a.debut} – ${a.fin}` : a.debut, a.statut, a.enseignant].filter(Boolean).join(", ") }),
                  ),
                  el("span", { class: "tag " + (a.justifie ? "ok" : "bad"), text: a.justifie ? "justifiée" : "injustifiée" }),
                ),
              ),
            ),
          ),
        )
      : el("p", { class: "empty", text: "Aucune absence sur ce semestre." }),
  );
}
