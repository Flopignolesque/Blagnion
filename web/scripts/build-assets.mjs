import { createHash } from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const WEB = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const PUB = path.join(WEB, "public");
const TYPES = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".webmanifest": "application/manifest+json",
  ".png": "image/png",
  ".woff2": "font/woff2",
  ".txt": "text/plain; charset=utf-8",
};

function walk(dir) {
  return fs.readdirSync(dir, { withFileTypes: true }).flatMap((e) => {
    const f = path.join(dir, e.name);
    return e.isDirectory() ? walk(f) : [f];
  });
}

const files = walk(PUB).sort();
const all = createHash("sha256").update(fs.readFileSync(path.join(WEB, "src/worker.js")));
for (const f of files) all.update(path.relative(PUB, f)).update(fs.readFileSync(f));
const version = "sp-" + all.digest("hex").slice(0, 16);

const out = {};
for (const f of files) {
  const ext = path.extname(f);
  if (!TYPES[ext]) throw new Error("Type de fichier non prévu : " + f);
  const raw = fs.readFileSync(f);
  const buf = path.relative(PUB, f) === "sw.js" ? Buffer.from(raw.toString("utf8").replace('"sp-dev"', JSON.stringify(version))) : raw;
  const key = "/" + path.relative(PUB, f).split(path.sep).join("/");
  out[key] = { type: TYPES[ext], etag: '"' + createHash("sha256").update(buf).digest("base64url").slice(0, 22) + '"', b64: buf.toString("base64") };
}
fs.writeFileSync(
  path.join(WEB, "src/assets.gen.js"),
  "export default " + JSON.stringify(out) + ";\n",
);
console.log(`${Object.keys(out).length} fichiers embarqués`);
