// Décor dessiné sur un <canvas> : boucle requestAnimationFrame, arrêt si onglet caché, image fixe si mouvement réduit.

/**
 * Décor dessiné sur un canvas. painter = { init?(w, h) -> état, paint(g, w, h, t, état, env) }, t en secondes.
 * Renvoie { mount(container, env) -> unmount }.
 */
export function canvasDeco(painter) {
  return {
    mount(container, env = globalThis) {
      const doc = env.document;
      const canvas = doc.createElement("canvas");
      canvas.className = "deco-canvas";
      canvas.setAttribute("aria-hidden", "true");
      const g = canvas.getContext("2d");
      const reduced = !!(env.matchMedia && env.matchMedia("(prefers-reduced-motion: reduce)").matches);
      let w = 0;
      let h = 0;
      let st = null;
      let id = 0;
      let running = false;
      let t0 = null;
      let last = 0;

      const size = () => {
        w = container.clientWidth || env.innerWidth || 375;
        h = container.clientHeight || env.innerHeight || 800;
        const dpr = Math.min(2, env.devicePixelRatio || 1);
        canvas.width = Math.round(w * dpr);
        canvas.height = Math.round(h * dpr);
        if (g.setTransform) g.setTransform(dpr, 0, 0, dpr, 0, 0);
        st = painter.init ? painter.init(w, h, st) : null; // état précédent : une simulation garde ses poissons
      };
      const draw = (t) => {
        g.clearRect(0, 0, w, h);
        painter.paint(g, w, h, t, st, env);
      };
      const frame = (ts) => {
        id = 0;
        if (!running) return;
        if (container.isConnected === false) return unmount(); // en-tête remplacé par un nouvel affichage
        if (t0 == null) t0 = ts - last * 1000;
        last = (ts - t0) / 1000;
        draw(last);
        id = env.requestAnimationFrame(frame);
      };
      const start = () => {
        if (reduced || running || doc.visibilityState === "hidden") return;
        running = true;
        t0 = null;
        id = env.requestAnimationFrame(frame);
      };
      const stop = () => {
        running = false;
        if (id) env.cancelAnimationFrame(id);
        id = 0;
      };
      const onVis = () => (doc.visibilityState === "hidden" ? stop() : start());
      const onResize = () => {
        size();
        draw(last);
      };

      size();
      container.appendChild(canvas);
      draw(0);
      doc.addEventListener("visibilitychange", onVis);
      env.addEventListener("resize", onResize);
      start();
      let gone = false;
      function unmount() {
        if (gone) return;
        gone = true;
        stop();
        doc.removeEventListener("visibilitychange", onVis);
        env.removeEventListener("resize", onResize);
        if (canvas.parentNode !== null) container.removeChild(canvas);
      }
      return unmount;
    },
  };
}
