import { THEMES } from "../public/js/themes-data.js";

const MIN = 60_000;
export const FREQS = [15, 30, 60];
const THEME_IDS = new Set(THEMES.map((t) => t.id));
const TITLES = new Map(THEMES.map((t) => [t.id, (t.vocab && t.vocab.notifTitle) || "Nouvelle note · {code}"]));

const localHour = (row, now) => new Date(now + (row.tz_offset || 0) * MIN).getUTCHours();

export function inQuiet(row, now) {
  if (!row.quiet) return false;
  const h = localHour(row, now);
  const a = row.quiet_start;
  const b = row.quiet_end;
  if (a === b) return false;
  return a < b ? h >= a && h < b : h >= a || h < b;
}

export function isDue(row, now) {
  if (inQuiet(row, now)) return false;
  return now - (row.last_notes_check || 0) >= (FREQS.includes(row.freq_min) ? row.freq_min : 30) * MIN;
}

export function notesMessage(themeId, fresh, modules) {
  const code = modules.length ? modules.map((m) => String(m).slice(0, 20)).join(", ") : "ta fiche";
  const title = (TITLES.get(themeId) || TITLES.get("auto")).split("{code}").join(code);
  return { title, body: fresh > 1 ? `${fresh} nouvelles notes` : "Ouvre Blagnion pour la voir" };
}

const hour = (x) => Number.isInteger(x) && x >= 0 && x <= 23;

export function checkPrefs(b) {
  if (!b || typeof b !== "object") return null;
  if (!FREQS.includes(b.freq) || typeof b.quiet !== "boolean" || !hour(b.quietStart) || !hour(b.quietEnd)) return null;
  if (!Number.isInteger(b.tz) || b.tz < -720 || b.tz > 840 || !THEME_IDS.has(b.theme)) return null;
  return { freq_min: b.freq, quiet: b.quiet ? 1 : 0, quiet_start: b.quietStart, quiet_end: b.quietEnd, tz_offset: b.tz, theme: b.theme };
}
