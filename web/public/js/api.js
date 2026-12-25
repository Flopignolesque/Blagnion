import { sealForServer } from "./envelope.js";

let sess = null;
let pubkey = null;
let skew = 0;

const within = (ms) => (AbortSignal.timeout ? { signal: AbortSignal.timeout(ms) } : {});
const lost = (e) => new ApiError(e && e.name === "TimeoutError" ? "Le serveur met trop de temps à répondre" : "Pas de connexion Internet", 0);

export class ApiError extends Error {
  constructor(message, status, data) {
    super(message);
    this.status = status;
    this.data = data || {};
  }
}

async function parse(r) {
  let j = null;
  try {
    j = await r.json();
  } catch {
    j = null;
  }
  if (!r.ok) throw new ApiError((j && j.error) || "Le serveur ne répond pas correctement", r.status, j);
  return j;
}

export async function session(force = false) {
  if (sess && !force) return sess;
  let r;
  try {
    r = await fetch("/api/session", { credentials: "same-origin", cache: "no-store", headers: { "x-sp": "1" }, ...within(20_000) });
  } catch (e) {
    throw lost(e);
  }
  sess = await parse(r);
  return sess;
}

export async function post(path, body, ms = 90_000) {
  const s = await session();
  let r;
  try {
    r = await fetch(path, {
      method: "POST",
      credentials: "same-origin",
      cache: "no-store",
      headers: { "content-type": "application/json", "x-csrf": s.csrf },
      body: JSON.stringify(body ?? {}),
      ...within(ms),
    });
  } catch (e) {
    throw lost(e);
  }
  if (r.status === 401) {
    const j = await r.clone().json().catch(() => ({}));
    if (/Session expirée/.test(j.error || "")) sess = null;
  }
  return parse(r);
}

async function serverKey() {
  if (!pubkey) {
    let r;
    try {
      r = await fetch("/api/notes/pubkey", { credentials: "same-origin", cache: "no-store", ...within(20_000) });
    } catch (e) {
      throw lost(e);
    }
    pubkey = await parse(r);
    const ahead = Date.parse(r.headers.get("date") || "") - Date.now();
    skew = Math.abs(ahead) > 30_000 ? ahead : 0;
  }
  return pubkey;
}

export async function sealedPost(path, purpose, payload, again = true) {
  const s = await session();
  const key = await serverKey();
  const envelope = await sealForServer(key, purpose, s.pub, payload, Date.now() + skew);
  try {
    return await post(path, envelope);
  } catch (e) {
    if (!(e instanceof ApiError)) throw e;
    if (e.status === 400) pubkey = null;
    const otherTab = e.status === 403 || (e.status === 401 && !sess);
    if (!again || !(otherTab || e.status === 400)) throw e;
    if (otherTab && (await session(true)).pub !== s.pub && purpose !== "login") throw e;
    return sealedPost(path, purpose, payload, false);
  }
}

export async function get(path) {
  let r;
  try {
    r = await fetch(path, { credentials: "same-origin", cache: "no-store", ...within(20_000) });
  } catch (e) {
    throw lost(e);
  }
  return parse(r);
}

export async function logout() {
  try {
    await post("/api/session/logout", {}, 20_000);
  } finally {
    sess = null;
  }
}
