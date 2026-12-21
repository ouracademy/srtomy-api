package org.ouracademy.ovejafiel.billing.query;

import java.time.Clock;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties.PlanProperties;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.billing.domain.Subscription;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQuery;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.stereotype.Component;

/**
 * Reads what the plan of a church allows right now. The plan belongs to the church, so any node of
 * its tree gives the same answer. During the 15-day trial the church is on {@code COMPLETE}; after
 * it, or when it never had one, on {@code FREE}. Nothing can be paid yet: this is the one place
 * that learns about paid subscriptions when they exist (ouracademy/srtomy-api#214).
 */
@Component
@RequiredArgsConstructor
public class Entitlements {

  private final FindChurchOfOrganizationQueryHandler findChurch;
  private final BillingProperties properties;
  private final SubscriptionRepository subscriptions;
  private final Clock clock;

  /**
   * @param limits what the plan includes
   * @param ownNumber whether the church may connect a WhatsApp number of its own: an extra that
   *     only a purchase gives, never a plan or the trial
   * @param endsOn the last day of the trial; null when the church is not on it
   * @param daysLeft days of trial left counting today; null when the church is not on it
   */
  public record State(
      PartyId churchId,
      Plan plan,
      PlanStatus status,
      PlanProperties limits,
      boolean ownNumber,
      LocalDate endsOn,
      Integer daysLeft) {}

  /**
   * @throws NoSuchElementException when {@code organizationId} is not a node
   */
  public State of(PartyId organizationId) {
    var churchId =
        findChurch
            .handle(new FindChurchOfOrganizationQuery(organizationId))
            .orElseThrow(
                () ->
                    new NoSuchElementException("Organization not found: " + organizationId.value()))
            .churchId();
    var today = properties.today(clock);
    return subscriptions
        .findById(churchId)
        .filter(subscription -> subscription.status(today) == PlanStatus.TRIAL)
        .map(subscription -> onTrial(churchId, subscription, today))
        .orElseGet(
            () ->
                new State(
                    churchId,
                    Plan.FREE,
                    PlanStatus.FREE,
                    properties.of(Plan.FREE),
                    false,
                    null,
                    null));
  }

  /** During the trial the church is Complete, minus what is bought apart (the own number). */
  private State onTrial(PartyId churchId, Subscription subscription, LocalDate today) {
    return new State(
        churchId,
        Plan.COMPLETE,
        PlanStatus.TRIAL,
        properties.of(Plan.COMPLETE),
        false,
        subscription.trialEndsOn(),
        subscription.trialDaysLeft(today));
  }
}
