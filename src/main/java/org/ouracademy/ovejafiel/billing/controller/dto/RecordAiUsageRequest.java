package org.ouracademy.ovejafiel.billing.controller.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;

/**
 * The {@code usage} of one answer, as the AI SDK reports it.
 *
 * @param reservationId the id {@code reserve} answered for this message
 * @param model the model id that answered, e.g. claude-sonnet-5-5
 * @param inputTokens tokens of the answer by kind; send 0 for a kind the model did not use
 * @param answered false when the model failed before answering: the message is given back
 */
public record RecordAiUsageRequest(
    @NotNull UUID reservationId,
    String model,
    @PositiveOrZero long inputTokens,
    @PositiveOrZero long outputTokens,
    @PositiveOrZero long cacheReadTokens,
    @PositiveOrZero long cacheWriteTokens,
    boolean answered) {}
