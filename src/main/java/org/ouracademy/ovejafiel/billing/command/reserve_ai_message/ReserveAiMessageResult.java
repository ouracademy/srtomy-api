package org.ouracademy.ovejafiel.billing.command.reserve_ai_message;

import java.util.UUID;

/**
 * @param reservationId what {@code record} needs to settle this message; null when not allowed or
 *     when plans are not available (nothing was counted)
 * @param reason null when allowed; otherwise {@code quota} (the messages of the month) or {@code
 *     spend} (the estimated cost of the month); {@code quota} wins when both hold
 * @param used messages of the month, this one included when allowed; null when nothing is counted
 * @param message what to tell the person when it is not allowed, in Spanish
 */
public record ReserveAiMessageResult(
    boolean allowed,
    UUID reservationId,
    String reason,
    Integer used,
    Integer limit,
    Integer remaining,
    String message) {

  public static final String QUOTA = "quota";
  public static final String SPEND = "spend";

  /** Plans are not available: the assistant answers as always and nothing is counted. */
  public static ReserveAiMessageResult uncounted() {
    return new ReserveAiMessageResult(true, null, null, null, null, null, null);
  }
}
