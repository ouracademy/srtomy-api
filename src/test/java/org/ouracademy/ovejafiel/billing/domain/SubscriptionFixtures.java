package org.ouracademy.ovejafiel.billing.domain;

import java.time.LocalDate;
import org.ouracademy.ovejafiel.party.domain.PartyId;

/** Subscriptions for tests; the app writes them with SQL ({@code SubscriptionRepository}). */
public final class SubscriptionFixtures {

  private SubscriptionFixtures() {}

  public static Subscription subscription(
      PartyId organizationId, LocalDate trialStartedOn, PlanTemplate plan) {
    return new Subscription(organizationId, trialStartedOn, plan);
  }
}
