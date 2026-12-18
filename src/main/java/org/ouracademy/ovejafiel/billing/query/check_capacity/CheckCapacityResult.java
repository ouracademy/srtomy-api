package org.ouracademy.ovejafiel.billing.query.check_capacity;

/**
 * What the church uses and what its plan allows.
 *
 * @param used how many it has now; 0 when nothing was counted (the flag is off)
 * @param max null when the plan has no maximum
 */
public record CheckCapacityResult(long used, Integer max) {}
