package org.ouracademy.ovejafiel.billing.domain;

/**
 * The plans the code knows by name; what each includes and costs is its {@link PlanTemplate}. A
 * church with no subscription is on {@code FREE}.
 */
public enum Plan {
  FREE,
  BASIC,
  COMPLETE
}
