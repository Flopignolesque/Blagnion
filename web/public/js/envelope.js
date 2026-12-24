const te = new TextEncoder();

export function b64uEnc(bytes) {
  let s = "";
  const b = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < b.length; i++) s += String.fromCharCode(b[i]);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

export function b64uDec(str) {
  const s = String(str).replace(/-/g, "+").replace(/_/g, "/");
  const bin = atob(s + "===".slice((s.length + 3) % 4));
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

export const envAad = (kid, purpose, pub) => te.encode(`sp-env-v1|${kid}|${purpose}|${pub}`);
export const envInfo = (kid) => te.encode(`scodocprime/env/v1|${kid}`);

function rand(n) {
  const a = new Uint8Array(n);
  crypto.getRandomValues(a);
  return a;
}

export async function sealForServer(serverKey, purpose, pub, payload, now = Date.now()) {
  const srv = await crypto.subtle.importKey(
    "jwk",
    { kty: "EC", crv: "P-256", x: serverKey.jwk.x, y: serverKey.jwk.y, ext: true },
    { name: "ECDH", namedCurve: "P-256" },
    false,
    [],
  );
  const eph = await crypto.subtle.generateKey({ name: "ECDH", namedCurve: "P-256" }, true, ["deriveBits"]);
  const shared = await crypto.subtle.deriveBits({ name: "ECDH", public: srv }, eph.privateKey, 256);
  const ikm = await crypto.subtle.importKey("raw", shared, "HKDF", false, ["deriveKey"]);
  const salt = rand(32);
  const key = await crypto.subtle.deriveKey(
    { name: "HKDF", hash: "SHA-256", salt, info: envInfo(serverKey.kid) },
    ikm,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt"],
  );
  const iv = rand(12);
  const body = { ...payload, ts: now, nonce: b64uEnc(rand(16)), pad: "" };
  body.pad = "0".repeat((512 - (te.encode(JSON.stringify(body)).length % 512)) % 512);
  const clear = te.encode(JSON.stringify(body));
  const ct = await crypto.subtle.encrypt({ name: "AES-GCM", iv, additionalData: envAad(serverKey.kid, purpose, pub) }, key, clear);
  clear.fill(0);
  const epk = await crypto.subtle.exportKey("raw", eph.publicKey);
  return { v: 1, kid: serverKey.kid, epk: b64uEnc(epk), salt: b64uEnc(salt), iv: b64uEnc(iv), ct: b64uEnc(ct) };
}
