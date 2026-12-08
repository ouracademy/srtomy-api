import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { mkdirSync, mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";

const RUN = new URL("../run.sh", import.meta.url).pathname;
const DIR = "src/main/resources/db/migration";

function repo() {
  const root = mkdtempSync(join(tmpdir(), "migration-lint-"));
  const git = (...args) => execFileSync("git", ["-C", root, ...args], { stdio: "ignore" });
  git("init", "-q", "-b", "main");
  git("config", "user.email", "t@example.com");
  git("config", "user.name", "t");
  mkdirSync(join(root, DIR), { recursive: true });
  writeFileSync(join(root, DIR, "V1__old.sql"), "DELETE FROM person;\n"); // already applied: must never be linted
  git("add", ".");
  git("commit", "-q", "-m", "base");
  return { root, git };
}

const run = (root) => spawnSync("bash", [RUN], { env: { ...process.env, MIGRATION_LINT_ROOT: root, MIGRATION_LINT_BASE: "main" }, encoding: "utf8" });

test("existing migrations are not linted, even when they are bad", () => {
  const { root } = repo();
  const result = run(root);
  assert.equal(result.status, 0);
  assert.match(result.stdout, /no new migrations/);
});

test("a new bad migration fails, whether untracked or committed", () => {
  const { root, git } = repo();
  writeFileSync(join(root, DIR, "V2__bad.sql"), "UPDATE person SET name = 'x';\n");
  assert.equal(run(root).status, 1);
  git("checkout", "-q", "-b", "change");
  git("add", ".");
  git("commit", "-q", "-m", "bad");
  assert.equal(run(root).status, 1);
});

test("a new clean migration passes", () => {
  const { root } = repo();
  writeFileSync(join(root, DIR, "V2__ok.sql"), "ALTER TABLE person ADD COLUMN nickname text;\n");
  assert.equal(run(root).status, 0);
});

test("an inline disable does not let a new bad migration through", () => {
  const { root } = repo();
  writeFileSync(join(root, DIR, "V2__sneaky.sql"), "-- eslint-disable-next-line postgresql/require-where-in-delete\nDELETE FROM person;\n");
  assert.equal(run(root).status, 1);
});
