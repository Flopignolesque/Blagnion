import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { releve as parse } from "../../../auth/src/releve.js";
import { deltaText, forgetSimulated, keepSimulated, needText, partialData, signed, verdict } from "../../public/js/simulator.js";
import { state } from "../../public/js/state.js";

const raw = JSON.parse(fs.readFileSync(new URL("../fixtures/releve-sim.json", import.meta.url)));

test("écart signé avec le vrai signe moins", () => {
  assert.equal(signed(0.5), "+0,5");
  assert.equal(signed(-1.25), "−1,25");
});

test("texte de l'écart : comme l'appli", () => {
  assert.equal(deltaText(null, 10), "Pas encore de note");
  assert.equal(deltaText(12, 12.001), "= tes notes actuelles (12)");
  assert.equal(deltaText(13, 12), "▲ +1 par rapport à maintenant (12)");
  assert.equal(deltaText(11.5, 12), "▼ −0,5 par rapport à maintenant (12)");
});

test("verdict sur les UE", () => {
  assert.equal(verdict([]), "Pas encore assez de notes pour un verdict.");
  assert.equal(verdict([12, 10]), "Toutes les UE notées sont au-dessus de 10.");
  assert.equal(verdict([12, 9]), "1 UE sous 10 dans ce scénario.");
  assert.equal(verdict([7, 9, 15]), "2 UE sous 10 dans ce scénario.");
});

test("réponse du solveur en phrase", () => {
  assert.equal(needText({ kind: "safe" }), "Déjà assuré, même avec 0 partout");
  assert.equal(needText({ kind: "safe" }, { done: true }), "C'est bon avec ces notes");
  assert.equal(needText({ kind: "atLeast", note: 12.5 }), "À avoir en moyenne sur ce qui reste");
  assert.equal(needText({ kind: "impossible", note: 23 }), "Impossible\u00A0: il faudrait 23/20");
  assert.equal(needText({ kind: "impossible", note: null }), "Impossible avec les évals qui restent");
  assert.equal(needText({ kind: "nothing" }, { inUe: true }), "Pas encore d'évaluation dans cette UE");
});

test("notes pas encore visibles : écart de plus de 0,05 avec ScoDoc", () => {
  const exact = parse(raw);
  assert.equal(partialData(exact, null), false);
  const c = structuredClone(raw);
  c.semestre.notes.value = "11.00";
  assert.equal(partialData(parse(c), null), true);
  assert.equal(partialData(parse(c), "UE1.1"), false);
});

test("une note simulée laisse la place à la vraie, sauf si elle la remplaçait exprès", () => {
  const report = (value) => ({ modules: [{ code: "R1", evals: [{ key: "R1|1", note: { value: "12" } }, { key: "R1|2", note: value && { value } }] }] });
  Object.assign(state.simNotes, { "R1|1": 15, "R1|2": 18 });
  state.simOverReal.add("R1|1");
  keepSimulated(report(null));
  assert.deepEqual(state.simNotes, { "R1|1": 15, "R1|2": 18 });
  keepSimulated(report("6"));
  assert.deepEqual(state.simNotes, { "R1|1": 15 });
  forgetSimulated();
  assert.deepEqual([state.simNotes, state.simOverReal.size], [{}, 0]);
});
