package org.ouracademy.ovejafiel.shared.flags;

import static org.assertj.core.api.Assertions.assertThat;

import com.posthog.server.PostHog;
import com.posthog.server.PostHogConfig;
import com.posthog.server.PostHogInterface;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The PostHog server SDK (ADR 0003 of the studio, ouracademy/srtomy-studio#44) runs inside a Spring
 * Boot context on this Spring Boot and Java version: its Kotlin and OkHttp dependencies resolve, a
 * client is built from configuration, and the context shuts it down. No request is sent: nothing
 * here reads a flag or captures an event, and the host is a local address that nothing listens on.
 */
class PostHogSdkCompatibilityTests {

  @Test
  void theContextLoadsWithAClientBuiltByTheSdkAndClosesIt() {
    new ApplicationContextRunner()
        .withUserConfiguration(ClientConfiguration.class)
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertThat(context.getBean(PostHogInterface.class)).isInstanceOf(PostHog.class);
            });
  }

  @Configuration
  static class ClientConfiguration {
    @Bean(destroyMethod = "close")
    PostHogInterface client() {
      return PostHog.Companion.with(
          new PostHogConfig.Builder("phc_test_token")
              .host("http://127.0.0.1:1")
              .preloadFeatureFlags(false)
              .remoteConfig(false)
              .sendFeatureFlagEvent(false)
              .build());
    }
  }
}
