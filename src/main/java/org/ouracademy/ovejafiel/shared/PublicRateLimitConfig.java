package org.ouracademy.ovejafiel.shared;

import java.time.Clock;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The rate per IP of the public endpoints ({@link PublicRateLimitFilter}): {@code
 * rate-limit.public.per-minute} calls a minute, 30 by default.
 */
@Configuration
class PublicRateLimitConfig {

  @Bean
  FilterRegistrationBean<PublicRateLimitFilter> publicRateLimitFilter(
      JdbcTemplate jdbc,
      FeatureFlags flags,
      @Value("${rate-limit.public.per-minute:30}") int perMinute) {
    var limiter = new PublicRateLimiter(jdbc, perMinute, Clock.systemUTC());
    var registration = new FilterRegistrationBean<>(new PublicRateLimitFilter(limiter, flags));
    // Before Spring Security: a flood is refused without checking anything else.
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
    return registration;
  }
}
