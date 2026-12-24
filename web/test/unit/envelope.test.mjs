import assert from "node:assert/strict";
import { test } from "node:test";
import { sealForServer } from "../../public/js/envelope.js";

test("la taille de l'enveloppe ne dit rien de la longueur du mot de passe", async () => {
  const pair = await crypto.subtle.generateKey({ name: "ECDH", namedCurve: "P-256" }, true, ["deriveBits"]);
  const jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  const size = async (pass) => JSON.stringify(await sealForServer({ kid: "t1", jwk }, "login", "A".repeat(24), { user: "camille.test", pass, remember: true })).length;
  const sizes = new Set(await Promise.all([8, 9, 12, 24, 40].map((n) => size("x".repeat(n)))));
  assert.equal(sizes.size, 1);
});
