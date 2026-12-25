import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";

const require = createRequire(import.meta.url);
const SHOTS = process.env.SHOTS_DIR || null;

export default async function ({ ok, section, BASE, fake, CANARY }) {
  let chromium, devices;
  try {
    ({ chromium, devices } = require("playwright"));
  } catch {
    ok(false, "Playwright introuvable : test navigateur non joué");
    return;
  }
  section("Navigateur : parcours et XSS");
  fake.state.user = "xss.test";
  fake.state.xss = true;

  const browser = await chromium.launch();
  const context = await browser.newContext({ ...devices["iPhone 13"], locale: "fr-FR", serviceWorkers: "block" });
  const page = await context.newPage();
  const violations = [];
  const pageErrors = [];
  page.on("pageerror", (e) => pageErrors.push(String(e)));
  page.on("console", (m) => {
    if (/Content Security Policy|Trusted Type/i.test(m.text())) violations.push(m.text());
  });
  page.on("dialog", (d) => d.accept());
  await page.addInitScript(() => {
    document.addEventListener("securitypolicyviolation", (e) => {
      window.__csp = (window.__csp || []).concat(e.violatedDirective + " " + e.blockedURI);
    });
  });

  try {
    await page.goto(BASE + "/");
    await page.waitForSelector("#user");
    ok(true, "écran de connexion affiché");

    await page.fill("#user", "xss.test");
    await page.fill("#pass", "mauvais");
    await page.click("button[type=submit]");
    await page.waitForFunction(() => document.querySelector(".form-error")?.textContent.length > 0);
    ok((await page.textContent(".form-error")) === "Identifiant ou mot de passe incorrect", "mauvais mot de passe : message affiché");
    ok((await page.inputValue("#pass")) === "", "champ mot de passe vidé après l'envoi");

    await page.fill("#pass", CANARY);
    await page.click("button[type=submit]");
    await page.waitForSelector(".hero", { timeout: 20000 });
    ok(!!(await page.waitForFunction(() => document.querySelector(".avg-n")?.textContent === "13,42", null, { timeout: 5000 }).catch(() => null)), "moyenne affichée (après l'animation)");
    if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "notes.png"), fullPage: true });

    const body = await page.textContent("body");
    ok(body.includes('<img src=x onerror="window.__xss=1">'), "nom et titres piégés affichés comme du texte brut");
    ok((await page.evaluate(() => window.__xss)) === undefined, "aucun script injecté exécuté (window.__xss intact)");
    ok((await page.locator("img, script:not([src])").count()) === 0, "aucune balise <img>/<script> injectée dans le DOM");
    ok((await page.evaluate(() => [...document.querySelectorAll("[style]")].every((e) => !/javascript:/i.test(e.getAttribute("style"))))), "couleur piégée (javascript:) jamais appliquée");

    const storage = await page.evaluate(() => ({ ls: localStorage.length, ss: sessionStorage.length }));
    ok(storage.ls === 0 && storage.ss === 0, "rien dans localStorage ni sessionStorage");
    const cookies = await context.cookies();
    const sid = cookies.find((c) => c.name === "__Host-sid");
    ok(sid && sid.httpOnly && sid.secure && sid.sameSite === "Strict", "cookie de session HttpOnly, Secure, SameSite=Strict");
    ok(!(await page.evaluate(() => document.cookie)).includes("__Host-sid"), "cookie de session illisible par le JavaScript de la page");
    const idb = await page.evaluate(
      () =>
        new Promise((res) => {
          const r = indexedDB.open("scodocprime");
          r.onsuccess = () => {
            const t = r.result.transaction("kv").objectStore("kv");
            const all = t.getAll();
            const keys = t.getAllKeys();
            t.transaction.oncomplete = () => res({ keys: keys.result, dump: JSON.stringify(all.result.map((v) => (v && v.ct ? Array.from(new Uint8Array(v.ct)) : String(v)))), devkey: all.result.find((v) => v instanceof CryptoKey) });
          };
        }),
    );
    ok(idb.keys.includes("sealed") && idb.keys.includes("devkey"), "blob scellé rangé dans IndexedDB");
    ok(!idb.dump.includes(CANARY) && !idb.dump.includes("xss.test"), "IndexedDB ne contient ni le mot de passe ni l'identifiant en clair");
    const extractable = await page.evaluate(
      () =>
        new Promise((res) => {
          const r = indexedDB.open("scodocprime");
          r.onsuccess = () => {
            const g = r.result.transaction("kv").objectStore("kv").get("devkey");
            g.onsuccess = async () => {
              try {
                await crypto.subtle.exportKey("raw", g.result);
                res(true);
              } catch {
                res(g.result.extractable);
              }
            };
          };
        }),
    );
    ok(extractable === false, "clé de l'appareil non exportable");

    await page.waitForFunction(() => !document.querySelector(".status .spin"), null, { timeout: 20000 });
    ok(JSON.stringify(await page.$$eval(".tabs .tab", (n) => n.map((x) => x.textContent.trim()))) === JSON.stringify(["Accueil", "Notes", "EDT", "Mails", "Plus"]), "barre du bas : Accueil, Notes, EDT, Mails, Plus");
    await page.click("[data-tab=notes]");
    await page.waitForSelector(".notes-list");
    await page.fill(".search", "r3.01");
    ok((await page.locator(".module-row").count()) === 1, "onglet Notes : la recherche filtre les matières");
    await page.fill(".search", "");
    await page.click(".sim-chip[data-k=sae]");
    ok((await page.locator(".module-row").count()) === 1 && /SAÉ3\.01/.test(await page.textContent(".notes-list")), "onglet Notes : filtre SAÉ");
    await page.click(".sim-chip[data-k=all]");
    await page.locator(".module-row").first().click();
    await page.waitForSelector(".eval-card");
    ok((await page.locator(".eval-card").count()) === 2, "détail du module : ses évaluations");
    ok((await page.locator(".promobar").count()) >= 1, "barre min / moyenne / max de la promo");
    await page.waitForSelector("svg.histo", { timeout: 20000 });
    ok((await page.locator("svg.histo rect.is-me").count()) === 1, "courbe de répartition avec ta position");
    if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "module.png"), fullPage: true });
    await page.goBack();
    await page.waitForSelector(".notes-list");
    ok(true, "retour (geste iOS / bouton précédent) : retour aux notes");
    await page.click("[data-tab=accueil]");
    await page.waitForSelector(".hero");
    await page.locator(".ue-card").first().click();
    await page.click(".sim-open");
    await page.waitForSelector(".simulator");
    ok(/Simulateur · UE3\.1/.test(await page.textContent("h1")), "simulateur ouvert depuis l'UE, centré sur elle");
    await page.click(".sim-chip[data-k=all]");
    await page.waitForSelector(".sim-chip[data-k=all][aria-selected=true]");
    ok((await page.locator("h2:text-is('Évals restantes · par matière')").count()) === 1, "simulateur : section « Évals restantes · par matière »");
    const rowCodes = await page.$$eval(".sim-eval:not(.is-graded)", (n) => n.map((x) => x.dataset.k.split("|")[0]));
    ok(rowCodes.length === 1 && rowCodes[0] === "R3.01", "évals restantes : seulement celles qui comptent (TP noté de R3.01)");
    ok(/Une partie des notes n'est pas encore visible/.test(await page.textContent(".sim-headcard")), "écart avec ScoDoc : estimation signalée");
    const before = await page.textContent(".sim-main");
    await page.locator(".sim-eval input[type=range]").first().fill("20");
    await page.waitForFunction((b) => document.querySelector(".sim-main")?.textContent !== b, before, { timeout: 5000 });
    ok(/▲/.test(await page.textContent(".sim-delta")), "20 sur l'éval restante : la moyenne générale monte");
    ok(/Avec les notes que tu as mises/.test(await page.textContent(".sim-goals")), "objectifs : la note tapée est gardée");
    await page.locator(".sim-eval:not(.is-graded) .icon-btn").first().click();
    ok(/dernière évaluation/.test(await page.textContent(".sim-goals")), "objectifs : note minimale à la dernière évaluation");
    await page.locator(".sim-goals .need .btn").first().click();
    ok((await page.textContent(".sim-eval .sim-val")) === (await page.textContent(".sim-goals .need-n")), "« Tester » : la note demandée est mise sur l'évaluation");
    await page.click(".sim-clear");
    ok((await page.textContent(".sim-main")) === before && (await page.locator(".sim-clear").isHidden()), "« Effacer » : retour aux vraies notes");
    if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "simulateur.png"), fullPage: true });
    ok(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), "simulateur : pas de défilement horizontal");
    await page.goBack();
    await page.waitForSelector(".detail-head");
    await page.click(".back");
    await page.waitForSelector(".hero");
    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=absences]");
    await page.waitForSelector(".abs-stats");
    ok((await page.locator(".tag.bad").count()) === 1 && /Développement|window/.test(await page.textContent("main")), "onglet absences : liste et totaux");
    if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "absences.png"), fullPage: true });
    await page.click("[data-tab=accueil]");
    ok((await page.evaluate(() => window.__xss)) === undefined && (await page.locator("img, script:not([src])").count()) === 0, "écrans de détail : toujours aucun script injecté");

    ok((await page.locator("[data-tab=online]").count()) === 0, "pas d'onglet « En ligne »");

    {
      const L = await import("../public/js/edt/logic.js");
      const FX = path.join(path.dirname(fileURLToPath(import.meta.url)), "fixtures/edt");
      const fs = await import("node:fs");
      const read = (f) => fs.readFileSync(path.join(FX, f), "utf8");
      const shown = L.displayWeekFor(L.localDate(new Date()));
      const sc = JSON.parse(read("sc-RT-2026-48.json"));
      for (const r of sc) if (r.course.module && r.course.module.abbrev === "R101") r.course.module.name = '<img src=x onerror="window.__xss=1">Réseaux';
      const files = { "api/groups/structural/tree/": "tree-RT.json", "api/fetch/constraints/": "constraints-RT.json", "api/user/tutor/": "tutors-RT.json", "api/rooms/all/": "rooms-RT.json" };
      const edtHits = [];
      await page.route("**/api/edt/**", (route) => {
        const u = new URL(route.request().url());
        const p = u.pathname.slice("/api/edt/".length);
        edtHits.push(p + u.search);
        const json = (body) => route.fulfill({ status: 200, contentType: "application/json", body });
        if (p === "") return route.fulfill({ status: 200, contentType: "text/plain", body: read("home.html") });
        if (p === "api/groups/transversal/") return json("[]");
        if (p === "api/fetch/scheduledcourses/") return json(u.searchParams.get("week") === String(shown.week) ? JSON.stringify(sc) : "[]");
        if (files[p]) return json(read(files[p]));
        return route.fulfill({ status: 404, body: "{}" });
      });
      const menu = ["m", "tu", "w", "th", "f", "sa", "su"].map((d) => ({
        date: L.dateOf(shown, d),
        meals: [{ title: "Déjeuner", sections: [{ title: "Plat du jour", items: ["Lasagnes"] }, { title: "Entrées", items: ["Carottes râpées"] }], subjectToChange: true }],
      }));
      await page.route("**/api/crous", (route) => route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(menu) }));

      await page.click("[data-tab=edt]");
      await page.waitForSelector(".edt-choice[data-k=RT]");
      ok(/Ton département/.test(await page.textContent("main")), "EDT : choix du département");
      await page.click(".edt-choice[data-k=RT]");
      await page.click(".edt-choice[data-k=BUT1]");
      await page.click('.sim-chip[data-k="1G1"]');
      await page.click('.sim-chip[data-k="1A"]');
      await page.waitForSelector(".edt-course");
      ok(/BUT1 · 1A/.test(await page.textContent(".edt-title")), "EDT : groupe choisi affiché en titre");
      ok((await page.textContent(".edt-week-label")) === L.formatWeekLabel(shown), "EDT : semaine affichée");
      ok((await page.locator(".edt-day").count()) >= 5, "EDT : bandeau des jours");
      const busy = page.locator(".edt-day:has(.d-dot.on)").first();
      await busy.click();
      await page.waitForSelector(".edt-dayview .edt-course");
      ok((await page.locator(".edt-menu").count()) === 1 && /Lasagnes/.test(await page.textContent(".edt-menu")), "EDT : menu du Resto U' sous les cours");
      ok(!/Carottes/.test(await page.textContent(".edt-menu")), "EDT : entrées et desserts repliés");
      await page.click(".edt-menu .btn.ghost");
      ok(/Carottes/.test(await page.textContent(".edt-menu")), "EDT : entrées et desserts dépliés");
      await page.locator(".edt-dayview .edt-course").first().click();
      await page.waitForSelector(".edt-sheet");
      const sheet = await page.textContent(".edt-sheet");
      ok(/Prof/.test(sheet) && /Salle/.test(sheet) && /Groupes/.test(sheet), "EDT : fiche cours (prof, salle, groupes)");
      if (SHOTS) {
        await page.waitForTimeout(400);
        await page.screenshot({ path: path.join(SHOTS, "edt-fiche.png") });
      }
      await page.click(".sheet-close");
      ok((await page.locator(".edt-sheet").count()) === 0, "EDT : fiche refermée");
      ok((await page.evaluate(() => window.__xss)) === undefined && (await page.locator("img").count()) === 0, "EDT : un nom de module piégé reste du texte");
      if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "edt-jour.png"), fullPage: true });
      ok(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), "EDT : pas de défilement horizontal");
      await page.click(".edt-week-row [data-k=next]");
      await page.waitForSelector("text=Pas de cours cette semaine");
      ok((await page.textContent(".edt-week-label")) === L.formatWeekLabel(L.addWeeks(shown, 1)), "EDT : semaine suivante");
      await page.click(".edt-today");
      await page.waitForSelector(".edt-course");
      const nx = L.addWeeks(shown, 1);
      ok(edtHits.some((h) => h.includes(`week=${nx.week}&year=${nx.year}`)), "EDT : la semaine suivante est demandée au relais");
      await page.locator(".edt-course").first().click();
      await page.locator(".edt-sheet .sheet-line:has-text('Salle') .edt-link").first().click();
      await page.waitForSelector(".edt-title:has-text('Salle')");
      ok((await page.locator(".edt-lister-btn").count()) === 1, "EDT : emploi du temps d'une salle, avec « Lister les prochains cours »");
      await page.click(".back");
      await page.waitForSelector(".edt-title");
      await page.click("[data-tab=plus]");
      await page.click(".plus-entry[data-k=settings]");
      await page.locator(".edt-toggle:has-text('Semaine entière') input").check();
      await page.click("[data-tab=edt]");
      await page.waitForSelector(".edt-grid .edt-course.compact");
      ok((await page.locator(".edt-days").count()) === 0, "EDT : semaine compacte (grille 5 jours)");
      if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "edt-semaine.png"), fullPage: true });
      ok(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth), "EDT semaine : pas de défilement horizontal");
      await page.click("[data-tab=plus]");
      await page.click(".plus-entry[data-k=settings]");
      await page.locator(".edt-toggle:has-text('Semaine entière') input").uncheck();
      await page.click("[data-tab=edt]");
      await page.click(".edt-search-btn");
      await page.waitForSelector(".edt-results .row");
      await page.fill(".edt .search", "zzzz-introuvable");
      ok(/Aucun résultat/.test(await page.textContent("main")), "EDT : recherche sans résultat");
      await page.fill(".edt .search", "exemple zo");
      ok((await page.locator(".edt-results .row").count()) >= 1 && (await page.evaluate(() => document.activeElement?.matches(".edt .search"))), "EDT : la recherche filtre sans couper la saisie");
      await page.fill(".edt .search", "");
      await page.click(".back");
      await page.unroute("**/api/edt/**");
      await page.unroute("**/api/crous");
    }

    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=settings]");
    await page.click(".theme-open");
    await page.waitForSelector(".theme-grid");
    ok((await page.locator(".theme-cell").count()) === 10, "thèmes : les 10 thèmes de l'appli, tous disponibles");
    await page.click(".theme-cell[data-k=casino]");
    const accent = () => page.evaluate(() => getComputedStyle(document.documentElement).getPropertyValue("--accent").trim().toUpperCase());
    ok((await accent()) === "#FFC94A", "équiper Casino royal change les couleurs");
    ok(await page.evaluate(() => document.documentElement.classList.contains("mode-dark")), "Casino royal : toujours sombre, comme dans l'appli");
    ok((await page.locator(".theme-cell[data-k=casino][aria-current=true]").count()) === 1, "thème marqué « équipé »");
    if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "themes.png"), fullPage: true });
    await page.goBack();
    await page.click(".seg-btn[data-k=light]");
    ok((await page.locator(".seg-btn[data-k=light][aria-checked=true]").count()) === 1, "mode Clair choisi");
    await page.click("[data-tab=accueil]");

    const nPosts = fake.state.log.filter((l) => l.method === "POST").length;
    await page.reload();
    await page.waitForSelector(".status:not(.is-off) .btn", { timeout: 20000 });
    await page.waitForFunction(() => /À jour/.test(document.querySelector(".status")?.textContent || ""), null, { timeout: 20000 });
    ok(fake.state.log.filter((l) => l.method === "POST").length > nPosts, "au rechargement : notes actualisées sans retaper le mot de passe");
    ok((await page.evaluate(() => getComputedStyle(document.documentElement).getPropertyValue("--accent").trim().toUpperCase())) === "#FFC94A", "thème équipé gardé après rechargement");

    const updated = async (act) => {
      const answer = page.waitForResponse("**/api/notes/refresh");
      await act();
      await answer;
      await page.waitForFunction(() => /À jour/.test(document.querySelector(".status")?.textContent || ""), null, { timeout: 20000 });
    };
    fake.state.extraNote = true;
    await updated(() => page.click(".status .btn"));
    await page.click("[data-tab=plus]");
    ok((await page.locator(".plus-entry[data-k=news] .badge").count()) === 1, "Nouveautés : pastille du nombre de notes non lues");
    await page.click(".plus-entry[data-k=news]");
    await page.waitForSelector(".news-row");
    ok((await page.locator(".news-row.is-unread").count()) === 1 && /Partiel/.test(await page.textContent(".news")), "Nouveautés : la nouvelle note, non lue, dans l'historique");
    ok(/Aujourd'hui/.test(await page.textContent("main")), "Nouveautés : groupées par jour");
    await page.click(".news-row");
    await page.waitForSelector(".eval-card");
    await page.goBack();
    await page.waitForSelector(".news-row");
    ok((await page.locator(".news-row.is-unread").count()) === 0, "Nouveautés : ouverte, la note est marquée lue");
    const newsBefore = await page.locator(".news-row").count();
    await page.click("[data-tab=accueil]");
    await updated(() => page.selectOption(".sem select", "1100"));
    await updated(() => page.selectOption(".sem select", "1201"));
    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=news]");
    await page.waitForSelector(".news-row");
    ok((await page.locator(".news-row").count()) === newsBefore, "Nouveautés : changer de semestre n'ajoute rien");
    await page.click("text=Effacer l'historique");
    const L0 = await import("../public/js/themes-data.js");
    const casinoEmpty = L0.THEMES.find((t) => t.id === "casino").vocab.emptyNews;
    ok((await page.textContent("main .card.info")) === casinoEmpty && (await page.locator(".news-row").count()) === 0, "Nouveautés : historique effacé, texte vide du thème");
    fake.state.extraNote = false;

    const jour = (n) => new Date(Date.now() + n * 864e5).toISOString().slice(0, 10);
    fake.state.dates = { date_debut_iso: jour(-20), date_fin_iso: jour(120) };
    fake.state.datesBefore = { date_debut_iso: jour(-160), date_fin_iso: jour(-22) };
    fake.state.lateNote = "14.5";
    await page.click("[data-tab=accueil]");
    await updated(() => page.click(".status .btn"));
    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=news]");
    await page.waitForSelector(".news-row");
    ok((await page.locator(".news-row").count()) === 1 && /R2\.01/.test(await page.textContent(".news-row")) && /BUT Info S2/.test(await page.textContent(".news-row")), "Nouveautés : note tardive du semestre d'avant, avec son semestre");
    await page.click(".news-row");
    await page.waitForSelector(".eval-card", { timeout: 20000 });
    ok(/R2\.01/.test(await page.textContent("main")) && /14,5/.test(await page.textContent("main")), "Nouveautés : la note tardive s'ouvre dans son semestre");
    Object.assign(fake.state, { dates: {}, datesBefore: {}, lateNote: false });
    await page.click("[data-tab=accueil]");
    await updated(() => page.selectOption(".sem select", "1201"));
    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=settings]");
    ok((await page.locator("h2.sub:text-is('Nouvelles notes')").count()) === 1, "réglages : section « Nouvelles notes »");
    await page.click("[data-tab=accueil]");

    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=settings]");
    await page.click("text=Se déconnecter et tout effacer");
    await page.waitForSelector("#user");
    const after = await page.evaluate(
      () =>
        new Promise((res) => {
          const r = indexedDB.open("scodocprime");
          r.onupgradeneeded = () => res("vide");
          r.onsuccess = () => res(r.result.objectStoreNames.length ? "reste" : "vide");
        }),
    );
    ok(after === "vide", "« Se déconnecter et tout effacer » vide IndexedDB");

    const csp = await page.evaluate(() => window.__csp || []);
    ok(csp.length === 0 && violations.length === 0, "aucune violation de CSP pendant le parcours" + (csp.length ? " : " + csp.join(", ") : ""));
    ok(pageErrors.length === 0, "aucune erreur JavaScript" + (pageErrors.length ? " : " + pageErrors.join(" | ") : ""));

    const ctx2 = await browser.newContext({ ...devices["iPhone 13"] });
    const p2 = await ctx2.newPage();
    await p2.goto(BASE + "/");
    const swOk = await p2.evaluate(async () => {
      const reg = await navigator.serviceWorker.ready;
      return !!reg.active || !!reg.installing || !!reg.waiting;
    });
    ok(swOk, "service worker enregistré (PWA installable)");
    const cachedApi = await p2.evaluate(async () => {
      const keys = await caches.keys();
      for (const k of keys) for (const r of await (await caches.open(k)).keys()) if (new URL(r.url).pathname.startsWith("/api/")) return true;
      return false;
    });
    ok(!cachedApi, "aucune réponse /api dans le cache du service worker");
    await ctx2.close();

    section("Navigateur : déconnexion et appareil partagé");
    fake.state.xss = false;
    const ctx3 = await browser.newContext({ ...devices["iPhone 13"], locale: "fr-FR", serviceWorkers: "block" });
    let p3;
    const open = async () => {
      p3 = await ctx3.newPage();
      p3.on("dialog", (d) => d.accept());
      p3.on("pageerror", (e) => pageErrors.push(String(e)));
      await p3.goto(BASE + "/");
    };
    const signIn = async (user, remember = true) => {
      fake.state.user = user;
      await p3.waitForSelector("#user");
      await p3.fill("#user", user);
      await p3.fill("#pass", CANARY);
      if (!remember) await p3.uncheck("#remember");
      await p3.click("button[type=submit]");
      await p3.waitForSelector(".hero", { timeout: 20000 });
    };
    const settled = () => p3.waitForFunction(() => /À jour/.test(document.querySelector(".status")?.textContent || ""), null, { timeout: 20000 });
    const wipe = async () => {
      await p3.click("[data-tab=plus]");
      await p3.click(".plus-entry[data-k=settings]");
      await p3.click("text=Se déconnecter et tout effacer");
      await p3.waitForSelector("#user");
    };
    const kept = () =>
      p3.evaluate(
        () =>
          new Promise((res) => {
            const r = indexedDB.open("scodocprime", 1);
            r.onupgradeneeded = () => r.result.createObjectStore("kv");
            r.onsuccess = () => {
              const q = r.result.transaction("kv").objectStore("kv").getAllKeys();
              q.onsuccess = () => {
                r.result.close();
                res(q.result);
              };
            };
          }),
      );
    const sid3 = async () => (await ctx3.cookies()).find((c) => c.name === "__Host-sid")?.value;

    await open();
    fake.state.delayMs = 900;
    await signIn("prete.test");
    await wipe();
    await p3.waitForTimeout(6000);
    fake.state.delayMs = 0;
    const left = (await kept()).filter((k) => ["releve", "seen", "dist", "sealed"].includes(k));
    ok(left.length === 0 && (await p3.locator("#user").count()) === 1 && (await p3.locator(".hero").count()) === 0, "déconnexion pendant une actualisation : les notes ne reviennent pas" + (left.length ? " (reste : " + left.join(", ") + ")" : ""));

    await signIn("poste.partage", false);
    await settled().catch(() => {});
    await p3.close();
    await open();
    await p3.waitForSelector("#user", { timeout: 20000 }).catch(() => {});
    ok((await p3.locator("#user").count()) === 1 && !/Camille Test/.test(await p3.textContent("body")), "« Rester connecté » décoché : plus aucune note à la réouverture");
    ok(!(await kept()).some((k) => ["releve", "seen", "dist", "sealed", "pref:who", "pref:news"].includes(k)), "« Rester connecté » décoché : aucune note enregistrée sur l'appareil");

    await signIn("premier.test");
    await settled();
    fake.state.extraNote = true;
    await p3.click(".status .btn");
    await p3.waitForTimeout(300);
    await settled();
    await p3.click("[data-tab=plus]");
    ok((await p3.locator(".plus-entry[data-k=news] .badge").count()) === 1, "premier étudiant : une nouveauté");
    fake.state.user = "second.test";
    fake.state.delayMs = 500;
    await p3.click("[data-tab=accueil]");
    await p3.click(".status .btn");
    await p3.click("[data-tab=edt]");
    await p3.waitForSelector("#user", { timeout: 20000 });
    fake.state.delayMs = 0;
    await p3.focus("#user");
    await p3.evaluate(() => (document.dispatchEvent(new Event("visibilitychange")), document.activeElement.blur()));
    await p3.waitForTimeout(400);
    ok((await p3.locator("#user").count()) === 1, "connexion redemandée depuis l'emploi du temps : le formulaire reste affiché");
    await signIn("second.test");
    await settled();
    await p3.click("[data-tab=plus]");
    await p3.click(".plus-entry[data-k=news]");
    ok((await p3.locator(".news-row").count()) === 0, "second étudiant sur le même appareil : ne voit pas les nouveautés du premier");
    fake.state.extraNote = false;
    await p3.goBack();

    const before3 = await sid3();
    await ctx3.setOffline(true);
    await wipe();
    ok(/n'a pas pu être prévenu/.test(await p3.textContent(".form-error")), "déconnexion sans réseau : le site le dit");
    await ctx3.setOffline(false);
    await p3.reload();
    await p3.waitForSelector("#user");
    ok((await sid3()) !== before3 && !(await kept()).includes("pref:logout-pending"), "de retour en ligne : la déconnexion est terminée sur le serveur");
    await ctx3.close();
    ok(pageErrors.length === 0, "appareil partagé : aucune erreur JavaScript" + (pageErrors.length ? " : " + pageErrors.join(" | ") : ""));
  } catch (e) {
    ok(false, "parcours navigateur : " + e.message);
    if (SHOTS) await page.screenshot({ path: path.join(SHOTS, "erreur.png") }).catch(() => {});
  } finally {
    fake.state.xss = false;
    await browser.close();
  }
}
