package org.ouracademy.ovejafiel.shared.flags;

/** Answers every flag with its default (off), until a real provider is connected. */
class DefaultFeatureFlags implements FeatureFlags {

  @Override
  public boolean isEnabled(String key, boolean defaultValue) {
    return defaultValue;
  }
}
