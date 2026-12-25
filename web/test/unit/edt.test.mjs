import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import * as E from "../../public/js/edt/logic.js";

const fx = (n) => fs.readFileSync(new URL(`../fixtures/edt/${n}`, import.meta.url), "utf8");
const W = (year, week) => ({ year, week });
const w48 = W(2026, 48);
const consRT = E.parseConstraints(fx("constraints-RT.json"));
const rt = E.normalizeCourses(fx("sc-RT-2026-48.json"), "RT", w48, consRT);
const rtIndex = E.buildGroupIndex(fx("tree-RT.json"), null);
const info = E.buildGroupIndex(fx("tree-INFO.json"), null);
const gim = E.buildGroupIndex(fx("tree-GIM.json"), fx("transversal-GIM.json"));
const at = (y, m, d, h = 0, min = 0) => new Date(y, m - 1, d, h, min);

test("semaine ISO", () => {
  assert.deepEqual(E.isoWeekOf("2026-11-25"), W(2026, 48));
  assert.deepEqual(E.isoWeekOf("2026-12-31"), W(2026, 53));
  assert.deepEqual(E.isoWeekOf("2027-01-04"), W(2027, 1));
  assert.deepEqual(E.isoWeekOf("2021-01-01"), W(2020, 53));
  assert.deepEqual(E.isoWeekOf("2026-12-08"), W(2026, 50));
});
test("addWeeks passe d'une année à l'autre", () => {
  assert.deepEqual(E.addWeeks(W(2026, 53), 1), W(2027, 1));
  assert.deepEqual(E.addWeeks(W(2027, 1), -1), W(2026, 53));
  assert.deepEqual(E.addWeeks(W(2026, 48), -48), W(2025, 52));
});
test("dateOf, semaine affichée le week-end, clés de semaine", () => {
  assert.equal(E.dateOf(w48, "w"), "2026-11-25");
  assert.equal(E.dateOf(W(2027, 1), "m"), "2027-01-04");
  assert.deepEqual(E.displayWeekFor("2026-11-28"), W(2026, 49));
  assert.deepEqual(E.displayWeekFor("2026-11-29"), W(2026, 49));
  assert.deepEqual(E.displayWeekFor("2026-11-27"), W(2026, 48));
});
test("libellés d'heures, de jours et de semaines", () => {
  assert.equal(E.formatTime(480), "8h00");
  assert.equal(E.formatTime(1125), "18h45");
  assert.equal(E.formatLongDay("2026-11-25"), "Mercredi 25 novembre");
  assert.equal(E.formatWeekLabel(w48), "Semaine 48 · 23–27 nov.");
  assert.equal(E.formatWeekLabel(W(2026, 49)), "Semaine 49 · 30 nov. – 4 déc.");
  assert.equal(E.formatLongDay("2027-02-01"), "Lundi 1er février");
  assert.equal(E.formatWeekLabel(W(2027, 5)), "Semaine 5 · 1er–5 févr.");
  assert.equal(E.dayRefOf("th"), "th");
  assert.equal(E.dayRefOf("x"), null);
});

