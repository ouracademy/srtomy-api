package org.ouracademy.ovejafiel.billing.query.check_capacity;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQuery.Resource;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQuery;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQueryHandler;
import org.ouracademy.ovejafiel.person.query.count_people.CountPeopleQuery;
import org.ouracademy.ovejafiel.person.query.count_people.CountPeopleQueryHandler;
import org.ouracademy.ovejafiel.shared.domain.PlanLimitException;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class CheckCapacityQueryHandlerImpl implements CheckCapacityQueryHandler {

  private final Entitlements entitlements;
  private final BillingProperties properties;
  private final CountPeopleQueryHandler countPeople;
  private final CountLocationsQueryHandler countLocations;
  private final FeatureFlags featureFlags;

  @Override
  @Transactional(readOnly = true)
  public CheckCapacityResult handle(CheckCapacityQuery query) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS)) {
      return new CheckCapacityResult(0, null);
    }
    var state = entitlements.of(query.organizationId());
    var people = query.resource() == Resource.PEOPLE;
    var used =
        people
            ? countPeople.handle(new CountPeopleQuery(state.churchId())).count()
            : countLocations.handle(new CountLocationsQuery(state.churchId())).count();
    var max = people ? state.limits().getMaxPeople() : state.limits().getMaxLocations();
    if (max != null && used >= max) {
      var next =
          people
              ? properties.nextWithMorePeople(state.plan())
              : properties.nextWithMoreLocations(state.plan());
      throw new PlanLimitException(
          people ? "limit.people" : "limit.locations", message(state.plan(), people, max, next));
    }
    return new CheckCapacityResult(used, max);
  }

  /** What the plan includes and which plan allows more, in Spanish. */
  private String message(Plan plan, boolean people, int max, Optional<Plan> next) {
    var includes =
        people
            ? "hasta " + max + (max == 1 ? " persona" : " personas")
            : max + (max == 1 ? " sede" : " sedes");
    var move =
        next.map(n -> " Pasa al plan " + properties.of(n).getName() + " para tener más.")
            .orElse("");
    return "El plan " + properties.of(plan).getName() + " incluye " + includes + "." + move;
  }
}
