package org.ouracademy.ovejafiel.shared;

import static java.lang.annotation.ElementType.ANNOTATION_TYPE;
import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

/**
 * A phone in international format: {@code +}, the country code and the number, 8 to 15 digits in
 * all, with single spaces or dashes allowed between digits ({@code +51 987 654 321}, the way
 * srtomy-ui's phone field sends it). It is stored as received, not normalised (#166).
 *
 * <p>Optional: {@code null}, an empty string and a bare country code ({@code +51}) mean "no phone".
 * The bare code is accepted because srtomy-ui's phone field starts with one and sends it when
 * nothing was typed; rejecting it would break creating a person or a location without a phone.
 */
@Documented
@Pattern(regexp = PhoneNumber.REGEX)
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
public @interface PhoneNumber {

  /** Empty, a bare country code, or {@code +} and 8 to 15 digits with single separators. */
  String REGEX = "^(|\\+\\d{1,3}|\\+\\d(?:[ -]?\\d){7,14})$";

  String message() default "Debe ser un teléfono con código de país, por ejemplo +51 987 654 321";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