test("groupes RT : promos et ancêtres", () => {
  assert.deepEqual(rtIndex.promos.map((p) => p.promo), ["BUT1", "BUT2", "BUT2A", "BUT3", "BUT3A"]);
  assert.deepEqual(E.ancestorsOf(rtIndex, "BUT1|1E"), ["BUT1|1E", "BUT1|1G3", "BUT1|BUT1"]);
  const n = rtIndex.nodes.get("BUT1|1E");
  assert.deepEqual([n.promo, n.name, n.parent, n.depth], ["BUT1", "1E", "BUT1|1G3", 2]);
});
test("groupes INFO : arbre profond, noms répétés d'une promo à l'autre", () => {
  assert.deepEqual(info.promos.map((p) => p.label), ["BUT1", "BUT2", "BUT3"]);
  assert.deepEqual(E.ancestorsOf(info, "BUT2|1A"), ["BUT2|1A", "BUT2|1", "BUT2|12", "BUT2|CE"]);
  assert.ok(info.nodes.get("BUT1|1A"));
  assert.equal(info.nodes.get("BUT1|1A").parent, "BUT1|1");
  assert.equal(info.nodes.get("BUT2|1A").parent, "BUT2|1");
});
test("groupes transversaux GIM", () => {
  const keys = E.relevantGroupKeys(gim, "GIM1|1A");
  for (const k of ["GIM1|1STA", "GIM1|1TA", "GIM1|1TD1", "GIM1|GIM1"]) assert.ok(keys.has(k), k);
  for (const k of ["GIM1|1EEM", "GIM1|1B"]) assert.ok(!keys.has(k), k);
  assert.ok(E.relevantGroupKeys(gim, "GIM1|1TD2").has("GIM1|1EEM"));
  assert.deepEqual([...E.relevantGroupKeys(rtIndex, "BUT1|1G3")].sort(), ["BUT1|1E", "BUT1|1F", "BUT1|1G3", "BUT1|BUT1"]);
  assert.deepEqual(E.leavesOf(rtIndex, "BUT1"), ["BUT1|1A", "BUT1|1B", "BUT1|1C", "BUT1|1D", "BUT1|1E", "BUT1|1F"]);
  assert.deepEqual([...E.relevantGroupKeys(rtIndex, "BUT9|ZZ")], ["BUT9|ZZ"]);
});

const lum = (hex) => {
  const ch = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255).map((c) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4));
  return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
};
const contrast = (a, b) => {
  const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p);
  return (x + 0.05) / (y + 0.05);
};
test("couleurs des modules : stables, lisibles, mêmes valeurs que l'appli", () => {
  assert.deepEqual(E.moduleColor("R101", false), E.moduleColor("R101", false));
  assert.notEqual(E.moduleColor("R101", false).bg, E.moduleColor("R102", false).bg);
  const mods = JSON.parse(fx("modules-RT.json")).slice(0, 50).map((m) => m.abbrev);
  for (const dark of [false, true]) {
    for (const m of mods) {
      const c = E.moduleColor(m, dark);
      assert.equal(c.fg, dark ? "#E4E8EE" : "#1C2430");
      assert.ok(contrast(c.fg, c.bg) >= 4.5, m);
    }
  }
  assert.deepEqual(E.moduleColor("R101", false), { bg: "#E5F0F5", fg: "#1C2430", accent: "#377190" });
  assert.deepEqual(E.moduleColor("R101", true), { bg: "#2A3941", fg: "#E4E8EE", accent: "#7EB2CE" });
  assert.deepEqual(E.moduleColor("SAÉ1.02", false), { bg: "#E5F5EA", fg: "#1C2430", accent: "#2E7A45" });
  assert.deepEqual(E.moduleColor("", true), { bg: "#41412A", fg: "#E4E8EE", accent: "#CDCE7E" });
});

const mk = (id, day, start, end) => ({ ...rt[0], id, day: "tu", date: `2026-11-${day}`, start, end, moduleAbbrev: "R101", type: "TD", tutors: [], room: null, groups: [], graded: false });
test("cours à venir, enseignant·e sur plusieurs départements", () => {
  const list = E.upcoming([mk(3, 25, 480, 570), mk(1, 24, 480, 570), mk(2, 24, 480, 720), mk(4, 23, 900, 1000)], at(2026, 11, 24, 10, 0));
  assert.deepEqual(list.map((c) => c.id), [2, 3]);
  const tutors = [{ username: "X", firstName: "", lastName: "", departments: ["RT", "GIM"] }];
  assert.deepEqual(E.departmentsForTarget({ kind: "tutor", id: "X" }, "RT", tutors, []), ["RT", "GIM"]);
  assert.deepEqual(E.departmentsForTarget({ kind: "tutor", id: "Y" }, "RT", tutors, []), ["RT"]);
  assert.deepEqual(E.departmentsForTarget({ kind: "module", id: "R101" }, "RT", tutors, []), ["RT"]);
  assert.deepEqual(E.departmentsForTarget({ kind: "room", id: "A011" }, "RT", [], E.FALLBACK_DEPARTMENTS), ["RT", "INFO", "CS", "GIM", "LPMA"]);
});

