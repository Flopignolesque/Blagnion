// Thème Légendaire « Noir & or » (ui/LegendNoirOr.kt) : marbre noir veiné, éventails Art déco, poussière d'or
// qui tourbillonne autour du doigt, éclat d'or au tap ; en-tête : soleil Art déco et cadre à coins en escalier.
import { simCanvas, mulberry, TAU, clamp, rgba, grad, radial, numVal, line, disc, ring } from "./legend.js";

const PI = Math.PI;
const GOLD = "#D4AF37";
const LIGHT = "#F5E6B3";
const DARK = "#8A6A1E";
const CREAM = "#FFF8DC";
const GOLDEN = "#B8860B";
const N_DUST = 110;
const N_SPARKS = 14;
const N_TRAIL = 28;

/** Veine : marche aléatoire (courbes douces), avec quelques branches. Renvoie une liste de tracés [[x, y], …]. */
function walk(rnd, x0, y0, base, steps, branch, out) {
  let x = x0;
  let y = y0;
  let a = base;
  const pts = [[x, y]];
  const forks = [];
  for (let i = 0; i < steps; i++) {
    a += (rnd() - 0.5) * 0.7 + (base - a) * 0.12;
    const len = 14 + rnd() * 16;
    x += Math.cos(a) * len;
    y += Math.sin(a) * len;
    pts.push([x, y]);
    if (branch && forks.length < 4 && rnd() < 0.08) forks.push([x, y, a + (rnd() < 0.5 ? 0.6 : -0.6)]);
  }
  out.push(pts);
  for (const [bx, by, ba] of forks) walk(rnd, bx, by, ba, 8 + Math.floor(rnd() * 10), false, out);
  return out;
}
function vein(rnd, w, i, steps) {
  const base = (i % 2 === 0 ? 1.05 : PI - 1.05) + (rnd() - 0.5) * 0.3;
  return walk(rnd, (rnd() * 1.3 - 0.15) * w, -10, base, steps, true, []);
}
function strokeVein(g, v) {
  g.beginPath();
  for (const pts of v) {
    g.moveTo(pts[0][0], pts[0][1]);
    for (let i = 1; i < pts.length; i++) {
      const [px, py] = pts[i - 1];
      const [x, y] = pts[i];
      g.quadraticCurveTo(px, py, (px + x) / 2, (py + y) / 2);
    }
    const [lx, ly] = pts[pts.length - 1];
    g.lineTo(lx, ly);
  }
  g.stroke();
}
const stroke = (g, color, width, alpha) => {
  g.globalAlpha = alpha;
  g.strokeStyle = color;
  g.lineWidth = width;
  g.lineCap = "round";
};

