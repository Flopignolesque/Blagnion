// Variables used by Scriptable.
// These must be at the very top of the file. Do not edit.
// icon-color: deep-blue; icon-glyph: graduation-cap;

/*
 * ScoDoc Prime — widget iPhone (appli Scriptable)
 * Affiche ta moyenne, ton rang et tes dernières notes de scodocetudiant.iut-blagnac.fr.
 * - Identifiants demandés une seule fois, rangés dans le trousseau iOS (Keychain).
 * - Le mot de passe n'est envoyé qu'en HTTPS, et seulement au CAS de la fac.
 * - Toucher le widget ouvre le détail de tes notes.
 */

const BASE = "https://scodocetudiant.iut-blagnac.fr";
const KC_USER = "scodocprime_user";
const KC_PASS = "scodocprime_pass";
const KC_CAS = "scodocprime_cashost";
const REFRESH_MIN = 30;

// =====================================================================
// Stockage local (fichiers dans le dossier de Scriptable)
// =====================================================================

const fm = FileManager.local();
const DIR = fm.joinPath(fm.documentsDirectory(), "scodocprime");
if (!fm.fileExists(DIR)) fm.createDirectory(DIR, true);
const F_CACHE = fm.joinPath(DIR, "cache.json");
const F_JAR = fm.joinPath(DIR, "cookies.json");
const F_SEEN = fm.joinPath(DIR, "seen.json");
const F_FRESH = fm.joinPath(DIR, "fresh.json");

function readJSON(path, def) {
  try {
    return fm.fileExists(path) ? JSON.parse(fm.readString(path)) : def;
  } catch (e) {
    return def;
  }
}
function writeJSON(path, v) {
  fm.writeString(path, JSON.stringify(v));
}

// =====================================================================
// Erreurs
// =====================================================================

class AuthError extends Error {
  constructor(msg) {
    super(msg || "Connexion requise");
    this.name = "AuthError";
  }
}
class BadCreds extends AuthError {
  constructor() {
    super("Identifiant ou mot de passe incorrect");
    this.name = "BadCreds";
  }
}

// =====================================================================
// URL (pas de classe URL dans Scriptable)
// =====================================================================

