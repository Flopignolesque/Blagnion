// Lecture des thèmes (sans DOM) : thème par id, textes du thème (notifs, phrase sous la moyenne).
import { THEMES } from "./themes-data.js";

const byId = new Map(THEMES.map((t) => [t.id, t]));

/** Thème par id ; un thème inconnu ou retiré redevient le thème Normal. */
export const themeById = (id) => byId.get(id) || THEMES[0];

const fill = (tpl, vars) => tpl.replace(/\{(code|desc|v)\}/g, (_, k) => String(vars[k] ?? ""));

export const notifTitle = (t, code, v) => fill(t.vocab.notifTitle, { code, v });
export const notifText = (t, desc, v) => fill(t.vocab.notifText, { desc, v });

/** Petite phrase sous la moyenne générale (null = rien). */
export function comment(t, m) {
  const c = t.vocab.comment;
  if (c == null || typeof c === "string") return c ?? null;
  if (m == null) return c.none;
  return m >= 14 ? c.high : m >= 10 ? c.ok : c.low;
}
