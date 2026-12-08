// Verrou de l'appli (portage de « Verrouiller l'appli », ui/SettingsScreen.kt) : Face ID, Touch ID ou code de
// l'appareil, via WebAuthn et l'authentificateur intégré (jamais une clé externe). Désactivé par défaut.
// C'est un écran de confidentialité local : il empêche quelqu'un qui prend le téléphone déverrouillé de voir
// tes notes. Rien ne part au serveur ; seul l'identifiant de la clé est gardé, dans le coffre de l'appareil.
import { el } from "./dom.js";
import { actions, registry, rerender } from "./state.js";
import * as vault from "./vault.js";

const DELAYS = [
  [0, "Immédiat"],
  [60, "1 min"],
  [300, "5 min"],
];
const lk = { cred: null, delay: 0, locked: false, hiddenAt: null, msg: "", available: null, busy: false };

const b64u = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const unb64u = (s) => Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((s.length + 3) % 4)), (c) => c.charCodeAt(0));
const random = (n) => crypto.getRandomValues(new Uint8Array(n));
const save = () => vault.savePref("lock", lk.cred ? { cred: lk.cred, delay: lk.delay } : null).catch(() => {});

/** Demande Face ID pour la clé enregistrée ; true seulement si l'appareil a vérifié la personne (bit UV). */
async function verify() {
  if (!lk.cred || !window.PublicKeyCredential) return false;
  try {
    const a = await navigator.credentials.get({
      publicKey: {
        challenge: random(32),
        rpId: location.hostname,
        allowCredentials: [{ type: "public-key", id: unb64u(lk.cred), transports: ["internal"] }],
        userVerification: "required",
        timeout: 60_000,
      },
    });
    const flags = new Uint8Array(a.response.authenticatorData)[32];
    return !!(flags & 0x04);
  } catch {
    return false;
  }
}

async function enroll() {
  const c = await navigator.credentials.create({
    publicKey: {
      rp: { name: "Blagnion", id: location.hostname },
      user: { id: random(16), name: "Blagnion", displayName: "Blagnion" },
      challenge: random(32),
      pubKeyCredParams: [
        { type: "public-key", alg: -7 },
        { type: "public-key", alg: -257 },
      ],
      authenticatorSelection: { authenticatorAttachment: "platform", userVerification: "required", residentKey: "discouraged" },
      attestation: "none",
      timeout: 60_000,
    },
  });
  return b64u(c.rawId);
}

// ---------------------------------------------------------------------------
// Écran de verrouillage
// ---------------------------------------------------------------------------

function paintLock() {
  const node = document.getElementById("lock");
  if (!node) return;
  node.replaceChildren(
    el("p", { class: "boot-mark", text: "Blagnion" }),
    el("p", { class: "lock-text", text: "Appli verrouillée" }),
    el("button", { class: "btn primary", type: "button", disabled: lk.busy, text: "Déverrouiller", on: { click: unlock } }),
    lk.msg ? el("p", { class: "form-error", role: "alert", text: lk.msg }) : null,
    // Issue de secours (clé supprimée de l'appareil, Face ID changé…) : tout effacer, jamais ouvrir sans vérification.
    lk.msg
      ? el("button", {
          class: "btn ghost lock-reset",
          type: "button",
          text: "Tout effacer et se reconnecter",
          on: { click: () => confirm("Effacer tout ce que Blagnion garde sur cet appareil, puis te reconnecter ?") && actions.wipeAll() },
        })
      : null,
  );
}

function showLock() {
  lk.locked = true;
  lk.msg = "";
  const app = document.getElementById("app");
  if (app) app.inert = true;
  if (!document.getElementById("lock")) document.body.appendChild(el("div", { id: "lock", class: "lock", role: "dialog", "aria-label": "Appli verrouillée" }));
  paintLock();
}

function hideLock() {
  lk.locked = false;
  document.getElementById("lock")?.remove();
  const app = document.getElementById("app");
  if (app) app.inert = false;
}

async function unlock() {
  if (lk.busy) return;
  lk.busy = true;
  paintLock();
  const okd = await verify();
  lk.busy = false;
  if (okd) hideLock();
  else {
    lk.msg = "Pas reconnu. Touche « Déverrouiller » pour réessayer.";
    paintLock();
  }
}

document.addEventListener("visibilitychange", () => {
  if (!lk.cred) return;
  if (document.visibilityState === "hidden") lk.hiddenAt = Date.now();
  else if (lk.hiddenAt != null && !lk.locked && Date.now() - lk.hiddenAt >= lk.delay * 1000) showLock();
  if (document.visibilityState === "visible") lk.hiddenAt = null;
});

// ---------------------------------------------------------------------------
// Réglages : section « Sécurité »
// ---------------------------------------------------------------------------

async function toggle(on, input) {
  lk.msg = "";
  try {
    if (on) {
      lk.cred = await enroll();
      lk.delay = 0;
    } else {
      if (!(await verify())) throw new Error("Pas reconnu : verrou laissé actif");
      lk.cred = null;
    }
    await save();
  } catch (e) {
    input.checked = !!lk.cred;
    lk.msg = e && e.name === "NotAllowedError" ? "Annulé" : (e && e.message) || "Impossible";
  }
  rerender();
}

function lockSettings() {
  if (lk.available == null) {
    lk.available = false;
    (window.PublicKeyCredential && PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable
      ? PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable()
      : Promise.resolve(false)
    )
      .then((v) => {
        lk.available = !!v;
        rerender();
      })
      .catch(() => {});
  }
  return el(
    "section",
    { class: "lock-settings", "aria-label": "Sécurité" },
    el("h2", { class: "sub", text: "Sécurité" }),
    el(
      "div",
      { class: "card prose" },
      el(
        "label",
        { class: "check lock-toggle" },
        el("input", { type: "checkbox", checked: !!lk.cred, disabled: !lk.available && !lk.cred, on: { change: (e) => toggle(e.target.checked, e.target) } }),
        el(
          "span",
          { class: "row-main" },
          el("span", { text: "Verrouiller l'appli" }),
          el("span", { class: "meta", text: lk.available || lk.cred ? "Face ID, Touch ID ou code de l'appareil à l'ouverture." : "Pas disponible sur ce navigateur (il faut Face ID, Touch ID ou un code d'appareil)." }),
        ),
      ),
      lk.cred
        ? el(
            "div",
            { class: "lock-delay" },
            el("p", { class: "field-label", text: "Redemander après" }),
            el(
              "div",
              { class: "seg", role: "radiogroup", "aria-label": "Redemander après" },
              DELAYS.map(([v, l]) =>
                el("button", {
                  class: "seg-btn",
                  type: "button",
                  role: "radio",
                  "data-k": String(v),
                  "aria-checked": lk.delay === v ? "true" : "false",
                  text: l,
                  on: { click: () => ((lk.delay = v), save(), rerender()) },
                }),
              ),
            ),
          )
        : null,
      lk.msg ? el("p", { class: "form-error", role: "alert", text: lk.msg }) : null,
    ),
  );
}

registry.settings.push(lockSettings);

const prevWipe = actions.beforeWipe;
actions.beforeWipe = async () => {
  lk.cred = null;
  hideLock();
  if (prevWipe) await prevWipe();
};

// Chargé avant le premier affichage (app.js attend ce module) : verrouillé dès l'ouverture si activé.
const saved = await vault.loadPref("lock").catch(() => null);
if (saved && typeof saved.cred === "string") {
  lk.cred = saved.cred;
  lk.delay = DELAYS.some(([v]) => v === saved.delay) ? saved.delay : 0;
  showLock();
}
