import fs from "node:fs";
import http from "node:http";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const PORT = 8806;
const HERE = `http://localhost:${PORT}`;
const OLD = fs.readFileSync(new URL("../fixtures/sw-v9.js", import.meta.url));

export default async function ({ ok, section, BASE, fake, CANARY }) {
  let chromium, devices;
  try {
    ({ chromium, devices } = require("playwright"));
  } catch {
    ok(false, "Playwright introuvable : test hors ligne non joué");
    return;
  }
  section("Hors ligne et mise à jour du site");
  fake.state.user = "horsligne.test";

  const swap = {};
  let asked = [];
  const proxy = http.createServer((req, res) => {
    asked.push(req.url);
    if (swap[req.url]) {
      res.writeHead(200, { "content-type": "text/javascript; charset=utf-8", "cache-control": "no-cache" });
      return res.end(swap[req.url]);
    }
    const headers = { ...req.headers, host: new URL(BASE).host };
    for (const h of ["origin", "referer"]) if (headers[h]) headers[h] = headers[h].replace(HERE, BASE);
    const up = http.request(BASE + req.url, { method: req.method, headers }, (r) => {
      res.writeHead(r.statusCode, r.headers);
      r.pipe(res);
    });
    up.on("error", () => res.destroy());
    req.pipe(up);
  });
  await new Promise((r) => proxy.listen(PORT, "127.0.0.1", r));

  const browser = await chromium.launch();
  try {
    const context = await browser.newContext({ ...devices["iPhone 13"], locale: "fr-FR" });
    const page = await context.newPage();
    const errors = [];
    page.on("pageerror", (e) => errors.push(String(e)));
    page.on("dialog", (d) => d.accept());
    const saved = () => page.evaluate(async () => ((await navigator.serviceWorker.ready).active.state === "activated" ? caches.keys() : []));
    const until = async (f) => {
      for (let i = 0; i < 60; i++) {
        if (await f().catch(() => false)) return true;
        await page.waitForTimeout(250);
      }
      return false;
    };

    swap["/sw.js"] = OLD;
    await page.goto(HERE + "/");
    await page.waitForSelector("#user");
    ok(await until(async () => (await saved()).join() === "sp-v9"), "ancienne version du site installée");
    delete swap["/sw.js"];
    await page.reload();
    await page.waitForSelector("#user");
    ok(await until(async () => /^sp-[0-9a-f]{16}$/.test((await saved()).join())), "mise à jour : la nouvelle version remplace l'ancienne toute seule, son cache est effacé");
    const current = (await saved()).join();

    await page.fill("#user", "horsligne.test");
    await page.fill("#pass", CANARY);
    await page.click("button[type=submit]");
    await page.waitForSelector(".hero", { timeout: 20000 });
    await page.waitForFunction(() => /À jour/.test(document.querySelector(".status")?.textContent || ""), null, { timeout: 20000 });
    asked = [];
    await page.reload();
    await page.waitForSelector(".hero", { timeout: 20000 });
    const files = asked.filter((u) => !u.startsWith("/api/") && u !== "/sw.js");
    ok(files.length === 0, "réouverture : aucun fichier du site redemandé au serveur" + (files.length ? " : " + files.join(", ") : ""));
    ok(!(await page.evaluate(async () => (await Promise.all((await caches.keys()).map(async (k) => (await (await caches.open(k)).keys()).map((r) => new URL(r.url).pathname)))).flat())).some((p) => p.startsWith("/api/")), "aucune réponse /api gardée par le service worker");

    await page.waitForFunction(() => /À jour/.test(document.querySelector(".status")?.textContent || ""), null, { timeout: 20000 });
    await context.setOffline(true);
    await page.reload();
    await page.waitForSelector(".hero", { timeout: 20000 });
    ok(/13,42/.test(await page.textContent("main")), "hors ligne : le site s'ouvre avec les notes enregistrées");
    await page.click("[data-tab=notes]");
    ok((await page.locator(".module-row").count()) > 1, "hors ligne : les notes se consultent");
    await context.setOffline(false);

    const next = (await (await fetch(BASE + "/sw.js")).text()).replace(current, "sp-0123456789abcdef");
    swap["/sw.js"] = next;
    await page.reload();
    await page.waitForSelector(".hero", { timeout: 20000 });
    ok(await until(async () => (await saved()).join() === "sp-0123456789abcdef"), "nouvelle version publiée : prise en compte dès l'ouverture");
    ok(errors.length === 0, "hors ligne et mise à jour : aucune erreur JavaScript" + (errors.length ? " : " + errors.join(" | ") : ""));
    await context.close();
  } catch (e) {
    ok(false, "hors ligne : " + e.message);
  } finally {
    await browser.close();
    proxy.closeAllConnections();
    await new Promise((r) => proxy.close(r));
  }
}
