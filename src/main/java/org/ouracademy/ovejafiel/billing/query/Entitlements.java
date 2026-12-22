package org.ouracademy.ovejafiel.billing.query;

import java.time.Clock;
import java.time.LocalDate;
import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.domain.Subscription;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQuery;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.stereotype.Component;

/**
 * Reads what the plan of a church allows right now. The plan belongs to the church, so any node of
 * its tree gives the same answer: the template the church is linked to (ADR 0013), or {@code
 * COMPLETE} during the 15-day trial. A church with no row is on {@code FREE}. Nothing can be paid
 * yet (ouracademy/srtomy-api#214).
 */
@Component
@RequiredArgsConstructor
public class Entitlements {

  /** The plan whose limits a church has during its trial. */
  public static final Plan TRIAL_PLAN = Plan.COMPLETE;

  private final FindChurchOfOrganizationQueryHandler findChurch;
  private final BillingProperties properties;
  private final SubscriptionRepository subscriptions;
  private final PlanCatalog catalog;
  private final Clock clock;

  /**
   * @param limits the template of the plan in force: what it includes
   * @param ownNumber whether the church may connect a WhatsApp number of its own: an extra that
   *     only a purchase gives, never a plan or the trial
   * @param endsOn the last day of the trial; null when the church is not on it
   * @param daysLeft days of trial left counting today; null when the church is not on it
   */
  public record State(
      PartyId churchId,
      Plan plan,
      PlanStatus status,
      PlanTemplate limits,
      boolean ownNumber,
      LocalDate endsOn,
      Integer daysLeft) {

    /** Whether the church may use {@code feature} today. */
    public boolean includes(Feature feature) {
      return feature == Feature.OWN_NUMBER
          ? ownNumber
          : limits.getIncludedFeatures().contains(feature);
    }
  }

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
        .map(subscription -> of(churchId, subscription, today))
        .orElseGet(
            () ->
                new State(
                    churchId,
                    Plan.FREE,
                    PlanStatus.FREE,
                    catalog.of(Plan.FREE),
                    false,
                    null,
                    null));
  }

  private State of(PartyId churchId, Subscription subscription, LocalDate today) {
    if (subscription.onTrial(today)) {
      // During the trial the church is Complete, minus what is bought apart (the own number).
      return new State(
          churchId,
          TRIAL_PLAN,
          PlanStatus.TRIAL,
          catalog.of(TRIAL_PLAN),
          false,
          subscription.trialEndsOn(),
          subscription.trialDaysLeft(today));
    }
    var plan = subscription.getPlan();
    return new State(churchId, plan.getCode(), subscription.status(today), plan, false, null, null);
  }
}
