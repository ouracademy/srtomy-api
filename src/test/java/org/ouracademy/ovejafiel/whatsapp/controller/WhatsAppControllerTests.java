package org.ouracademy.ovejafiel.whatsapp.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Instant;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.shared.OvejafielApplication;
import org.ouracademy.ovejafiel.shared.SecurityConfig;
import org.ouracademy.ovejafiel.shared.Story;
import org.ouracademy.ovejafiel.shared.TestSecurityConfig;
import org.ouracademy.ovejafiel.whatsapp.command.disconnect.DisconnectCommand;
import org.ouracademy.ovejafiel.whatsapp.command.disconnect.DisconnectCommandHandler;
import org.ouracademy.ovejafiel.whatsapp.command.disconnect.DisconnectResult;
import org.ouracademy.ovejafiel.whatsapp.command.provision_templates.ProvisionTemplatesCommand;
import org.ouracademy.ovejafiel.whatsapp.command.provision_templates.ProvisionTemplatesCommandHandler;
import org.ouracademy.ovejafiel.whatsapp.command.provision_templates.ProvisionTemplatesResult;
import org.ouracademy.ovejafiel.whatsapp.command.request_setup_link.RequestSetupLinkCommand;
import org.ouracademy.ovejafiel.whatsapp.command.request_setup_link.RequestSetupLinkCommandHandler;
import org.ouracademy.ovejafiel.whatsapp.command.request_setup_link.RequestSetupLinkResult;
import org.ouracademy.ovejafiel.whatsapp.command.set_agent_paused.SetAgentPausedCommand;
import org.ouracademy.ovejafiel.whatsapp.command.set_agent_paused.SetAgentPausedCommandHandler;
import org.ouracademy.ovejafiel.whatsapp.domain.ConnectionMode;
import org.ouracademy.ovejafiel.whatsapp.query.get_connection.GetConnectionQueryHandler;
import org.ouracademy.ovejafiel.whatsapp.query.get_connection.GetConnectionResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(WhatsAppController.class)
@ContextConfiguration(classes = OvejafielApplication.class)
@Import({TestSecurityConfig.class, SecurityConfig.class})
class WhatsAppControllerTests {

  @Autowired MockMvcTester mvc;
  @Autowired JwtEncoder jwtEncoder;

  @MockitoBean RequestSetupLinkCommandHandler requestSetupLinkCommandHandler;
  @MockitoBean DisconnectCommandHandler disconnectCommandHandler;
  @MockitoBean SetAgentPausedCommandHandler setAgentPausedCommandHandler;
  @MockitoBean GetConnectionQueryHandler getConnectionQueryHandler;
  @MockitoBean ProvisionTemplatesCommandHandler provisionTemplatesCommandHandler;
  @MockitoBean AuthorizeQueryHandler authorizeQueryHandler;

  PartyId node = PartyId.generate();
  String uri = "/v1/organizations/" + node.value() + "/whatsapp";

  String bearer() {
    return "Bearer " + TestSecurityConfig.validToken(jwtEncoder);
  }

  @Nested
  @Story(value = "WhatsApp › Conexión y avisos", issue = 128)
  class AcceptanceCriteria {

    @Test
    @DisplayName("pedir el enlace pide permiso de editar el nodo y devuelve la dirección")
    void requestingTheLinkNeedsOrgUpdateAndReturnsTheUrl() {
      var expires = Instant.parse("2026-12-01T10:00:00Z");
      given(requestSetupLinkCommandHandler.handle(any()))
          .willReturn(new RequestSetupLinkResult("https://setup.kapso.ai/s/abc", expires));

      var body =
          assertThat(
                  mvc.post()
                      .uri(uri + "/setup-link")
                      .header("Authorization", bearer())
                      .contentType(MediaType.APPLICATION_JSON)
                      .content("{\"mode\":\"COEXISTENCE\"}"))
              .hasStatus(201)
              .bodyJson();
      body.extractingPath("$.url").isEqualTo("https://setup.kapso.ai/s/abc");

      verify(authorizeQueryHandler)
          .handle(new AuthorizeQuery("test-user", node, Permission.ORG_UPDATE));
      verify(requestSetupLinkCommandHandler)
          .handle(new RequestSetupLinkCommand(node, ConnectionMode.COEXISTENCE));
    }

    @Test
    @DisplayName("enviar las plantillas pide permiso de editar el nodo e informa cada una")
    void submittingTheTemplatesNeedsOrgUpdateAndReportsEachOne() {
      given(provisionTemplatesCommandHandler.handle(any()))
          .willReturn(
              new ProvisionTemplatesResult(
                  java.util.List.of(
                      new ProvisionTemplatesResult.Outcome("event_reminder", true, null))));

      var body =
          assertThat(mvc.post().uri(uri + "/templates").header("Authorization", bearer()))
              .hasStatusOk()
              .bodyJson();
      body.extractingPath("$.templates[0].name").isEqualTo("event_reminder");
      body.extractingPath("$.templates[0].submitted").isEqualTo(true);

      verify(authorizeQueryHandler)
          .handle(new AuthorizeQuery("test-user", node, Permission.ORG_UPDATE));
      verify(provisionTemplatesCommandHandler).handle(new ProvisionTemplatesCommand(node));
    }

