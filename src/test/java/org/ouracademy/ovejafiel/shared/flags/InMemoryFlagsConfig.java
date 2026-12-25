package org.ouracademy.ovejafiel.shared.flags;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Swaps the flags for {@link InMemoryFeatureFlags}. Integration tests that import the same
 * configurations share one context, and so one set of database connections: the flags stay as the
 * last test left them, so each test sets the ones it depends on.
 */
@TestConfiguration
public class InMemoryFlagsConfig {
  @Bean
  @Primary
  InMemoryFeatureFlags inMemoryFeatureFlags() {
    return new InMemoryFeatureFlags();
  }
}
