package org.ouracademy.ovejafiel.person.controller.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.ouracademy.ovejafiel.shared.Story;

@Story(value = "Personas › Teléfono", issue = 166)
class CreatePersonRequestTests {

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

  /** Creating and editing a person share the same body. */
  static Stream<CreatePersonRequest> requests() {
    return Stream.of(new CreatePersonRequest(), new UpdatePersonRequest());
  }

  @ParameterizedTest
  @MethodSource("requests")
  @DisplayName("al crear o editar una persona, un teléfono sin código de país se rechaza")
  void rejectsAPhoneThatIsNotInternational(CreatePersonRequest request) {
    request.setPhoneNumber("987654321");

    assertThat(phoneViolations(request)).hasSize(1);
  }

  @ParameterizedTest
  @MethodSource("requests")
  @DisplayName("al crear o editar una persona, un teléfono con código de país se acepta")
  void acceptsAnInternationalPhone(CreatePersonRequest request) {
    request.setPhoneNumber("+51 987 654 321");

    assertThat(phoneViolations(request)).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("requests")
  @DisplayName(
      "al crear o editar una persona, el código de país solo, que el portal envía si no se escribió"
          + " un número, se guarda como sin teléfono")
  void keepsALoneCountryCodeAsNoPhone(CreatePersonRequest request) {
    request.setPhoneNumber("+51");

    assertThat(request.getPhoneNumber()).isNull();
    assertThat(phoneViolations(request)).isEmpty();
  }

  private static Set<ConstraintViolation<CreatePersonRequest>> phoneViolations(
      CreatePersonRequest request) {
    return validator.validateProperty(request, "phoneNumber");
  }
}
