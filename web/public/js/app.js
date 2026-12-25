import { ApiError, logout, sealedPost, session } from "./api.js";
import { el, mount } from "./dom.js";
import { mailsScreen } from "./mails.js";
import { absencesScreen, homeScreen, moduleScreen, notesScreen, ueScreen } from "./notes.js";
import { forgetSimulated, keepSimulated, simulatorScreen } from "./simulator.js";
import { actions, isReal, registry, rerenderLater, setRender, state } from "./state.js";
import { registerPlusEntry, registerTab, tabBar, tabs } from "./tabs.js";
import * as vault from "./vault.js";

const root = document.getElementById("app");
const MAX_DIST = 30;
const extraSettings = registry.settings;

const semOf = (r) => (r && r.semestre && r.semestre.id) || "";
const notesOf = (r) =>
  (r.modules || []).flatMap((m) =>
    m.evals.filter((e) => e.note && isReal(e.note.value)).map((e) => ({ key: e.key, code: m.code, titre: m.titre || "", desc: e.desc || "", value: String(e.note.value), moy: e.note.moy ?? null })),
  );

function changes(seen, sem, notes) {
  const before = seen[sem];
  seen[sem] = { ...before, ...Object.fromEntries(notes.map((n) => [n.key, n.value])) };
  return before ? notes.filter((n) => before[n.key] !== n.value).map((n) => ({ ...n, sem, changed: n.key in before })) : [];
}

function bySemester(saved) {
  if (!saved) return {};
  return Object.values(saved).some((x) => typeof x === "string") ? { [semOf(state.releve)]: saved } : saved;
}

function wantedDist(r, fresh, skip = new Set()) {
  const out = [];
  for (const m of r.modules || []) for (const e of m.evals) {
    if (!e.id || !e.note || !isReal(e.note.value) || e.repartition || skip.has(String(e.id))) continue;
    if (!(e.id in state.dist) || fresh.has(e.key)) out.push(e);
  }
  out.sort((a, b) => String(b.date || "").localeCompare(String(a.date || "")));
  return out.slice(0, MAX_DIST).map((e) => String(e.id));
}

const otherTabs = "BroadcastChannel" in window ? new BroadcastChannel("blagnion") : null;
if (otherTabs) otherTabs.onmessage = () => location.reload();
const tellTabs = () => otherTabs && otherTabs.postMessage("compte");

let epoch = 0;
let last = 0;

async function accept(releve, who, at = epoch) {
  const seen = bySemester(await vault.loadSeen());
  if (at !== epoch) return;
  const { dist, late } = releve;
  delete releve.dist;
  delete releve.late;
  const news = [...changes(seen, semOf(releve), notesOf(releve)), ...(late ? changes(seen, late.sem, late.notes) : [])];
  for (const [id, d] of Object.entries(dist || {})) if (d) state.dist[id] = d;
  state.releve = releve;
  keepSimulated(releve);
  state.fetchedAt = Date.now();
  state.offline = false;
  state.netDown = false;
  const save = async (write) => {
    if (state.keep && at === epoch) await write().catch(() => {});
  };
  if (dist) await save(() => vault.saveDist(state.dist));
  await save(() => vault.saveReleve(releve));
  await save(() => vault.saveSeen(seen));
  if (who) await save(() => vault.savePref("who", who));
  if (actions.onReleve && at === epoch) await actions.onReleve(news);
}

async function sealedCreds() {
  const sealed = await vault.loadSealed((await session()).pub);
  return sealed || vault.loadSealed((await session(true)).pub);
}

async function refresh(sem, opts = {}) {
  const at = epoch;
  const turn = ++last;
  const sealed = await sealedCreds();
  if (at !== epoch) return true;
  state.hasSealed = !!sealed;
  if (!sealed) return false;
  state.keep = true;
  state.busy = true;
  state.distLoading = true;
  rerenderLater();
  try {
    const dist = state.releve && (!sem || sem === semOf(state.releve)) ? wantedDist(state.releve, state.fresh) : [];
    const res = await sealedPost("/api/notes/refresh", "refresh", { sealed, sem: sem || undefined, dist: opts.dist || dist });
    if (at !== epoch || turn !== last) return true;
    await accept(res.releve, null, at);
    if (at !== epoch) return true;
    state.error = null;
  } catch (e) {
    if (at !== epoch || turn !== last) return true;
    if (e instanceof ApiError && e.data && e.data.relogin) {
      await vault.forgetSealed();
      state.hasSealed = false;
      state.busy = false;
      state.distLoading = false;
      showLogin(e.message);
      return true;
    }
    fail(e);
  } finally {
    if (turn === last) {
      state.busy = false;
      state.distLoading = false;
    }
  }
  rerenderLater();
  return true;
}

