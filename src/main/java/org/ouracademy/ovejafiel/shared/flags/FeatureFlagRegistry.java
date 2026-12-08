package org.ouracademy.ovejafiel.shared.flags;

import java.util.List;

/**
 * The only place where a feature flag is declared. {@code FeatureFlagRegistryTests} runs in {@code
 * ./mvnw verify} and fails on an entry that breaks the rules (see docs/code-style.md, "Feature
 * flags").
 */
public final class FeatureFlagRegistry {

  /** Every flag of the API; empty until the first one is declared. */
  public static final List<FeatureFlag> ALL = List.of();

  private FeatureFlagRegistry() {}
}
