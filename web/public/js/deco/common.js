// Décors communs, portage de ui/Decorations.kt (ceux qu'utilisent les 10 thèmes).
// Les Légendaires (étapes 9 à 11) les remplacent par leur propre décor interactif.
import { canvasDeco } from "./canvas.js";

const TAU = Math.PI * 2;
const rnd = (n, k) => Array.from({ length: n }, () => Array.from({ length: k }, Math.random));
const mod1 = (x) => ((x % 1) + 1) % 1;

/** Casino : tapis vert à losanges + pièces d'or qui tombent. */
const Casino = canvasDeco({
  init: () => ({ coins: rnd(16, 3).map(([x, y, s]) => [x, y, 0.5 + s]) }),
  paint(g, w, h, t, st) {
    const p = (t / 7) % 1;
    g.fillStyle = "rgba(255,201,74,0.08)";
    const step = 24;
    for (let y = 0, row = 0; y < h; y += step / 2, row++) {
      for (let x = row % 2 ? step / 2 : 0; x < w; x += step) {
        g.beginPath();
        g.arc(x, y, 1.2, 0, TAU);
        g.fill();
      }
    }
    for (const [x0, y0, s] of st.coins) {
      const cy = mod1(y0 + p * s) * (h + 40) - 20;
      const cx = x0 * w;
      const r = 4.5 * s * 2;
      const sq = Math.max(0.05, Math.abs(Math.cos((p * 6 + x0 * 10) * Math.PI)));
      g.beginPath();
      g.ellipse(cx, cy, r * sq, r, 0, 0, TAU);
      g.fillStyle = "rgba(255,201,74,0.6)";
      g.fill();
      g.lineWidth = 1;
      g.strokeStyle = "rgba(184,134,11,0.8)";
      g.stroke();
    }
  },
});

/** Noir & or : veines de marbre + reflet doré qui passe + filet d'or. */
const Marble = canvasDeco({
  init: () => ({ veins: rnd(9, 5) }),
  paint(g, w, h, t, st) {
    const p = (t / 7) % 1;
    for (const v of st.veins) {
      g.beginPath();
      g.moveTo(v[0] * w, 0);
      g.bezierCurveTo(v[1] * w, h * 0.3, v[2] * w, h * 0.6, v[3] * w, h);
      g.strokeStyle = `rgba(255,255,255,${0.04 + v[4] * 0.05})`;
      g.lineWidth = 0.5 + v[4];
      g.stroke();
    }
    const x = (p * 1.6 - 0.3) * w;
    const gr = g.createLinearGradient(x - 100, 0, x + 100, h * 0.3);
    gr.addColorStop(0, "rgba(212,175,55,0)");
    gr.addColorStop(0.25, "rgba(212,175,55,0.2)");
    gr.addColorStop(0.5, "rgba(245,230,179,0.4)");
    gr.addColorStop(0.75, "rgba(212,175,55,0.2)");
    gr.addColorStop(1, "rgba(212,175,55,0)");
    g.fillStyle = gr;
    g.fillRect(0, 0, w, h);
    g.strokeStyle = "#D4AF37";
    g.lineWidth = 0.75;
    g.strokeRect(7, 7, w - 14, h - 14);
  },
});

/** Aquarium : poissons qui nagent, bulles qui montent, sable au fond. */
const FISH = ["#FF9F5A", "#FFD166", "#7FDBFF", "#FF6B9A"];
const Aquarium = canvasDeco({
  init: () => ({ fish: rnd(7, 4).map(([a, b, c, d]) => [a, 0.1 + b * 0.8, 0.5 + c, d]), bubbles: rnd(25, 3).map(([x, y, s]) => [x, y, 0.5 + s]) }),
  paint(g, w, h, t, st) {
    const p = (t / 20) % 1;
    let gr = g.createLinearGradient(0, 0, 0, h);
    gr.addColorStop(0, "rgba(41,182,246,0.2)");
    gr.addColorStop(1, "rgba(41,182,246,0)");
    g.fillStyle = gr;
    g.fillRect(0, 0, w, h);
    g.strokeStyle = "rgba(255,255,255,0.35)";
    g.lineWidth = 0.75;
    for (const [x, y0, s] of st.bubbles) {
      const y = mod1(y0 - p * s * 2);
      g.beginPath();
      g.arc(x * w + Math.sin(p * 40 + x * 9) * 3, y * h, 1.5 + s * 2.5, 0, TAU);
      g.stroke();
    }
    st.fish.forEach((f, i) => {
      const dir = i % 2 === 0 ? 1 : -1;
      const x = mod1(f[0] + p * f[2] * dir) * (w + 60) - 30;
      const y = f[1] * h + Math.sin(p * 30 + i) * 5;
      const fw = 17 + f[3] * 15;
      g.globalAlpha = 0.8;
      g.fillStyle = FISH[i % FISH.length];
      g.beginPath();
      g.ellipse(x, y, fw / 2, fw / 4, 0, 0, TAU);
      g.fill();
      const tx = x - (dir * fw) / 2;
      g.beginPath();
      g.moveTo(tx, y);
      g.lineTo(tx - dir * fw * 0.35, y - fw * 0.22);
      g.lineTo(tx - dir * fw * 0.35, y + fw * 0.22);
      g.closePath();
      g.fill();
      g.globalAlpha = 1;
      g.fillStyle = "#000";
      g.beginPath();
      g.arc(x + dir * fw * 0.28, y - 1, 1.2, 0, TAU);
      g.fill();
    });
    gr = g.createLinearGradient(0, h * 0.85, 0, h);
    gr.addColorStop(0, "rgba(194,168,120,0)");
    gr.addColorStop(1, "rgba(194,168,120,0.33)");
    g.fillStyle = gr;
    g.fillRect(0, h * 0.85, w, h * 0.15);
  },
});

