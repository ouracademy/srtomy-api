package org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.Plan;
import org.ouracademy.ovejafiel.billing.domain.PlanStatus;
import org.ouracademy.ovejafiel.billing.domain.PlanTemplate;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.repository.ReminderUsageRepository;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;

class ReserveWhatsappReminderCommandHandlerImplTests {

  Entitlements entitlements = mock(Entitlements.class);
  ReminderUsageRepository usages = mock(ReminderUsageRepository.class);
  InMemoryFeatureFlags flags = new InMemoryFeatureFlags();
  PartyId church = PartyId.generate();

  @Test
  void withTheFlagOffItAllowsWithoutLookingAtThePlanNorCounting() {
    var result = reserve(2);

    assertThat(result).isEqualTo(2);
    verifyNoInteractions(entitlements, usages);
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 3})
  void underTheMaximumAllAreReservedLookingAtThePlanOnce(int wanted) {
    planAllows(10, 0);

    assertThat(reserve(wanted)).isEqualTo(wanted);
    verify(entitlements).of(church);
  }

  @Test
  void onlyWhatIsLeftOfTheMonthIsReserved() {
    planAllows(5, 3);

    assertThat(reserve(4)).isEqualTo(2);
  }

  @Test
  void atTheMaximumNothingIsReserved() {
    planAllows(5, 5);

    assertThat(reserve(1)).isZero();
  }

  @Test
  void aPlanWithoutRemindersReservesNothingAndCountsNothing() {
    planAllows(0, 0);

    assertThat(reserve(2)).isZero();
    verifyNoInteractions(usages);
  }

  private int reserve(int wanted) {
    return new ReserveWhatsappReminderCommandHandlerImpl(
            flags, entitlements, new BillingProperties(), usages, Clock.systemUTC())
        .handle(new ReserveWhatsappReminderCommand(church, wanted))
        .reserved();
  }

  /** The flag on, a plan with {@code max} reminders a month and {@code used} already counted. */
  private void planAllows(int max, int used) {
    flags.set(FeatureFlagRegistry.PLANS_AND_PAYMENTS.key(), true);
    var limits = mock(PlanTemplate.class);
    when(limits.maxWhatsappReminders()).thenReturn(max);
    when(entitlements.of(church))
        .thenReturn(
            new Entitlements.State(
                church, Plan.BASIC, PlanStatus.ACTIVE, limits, false, null, null));
    var count = new AtomicInteger(used);
    when(usages.reserve(any(), any(), any(), anyInt()))
        .thenAnswer(
            call -> count.get() < max ? List.of(count.incrementAndGet()) : List.<Integer>of());
  }
}
