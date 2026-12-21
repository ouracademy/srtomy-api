package org.ouracademy.ovejafiel.billing.command.record_ai_usage;

import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ouracademy.ovejafiel.billing.domain.AiPricing;
import org.ouracademy.ovejafiel.billing.repository.AiUsageRepository;
import org.ouracademy.ovejafiel.billing.repository.AiUsageRepository.Consumed;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Settles a reservation once: the row is consumed, and only whoever consumed it adds the tokens, so
 * a repeated call counts nothing (ADR 0011).
 */
@Service
@RequiredArgsConstructor
@Slf4j
class RecordAiUsageCommandHandlerImpl implements RecordAiUsageCommandHandler {

  private final FeatureFlags featureFlags;
  private final AiPricing pricing;
  private final AiUsageRepository usages;

  @Override
  @Transactional
  public RecordAiUsageResult handle(RecordAiUsageCommand command) {
    var known = pricing.knows(command.model());
    if (!featureFlags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS)) {
      return new RecordAiUsageResult(false, BigDecimal.ZERO, known);
    }
    var consumed = usages.consumeReservation(command.reservationId());
    if (consumed.isEmpty()) {
      return new RecordAiUsageResult(false, BigDecimal.ZERO, known);
    }
    if (!known) {
      log.warn("No price for model {}; priced as {}", command.model(), pricing.getDefaultModel());
    }
    var tokens =
        new AiPricing.Tokens(
            command.inputTokens(),
            command.outputTokens(),
            command.cacheReadTokens(),
            command.cacheWriteTokens());
    var cost = pricing.cost(command.model(), tokens);
    var reservation = Consumed.of(consumed.getFirst());
    usages.addUsage(
        reservation.organizationId(),
        reservation.month(),
        command.answered() ? 0 : 1,
        tokens.input(),
        tokens.output(),
        tokens.cacheRead(),
        tokens.cacheWrite(),
        cost);
    return new RecordAiUsageResult(true, cost, known);
  }
}
