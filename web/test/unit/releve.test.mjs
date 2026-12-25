import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { current, previous, releve, semestres } from "../../../auth/src/releve.js";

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

const sem = (id, debut, fin) => ({ formsemestre_id: id, titre_num: "S" + id, date_debut_iso: debut, date_fin_iso: fin });
const S1 = sem(10, "2026-09-01", "2027-01-22");
const S2 = sem(20, "2027-01-25", "2027-07-02");

test("semestre ouvert : celui en cours, pas le suivant déjà créé", () => {
  const sems = semestres([S1, S2]);
  assert.equal(current(sems, "2026-12-24").id, "10");
  assert.equal(current(sems, "2027-01-23").id, "10");
  assert.equal(current(sems, "2027-01-25").id, "20");
  assert.equal(current(semestres([{ id: 3 }, { id: 7 }])).id, "7");
  assert.equal(current(semestres([{ id: 3, date_debut: "01/09/2026", date_fin: "22/01/2027" }, { id: 7 }]), "2026-10-01").id, "3");
});

test("semestre précédent surveillé deux mois après sa fin", () => {
  const sems = semestres([S1, S2]);
  assert.equal(previous(sems, "2026-12-24"), null);
  assert.equal(previous(sems, "2027-02-10").id, "10");
  assert.equal(previous(sems, "2027-04-10"), null);
});

test("relevé : UE de sport et UE vide écartées, ECTS entiers, absences dans l'ordre", () => {
  const copy = structuredClone(raw);
  copy.ues.Sport = { type: 1, titre: "Bonus sport", moyenne: { value: "0.2" }, ressources: {}, saes: {} };
  copy.ues["UE1.9"] = { titre: "Vide", ressources: {}, saes: {} };
  copy.ues["UE1.1"].ECTS = { acquis: 6.0, total: "6.0" };
  const r = releve({ relevé: copy, absences: [{ date: "2026-11-02", debut: 8, statut: "absent" }, { date: "2026-11-02", debut: "13.5", statut: "retard" }, { date: "2026-11-03", debut: "9:30", statut: "absent" }] });
  assert.deepEqual(r.ues.map((u) => u.code), releve(raw).ues.map((u) => u.code));
  assert.equal(r.ues.find((u) => u.code === "UE1.1").ects, "6 / 6");
  assert.deepEqual(r.absences.map((a) => a.debut), ["9h30", "13h30", "8h"]);
});

test("évaluation sans date : la date de début la remplace", () => {
  const copy = structuredClone(raw);
  const e = copy.ressources["R1.01"].evaluations[0];
  delete e.date;
  e.date_debut = "2026-10-05T08:00:00";
  assert.equal(evalsOf(releve(copy), "R1.01")[0].date, "2026-10-05T08:00:00");
});
