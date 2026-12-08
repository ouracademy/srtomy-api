import assert from "node:assert/strict";
import { test } from "node:test";
import { ESLint } from "eslint";

const eslint = new ESLint({ overrideConfigFile: new URL("../eslint.config.js", import.meta.url).pathname, cwd: new URL("..", import.meta.url).pathname });

async function rulesFor(sql) {
  const [result] = await eslint.lintText(sql, { filePath: "V9.9.9__test.sql" });
  return result.messages.map((message) => message.ruleId);
}

// One bad and one good migration per rule: the bad one must raise exactly that rule.
const CASES = {
  "postgresql/require-where-in-delete": ["DELETE FROM person;", "DELETE FROM person WHERE id = 1;"],
  "postgresql/require-where-in-update": ["UPDATE person SET name = 'x';", "UPDATE person SET name = 'x' WHERE id = 1;"],
  "postgresql/no-drop-column": ["ALTER TABLE person DROP COLUMN name;", "ALTER TABLE person ADD COLUMN nickname text;"],
  "postgresql/no-truncate-cascade": ["TRUNCATE person CASCADE;", "CREATE TABLE audit (id int PRIMARY KEY);"],
  "postgresql/no-alter-column-type": ["ALTER TABLE person ALTER COLUMN age TYPE bigint;", "ALTER TABLE person ALTER COLUMN age SET DEFAULT 0;"],
  "postgresql/no-rename-column": ["ALTER TABLE person RENAME COLUMN name TO full_name;", "ALTER TABLE person ADD COLUMN full_name text;"],
  "postgresql/no-rename-table": ["ALTER TABLE person RENAME TO human;", "CREATE TABLE human (id int PRIMARY KEY);"],
  "postgresql/no-on-delete-cascade": [
    "CREATE TABLE b (a_id int REFERENCES a (id) ON DELETE CASCADE);",
    "CREATE TABLE b (a_id int REFERENCES a (id) ON DELETE RESTRICT);",
  ],
};

for (const [rule, [bad, good]] of Object.entries(CASES)) {
  test(`${rule} fails a bad migration`, async () => {
    assert.ok((await rulesFor(bad)).includes(rule), `${rule} did not report: ${bad}`);
  });
  test(`${rule} passes a good migration`, async () => {
    assert.deepEqual(await rulesFor(good), []);
  });
}

test("an inline disable comment does not silence a rule", async () => {
  const sql = "-- eslint-disable-next-line postgresql/require-where-in-delete\nDELETE FROM person;";
  assert.ok((await rulesFor(sql)).includes("postgresql/require-where-in-delete"));
  const block = "/* eslint-disable */\nDELETE FROM person;";
  assert.ok((await rulesFor(block)).includes("postgresql/require-where-in-delete"));
});

test("a plain new table and an added column pass", async () => {
  assert.deepEqual(await rulesFor("CREATE TABLE x (id int PRIMARY KEY, name text);\nALTER TABLE x ADD COLUMN y int;"), []);
});
