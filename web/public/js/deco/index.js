// Cadre des décors : un <canvas> fixe derrière le contenu, animé par requestAnimationFrame.
// - mouvement réduit (prefers-reduced-motion) : une seule image fixe, aucune boucle ;
// - onglet caché : la boucle s'arrête, elle reprend au retour ;
// - `env` = le navigateur (window) ; remplaçable dans les tests.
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

/** Décor propre à un thème (Légendaires, étapes 9 à 11) : { mount(container, env) -> unmount }. */
export function registerDeco(themeId, mod) {
  LEGENDS.set(themeId, mod);
}

/** Module du décor d'un thème (null : pas de décor). */
export const decoOf = (themeId) => LEGENDS.get(themeId) || BY_DECO[themeById(themeId).deco] || null;

/** Monte le décor du thème dans `container` ; renvoie la fonction qui le retire. */
export function mountDeco(themeId, container, env = globalThis) {
  const mod = decoOf(themeId);
  if (!mod) return () => {};
  return mod.mount(container, env);
}

/** Calque par-dessus l'appli (plumes du Divin, traînée de l'Arc-en-ciel) ; ne capte aucun geste. */
export function mountOverlay(themeId, container, env = globalThis) {
  const mod = decoOf(themeId);
  return mod && mod.overlay ? mod.overlay(container, env) : () => {};
}
