package org.ouracademy.ovejafiel.shared;

import io.opentelemetry.exporter.otlp.logs.OtlpHttpLogRecordExporter;
import io.opentelemetry.sdk.logs.SdkLoggerProvider;
import io.opentelemetry.sdk.logs.export.BatchLogRecordProcessor;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configures the isolated OpenTelemetry logger that exports only PostHog log lines. */
@Configuration
class PostHogLogConfiguration {

  private static final Logger log = LoggerFactory.getLogger(PostHogLogConfiguration.class);

  private SdkLoggerProvider loggerProvider;

  @Bean
  PostHogLogEmitter posthogLogEmitter(
      @Value("${posthog.project-token:}") String projectToken,
      @Value("${posthog.host:}") String host) {
    if (projectToken.isBlank() || host.isBlank()) {
      return null;
    }

    var exporter =
        OtlpHttpLogRecordExporter.builder()
            .setEndpoint(host.replaceAll("/+$", "") + "/i/v1/logs")
            .addHeader("Authorization", "Bearer " + projectToken)
            .build();
    var provider =
        SdkLoggerProvider.builder()
            .addLogRecordProcessor(BatchLogRecordProcessor.builder(exporter).build())
            .build();
    loggerProvider = provider;
    return new PostHogLogEmitter(provider.get("ovejafiel.posthog.logs"));
  }

  @PreDestroy
  void shutdown() {
    if (loggerProvider == null) {
      return;
    }
    try {
      loggerProvider.close();
    } catch (RuntimeException exception) {
      log.warn("PostHog log exporter did not shut down cleanly", exception);
    }
  }
}
