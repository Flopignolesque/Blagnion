const VERSION = "sp-dev";
const SHELL = [
  "/", "/css/app.css", "/manifest.webmanifest", "/fonts/bricolage.woff2",
  "/js/api.js", "/js/app.js", "/js/color.js", "/js/deco/aquarium.js", "/js/deco/arcenciel.js", "/js/deco/canvas.js", "/js/deco/common.js",
  "/js/deco/cosmos.js", "/js/deco/divin.js", "/js/deco/index.js", "/js/deco/kawaii.js", "/js/deco/legend.js", "/js/deco/neant.js",
  "/js/deco/noiror.js", "/js/dom.js", "/js/edt/logic.js", "/js/edt/screens.js", "/js/envelope.js", "/js/lock.js",
  "/js/mails.js", "/js/moyenne.js", "/js/news.js", "/js/notes.js", "/js/notify.js", "/js/sim.js",
  "/js/simulator.js", "/js/state.js", "/js/tabs.js", "/js/theme-spec.js", "/js/themes-data.js", "/js/themes.js",
  "/js/toast.js", "/js/vault.js",
  "/icons/icon-192.png", "/icons/apple-touch-icon.png",
];

self.addEventListener("install", (ev) => {
  ev.waitUntil(caches.open(VERSION).then((c) => c.addAll(SHELL.map((u) => new Request(u, { cache: "reload" })))));
});

self.addEventListener("activate", (ev) => {
  ev.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== VERSION).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener("message", (ev) => {
  if (ev.data === "remplace") self.skipWaiting();
});

async function serve(req, path) {
  const c = await caches.open(VERSION);
  const saved = await c.match(path);
  if (saved) return saved;
  const res = await fetch(req);
  if (res.ok) await c.put(path, res.clone());
  return res;
}

self.addEventListener("fetch", (ev) => {
  const url = new URL(ev.request.url);
  if (ev.request.method !== "GET" || url.origin !== self.location.origin || !SHELL.includes(url.pathname)) return;
  ev.respondWith(serve(ev.request, url.pathname));
});

self.addEventListener("push", (ev) => {
  let d = {};
  try {
    d = ev.data ? ev.data.json() : {};
  } catch {
    d = {};
  }
  const url = typeof d.url === "string" && /^\/(?!\/)[a-z0-9/#-]*$/i.test(d.url) ? d.url : "/";
  ev.waitUntil(
    self.registration.showNotification(String(d.title || "Blagnion").slice(0, 80), {
      body: String(d.body || "").slice(0, 180),
      tag: String(d.tag || "sp").slice(0, 32),
      icon: "/icons/icon-192.png",
      data: { url },
    }),
  );
});

self.addEventListener("notificationclick", (ev) => {
  ev.notification.close();
  const url = (ev.notification.data && ev.notification.data.url) || "/";
  ev.waitUntil(
    self.clients.matchAll({ type: "window", includeUncontrolled: true }).then((list) => {
      for (const c of list) {
        if (new URL(c.url).origin === self.location.origin && "focus" in c) {
          c.navigate(url).catch(() => {});
          return c.focus();
        }
      }
      return self.clients.openWindow(url);
    }),
  );
});
