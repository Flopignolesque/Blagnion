// Mise en page (Playwright, iPhone SE et iPhone 15) : barre du bas, menu Plus, liens externes,
// pas de défilement horizontal, hors ligne et session expirée. Captures par onglet dans test/ui/shots/ (ignoré par git).
import fs from "node:fs";
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";

const require = createRequire(import.meta.url);
const SHOTS = path.join(path.dirname(fileURLToPath(import.meta.url)), "shots");
const TABS = ["Accueil", "Notes", "EDT", "Mails", "Plus"];
const PLUS = ["Absences", "Iris", "Nouveautés", "Paramètres"];
const MAIL = "https://mail.univ-tlse2.fr";
const IRIS = "https://iris.univ-tlse2.fr";
const LEGENDS = ["aquarium", "cosmos", "divin", "noiror", "arcenciel", "neant"];

export default async function ({ ok, section, BASE, fake, CANARY }) {
  let chromium, devices;
  try {
    ({ chromium, devices } = require("playwright"));
  } catch {
    ok(false, "Playwright introuvable : test de mise en page non joué");
    return;
  }
  section("Mise en page : barre du bas, Plus, iPhone SE / 15, hors ligne");
  fs.mkdirSync(SHOTS, { recursive: true });
  fake.state.user = "layout.test";
  const browser = await chromium.launch();
  try {
    for (const [devName, shot] of [["iPhone SE", true], ["iPhone 15", false]]) {
      const context = await browser.newContext({ ...devices[devName], locale: "fr-FR", serviceWorkers: "block" });
      const page = await context.newPage();
      const errors = [];
      page.on("pageerror", (e) => errors.push(String(e)));
      page.on("dialog", (d) => d.accept());
      await page.goto(BASE + "/");
      await page.waitForSelector("#user");
      await page.fill("#user", "layout.test");
      await page.fill("#pass", CANARY);
      await page.click("button[type=submit]");
      await page.waitForSelector(".tabs", { timeout: 20000 });
      const noScroll = () => page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth);

      const labels = await page.$$eval(".tabs .tab", (n) => n.map((x) => x.textContent.trim()));
      ok(JSON.stringify(labels) === JSON.stringify(TABS), `${devName} : barre du bas « ${TABS.join(", ")} »` + (labels.join() !== TABS.join() ? ` (vu : ${labels.join(", ")})` : ""));
      ok((await page.locator(".tabs .tab[data-tab=accueil][aria-current=page]").count()) === 1, `${devName} : l'appli s'ouvre sur l'accueil`);

      if (!shot) {
        // Mêmes noms d'onglets quel que soit le thème.
        const ids = await page.evaluate(() => import("/js/themes-data.js").then((m) => m.THEMES.map((t) => t.id)));
        let same = true;
        for (const id of ids) {
          await page.evaluate((x) => import("/js/themes.js").then((m) => m.equip(x)), id);
          const l = await page.$$eval(".tabs .tab", (n) => n.map((x) => x.textContent.trim()));
          if (l.join() !== TABS.join()) same = false;
          if (!(await noScroll())) same = false;
        }
        ok(same, "les 10 thèmes : mêmes onglets, pas de défilement horizontal");
        await page.evaluate(() => import("/js/themes.js").then((m) => m.equip("auto")));
      }

      for (const t of ["accueil", "notes", "edt", "mails", "plus"]) {
        await page.click(`.tabs .tab[data-tab=${t}]`);
        await page.waitForSelector(`.tabs .tab[data-tab=${t}][aria-current=page]`);
        ok(await noScroll(), `${devName} : onglet ${t} sans défilement horizontal`);
        if (shot) await page.screenshot({ path: path.join(SHOTS, `${t}.png`), fullPage: true });
      }

      // Plus : Absences, Iris, Nouveautés, Paramètres ; Iris s'ouvre hors de l'appli.
      const plus = await page.$$eval(".plus-entry .row-title", (n) => n.map((x) => x.textContent.trim()));
      ok(JSON.stringify(plus) === JSON.stringify(PLUS), `${devName} : Plus liste « ${PLUS.join(", ")} »`);
      const iris = await page.$eval(".plus-entry[data-k=iris]", (a) => ({ tag: a.tagName, href: a.getAttribute("href"), target: a.target, rel: a.rel }));
      ok(iris.tag === "A" && iris.href === IRIS && iris.target === "_blank" && /noopener/.test(iris.rel), "Iris : lien externe (nouvel onglet, noopener)");
      await page.click(".plus-entry[data-k=absences]");
      await page.waitForSelector(".abs-stats");
      ok((await page.locator(".tabs .tab[data-tab=plus][aria-current=page]").count()) === 1 && (await noScroll()), `${devName} : Absences ouvert depuis Plus, « Plus » reste allumé`);
      await page.goBack();
      await page.click(".plus-entry[data-k=settings]");
      await page.waitForSelector(".theme-open");
      ok(await noScroll(), `${devName} : Paramètres sans défilement horizontal`);
      await page.goBack();

      await page.click(".tabs .tab[data-tab=mails]");
      const mail = await page.$eval("a.mail-open", (a) => ({ href: a.getAttribute("href"), target: a.target, rel: a.rel, text: a.textContent.trim() }));
      ok(mail.href === MAIL && mail.target === "_blank" && /noopener/.test(mail.rel) && mail.text === "Ouvrir la messagerie", "Mails : bouton « Ouvrir la messagerie » vers la messagerie de l'université");

      if (shot) {
        // Thèmes Légendaires : décor animé derrière l'en-tête, captures accueil + notes (à comparer au code Compose).
        for (const id of LEGENDS) {
          await page.evaluate((x) => import("/js/themes.js").then((m) => m.equip(x)), id);
          await page.click(".tabs .tab[data-tab=notes]");
          await page.click(".tabs .tab[data-tab=accueil]");
          await page.waitForSelector(".hero.legend > canvas.deco-canvas", { timeout: 5000 }).catch(() => {});
          ok((await page.locator(".hero.legend > canvas.deco-canvas").count()) === 1 && (await page.locator(`html.legend-${id}`).count()) === 1, `Légendaire ${id} : en-tête animé et cartes du thème`);
          await page.waitForTimeout(1200);
          ok(await noScroll(), `Légendaire ${id} : pas de défilement horizontal`);
          await page.screenshot({ path: path.join(SHOTS, `legend-${id}-accueil.png`) });
          await page.click(".tabs .tab[data-tab=notes]");
          await page.waitForTimeout(400);
          await page.screenshot({ path: path.join(SHOTS, `legend-${id}-notes.png`) });
          await page.click(".tabs .tab[data-tab=accueil]");
        }

        // Serveur injoignable après un premier chargement : relevé gardé + bandeau du thème.
        await page.evaluate(() => import("/js/themes.js").then((m) => m.equip("casino")));
        await page.route("**/api/**", (r) => r.abort());
        await page.reload();
        await page.waitForSelector(".hero", { timeout: 20000 });
        await page.waitForFunction(() => /Le casino est fermé : pas de réseau/.test(document.querySelector(".status")?.textContent || ""), null, { timeout: 10000 }).catch(() => {});
        ok(/Le casino est fermé : pas de réseau/.test(await page.textContent(".status")), "hors ligne : relevé enregistré affiché avec le bandeau du thème");
        ok(/\d/.test(await page.textContent(".avg-n")), "hors ligne : la moyenne reste visible");
        if (shot) await page.screenshot({ path: path.join(SHOTS, "hors-ligne.png"), fullPage: true });
        await page.unroute("**/api/**");

        // Session refusée par le serveur d'authentification : écran de connexion avec un message.
        await page.route("**/api/notes/refresh", (r) => r.fulfill({ status: 401, contentType: "application/json", body: JSON.stringify({ error: "Reconnecte-toi", relogin: true }) }));
        await page.reload();
        await page.waitForSelector("#user", { timeout: 20000 });
        ok(/Reconnecte-toi/.test(await page.textContent(".form-error")), "session expirée : écran de connexion avec un message");
        await page.unroute("**/api/notes/refresh");
      }
      ok(errors.length === 0, `${devName} : aucune erreur JavaScript` + (errors.length ? " : " + errors.join(" | ") : ""));
      await context.close();
    }
  } catch (e) {
    ok(false, "mise en page : " + e.message);
  } finally {
    await browser.close();
  }
}