let connected = false;
async function connect() {
  if (connected) return;
  await session();
  connected = true;
  await finishLogout().catch(() => {});
  if (actions.onBoot) actions.onBoot();
}

function fail(e) {
  state.error = e.message;
  state.offline = true;
  state.netDown = !(e instanceof ApiError) || e.status === 0;
  rerenderLater();
}

async function refreshOrLogin(sem) {
  try {
    await connect();
    if (!(await refresh(sem || semOf(state.releve) || undefined))) showLogin("Reconnecte-toi pour actualiser tes notes.");
  } catch (e) {
    fail(e);
  }
}

const tried = new Set();
async function loadDist() {
  if (state.busy || !state.hasSealed || !state.releve) return;
  const ids = wantedDist(state.releve, new Set(), tried);
  if (!ids.length) return;
  ids.forEach((id) => tried.add(id));
  await refresh(semOf(state.releve) || undefined, { dist: ids }).catch(() => {});
}

const wait = (ms) => new Promise((r) => setTimeout(r, ms));
async function login(payload) {
  try {
    return await sealedPost("/api/notes/login", "login", payload);
  } catch (e) {
    if (!(e instanceof ApiError) || e.status !== 429) throw e;
    await wait(4000);
    return sealedPost("/api/notes/login", "login", payload);
  }
}

function showLogin(message) {
  state.login = true;
  const screens = (actions.theme ? actions.theme() : null)?.screens || { loginTitle: "Blagnion", loginSubtitle: "Ton compagnon de l'IUT de Blagnac" };
  const err = el("p", { class: "form-error", role: "alert", "aria-live": "polite", text: message || "" });
  const user = el("input", {
    id: "user", name: "username", type: "text", autocomplete: "username", autocapitalize: "none", spellcheck: "false",
    required: true, maxlength: 128, enterkeyhint: "next",
  });
  const pass = el("input", {
    id: "pass", name: "password", type: "password", autocomplete: "current-password", required: true, maxlength: 256,
    enterkeyhint: "go",
  });
  const inSafari = /iPhone|iPad/.test(navigator.userAgent) && !navigator.standalone && !window.matchMedia("(display-mode: standalone)").matches;
  const remember = el("input", { id: "remember", type: "checkbox", checked: true });
  const btn = el("button", { class: "btn primary", type: "submit", text: "Se connecter" });
  let sending = false;

  const form = el(
    "form",
    {
      class: "login",
      on: {
        submit: async (ev) => {
          ev.preventDefault();
          if (sending) return;
          sending = true;
          btn.disabled = true;
          btn.textContent = "Connexion…";
          err.textContent = "";
          const payload = { user: user.value.trim(), pass: pass.value, remember: remember.checked };
          pass.value = "";
          try {
            await finishLogout();
            const res = await login(payload);
            if (res.sealed) {
              const s = await session();
              await vault.saveSealed(s.pub, res.sealed);
              state.hasSealed = true;
            } else {
              await vault.forgetSealed();
              state.hasSealed = false;
            }
            state.keep = state.hasSealed;
            const who = payload.user.toLowerCase();
            if (!state.keep || (await vault.loadPref("who").catch(() => null)) !== who) {
              await forgetNotes();
              tellTabs();
            }
            await accept(res.releve, who);
            state.error = null;
            state.tab = "accueil";
            state.stack = [];
            tried.clear();
            state.login = false;
            render();
            window.scrollTo(0, 0);
            loadDist();
          } catch (e) {
            err.textContent = e.message || "Connexion impossible";
            if (!(e instanceof ApiError) || e.status !== 401) pass.value = payload.pass;
            pass.focus();
          } finally {
            payload.pass = null;
            sending = false;
            btn.disabled = false;
            btn.textContent = "Se connecter";
          }
        },
      },
    },
    el("label", { for: "user", text: "Identifiant de l'université" }),
    user,
    el("label", { for: "pass", text: "Mot de passe" }),
    pass,
    el("label", { class: "check", for: "remember" }, remember, el("span", { text: "Rester connecté sur cet appareil" })),
    err,
    btn,
    state.releve
      ? el("button", { class: "btn ghost", type: "button", text: "Plus tard, voir mes dernières notes", on: { click: () => ((state.login = false), render(), window.scrollTo(0, 0)) } })
      : null,
  );

  mount(
    root,
    el(
      "main",
      { class: "screen login-screen" },
      el("div", { class: "brand" }, el("span", { class: "brand-mark", "aria-hidden": "true" }), el("h1", { text: screens.loginTitle })),
      el("p", { class: "lede", text: screens.loginSubtitle + ". Connecte-toi avec tes identifiants de l'université (les mêmes que sur ScoDoc)." }),
      inSafari
        ? el("p", { class: "note-info", text: "Sur iPhone, ajoute d'abord Blagnion à ton écran d'accueil (Partager puis Sur l'écran d'accueil) et connecte-toi depuis l'icône\u00A0: elle garde sa propre connexion." })
        : null,
      form,
      el(
        "details",
        { class: "how" },
        el("summary", { text: "Où va mon mot de passe ?" }),
        el("p", {
          text:
            "Il est chiffré sur ton téléphone avant l'envoi. Notre serveur l'ouvre juste le temps de se connecter au CAS de l'université à ta place, puis l'oublie\u00A0: il n'est pas enregistré.",
        }),
        el("p", {
          text:
            "Avec «\u00A0Rester connecté\u00A0», ton téléphone en garde une copie chiffrée que seul notre serveur sait ouvrir, et la lui renvoie à chaque actualisation. " +
            "Elle sert 30 jours, ensuite il faut retaper ton mot de passe. «\u00A0Se déconnecter\u00A0» dans les paramètres l'efface. " +
            "Sans «\u00A0Rester connecté\u00A0», ni tes identifiants ni tes notes ne restent sur l'appareil.",
        }),
        el("p", {
          text: "Seule exception\u00A0: si tu actives les notifications «\u00A0site fermé\u00A0» dans les paramètres, tes identifiants sont gardés chiffrés sur le serveur. Rien n'est activé sans te le demander.",
        }),
      ),
    ),
  );
  window.scrollTo(0, 0);
  (user.value ? pass : user).focus();
}

