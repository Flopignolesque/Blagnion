import assert from "node:assert/strict";
import fs from "node:fs";
import { test } from "node:test";
import vm from "node:vm";

const SCODOC = "https://scodocetudiant.iut-blagnac.fr";
const FORM =
  '<form method="post" action="/login?service=x"><input name="username" type="text"><input name="password" type="password"><input type="hidden" name="execution" value="e1"></form>';

function widget({ casHost = "https://authc.univ-toulouse.fr" } = {}) {
  const src = fs
    .readFileSync(new URL("../../../ios/ScoDocPrime.js", import.meta.url), "utf8")
    .replace(/if \(!globalThis\.__SCODOCPRIME_TEST__\)[\s\S]*$/, "globalThis.api = { runWidget, saveCreds, getCreds, clearCreds, storeCookies, currentSemester, isoDay, summarize, fmt };");
  const files = new Map([["/Documents/scodocprime/cookies.json", '{"ancien":{"TGC":"ticket"}}']]);
  const keychain = new Map();
  const sent = [];
  class Request {
    constructor(url) {
      this.url = url;
    }
    async loadString() {
      const u = new URL(this.url);
      sent.push({ method: this.method, host: u.hostname, body: this.body || "" });
      this.response = { statusCode: 200, headers: {}, cookies: [], url: this.url };
      if (u.origin === SCODOC && u.pathname === "/services/data.php") return JSON.stringify({ redirect: "/services/doAuth.php" });
      if (u.origin === SCODOC) {
        this.response.statusCode = 302;
        this.response.headers.Location = casHost + "/login?service=x";
        return "";
      }
      this.response.cookies = [{ name: "TGC", value: "ticket-du-cas", domain: u.hostname }];
      return FORM;
    }
  }
  const any = new Proxy(function () {}, { get: (_, k) => (k === Symbol.toPrimitive ? () => "" : any), apply: () => any, construct: () => any, set: () => true });
  const ctx = {
    console, URL, Request,
    FileManager: {
      local: () => ({
        documentsDirectory: () => "/Documents",
        joinPath: (a, b) => a + "/" + b,
        fileExists: (p) => files.has(p) || p.endsWith("scodocprime"),
        createDirectory() {},
        readString: (p) => files.get(p),
        writeString: (p, v) => files.set(p, v),
        remove: (p) => files.delete(p),
      }),
    },
    Keychain: { contains: (k) => keychain.has(k), get: (k) => keychain.get(k), set: (k, v) => keychain.set(k, v), remove: (k) => keychain.delete(k) },
    ListWidget: any, LinearGradient: any, Color: any, Point: any, Font: any, Script: any, Alert: any, WebView: any, config: { widgetFamily: "small" },
  };
  ctx.globalThis = ctx;
  vm.createContext(ctx);
  vm.runInContext(src, ctx);
  return { api: ctx.api, files, keychain, posts: () => sent.filter((x) => x.method === "POST") };
}

test("un mot de passe refusé n'est envoyé qu'une fois", async () => {
  const w = widget();
  w.api.saveCreds({ user: "etu.test", pass: "ancien" });
  for (let i = 0; i < 6; i++) await w.api.runWidget();
  assert.equal(w.posts().length, 1);
  w.api.saveCreds({ user: "etu.test", pass: "nouveau" });
  await w.api.runWidget();
  assert.equal(w.posts().length, 2);
});

test("le mot de passe ne part que vers le CAS", async () => {
  for (const casHost of ["https://pages-perso.univ-tlse2.fr", "https://scodocetudiant.iut-blagnac.fr:8443", "https://evil.example"]) {
    const w = widget({ casHost });
    w.api.saveCreds({ user: "etu.test", pass: "secret" });
    await w.api.runWidget();
    assert.equal(w.posts().length, 0, casHost);
  }
});

test("les cookies de connexion restent dans le trousseau", async () => {
  const w = widget();
  w.api.saveCreds({ user: "etu.test", pass: "secret" });
  await w.api.runWidget();
  assert.ok(![...w.files.values()].some((v) => String(v).includes("ticket")));
  w.api.clearCreds();
  assert.equal(w.keychain.size, 0);
});

test("le semestre affiché est celui en cours, pas le suivant déjà créé", () => {
  const { currentSemester, isoDay } = widget().api;
  const s1 = { id: "10", debut: isoDay("2026-09-01"), fin: isoDay("22/01/2027") };
  const s2 = { id: "20", debut: isoDay("25/01/2027"), fin: isoDay("2027-07-02T00:00:00") };
  assert.equal(currentSemester([s1, s2], "2026-12-24").id, "10");
  assert.equal(currentSemester([s1, s2], "2027-01-23").id, "10");
  assert.equal(currentSemester([s1, s2], "2027-02-01").id, "20");
  assert.equal(currentSemester([{ id: "3" }, { id: "7" }], "2027-02-01").id, "7");
});

test("l'UE de sport n'est pas une compétence", () => {
  const { summarize } = widget().api;
  const r = summarize({ relevé: { semestre: {}, ues: { "UE1.1": { titre: "Administrer", moyenne: { value: "12" } }, Sport: { type: 1, titre: "Bonus sport" } } } }, { titre: "S1" });
  assert.deepEqual([...r.ues].map((u) => u.code), ["UE1.1"]);
});

test("début de semestre : ni « ~ » ni UE vide, et la date de début sert de date", () => {
  const { summarize, fmt } = widget().api;
  const r = summarize({
    relevé: {
      semestre: { notes: { value: "~", moy: "~" }, rang: { value: "~", total: 84 } },
      ues: { "UE1.1": { titre: "Administrer", moyenne: { value: "~", rang: "~" }, ressources: { "R1.01": { coef: 1 } } }, "UE1.2": { titre: "Vide" } },
      ressources: { "R1.01": { titre: "Réseaux", evaluations: [{ id: 1, date_debut: "2026-10-05T08:00:00", note: { value: "12" } }] } },
    },
  }, { titre: "S1" });
  assert.equal(fmt(r.moyenne), "–");
  assert.equal(r.rang, null);
  assert.deepEqual([...r.ues].map((u) => [u.code, fmt(u.moy), u.rang]), [["UE1.1", "–", null]]);
  assert.equal(r.latest[0].date, "2026-10-05T08:00:00");
});
