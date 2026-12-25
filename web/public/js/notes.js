import { readable } from "./color.js";
import { el, safeColor } from "./dom.js";
import { decoOf } from "./deco/index.js";
import { kawaiiMascot } from "./deco/kawaii.js";
import { animateMoyenne } from "./moyenne.js";
import { simulatorButton } from "./simulator.js";
import { foldSearch } from "./edt/logic.js";
import { isAbsent } from "./sim.js";
import { comment, themeById } from "./theme-spec.js";
import { actions, fmt, fmtDate, fmtDay, grade, isPending, isReal, notesCount, num, semNames, stamp, state } from "./state.js";

export function pill(note) {
  const v = note && note.value;
  const real = isReal(v);
  const wait = isPending(v);
  return el("span", { class: "pill g-" + (real ? grade(num(v)) : "none") + (wait ? " is-wait" : ""), text: real ? fmt(v) : wait ? "Attente" : "—" });
}

const surface = () => getComputedStyle(document.documentElement).getPropertyValue("--surface").trim();
function ueVars(u) {
  const c = safeColor(u.color, null);
  return c ? { "--c": c, "--c-ink": readable(c, surface()) } : { "--c": "var(--accent)", "--c-ink": "var(--accent)" };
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

const theme = () => (actions.theme ? actions.theme() : themeById("auto"));

function hero(r) {
  const t = theme();
  const moy = r.moyenne && r.moyenne.value;
  const n = num(moy);
  const said = comment(t, n);
  const sub = [r.titreSemestre, r.formation].filter(Boolean).join(" · ");
  const abs = absTotals(r);
  const stats = [
    r.rang ? [t.vocab.rang, r.rang] : null,
    r.ects ? ["ECTS", r.ects] : null,
    r.absTotal != null ? ["Absences", fmt(r.absTotal) + (abs.injust > 0 ? ` (${fmt(abs.injust)} inj.)` : ""), () => actions.go({ type: "absences" })] : null,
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
    stats.length
      ? el(
          "div",
          { class: "stats" },
          stats.map(([k, v, onClick]) =>
            el(onClick ? "button" : "div", onClick ? { class: "stat", type: "button", on: { click: onClick } } : { class: "stat" }, el("span", { class: "stat-k", text: k }), el("strong", { text: v })),
          ),
        )
      : null,
    promoLine(r.moyenne, "moyenne") ? el("p", { class: "meta", text: promoLine(r.moyenne, "moyenne") }) : null,
    r.situation ? el("p", { class: "situation", text: String(r.situation).replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim() }) : null,
  );
  if (backdrop) {
    requestAnimationFrame(() => {
      if (!section.isConnected) return;
      const hb = section.getBoundingClientRect();
      const nb = big.getBoundingClientRect();
      backdrop(section, window, r, { x: nb.left + nb.width / 2 - hb.left, y: nb.top + nb.height / 2 - hb.top });
    });
  }
  return section;
}

function promoLine(n, average) {
  const parts = [[average, n && n.moy], ["min", n && n.min], ["max", n && n.max]].filter(([, v]) => num(v) != null).map(([k, v]) => `${k}\u00A0${fmt(v)}`);
  return parts.length ? "Promo\u00A0: " + parts.join(" · ") : null;
}

function rowButton(onClick, ...children) {
  return el("li", { class: "row-li" }, el("button", { class: "row row-btn", type: "button", on: { click: onClick } }, ...children));
}

const newBadge = () => el("span", { class: "new-badge", text: theme().vocab.newBadge });

export function gradedByDate(r) {
  return (r.modules || [])
    .flatMap((m) => m.evals.filter((e) => e.note && isReal(e.note.value)).map((e) => ({ m, e })))
    .sort((a, b) => String(b.e.date || "").localeCompare(String(a.e.date || "")));
}

export function noteRow({ m, e }) {
  return el(
    "li",
    {},
    el(
      "button",
      { class: "card recent", type: "button", on: { click: () => actions.go({ type: "module", code: m.code }) } },
      el(
        "span",
        { class: "row-main" },
        el("span", { class: "code-line" }, el("span", { class: "news-mod ellipsis", text: m.titre && m.titre !== m.code ? `${m.code} · ${m.titre}` : m.code }), state.fresh.has(e.key) ? newBadge() : null),
        el("span", { class: "row-title ellipsis", text: e.desc }),
        e.date ? el("span", { class: "meta", text: fmtDate(e.date) }) : null,
      ),
      pill(e.note),
    ),
  );
}

function latest(r) {
  const all = gradedByDate(r);
  const recent = actions.recentKeys ? actions.recentKeys() : [];
  const first = recent.map((k) => all.find((x) => x.e.key === k)).filter(Boolean);
  const list = [...first, ...all.filter((x) => !first.includes(x))].slice(0, 3);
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
      ? el("ul", { class: "cards" }, list.map(noteRow))
      : el("p", { class: "card info", text: "Pas encore de note ce semestre." }),
  );
}

