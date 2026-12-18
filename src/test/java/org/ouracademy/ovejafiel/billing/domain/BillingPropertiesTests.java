package org.ouracademy.ovejafiel.billing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class BillingPropertiesTests {

  BillingProperties defaults = new BillingProperties();

  @Test
  void theDefaultsAreThePlansOfTheSpec() {
    assertThat(defaults.of(Plan.FREE).getName()).isEqualTo("Gratis");
    assertThat(defaults.of(Plan.FREE).getMaxPeople()).isEqualTo(50);
    assertThat(defaults.of(Plan.FREE).getMaxLocations()).isEqualTo(1);
    assertThat(defaults.of(Plan.BASIC).getName()).isEqualTo("Básico");
    assertThat(defaults.of(Plan.BASIC).getMaxPeople()).isEqualTo(150);
    assertThat(defaults.of(Plan.BASIC).getMaxLocations()).isEqualTo(1);
    assertThat(defaults.of(Plan.COMPLETE).getName()).isEqualTo("Completo");
    assertThat(defaults.of(Plan.COMPLETE).getMaxPeople()).isNull();
    assertThat(defaults.of(Plan.COMPLETE).getMaxLocations()).isNull();
  }

  @Test
  void aYearCostsTenMonths() {
    assertThat(defaults.yearlyPrice(Plan.BASIC)).isEqualByComparingTo("450");
    assertThat(defaults.yearlyPrice(Plan.COMPLETE)).isEqualByComparingTo("990");
    assertThat(defaults.of(Plan.BASIC).getMonthlyPrice()).isEqualByComparingTo("45");
    assertThat(defaults.of(Plan.COMPLETE).getMonthlyPrice()).isEqualByComparingTo("99");
    assertThat(defaults.of(Plan.FREE).getMonthlyPrice()).isEqualByComparingTo("0");
  }

  @Test
  void aLimitOrAPriceChangesByConfigurationWithoutTouchingTheCode() {
    var configured =
        new Binder(
                new MapConfigurationPropertySource(
                    Map.of(
                        "billing.free.max-people", "20",
                        "billing.basic.monthly-price", "50",
                        "billing.yearly-months-charged", "11")))
            .bind("billing", Bindable.ofInstance(new BillingProperties()))
            .get();

    assertThat(configured.of(Plan.FREE).getMaxPeople()).isEqualTo(20);
    assertThat(configured.of(Plan.FREE).getMaxLocations()).isEqualTo(1);
    assertThat(configured.yearlyPrice(Plan.BASIC)).isEqualByComparingTo(new BigDecimal("550"));
  }

  @Test
  void theNextPlanThatAllowsMoreIsTheOneToMoveTo() {
    assertThat(defaults.nextWithMorePeople(Plan.FREE)).contains(Plan.BASIC);
    assertThat(defaults.nextWithMorePeople(Plan.BASIC)).contains(Plan.COMPLETE);
    assertThat(defaults.nextWithMorePeople(Plan.COMPLETE)).isEmpty();
    // Basic holds one location too, so only Complete allows more.
    assertThat(defaults.nextWithMoreLocations(Plan.FREE)).contains(Plan.COMPLETE);
    assertThat(defaults.nextWithMoreLocations(Plan.COMPLETE)).isEmpty();
  }
}
