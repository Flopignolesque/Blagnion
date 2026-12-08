// Nouveautés : historique des notes détectées (portage de newsTab, ui/Tabs.kt, et NoteEvent, data/Tracker.kt).
// Gardé dans le coffre chiffré de l'appareil, effacé avec le reste.
import { el } from "./dom.js";
import { pill } from "./notes.js";
import { actions, fmt, registry, rerender, state } from "./state.js";
import { registerPlusEntry } from "./tabs.js";
import * as vault from "./vault.js";

const MAX_EVENTS = 200;
let events = []; // { key, sem, code, titre, desc, value, moy, ts, read }
let lastSem = null; // semestre du dernier relevé vu : en changer n'est pas une « nouvelle note »
let loaded = Promise.all([vault.loadPref("news"), vault.loadPref("news-sem")])
  .then(([l, sem]) => {
    events = Array.isArray(l) ? l : [];
    lastSem = typeof sem === "string" ? sem : null;
  })
  .catch(() => {});
const save = () => vault.savePref("news", events).catch(() => {});

export const unread = () => events.filter((e) => !e.read).length;

/** Ajoute à l'historique les notes apparues dans ce relevé (state.fresh, calculé par app.js). */
async function record(releve) {
  await loaded;
  const sem = (releve.semestre && releve.semestre.id) || "";
  if (sem !== lastSem) {
    // Autre semestre : ses notes diffèrent de celles vues juste avant, mais elles ne sont pas nouvelles.
    lastSem = sem;
    await vault.savePref("news-sem", sem).catch(() => {});
    return;
  }
  if (!state.fresh.size) return;
  const now = Date.now();
  const added = [];
  for (const m of releve.modules || [])
    for (const e of m.evals) {
      if (!state.fresh.has(e.key) || !e.note) continue;
      added.push({ key: e.key, sem, code: m.code, titre: m.titre || "", desc: e.desc || "", value: String(e.note.value), moy: e.note.moy ?? null, ts: now, read: false });
    }
  if (!added.length) return;
  const keys = new Set(added.map((e) => e.sem + "|" + e.key));
  events = [...added, ...events.filter((e) => !keys.has(e.sem + "|" + e.key))].slice(0, MAX_EVENTS);
  await save();
  rerender();
}

function dayLabel(ts) {
  const d = new Date(ts);
  const same = (a, b) => a.toDateString() === b.toDateString();
  const now = new Date();
  if (same(d, now)) return "Aujourd'hui";
  const y = new Date(now);
  y.setDate(now.getDate() - 1);
  if (same(d, y)) return "Hier";
  const s = d.toLocaleDateString("fr-FR", { weekday: "long", day: "numeric", month: "long" });
  return s.charAt(0).toUpperCase() + s.slice(1);
}

function relTime(ts) {
  const m = Math.round((Date.now() - ts) / 60_000);
  if (m < 1) return "à l'instant";
  if (m < 60) return `il y a ${m} min`;
  const h = Math.round(m / 60);
  if (h < 24) return `il y a ${h} h`;
  return new Date(ts).toLocaleTimeString("fr-FR", { hour: "2-digit", minute: "2-digit" });
}

function open(e) {
  events = events.map((x) => (x === e ? { ...x, read: true } : x));
  save();
  actions.go({ type: "module", code: e.code });
}

function newsScreen() {
  const t = actions.theme ? actions.theme() : null;
  const empty = (t && t.vocab && t.vocab.emptyNews) || "Aucune nouvelle note pour l'instant.";
  const cur = state.releve && state.releve.semestre ? state.releve.semestre.id : null;
  const groups = new Map();
  for (const e of events) {
    const k = dayLabel(e.ts);
    if (!groups.has(k)) groups.set(k, []);
    groups.get(k).push(e);
  }
  return el(
    "main",
    { class: "screen" },
    el(
      "header",
      { class: "detail-head" },
      el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => actions.back() } }),
      el("h1", { class: "page-title", text: "Nouveautés" }),
    ),
    events.length
      ? [
          ...[...groups].map(([day, list]) =>
            el(
              "section",
              { class: "news-day" },
              el("h2", { class: "sub", text: day }),
              el(
                "ul",
                { class: "rows news" },
                list.map((e) =>
                  el(
                    "li",
                    {},
                    el(
                      "button",
                      { class: "card news-row" + (e.read ? "" : " is-unread"), type: "button", on: { click: () => open(e) } },
                      el("span", { class: "news-dot", "aria-label": e.read ? null : "non lue" }),
                      el(
                        "span",
                        { class: "row-main" },
                        el("span", { class: "news-mod ellipsis", text: `${e.code} · ${e.titre}` }),
                        el("span", { class: "row-title", text: e.desc }),
                        el("span", { class: "meta", text: [relTime(e.ts), e.moy != null ? `moy. promo ${fmt(e.moy)}` : null, e.sem && e.sem !== cur ? `semestre ${e.sem}` : null].filter(Boolean).join(" · ") }),
                      ),
                      pill({ value: e.value }),
                    ),
                  ),
                ),
              ),
            ),
          ),
          el("div", { class: "actions-row" }, el("button", { class: "btn ghost", type: "button", text: "Tout marquer comme lu", on: { click: () => ((events = events.map((e) => ({ ...e, read: true }))), save(), rerender()) } }), el("button", { class: "btn ghost", type: "button", text: "Effacer l'historique", on: { click: () => ((events = []), save(), rerender()) } })),
        ]
      : el("p", { class: "card info", text: empty }),
  );
}

registry.views.news = newsScreen;
registerPlusEntry({ id: "news", badge: unread });

// Ouvrir un module marque ses nouveautés comme lues (markModuleRead).
const prevGo = actions.go;
actions.go = (v) => {
  if (v && v.type === "module" && events.some((e) => !e.read && e.code === v.code)) {
    events = events.map((e) => (e.code === v.code ? { ...e, read: true } : e));
    save();
  }
  return prevGo(v);
};

const prevReleve = actions.onReleve;
actions.onReleve = (r) => {
  if (prevReleve) prevReleve(r);
  record(r);
};

const prevWipe = actions.beforeWipe;
actions.beforeWipe = async () => {
  events = [];
  lastSem = null;
  loaded = Promise.resolve();
  if (prevWipe) await prevWipe();
};
