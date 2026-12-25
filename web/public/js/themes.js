import { readable } from "./color.js";
import { decoOf, mountDeco, mountOverlay } from "./deco/index.js";
import { el } from "./dom.js";
import { actions, registry } from "./state.js";
import { themeById } from "./theme-spec.js";
import { THEMES } from "./themes-data.js";
import * as vault from "./vault.js";

export { themeById };

const MODES = [
  ["system", "Système"],
  ["light", "Clair"],
  ["dark", "Sombre"],
];
const FONT = { cursive: "round", serif: "serif", limelight: "serif", audiowide: "wide", mono: "mono", pixel: "mono", type: "type", hand: "hand" };

const prefs = { theme: "auto", mode: "system" };
const darkQuery = window.matchMedia("(prefers-color-scheme: dark)");
const VARS = ["--paper", "--surface", "--ink", "--ink-2", "--line", "--accent", "--accent-2", "--on-accent", "--container", "--root-ink", "--root-ink-2", "--root-accent", "--root-danger", "--card-ink-2", "--card-accent", "--accent-fill"];

export const current = () => themeById(prefs.theme);

function setVars(vars) {
  const s = document.documentElement.style;
  for (const k of VARS) s.removeProperty(k);
  for (const [k, v] of Object.entries(vars)) if (/^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$/.test(v || "")) s.setProperty(k, v);
}

const opaque = (c) => (c && c.length === 9 ? c.slice(0, 7) : c);
function over(c, under) {
  if (!c || c.length !== 9) return c;
  const a = parseInt(c.slice(7), 16) / 255;
  const part = (x, i) => parseInt(x.slice(i, i + 2), 16);
  return "#" + [1, 3, 5].map((i) => Math.round(part(c, i) * a + part(under, i) * (1 - a)).toString(16).padStart(2, "0")).join("");
}

let deco = { id: null, unmount: () => {} };
export const LEGENDARY = new Set(["cosmos", "aquarium", "noiror", "arcenciel", "neant", "divin"]);

function setDeco(id) {
  if (deco.id === id) return;
  deco.unmount();
  let host = document.getElementById("deco");
  if (!host) {
    host = el("div", { id: "deco", "aria-hidden": "true" });
    document.body.prepend(host);
  }
  let over = document.getElementById("deco-over");
  if (!over) {
    over = el("div", { id: "deco-over", "aria-hidden": "true" });
    document.body.append(over);
  }
  const off = [mountDeco(id, host), mountOverlay(id, over)];
  deco = { id, unmount: () => off.forEach((f) => f()) };
}

export function applyTheme(id, mode = prefs.mode) {
  const t = themeById(id);
  const root = document.documentElement;
  const wantDark = mode === "dark" || (mode === "system" && darkQuery.matches);
  const dark = t.force === "dark" || (t.force !== "light" && wantDark);
  for (const c of [...root.classList]) if (/^(deco|font|mode|card|legend)-/.test(c)) root.classList.remove(c);
  root.dataset.theme = t.id;
  const meta = document.querySelector('meta[name="theme-color"]');
  const c = t.colors;
  const sc = dark ? c.dark || c.light : c.light || c.dark;
  if (!sc) {
    root.classList.add("mode-" + (dark ? "dark" : "light"));
    setVars(dark ? { "--accent": c.accent.dark, "--accent-2": c.accent.darkTertiary, "--on-accent": "#0B1D51" } : { "--accent": c.accent.light, "--accent-2": c.accent.lightTertiary });
    meta?.setAttribute("content", dark ? "#14131A" : c.accent.light);
  } else {
    const isDark = sc === c.dark;
    root.classList.add("mode-" + (isDark ? "dark" : "light"));
    const paper = opaque(sc.bg && sc.bg.length === 9 && sc.bg.endsWith("00") ? sc.paper : sc.bg);
    const card = over(sc.surface, paper);
    setVars({
      "--paper": paper,
      "--root-ink": readable(sc.onSurface, paper),
      "--root-ink-2": readable(sc.onVariant, paper),
      "--root-accent": readable(sc.primary, paper),
      "--root-danger": readable(isDark ? "#FF7A73" : "#B02A25", paper),
      "--card-ink-2": readable(sc.onVariant, card),
      "--card-accent": readable(sc.primary, card),
      "--accent-fill": readable(sc.primary, sc.onPrimary),
      "--surface": sc.surface,
      "--container": sc.container,
      "--ink": sc.onSurface,
      "--ink-2": sc.onVariant,
      "--line": sc.outline,
      "--accent": sc.primary,
      "--on-accent": sc.onPrimary,
      "--accent-2": sc.tertiary,
    });
    meta?.setAttribute("content", paper);
  }
  root.classList.toggle("gray-cards", t.id === "bureau98");
  if (t.deco && t.deco !== "None") root.classList.add("deco-" + t.deco.toLowerCase());
  root.classList.add("card-" + String(t.card || "Rounded").toLowerCase());
  if (LEGENDARY.has(t.id)) root.classList.add("legend-" + t.id);
  const f = FONT[t.titleFont] || FONT[t.bodyFont];
  if (f) root.classList.add("font-" + f);
  setDeco(t.id);
}
darkQuery.addEventListener("change", () => applyTheme(prefs.theme));
document.addEventListener(
  "click",
  (e) => {
    const mod = deco.id && decoOf(deco.id);
    if (mod && mod.cardTap) mod.cardTap(e);
  },
  { passive: true },
);

