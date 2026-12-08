// Notifications de nouvelles notes, réglées comme dans l'appli (ui/SettingsScreen.kt) :
// fréquence de vérification, heures calmes, et titre dans la langue du thème équipé.
// La valeur de la note n'est jamais dans la notification (le serveur ne la connaît d'ailleurs pas).
import { THEMES } from "../public/js/themes-data.js";

const MIN = 60_000;
export const FREQS = [15, 30, 60];
const THEME_IDS = new Set(THEMES.map((t) => t.id));
const TITLES = new Map(THEMES.map((t) => [t.id, (t.vocab && t.vocab.notifTitle) || "Nouvelle note · {code}"]));

/** Heure locale (0–23) de l'abonné à l'instant `now`, d'après son décalage UTC en minutes. */
const localHour = (row, now) => new Date(now + (row.tz_offset || 0) * MIN).getUTCHours();

/** true pendant les heures calmes (début inclus, fin exclue ; peut passer minuit). */
export function inQuiet(row, now) {
  if (!row.quiet) return false;
  const h = localHour(row, now);
  const a = row.quiet_start;
  const b = row.quiet_end;
  if (a === b) return false;
  return a < b ? h >= a && h < b : h >= a || h < b;
}

/** Vérification due : l'intervalle choisi est écoulé, et on n'est pas dans les heures calmes. */
export function isDue(row, now) {
  if (inQuiet(row, now)) return false;
  return now - (row.last_notes_check || 0) >= (FREQS.includes(row.freq_min) ? row.freq_min : 30) * MIN;
}

/** Titre (texte du thème, avec le module) et corps, sans la note. */
export function notesMessage(themeId, fresh, modules) {
  const code = modules.length ? modules.map((m) => String(m).slice(0, 20)).join(", ") : "ta fiche";
  const title = (TITLES.get(themeId) || TITLES.get("auto")).split("{code}").join(code);
  return { title, body: fresh > 1 ? `${fresh} nouvelles notes` : "Ouvre Blagnion pour la voir" };
}

const hour = (x) => Number.isInteger(x) && x >= 0 && x <= 23;

/** Réglages envoyés par le site -> colonnes de push_subs, ou null si une valeur sort de ce que l'appli propose. */
export function checkPrefs(b) {
  if (!b || typeof b !== "object") return null;
  if (!FREQS.includes(b.freq) || typeof b.quiet !== "boolean" || !hour(b.quietStart) || !hour(b.quietEnd)) return null;
  if (!Number.isInteger(b.tz) || b.tz < -720 || b.tz > 840 || !THEME_IDS.has(b.theme)) return null;
  return { freq_min: b.freq, quiet: b.quiet ? 1 : 0, quiet_start: b.quietStart, quiet_end: b.quietEnd, tz_offset: b.tz, theme: b.theme };
}
