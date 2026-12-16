package org.ouracademy.ovejafiel.shared.flags;

import com.posthog.server.PostHog;
import com.posthog.server.PostHogConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Flags come from PostHog only when {@code posthog.project-token} and {@code posthog.host} are both
 * set (ADR 0003 of the studio); otherwise every flag answers its default and no PostHog client is
 * built, so nothing is called. {@code @ConditionalOnMissingBean} so tests can supply their own
 * {@link FeatureFlags}.
 */
@Configuration
public class FeatureFlagsConfig {

  @Bean
  @ConditionalOnMissingBean(FeatureFlags.class)
  FeatureFlags featureFlags(
      @Value("${posthog.project-token:}") String projectToken,
      @Value("${posthog.host:}") String host) {
    if (projectToken.isBlank() || host.isBlank()) {
      return new DefaultFeatureFlags();
    }
    // Only flag reads: no preload, no remote config, no "flag called" event, and no personal API
    // key, which is for local evaluation only. The SDK's own cache is cut to 1 ms: the one cache is
    // PostHogFeatureFlags', so that its time is the time a switch-off takes to arrive.
    var client =
        PostHog.Companion.with(
            new PostHogConfig.Builder(projectToken)
                .host(host)
                .preloadFeatureFlags(false)
                .remoteConfig(false)
                .sendFeatureFlagEvent(false)
                .featureFlagCacheMaxAgeMs(1)
                .localEvaluation(false)
                .build());
    return new PostHogFeatureFlags(client);
  }
}
