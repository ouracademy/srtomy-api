// The lint of NEW migrations (ouracademy/srtomy-studio#170). Only these rules, all errors: what
// they catch is what an agent must not merge on its own. Inline `eslint-disable` comments are
// ignored (noInlineConfig, and run.sh passes --no-inline-config too), so a migration cannot silence
// a rule. Existing migrations are never linted: run.sh only passes the files a change adds.
import postgresql from "eslint-plugin-postgresql";

const RULES = [
  "require-where-in-delete",
  "require-where-in-update",
  "no-drop-column",
  "no-truncate-cascade",
  "no-alter-column-type",
  "no-rename-column",
  "no-rename-table",
  "no-on-delete-cascade",
];

export default [
  {
    files: ["**/*.sql"],
    plugins: { postgresql },
    languageOptions: postgresql.configs.recommended.languageOptions,
    linterOptions: { noInlineConfig: true, reportUnusedDisableDirectives: "off" },
    rules: Object.fromEntries(RULES.map((rule) => [`postgresql/${rule}`, "error"])),
  },
];
