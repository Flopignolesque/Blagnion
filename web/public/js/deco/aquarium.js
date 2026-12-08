// Thème Légendaire « Aquarium » (ui/LegendAquarium.kt) : récif vivant, poissons qui fuient le doigt,
// nourriture au tap, cartes en verre d'eau (CSS), moyenne dans une bulle qui respire.
import { cardRipple, simCanvas, mulberry, TAU, lerp, clamp, rgba, mix, grad, radial, conic, noteColor, numVal, line, disc, ring } from "./legend.js";

const PI = Math.PI;
const AQUA = "#7FDBFF";

// Espèces : dos, flanc, ventre, nageoires, rayures blanches, flanc bicolore (gramma).
const SPECIES = [
  { top: "#E0560A", body: "#FF7A1F", belly: "#FFB066", fin: "#FF8E3C", stripes: true }, // poisson-clown
  { top: "#1A3FA8", body: "#2D7DF6", belly: "#6FB6FF", fin: "#FFD23F" }, // chirurgien bleu
  { top: "#F2B705", body: "#FFD84A", belly: "#FFF0A0", fin: "#FFE27A" }, // chirurgien jaune
  { top: "#7A2FD0", body: "#B05CFF", belly: "#D9A6FF", fin: "#FFB347", bicolor: "#FFC23D" }, // gramma royal
  { top: "#1FA3B0", body: "#5CE1E6", belly: "#D8FFFF", fin: "#8FF3F7" }, // néon
];

/** Corail branchu (y vers le haut négatif) : segments [x1, y1, x2, y2, largeur, profondeur]. */
function genCoral(seed) {
  const r = mulberry(seed * 7919);
  const out = [];
  const branch = (x, y, ang, len, width, depth) => {
    const x2 = x + Math.cos(ang) * len;
    const y2 = y + Math.sin(ang) * len;
    out.push([x, y, x2, y2, width, depth]);
    if (depth >= 4) return;
    const n = depth === 0 ? 3 : 2;
    for (let k = 0; k < n; k++) {
      const spread = (k - (n - 1) / 2) * 0.55 + (r() - 0.5) * 0.3;
      branch(x2, y2, ang + spread, len * (0.68 + r() * 0.15), width * 0.7, depth + 1);
    }
  };
  branch(0, 0, -PI / 2, 26 + seed * 3, 7, 0);
  return out;
}

const CORALS = [genCoral(1), genCoral(2)];
const CORAL_X = [0.3, 0.8];
const CORAL_COLOR = ["#FF7F6B", "#E85D9E"];
const WEED_X = [0.05, 0.11, 0.21, 0.42, 0.58, 0.66, 0.91];
const WEED_H = [0.26, 0.19, 0.3, 0.17, 0.24, 0.33, 0.22];

