package org.ouracademy.ovejafiel.shared.flags;

import java.time.LocalDate;
import java.util.List;

/**
 * The only place where a feature flag is declared. {@code FeatureFlagRegistryTests} runs in {@code
 * ./mvnw verify} and fails on an entry that breaks the rules (see docs/code-style.md, "Feature
 * flags").
 */
public final class FeatureFlagRegistry {

  /**
   * Plans with limits, and later payments (ouracademy/srtomy-api#211). One key for the whole
   * function; srtomy-ui and srtomy-agent declare the same one. Off: nothing is counted or limited
   * and {@code GET /billing} answers 404.
   */
  public static final FeatureFlag PLANS_AND_PAYMENTS =
      new FeatureFlag(
          "release_plans_and_payments",
          FlagType.RELEASE,
          false,
          "ouracademy/srtomy-api#212",
          LocalDate.of(2027, 4, 30),
          "ouracademy/srtomy-api#228");

  /**
   * Notices for each user (ouracademy/srtomy-api#248), the same key in srtomy-ui. Off: no notice is
   * created and {@code /me/notifications} answers 404.
   */
  public static final FeatureFlag NOTIFICATIONS =
      new FeatureFlag(
          "release_notifications",
          FlagType.RELEASE,
          false,
          "ouracademy/srtomy-api#249",
          LocalDate.of(2027, 4, 30),
          "ouracademy/srtomy-api#260");

  /**
   * A church with a single location is that location (ouracademy/srtomy-ui#308, ADR 0016); the same
   * key in every repo that reads it. Off: no location count, and deleting a person from a location
   * only removes them from it.
   */
  public static final FeatureFlag SINGLE_LOCATION =
      new FeatureFlag(
          "release_single_location",
          FlagType.RELEASE,
          false,
          "ouracademy/srtomy-ui#308",
          LocalDate.of(2027, 4, 30),
          "ouracademy/srtomy-api#261, ouracademy/srtomy-ui#319");

  /**
   * The schedule of a node is built from its regular meetings (ouracademy/srtomy-ui#309, ADR 0017).
   * Off: the free-text {@code schedule} is stored and returned, meetings cannot be marked and
   * {@code /organizations/{id}/schedule} answers 404.
   */
  public static final FeatureFlag MEETING_SCHEDULE =
      new FeatureFlag(
          "release_meeting_schedule",
          FlagType.RELEASE,
          false,
          "ouracademy/srtomy-ui#309",
          LocalDate.of(2027, 4, 30),
          "ouracademy/srtomy-api#262, ouracademy/srtomy-ui#320");

  /** Every flag of the API. */
  public static final List<FeatureFlag> ALL =
      List.of(PLANS_AND_PAYMENTS, NOTIFICATIONS, SINGLE_LOCATION, MEETING_SCHEDULE);

  private FeatureFlagRegistry() {}
}
