import { AuthError, CasSession, getData } from "./cas.js";
import { CryptoError, hmacHex, openEnvelope, publicKey, seal, unseal } from "./crypto.js";
import { current, isReal, previous, releve, semestres } from "./releve.js";
import { NotifyError, isMark, masterKeyVersion, noteHashes, rewrap, semesterMark, unwrapCreds, wrapCreds } from "./notify.js";
import { ipBucket } from "../../web/src/ip.js";

const MIN = 60 * 1000;
const SEAL_TTL = 30 * 24 * 60 * MIN;
const MAX_BODY = 16 * 1024;

const LIMITS = {
  ipTry: { max: 300, win: 10 * MIN },
  userTry: { max: 10, win: 10 * MIN },
  userRefresh: { max: 20, win: 10 * MIN },
  userTryAll: { max: 40, win: 10 * MIN },
  sessTry: { max: 60, win: 60 * MIN },
  ipFail: { max: 50, win: 10 * MIN },
  userFail: { max: 5, win: 10 * MIN },
  userFailAll: { max: 15, win: 10 * MIN },
};
const ALERT_FAILS = 20;
const BLOCK_FAILS = 100;
const NOTIFY_PER_ACCOUNT = 3;

class HttpError extends Error {
  constructor(status, msg, extra) {
    super(msg);
    this.status = status;
    this.extra = extra || {};
  }
}