async function save() {
  await vault.savePref("theme", { ...prefs }).catch(() => {});
}

export async function equip(id) {
  prefs.theme = themeById(id).id;
  applyTheme(prefs.theme);
  if (actions.onThemeChange) actions.onThemeChange(prefs.theme);
  actions.rerender();
  await save();
}

async function setMode(mode) {
  prefs.mode = MODES.some(([k]) => k === mode) ? mode : "system";
  applyTheme(prefs.theme);
  actions.rerender();
  await save();
}

export function preview(t, cls = "theme-preview") {
  const p = t.preview.length >= 2 ? t.preview : [t.preview[0], t.preview[0]];
  return el("span", { class: cls, "aria-hidden": "true", vars: { "--a": p[0], "--b": p[1], "--c": p[2] || p[1] } }, el("span", { text: t.emoji }));
}

function themesScreen() {
  return el(
    "main",
    { class: "screen" },
    el(
      "header",
      { class: "detail-head" },
      el("button", { class: "back", type: "button", "aria-label": "Retour", text: "‹ Retour", on: { click: () => actions.back() } }),
      el("h1", { class: "page-title", text: "Thèmes" }),
    ),
    el(
      "div",
      { class: "theme-grid" },
      THEMES.map((t) =>
        el(
          "button",
          {
            class: "theme-cell", type: "button", "data-k": t.id, "aria-current": prefs.theme === t.id ? "true" : null,
            "aria-label": `${t.name}${prefs.theme === t.id ? " (équipé)" : ""}`,
            on: { click: () => equip(t.id) },
          },
          preview(t),
          prefs.theme === t.id ? el("span", { class: "theme-check", "aria-hidden": "true", text: "✓" }) : null,
          el("span", { class: "theme-name font-" + (FONT[t.titleFont] || "base"), text: t.name }),
          t.desc ? el("span", { class: "meta", text: t.desc }) : null,
        ),
      ),
    ),
  );
}

function appearanceSection() {
  const t = current();
  return el(
    "section",
    { class: "block" },
    el("h2", { text: "Apparence" }),
    el(
      "div",
      { class: "card appearance" },
      el(
        "div",
        { class: "choice-row" },
        el("span", { class: "row-title", text: "Mode" }),
        el(
          "div",
          { class: "seg", role: "radiogroup", "aria-label": "Mode" },
          MODES.map(([k, label]) =>
            el("button", { class: "seg-btn", type: "button", role: "radio", "data-k": k, "aria-checked": String(prefs.mode === k), text: label, on: { click: () => setMode(k) } }),
          ),
        ),
      ),
      el(
        "button",
        { class: "theme-open", type: "button", on: { click: () => actions.go({ type: "themes" }) } },
        preview(t, "theme-preview small"),
        el("span", { class: "row-main" }, el("span", { class: "row-title", text: "Thème" }), el("span", { class: "meta", text: `${t.emoji} ${t.name}` })),
        el("span", { class: "chev", "aria-hidden": "true", text: "›" }),
      ),
    ),
  );
}

registry.views.themes = themesScreen;
registry.settings[2] = appearanceSection;
actions.equipTheme = equip;
actions.theme = current;
const prevWipe = actions.beforeWipe;
actions.beforeWipe = async () => {
  if (prevWipe) await prevWipe();
  Object.assign(prefs, { theme: "auto", mode: "system" });
  applyTheme("auto");
};

const saved = await vault.loadPref("theme").catch(() => null);
if (saved && typeof saved === "object") {
  prefs.theme = themeById(saved.theme).id;
  prefs.mode = MODES.some(([k]) => k === saved.mode) ? saved.mode : "system";
}
applyTheme(prefs.theme);
