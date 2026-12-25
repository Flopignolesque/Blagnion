import { el } from "./dom.js";
import { gradedByDate, noteRow, pill } from "./notes.js";
import { actions, fmt, num, registry, rerender, rerenderLater, semNames, state } from "./state.js";
import { registerPlusEntry } from "./tabs.js";
import { toast } from "./toast.js";
import * as vault from "./vault.js";

const MAX_EVENTS = 200;
let events = [];
let gen = 0;
let loaded = vault
  .loadPref("news")
  .then((l) => gen === 0 && Array.isArray(l) && (events = l))
  .catch(() => {});
const save = () => (state.keep ? vault.savePref("news", events).catch(() => {}) : Promise.resolve());

const shown = () => (state.releve && state.releve.semestre && state.releve.semestre.id) || "";
const sync = () => (state.fresh = new Set(events.filter((e) => !e.read && e.sem === shown()).map((e) => e.key)));

export const unread = () => events.filter((e) => !e.read).length;

async function record(added) {
  const g = gen;
  await loaded;
  if (g !== gen) return;
  if (added.length) {
    const now = Date.now();
    const keys = new Set(added.map((e) => e.sem + "|" + e.key));
    events = [...added.map((e) => ({ ...e, ts: now, read: false })), ...events.filter((e) => !keys.has(e.sem + "|" + e.key))].slice(0, MAX_EVENTS);
    await save();
  }
  sync();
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
  const d = new Date(ts);
  return `à ${d.getHours()}h${String(d.getMinutes()).padStart(2, "0")}`;
}

async function open(e) {
  if (e.sem !== shown()) {
    toast("Ouverture de l'autre semestre…");
    await actions.refresh(e.sem);
    if (e.sem !== shown()) return toast("Impossible d'ouvrir ce semestre pour le moment", true);
  }
  actions.go({ type: "module", code: e.code });
}

function readAll() {
  events = events.map((e) => ({ ...e, read: true }));
  save();
  sync();
  rerender();
}

function forgetAll() {
  events = [];
  save();
  sync();
  rerender();
}

function eventRow(e, names) {
  const when = e.changed ? `note modifiée ${relTime(e.ts)}` : relTime(e.ts);
  const promo = num(e.moy) != null ? `moy. promo ${fmt(e.moy)}` : null;
  return el(
    "li",
    {},
    el(
      "button",
      { class: "card news-row" + (e.read ? "" : " is-unread"), type: "button", on: { click: () => open(e) } },
      el("span", { class: "news-dot", role: e.read ? null : "img", "aria-label": e.read ? null : "Pas encore lue" }),
      el(
        "span",
        { class: "row-main" },
        el("span", { class: "news-mod ellipsis", text: `${e.code} · ${e.titre}` }),
        el("span", { class: "row-title", text: e.desc }),
        el("span", { class: "meta", text: [when, promo, e.sem !== shown() ? names.get(e.sem) : null].filter(Boolean).join(" · ") }),
      ),
      pill({ value: e.value }),
    ),
  );
}

function newsScreen() {
  const t = actions.theme ? actions.theme() : null;
  const empty = (t && t.vocab && t.vocab.emptyNews) || "Aucune nouvelle note pour l'instant.";
  const names = semNames((state.releve && state.releve.semestres) || []);
  const known = new Set(events.filter((e) => e.sem === shown()).map((e) => e.key));
  const others = gradedByDate(state.releve || {}).filter((x) => !known.has(x.e.key));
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
    [...groups].map(([day, list]) => el("section", { class: "news-day" }, el("h2", { class: "sub", text: day }), el("ul", { class: "news" }, list.map((e) => eventRow(e, names))))),
    events.length
      ? [
          el(
            "div",
            { class: "actions-row" },
            unread() ? el("button", { class: "btn ghost", type: "button", text: "Tout marquer comme lu", on: { click: readAll } }) : null,
            el("button", { class: "btn ghost", type: "button", text: "Effacer l'historique", on: { click: forgetAll } }),
          ),
          el("p", { class: "meta", text: "Tes notes restent dans ton relevé." }),
        ]
      : el("p", { class: "card info", text: empty }),
    others.length ? el("section", { class: "news-day" }, el("h2", { class: "sub", text: "Déjà dans ton relevé" }), el("ul", { class: "cards" }, others.map(noteRow))) : null,
  );
}

registry.views.news = newsScreen;
registerPlusEntry({ id: "news", badge: unread });

const prevGo = actions.go;
actions.go = (v) => {
  if (v && v.type === "module") {
    const isNew = (e) => !e.read && e.sem === shown() && e.code === v.code;
    v.isNew = new Set(events.filter(isNew).map((e) => e.key));
    if (v.isNew.size) {
      events = events.map((e) => (isNew(e) ? { ...e, read: true } : e));
      save();
      sync();
    }
  }
  return prevGo(v);
};

actions.onReleve = record;
actions.recentKeys = () => events.filter((e) => e.sem === shown()).map((e) => e.key);
actions.onCached = () => record([]).then(rerenderLater);

const empty = () => {
  gen++;
  events = [];
  loaded = Promise.resolve();
  sync();
};
actions.onForget = empty;

const prevWipe = actions.beforeWipe;
actions.beforeWipe = async () => {
  empty();
  if (prevWipe) await prevWipe();
};
