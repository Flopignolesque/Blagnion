export function ipBucket(ip) {
  const s = String(ip || "").trim().toLowerCase();
  if (!s.includes(":") || s.endsWith("::/56")) return s;
  const mapped = s.match(/^::ffff:(\d{1,3}(?:\.\d{1,3}){3})$/);
  if (mapped) return mapped[1];
  const parts = s.split("::");
  if (parts.length > 2) return s;
  const head = parts[0] ? parts[0].split(":") : [];
  const tail = parts.length === 2 && parts[1] ? parts[1].split(":") : [];
  const fill = parts.length === 2 ? new Array(Math.max(0, 8 - head.length - tail.length)).fill("0") : [];
  const g = [...head, ...fill, ...tail].slice(0, 4).map((x) => parseInt(x, 16) || 0);
  while (g.length < 4) g.push(0);
  g[3] &= 0xff00;
  return g.map((x) => x.toString(16)).join(":") + "::/56";
}
