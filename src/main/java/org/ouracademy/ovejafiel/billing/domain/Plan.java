package org.ouracademy.ovejafiel.billing.domain;

/**
 * What a church can have, in the order of their prices; what each includes and costs is in {@link
 * BillingProperties}. A church with no subscription is on {@code FREE}.
 */
public enum Plan {
  FREE,
  BASIC,
  COMPLETE
}
