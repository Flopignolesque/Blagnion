import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { releve } from "../../../auth/src/releve.js";

const raw = JSON.parse(fs.readFileSync(new URL("../fixtures/releve-sim.json", import.meta.url)));
const evalsOf = (r, code) => r.modules.find((m) => m.code === code).evals;

test("une évaluation garde ses poids par UE et son type", () => {
  const e = evalsOf(releve(raw), "R1.01").find((x) => x.key === "R1.01|3");
  assert.equal(e.type, 0);
  assert.deepEqual(e.poids, { "UE1.1": 1, "UE1.2": 1 });
  assert.equal(e.coef, 1);
});

test("un rattrapage a le type 1 et pas de coef", () => {
  const e = evalsOf(releve(raw), "R1.01").find((x) => x.key === "R1.01|4");
  assert.equal(e.type, 1);
  assert.equal(e.coef, null);
});

test("sans poids, poids vaut null ; sans type, type vaut 0", () => {
  const copy = structuredClone(raw);
  delete copy.saes["SAE1.01"].evaluations[0].poids;
  const e = evalsOf(releve(copy), "SAE1.01")[0];
  assert.equal(e.poids, null);
  assert.equal(e.type, 0);
});

test("chaque UE garde la moyenne de chaque module dans cette UE", () => {
  const ue = releve(raw).ues.find((u) => u.code === "UE1.2");
  assert.deepEqual(ue.modules.find((m) => m.code === "R1.01"), { code: "R1.01", coef: 1, moyenne: 12 });
  assert.equal(ue.ectsTotal, 6);
});
