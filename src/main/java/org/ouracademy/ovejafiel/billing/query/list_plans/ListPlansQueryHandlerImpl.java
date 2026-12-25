package org.ouracademy.ovejafiel.billing.query.list_plans;

import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.domain.Subscription;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.query.PlanCatalog;
import org.ouracademy.ovejafiel.billing.query.list_plans.ListPlansResult.PlanResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ListPlansQueryHandlerImpl implements ListPlansQueryHandler {

  private final PlanCatalog catalog;

  @Override
  @Transactional(readOnly = true)
  public ListPlansResult handle(ListPlansQuery query) {
    return new ListPlansResult(
        Subscription.TRIAL_DAYS,
        Entitlements.TRIAL_PLAN,
        catalog.read().all().stream().map(ListPlansQueryHandlerImpl::planResult).toList());
  }

  private static PlanResult planResult(PlanTemplate template) {
    return new PlanResult(
        template.getCode(),
        template.getName(),
        template.getTagline(),
        template.getCurrency(),
        template.getMonthlyPrice(),
        template.getYearlyPrice(),
        template.getMaxPeople(),
        template.getMaxLocations(),
        template.getAiMessages(),
        template.getWhatsappReminders(),
        template.getOwnNumberMonthlyPrice(),
        template.isHighlighted(),
        template.getFeatures());
  }
}
