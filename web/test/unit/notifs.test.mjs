// Réglages des notifications de notes (comme dans l'appli) : fréquence, heures calmes, texte du thème.
import assert from "node:assert/strict";
import test from "node:test";
import { checkPrefs, inQuiet, isDue, notesMessage } from "../../src/notifs.js";

const MIN = 60_000;
// 2026-12-08 22:00 UTC = 23:00 à Paris (UTC+1)
const at = (iso) => Date.parse(iso);
const base = { freq_min: 30, quiet: 0, quiet_start: 22, quiet_end: 7, tz_offset: 60, theme: "auto", last_notes_check: 0 };

test("fréquence : 15 min -> pas due à 14 min, due à 16 min", () => {
  const now = at("2026-12-08T10:00:00Z");
  assert.equal(isDue({ ...base, freq_min: 15, last_notes_check: now - 14 * MIN }, now), false);
  assert.equal(isDue({ ...base, freq_min: 15, last_notes_check: now - 16 * MIN }, now), true);
  assert.equal(isDue({ ...base, freq_min: 60, last_notes_check: now - 59 * MIN }, now), false);
});

test("heures calmes 22h–7h : une note à 23h attend 7h", () => {
  const row = { ...base, freq_min: 15, quiet: 1, last_notes_check: at("2026-12-08T21:30:00Z") };
  assert.equal(inQuiet(row, at("2026-12-08T22:00:00Z")), true); // 23h00 à Paris
  assert.equal(isDue(row, at("2026-12-08T22:00:00Z")), false);
  assert.equal(isDue(row, at("2026-12-09T05:55:00Z")), false); // 6h55
  assert.equal(isDue(row, at("2026-12-09T06:00:00Z")), true); // 7h00
  assert.equal(isDue({ ...row, quiet: 0 }, at("2026-12-08T22:00:00Z")), true);
});

test("heures calmes dans la journée (13h–14h) et fuseau", () => {
  const row = { ...base, quiet: 1, quiet_start: 13, quiet_end: 14, tz_offset: 0 };
  assert.equal(inQuiet(row, at("2026-12-08T13:30:00Z")), true);
  assert.equal(inQuiet(row, at("2026-12-08T14:00:00Z")), false);
  assert.equal(inQuiet(row, at("2026-12-08T12:59:00Z")), false);
  assert.equal(inQuiet({ ...row, quiet_start: 5, quiet_end: 5 }, at("2026-12-08T05:30:00Z")), false);
});

test("texte du thème, jamais la valeur de la note", () => {
  assert.deepEqual(notesMessage("kawaii", 1, ["R1.01"]), { title: "Kyaaa~ nouvelle nowote en R1.01 ✨", body: "Ouvre Blagnion pour la voir" });
  assert.equal(notesMessage("auto", 1, ["R3.01"]).title, "Nouvelle note · R3.01");
  const many = notesMessage("auto", 3, ["R1.01", "R2.02"]);
  assert.equal(many.title, "Nouvelle note · R1.01, R2.02");
  assert.equal(many.body, "3 nouvelles notes");
  assert.equal(notesMessage("inconnu", 1, ["X"]).title, "Nouvelle note · X");
  assert.equal(notesMessage("auto", 1, []).title, "Nouvelle note · ta fiche");
});

test("réglages : seules les valeurs de l'appli passent", () => {
  const ok = { freq: 15, quiet: true, quietStart: 22, quietEnd: 7, tz: 60, theme: "kawaii" };
  assert.deepEqual(checkPrefs(ok), { freq_min: 15, quiet: 1, quiet_start: 22, quiet_end: 7, tz_offset: 60, theme: "kawaii" });
  for (const bad of [
    { ...ok, freq: 20 },
    { ...ok, freq: "30" },
    { ...ok, quietStart: 24 },
    { ...ok, quietEnd: -1 },
    { ...ok, quietStart: 7.5 },
    { ...ok, tz: 900 },
    { ...ok, theme: "<script>" },
    { ...ok, quiet: "oui" },
    null,
  ])
    assert.equal(checkPrefs(bad), null, JSON.stringify(bad));
});