/** Marbre noir : fond, nuages, éventails Art déco, veines grises, vignette, double filet d'or. */
function paintMarble(g, w, h) {
  const rnd = mulberry(1925);
  g.globalAlpha = 1;
  g.fillStyle = grad(g, 0, 0, 0, h, [[0, "#0E0E0F"], [0.5, "#121213"], [1, "#09090A"]]);
  g.fillRect(0, 0, w, h);
  for (let i = 0; i < 9; i++) {
    const cx = rnd() * w;
    const cy = rnd() * h;
    const rr = (0.25 + rnd() * 0.45) * w;
    const light = i % 3 !== 0;
    const col = light ? "#2A2A2C" : "#000000";
    const al = light ? 0.22 + rnd() * 0.18 : 0.4;
    disc(g, cx, cy, rr, radial(g, cx, cy, rr, [[0, rgba(col, al)], [1, rgba(col, 0)]]));
  }
  const cell = 68;
  const rad = cell * 0.46;
  for (let fy = cell * 0.5, row = 0; fy < h + cell; fy += cell * 0.5, row++) {
    const vf = clamp(Math.abs((fy / h) * 2 - 1), 0, 1);
    const al = 0.025 + 0.045 * vf * vf;
    for (let fx = -cell + (row % 2 ? cell * 0.5 : 0); fx < w + cell; fx += cell) {
      stroke(g, GOLD, 0.9, al);
      for (let k = 0; k < 3; k++) {
        g.beginPath();
        g.arc(fx, fy, rad * (1 - k * 0.28), PI, TAU);
        g.stroke();
      }
      for (let k = 0; k < 5; k++) {
        const ang = PI + (PI * (k + 1)) / 6;
        line(g, fx + Math.cos(ang) * rad * 0.44, fy + Math.sin(ang) * rad * 0.44, fx + Math.cos(ang) * rad * 0.72, fy + Math.sin(ang) * rad * 0.72, GOLD, 0.8, al * 0.8);
      }
    }
  }
  for (let i = 0; i < 8; i++) {
    const v = vein(rnd, w, i, 75);
    stroke(g, "#BDBDBD", 8, 0.03);
    strokeVein(g, v);
    stroke(g, "#BDBDBD", 2.6, 0.06);
    strokeVein(g, v);
    stroke(g, "#DADADA", 1.1, 0.15);
    strokeVein(g, v);
  }
  g.globalAlpha = 1;
  g.fillStyle = radial(g, w * 0.5, h * 0.45, Math.max(w, h) * 0.75, [[0, "rgba(0,0,0,0)"], [0.55, "rgba(0,0,0,0)"], [1, "rgba(0,0,0,0.6)"]]);
  g.fillRect(0, 0, w, h);
  stroke(g, GOLD, 1, 0.16);
  g.strokeRect(10, 10, w - 20, h - 20);
  stroke(g, GOLD, 0.7, 0.09);
  g.strokeRect(14, 14, w - 28, h - 28);
}

