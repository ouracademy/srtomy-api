package org.ouracademy.ovejafiel.shared.flags;

/** Reads feature flags. Flags are global: there is no per-user or per-church evaluation. */
public interface FeatureFlags {

  /** Whether the flag {@code key} is on; {@code defaultValue} when nothing says otherwise. */
  boolean isEnabled(String key, boolean defaultValue);

  /** Whether a registered flag is on; falls back to its declared default. */
  default boolean isEnabled(FeatureFlag flag) {
    return isEnabled(flag.key(), flag.defaultValue());
  }
}
