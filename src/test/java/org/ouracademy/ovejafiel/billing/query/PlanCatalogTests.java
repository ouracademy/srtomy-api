package org.ouracademy.ovejafiel.billing.query;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.PlanTemplates;
import org.ouracademy.ovejafiel.billing.domain.Plan;

class PlanCatalogTests {

  PlanCatalog catalog = PlanTemplates.catalog();

  @Test
  void theNextPlanAfterBasicWithMorePeopleOrLocationsIsComplete() {
    assertThat(catalog.nextWithMorePeople(Plan.BASIC)).contains(PlanTemplates.COMPLETE);
    assertThat(catalog.nextWithMoreLocations(Plan.BASIC)).contains(PlanTemplates.COMPLETE);
  }

  @Test
  void completeHasNoNextPlan() {
    assertThat(catalog.nextWithMorePeople(Plan.COMPLETE)).isEmpty();
    assertThat(catalog.nextWithMoreLocations(Plan.COMPLETE)).isEmpty();
  }
}
