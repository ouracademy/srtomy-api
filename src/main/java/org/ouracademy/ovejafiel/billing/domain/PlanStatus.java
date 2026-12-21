package org.ouracademy.ovejafiel.billing.domain;

/**
 * Where a church is with its plan. It is computed, never stored: {@code TRIAL} during the first 15
 * days (the church has the limits of {@code COMPLETE}), {@code FREE} otherwise.
 */
public enum PlanStatus {
  TRIAL,
  FREE
}
