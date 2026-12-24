import { ApiError, logout, sealedPost, session } from "./api.js";
import { el, mount } from "./dom.js";
import { mailsScreen } from "./mails.js";
import { absencesScreen, homeScreen, moduleScreen, notesScreen, ueScreen } from "./notes.js";
import { simulatorScreen } from "./simulator.js";
import { actions, isReal, registry, setRender, state } from "./state.js";
import { registerPlusEntry, registerTab, tabBar, tabs } from "./tabs.js";
import * as vault from "./vault.js";

const root = document.getElementById("app");
const MAX_DIST = 30;
const extraSettings = registry.settings;

function noteMap(r) {
  const m = {};
  for (const mod of r.modules || []) for (const e of mod.evals) if (e.note && isReal(e.note.value)) m[e.key] = e.note.value;
  return m;
}

function wantedDist(r, fresh) {
  const out = [];
  for (const m of r.modules || []) for (const e of m.evals) {
    if (!e.id || !e.note || !isReal(e.note.value) || e.repartition) continue;
    if (!(e.id in state.dist) || fresh.has(e.key)) out.push(e);
  }
  out.sort((a, b) => String(b.date || "").localeCompare(String(a.date || "")));
  return out.slice(0, MAX_DIST).map((e) => String(e.id));
}

let epoch = 0;

async function accept(releve, who) {
  const prev = (await vault.loadSeen()) || null;
  const now = noteMap(releve);
  const fresh = new Set();
  if (prev) for (const [k, v] of Object.entries(now)) if (prev[k] !== v) fresh.add(k);
  if (releve.dist) {
    for (const [id, d] of Object.entries(releve.dist)) if (d) state.dist[id] = d;
    delete releve.dist;
    if (state.keep) await vault.saveDist(state.dist).catch(() => {});
  }
  state.releve = releve;
  state.fetchedAt = Date.now();
  state.fresh = fresh;
  state.offline = false;
  state.netDown = false;
  if (state.keep) {
    await vault.saveReleve(releve);
    await vault.saveSeen(now);
    if (who) await vault.savePref("who", who);
  }
  if (actions.onReleve) actions.onReleve(releve);
}

async function refresh(sem, opts = {}) {
  const at = epoch;
  const s = await session();
  const sealed = await vault.loadSealed(s.pub);
  state.hasSealed = !!sealed;
  if (!sealed) return false;
  state.keep = true;
  state.busy = true;
  state.distLoading = true;
  render();
  try {
    const dist = state.releve && (!sem || (state.releve.semestre && sem === state.releve.semestre.id)) ? wantedDist(state.releve, state.fresh) : [];
    const res = await sealedPost("/api/notes/refresh", "refresh", { sealed, sem: sem || undefined, dist: opts.dist || dist });
    if (at !== epoch) return true;
    await accept(res.releve);
    state.error = null;
  } catch (e) {
    if (at !== epoch) return true;
    if (e instanceof ApiError && e.data && e.data.relogin) {
      await vault.forgetSealed();
      state.hasSealed = false;
      state.busy = false;
      state.distLoading = false;
      showLogin(e.message);
      return true;
    }
    state.error = e.message;
    state.offline = true;
    state.netDown = !(e instanceof ApiError) || e.status === 0;
  } finally {
    state.busy = false;
    state.distLoading = false;
  }
  render();
  return true;
}

async function refreshOrLogin(sem) {
  const cur = state.releve && state.releve.semestre ? state.releve.semestre.id : undefined;
  if (!(await refresh(sem || cur))) showLogin("Reconnecte-toi pour actualiser tes notes.");
}

let distTried = false;
async function loadDist() {
  if (distTried || state.busy || !state.hasSealed || !state.releve) return;
  const ids = wantedDist(state.releve, new Set());
  if (!ids.length) return;
  distTried = true;
  await refresh(state.releve.semestre && state.releve.semestre.id, { dist: ids });
}

