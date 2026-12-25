import { test } from "node:test";
import assert from "node:assert/strict";
import { THEMES } from "../../public/js/themes-data.js";
import { comment, notifText, notifTitle, themeById } from "../../public/js/theme-spec.js";

const IDS = ["auto", "kawaii", "casino", "noiror", "aquarium", "cosmos", "arcenciel", "neant", "divin", "bureau98"];

test("les 10 thèmes de l'appli, dans le même ordre", () => {
  assert.deepEqual(THEMES.map((t) => t.id), IDS);
});

test("thème inconnu ou retiré : retour au thème Normal", () => {
  assert.equal(themeById("terminal").id, "auto");
  assert.equal(themeById(undefined).id, "auto");
  assert.equal(themeById("casino").name, "Casino royal");
});

test("notifications au texte du thème", () => {
  assert.equal(notifTitle(themeById("kawaii"), "R1.01", "15"), "Kyaaa~ nouvelle nowote en R1.01 ✨");
  assert.equal(notifText(themeById("kawaii"), "DS1", "15"), "DS1\u00A0: 15/20 UwU");
  assert.equal(notifTitle(themeById("auto"), "R1.01", "15"), "Nouvelle note · R1.01");
  assert.equal(notifText(themeById("noiror"), "DS1", "8"), "DS1\u00A0: 8/20");
});

test("phrase sous la moyenne selon la note", () => {
  const casino = themeById("casino");
  assert.equal(comment(casino, 15), "🎰 JACKPOT\u00A0! La maison perd.");
  assert.equal(comment(casino, 10), "🃏 Vous repartez avec votre mise.");
  assert.equal(comment(casino, 9.99), "💸 La maison gagne toujours.");
  assert.equal(comment(casino, null), "Les jeux sont faits, rien ne va plus");
  assert.equal(comment(themeById("neant"), 18), "Tout finit par disparaître. Même les rattrapages.");
  assert.equal(comment(themeById("auto"), 12), null);
});

test("vocabulaire, couleurs et écrans complets pour chaque thème", () => {
  for (const t of THEMES) {
    for (const k of ["appTitle", "moyenne", "rang", "offline", "emptyNews", "newBadge", "edtTab"]) assert.ok(t.vocab[k], `${t.id}.vocab.${k}`);
    assert.equal(t.vocab.tabs.length, 4, t.id);
    for (const k of ["loginTitle", "loginSubtitle", "lockTitle"]) assert.ok(t.screens[k], `${t.id}.screens.${k}`);
    assert.ok(t.colors.light || t.colors.dark || t.id === "auto", t.id);
    assert.ok(t.preview.length >= 2, t.id);
  }
  assert.equal(themeById("casino").screens.lockTitle, "🔒 Coffre-fort verrouillé");
  assert.equal(themeById("auto").screens.loginSubtitle, "Ton compagnon de l'IUT de Blagnac");
  assert.equal(themeById("casino").colors.dark.bg, "#0C3B22");
  assert.equal(themeById("noiror").colors.dark.surface, "#121212E6");
  assert.equal(themeById("casino").force, "dark");
  assert.equal(themeById("cosmos").transition, "Warp");
});