function noirSim() {
  const rnd = mulberry(1925);
  const s = { w: 0, h: 0, t: 0, dust: [], bursts: [], trail: [], lastT: null, finger: { x: 0, y: 0, down: false }, tilt: { x: 0, y: 0 }, marble: null, veins: [] };
  s.resize = (w, h) => {
    Object.assign(s, { w, h, marble: null });
    const vr = mulberry(77);
    s.veins = [0, 1, 2].map((i) => vein(vr, w, i + 1, 70));
    if (!s.dust.length && w > 0) {
      for (let i = 0; i < N_DUST; i++) {
        const dep = 0.2 + rnd() * 0.8;
        s.dust.push({ x: rnd() * w, y: rnd() * h, dep, sz: 0.7 + dep * 1.5, sp: 1.2 + rnd() * 2.6, ph: rnd(), vx: 0, vy: -(5 + dep * 14) });
      }
    }
  };
  s.onTap = (x, y) => {
    s.bursts.push({ x, y, t: s.t, sparks: Array.from({ length: N_SPARKS }, (_, j) => ({ ang: (j * TAU) / N_SPARKS + (rnd() - 0.5) * 0.4, spd: 55 + rnd() * 95 })) });
    if (s.bursts.length > 6) s.bursts.shift();
  };
  s.step = (dt, p, tilt) => {
    s.t += dt;
    s.finger = p;
    s.tilt = tilt;
    const down = p.down && p.has;
    if (down) {
      if (!s.lastT || (p.x - s.lastT[0]) ** 2 + (p.y - s.lastT[1]) ** 2 > 36) {
        s.trail.push({ x: p.x + (rnd() - 0.5) * 10, y: p.y + (rnd() - 0.5) * 10, t: s.t });
        if (s.trail.length > N_TRAIL) s.trail.shift();
        s.lastT = [p.x, p.y];
      }
    } else s.lastT = null;
    const range = 340;
    const swirl = 1100;
    const maxSp = 1100;
    const relax = 1 - Math.exp(-dt * 0.9);
    s.dust.forEach((d, i) => {
      let pull = 0;
      if (down) {
        const dx = p.x - d.x;
        const dy = p.y - d.y;
        const dist = Math.max(1, Math.hypot(dx, dy));
        pull = clamp(1.5 - dist / range, 0, 1);
        if (pull > 0) {
          const nx = dx / dist;
          const ny = dy / dist;
          const radialF = clamp((dist - (30 + d.dep * 70)) * 30, -1800, 2600);
          const dir = i % 6 === 0 ? -0.6 : 1;
          const damp = Math.exp(-dt * (0.4 + 2.6 * pull));
          d.vx = d.vx * damp + (nx * radialF - ny * swirl * dir) * pull * dt;
          d.vy = d.vy * damp + (ny * radialF + nx * swirl * dir) * pull * dt;
        }
      }
      if (pull <= 0) {
        d.vx += (Math.sin(s.t * 0.35 + d.ph * TAU) * 10 - d.vx) * relax;
        d.vy += (-(5 + d.dep * 14) - d.vy) * relax;
      }
      const sp = Math.hypot(d.vx, d.vy);
      if (sp > maxSp) {
        d.vx *= maxSp / sp;
        d.vy *= maxSp / sp;
      }
      d.x += d.vx * dt;
      d.y += d.vy * dt;
      const m = 24;
      if (d.y < -m) [d.y, d.x] = [s.h + m, rnd() * s.w];
      else if (d.y > s.h + m * 2) d.y = -m;
      if (d.x < -m) d.x = s.w + m;
      else if (d.x > s.w + m) d.x = -m;
    });
  };

  function marble(g) {
    const { w, h } = s;
    if (s.marble === null) {
      // Marbre précalculé à mi-résolution (comme l'appli) ; sans canvas hors écran, dessiné à chaque image.
      const make = globalThis.OffscreenCanvas ? (a, b) => new globalThis.OffscreenCanvas(a, b) : globalThis.document ? (a, b) => Object.assign(globalThis.document.createElement("canvas"), { width: a, height: b }) : null;
      s.marble = false;
      if (make) {
        const bw = Math.max(1, Math.round(w * 0.5));
        const bh = Math.max(1, Math.round(h * 0.5));
        const c = make(bw, bh);
        const mg = c.getContext("2d");
        mg.scale(bw / w, bh / h);
        paintMarble(mg, w, h);
        s.marble = c;
      }
    }
    if (s.marble) {
      g.globalAlpha = 1;
      g.drawImage(s.marble, 0, 0, w, h);
    } else paintMarble(g, w, h);
  }

  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    marble(g);
    for (const v of s.veins) {
      stroke(g, GOLD, 4, 0.07);
      strokeVein(g, v);
      stroke(g, LIGHT, 1, 0.24);
      strokeVein(g, v);
    }
    // Reflet doré qui balaie l'écran en diagonale toutes les 8 s
    const k = ((t % 8) - 0.4) / 2.2;
    if (k >= 0 && k <= 1) {
      const diag = (w + h) * 0.7071;
      const bw = 170;
      const c = -bw + (diag + 2 * bw) * k;
      const at = (v) => v * 0.7071;
      g.globalAlpha = 1;
      g.fillStyle = grad(g, at(c - bw), at(c - bw), at(c + bw), at(c + bw), [[0, rgba(GOLD, 0)], [0.3, rgba(GOLD, 0.05)], [0.45, rgba(LIGHT, 0.11)], [0.5, rgba(CREAM, 0.15)], [0.55, rgba(LIGHT, 0.11)], [0.7, rgba(GOLD, 0.05)], [1, rgba(GOLD, 0)]]);
      g.fillRect(0, 0, w, h);
      g.globalAlpha = 1;
      g.strokeStyle = grad(g, at(c - bw * 0.6), at(c - bw * 0.6), at(c + bw * 0.6), at(c + bw * 0.6), [[0, rgba(GOLD, 0)], [0.4, rgba(GOLD, 0.5)], [0.5, rgba(CREAM, 0.9)], [0.6, rgba(GOLD, 0.5)], [1, rgba(GOLD, 0)]]);
      g.lineWidth = 1.8;
      for (const v of s.veins) strokeVein(g, v);
    }
    const f = s.finger;
    if (f.down && f.has) disc(g, f.x, f.y, 80, radial(g, f.x, f.y, 80, [[0, rgba(LIGHT, 0.16)], [0.5, rgba(GOLD, 0.06)], [1, rgba(GOLD, 0)]]));
    // Poussière d'or
    const tx = s.tilt.x * 14;
    const ty = s.tilt.y * 14;
    s.dust.forEach((d, i) => {
      const tw = 0.5 + 0.5 * Math.sin(t * d.sp + d.ph * TAU);
      const px = d.x + tx * d.dep;
      const py = d.y + ty * d.dep;
      const col = i % 3 === 0 ? GOLD : LIGHT;
      const a = (0.25 + 0.6 * tw) * (0.45 + 0.55 * d.dep);
      if (d.vx * d.vx + d.vy * d.vy > 8100) line(g, px - d.vx * 0.05, py - d.vy * 0.05, px, py, col, d.sz * 1.2, a * 0.5);
      if (d.dep > 0.65) disc(g, px, py, d.sz * 3.2, col, a * 0.12);
      disc(g, px, py, d.sz, col, a);
      if (tw > 0.94 && d.dep > 0.5) {
        const l = d.sz * 5 * ((tw - 0.94) / 0.06);
        line(g, px - l, py, px + l, py, CREAM, 0.7, a);
        line(g, px, py - l, px, py + l, CREAM, 0.7, a);
      }
    });
    // Traînée scintillante du doigt
    s.trail.forEach((p, j) => {
      const age = t - p.t;
      if (age < 0 || age > 0.7) return;
      const a = 1 - age / 0.7;
      const rr = (1.5 + 2.5 * a) * (0.6 + 0.4 * Math.sin(t * 30 + j * 1.7));
      const cy = p.y + age * 18;
      disc(g, p.x, cy, rr * 0.6, CREAM, a * 0.85);
      const l = rr * 2.2;
      line(g, p.x - l, cy, p.x + l, cy, LIGHT, 0.7, a * 0.6);
      line(g, p.x, cy - l, p.x, cy + l, LIGHT, 0.7, a * 0.6);
    });
    // Éclats d'or : flash, anneaux, étoile, étincelles
    for (const b of s.bursts) {
      const q = t - b.t;
      if (q < 0 || q > 1) continue;
      const inv = 1 - q;
      const e = 1 - inv ** 3;
      if (q < 0.35) disc(g, b.x, b.y, 42, radial(g, b.x, b.y, 42, [[0, rgba(CREAM, 0.6 * (1 - q / 0.35))], [1, rgba(CREAM, 0)]]));
      ring(g, b.x, b.y, 8 + 80 * e, GOLD, 2.2 * inv + 0.4, inv * 0.8);
      const q2 = Math.min(1, q * 1.3);
      ring(g, b.x, b.y, 6 + 52 * (1 - (1 - q2) ** 3), LIGHT, 0.8, (1 - q2) * 0.5);
      for (let kk = 0; kk < 8; kk++) {
        const ang = (kk * PI) / 4;
        const r1 = 4 + 14 * e;
        const r2 = r1 + (kk % 2 === 0 ? 46 : 24) * inv * (0.6 + 0.4 * e);
        line(g, b.x + Math.cos(ang) * r1, b.y + Math.sin(ang) * r1, b.x + Math.cos(ang) * r2, b.y + Math.sin(ang) * r2, CREAM, 1.6 * inv + 0.3, inv);
      }
      b.sparks.forEach((sp, j) => {
        const dist = sp.spd * e;
        disc(g, b.x + Math.cos(sp.ang) * dist, b.y + Math.sin(sp.ang) * dist + 30 * q * q, 1.6 * inv + 0.5, j % 2 === 0 ? LIGHT : GOLD, inv);
      });
    }
  };
  return s;
}

