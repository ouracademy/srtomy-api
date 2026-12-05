package org.ouracademy.ovejafiel.shared;

import com.posthog.server.PostHog;
import com.posthog.server.PostHogConfig;
import com.posthog.server.PostHogInterface;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** Configures the one PostHog client used by this server process. */
@Configuration
class PostHogConfiguration {

  private static final Logger log = LoggerFactory.getLogger(PostHogConfiguration.class);

  private PostHogInterface client;

  @Bean
  PostHogInterface posthog(
      @Value("${posthog.project-token:}") String projectToken,
      @Value("${posthog.host:}") String host,
      Environment environment) {
    if (projectToken.isBlank()) {
      warnWhenNotProduction(environment, "POSTHOG_PROJECT_TOKEN");
      return null;
    }
    if (host.isBlank()) {
      warnWhenNotProduction(environment, "POSTHOG_HOST");
      return null;
    }

    client = PostHog.with(PostHogConfig.builder(projectToken).host(host).build());
    return client;
  }

  @PreDestroy
  void shutdown() {
    if (client == null) {
      return;
    }
    try {
      client.flush();
      client.close();
    } catch (RuntimeException exception) {
      log.warn("PostHog client did not shut down cleanly", exception);
    }
  }

  private void warnWhenNotProduction(Environment environment, String variable) {
    if (!environment.matchesProfiles("prod")) {
      log.warn(
          "{} variable required by PostHog is missing or un-configured, this causes events to "
              + "be silently missed. This error stops appearing once {} is configured",
          variable,
          variable);
    }
  }
}
