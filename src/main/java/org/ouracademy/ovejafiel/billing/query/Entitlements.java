package org.ouracademy.ovejafiel.billing.query;

import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties.PlanProperties;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQuery;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.springframework.stereotype.Component;

/**
 * Reads what the plan of a church allows right now. The plan belongs to the church, so any node of
 * its tree gives the same answer. Nothing can be paid yet, so every church is on {@code FREE}; this
 * is the one place that learns about subscriptions when they exist (ouracademy/srtomy-api#213 and
 * ouracademy/srtomy-api#214).
 */
@Component
@RequiredArgsConstructor
public class Entitlements {

  private final FindChurchOfOrganizationQueryHandler findChurch;
  private final BillingProperties properties;

  /**
   * @param limits what the plan includes
   */
  public record State(PartyId churchId, Plan plan, PlanStatus status, PlanProperties limits) {}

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
    return new State(churchId, Plan.FREE, PlanStatus.FREE, properties.of(Plan.FREE));
  }
}
