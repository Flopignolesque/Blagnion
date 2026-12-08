import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { crousMenu, edtFetch, edtTarget, parseCrousMenu } from "../../src/upstream.js";

const FLOP = "https://flopedt.iut-blagnac.fr";
const html = fs.readFileSync(new URL("../fixtures/crous-blagnac.html", import.meta.url), "utf8");

test("EDT : les chemins de l'appli sont relayés vers flopEDT", () => {
  assert.equal(edtTarget("api/fetch/scheduledcourses/", "?dept=INFO&week=49&year=2026&work_copy=0"), `${FLOP}/fr/api/fetch/scheduledcourses/?dept=INFO&week=49&year=2026&work_copy=0`);
  assert.equal(edtTarget("api/groups/structural/tree/", "?dept=GIM"), `${FLOP}/fr/api/groups/structural/tree/?dept=GIM`);
  for (const p of ["api/fetch/constraints/", "api/groups/transversal/", "api/user/tutor/", "api/rooms/all/"]) assert.ok(edtTarget(p, "?dept=INFO"), p);
  assert.equal(edtTarget("edt/INFO/fetch_all_modules_with_desc", ""), `${FLOP}/fr/edt/INFO/fetch_all_modules_with_desc`);
  assert.equal(edtTarget("ics/INFO/", ""), `${FLOP}/fr/ics/INFO/`);
  assert.equal(edtTarget("", ""), `${FLOP}/`);
});

test("EDT : tout le reste est refusé (admin, .., autre hôte, paramètres inconnus)", () => {
  for (const [p, q] of [
    ["admin/", ""],
    ["api/admin/", "?dept=INFO"],
    ["api/fetch/../../admin/", "?dept=INFO"],
    ["api/fetch/scheduledcourses/..", "?dept=INFO"],
    ["//evil.example/api/fetch/constraints/", "?dept=INFO"],
    ["https://evil.example/", ""],
    ["edt/../admin/fetch_all_modules_with_desc", ""],
    ["edt/IN%2FFO/fetch_all_modules_with_desc", ""],
    ["ics/INFO/extra/", ""],
    ["api/fetch/scheduledcourses/", "?dept=INFO&url=https://evil.example"],
    ["api/fetch/scheduledcourses/", "?dept=IN/FO"],
  ]) {
    assert.equal(edtTarget(p, q), null, `${p}${q}`);
  }
});

test("EDT : réponse gardée 10 min (Cache API), puis redemandée", async () => {
  const store = new Map();
  const cache = { match: async (k) => store.get(k)?.clone(), put: async (k, r) => store.set(k, r) };
  let calls = 0;
  let clock = 0;
  const fetch = async (url) => (calls++, new Response(JSON.stringify([{ url }]), { headers: { "content-type": "application/json" } }));
  const target = edtTarget("api/rooms/all/", "?dept=INFO");
  const a = await edtFetch(target, { fetch, cache, now: () => clock });
  assert.equal(a.status, 200);
  assert.deepEqual(await a.json(), [{ url: target }]);
  await edtFetch(target, { fetch, cache, now: () => (clock = 9 * 60_000) });
  assert.equal(calls, 1, "servi depuis le cache");
  await edtFetch(target, { fetch, cache, now: () => (clock = 11 * 60_000) });
  assert.equal(calls, 2, "redemandé après 10 min");
});

test("EDT : erreur de flopEDT -> 502, rien en cache", async () => {
  const store = new Map();
  const cache = { match: async (k) => store.get(k), put: async (k, r) => store.set(k, r) };
  const r = await edtFetch(edtTarget("api/rooms/all/", "?dept=INFO"), { fetch: async () => new Response("x", { status: 500 }), cache, now: () => 0 });
  assert.equal(r.status, 502);
  assert.equal(store.size, 0);
});

test("Crous : les 3 jours de la page, comme edt/Crous.kt", () => {
  const menu = parseCrousMenu(html);
  assert.deepEqual(menu.map((d) => d.date), ["2026-11-25", "2026-11-26", "2026-11-27"]);
  assert.equal(menu[0].meals.length, 1);
  assert.equal(menu[0].meals[0].title, "Déjeuner");
  assert.deepEqual(menu[0].meals[0].sections.map((s) => s.title), ["Entrées", "Menu traditionnel", "Desserts"]);
  const thu = menu[1].meals[0];
  assert.deepEqual(thu.sections[1].items, ["Cordon bleu à la bolognaise", "Poisson du jour", "Crumble butternut, pomme de terre", "Channa massala riz", "Poêlée rustique"]);
  assert.equal(thu.subjectToChange, true);
  assert.equal(menu[2].meals[0].subjectToChange, false);
  assert.ok(thu.sections[0].items.includes("Macédoine, œuf"));
  assert.deepEqual(parseCrousMenu("<html><body>Fermé</body></html>"), []);
});

test("Crous : entités HTML décodées", () => {
  const h =
    '<div class="menu"><time datetime="2026-12-01">x</time><div class="meal"><h4 class="meal_title">D&eacute;jeuner</h4>' +
    '<ul class="meal_foodies"><li>PLATS<ul><li>Poulet &amp; frites</li><li>Cr&#232;me br&ucirc;l&eacute;e</li></ul></li></ul></div></div>';
  const [day] = parseCrousMenu(h);
  assert.equal(day.meals[0].title, "Déjeuner");
  assert.deepEqual(day.meals[0].sections[0], { title: "Plats", items: ["Poulet & frites", "Crème brûlée"] });
});

test("Crous : menu gardé 1 h ; page injoignable -> liste vide", async () => {
  const store = new Map();
  const cache = { match: async (k) => store.get(k)?.clone(), put: async (k, r) => store.set(k, r) };
  let calls = 0;
  const fetch = async () => (calls++, new Response(html));
  assert.equal((await crousMenu({ fetch, cache, now: () => 0 })).length, 3);
  assert.equal((await crousMenu({ fetch, cache, now: () => 59 * 60_000 })).length, 3);
  assert.equal(calls, 1);
  assert.deepEqual(await crousMenu({ fetch: async () => { throw new Error("réseau"); }, cache: { match: async () => undefined, put: async () => {} }, now: () => 0 }), []);
});
