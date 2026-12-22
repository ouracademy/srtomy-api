package org.ouracademy.ovejafiel.billing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.PlanTemplates;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;

@Story(value = "Iglesia › Plan y pagos", issue = 213)
class SubscriptionTests {

  static final LocalDate DAY_ONE = LocalDate.of(2026, 3, 10);

  Subscription trial = new Subscription(PartyId.generate(), DAY_ONE, PlanTemplates.FREE);

  @Test
  @DisplayName("el último día de la prueba es el 15: el día de inicio más 14")
  void theTrialEndsOnDayFifteen() {
    assertThat(trial.trialEndsOn()).isEqualTo(DAY_ONE.plusDays(14));
  }

  @Test
  @DisplayName("el día 1 la iglesia está en TRIAL con 15 días")
  void onDayOneItIsOnTrialWithFifteenDays() {
    assertThat(trial.status(DAY_ONE)).isEqualTo(PlanStatus.TRIAL);
    assertThat(trial.trialDaysLeft(DAY_ONE)).isEqualTo(15);
  }

  @Test
  @DisplayName("el día 15 sigue en TRIAL con 1 día: el último")
  void onDayFifteenItIsStillOnTrialWithOneDay() {
    var last = DAY_ONE.plusDays(14);

    assertThat(trial.status(last)).isEqualTo(PlanStatus.TRIAL);
    assertThat(trial.trialDaysLeft(last)).isEqualTo(1);
  }

  @Test
  @DisplayName("el día 16 está en FREE y sin días, sin día de gracia")
  void onDaySixteenItIsFreeWithNoGrace() {
    var next = DAY_ONE.plusDays(15);

    assertThat(trial.status(next)).isEqualTo(PlanStatus.FREE);
    assertThat(trial.trialDaysLeft(next)).isZero();
  }

  @Test
  @DisplayName("una iglesia que nunca tuvo prueba está en FREE")
  void aChurchThatNeverHadATrialIsFree() {
    var never = new Subscription(PartyId.generate(), null, PlanTemplates.FREE);

    assertThat(never.trialEndsOn()).isNull();
    assertThat(never.status(DAY_ONE)).isEqualTo(PlanStatus.FREE);
    assertThat(never.trialDaysLeft(DAY_ONE)).isZero();
  }

  @Test
  @DisplayName("fuera de la prueba, una iglesia enlazada a un plan pagado está en ACTIVE")
  void outsideTheTrialAChurchOnAPaidPlanIsActive() {
    var basic = new Subscription(PartyId.generate(), DAY_ONE, PlanTemplates.BASIC);

    assertThat(basic.status(DAY_ONE)).isEqualTo(PlanStatus.TRIAL);
    assertThat(basic.status(DAY_ONE.plusDays(15))).isEqualTo(PlanStatus.ACTIVE);
  }
}