async function forgetNotes() {
  await vault.forgetNotes().catch(() => {});
  state.dist = {};
  state.fresh = new Set();
  forgetSimulated();
  if (actions.onForget) actions.onForget();
}

async function finishLogout() {
  if (!(await vault.loadPref("logout-pending").catch(() => null))) return;
  await logout();
  await vault.wipe();
  await session(true);
}

async function wipeAll() {
  epoch++;
  state.releve = null;
  mount(root, el("main", { class: "screen boot" }, el("p", { class: "boot-mark", text: "Déconnexion…" })));
  if (actions.beforeWipe) await actions.beforeWipe().catch(() => {});
  await vault.wipe();
  await vault.savePref("logout-pending", true).catch(() => {});
  let done = true;
  try {
    await logout();
    await vault.wipe();
  } catch {
    done = false;
  }
  state.fetchedAt = null;
  state.dist = {};
  state.stack = [];
  state.hasSealed = false;
  state.keep = false;
  state.fresh = new Set();
  forgetSimulated();
  if (done) await session(true).catch(() => {});
  tellTabs();
  showLogin(done
    ? "Déconnecté. Tout a été effacé de cet appareil."
    : "Tout est effacé de cet appareil, mais le serveur n'a pas pu être prévenu. Rouvre le site avec du réseau pour finir la déconnexion.");
}

function settingsScreen() {
  return el(
    "main",
    { class: "screen" },
    el(
      "header",
      { class: "detail-head" },
      el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => back() } }),
      el("h1", { class: "page-title", text: "Paramètres" }),
    ),
    extraSettings.map((fn) => fn()),
    el(
      "section",
      { class: "block prose" },
      el("h2", { text: "Ce que garde ton téléphone" }),
      el("p", { text: "Avec « Rester connecté » : ton dernier relevé et tes identifiants, chiffrés par une clé que ce navigateur ne peut pas exporter. Sans, rien de tes notes." }),
      el("h2", { text: "Ce que garde le serveur" }),
      el("p", { text: "Rien de tes notes ni de ton mot de passe (sauf si tu actives les notifications site fermé). Seulement une session et des compteurs anti-abus." }),
    ),
    el(
      "section",
      { class: "block actions" },
      el("button", {
        class: "btn danger",
        type: "button",
        text: "Se déconnecter et tout effacer",
        on: {
          click: async () => {
            if (!confirm("Effacer tes identifiants et tes notes de cet appareil ?")) return;
            await wipeAll();
          },
        },
      }),
    ),
  );
}

registerTab({ id: "accueil", screen: homeScreen });
registerTab({ id: "notes", screen: notesScreen });
registerTab({ id: "edt", screen: () => placeholder("EDT", "Ton emploi du temps arrive ici très bientôt.") });
registerTab({ id: "mails", screen: mailsScreen });
registerPlusEntry({ id: "absences", label: "Absences", icon: "warning", open: () => go({ type: "absences" }) });
registerPlusEntry({ id: "iris", label: "Iris", icon: "school", href: "https://iris.univ-tlse2.fr" });
registerPlusEntry({ id: "news", label: "Nouveautés", icon: "bell", open: () => go({ type: "news" }) });
registerPlusEntry({ id: "settings", label: "Paramètres", icon: "settings", open: () => go({ type: "settings" }) });