test("cours : normalisés, durée selon le type, triés", () => {
  assert.equal(rt.length, 115);
  const c = rt.find((x) => x.id === 640980);
  assert.deepEqual([c.day, c.start, c.end, c.moduleAbbrev, c.room, c.type, c.date], ["tu", 480, 720, "R101", "E104", "TP240", "2026-11-24"]);
  assert.deepEqual(c.tutors, ["SA"]);
  assert.deepEqual(c.groups[0], { key: "BUT1|1E", promo: "BUT1", name: "1E", structural: true });
  for (let i = 1; i < rt.length; i++) assert.ok(rt[i - 1].date < rt[i].date || (rt[i - 1].date === rt[i].date && rt[i - 1].start <= rt[i].start));
});
test("cours : type inconnu = 90 min, salle/enseignant/module absents", () => {
  const raw = JSON.parse(fx("sc-RT-2026-48.json"))[0];
  raw.course.type = "ZZZ";
  raw.room = null;
  raw.tutor = null;
  raw.course.module = null;
  const [c] = E.normalizeCourses(JSON.stringify([raw]), "RT", w48, consRT);
  assert.equal(c.end - c.start, 90);
  assert.equal(c.room, null);
  assert.deepEqual(c.tutors, []);
  assert.equal(c.moduleAbbrev, "");
  const gimC = E.normalizeCourses(fx("sc-GIM-2026-48.json"), "GIM", w48, E.parseConstraints(fx("constraints-GIM.json")));
  assert.deepEqual(gimC.find((x) => x.moduleAbbrev === "DEPT5").tutors, ["DCO", "MPH"]);
  const arr = JSON.parse(fx("sc-RT-2026-48.json"));
  delete arr[0].start_time;
  arr[1].start_time = null;
  assert.equal(E.normalizeCourses(JSON.stringify(arr), "RT", w48, consRT).length, 113);
});
test("filtre par groupe : le sien et ses parents, pas les voisins", () => {
  const mine = E.filterCourses(rt, { kind: "group", key: "BUT1|1E", index: rtIndex });
  assert.ok(mine.some((c) => c.id === 640980));
  const allowed = new Set(["BUT1|1E", "BUT1|1G3", "BUT1|BUT1"]);
  assert.ok(mine.every((c) => c.groups.some((g) => allowed.has(g.key))));
  assert.ok(mine.some((c) => c.groups.some((g) => g.key === "BUT1|1G3")));
  assert.ok(!mine.some((c) => c.groups.every((g) => g.key === "BUT1|1A")));
});
test("filtres salle, enseignant, module", () => {
  const c = { ...rt[0], room: "B112+B113" };
  assert.equal(E.filterCourses([c], { kind: "room", id: "B113" }).length, 1);
  assert.equal(E.filterCourses([c], { kind: "room", id: "B112+B113" }).length, 1);
  assert.equal(E.filterCourses([c], { kind: "room", id: "B11" }).length, 0);
  assert.ok(E.filterCourses(rt, { kind: "tutor", id: "SA" }).every((x) => x.tutors.includes("SA")));
  assert.ok(E.filterCourses(rt, { kind: "module", id: "R101" }).length > 0);
});
test("cours qui se chevauchent : côte à côte", () => {
  const b = rt[0];
  const placed = E.layoutDay([{ ...b, id: 1, start: 480, end: 570 }, { ...b, id: 2, start: 540, end: 630 }, { ...b, id: 3, start: 855, end: 945 }]);
  const by = (id) => ((p) => [p.col, p.cols])(placed.find((p) => p.course.id === id));
  assert.deepEqual(by(1), [0, 2]);
  assert.deepEqual(by(2), [1, 2]);
  assert.deepEqual(by(3), [0, 1]);
});
test("types de cours et examens", () => {
  for (const [t, l] of [["TP240", "TP"], ["TD", "TD"], ["CM60", "CM"], ["Examen", "Examen"], ["Exam45", "Examen"], ["ExamTP240", "Examen"], ["CTRL90", "Contrôle"], ["X90", ""], ["Projet", "Projet"]]) assert.equal(E.courseTypeLabel(t), l);
  assert.ok(E.isExam({ ...rt[0], graded: true, type: "TD" }));
  assert.ok(E.isExam({ ...rt[0], graded: false, type: "Exam45" }));
  assert.ok(E.isExam({ ...rt[0], graded: false, type: "ExamTP240" }));
  assert.ok(!E.isExam({ ...rt[0], graded: false, type: "TP240" }));
});

