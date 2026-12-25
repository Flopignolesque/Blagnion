import { test } from "node:test";
import assert from "node:assert/strict";
import { webcrypto } from "node:crypto";
import { envAad, envInfo, b64uDec } from "../../public/js/envelope.js";

const pair = await webcrypto.subtle.generateKey({ name: "ECDH", namedCurve: "P-256" }, true, ["deriveBits"]);
const jwk = await webcrypto.subtle.exportKey("jwk", pair.publicKey);

async function openEnvelope(e, purpose, pub) {
  const epk = await webcrypto.subtle.importKey("raw", b64uDec(e.epk), { name: "ECDH", namedCurve: "P-256" }, false, []);
  const shared = await webcrypto.subtle.deriveBits({ name: "ECDH", public: epk }, pair.privateKey, 256);
  const ikm = await webcrypto.subtle.importKey("raw", shared, "HKDF", false, ["deriveKey"]);
  const key = await webcrypto.subtle.deriveKey({ name: "HKDF", hash: "SHA-256", salt: b64uDec(e.salt), info: envInfo(e.kid) }, ikm, { name: "AES-GCM", length: 256 }, false, ["decrypt"]);
  const clear = await webcrypto.subtle.decrypt({ name: "AES-GCM", iv: b64uDec(e.iv), additionalData: envAad(e.kid, purpose, pub) }, key, b64uDec(e.ct));
  return JSON.parse(new TextDecoder().decode(clear));
}

let copies = 0;
async function client({ sessions, answers, ahead = 0 }) {
  const calls = [];
  const reply = (status, body, headers = {}) => new Response(JSON.stringify(body), { status, headers });
  globalThis.fetch = async (path, init = {}) => {
    calls.push({ path, csrf: init.headers?.["x-csrf"], body: init.body ? JSON.parse(init.body) : null });
    if (path === "/api/session") return reply(200, sessions.length > 1 ? sessions.shift() : sessions[0]);
    if (path === "/api/notes/pubkey") return reply(200, { kid: "k1", jwk: { x: jwk.x, y: jwk.y } }, { date: new Date(Date.now() + ahead).toUTCString() });
    const next = answers.length > 1 ? answers.shift() : answers[0];
    if (next instanceof Error) throw next;
    return reply(next[0], next[1]);
  };
  const api = await import(`../../public/js/api.js?copie=${++copies}`);
  return { api, calls, sent: () => calls.filter((c) => c.path === "/api/notes/refresh") };
}

const A = { csrf: "c-a", pub: "pub-a" };
const A2 = { csrf: "c-a2", pub: "pub-a" };
const B = { csrf: "c-b", pub: "pub-b" };

test("jeton d'un autre onglet refusé : la session est relue et la demande repart une seule fois", async () => {
  const { api, sent } = await client({ sessions: [A, A2], answers: [[403, { error: "Requête refusée" }], [200, { ok: 1 }]] });
  assert.deepEqual(await api.sealedPost("/api/notes/refresh", "refresh", { blob: "x" }), { ok: 1 });
  assert.deepEqual(sent().map((c) => c.csrf), ["c-a", "c-a2"]);
  assert.notEqual(sent()[0].body.ct, sent()[1].body.ct);
});

test("toujours refusé : pas de boucle", async () => {
  const { api, sent } = await client({ sessions: [A, A2], answers: [[403, { error: "Requête refusée" }]] });
  await assert.rejects(api.sealedPost("/api/notes/refresh", "refresh", {}), (e) => e.status === 403);
  assert.equal(sent().length, 2);
});

test("autre session : un mot de passe gardé pour l'ancienne n'est pas renvoyé, une connexion oui", async () => {
  const one = await client({ sessions: [A, B], answers: [[403, { error: "Requête refusée" }], [200, { ok: 1 }]] });
  await assert.rejects(one.api.sealedPost("/api/notes/refresh", "refresh", { blob: "x" }), (e) => e.status === 403);
  assert.equal(one.sent().length, 1);
  const two = await client({ sessions: [A, B], answers: [[403, { error: "Requête refusée" }], [200, { ok: 1 }]] });
  assert.deepEqual(await two.api.sealedPost("/api/notes/refresh", "login", { user: "u" }), { ok: 1 });
  assert.equal((await openEnvelope(two.sent()[1].body, "login", "pub-b")).user, "u");
});

test("mot de passe refusé : jamais renvoyé tout seul", async () => {
  const { api, sent } = await client({ sessions: [A], answers: [[401, { error: "Identifiant ou mot de passe incorrect" }]] });
  await assert.rejects(api.sealedPost("/api/notes/refresh", "login", {}), (e) => e.status === 401);
  assert.equal(sent().length, 1);
});

test("clé du serveur changée : elle est relue avant de réessayer", async () => {
  const { api, calls, sent } = await client({ sessions: [A], answers: [[400, { error: "Requête invalide" }], [200, { ok: 1 }]] });
  assert.deepEqual(await api.sealedPost("/api/notes/refresh", "refresh", {}), { ok: 1 });
  assert.equal(calls.filter((c) => c.path === "/api/notes/pubkey").length, 2);
  assert.equal(sent().length, 2);
});

test("téléphone mal à l'heure : l'enveloppe porte l'heure du serveur", async () => {
  for (const ahead of [2 * 3600_000, -40 * 60_000]) {
    const { api, sent } = await client({ sessions: [A], answers: [[200, { ok: 1 }]], ahead });
    await api.sealedPost("/api/notes/refresh", "refresh", {});
    const { ts } = await openEnvelope(sent()[0].body, "refresh", "pub-a");
    assert.ok(Math.abs(ts - (Date.now() + ahead)) < 5000, `décalage ${ahead}`);
  }
  const { api, sent } = await client({ sessions: [A], answers: [[200, { ok: 1 }]], ahead: 10_000 });
  await api.sealedPost("/api/notes/refresh", "refresh", {});
  assert.ok(Math.abs((await openEnvelope(sent()[0].body, "refresh", "pub-a")).ts - Date.now()) < 5000);
});

test("pas de réseau, serveur trop lent : deux messages différents", async () => {
  const off = await client({ sessions: [A], answers: [new TypeError("Failed to fetch")] });
  await assert.rejects(off.api.sealedPost("/api/notes/refresh", "refresh", {}), (e) => e.status === 0 && /Pas de connexion/.test(e.message));
  assert.equal(off.sent().length, 1);
  const slow = await client({ sessions: [A], answers: [Object.assign(new Error("x"), { name: "TimeoutError" })] });
  await assert.rejects(slow.api.sealedPost("/api/notes/refresh", "refresh", {}), (e) => e.status === 0 && /trop de temps/.test(e.message));
});
