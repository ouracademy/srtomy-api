package org.ouracademy.ovejafiel.organization.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.ouracademy.ovejafiel.accountability.query.get_member_growth.GetMemberGrowthQuery;
import org.ouracademy.ovejafiel.accountability.query.get_member_growth.GetMemberGrowthQueryHandler;
import org.ouracademy.ovejafiel.accountability.query.get_member_growth.MemberGrowthResult;
import org.ouracademy.ovejafiel.accountability.query.get_member_growth_for_range.GetMemberGrowthForRangeQuery;
import org.ouracademy.ovejafiel.accountability.query.get_member_growth_for_range.GetMemberGrowthForRangeQueryHandler;
import org.ouracademy.ovejafiel.accountability.query.get_member_growth_for_range.MemberGrowthRangeResult;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.domain.PredefinedRoles;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.organization.command.OrganizationInfo;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommand;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommand.Creator;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommand.PositionSeed;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchCommandHandler;
import org.ouracademy.ovejafiel.organization.command.create_church.CreateChurchResult;
import org.ouracademy.ovejafiel.organization.command.create_location.CreateLocationCommandHandler;
import org.ouracademy.ovejafiel.organization.command.create_location_child.CreateLocationChildCommandHandler;
import org.ouracademy.ovejafiel.organization.command.delete_organization.DeleteOrganizationCommand;
import org.ouracademy.ovejafiel.organization.command.delete_organization.DeleteOrganizationCommandHandler;
import org.ouracademy.ovejafiel.organization.command.delete_organization.DeleteOrganizationResult;
import org.ouracademy.ovejafiel.organization.command.delete_organization.DeleteOrganizationResult.Outcome;
import org.ouracademy.ovejafiel.organization.command.edit_organization.EditOrganizationCommand;
import org.ouracademy.ovejafiel.organization.command.edit_organization.EditOrganizationCommandHandler;
import org.ouracademy.ovejafiel.organization.command.update_location.UpdateLocationCommandHandler;
import org.ouracademy.ovejafiel.organization.command.update_location_child.UpdateLocationChildCommandHandler;
import org.ouracademy.ovejafiel.organization.domain.MemberVisibility;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.domain.SocialLinks;
import org.ouracademy.ovejafiel.organization.query.FindOrganizationResult;
import org.ouracademy.ovejafiel.organization.query.PersonDetails;
import org.ouracademy.ovejafiel.organization.query.find_organization_by_id.FindOrganizationByIdQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_children.FindOrganizationChildrenQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_subtree.FindOrganizationSubtreeQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_subtree.FindOrganizationSubtreeResult;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.BucketUnit;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.SecurityConfig;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(OrganizationController.class)
@ContextConfiguration(classes = OvejafielApplication.class)
@Import({TestSecurityConfig.class, SecurityConfig.class})
class OrganizationControllerTests {

  @Autowired MockMvcTester mvc;
  @Autowired JwtEncoder jwtEncoder;

  @MockitoBean CreateChurchCommandHandler createChurchCommandHandler;
  @MockitoBean CreateLocationCommandHandler createLocationCommandHandler;
  @MockitoBean UpdateLocationCommandHandler updateLocationCommandHandler;
  @MockitoBean CreateLocationChildCommandHandler createLocationChildCommandHandler;
  @MockitoBean UpdateLocationChildCommandHandler updateLocationChildCommandHandler;
  @MockitoBean EditOrganizationCommandHandler editOrganizationCommandHandler;
  @MockitoBean DeleteOrganizationCommandHandler deleteOrganizationCommandHandler;
  @MockitoBean FindOrganizationByIdQueryHandler findOrganizationByIdQueryHandler;
  @MockitoBean FindOrganizationChildrenQueryHandler findOrganizationChildrenQueryHandler;
  @MockitoBean GetMemberGrowthQueryHandler getMemberGrowthQueryHandler;
  @MockitoBean GetMemberGrowthForRangeQueryHandler getMemberGrowthForRangeQueryHandler;
  @MockitoBean FindOrganizationSubtreeQueryHandler findOrganizationSubtreeQueryHandler;
  @MockitoBean AuthorizeQueryHandler authorizeQueryHandler;

