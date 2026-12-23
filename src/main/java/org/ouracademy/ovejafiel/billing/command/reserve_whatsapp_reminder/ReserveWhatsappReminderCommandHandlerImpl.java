package org.ouracademy.ovejafiel.billing.command.reserve_whatsapp_reminder;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.domain.ReminderUsageId;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.repository.ReminderUsageRepository;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks and counts in one statement ({@link ReminderUsageRepository#reserve}), in the transaction
 * of who queues the reminder, so one that is not queued is not counted either.
 */
@Service
@RequiredArgsConstructor
class ReserveWhatsappReminderCommandHandlerImpl implements ReserveWhatsappReminderCommandHandler {

  private final FeatureFlags featureFlags;
  private final Entitlements entitlements;
  private final BillingProperties properties;
  private final ReminderUsageRepository usages;
  private final Clock clock;

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public ReserveWhatsappReminderResult handle(ReserveWhatsappReminderCommand command) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS)) {
      return new ReserveWhatsappReminderResult(true);
    }
    var state = entitlements.of(command.organizationId());
    var max = state.limits().maxWhatsappReminders();
    // The first reminder of a month inserts its row without looking at the maximum.
    var reserved =
        max > 0
            && !usages
                .reserve(
                    ReminderUsageId.generate().value(),
                    state.churchId().value(),
                    properties.currentMonth(clock),
                    max)
                .isEmpty();
    return new ReserveWhatsappReminderResult(reserved);
  }
}
