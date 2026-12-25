import { canvasDeco } from "./canvas.js";

const TAU = Math.PI * 2;
const rnd = (n, k) => Array.from({ length: n }, () => Array.from({ length: k }, Math.random));
const mod1 = (x) => ((x % 1) + 1) % 1;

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

export const COMMON = { Casino };
