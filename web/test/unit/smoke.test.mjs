import { test } from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";

const ROOT = new URL("../../../", import.meta.url).pathname;

test("le site est sur la branche", () => {
  assert.ok(fs.existsSync(ROOT + "web/public/index.html"));
});

test("les migrations de la base sont dans web/", () => {
  assert.ok(fs.existsSync(ROOT + "web/migrations/0003_web_sessions.sql"));
  assert.ok(!fs.existsSync(ROOT + "server"));
});

