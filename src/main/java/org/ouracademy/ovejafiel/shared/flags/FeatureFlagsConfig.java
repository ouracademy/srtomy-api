package org.ouracademy.ovejafiel.shared.flags;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Today every flag answers with its default. {@code @ConditionalOnMissingBean} so tests (and the
 * future provider) can supply their own {@link FeatureFlags}.
 */
@Configuration
public class FeatureFlagsConfig {

  @Bean
  @ConditionalOnMissingBean(FeatureFlags.class)
  FeatureFlags featureFlags() {
    return new DefaultFeatureFlags();
  }
}