function ueCard(u) {
  const n = num(u.moyenne && u.moyenne.value);
  const details = [u.rang ? "Rang " + u.rang : null, u.ects ? "ECTS " + u.ects : null].filter(Boolean).map((x) => x.replace(/ /g, "\u00A0"));
  const promo = num(u.moyenne && u.moyenne.moy);
  return el(
    "li",
    { class: "ue" },
    el(
      "button",
      { class: "card ue-card", type: "button", vars: ueVars(u), on: { click: () => actions.go({ type: "ue", code: u.code }) } },
      el(
        "span",
        { class: "row-main" },
        el("span", { class: "code ue-code", text: u.code }),
        el("span", { class: "row-title", text: u.titre }),
        details.length ? el("span", { class: "meta", text: details.join(" · ") }) : null,
        promo != null ? el("span", { class: "meta", text: `Moyenne de la promo\u00A0: ${fmt(promo)}` }) : null,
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

const SORTS = [
  ["code", "Code"],
  ["moyenne", "Moyenne"],
  ["recent", "Récent"],
];
const notesView = { q: "", filter: "all", sort: "code" };

function moduleRow(m) {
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
        el("span", { class: "code-line" }, el("span", { class: "code", text: m.code }), hasNew ? newBadge() : null),
        el("span", { class: "row-title", text: m.titre }),
        el("span", { class: "meta", text: notesCount(m) }),
      ),
      avg == null ? el("span", { class: "pill g-none", text: "—" }) : el("span", { class: "pill soft g-" + grade(avg), text: fmt(avg) }),
    ),
  );
}

function filteredModules(r) {
  const q = foldSearch(notesView.q);
  const hit = (t) => foldSearch(String(t || "")).includes(q);
  const ue = (r.ues || []).find((u) => u.code === notesView.filter);
  const inUe = ue ? new Set((ue.modules || []).map((x) => x.code)) : null;
  const lastDate = (m) => m.evals.reduce((d, e) => (String(e.date || "") > d ? String(e.date) : d), "");
  const list = (r.modules || [])
    .filter((m) => (notesView.filter === "all" ? true : notesView.filter === "res" ? !m.sae : notesView.filter === "sae" ? m.sae : inUe ? inUe.has(m.code) : true))
    .filter((m) => !q || hit(m.code) || hit(m.titre) || m.evals.some((e) => hit(e.desc)));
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

function officialAverage(code) {
  let sum = 0;
  let w = 0;
  for (const u of (state.releve && state.releve.ues) || [])
    for (const x of u.modules || []) {
      if (x.code !== code || x.moyenne == null) continue;
      const c = x.coef > 0 ? x.coef : 1;
      sum += x.moyenne * c;
      w += c;
    }
  return w > 0 ? sum / w : null;
}

export function moduleAverage(m) {
  const official = officialAverage(m.code);
  if (official != null) return official;
  let sum = 0;
  let w = 0;
  for (const e of m.evals) {
    const n = isAbsent(e) ? 0 : num(e.note && e.note.value);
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
    parts.push(el("span", { text: `${why}. Notes reçues ${stamp(state.fetchedAt)}.` }));
  } else if (state.fetchedAt) parts.push(el("span", { text: `À jour, ${stamp(state.fetchedAt)}` }));
  return el(
    "div",
    { class: "status" + (state.offline ? " is-off" : ""), role: "status", "aria-live": "polite" },
    ...parts,
    el("button", { class: "btn ghost", type: "button", disabled: state.busy, text: "Actualiser", on: { click: () => actions.refresh() } }),
  );
}

function semesterPicker(r) {
  if (!r.semestres || r.semestres.length < 2) return null;
  const names = semNames(r.semestres);
  return el(
    "label",
    { class: "sem" },
    el("span", { text: "Semestre" }),
    el(
      "select",
      { on: { change: (ev) => actions.refresh(ev.target.value) } },
      r.semestres.map((s) => el("option", { value: s.id, selected: r.semestre && s.id === r.semestre.id, text: names.get(s.id) })),
    ),
  );
}

function distBlock(e) {
  const d = state.dist[e.id];
  const mine = num(e.note && e.note.value);
  if (d && d.bins) return histogram(d.bins, mine, d.n);
  if (d && d.few) return el("p", { class: "meta", text: "Pas assez d'étudiants pour afficher la répartition." });
  if (e.repartition) return histogram(e.repartition, mine, null);
  if (state.distLoading) return el("p", { class: "meta" }, el("span", { class: "spin", "aria-hidden": "true" }), " Chargement de la répartition…");
  return null;
}

export function moduleScreen(code, isNew = new Set()) {
  const r = state.releve;
  const m = (r.modules || []).find((x) => x.code === code);
  if (!m) return el("main", { class: "screen" }, backBar("Matière introuvable"), el("p", { class: "card info", text: "Elle n'est pas dans le semestre affiché." }));
  const ues = (r.ues || []).flatMap((u) => u.modules.filter((x) => x.code === code && x.coef).map((x) => ({ u, x })));
  const avg = moduleAverage(m);
  const needDist = m.evals.some((e) => e.note && isReal(e.note.value) && !(e.id in state.dist) && !e.repartition);
  return el(
    "main",
    { class: "screen" },
    backBar(m.code, m.titre),
    el(
      "section",
      { class: "summary-card" },
      el("div", {}, el("span", { class: "meta", text: "Moyenne indicative" }), el("strong", { class: "big g-" + grade(avg), text: avg == null ? "—" : fmt(avg) })),
      ues.length
        ? el("ul", { class: "chips" }, ues.map(({ u, x }) => el("li", { class: "chip", vars: ueVars(u), text: `${u.code} · coef ${fmt(x.coef)}` })))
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
            { class: "eval-card" + (state.fresh.has(e.key) || isNew.has(e.key) ? " is-new" : "") },
            el(
              "div",
              { class: "eval-top" },
              el(
                "div",
                { class: "row-main" },
                el("span", { class: "row-title", text: e.desc }),
                el("span", { class: "meta", text: [fmtDate(e.date), e.coef != null ? "coef " + fmt(e.coef) : null].filter(Boolean).join(" · ") }),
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

export function ueScreen(code) {
  const r = state.releve;
  const ue = (r.ues || []).find((x) => x.code === code);
  if (!ue) return el("main", { class: "screen" }, backBar("Compétence introuvable"));
  const mods = ue.modules.filter((x) => (x.coef || 0) > 0);
  const total = mods.reduce((s, x) => s + x.coef, 0);
  const color = safeColor(ue.color, "var(--accent)");
  const info = [ue.rang ? "Rang " + ue.rang : null, ue.ects ? "ECTS " + ue.ects : null].filter(Boolean).join(" · ");
  const titleOf = (c) => ((r.modules || []).find((m) => m.code === c) || {}).titre || c;

  return el(
    "main",
    { class: "screen" },
    backBar(ue.code, ue.titre),
    el(
      "section",
      { class: "summary-card", vars: { "--c": color } },
      el("div", {}, el("span", { class: "meta", text: "Moyenne de l'UE" }), el("strong", { class: "big g-" + grade(num(ue.moyenne && ue.moyenne.value)), text: fmt(ue.moyenne && ue.moyenne.value) })),
      info ? el("p", { class: "meta", text: info }) : null,
      promoLine(ue.moyenne, "moy.") ? el("p", { class: "meta", text: promoLine(ue.moyenne, "moy.") }) : null,
    ),
    mods.length
      ? [
          simulatorButton(ue.code, `Simuler l'${ue.code}`, "Ce qu'il te faut sur les évals restantes pour valider"),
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
                    el("span", { class: "meta", text: `coef ${fmt(x.coef)} · ${Math.round((x.coef / total) * 100)}\u00A0% de l'UE` }),
                  ),
                  el("span", { class: "pill soft g-" + grade(x.moyenne), text: x.moyenne == null ? "—" : fmt(x.moyenne) }),
                ),
              ),
          ),
        ]
      : el("p", { class: "meta", text: "Aucun coefficient connu pour cette UE." }),
  );
}

const isLate = (a) => /retard/i.test(a.statut || "");

export function absTotals(r) {
  const detail = (r.absences || []).length ? r.absences.filter((a) => !isLate(a)) : null;
  const total = num(r.absTotal) ?? (detail && detail.length);
  const injust = num(r.absInjust) ?? (detail ? detail.filter((a) => !a.justifie).length : total === 0 ? 0 : null);
  return { total, injust, just: total != null && injust != null ? Math.max(0, total - injust) : null };
}

const UNITS = { "1/2 j": "Absences comptées en demi-journées", j: "Absences comptées en jours", h: "Absences comptées en heures" };
const absUnit = (m) => UNITS[m.trim().replace(/\.+$/, "").toLowerCase()] || `Unité des absences\u00A0: ${m}`;

export function absencesScreen() {
  const r = state.releve;
  const list = r.absences || [];
  const byDay = new Map();
  for (const a of list) {
    const k = a.date || "";
    if (!byDay.has(k)) byDay.set(k, []);
    byDay.get(k).push(a);
  }
  const t = absTotals(r);
  const late = list.filter(isLate).length;
  const stat = (k, v, g) => el("div", {}, el("dt", { text: k }), el("dd", { class: "g-" + g, text: v == null ? "—" : fmt(v) }));
  return el(
    "main",
    { class: "screen" },
    backBar("Absences"),
    el(
      "dl",
      { class: "abs-stats" },
      stat("Total", t.total, "info"),
      stat("Injustifiées", t.injust, t.injust == null ? "none" : t.injust > 0 ? "low" : "high"),
      stat("Justifiées", t.just, "high"),
      late ? stat("Retards", late, "warn") : null,
    ),
    r.absMetrique ? el("p", { class: "meta abs-unit", text: absUnit(r.absMetrique) }) : null,
    list.length
      ? [...byDay].map(([day, items]) =>
          el(
            "section",
            { class: "block" },
            el("h2", { class: "day", text: day ? fmtDay(day) : "Date inconnue" }),
            el(
              "ul",
              { class: "rows" },
              items.map((a) => {
                const [label, tone] = isLate(a) ? ["Retard", "late"] : a.justifie ? ["Justifiée", "ok"] : ["Injustifiée", "bad"];
                return el(
                  "li",
                  { class: "row" },
                  el(
                    "div",
                    { class: "row-main" },
                    el("span", { class: "row-title", text: a.matiere || "Matière non précisée" }),
                    el("span", { class: "meta", text: [[a.debut, a.fin].filter(Boolean).join(" – "), a.enseignant].filter(Boolean).join(" · ") }),
                  ),
                  el("span", { class: "tag " + tone, text: label }),
                );
              }),
            ),
          ),
        )
      : el("p", {
          class: "empty",
          text: t.total == null ? "ScoDoc n'indique pas le nombre d'absences pour ce semestre." : t.total > 0 ? "ScoDoc ne donne que les totaux, sans le détail." : "Aucune absence ce semestre.",
        }),
  );
}
