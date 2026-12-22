package org.ouracademy.ovejafiel.billing.command.record_ai_usage;

import java.util.UUID;

/**
 * The model finished (or failed) for the message reserved as {@code reservationId}; the tokens are
 * those the AI SDK reports.
 *
 * @param answered false when the model never answered, so the message is given back
 */
public record RecordAiUsageCommand(
    UUID reservationId,
    String model,
    long inputTokens,
    long outputTokens,
    long cacheReadTokens,
    long cacheWriteTokens,
    boolean answered) {}
