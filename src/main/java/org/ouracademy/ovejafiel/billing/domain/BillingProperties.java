package org.ouracademy.ovejafiel.billing.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * The calendar of billing ({@code billing.*}). What each plan includes and costs is not here but in
 * its {@link PlanTemplate} (ADR 0013).
 */
@Component
@ConfigurationProperties("billing")
@Getter
@Setter
public class BillingProperties {

  /** The zone whose calendar counts the days and the months, so a day or a month is Lima's. */
  private ZoneId zone = ZoneId.of("America/Lima");

  /** Today's date on the calendar of {@link #zone}. */
  public LocalDate today(Clock clock) {
    return LocalDate.now(clock.withZone(zone));
  }

  /** First day of the month {@code clock} is in, on the calendar of {@link #zone}. */
  public LocalDate currentMonth(Clock clock) {
    return today(clock).withDayOfMonth(1);
  }
}
