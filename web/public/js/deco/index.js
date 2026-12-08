import { themeById } from "../theme-spec.js";
export { canvasDeco } from "./canvas.js";
import { COMMON } from "./common.js";
import { kawaii } from "./kawaii.js";
import { aquarium } from "./aquarium.js";
import { cosmos } from "./cosmos.js";
import { divin } from "./divin.js";
import { noiror } from "./noiror.js";
import { arcenciel } from "./arcenciel.js";
import { neant } from "./neant.js";

const BY_DECO = { ...COMMON, Kawaii: kawaii };
const LEGENDS = new Map([
  ["aquarium", aquarium],
  ["cosmos", cosmos],
  ["divin", divin],
  ["noiror", noiror],
  ["arcenciel", arcenciel],
  ["neant", neant],
]);

export function registerDeco(themeId, mod) {
  LEGENDS.set(themeId, mod);
}

export const decoOf = (themeId) => LEGENDS.get(themeId) || BY_DECO[themeById(themeId).deco] || null;

export function mountDeco(themeId, container, env = globalThis) {
  const mod = decoOf(themeId);
  if (!mod) return () => {};
  return mod.mount(container, env);
}

export function mountOverlay(themeId, container, env = globalThis) {
  const mod = decoOf(themeId);
  return mod && mod.overlay ? mod.overlay(container, env) : () => {};
}
