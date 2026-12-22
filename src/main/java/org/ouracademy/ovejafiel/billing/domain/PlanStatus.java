package org.ouracademy.ovejafiel.billing.domain;

/**
 * Where a church is with its plan. It is computed, never stored: {@code TRIAL} during the first 15
 * days (the church has the limits of {@code COMPLETE}); otherwise {@code FREE} on the free plan and
 * {@code ACTIVE} on a paid one.
 */
public enum PlanStatus {
  TRIAL,
  FREE,
  ACTIVE
}
