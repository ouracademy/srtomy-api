package org.ouracademy.ovejafiel.billing.query.check_feature;

/**
 * Answers that the church may use a paid feature, or throws {@code PlanLimitException} (402) naming
 * the plan that includes it. Every paid feature is checked here, by the handler that does the work,
 * before it saves anything.
 */
public interface CheckFeatureQueryHandler {
  CheckFeatureResult handle(CheckFeatureQuery query);
}
