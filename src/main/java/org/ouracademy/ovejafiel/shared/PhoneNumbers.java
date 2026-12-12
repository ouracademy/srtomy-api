package org.ouracademy.ovejafiel.shared;

import java.util.regex.Pattern;

/** What a request body does with a phone before it is validated as a {@link PhoneNumber}. */
public final class PhoneNumbers {

  private static final Pattern LONE_COUNTRY_CODE = Pattern.compile("^\\+\\d{1,3}$");

  private PhoneNumbers() {}

  /**
   * {@code null} for a country code alone ({@code +51}), the phone as sent otherwise. srtomy-ui's
   * person and location forms start their phone field with {@code +51} and send it as it is when
   * nothing was typed, so a lone code means "no phone", not a phone that is too short (#166).
   */
  public static String orNone(String phone) {
    return phone != null && LONE_COUNTRY_CODE.matcher(phone).matches() ? null : phone;
  }
}