// ---------------------------------------------------------------------
// En-tête : soleil Art déco derrière la moyenne + cadre à coins en escalier
// ---------------------------------------------------------------------

/** Cadre Art déco : 4 bords + coins en escalier (n marches de taille st). */
function stepFrame(g, l, t, r, b, st, n) {
  const ns = n * st;
  g.beginPath();
  for (let corner = 0; corner < 4; corner++) {
    const flipX = corner === 1 || corner === 2;
    const flipY = corner >= 2;
    const mx = (v) => (flipX ? l + r - v : v);
    const my = (v) => (flipY ? t + b - v : v);
    g.moveTo(mx(l), my(t + ns));
    for (let k = 0; k < n; k++) {
      g.lineTo(mx(l + (k + 1) * st), my(t + (n - k) * st));
      g.lineTo(mx(l + (k + 1) * st), my(t + (n - k - 1) * st));
    }
  }
  g.moveTo(l + ns, t);
  g.lineTo(r - ns, t);
  g.moveTo(l + ns, b);
  g.lineTo(r - ns, b);
  g.moveTo(l, t + ns);
  g.lineTo(l, b - ns);
  g.moveTo(r, t + ns);
  g.lineTo(r, b - ns);
  g.stroke();
}

function sun(r) {
  const m = numVal(r && r.moyenne);
  const glow = Number.isNaN(m) ? 0.75 : m >= 14 ? 1 : m >= 10 ? 0.88 : 0.72;
  const s = { w: 0, h: 0, t: 0 };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.step = (dt) => {
    s.t += dt;
  };
  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    const ph = (t / 3.8) % 2;
    const lin = ph < 1 ? ph : 2 - ph; // aller-retour
    const p = lin * lin * (3 - 2 * lin);
    const cx = 78;
    const cy = s.ay ?? Math.min(118, h * 0.5);
    const maxR = Math.max(Math.hypot(Math.max(cx, w - cx), Math.max(cy, h - cy)), 1);
    const r0 = 58;
    const st1 = clamp(52 / maxR, 0, 0.3);
    const st2 = clamp(72 / maxR, st1 + 0.01, 0.45);
    disc(g, cx, cy, 140, radial(g, cx, cy, 140, [[0, rgba(GOLD, 0.13)], [0.5, rgba(DARK, 0.05)], [1, rgba(DARK, 0)]]), glow * (0.8 + 0.2 * p));
    const rays = radial(g, cx, cy, maxR, [[0, rgba(GOLD, 0)], [st1, rgba(GOLD, 0)], [st2, rgba(GOLD, 0.42)], [0.6, rgba(GOLD, 0.16)], [1, rgba(GOLD, 0)]]);
    const rot = ((t / 140) % 1) * TAU;
    const a = glow * (0.75 + 0.25 * p);
    for (let k = 0; k < 48; k++) {
      const long = k % 2 === 0;
      const ang = (k * TAU) / 48 + rot;
      const r2 = r0 + (maxR - r0) * (long ? 1 : 0.62) * (0.9 + 0.1 * p);
      line(g, cx + Math.cos(ang) * r0, cy + Math.sin(ang) * r0, cx + Math.cos(ang) * r2, cy + Math.sin(ang) * r2, rays, long ? 1.4 : 0.8, a);
    }
    g.lineCap = "butt";
    for (let i = 0; i < 3; i++) ring(g, cx, cy, (74 + i * 24) * (1 + 0.015 * p), GOLD, 0.7, 0.16 * glow * (1 - i * 0.25));
    stroke(g, GOLD, 1, 0.55 + 0.1 * p);
    g.lineCap = "butt";
    stepFrame(g, 1, 1, w - 1, h - 1, 5, 3);
    stroke(g, GOLDEN, 0.6, 0.35);
    g.lineCap = "butt";
    stepFrame(g, 4.5, 4.5, w - 4.5, h - 4.5, 5, 3);
    g.globalAlpha = 0.75;
    g.fillStyle = GOLD;
    for (const y of [2.75, h - 2.75]) {
      g.beginPath();
      g.moveTo(w / 2, y - 4);
      g.lineTo(w / 2 + 4, y);
      g.lineTo(w / 2, y + 4);
      g.lineTo(w / 2 - 4, y);
      g.closePath();
      g.fill();
    }
  };
  return s;
}

const background = simCanvas(noirSim);

export const noiror = {
  mount: (container, env) => background.mount(container, env),
  headerBackdrop: (container, env, r, anchor) => simCanvas(() => Object.assign(sun(r), { ay: anchor && anchor.y }), { local: true }).mount(container, env),
};
