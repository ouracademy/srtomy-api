package org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.repository.ReminderUsageRepository;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.flags.InMemoryFeatureFlags;

class ReserveWhatsappReminderCommandHandlerImplTests {

  Entitlements entitlements = mock(Entitlements.class);
  ReminderUsageRepository usages = mock(ReminderUsageRepository.class);

  @Test
  void withTheFlagOffItAllowsWithoutLookingAtThePlanNorCounting() {
    var handler =
        new ReserveWhatsappReminderCommandHandlerImpl(
            new InMemoryFeatureFlags(),
            entitlements,
            new BillingProperties(),
            usages,
            Clock.systemUTC());

    var result = handler.handle(new ReserveWhatsappReminderCommand(PartyId.generate()));

    assertThat(result.reserved()).isTrue();
    verifyNoInteractions(entitlements, usages);
  }
}
