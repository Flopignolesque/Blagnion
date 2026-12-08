import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { execFileSync } from "node:child_process";

const ROOT = new URL("../../../", import.meta.url).pathname;

test("le site est sur la branche", () => {
  assert.ok(fs.existsSync(ROOT + "web/public/index.html"));
});

test("les migrations de la base sont dans web/", () => {
  assert.ok(fs.existsSync(ROOT + "web/migrations/0003_web_sessions.sql"));
  assert.ok(!fs.existsSync(ROOT + "server"));
});

test("la fusion ne touche pas l'appli Android", () => {
  const out = execFileSync("git", ["diff", "--name-only", "ccr-ff913d09-a3fhhx@{u}", "--", "app/"], { cwd: ROOT }).toString().trim();
  assert.equal(out, "");
});
