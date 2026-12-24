import { createRequire } from "node:module";

const require = createRequire(import.meta.url);

export default async function ({ ok, section, BASE, fake, CANARY }) {
  let chromium, devices;
  try {
    ({ chromium, devices } = require("playwright"));
  } catch {
    ok(false, "Playwright introuvable : test du verrou non joué");
    return;
  }
  section("Verrou de l'appli (Face ID via WebAuthn)");
  fake.state.user = "lock.test";
  const browser = await chromium.launch();
  try {
    const context = await browser.newContext({ ...devices["iPhone 13"], locale: "fr-FR", serviceWorkers: "block" });
    const page = await context.newPage();
    const errors = [];
    page.on("pageerror", (e) => errors.push(String(e)));
    page.on("dialog", (d) => d.accept());
    const cdp = await context.newCDPSession(page);
    await cdp.send("WebAuthn.enable");
    const { authenticatorId } = await cdp.send("WebAuthn.addVirtualAuthenticator", {
      options: { protocol: "ctap2", transport: "internal", hasResidentKey: true, hasUserVerification: true, isUserVerified: true, automaticPresenceSimulation: true },
    });
    const creds = async () => (await cdp.send("WebAuthn.getCredentials", { authenticatorId })).credentials.length;
    const locked = () => page.locator("#lock").isVisible();
    const visibility = (v) =>
      page.evaluate((state) => {
        Object.defineProperty(document, "visibilityState", { value: state, configurable: true });
        document.dispatchEvent(new Event("visibilitychange"));
      }, v);

    await page.goto(BASE + "/");
    await page.waitForSelector("#user");
    await page.fill("#user", "lock.test");
    await page.fill("#pass", CANARY);
    await page.click("button[type=submit]");
    await page.waitForSelector(".tabs", { timeout: 20000 });
    ok(!(await locked()), "verrou désactivé par défaut");

    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=settings]");
    await page.locator(".lock-toggle input").check();
    await page.waitForSelector(".lock-delay");
    ok((await creds()) === 1, "activation : une clé créée dans l'authentificateur de l'appareil");
    ok((await page.locator(".lock-delay .seg-btn[data-k='0'][aria-checked=true]").count()) === 1, "délai par défaut : Immédiat");

    await page.reload();
    await page.waitForSelector("#lock", { timeout: 20000 });
    ok(await locked(), "réouverture : écran de verrouillage");
    ok(await page.evaluate(() => document.getElementById("app").inert === true), "appli inaccessible sous le verrou");

    await cdp.send("WebAuthn.setUserVerified", { authenticatorId, isUserVerified: false });
    await page.click("#lock .btn");
    await page.waitForFunction(() => /Pas reconnu|réessaie/i.test(document.querySelector("#lock")?.textContent || ""), null, { timeout: 10000 }).catch(() => null);
    ok(await locked(), "Face ID raté : reste verrouillé");
    ok((await page.locator("#lock .lock-reset").count()) === 1, "après un échec : issue de secours « Tout effacer et se reconnecter »");

    await cdp.send("WebAuthn.setUserVerified", { authenticatorId, isUserVerified: true });
    await page.click("#lock .btn");
    await page.waitForSelector("#lock", { state: "detached", timeout: 10000 }).catch(() => null);
    ok(!(await locked()) && (await page.evaluate(() => !document.getElementById("app").inert)), "Face ID réussi : déverrouillé");

    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=settings]");
    await page.click(".lock-delay .seg-btn[data-k='300']");
    await visibility("hidden");
    ok(await page.evaluate(() => getComputedStyle(document.getElementById("app")).visibility === "hidden"), "en arrière-plan : notes masquées dans l'aperçu");
    await visibility("visible");
    ok(!(await locked()) && (await page.evaluate(() => getComputedStyle(document.getElementById("app")).visibility === "visible")), "délai 5 min : pas reverrouillé après un court passage en arrière-plan");
    await page.click(".lock-delay .seg-btn[data-k='0']");
    await visibility("hidden");
    await visibility("visible");
    ok(await locked(), "délai Immédiat : reverrouillé au retour");
    await page.click("#lock .btn");
    await page.waitForSelector("#lock", { state: "detached", timeout: 10000 }).catch(() => null);

    await page.locator(".lock-toggle input").uncheck();
    await page.waitForSelector(".lock-delay", { state: "detached", timeout: 10000 }).catch(() => null);
    await page.reload();
    await page.waitForSelector(".tabs", { timeout: 20000 });
    ok(!(await locked()), "désactivé : plus de verrou à la réouverture");

    await page.click("[data-tab=plus]");
    await page.click(".plus-entry[data-k=settings]");
    await page.locator(".lock-toggle input").check();
    await page.waitForSelector(".lock-delay");
    await page.reload();
    await page.waitForSelector("#lock", { timeout: 20000 });
    await cdp.send("WebAuthn.setUserVerified", { authenticatorId, isUserVerified: false });
    await page.click("#lock .btn");
    await page.waitForSelector("#lock .lock-reset", { timeout: 10000 });
    await page.route("**/api/session/logout", async (route) => {
      await new Promise((r) => setTimeout(r, 3000));
      await route.continue();
    });
    await page.click("#lock .lock-reset");
    await page.waitForSelector("#lock", { state: "detached", timeout: 10000 }).catch(() => null);
    ok((await page.locator(".hero, .tabs, .avg-n").count()) === 0 && !/Camille/.test(await page.textContent("body")), "« Tout effacer » depuis le verrou : aucune note visible en attendant le serveur");
    await page.waitForSelector("#user", { timeout: 20000 });
    ok(errors.length === 0, "verrou : aucune erreur JavaScript" + (errors.length ? " — " + errors[0] : ""));
    await context.close();
  } finally {
    await browser.close();
  }
}
