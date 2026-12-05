package org.ouracademy.ovejafiel.shared;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.logs.Logger;
import io.opentelemetry.api.logs.Severity;

/** Emits the small, purpose-written set of application logs exported to PostHog. */
public final class PostHogLogEmitter {

  private final Logger logger;

  PostHogLogEmitter(Logger logger) {
    this.logger = logger;
  }

  public void info(String message, String action) {
    logger
        .logRecordBuilder()
        .setSeverity(Severity.INFO)
        .setBody(message)
        .setAttribute(AttributeKey.stringKey("action"), action)
        .emit();
  }
}