/** Cosmos : trois couches d'étoiles, planète à anneau, petite lune en orbite. */
const Cosmos = canvasDeco({
  init: () => ({ layers: [1, 2, 3].map((d) => [rnd(60, 3), d]) }),
  paint(g, w, h, t, st) {
    const p = (t / 60) % 1;
    for (const [stars, d] of st.layers) {
      for (const [x, y, s] of stars) {
        g.fillStyle = `rgba(255,255,255,${0.2 + 0.25 * d * s})`;
        g.beginPath();
        g.arc(mod1(x + p * 0.05 * d) * w, y * h, 0.25 + d * 0.3 * s + 0.2, 0, TAU);
        g.fill();
      }
    }
    const px = w * 0.82;
    const py = h * 0.18;
    const gr = g.createRadialGradient(px, py, 0, px, py, 35);
    gr.addColorStop(0, "#FFB86B");
    gr.addColorStop(1, "#8A4B1F");
    g.fillStyle = gr;
    g.beginPath();
    g.arc(px, py, 30, 0, TAU);
    g.fill();
    g.strokeStyle = "rgba(255,227,184,0.6)";
    g.lineWidth = 2;
    g.beginPath();
    g.ellipse(px, py, 50, 7, 0, 0, TAU);
    g.stroke();
    const a = p * TAU * 4;
    g.fillStyle = "#9DB4FF";
    g.beginPath();
    g.arc(w * 0.2 + Math.cos(a) * 20, h * 0.75 + Math.sin(a) * 9, 7, 0, TAU);
    g.fill();
    g.strokeStyle = "rgba(157,180,255,0.2)";
    g.lineWidth = 0.5;
    g.beginPath();
    g.arc(w * 0.2, h * 0.75, 20, 0, TAU);
    g.stroke();
  },
});

/** Arc-en-ciel : teintes qui tournent en continu sur tout l'écran. */
const Rainbow = canvasDeco({
  paint(g, w, h, t) {
    const p = (t / 8) % 1;
    const gr = g.createLinearGradient(0, 0, w, h);
    for (let k = 0; k <= 6; k++) gr.addColorStop(k / 6, `hsla(${(p * 360 + k * 60) % 360},75%,60%,0.32)`);
    g.fillStyle = gr;
    g.fillRect(0, 0, w, h);
  },
});

/** Le Néant : quelques particules qui dérivent dans le noir. */
const Void = canvasDeco({
  init: () => ({ dots: rnd(40, 3) }),
  paint(g, w, h, t, st) {
    const p = (t / 40) % 1;
    for (const [x0, y0, s] of st.dots) {
      g.fillStyle = `rgba(255,255,255,${0.05 + 0.2 * s})`;
      g.beginPath();
      g.arc(mod1(x0 + p * (0.05 + s * 0.1)) * w, mod1(y0 + Math.sin(p * TAU + s * 10) * 0.02) * h, 0.3 + s * 0.7, 0, TAU);
      g.fill();
    }
  },
});

/** Divin : rayons de lumière dorés qui tournent lentement + halo. */
const Divine = canvasDeco({
  paint(g, w, h, t) {
    const p = (t / 30) % 1;
    const cx = w / 2;
    const cy = h * 0.18;
    const r = Math.max(w, h) * 1.2;
    const gr = g.createRadialGradient(cx, cy, 0, cx, cy, r * 0.7);
    gr.addColorStop(0, "rgba(255,233,168,0.33)");
    gr.addColorStop(1, "rgba(255,233,168,0)");
    g.fillStyle = gr;
    for (let i = 0; i < 14; i++) {
      const a = (i * TAU) / 14 + p * TAU;
      g.beginPath();
      g.moveTo(cx, cy);
      g.lineTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
      g.lineTo(cx + Math.cos(a + 0.12) * r, cy + Math.sin(a + 0.12) * r);
      g.closePath();
      g.fill();
    }
    const halo = g.createRadialGradient(cx, cy, 0, cx, cy, 110);
    halo.addColorStop(0, "rgba(255,255,255,0.67)");
    halo.addColorStop(1, "rgba(255,255,255,0)");
    g.fillStyle = halo;
    g.beginPath();
    g.arc(cx, cy, 110, 0, TAU);
    g.fill();
  },
});

export const COMMON = { Casino, Marble, Aquarium, Cosmos, Rainbow, Void, Divine };
