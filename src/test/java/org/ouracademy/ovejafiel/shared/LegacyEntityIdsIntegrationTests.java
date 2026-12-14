package org.ouracademy.ovejafiel.shared;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.accountability.domain.MemberStateEvent;
import org.ouracademy.ovejafiel.accountability.domain.MemberStateEventId;
import org.ouracademy.ovejafiel.event.EventFixtures;
import org.ouracademy.ovejafiel.event.domain.CheckInSource;
import org.ouracademy.ovejafiel.event.domain.Event;
import org.ouracademy.ovejafiel.event.domain.EventId;
import org.ouracademy.ovejafiel.event.domain.EventNotice;
import org.ouracademy.ovejafiel.event.domain.EventNoticeId;
import org.ouracademy.ovejafiel.event.domain.EventRegistration;
import org.ouracademy.ovejafiel.event.domain.NoticeKind;
import org.ouracademy.ovejafiel.event.domain.RegistrationStatus;
import org.ouracademy.ovejafiel.event.domain.SubEventCheckIn;
import org.ouracademy.ovejafiel.event.domain.SubEventCheckInId;
import org.ouracademy.ovejafiel.organization.OrganizationFixtures;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.PersonFixtures;
import org.ouracademy.ovejafiel.person.domain.Person;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rows stored before these entities had typed ids got a UUIDv4 from {@code UUID.randomUUID()}; they
 * stay as they are (no data migration), so the typed ids must still load them.
 */
@SpringBootTest(classes = OvejafielApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestSecurityConfig.class)
@Transactional
class LegacyEntityIdsIntegrationTests {

  @Autowired EntityManager entityManager;
  @Autowired JdbcTemplate jdbc;

  Organization church;
  Person person;
  Event event;
  EventRegistration registration;

  @BeforeEach
  void setUp() {
    church =
        OrganizationFixtures.organization(PartyId.generate(), "Iglesia", Organization.Type.CHURCH);
    person = PersonFixtures.person(PartyId.generate(), "Lu", "Mora");
    event = EventFixtures.singleEvent(EventId.generate(), "Culto", church, List.of());
    var ticket = EventFixtures.ticket(event, "General", 5);
    registration =
        EventFixtures.registration(event, ticket, "lu@x.org", RegistrationStatus.CONFIRMED);
    entityManager.persist(church);
    entityManager.persist(person);
    entityManager.persist(event);
    entityManager.persist(ticket);
    entityManager.persist(registration);
    entityManager.flush();
  }

  @Test
  void loadsAMemberStateEventStoredWithAUuidV4() {
    var legacy = UUID.randomUUID();
    jdbc.update(
        "insert into member_state_event (id, person_id, organization_id, to_state) values (?, ?, ?, ?)",
        legacy,
        person.getId().value(),
        church.getId().value(),
        "Visitor");
    entityManager.clear();

    var found = entityManager.find(MemberStateEvent.class, new MemberStateEventId(legacy));

    assertThat(found.getId().value()).isEqualTo(legacy);
    assertThat(found.getPersonId()).isEqualTo(person.getId());
    assertThat(found.getToState()).isEqualTo("Visitor");
  }

  @Test
  void loadsAnEventNoticeStoredWithAUuidV4() {
    var legacy = UUID.randomUUID();
    jdbc.update(
        "insert into event_notice (id, event_id, kind, message, created_at) values (?, ?, ?, ?, ?)",
        legacy,
        event.getId().value(),
        NoticeKind.ANNOUNCEMENT.name(),
        "Traigan su Biblia",
        LocalDateTime.now());
    entityManager.clear();

    var found = entityManager.find(EventNotice.class, new EventNoticeId(legacy));

    assertThat(found.getId().value()).isEqualTo(legacy);
    assertThat(found.getEvent().getId()).isEqualTo(event.getId());
    assertThat(found.getMessage()).isEqualTo("Traigan su Biblia");
  }

  @Test
  void loadsASubEventCheckInStoredWithAUuidV4() {
    var legacy = UUID.randomUUID();
    jdbc.update(
        "insert into event_registration_check_in"
            + " (id, registration_id, event_id, checked_in_at, check_in_source)"
            + " values (?, ?, ?, ?, ?)",
        legacy,
        registration.getId().value(),
        event.getId().value(),
        LocalDateTime.now(),
        CheckInSource.MANUAL.name());
    entityManager.clear();

    var found = entityManager.find(SubEventCheckIn.class, new SubEventCheckInId(legacy));

    assertThat(found.getId().value()).isEqualTo(legacy);
    assertThat(found.getRegistration().getId()).isEqualTo(registration.getId());
    assertThat(found.getCheckInSource()).isEqualTo(CheckInSource.MANUAL);
  }
}
