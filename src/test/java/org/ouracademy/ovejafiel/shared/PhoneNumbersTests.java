package org.ouracademy.ovejafiel.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PhoneNumbersTests {

  @ParameterizedTest
  @ValueSource(strings = {"+51", "+57", "+1", "+999"})
  void aLoneCountryCodeIsNoPhone(String phone) {
    assertThat(PhoneNumbers.orNone(phone)).isNull();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"+51987654321", "+51 987 654 321", "+5199", "987654321", "+51 "})
  void anythingElseIsKeptAsSent(String phone) {
    assertThat(PhoneNumbers.orNone(phone)).isEqualTo(phone);
  }
}
