import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { contrast, readable } from "../../public/js/color.js";
import { fmt, notesCount, semNames, stamp } from "../../public/js/state.js";

const at = (iso) => new Date(iso).getTime();
const evals = (...v) => ({ evals: v.map((x) => ({ note: x == null ? null : { value: x } })) });

test("nombre de notes : une absence excusée ne compte pas, une note en attente non plus", () => {
  assert.equal(notesCount(evals()), "Aucune évaluation");
  assert.equal(notesCount(evals("EXC")), "Absence excusée");
  assert.equal(notesCount(evals("~", "ATT")), "Pas encore de note");
  assert.equal(notesCount(evals("12")), "1 note");
  assert.equal(notesCount(evals("12", "ABS", "EXC")), "2 notes");
  assert.equal(notesCount(evals("12", "~", "ATT")), "1 note sur 3");
});

test("noms de semestre courts, avec l'année quand deux se ressemblent", () => {
  const long = "Bachelor Universitaire de Technologie Réseaux et Télécommunications semestre ";
  const names = semNames([{ id: "1", titre: long + "1", annee: "2025" }, { id: "2", titre: long + "1", annee: "2026" }, { id: "3", titre: "BUT Info S3", annee: "2026" }]);
  assert.equal(names.get("1"), "Semestre 1 · BUT Réseaux et Télécommunications (2025-2026)");
  assert.equal(names.get("2"), "Semestre 1 · BUT Réseaux et Télécommunications (2026-2027)");
  assert.equal(names.get("3"), "BUT Info S3");
});

test("dernière mise à jour : le jour est toujours clair", () => {
  const now = at("2026-12-24T18:00:00");
  assert.equal(stamp(at("2026-12-24T09:05:00"), now), "aujourd'hui à 9h05");
  assert.equal(stamp(at("2026-12-23T23:59:00"), now), "hier à 23h59");
  assert.equal(stamp(at("2026-12-21T08:00:00"), now), "lundi à 8h00");
  assert.equal(stamp(at("2026-12-01T08:00:00"), now), "le 1er décembre à 8h00");
});

test("pas de note : un tiret, jamais ~", () => {
  assert.equal(fmt("~"), "–");
  assert.equal(fmt("12.50"), "12,5");
  assert.equal(fmt("ABS"), "ABS");
});

test("couleurs rendues lisibles sans toucher à celles qui le sont déjà", () => {
  assert.equal(readable("#3355CC", "#FFFFFF"), "#3355cc");
  for (const [c, bg] of [["#FFD100", "#FFFFFF"], ["#B80004", "#1B1834"], ["#FF2E93", "#FFE0F0"], ["#000080", "#008080"], ["#FC0", "#FFFFFF"]])
    assert.ok(contrast(readable(c, bg), bg) >= 4.5, `${c} sur ${bg}`);
  assert.equal(readable("var(--accent)", "#FFFFFF"), "var(--accent)");
});

test("hors ligne : le service worker garde tous les fichiers du site", () => {
  const pub = new URL("../../public/", import.meta.url).pathname;
  const sw = fs.readFileSync(path.join(pub, "sw.js"), "utf8");
  const kept = JSON.parse(sw.match(/const SHELL = (\[[\s\S]*?\]);/)[1].replace(/,\s*\]$/, "]"));
  const all = fs.readdirSync(path.join(pub, "js"), { recursive: true, withFileTypes: true }).filter((e) => e.isFile()).map((e) => "/" + path.relative(pub, path.join(e.parentPath ?? e.path, e.name)));
  assert.deepEqual(all.filter((f) => !kept.includes(f)), []);
  assert.deepEqual(kept.filter((f) => f !== "/" && !fs.existsSync(path.join(pub, f))), []);
  assert.match(sw, /const VERSION = "sp-dev";/);
});
