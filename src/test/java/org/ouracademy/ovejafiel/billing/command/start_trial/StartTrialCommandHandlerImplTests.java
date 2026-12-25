package org.ouracademy.ovejafiel.billing.command.start_trial;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.repository.SubscriptionRepository;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.Story;

@ExtendWith(MockitoExtension.class)
@Story(value = "Iglesia › Plan y pagos", issue = 213)
class StartTrialCommandHandlerImplTests {

  @Mock SubscriptionRepository subscriptions;

  PartyId church = PartyId.generate();

  StartTrialCommandHandlerImpl handlerAt(String utcInstant) {
    var clock = Clock.fixed(Instant.parse(utcInstant), ZoneOffset.UTC);
    return new StartTrialCommandHandlerImpl(subscriptions, new BillingProperties(), clock);
  }

  /** What JPA auditing would write for that instant. */
  static LocalDateTime auditDate(String utcInstant) {
    return LocalDateTime.ofInstant(Instant.parse(utcInstant), ZoneId.systemDefault());
  }

  @Test
  @DisplayName("la prueba empieza el día de hoy en Lima, aunque en UTC ya sea el día siguiente")
  void theTrialStartsTodayInLimaEvenWhenItIsTomorrowInUtc() {
    // 02:30 UTC of the 11th is 21:30 of the 10th in Lima.
    when(subscriptions.startTrial(
            church.value(), LocalDate.of(2026, 3, 10), auditDate("2026-03-11T02:30:00Z")))
        .thenReturn(1);

    var result = handlerAt("2026-03-11T02:30:00Z").handle(new StartTrialCommand(church));

    assertThat(result.started()).isTrue();
  }

  @Test
  @DisplayName("si la iglesia ya tenía su prueba, no empieza otra y se dice")
  void aChurchThatAlreadyHadItsTrialDoesNotStartAnother() {
    when(subscriptions.startTrial(
            church.value(), LocalDate.of(2026, 4, 1), auditDate("2026-04-01T15:00:00Z")))
        .thenReturn(0);

    var result = handlerAt("2026-04-01T15:00:00Z").handle(new StartTrialCommand(church));

    assertThat(result.started()).isFalse();
  }
}
