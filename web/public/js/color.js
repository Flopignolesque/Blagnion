export function luminance(hex) {
  const lin = (i) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  };
  return 0.2126 * lin(1) + 0.7152 * lin(3) + 0.0722 * lin(5);
}

export function contrast(a, b) {
  const [x, y] = [luminance(a), luminance(b)];
  return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
}

const HEX = /^#[0-9a-f]{6}/i;
const full = (c) => (/^#[0-9a-f]{3}$/i.test(c || "") ? "#" + [...c.slice(1)].map((x) => x + x).join("") : (String(c || "").match(HEX) || [null])[0]);
const mix = (a, b, p) => "#" + [1, 3, 5].map((i) => Math.round(parseInt(a.slice(i, i + 2), 16) * (1 - p) + parseInt(b.slice(i, i + 2), 16) * p).toString(16).padStart(2, "0")).join("");

export function readable(color, bg, min = 4.5) {
  const c = full(color);
  const on = full(bg);
  if (!c || !on) return color;
  const to = luminance(on) < 0.18 ? "#ffffff" : "#000000";
  for (let p = 0; p < 1; p += 0.05) {
    const x = mix(c, to, p);
    if (contrast(x, on) >= min) return x;
  }
  return to;
}
