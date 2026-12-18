package org.ouracademy.ovejafiel.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Limits how often one IP may call the endpoints anyone can call without signing in and that write
 * something (signing up to an event, cancelling it, marking attendance with the QR, the complaints
 * book), so nobody can flood them. Over the limit the answer is 429 with {@code Retry-After}. The
 * endpoints with a session are not limited: only the paths of {@link #LIMITED} are looked at.
 *
 * <p>Behind the flag {@code release_plans_and_payments}: off, nothing is counted or limited.
 *
 * <p>The IP is the last address of {@code X-Forwarded-For}: the one Google's front end added in
 * Cloud Run, which the caller cannot choose (the ones before it can be anything).
 */
@Slf4j
class PublicRateLimitFilter extends OncePerRequestFilter {

  private static final PathPatternParser PARSER = new PathPatternParser();

  /** What is limited: method and path. */
  record Limited(HttpMethod method, PathPattern path) {
    boolean matches(HttpServletRequest request) {
      var context = request.getContextPath();
      var uri = request.getRequestURI();
      var local = context.isEmpty() ? uri : uri.substring(context.length());
      return method.matches(request.getMethod()) && path.matches(PathContainer.parsePath(local));
    }
  }

  static final List<Limited> LIMITED =
      List.of(
          new Limited(HttpMethod.POST, PARSER.parse("/v1/public/events/*/registrations")),
          new Limited(HttpMethod.DELETE, PARSER.parse("/v1/public/registrations/*")),
          new Limited(HttpMethod.POST, PARSER.parse("/v1/public/attendance/*")),
          new Limited(HttpMethod.POST, PARSER.parse("/v1/complaints")));

  private final PublicRateLimiter limiter;
  private final FeatureFlags flags;

  PublicRateLimitFilter(PublicRateLimiter limiter, FeatureFlags flags) {
    this.limiter = limiter;
    this.flags = flags;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return LIMITED.stream().noneMatch(limited -> limited.matches(request))
        || !flags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    java.util.Optional<java.time.Duration> wait;
    try {
      wait = limiter.tryAcquire(clientIp(request));
    } catch (RuntimeException e) {
      // A failing limiter must not take the public pages down with it.
      log.warn("Rate limiter unavailable; letting the request through", e);
      chain.doFilter(request, response);
      return;
    }
    if (wait.isEmpty()) {
      chain.doFilter(request, response);
      return;
    }
    // Rounded up, and never more than the minute it counts.
    var seconds = Math.min(60, Math.max(1, (wait.get().toMillis() + 999) / 1000));
    response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
    response.setHeader("Retry-After", String.valueOf(seconds));
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    response.setCharacterEncoding("UTF-8");
    response
        .getWriter()
        .write(
            "{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,"
                + "\"code\":\"rate.limit\",\"detail\":\"Demasiados intentos seguidos. Espera "
                + seconds
                + " segundos e inténtalo de nuevo.\"}");
  }

  static String clientIp(HttpServletRequest request) {
    var forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      var parts = forwarded.split(",");
      var last = parts[parts.length - 1].trim();
      if (!last.isEmpty()) {
        return last;
      }
    }
    return request.getRemoteAddr();
  }
}
