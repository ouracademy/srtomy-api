package org.ouracademy.ovejafiel.billing.query.get_billing;

import java.time.Clock;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.AiUsage;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.query.get_billing.GetBillingResult.PlanResult;
import org.ouracademy.ovejafiel.billing.repository.AiUsageRepository;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQuery;
import org.ouracademy.ovejafiel.organization.query.count_locations.CountLocationsQueryHandler;
import org.ouracademy.ovejafiel.person.query.count_people.CountPeopleQuery;
import org.ouracademy.ovejafiel.person.query.count_people.CountPeopleQueryHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class GetBillingQueryHandlerImpl implements GetBillingQueryHandler {

  private final Entitlements entitlements;
  private final BillingProperties properties;
  private final CountPeopleQueryHandler countPeople;
  private final CountLocationsQueryHandler countLocations;
  private final AiUsageRepository aiUsages;
  private final Clock clock;

  @Override
  @Transactional(readOnly = true)
  public GetBillingResult handle(GetBillingQuery query) {
    var state = entitlements.of(query.organizationId());
    return new GetBillingResult(
        state.churchId(),
        state.plan(),
        state.status(),
        countPeople.handle(new CountPeopleQuery(state.churchId())).count(),
        countLocations.handle(new CountLocationsQuery(state.churchId())).count(),
        state.limits().getMaxPeople(),
        state.limits().getMaxLocations(),
        properties.getCurrency(),
        state.endsOn(),
        state.daysLeft(),
        aiUsages
            .findByOrganizationIdAndMonth(state.churchId(), properties.currentMonth(clock))
            .map(AiUsage::getMessages)
            .orElse(0),
        state.limits().getAiMessages(),
        Arrays.stream(Plan.values()).map(this::planResult).toList());
  }

  private PlanResult planResult(Plan plan) {
    var p = properties.of(plan);
    return new PlanResult(
        plan,
        p.getName(),
        p.getMaxPeople(),
        p.getMaxLocations(),
        p.getMonthlyPrice(),
        properties.yearlyPrice(plan));
  }
}
