package org.ouracademy.ovejafiel.billing;

import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Changes some columns of the free plan's template for one test and puts them back after it, so a
 * limit is quick to reach. The real values are pinned by {@code PlanCatalogIntegrationTests}.
 */
final class FreePlanOverride {

  private final JdbcTemplate jdbc;
  private final Map<String, Object> saved;

  private FreePlanOverride(JdbcTemplate jdbc, Map<String, Object> saved) {
    this.jdbc = jdbc;
    this.saved = saved;
  }

  /** {@code columns} are names of columns of billing_plan_template and their test values. */
  static FreePlanOverride set(JdbcTemplate jdbc, Map<String, Object> columns) {
    var saved = new java.util.LinkedHashMap<String, Object>();
    columns.forEach(
        (column, value) -> {
          saved.put(
              column,
              jdbc.queryForObject(
                  "select " + column + " from billing_plan_template where code = 'FREE'",
                  Object.class));
          update(jdbc, column, value);
        });
    return new FreePlanOverride(jdbc, saved);
  }

  void restore() {
    saved.forEach((column, value) -> update(jdbc, column, value));
  }

  private static void update(JdbcTemplate jdbc, String column, Object value) {
    jdbc.update("update billing_plan_template set " + column + " = ? where code = 'FREE'", value);
  }
}
