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
 * all, with single spaces or dashes allowed between digits ({@code +51 987 654 321}). It is stored
 * as received, not normalised (#166).
 *
 * <p>Optional: {@code null} and an empty string mean "no phone". A country code alone is too short
 * to be a phone; the request bodies turn it into "no phone" first with {@link PhoneNumbers#orNone},
 * because srtomy-ui's forms send it when nothing was typed.
 */
@Documented
@Pattern(regexp = PhoneNumber.REGEX)
@ReportAsSingleViolation
@Constraint(validatedBy = {})
@Target({FIELD, METHOD, PARAMETER, ANNOTATION_TYPE})
@Retention(RUNTIME)
public @interface PhoneNumber {

  /** Empty, or {@code +} and 8 to 15 digits with single separators. */
  String REGEX = "^(|\\+\\d(?:[ -]?\\d){7,14})$";

  String message() default "Debe ser un teléfono con código de país, por ejemplo +51 987 654 321";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
