package org.ouracademy.ovejafiel.billing.domain;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Function;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * The plans as the configuration ({@code billing.<plan>.*}) writes them, with the plans of
 * ouracademy/srtomy-api#211 as the defaults, so a maximum or a price changes without touching the
 * code. Every plan binds in place: {@code billing.free.max-people=20} changes only that value.
 */
@Component
@ConfigurationProperties("billing")
@Getter
@Setter
public class BillingProperties {

  private PlanProperties free = new PlanProperties("Gratis", 50, 1, "0", 20, "1.00");
  private PlanProperties basic = new PlanProperties("Básico", 150, 1, "45", 150, "4.86");
  private PlanProperties complete = new PlanProperties("Completo", null, null, "99", 800, "10.69");

  /** What a year costs, in months of the plan: the yearly price is this many monthly ones. */
  private int yearlyMonthsCharged = 10;

  /** The currency of every price. */
  private String currency = "PEN";

  /** The zone whose calendar counts the days and the months, so a day or a month is Lima's. */
  private ZoneId zone = ZoneId.of("America/Lima");

  /**
   * One plan: {@code billing.<plan>.*}. A null maximum means no maximum. The two AI caps are the
   * assistant's monthly quota of the plan ({@code ai-messages}) and the estimated cost in dollars
   * the church may reach in the month ({@code ai-max-cost-usd}, inclusive).
   */
  @Getter
  @Setter
  public static class PlanProperties {
    private String name;
    private Integer maxPeople;
    private Integer maxLocations;
    private BigDecimal monthlyPrice;
    private int aiMessages;
    private BigDecimal aiMaxCostUsd;

    public PlanProperties() {}

    PlanProperties(
        String name,
        Integer maxPeople,
        Integer maxLocations,
        String monthlyPrice,
        int aiMessages,
        String aiMaxCostUsd) {
      this.name = name;
      this.maxPeople = maxPeople;
      this.maxLocations = maxLocations;
      this.monthlyPrice = new BigDecimal(monthlyPrice);
      this.aiMessages = aiMessages;
      this.aiMaxCostUsd = new BigDecimal(aiMaxCostUsd);
    }
  }

  /** Today's date on the calendar of {@link #zone}. */
  public LocalDate today(Clock clock) {
    return LocalDate.now(clock.withZone(zone));
  }

  /** First day of the month {@code clock} is in, on the calendar of {@link #zone}. */
  public LocalDate currentMonth(Clock clock) {
    return today(clock).withDayOfMonth(1);
  }

  public PlanProperties of(Plan plan) {
    return switch (plan) {
      case FREE -> free;
      case BASIC -> basic;
      case COMPLETE -> complete;
    };
  }

  public BigDecimal yearlyPrice(Plan plan) {
    return of(plan).getMonthlyPrice().multiply(BigDecimal.valueOf(yearlyMonthsCharged));
  }

  /** The first plan after {@code plan} that holds more people; none if no plan does. */
  public Optional<Plan> nextWithMorePeople(Plan plan) {
    return nextWithMore(plan, PlanProperties::getMaxPeople);
  }

  /** The first plan after {@code plan} that holds more locations; none if no plan does. */
  public Optional<Plan> nextWithMoreLocations(Plan plan) {
    return nextWithMore(plan, PlanProperties::getMaxLocations);
  }

  private Optional<Plan> nextWithMore(Plan plan, Function<PlanProperties, Integer> maximum) {
    var current = maximum.apply(of(plan));
    if (current == null) {
      return Optional.empty();
    }
    return Arrays.stream(Plan.values())
        .skip(plan.ordinal() + 1L)
        .filter(
            candidate -> {
              var max = maximum.apply(of(candidate));
              return max == null || max > current;
            })
        .findFirst();
  }
}
