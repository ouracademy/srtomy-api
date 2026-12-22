package org.ouracademy.ovejafiel.billing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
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
  void theAssistantQuotaAndTheDollarCapPerPlanAreThoseOfTheSpec() {
    assertThat(defaults.of(Plan.FREE).getAiMessages()).isEqualTo(20);
    assertThat(defaults.of(Plan.BASIC).getAiMessages()).isEqualTo(150);
    assertThat(defaults.of(Plan.COMPLETE).getAiMessages()).isEqualTo(800);
    assertThat(defaults.of(Plan.FREE).getAiMaxCostUsd()).isEqualByComparingTo("1.00");
    assertThat(defaults.of(Plan.BASIC).getAiMaxCostUsd()).isEqualByComparingTo("4.86");
    assertThat(defaults.of(Plan.COMPLETE).getAiMaxCostUsd()).isEqualByComparingTo("10.69");
  }

  @Test
  void aMonthIsAMonthOfLimaNotOfUtc() {
    // 22:30 in Lima on March 31 is already April 1 in UTC.
    var clock =
        java.time.Clock.fixed(
            java.time.Instant.parse("2027-04-01T03:30:00Z"), java.time.ZoneOffset.UTC);

    assertThat(defaults.currentMonth(clock)).isEqualTo(java.time.LocalDate.of(2027, 3, 1));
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
                        "billing.basic.ai-messages", "300",
                        "billing.basic.monthly-price", "50",
                        "billing.yearly-months-charged", "11")))
            .bind("billing", Bindable.ofInstance(new BillingProperties()))
            .get();

    assertThat(configured.of(Plan.FREE).getMaxPeople()).isEqualTo(20);
    assertThat(configured.of(Plan.FREE).getMaxLocations()).isEqualTo(1);
    assertThat(configured.of(Plan.BASIC).getAiMessages()).isEqualTo(300);
    assertThat(configured.of(Plan.FREE).getAiMessages()).isEqualTo(20);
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

  @Test
  @DisplayName("el día se cuenta en Lima: a las 23:59 y a las 00:01 son días distintos")
  void theDayIsCountedInLima() {
    var beforeMidnight = Clock.fixed(Instant.parse("2026-03-11T04:59:00Z"), ZoneOffset.UTC);
    var afterMidnight = Clock.fixed(Instant.parse("2026-03-11T05:01:00Z"), ZoneOffset.UTC);

    assertThat(defaults.getZone().getId()).isEqualTo("America/Lima");
    assertThat(defaults.today(beforeMidnight)).isEqualTo(LocalDate.of(2026, 3, 10));
    assertThat(defaults.today(afterMidnight)).isEqualTo(LocalDate.of(2026, 3, 11));
  }
}
