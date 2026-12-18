package org.ouracademy.ovejafiel.billing.domain;

/**
 * Where a church is with its plan. It is computed, never stored: today every church is {@code
 * FREE}, because nothing can be paid yet.
 */
public enum PlanStatus {
  FREE
}
