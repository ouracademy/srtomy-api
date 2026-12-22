import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { mkdirSync, mkdtempSync, symlinkSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";

const REPO = new URL("../../../", import.meta.url).pathname;
const PRE_COMMIT = join(REPO, ".githooks/pre-commit");
const STOP_CHECK = join(REPO, ".claude/hooks/stop-check.sh");
const IMMUTABLE = join(REPO, "tools/migration-lint/immutable.sh");
const DIR = "src/main/resources/db/migration";

// A scratch repo with one applied migration; `withLint` links the real tools/migration-lint into it.
function repo({ withLint }) {
  const root = mkdtempSync(join(tmpdir(), "migration-hooks-"));
  const git = (...args) => execFileSync("git", ["-C", root, ...args], { stdio: "ignore" });
  git("init", "-q", "-b", "main");
  git("config", "user.email", "t@example.com");
  git("config", "user.name", "t");
  mkdirSync(join(root, DIR), { recursive: true });
  writeFileSync(join(root, DIR, "V1__old.sql"), "ALTER TABLE person ADD COLUMN a text;\n");
  git("add", ".");
  git("commit", "-q", "-m", "base");
  if (withLint) {
    mkdirSync(join(root, "tools"));
    symlinkSync(join(REPO, "tools/migration-lint"), join(root, "tools/migration-lint"));
  }
  return root;
}

const env = (root) => ({ ...process.env, CLAUDE_PROJECT_DIR: root, MIGRATION_LINT_ROOT: root, MIGRATION_LINT_BASE: "main" });
const preCommit = (root) => spawnSync("bash", [PRE_COMMIT], { cwd: root, env: env(root), encoding: "utf8" });
const stopCheck = (root) => spawnSync("bash", [STOP_CHECK], { cwd: root, env: env(root), input: "{}", encoding: "utf8" });

const BAD = "UPDATE person SET name = 'x';\n";

for (const [name, hook] of [["pre-commit", preCommit], ["end-of-turn hook", stopCheck]]) {
  test(`${name}: a bad new migration is blocked`, () => {
    const root = repo({ withLint: true });
    writeFileSync(join(root, DIR, "V20261221000000__bad.sql"), BAD);
    execFileSync("git", ["-C", root, "add", "."]);
    const result = hook(root);
    assert.notEqual(result.status, 0);
    assert.match(result.stdout + result.stderr, /require-where-in-update/);
  });

  test(`${name}: a clean new migration passes`, () => {
    const root = repo({ withLint: true });
    writeFileSync(join(root, DIR, "V20261221000000__ok.sql"), "ALTER TABLE person ADD COLUMN b text;\n");
    execFileSync("git", ["-C", root, "add", "."]);
    assert.equal(hook(root).status, 0);
  });

  test(`${name}: without tools/migration-lint it does nothing`, () => {
    const root = repo({ withLint: false });
    writeFileSync(join(root, DIR, "V20261221000000__bad.sql"), BAD);
    execFileSync("git", ["-C", root, "add", "."]);
    assert.equal(hook(root).status, 0);
  });
}

test("end-of-turn hook: a bad migration exits 2, which keeps the agent working", () => {
  const root = repo({ withLint: true });
  writeFileSync(join(root, DIR, "V20261221000000__bad.sql"), BAD);
  assert.equal(stopCheck(root).status, 2);
});

const immutable = (root) => spawnSync("bash", [IMMUTABLE], { cwd: root, env: env(root), encoding: "utf8" });
const git = (root, ...args) => execFileSync("git", ["-C", root, ...args], { stdio: "ignore" });
const OLD = `${DIR}/V1__old.sql`;

for (const [what, change] of [
  ["modified", (root) => writeFileSync(join(root, OLD), "ALTER TABLE person ADD COLUMN z text;\n")],
  ["deleted", (root) => git(root, "rm", "-q", OLD)],
  ["renamed", (root) => git(root, "mv", OLD, `${DIR}/V9__renamed.sql`)],
]) {
  for (const [where, hook] of [["pre-commit", preCommit], ["the check", immutable]]) {
    test(`${where}: a migration of the base that is ${what} is blocked, with or without the lint`, () => {
      const root = repo({ withLint: false });
      mkdirSync(join(root, "tools/migration-lint"), { recursive: true });
      symlinkSync(IMMUTABLE, join(root, "tools/migration-lint/immutable.sh"));
      change(root);
      git(root, "add", "-A");
      const result = hook(root);
      assert.notEqual(result.status, 0);
      assert.match(result.stderr, /V1__old\.sql/);
    });
  }
}

test("the check: a migration added on the branch may still be edited", () => {
  const root = repo({ withLint: false });
  git(root, "checkout", "-q", "-b", "feature");
  writeFileSync(join(root, DIR, "V20261221000000__new.sql"), "ALTER TABLE person ADD COLUMN b text;\n");
  git(root, "add", ".");
  git(root, "commit", "-q", "-m", "add");
  writeFileSync(join(root, DIR, "V20261221000000__new.sql"), "ALTER TABLE person ADD COLUMN c text;\n");
  git(root, "add", ".");
  assert.equal(immutable(root).status, 0);
});

const VERSIONS = join(REPO, "tools/migration-lint/versions.sh");
const versions = (root) => spawnSync("bash", [VERSIONS], { cwd: root, env: env(root), encoding: "utf8" });

function branchAdding(...names) {
  const root = repo({ withLint: false });
  git(root, "checkout", "-q", "-b", "feature");
  for (const name of names) writeFileSync(join(root, DIR, name), "ALTER TABLE person ADD COLUMN b text;\n");
  git(root, "add", ".");
  git(root, "commit", "-q", "-m", "add");
  return root;
}

test("versions: a new migration named by timestamp passes", () => {
  assert.equal(versions(branchAdding("V20261221103000__ok.sql")).status, 0);
});

test("versions: a new migration named with the next sequential number is refused", () => {
  const result = versions(branchAdding("V1.33.0__sequential.sql"));
  assert.notEqual(result.status, 0);
  assert.match(result.stderr, /V1\.33\.0__sequential\.sql/);
});

test("versions: two migrations with the same version are refused, whatever their names", () => {
  const result = versions(branchAdding("V20261221103000__a.sql", "V20261221103000__b.sql"));
  assert.notEqual(result.status, 0);
  assert.match(result.stderr, /same version/);
});

test("versions: on main itself the old sequential names are left alone", () => {
  assert.equal(versions(repo({ withLint: false })).status, 0);
});
