package org.ouracademy.ovejafiel.person.query;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.domain.Person;

/**
 * A person as exposed outside the module (never the JPA entity). {@code name} is the full name;
 * {@code deleted} says they were removed from the church.
 */
public record FindPersonResult(
    PartyId id,
    String name,
    String firstName,
    String lastName,
    String description,
    String phoneNumber,
    String email,
    String address,
    Integer age,
    LocalDate birthdate,
    Boolean hasBeenBaptized,
    boolean whatsappConsent,
    LocalDateTime createDate,
    LocalDateTime lastModifiedDate,
    boolean deleted) {

  public static FindPersonResult from(Person person) {
    return new FindPersonResult(
        person.getId(),
        person.getName(),
        person.getFirstName(),
        person.getLastName(),
        person.getDescription(),
        person.getPhoneNumber(),
        person.getEmail(),
        person.getAddress(),
        person.getAge(),
        person.getBirthdate(),
        person.getHasBeenBaptized(),
        person.isWhatsappConsent(),
        person.getCreateDate(),
        person.getLastModifiedDate(),
        person.getDeletedTime() != null);
  }
}