const MSG = {
  invalid: "Requête invalide",
  expired: "Requête expirée, réessaie",
  rate: "Trop de tentatives, réessaie dans quelques minutes",
  busy: "Trop d'échecs de connexion sur le service, réessaie dans quelques minutes",
  badcreds: "Identifiant ou mot de passe incorrect",
  upstream: "Connexion à ScoDoc impossible pour le moment",
  changed: "Ton mot de passe de l'université a changé : reconnecte-toi",
  relogin: "Reconnecte-toi",
  server: "Erreur serveur",
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

async function bump(env, key, lim, now) {
  const b = Math.floor(now / lim.win);
  const row = await env.AUTH_DB.prepare(
    "INSERT INTO rl(k, exp, c) VALUES(?, ?, 1) ON CONFLICT(k) DO UPDATE SET c = c + 1 RETURNING c",
  ).bind(`${key}@${b}`, (b + 2) * lim.win).first();
  return row ? row.c : 1;
}

async function peek(env, key, lim, now) {
  const b = Math.floor(now / lim.win);
  const row = await env.AUTH_DB.prepare("SELECT c FROM rl WHERE k = ?").bind(`${key}@${b}`).first();
  return row ? row.c : 0;
}

async function useNonceFactory(env) {
  return async (nonce, exp) => {
    const r = await env.AUTH_DB.prepare("INSERT OR IGNORE INTO nonces(n, exp) VALUES(?, ?)").bind(nonce, exp).run();
    return r.meta.changes === 1;
  };
}

async function purge(env, now) {
  await env.AUTH_DB.batch([
    env.AUTH_DB.prepare("DELETE FROM nonces WHERE exp < ?").bind(now),
    env.AUTH_DB.prepare("DELETE FROM rl WHERE exp < ?").bind(now),
    env.AUTH_DB.prepare("DELETE FROM alerts WHERE bucket < ?").bind(Math.floor(now / (10 * MIN)) - 144),
  ]);
}

async function globalFails(env, now) {
  const row = await env.AUTH_DB.prepare("SELECT fails FROM alerts WHERE bucket = ?").bind(Math.floor(now / (10 * MIN))).first();
  return row ? row.fails : 0;
}

async function recordFailure(env, keys, now) {
  await bump(env, keys.userFail, LIMITS.userFail, now);
  await bump(env, keys.userFailAll, LIMITS.userFailAll, now);
  await env.AUTH_DB.prepare(
    "INSERT INTO alerts(bucket, fails) VALUES(?, 1) ON CONFLICT(bucket) DO UPDATE SET fails = fails + 1",
  ).bind(Math.floor(now / (10 * MIN))).run();
}

async function unbump(env, key, lim, now) {
  await env.AUTH_DB.prepare("UPDATE rl SET c = c - 1 WHERE k = ? AND c > 0").bind(`${key}@${Math.floor(now / lim.win)}`).run();
}

async function reserveFailure(env, keys, now) {
  const taken = [];
  const b = Math.floor(now / (10 * MIN));
  const undo = async () => {
    for (const [k, lim] of taken) await unbump(env, k, lim, now);
  };
  for (const [k, lim] of keys) {
    taken.push([k, lim]);
    if ((await bump(env, k, lim, now)) > lim.max) {
      await undo();
      throw new HttpError(429, MSG.rate);
    }
  }
  const g = await env.AUTH_DB.prepare(
    "INSERT INTO alerts(bucket, fails) VALUES(?, 1) ON CONFLICT(bucket) DO UPDATE SET fails = fails + 1 RETURNING fails",
  ).bind(b).first();
  const release = async () => {
    try {
      await undo();
      await env.AUTH_DB.prepare("UPDATE alerts SET fails = fails - 1 WHERE bucket = ? AND fails > 0").bind(b).run();
    } catch {
    }
  };
  if (g.fails > BLOCK_FAILS) {
    await release();
    throw new HttpError(429, MSG.busy);
  }
  return release;
}

const MAX_DIST = 30;
const DIST_PARALLEL = 5;

function distOf(raw) {
  if (!Array.isArray(raw)) return null;
  if (raw.length && String(raw[0]).toLowerCase() === "too low") return { few: true };
  const values = raw.slice(0, 2000).map((x) => parseFloat(String(x).replace(",", "."))).filter((x) => Number.isFinite(x) && x >= 0 && x <= 20);
  if (values.length < 5) return { few: true };
  const bins = new Array(21).fill(0);
  for (const v of values) bins[Math.min(20, Math.trunc(v))]++;
  return { bins, n: values.length };
}

async function openScodoc(env, creds) {
  const sess = new CasSession(env);
  const sems = semestres(await getData(sess, "semestresEtudiant", "", creds));
  if (!sems.length) throw new AuthError("upstream");
  const read = async (sem) => releve(await getData(sess, "relevéEtudiant", "&semestre=" + encodeURIComponent(sem.id), creds), sem, sems);
  const late = async () => {
    const sem = previous(sems);
    return sem ? read(sem).catch(() => null) : null;
  };
  return { sess, sems, read, late };
}

const lateNotes = (r) => ({
  sem: r.semestre.id,
  notes: r.modules.flatMap((m) =>
    m.evals.filter((e) => e.note && isReal(e.note.value)).map((e) => ({ key: e.key, code: m.code, titre: m.titre, desc: e.desc, value: e.note.value, moy: e.note.moy })),
  ),
});

async function fetchReleve(env, creds, semId, distIds) {
  const { sess, sems, read, late } = await openScodoc(env, creds);
  const now = current(sems);
  const sem = (semId && sems.find((x) => x.id === semId)) || now;
  const out = await read(sem);
  const before = sem === now ? await late() : null;
  if (before) out.late = lateNotes(before);
  if (distIds && distIds.length) {
    const known = new Set(out.modules.flatMap((m) => m.evals.map((e) => e.id)));
    const dist = {};
    const queue = distIds.filter((x) => known.has(x)).slice(0, MAX_DIST);
    const worker = async () => {
      for (let id = queue.shift(); id !== undefined; id = queue.shift()) {
        try {
          dist[id] = distOf(await getData(sess, "listeNotes", "&eval=" + encodeURIComponent(id), creds));
        } catch {
          dist[id] = null;
        }
      }
    };
    await Promise.all(Array.from({ length: DIST_PARALLEL }, worker));
    out.dist = dist;
  }
  return out;
}

async function readEnvelope(req) {
  const len = Number(req.headers.get("content-length") || 0);
  if (len > MAX_BODY) throw new HttpError(413, MSG.invalid);
  const text = await req.text();
  if (text.length > MAX_BODY) throw new HttpError(413, MSG.invalid);
  try {
    return JSON.parse(text);
  } catch {
    throw new HttpError(400, MSG.invalid);
  }
}

function sessionInfo(req) {
  const pub = req.headers.get("x-sp-pub") || "";
  const ip = req.headers.get("x-sp-ip") || "";
  if (!/^[A-Za-z0-9_-]{22,64}$/.test(pub)) throw new HttpError(400, MSG.invalid);
  return { pub, ip: ipBucket(ip) };
}

async function loginOrRefresh(req, env, now, purpose) {
  const { pub, ip } = sessionInfo(req);
  const envelope = await readEnvelope(req);
  const isLogin = purpose === "login";
  const ipKey = (isLogin ? "ip:" : "ipr:") + (await hmacHex(env, "ip", ip));

  if (isLogin) {
    if ((await peek(env, ipKey + ":f", LIMITS.ipFail, now)) >= LIMITS.ipFail.max) throw new HttpError(429, MSG.rate);
    if ((await bump(env, ipKey, LIMITS.ipTry, now)) > LIMITS.ipTry.max) throw new HttpError(429, MSG.rate);
  }
  if ((await bump(env, "s:" + pub, LIMITS.sessTry, now)) > LIMITS.sessTry.max) throw new HttpError(429, MSG.rate);
  if (isLogin && (await globalFails(env, now)) >= BLOCK_FAILS) throw new HttpError(429, MSG.busy);

  let payload;
  try {
    payload = await openEnvelope(env, envelope, purpose, pub, now, await useNonceFactory(env));
  } catch (e) {
    if (e instanceof CryptoError) throw new HttpError(400, e.message === "expired" ? MSG.expired : MSG.invalid);
    throw e;
  }

  let creds = null;
  try {
    if (purpose === "login") {
      if (typeof payload.user !== "string" || typeof payload.pass !== "string") throw new HttpError(400, MSG.invalid);
      const user = payload.user.trim();
      if (!user || user.length > 128 || !payload.pass || payload.pass.length > 256) throw new HttpError(400, MSG.invalid);
      creds = { user, pass: payload.pass };
    } else {
      try {
        creds = await unseal(env, payload.sealed, pub, now);
      } catch {
        throw new HttpError(401, MSG.relogin, { relogin: true });
      }
    }
    payload.pass = null;
    payload.sealed = null;

    const userKey = (isLogin ? "u:" : "ur:") + (await hmacHex(env, "user", creds.user.toLowerCase()));
    const userIpFail = userKey + ":f:" + ipKey;
    if ((await peek(env, userIpFail, LIMITS.userFail, now)) >= LIMITS.userFail.max) throw new HttpError(429, MSG.rate);
    if ((await peek(env, userKey + ":fa", LIMITS.userFailAll, now)) >= LIMITS.userFailAll.max) throw new HttpError(429, MSG.rate);
    const perNet = isLogin ? LIMITS.userTry : LIMITS.userRefresh;
    if ((await bump(env, userKey + ":" + ipKey, perNet, now)) > perNet.max) throw new HttpError(429, MSG.rate);
    if ((await bump(env, userKey, LIMITS.userTryAll, now)) > LIMITS.userTryAll.max) throw new HttpError(429, MSG.rate);

    const wantSeal = purpose === "refresh" || payload.remember === true;
    const sealed = wantSeal ? await seal(env, creds, pub, now + SEAL_TTL) : null;
    const semId = typeof payload.sem === "string" && /^\d{1,12}$/.test(payload.sem) ? payload.sem : null;
    const distIds = Array.isArray(payload.dist)
      ? [...new Set(payload.dist.filter((x) => typeof x === "string" && /^\d{1,12}$/.test(x)))].slice(0, MAX_DIST)
      : null;

    const release = isLogin
      ? await reserveFailure(env, [[ipKey + ":f", LIMITS.ipFail], [userIpFail, LIMITS.userFail], [userKey + ":fa", LIMITS.userFailAll]], now)
      : null;
    let data;
    try {
      data = await fetchReleve(env, creds, semId, distIds);
    } catch (e) {
      if (e instanceof AuthError && e.code === "badcreds") {
        if (!isLogin) await recordFailure(env, { userFail: userIpFail, userFailAll: userKey + ":fa" }, now);
        throw new HttpError(401, isLogin ? MSG.badcreds : MSG.changed, { relogin: !isLogin });
      }
      if (release && !(e instanceof AuthError && e.code === "refused")) await release();
      throw new HttpError(502, MSG.upstream);
    }
    if (release) await release();
    return { releve: data, sealed: purpose === "login" ? sealed : undefined };
  } finally {
    if (creds) {
      creds.pass = null;
      creds.user = null;
    }
    creds = null;
  }
}

const NOTIFY_STALE = 14 * 24 * 60 * MIN;
const MAX_SEEN = 800;

async function watchedNotes(env, pub, creds) {
  const { sems, read, late } = await openScodoc(env, creds);
  const releves = [await read(current(sems)), await late()].filter(Boolean);
  return Promise.all(releves.map(async (r) => ({ mark: await semesterMark(env, pub, r.semestre.id), notes: await noteHashes(env, pub, r) })));
}

const seenAfter = (watched, old) => JSON.stringify([...new Set([...watched.flatMap((w) => [w.mark, ...w.notes.map((n) => n.h)]), ...old])].slice(0, MAX_SEEN));

async function notifyEnable(req, env, now) {
  const { pub, ip } = sessionInfo(req);
  const envelope = await readEnvelope(req);
  const ipKey = "ip:" + (await hmacHex(env, "ip", ip));
  if ((await bump(env, "n:" + pub, LIMITS.userTry, now)) > LIMITS.userTry.max) throw new HttpError(429, MSG.rate);
  if ((await bump(env, ipKey, LIMITS.ipTry, now)) > LIMITS.ipTry.max) throw new HttpError(429, MSG.rate);
  let payload;
  try {
    payload = await openEnvelope(env, envelope, "notify", pub, now, await useNonceFactory(env));
  } catch (e) {
    if (e instanceof CryptoError) throw new HttpError(400, e.message === "expired" ? MSG.expired : MSG.invalid);
    throw e;
  }
  let creds;
  try {
    creds = await unseal(env, payload.sealed, pub, now);
  } catch {
    throw new HttpError(401, MSG.relogin, { relogin: true });
  }
  payload.sealed = null;
  try {
    const stored = await wrapCreds(env, pub, creds);
    let watched;
    try {
      watched = await watchedNotes(env, pub, creds);
    } catch (e) {
      if (e instanceof NotifyError) throw e;
      if (e instanceof AuthError && e.code === "badcreds") throw new HttpError(401, MSG.changed, { relogin: true });
      throw new HttpError(502, MSG.upstream);
    }
    const uh = await hmacHex(env, "notify-user", creds.user.toLowerCase());
    await env.AUTH_DB.prepare(
      "INSERT INTO notify(pub, kv, wdek, creds, seen, created, last_ok, uh) VALUES(?, ?, ?, ?, ?, ?, ?, ?) " +
        "ON CONFLICT(pub) DO UPDATE SET kv = excluded.kv, wdek = excluded.wdek, creds = excluded.creds, seen = excluded.seen, last_ok = excluded.last_ok, uh = excluded.uh",
    ).bind(pub, stored.kv, stored.wdek, stored.creds, seenAfter(watched, []), now, now, uh).run();
    await env.AUTH_DB.prepare(
      "DELETE FROM notify WHERE uh = ? AND pub NOT IN (SELECT pub FROM notify WHERE uh = ? ORDER BY last_ok DESC LIMIT ?)",
    ).bind(uh, uh, NOTIFY_PER_ACCOUNT).run();
    return { ok: true, enabled: true };
  } catch (e) {
    if (e instanceof NotifyError) throw new HttpError(500, MSG.server);
    throw e;
  } finally {
    creds.pass = null;
    creds.user = null;
  }
}

async function notifyCheck(req, env, now) {
  const { pub } = sessionInfo(req);
  const row = await env.AUTH_DB.prepare("SELECT * FROM notify WHERE pub = ?").bind(pub).first();
  if (!row) return { gone: true };
  let creds;
  try {
    creds = await unwrapCreds(env, row);
  } catch {
    return { error: true };
  }
  try {
    let watched;
    try {
      watched = await watchedNotes(env, pub, creds);
    } catch (e) {
      if (e instanceof AuthError && e.code === "badcreds") {
        await env.AUTH_DB.prepare("DELETE FROM notify WHERE pub = ?").bind(pub).run();
        return { gone: true, badcreds: true };
      }
      return { error: true };
    }
    let old = [];
    try {
      old = JSON.parse(row.seen).filter((x) => typeof x === "string");
    } catch {
      old = [];
    }
    const before = new Set(old);
    const unmarked = !old.some(isMark);
    const known = watched.filter((w, i) => before.has(w.mark) || (unmarked && i === 0 && w.notes.some((x) => before.has(x.h))));
    const fresh = known.flatMap((w) => w.notes).filter((x) => !before.has(x.h));
    await env.AUTH_DB.prepare("UPDATE notify SET seen = ?, last_ok = ? WHERE pub = ?").bind(seenAfter(watched, old), now, pub).run();
    return { fresh: fresh.length, modules: [...new Set(fresh.map((x) => x.code))].slice(0, 5) };
  } finally {
    creds.pass = null;
    creds.user = null;
  }
}

async function notifyForget(req, env) {
  const { pub } = sessionInfo(req);
  const r = await env.AUTH_DB.prepare("DELETE FROM notify WHERE pub = ?").bind(pub).run();
  return { ok: true, erased: r.meta.changes > 0 };
}

async function notifyStatus(req, env) {
  const { pub } = sessionInfo(req);
  const row = await env.AUTH_DB.prepare("SELECT created, last_ok FROM notify WHERE pub = ?").bind(pub).first();
  return row ? { stored: true, since: row.created, lastCheck: row.last_ok } : { stored: false };
}

async function notifyMaintenance(env, now) {
  await env.AUTH_DB.prepare("DELETE FROM notify WHERE last_ok < ?").bind(now - NOTIFY_STALE).run();
  const rows = (await env.AUTH_DB.prepare("SELECT pub, kv, wdek FROM notify WHERE kv <> ? LIMIT 200").bind(masterKeyVersion(env)).all()).results;
  for (const row of rows) {
    try {
      const w = await rewrap(env, row);
      if (w) await env.AUTH_DB.prepare("UPDATE notify SET kv = ?, wdek = ? WHERE pub = ? AND kv = ?").bind(w.kv, w.wdek, row.pub, row.kv).run();
    } catch {
    }
  }
}

async function route(req, env, now) {
  const url = new URL(req.url);
  const p = url.pathname;
  if (p === "/pubkey" && req.method === "GET") return publicKey(env);
  if (p === "/login" && req.method === "POST") return loginOrRefresh(req, env, now, "login");
  if (p === "/refresh" && req.method === "POST") return loginOrRefresh(req, env, now, "refresh");
  if (p === "/notify/enable" && req.method === "POST") return notifyEnable(req, env, now);
  if (p === "/notify/check" && req.method === "POST") return notifyCheck(req, env, now);
  if (p === "/notify/forget" && req.method === "POST") return notifyForget(req, env);
  if (p === "/notify/status" && req.method === "GET") return notifyStatus(req, env);
  if (p === "/alerts" && req.method === "GET") {
    const b = Math.floor(now / (10 * MIN));
    const row = await env.AUTH_DB.prepare("SELECT fails, notified FROM alerts WHERE bucket = ?").bind(b).first();
    const fails = row ? row.fails : 0;
    const fire = fails > ALERT_FAILS && row && !row.notified
      ? (await env.AUTH_DB.prepare("UPDATE alerts SET notified = 1 WHERE bucket = ? AND notified = 0").bind(b).run()).meta.changes === 1
      : false;
    return { fails, alert: fire };
  }
  throw new HttpError(404, MSG.invalid);
}

export default {
  async fetch(req, env, ctx) {
    const now = Date.now();
    try {
      const res = json(await route(req, env, now));
      if (Math.random() < 0.05) ctx.waitUntil(purge(env, now).catch(() => {}));
      return res;
    } catch (e) {
      if (e instanceof HttpError) return json({ error: e.message, ...e.extra }, e.status);
      return json({ error: MSG.server }, 500);
    }
  },
  async scheduled(event, env, ctx) {
    ctx.waitUntil(purge(env, Date.now()).catch(() => {}));
    ctx.waitUntil(notifyMaintenance(env, Date.now()).catch(() => {}));
  },
};