  static final PersonDetails ANA_DETAILS =
      new PersonDetails("Ana", "Diaz", "999", 30, LocalDate.of(1995, 5, 17), true);

  String bearer() {
    return "Bearer " + TestSecurityConfig.validToken(jwtEncoder);
  }

  static FindOrganizationResult church(PartyId id) {
    return new FindOrganizationResult(
        id,
        "Church",
        "desc",
        "addr",
        "123",
        Organization.Type.CHURCH,
        null,
        null,
        null,
        MemberVisibility.PUBLIC,
        true,
        "slug",
        null,
        null);
  }

  @Nested
  @Story(value = "Iglesia › Alta de iglesia", issue = 117)
  class SignUp {

    @Test
    @DisplayName("el alta de iglesia se hace a nombre del usuario que inició sesión")
    void createBuildsTheChurchCommandForTheSignedInUser() {
      var id = PartyId.generate();
      var command =
          new CreateChurchCommand(
              new OrganizationInfo(
                  "Church",
                  "desc",
                  "addr",
                  "+51987654321",
                  new SocialLinks(null, "https://facebook.com/x", null, null, null)),
              new OrganizationInfo("Sede", null, "Av. 1", null, SocialLinks.NONE),
              List.of(
                  new PositionSeed(
                      "Pastor", Set.of(PredefinedRoles.ADMIN), Set.of("events.write"))),
              new Creator("Ana", "Diaz", "Pastor"),
              "test-user",
              null,
              false);
      given(createChurchCommandHandler.handle(command))
          .willReturn(new CreateChurchResult(church(id), church(PartyId.generate())));

      assertThat(
              mvc.post()
                  .uri("/v1/organizations")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"name":"Church","description":"desc","address":"addr","phoneNumber":"+51987654321",
                       "socialLinks":{"facebookUrl":"https://facebook.com/x","website":" "},
                       "location":{"name":"Sede","address":"Av. 1"},
                       "positions":[{"name":"Pastor","roleIds":["%s"],"permissions":["events.write"]}],
                       "creator":{"firstName":"Ana","lastName":"Diaz","positionName":"Pastor"}}
                      """
                          .formatted(PredefinedRoles.ADMIN.value())))
          .hasStatus(201)
          .bodyJson()
          .extractingPath("$.id")
          .isEqualTo(id.value().toString());
    }

    @Test
    @DisplayName("un alta sin sede se rechaza")
    void createWithoutALocationIsBadRequest() {
      assertThat(
              mvc.post()
                  .uri("/v1/organizations")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"name\":\"Church\"}"))
          .hasStatus(400);
      verifyNoInteractions(createChurchCommandHandler);
    }

    @Test
    @DisplayName("un alta con una red social inválida se rechaza")
    void createWithAnInvalidSocialLinkIsBadRequest() {
      assertThat(
              mvc.post()
                  .uri("/v1/organizations")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"name":"Church","socialLinks":{"tiktokUrl":"tiktok.com/x"},
                       "location":{"name":"Sede"}}
                      """))
          .hasStatus(400);
    }
  }

  @Nested
  @Story(value = "Iglesia › Teléfono", issue = 166)
  class Phone {

    @ParameterizedTest
    @ValueSource(strings = {"+51987654321", "+51 987 654 321"})
    @DisplayName("al crear una iglesia, un teléfono con código de país se guarda tal como se envió")
    void createChurchKeepsInternationalPhonesAsSent(String phone) {
      given(createChurchCommandHandler.handle(any()))
          .willReturn(
              new CreateChurchResult(church(PartyId.generate()), church(PartyId.generate())));

      assertThat(createChurch("\"" + phone + "\"", "\"" + phone + "\"")).hasStatus(201);

      var command = ArgumentCaptor.forClass(CreateChurchCommand.class);
      verify(createChurchCommandHandler).handle(command.capture());
      assertThat(command.getValue().info().phoneNumber()).isEqualTo(phone);
      assertThat(command.getValue().location().phoneNumber()).isEqualTo(phone);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {"987654321", "+51abc", "+1234567", "+1234567890123456", "+51 987 654 32a"})
    @DisplayName("al crear una iglesia, un teléfono de sede que no es internacional se rechaza")
    void createChurchRejectsALocationPhoneThatIsNotInternational(String phone) {
      assertThat(createChurch("null", "\"" + phone + "\""))
          .hasStatus(400)
          .bodyJson()
          .extractingPath("$.detail")
          .asString()
          .startsWith("location.phoneNumber: ");
      verifyNoInteractions(createChurchCommandHandler);
    }

    @Test
    @DisplayName("al crear una iglesia, su propio teléfono también debe ser internacional")
    void createChurchRejectsAChurchPhoneThatIsNotInternational() {
      assertThat(createChurch("\"987654321\"", "null"))
          .hasStatus(400)
          .bodyJson()
          .extractingPath("$.detail")
          .asString()
          .startsWith("phoneNumber: ");
      verifyNoInteractions(createChurchCommandHandler);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\""})
    @DisplayName("al crear una iglesia, los teléfonos siguen siendo opcionales")
    void createChurchAcceptsNoPhone(String phone) {
      given(createChurchCommandHandler.handle(any()))
          .willReturn(
              new CreateChurchResult(church(PartyId.generate()), church(PartyId.generate())));

      assertThat(createChurch(phone, phone)).hasStatus(201);
    }

    @ParameterizedTest
    @ValueSource(strings = {"+51987654321", "+51 987 654 321"})
    @DisplayName("al editar un nodo, un teléfono con código de país se guarda tal como se envió")
    void editKeepsAnInternationalPhoneAsSent(String phone) {
      given(editOrganizationCommandHandler.handle(any())).willReturn(Optional.empty());

      assertThat(editNode("\"" + phone + "\"")).hasStatus(404);

      var command = ArgumentCaptor.forClass(EditOrganizationCommand.class);
      verify(editOrganizationCommandHandler).handle(command.capture());
      assertThat(command.getValue().info().phoneNumber()).isEqualTo(phone);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {"987654321", "+51abc", "+1234567", "+1234567890123456", "+51 987 654 32a"})
    @DisplayName("al editar un nodo, un teléfono que no es internacional se rechaza")
    void editRejectsAPhoneThatIsNotInternational(String phone) {
      assertThat(editNode("\"" + phone + "\""))
          .hasStatus(400)
          .bodyJson()
          .extractingPath("$.detail")
          .asString()
          .startsWith("phoneNumber: ");
      verifyNoInteractions(editOrganizationCommandHandler);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\""})
    @DisplayName("al editar un nodo, el teléfono sigue siendo opcional")
    void editAcceptsNoPhone(String phone) {
      given(editOrganizationCommandHandler.handle(any())).willReturn(Optional.empty());

      assertThat(editNode(phone)).hasStatus(404);
      verify(editOrganizationCommandHandler).handle(any());
    }

    @Test
    @DisplayName("al crear una sede, un teléfono que no es internacional se rechaza")
    void createLocationRejectsAPhoneThatIsNotInternational() {
      assertThat(
              mvc.post()
                  .uri("/v1/organizations/locations")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"name":"Sede","phoneNumber":"987654321","parentId":"%s"}
                      """
                          .formatted(PartyId.generate().value())))
          .hasStatus(400);
      verifyNoInteractions(createLocationCommandHandler);
    }

    private MvcTestResult createChurch(String churchPhoneJson, String locationPhoneJson) {
      return mvc.post()
          .uri("/v1/organizations")
          .header("Authorization", bearer())
          .contentType(MediaType.APPLICATION_JSON)
          .content(
              """
              {"name":"Church","phoneNumber":%s,
               "location":{"name":"Sede","phoneNumber":%s},
               "creator":{"firstName":"Ana","lastName":"Diaz"}}
              """
                  .formatted(churchPhoneJson, locationPhoneJson))
          .exchange();
    }

    private MvcTestResult editNode(String phoneJson) {
      return mvc.put()
          .uri("/v1/organizations/" + PartyId.generate().value())
          .header("Authorization", bearer())
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"name\":\"Church\",\"phoneNumber\":%s}".formatted(phoneJson))
          .exchange();
    }
  }

  @Nested
  @Story(value = "Accesos › Identidad y permisos", issue = 117)
  class Nodes {

    @Test
    @DisplayName("leer un nodo sin permiso se rechaza")
    void readingANodeWithoutPermissionIsForbidden() {
      var id = PartyId.generate();
      given(authorizeQueryHandler.handle(new AuthorizeQuery("test-user", id, Permission.ORG_READ)))
          .willThrow(new AccessDeniedException("no"));

      assertThat(mvc.get().uri("/v1/organizations/" + id.value()).header("Authorization", bearer()))
          .hasStatus(403);
      verifyNoInteractions(findOrganizationByIdQueryHandler);
    }

    @Test
    @DisplayName("crear un nodo hijo pide permiso de crear hijos en el padre")
    void creatingAChildNeedsCreateChildOnTheParent() {
      var parentId = PartyId.generate();
      given(
              authorizeQueryHandler.handle(
                  new AuthorizeQuery("test-user", parentId, Permission.ORG_CREATE_CHILD)))
          .willThrow(new AccessDeniedException("no"));

      assertThat(
              mvc.post()
                  .uri("/v1/organizations/locations/childs")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      "{\"name\":\"Coro\",\"type\":\"GROUP\",\"parentId\":\""
                          + parentId.value()
                          + "\"}"))
          .hasStatus(403);
      verifyNoInteractions(createLocationChildCommandHandler);
    }

    @Test
    @DisplayName("eliminar un nodo pide su permiso de eliminar")
    void deletingNeedsOrgDelete() {
      var id = PartyId.generate();
      given(
              authorizeQueryHandler.handle(
                  new AuthorizeQuery("test-user", id, Permission.ORG_DELETE)))
          .willThrow(new AccessDeniedException("no"));

      assertThat(
              mvc.delete().uri("/v1/organizations/" + id.value()).header("Authorization", bearer()))
          .hasStatus(403);
      verifyNoInteractions(deleteOrganizationCommandHandler);
    }

    @Test
    @DisplayName("una sede sin nodo padre se rechaza")
    void createLocationWithoutAParentIsBadRequest() {
      assertThat(
              mvc.post()
                  .uri("/v1/organizations/locations")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"name\":\"Sede\"}"))
          .hasStatus(400);
    }

    @Test
    @DisplayName("un grupo no se puede cambiar a iglesia ni a sede")
    void updateRejectsAChurchOrLocationType() {
      assertThat(
              mvc.put()
                  .uri("/v1/organizations/locations/childs/" + PartyId.generate().value())
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"name\":\"Church\",\"type\":\"CHURCH\"}"))
          .hasStatus(400);
    }
  }

  @Nested
  @Story(value = "Personas › Estados y crecimiento", issue = 126)
  class Growth {

    @Test
    @DisplayName("el crecimiento pide permiso de leer personas")
    void growthNeedsMembersRead() {
      org.mockito.Mockito.doThrow(
              new org.springframework.security.access.AccessDeniedException("no"))
          .when(authorizeQueryHandler)
          .handle(any());

      assertThat(
              mvc.get()
                  .uri("/v1/organizations/" + PartyId.generate().value() + "/growth")
                  .header("Authorization", bearer()))
          .hasStatus(403);
      org.mockito.Mockito.verifyNoInteractions(getMemberGrowthQueryHandler);
    }

    @Test
    @DisplayName("el crecimiento por rango pide permiso de leer personas")
    void growthRangeNeedsMembersRead() {
      doThrow(new org.springframework.security.access.AccessDeniedException("no"))
          .when(authorizeQueryHandler)
          .handle(any());

      assertThat(
              mvc.get()
                  .uri(
                      "/v1/organizations/"
                          + PartyId.generate().value()
                          + "/growth-range?startDate=2026-10-01&endDate=2026-10-02")
                  .header("Authorization", bearer()))
          .hasStatus(403);
      verifyNoInteractions(getMemberGrowthForRangeQueryHandler);
    }

    @Test
    @DisplayName("un rango que empieza después de terminar se rechaza")
    void growthRangeWithStartAfterEndIsBadRequest() {
      var id = PartyId.generate();

      assertThat(
              mvc.get()
                  .uri(
                      "/v1/organizations/"
                          + id.value()
                          + "/growth-range?startDate=2026-10-05&endDate=2026-10-01")
                  .header("Authorization", bearer()))
          .hasStatus(400);
      verifyNoInteractions(getMemberGrowthForRangeQueryHandler);
    }
  }

  @Test
  @DisplayName("un alta sin cargos ni niveles los deja vacíos")
  void createWithoutPositionsNorPositionLevelsUsesEmptyOnes() {
    var id = PartyId.generate();
    var command =
        new CreateChurchCommand(
            new OrganizationInfo("Church", null, null, null, SocialLinks.NONE),
            new OrganizationInfo("Sede", null, null, null, SocialLinks.NONE),
            List.of(new PositionSeed("Hermano", Set.of(), Set.of())),
            new Creator("Ana", "Diaz", null),
            "test-user",
            null,
            false);
    given(createChurchCommandHandler.handle(command))
        .willReturn(new CreateChurchResult(church(id), church(PartyId.generate())));

    assertThat(
            mvc.post()
                .uri("/v1/organizations")
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"name":"Church","location":{"name":"Sede"},
                     "positions":[{"name":"Hermano"}],
                     "creator":{"firstName":"Ana","lastName":"Diaz"}}
                    """))
        .hasStatus(201);

    var withoutPositions =
        new CreateChurchCommand(
            command.info(),
            command.location(),
            List.of(),
            command.creator(),
            "test-user",
            null,
            false);
    given(createChurchCommandHandler.handle(withoutPositions))
        .willReturn(new CreateChurchResult(church(id), church(PartyId.generate())));

    for (var positions : List.of("", "\"positions\":null,")) {
      assertThat(
              mvc.post()
                  .uri("/v1/organizations")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(
                      """
                      {"name":"Church","location":{"name":"Sede"},%s
                       "creator":{"firstName":"Ana","lastName":"Diaz"}}
                      """
                          .formatted(positions)))
          .hasStatus(201);
    }
  }

  @Test
  @DisplayName("un nodo que no existe no se encuentra")
  void findByIdOfAnUnknownOrganizationIsNotFound() {
    given(findOrganizationByIdQueryHandler.handle(any())).willReturn(Optional.empty());

    assertThat(
            mvc.get()
                .uri("/v1/organizations/" + PartyId.generate().value())
                .header("Authorization", bearer()))
        .hasStatus(404);
  }

  @Test
  @DisplayName("editar un nodo que no existe responde que no se encontró")
  void editOfAnUnknownOrganizationIsNotFound() {
    given(editOrganizationCommandHandler.handle(any())).willReturn(Optional.empty());

    assertThat(
            mvc.put()
                .uri("/v1/organizations/" + PartyId.generate().value())
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Church\"}"))
        .hasStatus(404);
  }

  @Test
  @DisplayName("editar una sede que no existe responde que no se encontró")
  void updateOfAnUnknownLocationIsNotFound() {
    given(updateLocationCommandHandler.handle(any())).willReturn(Optional.empty());

    assertThat(
            mvc.put()
                .uri("/v1/organizations/locations/" + PartyId.generate().value())
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Sede\"}"))
        .hasStatus(404);
  }

  @Test
  @DisplayName("editar un grupo que no existe responde que no se encontró")
  void updateOfAnUnknownGroupIsNotFound() {
    given(updateLocationChildCommandHandler.handle(any())).willReturn(Optional.empty());

    assertThat(
            mvc.put()
                .uri("/v1/organizations/locations/childs/" + PartyId.generate().value())
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Youth\",\"type\":\"MINISTRY\"}"))
        .hasStatus(404);
  }

  @Test
  @DisplayName("el crecimiento trae los totales de hoy y los meses, con el rango acotado")
  void growthReturnsTheCurrentCountsAndTheMonthsAndClampsTheRange() {
    var id = PartyId.generate();
    var below = PartyId.generate();
    given(findOrganizationSubtreeQueryHandler.handle(any()))
        .willReturn(new FindOrganizationSubtreeResult(List.of(id, below)));
    given(getMemberGrowthQueryHandler.handle(any()))
        .willReturn(
            new MemberGrowthResult(
                new MemberGrowthResult.StateCounts(4, 3, 10),
                List.of(new MemberGrowthResult.Month("2026-10", 5, 2, 1, 1, 17, 10))));

    var response =
        assertThat(
                mvc.get()
                    .uri("/v1/organizations/" + id.value() + "/growth?months=999")
                    .header("Authorization", bearer()))
            .hasStatusOk()
            .bodyJson();
    response.extractingPath("$.current.members").isEqualTo(10);
    response.extractingPath("$.current.total").isEqualTo(17);
    response.extractingPath("$.months[0].month").isEqualTo("2026-10");
    response.extractingPath("$.months[0].membersAtEnd").isEqualTo(10);

    org.mockito.Mockito.verify(getMemberGrowthQueryHandler)
        .handle(new GetMemberGrowthQuery(List.of(id, below), 36));
    org.mockito.Mockito.verify(authorizeQueryHandler)
        .handle(new AuthorizeQuery("test-user", id, Permission.MEMBERS_READ));
  }

  @Test
  @DisplayName("el crecimiento por rango trae los totales de hoy y cada periodo")
  void growthRangeReturnsTheCurrentCountsAndTheBuckets() {
    var id = PartyId.generate();
    var below = PartyId.generate();
    given(findOrganizationSubtreeQueryHandler.handle(any()))
        .willReturn(new FindOrganizationSubtreeResult(List.of(id, below)));
    given(getMemberGrowthForRangeQueryHandler.handle(any()))
        .willReturn(
            new MemberGrowthRangeResult(
                new MemberGrowthRangeResult.StateCounts(4, 3, 10),
                List.of(
                    new MemberGrowthRangeResult.Bucket(
                        LocalDate.of(2026, 10, 1),
                        LocalDate.of(2026, 10, 1),
                        "2026-10-01",
                        5,
                        2,
                        1,
                        1,
                        17,
                        10))));

    var response =
        assertThat(
                mvc.get()
                    .uri(
                        "/v1/organizations/"
                            + id.value()
                            + "/growth-range?startDate=2026-10-01&endDate=2026-10-01")
                    .header("Authorization", bearer()))
            .hasStatusOk()
            .bodyJson();
    response.extractingPath("$.current.members").isEqualTo(10);
    response.extractingPath("$.current.total").isEqualTo(17);
    response.extractingPath("$.buckets[0].label").isEqualTo("2026-10-01");
    response.extractingPath("$.buckets[0].membersAtEnd").isEqualTo(10);

    verify(getMemberGrowthForRangeQueryHandler)
        .handle(
            new GetMemberGrowthForRangeQuery(
                List.of(id, below),
                LocalDate.of(2026, 10, 1).atStartOfDay(ZoneOffset.UTC).toInstant(),
                LocalDate.of(2026, 10, 1)
                    .plusDays(1)
                    .atStartOfDay(ZoneOffset.UTC)
                    .minusNanos(1)
                    .toInstant(),
                BucketUnit.DAY));
    verify(authorizeQueryHandler)
        .handle(new AuthorizeQuery("test-user", id, Permission.MEMBERS_READ));
  }

  @Test
  @DisplayName("eliminar un nodo responde según lo que pasó")
  void deleteMapsEachOutcomeToItsStatus() {
    var id = PartyId.generate();
    var uri = "/v1/organizations/" + id.value();
    var command = new DeleteOrganizationCommand(id);

    given(deleteOrganizationCommandHandler.handle(command))
        .willReturn(new DeleteOrganizationResult(Outcome.DELETED));
    assertThat(mvc.delete().uri(uri).header("Authorization", bearer())).hasStatus(204);

    given(deleteOrganizationCommandHandler.handle(command))
        .willReturn(new DeleteOrganizationResult(Outcome.NOT_DELETABLE));
    assertThat(mvc.delete().uri(uri).header("Authorization", bearer())).hasStatus(400);

    given(deleteOrganizationCommandHandler.handle(command))
        .willReturn(new DeleteOrganizationResult(Outcome.NOT_FOUND));
    assertThat(mvc.delete().uri(uri).header("Authorization", bearer())).hasStatus(404);
  }
}
