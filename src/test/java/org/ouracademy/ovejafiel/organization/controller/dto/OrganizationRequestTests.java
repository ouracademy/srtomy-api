package org.ouracademy.ovejafiel.organization.controller.dto;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.ouracademy.ovejafiel.organization.controller.dto.CreateChurchRequest.CreatorRequest;
import org.ouracademy.ovejafiel.organization.controller.dto.CreateChurchRequest.LocationInfoRequest;
import org.ouracademy.ovejafiel.shared.Story;

@Story(value = "Iglesia › Teléfono", issue = 166)
class OrganizationRequestTests {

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

  /** Every body that edits or creates a node below the church carries its phone. */
  static Stream<OrganizationRequest> nodeRequests() {
    return Stream.of(
        new OrganizationRequest(),
        new CreateLocationRequest(),
        new LocationChildRequest(),
        new UpdateLocationChildRequest());
  }

  @ParameterizedTest
  @MethodSource("nodeRequests")
  @DisplayName(
      "al crear o editar una sede, un grupo o un ministerio, un teléfono que no es internacional se rechaza")
  void rejectsANodePhoneThatIsNotInternational(OrganizationRequest request) {
    request.setPhoneNumber("987654321");

    assertThat(validator.validateProperty(request, "phoneNumber")).hasSize(1);
  }

  @ParameterizedTest
  @MethodSource("nodeRequests")
  @DisplayName(
      "al crear o editar una sede, un grupo o un ministerio, un teléfono con código de país se acepta")
  void acceptsAnInternationalNodePhone(OrganizationRequest request) {
    request.setPhoneNumber("+51 987 654 321");

    assertThat(validator.validateProperty(request, "phoneNumber")).isEmpty();
  }

  @Test
  @DisplayName("al crear una iglesia, su teléfono y el de su sede deben ser internacionales")
  void rejectsChurchAndLocationPhonesThatAreNotInternational() {
    var request = church("987654321", "+51abc");

    assertThat(validator.validate(request))
        .extracting(violation -> violation.getPropertyPath().toString())
        .containsExactlyInAnyOrder("phoneNumber", "location.phoneNumber");
  }

  @Test
  @DisplayName("al crear una iglesia, teléfonos con código de país o vacíos se aceptan")
  void acceptsInternationalOrMissingChurchPhones() {
    assertThat(validator.validate(church("+51 987 654 321", null))).isEmpty();
    assertThat(validator.validate(church("", "+51987654321"))).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("nodeRequests")
  @DisplayName(
      "al crear o editar una sede, un grupo o un ministerio, el código de país solo se guarda como"
          + " sin teléfono")
  void keepsALoneCountryCodeAsNoNodePhone(OrganizationRequest request) {
    request.setPhoneNumber("+51");

    assertThat(request.getPhoneNumber()).isNull();
    assertThat(validator.validateProperty(request, "phoneNumber")).isEmpty();
  }

  @Test
  @DisplayName(
      "al crear una iglesia, el código de país solo, en su teléfono o en el de su sede, se guarda"
          + " como sin teléfono")
  void keepsALoneCountryCodeAsNoChurchPhone() {
    var request = church("+57", "+51");

    assertThat(request.phoneNumber()).isNull();
    assertThat(request.location().phoneNumber()).isNull();
    assertThat(validator.validate(request)).isEmpty();
  }

  private static CreateChurchRequest church(String churchPhone, String locationPhone) {
    return new CreateChurchRequest(
        "Church",
        null,
        null,
        churchPhone,
        null,
        new LocationInfoRequest("Sede", null, null, locationPhone, null),
        null,
        new CreatorRequest("Ana", "Diaz", null));
  }
}