function parseUrl(u) {
  const m = String(u).match(/^(https?):\/\/([^\/?#]+)([^?#]*)(\?[^#]*)?/i);
  if (!m) return null;
  return { protocol: m[1].toLowerCase(), host: m[2].toLowerCase(), path: m[3] || "/", query: m[4] || "" };
}
function resolveUrl(loc, base) {
  loc = String(loc).trim();
  if (/^https?:\/\//i.test(loc)) return loc;
  const b = parseUrl(base);
  if (!b) return loc;
  if (loc.startsWith("//")) return b.protocol + ":" + loc;
  if (loc.startsWith("/")) return `${b.protocol}://${b.host}${loc}`;
  if (loc.startsWith("?")) return `${b.protocol}://${b.host}${b.path}${loc}`;
  const dir = b.path.replace(/[^\/]*$/, "");
  return `${b.protocol}://${b.host}${dir}${loc}`;
}
const hostOf = (u) => (parseUrl(u) || {}).host || "";
const isHttps = (u) => /^https:\/\//i.test(String(u));

// =====================================================================
// Cookies (gérés à la main, saut par saut, comme l'appli Android)
// =====================================================================

let jar = readJSON(F_JAR, {}); // { domaine: { nom: valeur } }

function storeCookies(url, resp) {
  const host = hostOf(url);
  const list = (resp && resp.cookies) || [];
  const put = (domain, name, value) => {
    const d = String(domain || host).replace(/^\./, "").toLowerCase();
    jar[d] = jar[d] || {};
    if (value === "" || value === "deleted") delete jar[d][name];
    else jar[d][name] = value;
  };
  if (list.length) {
    for (const c of list) put(c.domain, c.name, c.value);
    return;
  }
  const h = (resp && resp.headers) || {};
  for (const k of Object.keys(h)) {
    if (k.toLowerCase() !== "set-cookie") continue;
    String(h[k])
      .split(/,(?=\s*[^;,=\s]+=)/)
      .forEach((part) => {
        const m = part.trim().match(/^([^=;\s]+)=([^;]*)/);
        if (m) put(host, m[1], m[2]);
      });
  }
}

function cookieHeader(url) {
  const host = hostOf(url);
  const out = [];
  for (const d of Object.keys(jar)) {
    if (host === d || host.endsWith("." + d)) {
      for (const [n, v] of Object.entries(jar[d])) out.push(`${n}=${v}`);
    }
  }
  return out.join("; ");
}

// =====================================================================
// HTTP avec suivi manuel des redirections
// =====================================================================

async function request(url, opts = {}) {
  let method = opts.method || "GET";
  let body = opts.body || null;
  for (let i = 0; i < 20; i++) {
    const r = new Request(url);
    r.method = method;
    r.timeoutInterval = 25;
    const headers = {
      Accept: "application/json, text/html;q=0.9, */*;q=0.8",
      "Accept-Language": "fr-FR,fr;q=0.9",
    };
    const ck = cookieHeader(url);
    if (ck) headers["Cookie"] = ck;
    if (body != null) {
      headers["Content-Type"] = "application/x-www-form-urlencoded";
      if (opts.referer) {
        headers["Referer"] = opts.referer;
        const p = parseUrl(opts.referer);
        if (p) headers["Origin"] = `${p.protocol}://${p.host}`;
      }
      r.body = body;
    }
    r.headers = headers;
    r.onRedirect = () => null; // on suit nous-mêmes, pour gérer les cookies à chaque saut
    let text = "";
    try {
      text = await r.loadString();
    } catch (e) {
      if (!r.response || !r.response.statusCode) throw e;
    }
    const resp = r.response || {};
    storeCookies(url, resp);
    const code = resp.statusCode || 0;
    if (code >= 300 && code < 400) {
      const h = resp.headers || {};
      const loc = h["Location"] || h["location"];
      if (!loc) return { code, body: text || "", url };
      url = resolveUrl(loc, url);
      if (code !== 307 && code !== 308) {
        method = "GET";
        body = null;
      }
      continue;
    }
    writeJSON(F_JAR, jar);
    return { code, body: text || "", url: (resp.url || url) };
  }
  throw new Error("Trop de redirections");
}

// =====================================================================
// Formulaire CAS
// =====================================================================

function decodeHtml(s) {
  if (!s || s.indexOf("&") < 0) return s || "";
  return s.replace(/&(#x[0-9a-fA-F]+|#\d+|amp|quot|apos|lt|gt);/g, (_, e) => {
    if (e === "amp") return "&";
    if (e === "quot") return '"';
    if (e === "apos") return "'";
    if (e === "lt") return "<";
    if (e === "gt") return ">";
    if (e.startsWith("#x")) return String.fromCharCode(parseInt(e.slice(2), 16));
    return String.fromCharCode(parseInt(e.slice(1), 10));
  });
}

function attrs(s) {
  const o = {};
  const re = /([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))/g;
  let m;
  while ((m = re.exec(s))) {
    const v = m[3] !== undefined ? m[3] : m[4] !== undefined ? m[4] : m[5];
    o[m[1].toLowerCase()] = decodeHtml(v || "");
  }
  return o;
}

function findForm(html, pageUrl) {
  if (!html || !/password/i.test(html)) return null;
  const formRe = /<form\b([^>]*)>([\s\S]*?)<\/form>/gi;
  let f;
  while ((f = formRe.exec(html))) {
    const inputs = [];
    const inRe = /<(input|button)\b([^>]*)>/gi;
    let m;
    while ((m = inRe.exec(f[2]))) inputs.push({ tag: m[1].toLowerCase(), a: attrs(m[2]) });
    const pw = inputs.find((i) => (i.a.type || "").toLowerCase() === "password" && i.a.name);
    if (!pw) continue;
    const user = inputs.find((i) => {
      const t = (i.a.type || "text").toLowerCase();
      return i.tag === "input" && i.a.name && i.a.name !== pw.a.name && (t === "text" || t === "email");
    });
    if (!user) continue;
    const fields = {};
    for (const i of inputs) {
      if (!i.a.name) continue;
      const t = (i.a.type || (i.tag === "button" ? "submit" : "text")).toLowerCase();
      if (t === "hidden") fields[i.a.name] = i.a.value || "";
      else if (t === "submit" && !(i.a.name in fields)) fields[i.a.name] = i.a.value || "";
    }
    const action = attrs(f[1]).action || pageUrl;
    return { action: resolveUrl(action, pageUrl), fields, userField: user.a.name, passField: pw.a.name };
  }
  return null;
}

/**
 * Envoie le formulaire CAS. Mot de passe envoyé uniquement si : page et cible en HTTPS,
 * même hôte, et hôte = CAS déjà connu (ou la passerelle). Un nouvel hôte n'est appris
 * qu'à la première connexion ou quand l'utilisateur vient de taper ses identifiants.
 */
async function login(page, creds, interactive) {
  const form = findForm(page.body, page.url);
  if (!form) throw new AuthError();
  const pageHost = hostOf(page.url);
  const known = Keychain.contains(KC_CAS) ? Keychain.get(KC_CAS) : null;
  const sameOrigin = isHttps(page.url) && isHttps(form.action) && hostOf(form.action) === pageHost && pageHost;
  const trusted = pageHost === known || pageHost === hostOf(BASE) || interactive || known == null;
  if (!isHttps(BASE) || !sameOrigin || !trusted) {
    throw new AuthError(`Page de connexion non reconnue (${pageHost}) : mot de passe non envoyé`);
  }
  const fields = Object.assign({}, form.fields);
  fields[form.userField] = creds.user;
  fields[form.passField] = creds.pass;
  const body = Object.entries(fields)
    .map(([k, v]) => encodeURIComponent(k) + "=" + encodeURIComponent(v))
    .join("&");
  const res = await request(form.action, { method: "POST", body, referer: page.url });
  if (findForm(res.body, res.url)) throw new BadCreds();
  if (pageHost !== hostOf(BASE)) Keychain.set(KC_CAS, pageHost);
}

// =====================================================================
// API de la passerelle
// =====================================================================

function parseJson(text) {
  const t = String(text || "").trim().replace(/^﻿/, "");
  if (!t.startsWith("{") && !t.startsWith("[")) return undefined;
  try {
    return JSON.parse(t);
  } catch (e) {
    return undefined;
  }
}

async function getData(q, extra, creds, interactive) {
  const url = `${BASE}/services/data.php?q=${encodeURIComponent(q)}${extra || ""}`;
  let attempts = 0;
  while (true) {
    const r = await request(url);
    const parsed = parseJson(r.body);
    const isObj = parsed && !Array.isArray(parsed) && typeof parsed === "object";
    if (isObj && parsed.redirect) {
      // Session expirée : on passe par le CAS (encore valide, ou reconnexion).
      if (attempts++ >= 2) throw new AuthError();
      const page = await request(resolveUrl(parsed.redirect, BASE + "/"));
      if (findForm(page.body, page.url)) await login(page, creds, interactive);
      continue;
    }
    if (isObj && (parsed.erreur || parsed.error)) {
      const msg = String(parsed.erreur || parsed.error);
      if (/auth|connect/i.test(msg)) {
        if (attempts++ >= 2) throw new AuthError();
        const page = await request(`${BASE}/services/doAuth.php?href=${encodeURIComponent(BASE + "/")}`);
        if (findForm(page.body, page.url)) await login(page, creds, interactive);
        continue;
      }
      throw new Error(msg);
    }
    if (parsed !== undefined) return parsed;
    if (findForm(r.body, r.url) && attempts++ < 2) {
      await login(r, creds, interactive);
      continue;
    }
    if (r.code === 401 || r.code === 403 || String(r.body).trim().startsWith("<")) throw new AuthError();
    throw new Error(`Réponse inattendue du serveur (${r.code})`);
  }
}

// =====================================================================
// Mise en forme des données
// =====================================================================

const val = (x) => (x == null ? null : typeof x === "object" ? (x.value != null ? x.value : null) : x);
function num(s) {
  if (s == null) return null;
  const n = parseFloat(String(s).replace(",", "."));
  return isNaN(n) ? null : n;
}
function isReal(x) {
  if (x == null) return false;
  const t = String(x).trim().toUpperCase();
  return t !== "" && !["~", "-", "NA", "ATT"].includes(t);
}
function fmt(x) {
  const n = num(x);
  if (n == null) return x == null ? "–" : String(x);
  return n.toFixed(2).replace(/0+$/, "").replace(/\.$/, "").replace(".", ",");
}
function fmtDate(d) {
  const m = String(d || "").match(/^(\d{4})-(\d{2})-(\d{2})/);
  return m ? `${m[3]}/${m[2]}` : "";
}

function summarize(root, sem) {
  const r = root["relevé"] || root.releve || root;
  const s = r.semestre || {};
  const etu = r.etudiant || {};
  let rang = null;
  if (s.rang && typeof s.rang === "object") {
    if (s.rang.value != null && s.rang.value !== "") rang = s.rang.total ? `${s.rang.value}/${s.rang.total}` : String(s.rang.value);
  } else if (s.rang) rang = String(s.rang);

  const ues = Object.entries(r.ues || {}).map(([code, u]) => ({
    code,
    titre: u.titre || code,
    color: u.color || null,
    moy: val(u.moyenne),
    rang: u.moyenne && typeof u.moyenne === "object" && u.moyenne.rang ? `${u.moyenne.rang}/${u.moyenne.total || "?"}` : null,
  }));

  const modules = [];
  for (const [key, sae] of [["ressources", false], ["saes", true]]) {
    for (const [code, m] of Object.entries(r[key] || {})) {
      modules.push({
        code,
        titre: m.titre || code,
        sae,
        evals: (m.evaluations || []).map((e, i) => ({
          key: code + "|" + (e.id != null ? e.id : i),
          desc: e.description || "Évaluation " + (i + 1),
          date: e.date || null,
          coef: e.coef != null ? e.coef : null,
          note: val(e.note),
          moy: e.note && typeof e.note === "object" ? e.note.moy : null,
        })),
      });
    }
  }

  const latest = [];
  for (const m of modules) for (const e of m.evals) if (isReal(e.note)) latest.push({ code: m.code, titre: m.titre, ...e });
  latest.sort((a, b) => String(b.date || "").localeCompare(String(a.date || "")));

  return {
    fetchedAt: Date.now(),
    semestre: sem.titre,
    nom: etu.nomprenom || [etu.prenom, etu.nom].filter(Boolean).join(" ") || null,
    moyenne: val(s.notes),
    promo: s.notes && typeof s.notes === "object" ? s.notes.moy : null,
    rang,
    absInj: s.absences ? s.absences.injustifie : null,
    absTot: s.absences ? s.absences.total : null,
    ues,
    modules,
    latest: latest.slice(0, 8),
  };
}

async function fetchAll(creds, interactive) {
  const raw = await getData("semestresEtudiant", "", creds, interactive);
  const arr = Array.isArray(raw) ? raw : (raw && (raw.semestres || raw.data)) || [];
  const sems = arr
    .map((o) =>
      o && typeof o === "object"
        ? { id: String(o.formsemestre_id != null ? o.formsemestre_id : o.id), titre: o.titre_num || o.titre || "Semestre " + (o.semestre_id || "") }
        : { id: String(o), titre: "Semestre " + o },
    )
    .filter((s) => s.id && s.id !== "undefined");
  if (!sems.length) throw new Error("Aucun semestre trouvé");
  const cur = sems.reduce((a, b) => ((Number(b.id) || 0) > (Number(a.id) || 0) ? b : a));
  const rel = await getData("relevéEtudiant", "&semestre=" + encodeURIComponent(cur.id), creds, interactive);
  return summarize(rel, cur);
}

/** Repère les notes apparues depuis la dernière consultation. */
function markFresh(data) {
  const seen = readJSON(F_SEEN, null);
  const notes = {};
  for (const m of data.modules) for (const e of m.evals) if (isReal(e.note)) notes[e.key] = String(e.note);
  const fresh = readJSON(F_FRESH, []);
  if (seen) {
    for (const k of Object.keys(notes)) if (seen[k] !== notes[k] && !fresh.includes(k)) fresh.push(k);
  }
  writeJSON(F_SEEN, notes);
  writeJSON(F_FRESH, fresh);
  data.fresh = fresh;
}

// =====================================================================
// Identifiants (trousseau iOS)
// =====================================================================

function getCreds() {
  if (!Keychain.contains(KC_USER) || !Keychain.contains(KC_PASS)) return null;
  return { user: Keychain.get(KC_USER), pass: Keychain.get(KC_PASS) };
}
function saveCreds(c) {
  Keychain.set(KC_USER, c.user);
  Keychain.set(KC_PASS, c.pass);
}
function clearCreds() {
  for (const k of [KC_USER, KC_PASS]) if (Keychain.contains(k)) Keychain.remove(k);
  for (const f of [F_JAR, F_CACHE, F_SEEN, F_FRESH]) if (fm.fileExists(f)) fm.remove(f);
  jar = {};
}

async function askCreds(message) {
  const a = new Alert();
  a.title = "ScoDoc Prime";
  a.message =
    (message ? message + "\n\n" : "") +
    "Identifiants de l'université (comme sur scodocetudiant.iut-blagnac.fr).\nIls restent chiffrés dans le trousseau de ton iPhone.";
  a.addTextField("Identifiant ou email", Keychain.contains(KC_USER) ? Keychain.get(KC_USER) : "");
  a.addSecureTextField("Mot de passe", "");
  a.addAction("Se connecter");
  a.addCancelAction("Annuler");
  const i = await a.presentAlert();
  if (i === -1) return null;
  const user = a.textFieldValue(0).trim();
  const pass = a.textFieldValue(1);
  if (!user || !pass) return null;
  return { user, pass };
}

async function info(title, message) {
  const a = new Alert();
  a.title = title;
  a.message = message;
  a.addAction("OK");
  await a.presentAlert();
}

// =====================================================================
// Widget
// =====================================================================

function noteColor(n) {
  if (n == null) return new Color("#C8CDD6");
  if (n >= 14) return new Color("#3BE38B");
  if (n >= 10) return new Color("#9BE564");
  if (n >= 8) return new Color("#FFB547");
  return new Color("#FF6B6B");
}

function addText(stack, text, size, opts = {}) {
  const t = stack.addText(String(text));
  t.font = opts.bold ? Font.boldSystemFont(size) : opts.semibold ? Font.semiboldSystemFont(size) : Font.systemFont(size);
  t.textColor = opts.color || Color.white();
  t.textOpacity = opts.opacity != null ? opts.opacity : 1;
  t.lineLimit = opts.lines || 1;
  t.minimumScaleFactor = opts.scale || 0.6;
  return t;
}

function buildWidget(data, err) {
  const w = new ListWidget();
  const g = new LinearGradient();
  g.colors = [new Color("#3355CC"), new Color("#6B3FA0")];
  g.locations = [0, 1];
  g.startPoint = new Point(0, 0);
  g.endPoint = new Point(1, 1);
  w.backgroundGradient = g;
  w.setPadding(14, 14, 12, 14);
  w.refreshAfterDate = new Date(Date.now() + REFRESH_MIN * 60 * 1000);
  const fam = config.widgetFamily || "medium";

  if (!data) {
    addText(w, "ScoDoc Prime", 14, { bold: true });
    w.addSpacer(6);
    addText(w, err || "Touche pour te connecter", 12, { opacity: 0.9, lines: 4 });
    w.addSpacer();
    return w;
  }

  const m = num(data.moyenne);
  const fresh = (data.fresh || []).length;

  const left = (container) => {
    addText(container, "Moyenne", 11, { semibold: true, opacity: 0.8 });
    const row = container.addStack();
    row.bottomAlignContent();
    addText(row, data.moyenne != null ? fmt(data.moyenne) : "–", fam === "small" ? 34 : 38, { bold: true });
    addText(row, " /20", 13, { opacity: 0.75 });
    if (data.rang) addText(container, `Rang ${data.rang}`, 12, { semibold: true, opacity: 0.9 });
    else if (data.promo != null) addText(container, `Promo ${fmt(data.promo)}`, 12, { opacity: 0.9 });
    if (fresh > 0) addText(container, `🆕 ${fresh} nouvelle${fresh > 1 ? "s" : ""} note${fresh > 1 ? "s" : ""}`, 11, { semibold: true });
  };

  const noteRow = (container, n, size) => {
    const r = container.addStack();
    r.centerAlignContent();
    r.spacing = 6;
    addText(r, n.code, size, { bold: true, opacity: 0.85 });
    addText(r, n.desc, size, { opacity: 0.85 });
    r.addSpacer();
    addText(r, fmt(n.note), size + 1, { bold: true, color: noteColor(num(n.note)) });
  };

  if (fam === "small") {
    left(w);
    w.addSpacer();
    if (data.latest[0]) noteRow(w, data.latest[0], 11);
  } else if (fam === "medium") {
    const row = w.addStack();
    row.spacing = 14;
    const l = row.addStack();
    l.layoutVertically();
    left(l);
    const r = row.addStack();
    r.layoutVertically();
    r.spacing = 4;
    addText(r, "Dernières notes", 11, { semibold: true, opacity: 0.8 });
    for (const n of data.latest.slice(0, 3)) noteRow(r, n, 12);
    if (!data.latest.length) addText(r, "Pas encore de note", 12, { opacity: 0.8 });
    w.addSpacer();
  } else {
    const top = w.addStack();
    top.spacing = 14;
    const l = top.addStack();
    l.layoutVertically();
    left(l);
    top.addSpacer();
    w.addSpacer(10);
    addText(w, "Compétences", 11, { semibold: true, opacity: 0.8 });
    w.addSpacer(3);
    for (const u of data.ues.slice(0, 6)) {
      const r = w.addStack();
      r.centerAlignContent();
      r.spacing = 6;
      addText(r, u.code, 12, { bold: true, opacity: 0.85 });
      addText(r, u.titre, 12, { opacity: 0.85 });
      r.addSpacer();
      addText(r, fmt(u.moy), 13, { bold: true, color: noteColor(num(u.moy)) });
    }
    w.addSpacer(10);
    addText(w, "Dernières notes", 11, { semibold: true, opacity: 0.8 });
    w.addSpacer(3);
    for (const n of data.latest.slice(0, 4)) noteRow(w, n, 12);
    w.addSpacer();
  }

  const d = new Date(data.fetchedAt);
  const hh = String(d.getHours()).padStart(2, "0") + ":" + String(d.getMinutes()).padStart(2, "0");
  addText(w, err ? `⚠︎ hors ligne · données de ${hh}` : `maj ${hh}`, 9, { opacity: 0.6 });
  return w;
}

// =====================================================================
// Page détaillée (dans l'appli Scriptable)
// =====================================================================

function esc(s) {
  return String(s == null ? "" : s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
}
function cssColor(n) {
  if (n == null) return "#8A8F98";
  if (n >= 14) return "#14935A";
  if (n >= 10) return "#43A047";
  if (n >= 8) return "#E6891A";
  return "#D64545";
}

function pageHtml(data, err) {
  const fresh = new Set(data.fresh || []);
  const pill = (v) => {
    const n = num(v);
    const real = isReal(v);
    const c = real ? cssColor(n) : "#8A8F98";
    return `<span class="pill" style="color:${c};background:${c}22">${real ? esc(fmt(v)) : "—"}</span>`;
  };
  const ues = data.ues
    .map(
      (u) => `<div class="card ue" style="border-left:6px solid ${esc(u.color || "#3355CC")}">
        <div><div class="code">${esc(u.code)}</div><div>${esc(u.titre)}</div>${u.rang ? `<div class="meta">Rang ${esc(u.rang)}</div>` : ""}</div>
        <div class="big" style="color:${cssColor(num(u.moy))}">${esc(fmt(u.moy))}</div></div>`,
    )
    .join("");
  const mods = data.modules
    .map((m) => {
      const graded = m.evals.filter((e) => isReal(e.note)).length;
      const hasNew = m.evals.some((e) => fresh.has(e.key));
      const evs = m.evals
        .map(
          (e) => `<div class="ev"><div><div>${esc(e.desc)} ${fresh.has(e.key) ? '<span class="new">NOUVEAU</span>' : ""}</div>
            <div class="meta">${[fmtDate(e.date), e.coef != null ? "coef " + esc(fmt(e.coef)) : "", e.moy != null && isReal(e.note) ? "promo " + esc(fmt(e.moy)) : ""].filter(Boolean).join(" · ")}</div></div>${pill(e.note)}</div>`,
        )
        .join("");
      return `<details class="card" ${hasNew ? "open" : ""}><summary><span class="code">${esc(m.code)}${m.sae ? " · SAÉ" : ""}</span>
        ${hasNew ? '<span class="new">NOUVEAU</span>' : ""}<div>${esc(m.titre)}</div><div class="meta">${graded} / ${m.evals.length} notes</div></summary>${evs || '<div class="meta">Aucune évaluation</div>'}</details>`;
    })
    .join("");
  const d = new Date(data.fetchedAt);
  const when = d.toLocaleString("fr-FR");
  return `<!doctype html><html lang="fr"><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
:root{--bg:#F4F5FA;--card:#FFFFFF;--txt:#1B1B21;--sub:#5E6070}
@media (prefers-color-scheme:dark){:root{--bg:#111318;--card:#1D2027;--txt:#E8E8EF;--sub:#A5A7B4}}
body{margin:0;padding:16px;background:var(--bg);color:var(--txt);font:16px -apple-system,system-ui,sans-serif}
.head{border-radius:26px;padding:22px;color:#fff;background:linear-gradient(135deg,#3355CC,#6B3FA0)}
.head .big{font-size:52px;font-weight:900;line-height:1}
.stats{display:flex;gap:8px;margin-top:14px}.stat{flex:1;background:#ffffff26;border-radius:14px;padding:8px 10px}
.stat b{display:block;font-size:16px}.stat span{font-size:11px;opacity:.8}
h2{font-size:18px;margin:22px 4px 10px}
.card{background:var(--card);border-radius:16px;padding:14px;margin-bottom:10px}
.ue{display:flex;justify-content:space-between;align-items:center}
.big{font-size:26px;font-weight:900}.code{font-size:12px;font-weight:800;color:#3355CC}
@media (prefers-color-scheme:dark){.code{color:#9DB2FF}}
.meta{font-size:12px;color:var(--sub);margin-top:2px}
summary{list-style:none;cursor:pointer}summary::-webkit-details-marker{display:none}
.ev{display:flex;justify-content:space-between;align-items:center;gap:12px;padding:10px 0;border-top:1px solid #8882}
.pill{font-weight:900;font-size:18px;padding:6px 12px;border-radius:12px;white-space:nowrap}
.new{background:#3355CC;color:#fff;font-size:10px;font-weight:800;padding:2px 8px;border-radius:99px;margin-left:6px}
.warn{background:#FFE5E5;color:#8A1F1F;border-radius:14px;padding:12px;margin-bottom:12px;font-size:14px}
.foot{font-size:12px;color:var(--sub);text-align:center;margin:18px 0 30px}
.foot a{color:#3355CC}
</style></head><body>
${err ? `<div class="warn">⚠︎ ${esc(err)} — affichage des dernières données.</div>` : ""}
<div class="head">
  ${data.nom ? `<div style="font-weight:600">${esc(data.nom)}</div>` : ""}
  <div style="opacity:.8;font-size:13px">${esc(data.semestre || "")}</div>
  <div style="margin-top:14px;opacity:.8;font-size:13px">Moyenne générale</div>
  <div><span class="big">${esc(fmt(data.moyenne))}</span> <span style="opacity:.8">/20</span></div>
  <div class="stats">
    ${data.rang ? `<div class="stat"><span>Rang</span><b>${esc(data.rang)}</b></div>` : ""}
    ${data.promo != null ? `<div class="stat"><span>Promo</span><b>${esc(fmt(data.promo))}</b></div>` : ""}
    ${data.absTot != null ? `<div class="stat"><span>Absences</span><b>${esc(data.absTot)} (${esc(data.absInj != null ? data.absInj : 0)} inj.)</b></div>` : ""}
  </div>
</div>
${ues ? `<h2>Compétences</h2>${ues}` : ""}
<h2>Ressources et SAÉ</h2>${mods || '<div class="card">Aucune matière</div>'}
<div class="foot">Mis à jour le ${esc(when)}<br><br><a href="scodocprime://reset">Changer d'identifiants</a></div>
</body></html>`;
}

async function showPage(data, err) {
  const wv = new WebView();
  wv.shouldAllowRequest = (req) => {
    if (String(req.url).startsWith("scodocprime://reset")) {
      clearCreds();
      wv.evaluateJavaScript(
        "document.querySelector('.foot').innerHTML='Identifiants effacés. Ferme cette page et relance le script pour te reconnecter.'",
      );
      return false;
    }
    return true;
  };
  await wv.loadHTML(pageHtml(data, err));
  await wv.present(true);
}

// =====================================================================
// Programme principal
// =====================================================================

function shortErr(e) {
  if (e instanceof BadCreds) return "Mot de passe refusé : ouvre le script pour le mettre à jour";
  if (e instanceof AuthError) return e.message === "Connexion requise" ? "Reconnexion impossible : ouvre le script" : e.message;
  return "Pas de connexion au serveur";
}

async function runWidget() {
  const creds = getCreds();
  let data = null;
  let err = null;
  if (!creds) {
    err = "Touche pour te connecter";
  } else {
    try {
      data = await fetchAll(creds, false);
      markFresh(data);
      writeJSON(F_CACHE, data);
    } catch (e) {
      err = shortErr(e);
      data = readJSON(F_CACHE, null);
      if (data) data.fresh = readJSON(F_FRESH, []);
    }
  }
  Script.setWidget(buildWidget(data, err));
}

async function runApp() {
  let creds = getCreds();
  let interactive = false;
  let data = null;
  let err = null;

  for (let attempt = 0; attempt < 3; attempt++) {
    if (!creds) {
      creds = await askCreds(attempt > 0 ? "Identifiant ou mot de passe incorrect." : null);
      if (!creds) return;
      interactive = true;
    }
    try {
      data = await fetchAll(creds, interactive);
      if (interactive) saveCreds(creds);
      markFresh(data);
      writeJSON(F_CACHE, data);
      err = null;
      break;
    } catch (e) {
      if (e instanceof BadCreds) {
        creds = null;
        continue;
      }
      err = e instanceof AuthError ? e.message : "Pas de connexion au serveur (" + (e.message || e) + ")";
      if (interactive && !(e instanceof AuthError)) saveCreds(creds); // réseau absent : on garde quand même
      data = readJSON(F_CACHE, null);
      if (data) data.fresh = readJSON(F_FRESH, []);
      break;
    }
  }

  if (!data) {
    await info("ScoDoc Prime", (err || "Connexion impossible") + "\n\nSi ça persiste, envoie ce message au créateur du script.");
    return;
  }
  await showPage(data, err);
  writeJSON(F_FRESH, []); // nouvelles notes vues
}

if (!globalThis.__SCODOCPRIME_TEST__) {
  if (config.runsInWidget) await runWidget();
  else await runApp();
  Script.complete();
}
