import { test } from "node:test";
import assert from "node:assert/strict";
import { CasSession } from "../../../auth/src/cas.js";

function stub(responses) {
  const calls = [];
  globalThis.fetch = async (url, init) => {
    calls.push({ url, init });
    const r = responses.shift();
    return new Response(r.body ?? "", { status: r.status, headers: r.headers || {} });
  };
  return calls;
}

test("307 vers un autre hôte : le formulaire n'est pas renvoyé", async () => {
  const calls = stub([{ status: 307, headers: { location: "https://scodocetudiant.iut-blagnac.fr/x" } }]);
  const s = new CasSession({});
  await assert.rejects(s.request("https://authc.univ-toulouse.fr/cas/login", { method: "POST", body: "password=secret" }), { code: "blocked" });
  assert.equal(calls.length, 1);
});

test("307 sur le même hôte : suivi", async () => {
  const calls = stub([
    { status: 307, headers: { location: "/cas/login2" } },
    { status: 200, body: "ok" },
  ]);
  const r = await new CasSession({}).request("https://authc.univ-toulouse.fr/cas/login", { method: "POST", body: "password=secret" });
  assert.equal(r.body, "ok");
  assert.equal(calls[1].init.body, "password=secret");
});

test("cookie Domain=fr ignoré (reste sur l'hôte qui l'a posé)", () => {
  const s = new CasSession({});
  s.storeCookies("authc.univ-toulouse.fr", new Response("", { headers: [["set-cookie", "TGC=abc; Domain=.fr; Path=/"]] }));
  assert.equal(s.cookieHeader("scodocetudiant.iut-blagnac.fr"), "");
  assert.equal(s.cookieHeader("authc.univ-toulouse.fr"), "TGC=abc");
});
