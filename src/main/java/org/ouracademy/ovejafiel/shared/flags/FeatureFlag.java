package org.ouracademy.ovejafiel.shared.flags;

import java.time.LocalDate;

/**
 * One entry of {@link FeatureFlagRegistry}. Fields are nullable on purpose: the registry check
 * reports a missing one by name instead of the record failing on construction.
 *
 * @param key {@code <type>_<function>}, lowercase with underscores, e.g. {@code release_x}
 * @param type why the flag exists
 * @param defaultValue what the flag answers with no provider; always {@code false} (off)
 * @param ticket the issue that introduced the flag
 * @param expiresOn only for {@link FlagType#RELEASE}: the day the flag must be gone
 * @param cleanupTicket only for {@link FlagType#RELEASE}: the issue that removes the flag
 */
public record FeatureFlag(
    String key,
    FlagType type,
    Boolean defaultValue,
    String ticket,
    LocalDate expiresOn,
    String cleanupTicket) {}