function showLogin(message) {
  state.releve = state.releve || null;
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
            const res = await sealedPost("/api/notes/login", "login", payload);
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
            if (!state.keep || (await vault.loadPref("who").catch(() => null)) !== who) await forgetNotes();
            await accept(res.releve, who);
            state.error = null;
            state.tab = "accueil";
            state.stack = [];
            distTried = false;
            render();
            loadDist();
          } catch (e) {
            err.textContent = e.message || "Connexion impossible";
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
  );

  mount(
    root,
    el(
      "main",
      { class: "screen login-screen" },
      el("div", { class: "brand" }, el("span", { class: "brand-mark", "aria-hidden": "true" }), el("h1", { text: screens.loginTitle })),
      el("p", { class: "lede", text: screens.loginSubtitle + ". Connecte-toi avec tes identifiants de l'université (les mêmes que sur ScoDoc)." }),
      form,
      el(
        "details",
        { class: "how" },
        el("summary", { text: "Où va mon mot de passe ?" }),
        el("p", {
          text:
            "Il est chiffré sur ton téléphone avant l'envoi, puis utilisé une seule fois par notre serveur pour se connecter au CAS de l'université. " +
            "Il n'est jamais enregistré sur le serveur.",
        }),
        el("p", {
          text:
            "Avec « Rester connecté », ton téléphone garde une version chiffrée que seul notre serveur sait ouvrir, et seulement depuis cette session. " +
            "« Se déconnecter » dans les réglages l'efface. Sans « Rester connecté », ni tes identifiants ni tes notes ne restent sur l'appareil.",
        }),
      ),
    ),
  );
  (user.value ? pass : user).focus();
}

async function forgetNotes() {
  await vault.forgetNotes().catch(() => {});
  state.dist = {};
  state.fresh = new Set();
  state.simNotes = {};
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
  mount(root, el("main", { class: "screen boot" }, el("p", { class: "boot-mark", text: "Blagnion" })));
  if (actions.beforeWipe) await actions.beforeWipe().catch(() => {});
  await vault.wipe();
  let done = true;
  try {
    await logout();
  } catch {
    done = false;
    await vault.savePref("logout-pending", true).catch(() => {});
  }
  state.fetchedAt = null;
  state.dist = {};
  state.stack = [];
  state.hasSealed = false;
  state.keep = false;
  state.fresh = new Set();
  state.simNotes = {};
  if (done) await session(true).catch(() => {});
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
registerPlusEntry({ id: "iris", label: "Iris", icon: "create", href: "https://iris.univ-tlse2.fr" });
registerPlusEntry({ id: "news", label: "Nouveautés", icon: "bell", open: () => go({ type: "news" }) });
registerPlusEntry({ id: "settings", label: "Paramètres", icon: "settings", open: () => go({ type: "settings" }) });

function placeholder(title, text) {
  return el("main", { class: "screen" }, el("h1", { class: "page-title", text: title }), el("p", { class: "card info", text }));
}

const VIEWS = registry.views;
VIEWS.module = (v) => moduleScreen(v.code);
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
  if (!state.releve) return;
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

async function boot() {
  if (window.trustedTypes && "serviceWorker" in navigator) {
    const policy = window.trustedTypes.createPolicy("sp-sw", {
      createScriptURL: (u) => {
        if (u !== "/sw.js") throw new TypeError("URL refusée");
        return u;
      },
    });
    navigator.serviceWorker.register(policy.createScriptURL("/sw.js"), { scope: "/" }).catch(() => {});
  } else if ("serviceWorker" in navigator) {
    navigator.serviceWorker.register("/sw.js", { scope: "/" }).catch(() => {});
  }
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
    render();
  }
  try {
    await session();
  } catch (e) {
    if (!cached) mount(root, el("main", { class: "screen" }, el("p", { class: "form-error", role: "alert", text: e.message })));
    else {
      state.netDown = !(e instanceof ApiError) || e.status === 0;
      state.error = e.message;
      render();
    }
    return;
  }
  await finishLogout().catch(() => {});
  if (actions.onBoot) actions.onBoot();
  if (!(await refresh())) {
    if (!cached) showLogin();
    else {
      state.error = "Reconnecte-toi pour actualiser";
      render();
    }
  }
}

Promise.allSettled([import("./notify.js"), import("./themes.js"), import("./edt/screens.js"), import("./news.js"), import("./lock.js")]).then((r) =>
  r[4].status === "fulfilled" ? boot() : mount(root, el("main", { class: "screen" }, el("p", { class: "form-error", role: "alert", text: "Chargement incomplet : recharge la page." }))),
);
