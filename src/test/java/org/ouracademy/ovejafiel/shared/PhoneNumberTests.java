package org.ouracademy.ovejafiel.shared;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneNumberTests {

  record Contact(@PhoneNumber String phoneNumber) {}

  static ValidatorFactory factory;
  static Validator validator;

  @BeforeAll
  static void createValidator() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void closeValidator() {
    factory.close();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "+51987654321",
        "+51 987 654 321",
        "+51-987-654-321",
        "+5712345678", // 10 digits
        "+12345678", // the shortest: 8 digits
        "+123456789012345", // the longest: 15 digits
        // Only a country code: the UI's phone field sends it when nothing was typed.
        "+51",
        "+57",
        "+1"
      })
  void acceptsAnInternationalNumberOrNone(String phone) {
    assertThat(validator.validate(new Contact(phone))).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "987654321", // no +
        "51987654321",
        "+51abc",
        "+51 98765432a",
        "+1234567", // 7 digits
        "+1234567890123456", // 16 digits
        "+",
        " ",
        "+51  987654321", // two separators in a row
        "+51 987 654 321 ", // trailing space
        " +51987654321",
        "+51987654321-",
        "+ 51987654321",
        "+(51) 987654321"
      })
  void rejectsAnythingElse(String phone) {
    var violations = validator.validate(new Contact(phone));

    assertThat(violations).hasSize(1);
    var violation = violations.iterator().next();
    assertThat(violation.getPropertyPath()).hasToString("phoneNumber");
    assertThat(violation.getMessage()).contains("+51 987 654 321");
  }
}
