// Outils partagés : HTTP, temps (heure de Paris), cotes, cartes.

export class HttpError extends Error {
  constructor(status, message, extra) {
    super(message);
    this.status = status;
    this.extra = extra || {};
  }
}

export function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

export const clamp = (x, a, b) => Math.max(a, Math.min(b, x));

/** Garde SQL : fait échouer (et annuler) tout le batch si la requête précédente n'a pas modifié exactement 1 ligne. */
export const GUARD = "SELECT CASE WHEN changes() = 1 THEN 1 ELSE abs(-9223372036854775808) END";

export async function sha256(text) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function randomToken(bytes = 32) {
  const a = new Uint8Array(bytes);
  crypto.getRandomValues(a);
  return [...a].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Entier aléatoire uniforme dans [0, n) (générateur cryptographique). */
export function randInt(n) {
  const max = Math.floor(0x100000000 / n) * n;
  const a = new Uint32Array(1);
  do crypto.getRandomValues(a);
  while (a[0] >= max);
  return a[0] % n;
}

export function randomCode(len = 6) {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let s = "";
  for (let i = 0; i < len; i++) s += alphabet[randInt(alphabet.length)];
  return s;
}

// ---------------------------------------------------------------------------
// Temps : tout est calculé avec l'horloge du serveur, en heure de Paris.
// ---------------------------------------------------------------------------

const dayFmt = new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Paris", year: "numeric", month: "2-digit", day: "2-digit" });
const hourFmt = new Intl.DateTimeFormat("en-GB", { timeZone: "Europe/Paris", hour: "2-digit", hourCycle: "h23" });

export const parisDay = (ms) => dayFmt.format(new Date(ms)); // "2026-12-02"
export const parisHour = (ms) => Number(hourFmt.format(new Date(ms)));

/** Prochain minuit (heure de Paris) après `ms`. */
export function nextParisMidnight(ms) {
  const day = parisDay(ms);
  let t = Math.ceil(ms / 3600000) * 3600000;
  for (let i = 0; i < 30; i++, t += 3600000) {
    if (parisDay(t) !== day && parisHour(t) === 0) return t;
  }
  return t;
}

// ---------------------------------------------------------------------------
// Cotes : +5 % pour les joueurs en moyenne (cote = 1,05 / p), bornées [1,10 ; 25].
// p = probabilité que le résultat tombe dans [prédiction ± tolérance] selon une loi
// normale tronquée sur [0, 20]. Même formule côté appli pour l'affichage.
// ---------------------------------------------------------------------------

export const RTP = 1.05;
export const ODDS_MIN = 1.1;
export const ODDS_MAX = 25;
export const MAX_STAKE = 150;
export const TOLERANCES = [0.5, 1, 2];

function erf(x) {
  const s = Math.sign(x);
  x = Math.abs(x);
  const t = 1 / (1 + 0.3275911 * x);
  const y = 1 - ((((1.061405429 * t - 1.453152027) * t + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-x * x);
  return s * y;
}
const Phi = (z) => 0.5 * (1 + erf(z / Math.SQRT2));

export function distribution(kind, stat) {
  if (kind === "note") return [11.5, 3.5];
  if (stat === "min") return [4, 3];
  if (stat === "max") return [17.5, 2];
  return [11, 2.5];
}

export function probInRange(pred, tol, mu, sigma) {
  const lo = Math.max(0, pred - tol);
  const hi = Math.min(20, pred + tol);
  if (hi <= lo) return 0;
  const norm = Phi((20 - mu) / sigma) - Phi((0 - mu) / sigma);
  return (Phi((hi - mu) / sigma) - Phi((lo - mu) / sigma)) / norm;
}

export function oddsFor(bet, prediction) {
  if (bet.kind === "libre") {
    const n = JSON.parse(bet.choices || "[]").length;
    return Math.round(clamp(RTP * n, ODDS_MIN, ODDS_MAX) * 100) / 100;
  }
  const [mu, sigma] = distribution(bet.kind, bet.stat);
  const p = probInRange(Number(prediction), Number(bet.tolerance), mu, sigma);
  const o = p <= 0 ? ODDS_MAX : RTP / p;
  return Math.round(clamp(o, ODDS_MIN, ODDS_MAX) * 100) / 100;
}

// ---------------------------------------------------------------------------
// Cartes (blackjack) : sabot de 6 jeux, carte = entier 0..51.
// ---------------------------------------------------------------------------

export function newShoe(decks = 6) {
  const cards = [];
  for (let d = 0; d < decks; d++) for (let c = 0; c < 52; c++) cards.push(c);
  for (let i = cards.length - 1; i > 0; i--) {
    const j = randInt(i + 1);
    [cards[i], cards[j]] = [cards[j], cards[i]];
  }
  return cards;
}

export function handValue(cards) {
  let total = 0;
  let aces = 0;
  for (const c of cards) {
    const r = c % 13;
    if (r === 0) {
      aces++;
      total += 11;
    } else if (r >= 9) total += 10; // 10, J, Q, K
    else total += r + 1;
  }
  while (total > 21 && aces > 0) {
    total -= 10;
    aces--;
  }
  return total;
}

export const isBlackjack = (cards) => cards.length === 2 && handValue(cards) === 21;

const RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"];
const SUITS = ["♠", "♥", "♦", "♣"];
export const cardLabel = (c) => RANKS[c % 13] + SUITS[Math.floor(c / 13) % 4];

/** Le croupier tire tant qu'il a moins de 17, et s'arrête à 17 ou plus. */
export function dealerPlay(dealer, shoe) {
  while (handValue(dealer) < 17) dealer.push(shoe.pop());
}

/** Résultat d'une main : { outcome, payout } (payout = somme rendue au joueur, mise comprise). */
export function settleHand(player, dealer, bet) {
  const pv = handValue(player);
  const dv = handValue(dealer);
  const pBJ = isBlackjack(player);
  const dBJ = isBlackjack(dealer);
  if (pv > 21) return { outcome: "bust", payout: 0 };
  if (pBJ && dBJ) return { outcome: "push", payout: bet };
  if (pBJ) return { outcome: "blackjack", payout: bet + Math.floor(bet * 1.5) };
  if (dBJ) return { outcome: "lose", payout: 0 };
  if (dv > 21 || pv > dv) return { outcome: "win", payout: bet * 2 };
  if (pv === dv) return { outcome: "push", payout: bet };
  return { outcome: "lose", payout: 0 };
}

// ---------------------------------------------------------------------------
// Roulette européenne (un seul zéro).
// ---------------------------------------------------------------------------

export const RED = new Set([1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36]);

export function rouletteColor(n) {
  if (n === 0) return "green";
  return RED.has(n) ? "red" : "black";
}

/** Multiplicateur (mise comprise) d'une mise de roulette pour le numéro sorti, 0 si perdue. */
export function rouletteMultiplier(bet, n) {
  const v = Number(bet.value);
  switch (bet.type) {
    case "number":
      return v === n ? 36 : 0;
    case "red":
      return n !== 0 && RED.has(n) ? 2 : 0;
    case "black":
      return n !== 0 && !RED.has(n) ? 2 : 0;
    case "even":
      return n !== 0 && n % 2 === 0 ? 2 : 0;
    case "odd":
      return n % 2 === 1 ? 2 : 0;
    case "low":
      return n >= 1 && n <= 18 ? 2 : 0;
    case "high":
      return n >= 19 ? 2 : 0;
    case "dozen":
      return n !== 0 && Math.ceil(n / 12) === v ? 3 : 0;
    case "column":
      return n !== 0 && ((n - 1) % 3) + 1 === v ? 3 : 0;
    default:
      return 0;
  }
}

export function validRouletteBet(b) {
  const v = Number(b.value);
  switch (b.type) {
    case "number":
      return Number.isInteger(v) && v >= 0 && v <= 36;
    case "dozen":
    case "column":
      return Number.isInteger(v) && v >= 1 && v <= 3;
    case "red":
    case "black":
    case "even":
    case "odd":
    case "low":
    case "high":
      return true;
    default:
      return false;
  }
}

// ---------------------------------------------------------------------------
// Boutique : prix fixés côté serveur.
// ---------------------------------------------------------------------------

export const SHOP = {
  bureau98: 150,
  pixel: 150,
  aurore: 150,
  vaporwave: 150,
  cosmos: 400,
  aquarium: 400,
  noiror: 400,
  hologramme: 400,
  hentai: 400,
  armpit: 400,
  feet: 400,
};