function aquaSim() {
  const rnd = mulberry(0xa9a);
  const s = { w: 0, h: 0, t: 0, fish: [], food: [], bubbles: [], emit: 0, finger: { x: 0, y: 0, down: false }, fingerAmt: 0, tilt: 0, tap: { x: 0, y: 0, age: 99 }, inited: false };
  let prepared = null; // décor statique (sable, rochers, étoile), recalculé quand la taille change

  const sandTop = (x) => s.h * 0.885 + Math.sin((x / Math.max(s.w, 1)) * PI * 3) * s.h * 0.012 + Math.sin((x / Math.max(s.w, 1)) * PI * 7 + 1) * s.h * 0.006;

  function prepare() {
    const { w, h } = s;
    const r = mulberry(42);
    const sand = [];
    for (let i = 0; i <= 40; i++) sand.push([(w * i) / 40, sandTop((w * i) / 40)]);
    const dots = [];
    for (let i = 0; i < 70; i++) {
      const x = r() * w;
      const top = sandTop(x);
      dots.push([x, top + 4 + r() * (h - top - 4), 0.6 + r() * 1.2]);
    }
    const rocks = [0.08, 0.7, 0.95].map((fx, k) => {
      const rx = [46, 34, 40][k];
      const ry = [30, 22, 34][k];
      const cx = fx * w;
      const cy = sandTop(cx) + 6;
      const pts = [];
      for (let i = 0; i <= 11; i++) {
        const a = (TAU * (i % 11)) / 11;
        const rr = 0.82 + r() * 0.22;
        pts.push([cx + Math.cos(a) * rx * rr, cy + Math.sin(a) * ry * rr]);
      }
      return { pts, cy, ry };
    });
    const star = [];
    const sx = w * 0.52;
    const sy = sandTop(sx) + 14;
    for (let i = 0; i < 10; i++) {
      const a = -PI / 2 + (i * PI) / 5;
      const rr = i % 2 === 0 ? 13 : 5.5;
      star.push([sx + Math.cos(a) * rr, sy + Math.sin(a) * rr * 0.75]);
    }
    prepared = { w, h, sand, dots, rocks, star };
  }

  function spawnBubble(x, y, r, vx) {
    if (s.bubbles.length >= 80) return;
    s.bubbles.push({ x, y, r, vx, speed: 32 + r * 9 + rnd() * 14, ph: rnd() * TAU, amp: 2 + rnd() * 5 });
  }

  function init() {
    s.inited = true;
    for (let i = 0; i < 8; i++) {
      let wander = rnd() < 0.5 ? 0 : PI;
      wander += (rnd() - 0.5) * 0.6;
      const vx = Math.cos(wander) * 30;
      s.fish.push({ sp: SPECIES[i % SPECIES.length], len: 34 + rnd() * 28, x: rnd() * s.w, y: s.h * (0.12 + rnd() * 0.62), vx, vy: 0, wander, turn: vx >= 0 ? 1 : -1, tail: rnd() * TAU, ang: 0, panic: 0, chomp: 0 });
    }
    for (let k = 0; k < 18; k++) spawnBubble(rnd() * s.w, rnd() * s.h * 0.9, 1.5 + rnd() * 4, 0);
  }

  s.resize = (w, h) => {
    s.w = w;
    s.h = h;
    if (w <= 0 || h <= 0) return;
    prepare();
    if (!s.inited) init();
  };

  s.onTap = (x, y) => {
    if (!s.inited) return;
    s.tap = { x, y, age: 0 };
    for (let k = 0; k < 12; k++) {
      const a = rnd() * TAU;
      spawnBubble(x + Math.cos(a) * 6, y + Math.sin(a) * 6, 1.8 + rnd() * 5, Math.cos(a) * (40 + rnd() * 70));
    }
    if (y < sandTop(x) - 10) {
      for (let k = 0; k < 7 && s.food.length < 36; k++) {
        s.food.push({ x: x + (rnd() - 0.5) * 36, y: y + (rnd() - 0.5) * 16, vx: (rnd() - 0.5) * 40, vy: 16 + rnd() * 16, age: 0, ph: rnd() * TAU });
      }
    }
  };

  s.step = (dt, p, tilt) => {
    if (!s.inited) return;
    const { w, h } = s;
    s.t = (s.t + dt) % 3600;
    s.tilt = tilt.x;
    s.finger = p;
    s.fingerAmt += ((p.down ? 1 : 0) - s.fingerAmt) * Math.min(1, dt * 5);
    s.tap.age += dt;

    // Nourriture qui coule puis disparaît
    for (const g of s.food) {
      g.age += dt;
      const floor = sandTop(g.x) + 2;
      if (g.y < floor) {
        g.y = Math.min(floor, g.y + g.vy * dt);
        g.x += g.vx * dt + Math.sin(g.age * 3 + g.ph) * 9 * dt;
        g.vx *= 1 - Math.min(1, dt * 2);
      }
    }
    s.food = s.food.filter((g) => g.age <= 16 && !g.eaten);

    // Poissons
    const fleeR = 140;
    for (const f of s.fish) {
      const l = f.len;
      const sizeN = (l - 34) / 28;
      const cruise = 34 + 26 * (1 - sizeN);
      f.wander += (rnd() - 0.5) * 5 * dt;
      let a = f.wander;
      if ((f.x < 30 && Math.cos(a) < 0) || (f.x > w - 30 && Math.cos(a) > 0)) f.wander = a = PI - a;
      if ((f.y < h * 0.1 && Math.sin(a) < 0) || (f.y > h * 0.8 && Math.sin(a) > 0)) f.wander = a = -a;
      let dx = Math.cos(a) * cruise;
      let dy = Math.sin(a) * 0.45 * cruise;
      let hunting = false;

      // Vers le grain le plus proche
      let best = null;
      let bestD = Infinity;
      for (const g of s.food) {
        if (g.eaten) continue;
        const dd = (g.x - f.x) ** 2 + (g.y - f.y) ** 2;
        if (dd < bestD) [bestD, best] = [dd, g];
      }
      if (best) {
        const dist = Math.sqrt(bestD);
        const mouthX = f.x + f.turn * l * 0.45;
        if ((Math.abs(best.x - mouthX) < l * 0.3 && Math.abs(best.y - f.y) < l * 0.25) || dist < l * 0.3) {
          best.eaten = true;
          f.chomp = 1;
          spawnBubble(mouthX, f.y - l * 0.05, 1.8, 0);
          spawnBubble(mouthX, f.y - l * 0.12, 1.2, 0);
        } else {
          const sp = cruise * 2.3;
          dx = ((best.x - f.x) / dist) * sp;
          dy = ((best.y - f.y) / dist) * sp;
          hunting = true;
        }
      }

      // Fuite devant le doigt
      if (p.down) {
        const ex = f.x - p.x;
        const ey = f.y - p.y;
        const dist = Math.hypot(ex, ey);
        if (dist < fleeR) {
          const k = 1 - dist / fleeR;
          const nx = dist > 1 ? ex / dist : 1;
          const ny = dist > 1 ? ey / dist : 0;
          const flee = 180 + 160 * k;
          dx = dx * (1 - k) + nx * flee;
          dy = dy * (1 - k) + ny * flee;
          f.panic = Math.max(f.panic, k);
        }
      }

      // Séparation
      for (const o of s.fish) {
        if (o === f) continue;
        const ex = f.x - o.x;
        const ey = f.y - o.y;
        const minD = (l + o.len) * 0.5;
        const dd = ex * ex + ey * ey;
        if (dd < minD * minD && dd > 0.01) {
          const dist = Math.sqrt(dd);
          const k = (1 - dist / minD) * cruise * 1.4;
          dx += (ex / dist) * k;
          dy += (ey / dist) * k;
        }
      }
      dx += tilt.x * 24;

      const rate = 2 + f.panic * 7 + (hunting ? 1.5 : 0);
      const fr = Math.min(1, rate * dt);
      f.vx += (dx - f.vx) * fr;
      f.vy += (dy - f.vy) * fr;
      const sp = Math.hypot(f.vx, f.vy);
      const maxSp = cruise * 2.6 + f.panic * 300;
      if (sp > maxSp) {
        f.vx *= maxSp / sp;
        f.vy *= maxSp / sp;
      }
      f.x += f.vx * dt;
      f.y += f.vy * dt;
      if (f.x < -l * 0.3) [f.x, f.vx] = [-l * 0.3, Math.abs(f.vx)];
      if (f.x > w + l * 0.3) [f.x, f.vx] = [w + l * 0.3, -Math.abs(f.vx)];
      const yMax = sandTop(f.x) - l * 0.3;
      if (f.y < h * 0.05) [f.y, f.vy] = [h * 0.05, Math.abs(f.vy)];
      if (f.y > yMax) [f.y, f.vy] = [yMax, -Math.abs(f.vy)];
      if (f.panic > 0.25 || hunting) f.wander = Math.atan2(f.vy / 0.45, f.vx);

      f.panic = Math.max(0, f.panic - dt * 0.9);
      f.chomp = Math.max(0, f.chomp - dt * 3);
      const spd = Math.hypot(f.vx, f.vy);
      f.tail += dt * (5 + (spd / l) * 5 + f.panic * 14);
      if (f.tail > 1000) f.tail -= TAU * 150;
      // Demi-tour progressif (aplatissement = rotation 3D)
      const target = f.vx > 6 ? 1 : f.vx < -6 ? -1 : f.turn >= 0 ? 1 : -1;
      f.turn += (target - f.turn) * Math.min(1, dt * (5 + f.panic * 8));
      const ang = (Math.atan2(f.vy, Math.abs(f.vx) + 1) * 180) / PI;
      f.ang += (clamp(ang, -40, 40) - f.ang) * Math.min(1, dt * 6);
    }

    // Bulles : du fond (trois sources + une au hasard), elles remontent en ondulant
    s.emit += dt * 3.5;
    while (s.emit >= 1) {
      s.emit -= 1;
      const spot = Math.floor(rnd() * 4);
      const x = [w * 0.12, w * 0.55, w * 0.86, rnd() * w][spot] + (rnd() - 0.5) * 8;
      spawnBubble(x, sandTop(x), 1.4 + rnd() * 3.6, 0);
    }
    for (const b of s.bubbles) {
      b.y -= b.speed * dt;
      b.x += (b.vx + tilt.x * 22) * dt;
      b.vx *= 1 - Math.min(1, dt * 3);
      b.ph += dt * (2.5 + 6 / Math.max(b.r, 0.5));
    }
    s.bubbles = s.bubbles.filter((b) => b.y >= -b.r * 2);
  };

  // ---------------- Dessin ----------------

  const poly = (g, pts) => {
    g.beginPath();
    pts.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y)));
    g.closePath();
  };

  function drawRays(g) {
    const { w, h, t, tilt } = s;
    const len = h * 0.78;
    const brush = grad(g, 0, 0, 0, len, [[0, "rgba(255,255,255,0.9)"], [1, "rgba(255,255,255,0)"]]);
    for (let k = 0; k < 5; k++) {
      const base = w * (0.08 + k * 0.21) + Math.sin(t * 0.23 + k * 1.7) * w * 0.05 + tilt * w * 0.06;
      const tw = w * (0.05 + 0.025 * Math.sin(k * 2.3 + 1));
      const bw = tw * (3.2 + Math.sin(t * 0.4 + k) * 0.6);
      const skew = w * 0.16 + tilt * w * 0.12 + Math.sin(t * 0.31 + k * 0.9) * w * 0.03;
      poly(g, [[base - tw / 2, 0], [base + tw / 2, 0], [base + skew + bw / 2, len], [base + skew - bw / 2, len]]);
      g.globalAlpha = Math.max(0, 0.055 + 0.04 * Math.sin(t * 0.55 + k * 2.1));
      g.fillStyle = brush;
      g.fill();
    }
  }

  /** Lignes lumineuses entrecroisées qui ondulent : caustiques. */
  function drawCaustics(g, top, bottom, rows, alpha, amp) {
    const { w, t } = s;
    g.strokeStyle = "#fff";
    g.lineWidth = 1.4;
    g.lineCap = "round";
    for (let set = 0; set < 2; set++) {
      const k1 = set === 0 ? 0.011 : 0.017;
      const k2 = set === 0 ? 0.023 : 0.007;
      const sgn = set === 0 ? 1 : -1;
      for (let r = 0; r < rows; r++) {
        const y0 = top + ((bottom - top) * (r + 0.5)) / rows;
        g.beginPath();
        for (let i = 0; i <= 28; i++) {
          const x = (w * i) / 28;
          const y = y0 + Math.sin(x * k1 + t * 1.1 * sgn + r * 1.3) * amp + Math.sin(x * k2 - t * 0.7 + r * 2 + set) * amp * 0.6;
          i ? g.lineTo(x, y) : g.moveTo(x, y);
        }
        g.globalAlpha = alpha * (0.6 + 0.4 * Math.sin(t * 0.9 + r + set * 2));
        g.stroke();
      }
    }
  }

  function drawCoral(g, c) {
    const baseX = CORAL_X[c] * s.w;
    const baseY = sandTop(baseX) + 3;
    const sway = Math.sin(s.t * 0.8 + c * 1.9) * 4;
    for (const [x1, y1, x2, y2, wd, depth] of CORALS[c]) {
      const s1 = (sway * -y1) / 80;
      const s2 = (sway * -y2) / 80;
      line(g, baseX + x1 + s1, baseY + y1, baseX + x2 + s2, baseY + y2, mix(CORAL_COLOR[c], "#FFD0C0", depth / 6), wd, 0.92);
      if (depth >= 4) disc(g, baseX + x2 + s2, baseY + y2, 2.2, "#FFE3D6", 0.85);
    }
  }

  function drawWeed(g, i) {
    const baseX = WEED_X[i] * s.w;
    const baseY = sandTop(baseX) + 4;
    const height = WEED_H[i] * s.h;
    let push = 0;
    if (s.fingerAmt > 0.01) {
      const dx = baseX - s.finger.x;
      const dy = baseY - height * 0.5 - s.finger.y;
      const dist = Math.hypot(dx, dy);
      if (dist < 150) push = (dx >= 0 ? 1 : -1) * (1 - dist / 150) * 46 * s.fingerAmt;
    }
    let px = baseX;
    let py = baseY;
    for (let k = 1; k <= 12; k++) {
      const f = k / 12;
      const x = baseX + Math.sin(s.t * 1.1 + i * 0.9 - f * 2.4) * f * 22 + (push + s.tilt * 18) * f * f;
      const y = baseY - height * f;
      line(g, px, py, x, y, mix("#1F6B45", "#6BDB8F", f), lerp(7, 1.8, f), 0.9);
      [px, py] = [x, y];
    }
  }

  function fishBody(g, l) {
    g.beginPath();
    g.moveTo(0.5 * l, 0);
    g.bezierCurveTo(0.42 * l, -0.26 * l, 0.05 * l, -0.3 * l, -0.2 * l, -0.17 * l);
    g.bezierCurveTo(-0.27 * l, -0.13 * l, -0.31 * l, -0.06 * l, -0.32 * l, 0);
    g.bezierCurveTo(-0.31 * l, 0.06 * l, -0.27 * l, 0.11 * l, -0.2 * l, 0.15 * l);
    g.bezierCurveTo(0.05 * l, 0.28 * l, 0.42 * l, 0.24 * l, 0.5 * l, 0);
    g.closePath();
  }

  function drawFish(g, f) {
    const l = f.len;
    const sp = f.sp;
    const sx = Math.abs(f.turn) < 0.12 ? (f.turn >= 0 ? 0.12 : -0.12) : f.turn;
    const chomp = 1 + f.chomp * 0.12;
    const swing = Math.sin(f.tail) * (0.38 + f.panic * 0.2);
    g.save();
    g.translate(f.x, f.y);
    g.scale(sx * chomp, chomp);
    g.rotate((f.ang * PI) / 180);
    // Queue qui bat
    const bxT = -0.29 * l;
    const cs = Math.cos(swing);
    const sn = Math.sin(swing);
    const T = (x, y) => [bxT + x * cs - y * sn, x * sn + y * cs];
    poly(g, [[bxT, 0], T(-0.28 * l, -0.22 * l), T(-0.18 * l, 0), T(-0.28 * l, 0.22 * l)]);
    g.fillStyle = sp.fin;
    g.globalAlpha = 0.92;
    g.fill();
    // Nageoires dorsale et ventrale
    g.beginPath();
    g.moveTo(0.18 * l, -0.2 * l);
    g.bezierCurveTo(0.08 * l, -0.36 * l, -0.12 * l, -0.4 * l, -0.24 * l, -0.3 * l);
    g.lineTo(-0.2 * l, -0.12 * l);
    g.closePath();
    g.globalAlpha = 0.85;
    g.fill();
    g.beginPath();
    g.moveTo(0.02 * l, 0.18 * l);
    g.bezierCurveTo(-0.04 * l, 0.3 * l, -0.14 * l, 0.33 * l, -0.21 * l, 0.27 * l);
    g.lineTo(-0.18 * l, 0.12 * l);
    g.closePath();
    g.globalAlpha = 0.8;
    g.fill();
    // Corps
    fishBody(g, l);
    g.globalAlpha = 1;
    g.fillStyle = sp.bicolor
      ? grad(g, -0.32 * l, 0, 0.5 * l, 0, [[0, sp.bicolor], [0.42, sp.bicolor], [0.52, sp.body], [1, sp.body]])
      : grad(g, 0, -0.28 * l, 0, 0.26 * l, [[0, sp.top], [0.45, sp.body], [1, sp.belly]]);
    g.fill();
    if (sp.stripes) {
      g.save();
      g.clip();
      const band = (x, wd, c, a) => {
        g.globalAlpha = a;
        g.fillStyle = c;
        g.fillRect(x * l, -0.4 * l, wd * l, 0.8 * l);
      };
      band(0.155, 0.13, "#2A1205", 0.55);
      band(0.17, 0.1, "#fff", 0.95);
      band(-0.125, 0.11, "#2A1205", 0.55);
      band(-0.11, 0.08, "#fff", 0.95);
      g.restore();
    }
    // Reflet sur le dos
    g.globalAlpha = 0.18;
    g.fillStyle = "#fff";
    g.beginPath();
    g.ellipse(0.15 * l, -0.165 * l, 0.2 * l, 0.035 * l, 0, 0, TAU);
    g.fill();
    // Nageoire pectorale qui bat
    const flap = Math.sin(f.tail * 1.3 + 1);
    poly(g, [[0.16 * l, 0.03 * l], [0.09 * l, 0.11 * l], [-0.02 * l, (0.13 + 0.05 * flap) * l]]);
    g.globalAlpha = 0.75;
    g.fillStyle = sp.fin;
    g.fill();
    // Œil
    disc(g, 0.31 * l, -0.06 * l, 0.075 * l, "#fff");
    disc(g, 0.322 * l, -0.06 * l, 0.046 * l, "#0B0B14");
    disc(g, 0.312 * l, -0.078 * l, 0.016 * l, "#fff");
    g.restore();
  }

  s.draw = (g) => {
    const { w, h } = s;
    if (w <= 0 || h <= 0 || !prepared) return;
    g.globalAlpha = 1;
    g.fillStyle = grad(g, 0, 0, 0, h, [[0, "#0B6A98"], [0.35, "#03406B"], [0.75, "#012A4A"], [1, "#00172A"]]);
    g.fillRect(0, 0, w, h);
    drawRays(g);
    drawCaustics(g, 0, h * 0.55, 7, 0.03, 14);
    for (const rk of prepared.rocks) {
      poly(g, rk.pts);
      g.globalAlpha = 1;
      g.fillStyle = grad(g, 0, rk.cy - rk.ry, 0, rk.cy + rk.ry * 0.4, [[0, "#4F6E7E"], [0.5, "#23384A"], [1, "#14212C"]]);
      g.fill();
    }
    g.beginPath();
    g.moveTo(0, h);
    for (const [x, y] of prepared.sand) g.lineTo(x, y);
    g.lineTo(w, h);
    g.closePath();
    g.globalAlpha = 1;
    g.fillStyle = grad(g, 0, h * 0.87, 0, h, [[0, "#B59E6E"], [0.5, "#7A6440"], [1, "#3E3220"]]);
    g.fill();
    prepared.dots.forEach(([x, y, r], i) => disc(g, x, y, r, i % 3 === 0 ? "rgba(255,241,200,0.2)" : "rgba(32,22,8,0.2)"));
    drawCaustics(g, h * 0.87, h, 5, 0.09, 6);
    poly(g, prepared.star);
    g.globalAlpha = 0.85;
    g.fillStyle = "#FF8A65";
    g.fill();
    g.globalAlpha = 0.6;
    g.strokeStyle = "#8A3A22";
    g.lineWidth = 1;
    g.stroke();
    CORALS.forEach((_, c) => drawCoral(g, c));
    WEED_X.forEach((_, i) => drawWeed(g, i));
    for (const f of s.food) {
      const fade = f.age > 13 ? (16 - f.age) / 3 : 1;
      disc(g, f.x, f.y, 2.8, "#7A4A1A", 0.9 * fade);
      disc(g, f.x, f.y, 2, "#E9B56A", fade);
    }
    for (const f of s.fish) drawFish(g, f);
    for (const b of s.bubbles) {
      const x = b.x + Math.sin(b.ph) * b.amp;
      disc(g, x, b.y, b.r, "#fff", 0.07);
      ring(g, x, b.y, b.r, "#fff", 0.9, 0.5);
      disc(g, x - b.r * 0.38, b.y - b.r * 0.38, b.r * 0.28, "#fff", 0.75);
    }
    if (s.tap.age < 0.8) {
      const p = s.tap.age / 0.8;
      ring(g, s.tap.x, s.tap.y, 8 + p * 46, "#fff", 2.5 * (1 - p) + 0.5, (1 - p) * 0.35);
    }
    g.globalAlpha = 1;
    g.fillStyle = radial(g, w / 2, h * 0.42, Math.max(w, h) * 0.75, [[0, "rgba(0,0,0,0)"], [0.5, "rgba(0,0,0,0)"], [1, "rgba(0,10,20,0.4)"]]);
    g.fillRect(0, 0, w, h);
  };
  return s;
}