test("groupe enregistré disparu, jours affichés, jour par défaut", () => {
  assert.equal(E.savedGroupOrNull(rtIndex, "BUT1|ZZ"), null);
  assert.equal(E.savedGroupOrNull(rtIndex, null), null);
  assert.equal(E.savedGroupOrNull(rtIndex, "BUT1|1E"), "BUT1|1E");
  const wd = ["m", "tu", "w", "th", "f"];
  assert.deepEqual(E.weekDays([]), wd);
  assert.deepEqual(E.weekDays(rt.filter((c) => c.day !== "sa" && c.day !== "su")), wd);
  assert.deepEqual(E.weekDays([{ ...rt[0], day: "sa" }]), [...wd, "sa"]);
  assert.deepEqual(E.weekDays([{ ...rt[0], day: "su" }]), [...wd, "su"]);
  assert.equal(E.defaultDay(w48, wd, "2026-11-25"), "w");
  assert.equal(E.defaultDay(w48, wd, "2026-12-02"), "m");
  assert.equal(E.defaultDay(w48, wd, "2026-11-28"), "m");
});
test("pauses, titres, état d'un cours, horodatage", () => {
  assert.equal(E.formatGap(90), "1h30");
  assert.equal(E.formatGap(45), "45 min");
  assert.equal(E.formatGap(120), "2h");
  assert.equal(E.formatGap(65), "1h05");
  const T = (kind, id) => ({ kind, id });
  assert.equal(E.targetTitle(T("group", "BUT1|1E"), rtIndex, new Map(), []), "BUT1 · 1E");
  assert.equal(E.targetTitle(T("group", "BUT1|BUT1"), rtIndex, new Map(), []), rtIndex.nodes.get("BUT1|BUT1").promoLabel);
  assert.equal(E.targetTitle(T("group", "BUT9|ZZ"), null, new Map(), []), "BUT9 · ZZ");
  assert.equal(E.targetTitle(T("room", "E104"), rtIndex, new Map(), []), "Salle E104");
  assert.equal(E.targetTitle(T("tutor", "AAUP"), rtIndex, new Map([["AAUP", { username: "AAUP", firstName: "Zoé", lastName: "EXEMPLE-AAUP", departments: ["RT"] }]]), []), "Zoé EXEMPLE-AAUP");
  assert.equal(E.targetTitle(T("tutor", "SA"), rtIndex, new Map(), []), "SA");
  const r101 = rt.find((c) => c.moduleAbbrev === "R101");
  assert.equal(E.targetTitle(T("module", "R101"), rtIndex, new Map(), rt), `R101 · ${r101.moduleName}`);
  assert.equal(E.targetTitle(T("module", "ZZZ"), rtIndex, new Map(), rt), "ZZZ");
  const c = { ...rt[0], date: "2026-11-24", start: 480, end: 570 };
  assert.equal(E.courseState(c, at(2026, 11, 25, 7, 0)), "past");
  assert.equal(E.courseState(c, at(2026, 11, 24, 8, 30)), "now");
  assert.equal(E.courseState(c, at(2026, 11, 24, 9, 30)), "past");
  assert.equal(E.courseState(c, at(2026, 11, 24, 7, 59)), null);
  assert.equal(E.courseState(c, at(2026, 11, 23, 12, 0)), null);
  assert.equal(E.formatStamp(at(2026, 12, 5, 14, 3).getTime()), "05/12 à 14h03");
  const a = { ...rt[0], id: 1, start: 480, end: 570 };
  const b = { ...rt[0], id: 2, start: 585, end: 675 };
  const d = { ...rt[0], id: 3, start: 765, end: 855 };
  assert.deepEqual(E.gapsBefore([a, b, d]), [0, 0, 90]);
});

