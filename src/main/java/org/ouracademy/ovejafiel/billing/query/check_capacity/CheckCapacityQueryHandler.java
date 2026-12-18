package org.ouracademy.ovejafiel.billing.query.check_capacity;

/**
 * Answers whether the church may add one more, or throws {@code PlanLimitException} (402) naming
 * the plan that allows it. Callers run it inside their own transaction, before saving.
 */
public interface CheckCapacityQueryHandler {
  CheckCapacityResult handle(CheckCapacityQuery query);
}