function placeholder(title, text) {
  return el("main", { class: "screen" }, el("h1", { class: "page-title", text: title }), el("p", { class: "card info", text }));
}

const VIEWS = registry.views;
VIEWS.module = (v) => moduleScreen(v.code, v.isNew);
VIEWS.ue = (v) => ueScreen(v.code);
VIEWS.absences = () => absencesScreen();
VIEWS.settings = () => settingsScreen();
VIEWS.simulateur = (v) => simulatorScreen(v);

function go(view) {
  state.stack.push(view);
  history.pushState({ depth: state.stack.length }, "");
  render();
  window.scrollTo(0, 0);
  if (view.type === "module") loadDist();
}

function back() {
  if (state.stack.length) history.back();
}

window.addEventListener("popstate", (ev) => {
  const depth = (ev.state && ev.state.depth) || 0;
  if (depth < state.stack.length) {
    state.stack.length = depth;
    render();
  }
});

function setTab(id) {
  state.tab = id;
  if (state.stack.length) {
    const n = state.stack.length;
    state.stack = [];
    history.go(-n);
  }
  render();
  window.scrollTo(0, 0);
}

function render() {
  if (!state.releve || state.login) return;
  const top = state.stack[state.stack.length - 1];
  let screen;
  if (top && VIEWS[top.type]) screen = VIEWS[top.type](top);
  else {
    const t = tabs().find((x) => x.id === state.tab) || tabs()[0];
    screen = t.screen();
  }
  mount(root, screen, tabBar(setTab));
}

setRender(render);
Object.assign(actions, { go, back, refresh: refreshOrLogin, loadDist, rerender: render, setTab, wipeAll });

function stuck(text) {
  mount(root, el("main", { class: "screen boot" }, el("div", {}, el("p", { class: "form-error", role: "alert", text }), el("button", { class: "btn primary", type: "button", text: "Réessayer", on: { click: () => location.reload() } }))));
  window.addEventListener("online", () => location.reload(), { once: true });
}

const STALE = 5 * 60_000;
let triedAt = Date.now();
async function catchUp() {
  if (document.hidden || state.login || !state.releve || state.busy || (connected && !state.hasSealed)) return;
  if ((!state.offline && Date.now() - state.fetchedAt < STALE) || Date.now() - triedAt < 60_000) return;
  triedAt = Date.now();
  try {
    await connect();
    await refresh(semOf(state.releve) || undefined);
  } catch (e) {
    fail(e);
  }
}
document.addEventListener("visibilitychange", catchUp);
window.addEventListener("online", () => {
  triedAt = 0;
  catchUp();
});

function serviceWorker() {
  const sw = navigator.serviceWorker;
  if (!sw) return;
  let url = "/sw.js";
  if (window.trustedTypes) {
    const policy = window.trustedTypes.createPolicy("sp-sw", {
      createScriptURL: (u) => {
        if (u !== "/sw.js") throw new TypeError("URL refusée");
        return u;
      },
    });
    url = policy.createScriptURL(url);
  }
  let checkedAt = Date.now();
  sw.register(url, { scope: "/" })
    .then((reg) => {
      const swap = () => reg.waiting && reg.waiting.postMessage("remplace");
      const watch = () => reg.installing && reg.installing.addEventListener("statechange", swap);
      reg.addEventListener("updatefound", watch);
      watch();
      swap();
      document.addEventListener("visibilitychange", () => {
        if (document.hidden || Date.now() - checkedAt < 3600_000) return;
        checkedAt = Date.now();
        reg.update().catch(() => {});
      });
    })
    .catch(() => {});
}

async function boot() {
  serviceWorker();
  history.replaceState({ depth: 0 }, "");

  if (!(await vault.mayShowNotes().catch(() => false))) await forgetNotes();
  const [cached, dist] = await Promise.all([vault.loadReleve().catch(() => null), vault.loadDist().catch(() => null)]);
  if (dist && typeof dist === "object") state.dist = dist;
  state.keep = !!cached;
  if (cached) {
    state.releve = cached.r;
    state.fetchedAt = cached.at;
    state.offline = true;
    state.error = "Notes enregistrées";
    if (actions.onCached) actions.onCached();
    render();
  }
  try {
    await connect();
    if (await refresh()) return;
    if (!cached) return showLogin();
    state.error = "Reconnecte-toi pour actualiser";
    rerenderLater();
  } catch (e) {
    if (cached) fail(e);
    else stuck(e.message);
  }
}

Promise.allSettled([import("./notify.js"), import("./themes.js"), import("./edt/screens.js"), import("./news.js"), import("./lock.js")]).then((r) =>
  r[4].status === "fulfilled" ? boot() : stuck("Chargement incomplet"),
);