test("départements, liens iCal, enseignants, modules, salles, recherche", () => {
  const depts = E.parseDepartments(fx("home.html"));
  assert.equal(depts.length, 5);
  assert.ok(depts.some((d) => d.code === "RT" && d.name === "Réseaux et Télécommunications"));
  assert.deepEqual(E.parseDepartments(""), []);
  assert.deepEqual(E.FALLBACK_DEPARTMENTS.map((d) => d.code), ["INFO", "CS", "GIM", "RT", "LPMA"]);
  const links = E.parseIcsLinks(fx("ics-RT.html"));
  assert.equal(links.groups.get("1E"), "https://flopedt.iut-blagnac.fr/fr/ics/RT/structural_group/538.ics");
  assert.match(links.tutors.get("AAUP"), /\/fr\/ics\/RT\/tutor\/\d+\.ics$/);
  assert.match(links.rooms.get("A011"), /\/fr\/ics\/RT\/room\/\d+\.ics$/);
  const amb = '<a href="/fr/ics/INFO/structural_group/1.ics">Copier ce lien - 1A</a><a href="/fr/ics/INFO/structural_group/2.ics">Copier ce lien - 1A</a>';
  assert.ok(!E.parseIcsLinks(amb).groups.has("1A"));
  const t = E.parseTutors(fx("tutors-RT.json")).find((x) => x.username === "AAUP");
  assert.deepEqual(t, { username: "AAUP", firstName: "Zoé", lastName: "EXEMPLE-AAUP", departments: ["RT"] });
  assert.equal(E.tutorName(t, "AAUP"), "Zoé EXEMPLE-AAUP");
  assert.equal(E.tutorName(null, "ZZ"), "ZZ");
  assert.deepEqual(E.parseModules(fx("modules-RT.json"))[0], { abbrev: "ACCBUT1", name: "Accueil BUT1", promo: "BUT1" });
  const rooms = E.parseRooms(fx("rooms-RT.json"));
  assert.deepEqual([...new Set(rooms.names)], rooms.names);
  assert.ok(rooms.names.includes("Amphi1") && rooms.names.includes("E104"));
  assert.deepEqual([...E.roomsSharing("E104", rooms.groups)].sort(), ["E104", "E1045"]);
  assert.deepEqual([...E.roomsSharing("E1045", rooms.groups)].sort(), ["E104", "E1045", "E105", "E1056"]);
  assert.deepEqual([...E.roomsSharing("E211", rooms.groups)], ["E211"]);
  assert.deepEqual([...E.roomsSharing("inconnue", rooms.groups)], ["inconnue"]);
  assert.equal(E.decodeEntities("G&#233;nie &amp; &quot;Maint&quot; &#x27;x&apos; &lt;y&gt;"), 'Génie & "Maint" \'x\' <y>');
  assert.equal(E.foldSearch(" Éloïse "), "eloise");
  assert.equal(E.foldSearch("Café CRÈME"), "cafe creme");
});

test("copie gardée des profs : jamais leur mail", () => {
  const raw = JSON.stringify([{ username: "AB", first_name: "Ada", last_name: "Bel", email: "ada@exemple.fr", departments: [{ id: 1, abbrev: "RT" }] }]);
  const kept = E.tutorsToKeep(raw);
  assert.ok(!kept.includes("@"));
  assert.deepEqual(E.parseTutors(kept), E.parseTutors(raw));
});
