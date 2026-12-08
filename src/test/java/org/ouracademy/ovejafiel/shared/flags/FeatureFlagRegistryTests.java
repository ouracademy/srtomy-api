package org.ouracademy.ovejafiel.shared.flags;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class FeatureFlagRegistryTests {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

  private static final FeatureFlag RELEASE =
      new FeatureFlag(
          "release_example", FlagType.RELEASE, false, "#1", LocalDate.of(2027, 1, 1), "#2");

  @Test
  void theRealRegistryIsValid() {
    assertThat(FeatureFlagRegistryCheck.problems(FeatureFlagRegistry.ALL, LocalDate.now()))
        .isEmpty();
  }

  @Test
  void aValidRegistryPasses() {
    var ops = new FeatureFlag("ops_disable_example", FlagType.OPS, false, "#3", null, null);
    var experiment =
        new FeatureFlag("experiment_example", FlagType.EXPERIMENT, false, "#4", null, null);

    assertThat(FeatureFlagRegistryCheck.problems(List.of(RELEASE, ops, experiment), TODAY))
        .isEmpty();
  }

  @Test
  void aMissingDefaultFails() {
    var flag = new FeatureFlag("ops_disable_example", FlagType.OPS, null, "#3", null, null);

    assertThat(FeatureFlagRegistryCheck.problems(List.of(flag), TODAY))
        .containsExactly("ops_disable_example: missing default");
  }

  @Test
  void aDefaultThatIsOnFails() {
    var flag = new FeatureFlag("ops_disable_example", FlagType.OPS, true, "#3", null, null);

    assertThat(FeatureFlagRegistryCheck.problems(List.of(flag), TODAY))
        .containsExactly("ops_disable_example: default must be off (false)");
  }

  @Test
  void aMissingTicketFails() {
    var flag = new FeatureFlag("ops_disable_example", FlagType.OPS, false, " ", null, null);

    assertThat(FeatureFlagRegistryCheck.problems(List.of(flag), TODAY))
        .containsExactly("ops_disable_example: missing ticket");
  }

  @Test
  void anExpiredReleaseFlagFails() {
    var flag =
        new FeatureFlag(
            "release_example", FlagType.RELEASE, false, "#1", LocalDate.of(2026, 12, 5), "#2");

    assertThat(FeatureFlagRegistryCheck.problems(List.of(flag), TODAY))
        .containsExactly("release_example: release flag expired on 2026-12-05");
  }

  @Test
  void aReleaseFlagExpiringTodayStillPasses() {
    var flag = new FeatureFlag("release_example", FlagType.RELEASE, false, "#1", TODAY, "#2");

    assertThat(FeatureFlagRegistryCheck.problems(List.of(flag), TODAY)).isEmpty();
  }

  @Test
  void aReleaseFlagNeedsItsExpirationAndCleanupTicket() {
    var flag = new FeatureFlag("release_example", FlagType.RELEASE, false, "#1", null, null);

    assertThat(FeatureFlagRegistryCheck.problems(List.of(flag), TODAY))
        .containsExactly(
            "release_example: release flag is missing its expiration date",
            "release_example: release flag is missing its cleanup ticket");
  }

  @Test
  void aBadKeyFails() {
    assertThat(problemsOf("Ops_Disable")).anyMatch(p -> p.startsWith("Ops_Disable: key must be"));
    assertThat(problemsOf("ops")).anyMatch(p -> p.startsWith("ops: key must be"));
    assertThat(problemsOf(null)).anyMatch(p -> p.startsWith("null: key must be"));
  }

  @Test
  void aKeyMustStartWithItsType() {
    assertThat(problemsOf("release_x"))
        .containsExactly("release_x: key must start with its type (ops_)");
  }

  private static List<String> problemsOf(String key) {
    var flag = new FeatureFlag(key, FlagType.OPS, false, "#3", null, null);
    return FeatureFlagRegistryCheck.problems(List.of(flag), TODAY);
  }

  @Test
  void aMissingTypeFails() {
    var flag = new FeatureFlag("ops_disable_example", null, false, "#3", null, null);

    assertThat(FeatureFlagRegistryCheck.problems(List.of(flag), TODAY))
        .containsExactly("ops_disable_example: missing type");
  }
}
