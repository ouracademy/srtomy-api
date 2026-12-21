package org.ouracademy.ovejafiel.billing.command.reserve_ai_message;

import static org.ouracademy.ovejafiel.billing.command.reserve_ai_message.ReserveAiMessageResult.QUOTA;
import static org.ouracademy.ovejafiel.billing.command.reserve_ai_message.ReserveAiMessageResult.SPEND;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.billing.domain.AiUsage;
import org.ouracademy.ovejafiel.billing.domain.AiUsageId;
import org.ouracademy.ovejafiel.billing.domain.BillingProperties;
import org.ouracademy.ovejafiel.billing.query.Entitlements;
import org.ouracademy.ovejafiel.billing.repository.AiUsageRepository;
import org.ouracademy.ovejafiel.shared.domain.IdGenerator;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks and counts in one statement ({@link AiUsageRepository#reserveMessage}), so two instances
 * of the agent never let a church go past its caps at the same time (ADR 0011).
 */
@Service
@RequiredArgsConstructor
class ReserveAiMessageCommandHandlerImpl implements ReserveAiMessageCommandHandler {

  private final FeatureFlags featureFlags;
  private final Entitlements entitlements;
  private final BillingProperties properties;
  private final AiUsageRepository usages;
  private final Clock clock;

  @Override
  @Transactional
  public ReserveAiMessageResult handle(ReserveAiMessageCommand command) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS)) {
      return ReserveAiMessageResult.uncounted();
    }
    var state = entitlements.of(command.nodeId());
    var limit = state.limits().getAiMessages();
    var maxCost = state.limits().getAiMaxCostUsd();
    var month = properties.currentMonth(clock);
    var churchId = state.churchId().value();
    // The first message of a month inserts its row without looking at the caps, so a plan with
    // none is refused here.
    if (limit <= 0 || maxCost.signum() <= 0) {
      return denied(QUOTA, limit, limit);
    }
    var counted =
        usages.reserveMessage(AiUsageId.generate().value(), churchId, month, limit, maxCost);
    if (counted.isEmpty()) {
      var used =
          usages
              .findByOrganizationIdAndMonth(state.churchId(), month)
              .map(AiUsage::getMessages)
              .orElse(0);
      return denied(used >= limit ? QUOTA : SPEND, used, limit);
    }
    var reservationId = IdGenerator.newUuidV7();
    usages.saveReservation(reservationId, churchId, month, command.channel().name());
    var used = counted.getFirst();
    return new ReserveAiMessageResult(
        true, reservationId, null, used, limit, Math.max(0, limit - used), null);
  }

  private static ReserveAiMessageResult denied(String reason, int used, int limit) {
    return new ReserveAiMessageResult(
        false,
        null,
        reason,
        used,
        limit,
        Math.max(0, limit - used),
        reason.equals(QUOTA)
            ? "Tu iglesia usó los "
                + limit
                + " mensajes del asistente de este mes. Se renuevan"
                + " el próximo mes."
            : "El asistente llegó al límite de uso de tu iglesia para este mes. Se renueva el"
                + " próximo mes.");
  }
}