// ---------------------------------------------------------------------
// En-tête : la moyenne dans une grosse bulle qui respire
// ---------------------------------------------------------------------

function headerSim(r) {
  const rr = mulberry(77);
  const small = Array.from({ length: 16 }, () => ({ x: rr(), off: rr(), spd: 0.08 + rr() * 0.12, rad: 1.5 + rr() * 4 }));
  const v = numVal(r && r.moyenne);
  const tint = Number.isNaN(v) ? AQUA : noteColor(v);
  const s = { w: 0, h: 0, t: 0, jig: 0 };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.onTap = (x, y) => {
    if (x >= 0 && y >= 0 && x <= s.w && y <= s.h) s.jig = 1;
  };
  s.step = (dt) => {
    s.jig = Math.max(0, s.jig - dt * 0.8);
    s.t = (s.t + dt) % 3600;
  };
  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    const rad = Math.min(88, h * 0.36);
    const cx = Math.min(88, w * 0.3);
    const cy = s.ay ?? h * 0.4;
    disc(g, cx, cy, rad * 1.6, radial(g, cx, cy, rad * 1.6, [[0, rgba(tint, 0.16)], [0.5, rgba(AQUA, 0.05)], [1, rgba(AQUA, 0)]]));
    // Petites bulles qui remontent
    small.forEach((b, i) => {
      const spanL = Math.max(0, cx - rad * 1.5);
      const spanR = Math.min(w, cx + rad * 2.4);
      const x0 = i < 11 ? lerp(spanL, spanR, b.x) : b.x * w;
      const prog = (b.off + t * b.spd) % 1;
      const y = h + 10 - prog * (h + 20);
      const x = x0 + Math.sin(t * 2.2 + i * 1.3) * 5;
      const fade = Math.min(1, prog * 5, (1 - prog) * 5);
      disc(g, x, y, b.rad, "#fff", 0.06 * fade);
      ring(g, x, y, b.rad, "#fff", 0.9, 0.45 * fade);
      disc(g, x - b.rad * 0.35, y - b.rad * 0.35, b.rad * 0.3, "#fff", 0.7 * fade);
    });
    // Grosse bulle déformée
    const breathe = 1 + 0.035 * Math.sin(t * 1.3);
    const jig = s.jig * s.jig;
    const path = (scale) => {
      g.beginPath();
      for (let k = 0; k <= 72; k++) {
        const th = (TAU * (k % 72)) / 72;
        const def = 1 + 0.022 * Math.sin(3 * th + 1.1 * t) + 0.015 * Math.sin(5 * th - 1.7 * t + 1) + 0.01 * Math.sin(2 * th + 0.6 * t) + jig * 0.07 * Math.sin(6 * th - 12 * t) * Math.exp(-0.5 * (1 - s.jig));
        const q = rad * breathe * def * scale;
        const x = cx + Math.cos(th) * q;
        const y = cy + Math.sin(th) * q * (1 - 0.02 * Math.sin(t * 1.3));
        k ? g.lineTo(x, y) : g.moveTo(x, y);
      }
      g.closePath();
    };
    path(1);
    g.globalAlpha = 1;
    g.fillStyle = radial(g, cx, cy, rad * 1.08, [[0, rgba(AQUA, 0)], [0.68, rgba(AQUA, 0.025)], [0.9, rgba(AQUA, 0.11)], [1, "rgba(255,255,255,0.2)"]]);
    g.fill();
    g.globalAlpha = 0.55;
    g.strokeStyle = conic(g, cx, cy, [AQUA, "#FF8FD8", "#FFE08A", AQUA, "#B4F0FF", AQUA]);
    g.lineWidth = 2.2;
    g.stroke();
    path(0.95);
    g.globalAlpha = 0.12;
    g.strokeStyle = "#fff";
    g.lineWidth = 1;
    g.stroke();
    // Reflets
    const rb = rad * breathe;
    const arc = (r0, from, sweep, width, alpha) => {
      g.globalAlpha = alpha;
      g.lineWidth = width;
      g.lineCap = "round";
      g.beginPath();
      g.arc(cx, cy, r0, (from * PI) / 180, ((from + sweep) * PI) / 180);
      g.stroke();
    };
    arc(rb * 0.8, 198, 52, rb * 0.06, 0.5);
    arc(rb * 0.86, 15, 55, rb * 0.04, 0.16);
    g.globalAlpha = 0.5;
    g.fillStyle = "#fff";
    g.beginPath();
    g.ellipse(cx - rb * 0.5, cy - rb * 0.58, rb * 0.1, rb * 0.05, (-35 * PI) / 180, 0, TAU);
    g.fill();
  };
  return s;
}

const background = simCanvas(aquaSim);

export const aquarium = {
  cardTap: cardRipple,
  mount: (container, env) => background.mount(container, env),
  headerBackdrop: (container, env, r, anchor) => simCanvas(() => Object.assign(headerSim(r), { ay: anchor && anchor.y }), { local: true }).mount(container, env),
};
