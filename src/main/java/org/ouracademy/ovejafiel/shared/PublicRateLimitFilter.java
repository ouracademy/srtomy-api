package org.ouracademy.ovejafiel.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Limits how often one IP may call the endpoints anyone can call without signing in and that write
 * something (signing up to an event, cancelling it, marking attendance with the QR, the complaints
 * book), so nobody can flood them. Over the limit the answer is 429 with {@code Retry-After}. The
 * endpoints with a session are not limited: only the paths of {@link #LIMITED} are looked at.
 * Attendance counts apart, with its own higher limit ({@link PublicRateLimitConfig}).
 *
 * <p>Behind the flag {@code release_plans_and_payments}: off, nothing is counted or limited.
 *
 * <p>The IP is the last address of {@code X-Forwarded-For}: the one Google's front end added in
 * Cloud Run, which the caller cannot choose (the ones before it can be anything). An IPv6 address
 * counts as its {@code /64}, the block one caller usually holds and can rotate through.
 */
@Slf4j
class PublicRateLimitFilter extends OncePerRequestFilter {

  private static final PathPatternParser PARSER = new PathPatternParser();

  /** Which bucket a call counts in. */
  enum Bucket {
    WRITES,
    ATTENDANCE
  }

  /** What is limited: method, path and the bucket it counts in. */
  record Limited(HttpMethod method, PathPattern path, Bucket bucket) {
    boolean matches(HttpServletRequest request) {
      var context = request.getContextPath();
      var uri = request.getRequestURI();
      var local = context.isEmpty() ? uri : uri.substring(context.length());
      return method.matches(request.getMethod()) && path.matches(PathContainer.parsePath(local));
    }
  }

  static final List<Limited> LIMITED =
      List.of(
          limited(HttpMethod.POST, "/v1/public/events/*/registrations", Bucket.WRITES),
          limited(HttpMethod.DELETE, "/v1/public/registrations/*", Bucket.WRITES),
          limited(HttpMethod.POST, "/v1/public/attendance/*", Bucket.ATTENDANCE),
          limited(HttpMethod.POST, "/v1/complaints", Bucket.WRITES));

  private static Limited limited(HttpMethod method, String path, Bucket bucket) {
    return new Limited(method, PARSER.parse(path), bucket);
  }

  private final PublicRateLimiter writes;
  private final PublicRateLimiter attendance;
  private final FeatureFlags flags;
  private final CorsConfiguration cors;

  PublicRateLimitFilter(
      PublicRateLimiter writes,
      PublicRateLimiter attendance,
      FeatureFlags flags,
      String corsOrigin) {
    this.writes = writes;
    this.attendance = attendance;
    this.flags = flags;
    this.cors = new CorsConfiguration().applyPermitDefaultValues();
    this.cors.setAllowedOrigins(List.of(corsOrigin));
    this.cors.addExposedHeader(HttpHeaders.RETRY_AFTER);
  }

  private static Optional<Limited> find(HttpServletRequest request) {
    return LIMITED.stream().filter(limited -> limited.matches(request)).findFirst();
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return find(request).isEmpty() || !flags.isEnabled(FeatureFlagRegistry.PLANS_AND_PAYMENTS);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Optional<Duration> wait;
    try {
      var bucket = find(request).orElseThrow().bucket();
      var limiter = bucket == Bucket.ATTENDANCE ? attendance : writes;
      wait = limiter.tryAcquire(bucket + " " + key(clientIp(request)));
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
    // This answer never reaches Spring MVC, so it needs its CORS headers here: without them the
    // browser hides the 429 from the web.
    if (!new DefaultCorsProcessor().processRequest(cors, request, response)) {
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

  /** The address, or its {@code /64} block when it is IPv6. */
  static String key(String ip) {
    try {
      // Reads a literal address only: it never asks the DNS.
      var address = InetAddress.ofLiteral(ip);
      if (address instanceof Inet6Address) {
        return HexFormat.of().formatHex(address.getAddress(), 0, 8) + "/64";
      }
      return address.getHostAddress();
    } catch (IllegalArgumentException e) {
      return ip;
    }
  }
}
