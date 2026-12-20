package org.ouracademy.ovejafiel.shared;

import io.github.bucket4j.TimeMeter;
import javax.sql.DataSource;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * The rate per IP of the public endpoints ({@link PublicRateLimitFilter}): {@code
 * rate-limit.public.per-minute} calls a minute, 30 by default, and {@code
 * rate-limit.public.attendance-per-minute}, 300 by default, to mark attendance: a whole
 * congregation scans the QR at once from the same Wi-Fi.
 */
@Configuration
class PublicRateLimitConfig {

  @Bean
  FilterRegistrationBean<PublicRateLimitFilter> publicRateLimitFilter(
      DataSource dataSource,
      FeatureFlags flags,
      @Value("${cors_origin}") String corsOrigin,
      @Value("${rate-limit.public.per-minute:30}") int perMinute,
      @Value("${rate-limit.public.attendance-per-minute:300}") int attendancePerMinute) {
    var filter =
        new PublicRateLimitFilter(
            new PublicRateLimiter(dataSource, perMinute, TimeMeter.SYSTEM_MILLISECONDS),
            new PublicRateLimiter(dataSource, attendancePerMinute, TimeMeter.SYSTEM_MILLISECONDS),
            flags,
            corsOrigin);
    var registration = new FilterRegistrationBean<>(filter);
    // Before Spring Security: a flood is refused without checking anything else.
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
    return registration;
  }
}
