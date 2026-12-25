import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { releve as parse } from "../../../auth/src/releve.js";
import { compute, hardestUe, open, pending, moduleOrder, realNote, solve } from "../../public/js/sim.js";

const raw = JSON.parse(fs.readFileSync(new URL("../fixtures/releve-sim.json", import.meta.url)));

function releve(ue1 = "12.40", ue2 = "08.00", gen = "10.20") {
  const c = structuredClone(raw);
  c.ues["UE1.1"].moyenne.value = ue1;
  c.ues["UE1.2"].moyenne.value = ue2;
  c.semestre.notes.value = gen;
  return parse(c);
}
const near = (expected, actual) => {
  assert.notEqual(actual, null);
  assert.ok(Math.abs(expected - actual) < 1e-9, `${actual} ≠ ${expected}`);
};

test("calcul de l'appli : règles de ScoDoc", () => {
  const res = compute(releve(), {}, { calibrate: false });
  near(12.4, res.ues["UE1.1"]);
  near(8.0, res.ues["UE1.2"]);
  near(10.2, res.general);
});

test("notes réelles : exactement ce que montre ScoDoc", () => {
  const res = compute(releve("13.00", "09.10", "11.05"));
  near(13.0, res.ues["UE1.1"]);
  near(9.1, res.ues["UE1.2"]);
  near(11.05, res.general);
});

test("une note simulée ajoute son effet par-dessus ScoDoc", () => {
  const res = compute(releve("13.00", "09.10", "11.05"), { "R1.01|3": 20 });
  near(14.2, res.ues["UE1.1"]);
  near(9.1, res.ues["UE1.2"]);
  near(11.65, res.general);
});

test("restantes : ni rattrapages ni évals sans poids", () => {
  assert.deepEqual(pending(releve()).map((p) => p.eval.key), ["R1.01|3"]);
});

test("ABS : vaut 0 et peut être simulée, pas EXC ni une note en attente", () => {
  const r = releve();
  const evals = r.modules.flatMap((m) => m.evals);
  const abs = evals.find((e) => e.key === "SAE1.01|8");
  assert.equal(realNote(abs), 0);
  assert.equal(realNote(evals.find((e) => e.key === "SAE1.01|7")), 14);
  assert.equal(realNote(evals.find((e) => e.key === "R1.01|3")), null);
  assert.equal(realNote({ ...abs, note: { value: "EXC" } }), null);
  near(12.4, compute(r, { [abs.key]: 0 }).ues["UE1.1"]);
  const better = compute(r, { [abs.key]: 10 });
  near(14.4, better.ues["UE1.1"]);
  near(12, better.ues["UE1.2"]);
});

test("matières triées : ressources puis SAÉ, nombres comparés comme des nombres", () => {
  const m = (code, sae) => ({ code, sae, evals: [] });
  const mods = [m("SAÉ1.02", true), m("R1.10", false), m("R1.02", false), m("SAÉ1.01", true), m("R1.01", false), m("R1.2", false)];
  assert.deepEqual(mods.sort(moduleOrder).map((x) => x.code), ["R1.01", "R1.02", "R1.2", "R1.10", "SAÉ1.01", "SAÉ1.02"]);
});

test("semestre sans évaluation : rien en attente, pas de NaN", () => {
  const r = parse({ semestre: { notes: { value: "~" } }, ues: {}, ressources: {}, saes: {} });
  assert.deepEqual(pending(r), []);
  const res = compute(r);
  assert.equal(res.general, null);
  assert.ok(!Object.values(res.ues).some((v) => Number.isNaN(v)));
});

test("solveur : la note trouvée est la plus petite qui suffit, malgré le rattrapage", () => {
  const r = releve();
  const need = solve(r, {}, { kind: "general", value: 10.5 });
  assert.deepEqual(need, { kind: "atLeast", note: 18 });
  const general = (x) => compute(r, { "R1.01|3": x }).general;
  assert.ok(general(need.note) >= 10.5 - 1e-9 && general(need.note - 0.01) < 10.5);
  assert.equal(solve(releve(), {}, { kind: "general", value: 12 }).kind, "impossible");
  assert.deepEqual(solve(releve(), {}, { kind: "general", value: 5 }), { kind: "safe" });
});

test("solveur : les notes tapées restent, seules les autres évals bougent", () => {
  const r = releve();
  assert.deepEqual(open(r, { "R1.01|3": 4 }), []);
  assert.deepEqual(solve(r, { "R1.01|3": 20 }, { kind: "general", value: 10.5 }), { kind: "safe" });
  assert.deepEqual(solve(r, { "R1.01|3": 0 }, { kind: "general", value: 10.5 }), { kind: "impossible", note: null });
});

test("solveur : une UE sans évaluation n'est ni validée ni perdue", () => {
  const c = structuredClone(raw);
  c.ues["UE1.3"] = { titre: "Vide", moyenne: { value: "~" }, ressources: { "R1.09": { coef: 2, moyenne: "~" } }, saes: {} };
  const r = parse(c);
  assert.deepEqual(solve(r, {}, { kind: "ue", code: "UE1.3", value: 10 }), { kind: "nothing" });
  assert.notEqual(solve(r, {}, { kind: "allUes", value: 10 }).kind, "nothing");
  assert.notEqual(hardestUe(r, {}, 10), "UE1.3");
});
