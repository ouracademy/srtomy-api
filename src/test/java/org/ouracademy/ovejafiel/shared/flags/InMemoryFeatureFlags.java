package org.ouracademy.ovejafiel.shared.flags;

import java.util.HashMap;
import java.util.Map;

/** Test double: any flag can be turned on or off; the rest answer with their default. */
public class InMemoryFeatureFlags implements FeatureFlags {

  private final Map<String, Boolean> values = new HashMap<>();

  public void set(String key, boolean value) {
    values.put(key, value);
  }

  @Override
  public boolean isEnabled(String key, boolean defaultValue) {
    return values.getOrDefault(key, defaultValue);
  }
}
