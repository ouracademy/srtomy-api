package org.ouracademy.ovejafiel.billing.query.get_billing;

import java.time.Clock;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.AiUsage;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.Feature;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.domain.ReminderUsage;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.query.PlanCatalog;
import org.ouracademy.ovejafiel.billing.query.get_billing.GetBillingResult.FeatureResult;
import org.ouracademy.ovejafiel.billing.query.get_billing.GetBillingResult.PlanResult;
import org.ouracademy.ovejafiel.billing.repository.AiUsageRepository;
import org.ouracademy.ovejafiel.billing.repository.ReminderUsageRepository;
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
  private final PlanCatalog catalog;
  private final CountPeopleQueryHandler countPeople;
  private final CountLocationsQueryHandler countLocations;
  private final AiUsageRepository aiUsages;
  private final ReminderUsageRepository reminderUsages;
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
        state.limits().getCurrency(),
        state.endsOn(),
        state.daysLeft(),
        aiUsages
            .findByOrganizationIdAndMonth(state.churchId(), properties.currentMonth(clock))
            .map(AiUsage::getMessages)
            .orElse(0),
        state.limits().getAiMessages(),
        reminderUsages
            .findByOrganizationIdAndMonth(state.churchId(), properties.currentMonth(clock))
            .map(ReminderUsage::getReminders)
            .orElse(0),
        state.limits().maxWhatsappReminders(),
        catalog.all().stream().map(GetBillingQueryHandlerImpl::planResult).toList(),
        Arrays.stream(Feature.values())
            .map(f -> new FeatureResult(f, f.label(), state.includes(f)))
            .toList());
  }

  private static PlanResult planResult(PlanTemplate template) {
    return new PlanResult(
        template.getCode(),
        template.getName(),
        template.getMaxPeople(),
        template.getMaxLocations(),
        template.getMonthlyPrice(),
        template.getYearlyPrice(),
        template.maxWhatsappReminders(),
        template.getIncludedFeatures());
  }
}
