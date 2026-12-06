package org.ouracademy.ovejafiel.shared.flags;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class FeatureFlagsTests {

  private static final FeatureFlag FLAG =
      new FeatureFlag("ops_disable_example", FlagType.OPS, false, "#1", null, null);

  /** Behaviour that exists only for this test: its text changes with a flag. */
  private static String banner(FeatureFlags flags) {
    return flags.isEnabled(FLAG) ? "maintenance" : "normal";
  }

  @Test
  void theBehaviourChangesWhenTheFlagIsTurnedOnAndOff() {
    var flags = new InMemoryFeatureFlags();

    assertThat(banner(flags)).isEqualTo("normal");
    flags.set(FLAG.key(), true);
    assertThat(banner(flags)).isEqualTo("maintenance");
    flags.set(FLAG.key(), false);
    assertThat(banner(flags)).isEqualTo("normal");
  }

  @Test
  void theRealImplementationAnswersWithTheDefault() {
    var flags = new DefaultFeatureFlags();

    assertThat(flags.isEnabled("anything", false)).isFalse();
    assertThat(flags.isEnabled("anything", true)).isTrue();
    assertThat(flags.isEnabled(FLAG)).isFalse();
  }

  @Test
  void theConfigurationProvidesTheDefaultImplementation() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(FeatureFlagsConfig.class))
        .run(
            context ->
                assertThat(context.getBean(FeatureFlags.class))
                    .isInstanceOf(DefaultFeatureFlags.class));
  }

  @Test
  void aTestCanReplaceTheBean() {
    new ApplicationContextRunner()
        .withUserConfiguration(Replacement.class)
        .withConfiguration(AutoConfigurations.of(FeatureFlagsConfig.class))
        .run(
            context ->
                assertThat(context.getBean(FeatureFlags.class))
                    .isInstanceOf(InMemoryFeatureFlags.class));
  }

  @Configuration
  static class Replacement {
    @Bean
    FeatureFlags flags() {
      return new InMemoryFeatureFlags();
    }
  }
}
