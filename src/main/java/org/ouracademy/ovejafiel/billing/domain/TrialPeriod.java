package org.ouracademy.ovejafiel.billing.domain;

import java.time.LocalDate;

/**
 * A trial that is going on.
 *
 * @param endsOn its last day
 * @param daysLeft days left counting today
 */
public record TrialPeriod(LocalDate endsOn, int daysLeft) {}
