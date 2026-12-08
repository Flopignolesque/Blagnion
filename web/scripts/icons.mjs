// Icônes du site : le logo de l'appli (calendrier qui sourit, res/drawable/ic_launcher_foreground.xml) sur le fond
// Synthwave (ic_launcher_background.xml : dégradé 315°, #14002B -> #00E5FF), rendus avec Playwright.
// Usage : node scripts/icons.mjs (dans web/). Écrit public/icons/*.png.
import fs from "node:fs";
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";

const require = createRequire(import.meta.url);
const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const RES = path.resolve(WEB, "../app/src/main/res/drawable");
const OUT = path.join(WEB, "public/icons");

/** Chemins du vecteur Android -> éléments SVG (mêmes commandes : M H V A Q Z). */
function foreground() {
  const xml = fs.readFileSync(path.join(RES, "ic_launcher_foreground.xml"), "utf8");
  const paths = [...xml.matchAll(/<path([\s\S]*?)\/>/g)].map((m) => {
    const attr = (n) => (new RegExp(`android:${n}="([^"]*)"`).exec(m[1]) || [])[1];
    const fill = "#" + attr("fillColor").slice(3); // #AARRGGBB -> #RRGGBB
    const d = attr("pathData").replace(/\s+/g, " ").trim();
    const rule = attr("fillType") === "evenOdd" ? ' fill-rule="evenodd"' : "";
    return `<path fill="${fill}"${rule} d="${d}"/>`;
  });
  return paths.join("");
}

// Android : angle 315 = du coin haut-gauche vers le bas-droit.
const svg = (size, viewBox) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="${viewBox}">
<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#14002B"/><stop offset="1" stop-color="#00E5FF"/></linearGradient></defs>
<rect x="0" y="0" width="108" height="108" fill="url(#g)"/>${foreground()}</svg>`;

// Icône classique : la partie visible d'une icône adaptative (72 sur 108) ; masquable : la couche entière
// (le logo reste dans la zone sûre de 80 %).
const ICONS = [
  ["apple-touch-icon.png", 180, "18 18 72 72"],
  ["icon-192.png", 192, "18 18 72 72"],
  ["icon-512.png", 512, "18 18 72 72"],
  ["icon-maskable-512.png", 512, "0 0 108 108"],
];

const { chromium } = require("playwright");
const browser = await chromium.launch();
try {
  const page = await browser.newPage({ deviceScaleFactor: 1 });
  for (const [file, size, vb] of ICONS) {
    await page.setViewportSize({ width: size, height: size });
    await page.setContent(`<!doctype html><style>html,body{margin:0}svg{display:block}</style>${svg(size, vb)}`);
    await page.screenshot({ path: path.join(OUT, file), clip: { x: 0, y: 0, width: size, height: size } });
    console.log(`${file} ${size}×${size}`);
  }
} finally {
  await browser.close();
}
