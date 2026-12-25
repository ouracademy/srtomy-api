package org.ouracademy.ovejafiel.billing.query.list_plans;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.PlanTemplates;
import org.ouracademy.ovejafiel.billing.domain.Plan;

class ListPlansQueryHandlerImplTests {

  ListPlansQueryHandlerImpl handler = new ListPlansQueryHandlerImpl(PlanTemplates.catalog());

  @Test
  void theCatalogListsEveryPlanFromTheCheapestWithTheTrial() {
    var result = handler.handle(new ListPlansQuery());

    assertThat(result.trialDays()).isEqualTo(15);
    assertThat(result.trialPlan()).isEqualTo(Plan.COMPLETE);
    assertThat(result.plans())
        .extracting(ListPlansResult.PlanResult::plan)
        .containsExactly(Plan.FREE, Plan.BASIC, Plan.COMPLETE);
  }

  @Test
  void eachPlanSaysWhatItsTemplateWrites() {
    var basic = handler.handle(new ListPlansQuery()).plans().get(1);
    var template = PlanTemplates.BASIC;

    assertThat(basic)
        .isEqualTo(
            new ListPlansResult.PlanResult(
                Plan.BASIC,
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
                template.getFeatures()));
  }
}