    @Test
    @DisplayName("sin el permiso no pasa nada")
    void withoutThePermissionNothingHappens() {
      given(authorizeQueryHandler.handle(any())).willThrow(new AccessDeniedException("no"));

      assertThat(
              mvc.post()
                  .uri(uri + "/setup-link")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content("{\"mode\":\"DEDICATED\"}"))
          .hasStatus(403);
      assertThat(mvc.get().uri(uri).header("Authorization", bearer())).hasStatus(403);
      assertThat(mvc.delete().uri(uri).header("Authorization", bearer())).hasStatus(403);
      assertThat(mvc.post().uri(uri + "/templates").header("Authorization", bearer()))
          .hasStatus(403);
      verifyNoInteractions(
          requestSetupLinkCommandHandler,
          getConnectionQueryHandler,
          disconnectCommandHandler,
          provisionTemplatesCommandHandler);
    }

    @Test
    @DisplayName("muestra el estado de la conexión")
    void showsTheStateOfTheConnection() {
      given(getConnectionQueryHandler.handle(any()))
          .willReturn(
              new GetConnectionResult(
                  GetConnectionResult.State.CONNECTED,
                  ConnectionMode.DEDICATED,
                  "+51 999 111 222",
                  null,
                  true,
                  PartyId.generate(),
                  null,
                  true));

      var body =
          assertThat(mvc.get().uri(uri).header("Authorization", bearer())).hasStatusOk().bodyJson();
      body.extractingPath("$.status").isEqualTo("CONNECTED");
      body.extractingPath("$.displayNumber").isEqualTo("+51 999 111 222");
      body.extractingPath("$.inherited").isEqualTo(true);
      body.extractingPath("$.agentPaused").isEqualTo(true);
    }
  }

  @Test
  @DisplayName("un modo que falta o no existe se rechaza")
  void aMissingOrUnknownModeIsRejected() {
    for (var content : new String[] {"{}", "{\"mode\":\"OTHER\"}"}) {
      assertThat(
              mvc.post()
                  .uri(uri + "/setup-link")
                  .header("Authorization", bearer())
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(content))
          .hasStatus(400);
    }
    verifyNoInteractions(requestSetupLinkCommandHandler);
  }

  @Test
  @DisplayName("todo pide un usuario con sesión")
  void everythingNeedsASignedInUser() {
    assertThat(mvc.get().uri(uri)).hasStatus(401);
  }

  @Test
  @DisplayName("desconectar responde sin contenido")
  void disconnectingAnswersNoContent() {
    given(disconnectCommandHandler.handle(any())).willReturn(new DisconnectResult(true));

    assertThat(mvc.delete().uri(uri).header("Authorization", bearer())).hasStatus(204);

    verify(disconnectCommandHandler).handle(new DisconnectCommand(node));
  }

  @Test
  @DisplayName("una iglesia sin WhatsApp no se puede desconectar")
  void aChurchWithoutWhatsappCannotBeDisconnected() {
    given(disconnectCommandHandler.handle(any())).willThrow(new NoSuchElementException("none"));

    assertThat(mvc.delete().uri(uri).header("Authorization", bearer())).hasStatus(404);
  }

  @Test
  @DisplayName("el asistente se puede pausar y reanudar")
  void theAssistantCanBePausedAndResumed() {
    var json = MediaType.APPLICATION_JSON;

    assertThat(
            mvc.put()
                .uri(uri + "/agent")
                .header("Authorization", bearer())
                .contentType(json)
                .content("{\"paused\":true}"))
        .hasStatus(204);
    assertThat(
            mvc.put()
                .uri(uri + "/agent")
                .header("Authorization", bearer())
                .contentType(json)
                .content("{\"paused\":false}"))
        .hasStatus(204);

    verify(setAgentPausedCommandHandler).handle(new SetAgentPausedCommand(node, true));
    verify(setAgentPausedCommandHandler).handle(new SetAgentPausedCommand(node, false));
  }

  @Test
  @DisplayName("pausar pide la marca, el permiso y una iglesia conectada")
  void pausingNeedsTheFlagThePermissionAndAConnectedChurch() {
    var json = MediaType.APPLICATION_JSON;
    assertThat(
            mvc.put()
                .uri(uri + "/agent")
                .header("Authorization", bearer())
                .contentType(json)
                .content("{}"))
        .hasStatus(400);

    given(authorizeQueryHandler.handle(any())).willThrow(new AccessDeniedException("no"));
    assertThat(
            mvc.put()
                .uri(uri + "/agent")
                .header("Authorization", bearer())
                .contentType(json)
                .content("{\"paused\":true}"))
        .hasStatus(403);

    org.mockito.BDDMockito.willThrow(new NoSuchElementException("none"))
        .given(setAgentPausedCommandHandler)
        .handle(any());
    org.mockito.Mockito.reset(authorizeQueryHandler);
    assertThat(
            mvc.put()
                .uri(uri + "/agent")
                .header("Authorization", bearer())
                .contentType(json)
                .content("{\"paused\":true}"))
        .hasStatus(404);
  }
}
