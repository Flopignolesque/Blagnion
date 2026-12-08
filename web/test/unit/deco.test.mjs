import { test } from "node:test";
import assert from "node:assert/strict";
import { mountDeco, decoOf } from "../../public/js/deco/index.js";

/** Faux navigateur : juste ce que le cadre des décors utilise. */
function fakeEnv({ reduced = false } = {}) {
  const docListeners = {};
  const ctx = new Proxy({}, { get: (t, k) => (k in t ? t[k] : () => ({ addColorStop() {} })), set: (t, k, v) => ((t[k] = v), true) });
  const canvas = { style: {}, width: 0, height: 0, getContext: () => ctx, setAttribute() {} };
  const env = {
    raf: 0,
    cancelled: 0,
    frames: [],
    devicePixelRatio: 2,
    matchMedia: (q) => ({ matches: reduced && /reduced-motion/.test(q) }),
    requestAnimationFrame(f) {
      env.raf++;
      env.frames.push(f);
      return env.raf;
    },
    cancelAnimationFrame() {
      env.cancelled++;
    },
    addEventListener() {},
    removeEventListener() {},
    performance: { now: () => 0 },
    document: {
      visibilityState: "visible",
      addEventListener: (t, f) => (docListeners[t] = f),
      removeEventListener: (t) => delete docListeners[t],
      createElement: () => canvas,
    },
    fire: (t) => docListeners[t] && docListeners[t](),
    docListeners,
  };
  const container = {
    children: [],
    clientWidth: 375,
    clientHeight: 800,
    appendChild: (c) => container.children.push(c),
    removeChild: (c) => container.children.splice(container.children.indexOf(c), 1),
  };
  return { env, container };
}

test("mountDeco rend une fonction qui retire le décor", () => {
  const { env, container } = fakeEnv();
  const unmount = mountDeco("casino", container, env);
  assert.equal(typeof unmount, "function");
  assert.equal(container.children.length, 1);
  unmount();
  assert.equal(container.children.length, 0);
  assert.equal(Object.keys(env.docListeners).length, 0);
  assert.ok(env.cancelled >= 1);
});

test("thème sans décor : rien n'est ajouté", () => {
  const { env, container } = fakeEnv();
  const unmount = mountDeco("bureau98", container, env);
  assert.equal(typeof unmount, "function");
  assert.equal(container.children.length, 0);
  unmount();
});

test("mouvement réduit : pas de boucle d'animation, une image fixe", () => {
  const { env, container } = fakeEnv({ reduced: true });
  mountDeco("cosmos", container, env)();
  assert.equal(env.raf, 0);
});

test("onglet caché : l'animation s'arrête, elle reprend au retour", () => {
  const { env, container } = fakeEnv();
  const unmount = mountDeco("kawaii", container, env);
  assert.equal(env.raf, 1);
  env.frames.shift()(16);
  assert.equal(env.raf, 2);
  env.document.visibilityState = "hidden";
  env.fire("visibilitychange");
  assert.equal(env.cancelled, 1);
  const before = env.raf;
  env.frames.shift()?.(32); // une image déjà demandée ne relance rien
  assert.equal(env.raf, before);
  env.document.visibilityState = "visible";
  env.fire("visibilitychange");
  assert.equal(env.raf, before + 1);
  unmount();
});

/** Exécute quelques images d'un décor monté, sur un conteneur de 390×844. */
function runFrames(mount, n = 3) {
  const { env, container } = fakeEnv();
  container.clientWidth = 390;
  container.clientHeight = 844;
  const unmount = mount(container, env);
  assert.equal(typeof unmount, "function");
  for (let i = 1; i <= n; i++) env.frames.shift()(16 * i);
  assert.ok(env.raf > n, "la boucle continue");
  unmount();
  assert.equal(container.children.length, 0);
}

for (const id of ["aquarium", "cosmos", "divin", "noiror", "arcenciel", "neant"]) {
  test(`Légendaire ${id} : fond et en-tête dessinent sans erreur`, () => {
    const mod = decoOf(id);
    assert.ok(mod && typeof mod.headerBackdrop === "function", "module Légendaire enregistré");
    runFrames((c, env) => mod.mount(c, env));
    runFrames((c, env) => mod.headerBackdrop(c, env, { moyenne: 13.4 }));
    if (mod.overlay) runFrames((c, env) => mod.overlay(c, env));
  });
}

test("Divin et Arc-en-ciel : calque par-dessus l'appli", () => {
  assert.equal(typeof decoOf("divin").overlay, "function");
  assert.equal(typeof decoOf("arcenciel").overlay, "function");
});
