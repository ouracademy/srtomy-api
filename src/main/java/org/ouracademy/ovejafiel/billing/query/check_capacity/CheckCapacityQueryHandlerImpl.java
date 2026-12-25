package org.ouracademy.ovejafiel.billing.query.check_capacity;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.LongSupplier;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.query.PlanCatalog;
import org.ouracademy.ovejafiel.billing.query.check_capacity.CheckCapacityQuery.Resource;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQuery;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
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
  private final PlanCatalog catalog;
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
    var limit = limitOf(query.resource(), state.churchId());
    var used = limit.used().getAsLong();
    var max = limit.max().apply(state.limits());
    if (max != null && used >= max) {
      var next = limit.next().apply(state.plan());
      throw new PlanLimitException(
          limit.code(), message(state.limits(), limit.includes().apply(max), next));
    }
    return new CheckCapacityResult(used, max);
  }

  /** What differs from one limited resource to another. */
  private record Limit(
      String code,
      LongSupplier used,
      Function<PlanTemplate, Integer> max,
      Function<Plan, Optional<PlanTemplate>> next,
      IntFunction<String> includes) {}

  private Limit limitOf(Resource resource, PartyId churchId) {
    return switch (resource) {
      case PEOPLE ->
          new Limit(
              "limit.people",
              () -> countPeople.handle(new CountPeopleQuery(churchId)).count(),
              PlanTemplate::getMaxPeople,
              catalog::nextWithMorePeople,
              max -> "hasta " + max + (max == 1 ? " persona" : " personas"));
      case LOCATIONS ->
          new Limit(
              "limit.locations",
              () -> countLocations.handle(new CountLocationsQuery(churchId)).count(),
              PlanTemplate::getMaxLocations,
              catalog::nextWithMoreLocations,
              max -> max + (max == 1 ? " sede" : " sedes"));
    };
  }

  /** What the plan includes and which plan allows more, in Spanish. */
  private static String message(PlanTemplate plan, String includes, Optional<PlanTemplate> next) {
    var move = next.map(n -> " Pasa al plan " + n.getName() + " para tener más.").orElse("");
    return "El plan " + plan.getName() + " incluye " + includes + "." + move;
  }
}
