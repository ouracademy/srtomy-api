package org.ouracademy.ovejafiel.invitation.controller;

import com.posthog.server.PostHogCaptureOptions;
import com.posthog.server.PostHogInterface;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import lombok.AllArgsConstructor;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityTypeId;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.invitation.command.accept_invitation.AcceptInvitationCommand;
import org.ouracademy.ovejafiel.invitation.command.accept_invitation.AcceptInvitationCommandHandler;
import org.ouracademy.ovejafiel.invitation.command.create_invitation.CreateInvitationCommand;
import org.ouracademy.ovejafiel.invitation.command.create_invitation.CreateInvitationCommandHandler;
import org.ouracademy.ovejafiel.invitation.command.revoke_invitation.RevokeInvitationCommand;
import org.ouracademy.ovejafiel.invitation.command.revoke_invitation.RevokeInvitationCommandHandler;
import org.ouracademy.ovejafiel.invitation.controller.dto.AcceptInvitationRequest;
import org.ouracademy.ovejafiel.invitation.controller.dto.AcceptInvitationResponse;
import org.ouracademy.ovejafiel.invitation.controller.dto.CreateInvitationRequest;
import org.ouracademy.ovejafiel.invitation.controller.dto.CreateInvitationResponse;
import org.ouracademy.ovejafiel.invitation.controller.dto.InvitationPreviewResponse;
import org.ouracademy.ovejafiel.invitation.controller.dto.InvitationResponse;
import org.ouracademy.ovejafiel.invitation.domain.InvitationId;
import org.ouracademy.ovejafiel.invitation.query.InvitationResult;
import org.ouracademy.ovejafiel.invitation.query.find_invitation_by_id.FindInvitationByIdQuery;
import org.ouracademy.ovejafiel.invitation.query.find_invitation_by_id.FindInvitationByIdQueryHandler;
import org.ouracademy.ovejafiel.invitation.query.find_invitation_by_token.FindInvitationByTokenQuery;
import org.ouracademy.ovejafiel.invitation.query.find_invitation_by_token.FindInvitationByTokenQueryHandler;
import org.ouracademy.ovejafiel.invitation.query.list_invitations_for_email.ListInvitationsForEmailQuery;
import org.ouracademy.ovejafiel.invitation.query.list_invitations_for_email.ListInvitationsForEmailQueryHandler;
import org.ouracademy.ovejafiel.invitation.query.list_invitations_of_organization.ListInvitationsOfOrganizationQuery;
import org.ouracademy.ovejafiel.invitation.query.list_invitations_of_organization.ListInvitationsOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.outbox.domain.OutboxStatus;
import org.ouracademy.ovejafiel.outbox.query.find_outbox_statuses.FindOutboxStatusesQuery;
import org.ouracademy.ovejafiel.outbox.query.find_outbox_statuses.FindOutboxStatusesQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQuery;
import org.ouracademy.ovejafiel.user.query.find_user_by_subject.FindUserBySubjectQueryHandler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Invitations to use the app. Sending, listing and revoking need {@code invitations.send} on the
 * node; accepting needs only a signed-in user whose verified email is the invited one. The preview
 * under {@code public/} needs no sign-in: the token in the email link is the credential.
 */
@RestController
@AllArgsConstructor
@Tag(name = "invitations")
public class InvitationController {

  CreateInvitationCommandHandler createInvitationCommandHandler;
  AcceptInvitationCommandHandler acceptInvitationCommandHandler;
  RevokeInvitationCommandHandler revokeInvitationCommandHandler;
  FindInvitationByIdQueryHandler findInvitationByIdQueryHandler;
  FindInvitationByTokenQueryHandler findInvitationByTokenQueryHandler;
  ListInvitationsOfOrganizationQueryHandler listInvitationsOfOrganizationQueryHandler;
  ListInvitationsForEmailQueryHandler listInvitationsForEmailQueryHandler;
  FindUserBySubjectQueryHandler findUserBySubjectQueryHandler;
  FindOutboxStatusesQueryHandler findOutboxStatusesQueryHandler;
  AuthorizeQueryHandler authorizeQueryHandler;
  Optional<PostHogInterface> posthog;

  /**
   * Invites someone by email to use the app as a person of a node, optionally with a position.
   * Inviting the same email again sends the email again. Needs {@code invitations.send} on the
   * node.
   *
   * @param id Id of the node: a church, location, group or ministry.
   */
  @PostMapping("organizations/{id}/invitations")
  @ResponseStatus(HttpStatus.CREATED)
  public CreateInvitationResponse create(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @RequestBody @Valid CreateInvitationRequest request) {
    var organizationId = new PartyId(id);
    authorize(jwt, organizationId);
    var result =
        createInvitationCommandHandler.handle(
            new CreateInvitationCommand(
                jwt.getSubject(),
                request.email(),
                organizationId,
                request.positionId() == null
                    ? null
                    : new AccountabilityTypeId(request.positionId()),
                request.personId() == null ? null : new PartyId(request.personId()),
                request.firstName(),
                request.lastName()));
    // The attempt right after the commit has already run: report how it went.
    var emailStatus =
        findOutboxStatusesQueryHandler
            .handle(new FindOutboxStatusesQuery(List.of(result.emailMessageId())))
            .of(result.emailMessageId());
    posthog.ifPresent(
        client ->
            client.capture(
                jwt.getSubject(),
                "invitation_created",
                PostHogCaptureOptions.builder()
                    .property("email_delivered", emailStatus == OutboxStatus.SENT)
                    .build()));
    return new CreateInvitationResponse(
        InvitationResponse.from(result.invitation().withEmailStatus(emailStatus)),
        emailStatus == OutboxStatus.SENT);
  }

  /**
   * Lists the invitations of a node that nobody accepted yet. Expired ones are included and flagged
   * by their status. Needs {@code invitations.send}.
   *
   * @param id Id of the node: a church, location, group or ministry.
   */
  @GetMapping("organizations/{id}/invitations")
  public List<InvitationResponse> ofOrganization(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    var organizationId = new PartyId(id);
    authorize(jwt, organizationId);
    return listInvitationsOfOrganizationQueryHandler
        .handle(new ListInvitationsOfOrganizationQuery(organizationId))
        .stream()
        .map(InvitationResponse::from)
        .toList();
  }

  /**
   * Cancels an invitation so its link stops working. Needs {@code invitations.send} on its node.
   *
   * @param id Id of the invitation.
   */
  @DeleteMapping("invitations/{id}")
  public ResponseEntity<Void> revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    var invitation = find(new InvitationId(id));
    authorize(jwt, invitation.organizationId());
    revokeInvitationCommandHandler.handle(new RevokeInvitationCommand(invitation.id()));
    return ResponseEntity.noContent().build();
  }

  /**
   * Shows what an invitation is for, to whoever opens the link of the email: the church and who
   * invites. No sign-in needed; 404 when the token is not valid.
   *
   * @param token The token in the link of the invitation email.
   */
  @GetMapping("public/invitations/{token}")
  public InvitationPreviewResponse preview(@PathVariable String token) {
    return findInvitationByTokenQueryHandler
        .handle(new FindInvitationByTokenQuery(token))
        .map(InvitationPreviewResponse::from)
        .orElseThrow(InvitationController::notFound);
  }

  /**
   * Accepts an invitation with the token of its link. The signed-in user's verified email must be
   * the invited one; the user then becomes that person of the node.
   *
   * @param token The token in the link of the invitation email.
   */
  @PostMapping("invitations/{token}/accept")
  public AcceptInvitationResponse accept(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String token,
      @RequestBody(required = false) @Valid AcceptInvitationRequest request) {
    var invitation =
        findInvitationByTokenQueryHandler
            .handle(new FindInvitationByTokenQuery(token))
            .orElseThrow(InvitationController::notFound);
    return accept(jwt, invitation.id(), request);
  }

  /** Lists the invitations waiting for the signed-in user, found by their verified email. */
  @GetMapping("me/invitations")
  public List<InvitationResponse> mine(@AuthenticationPrincipal Jwt jwt) {
    return findUserBySubjectQueryHandler
        .handle(new FindUserBySubjectQuery(jwt.getSubject()))
        .filter(user -> user.emailVerified())
        .map(
            user ->
                listInvitationsForEmailQueryHandler
                    .handle(new ListInvitationsForEmailQuery(user.email()))
                    .stream()
                    .map(InvitationResponse::from)
                    .toList())
        .orElse(List.of());
  }

  /**
   * Accepts one of the invitations waiting for the signed-in user. The user becomes that person of
   * the node.
   *
   * @param id Id of the invitation, from the invitations of the signed-in user.
   */
  @PostMapping("me/invitations/{id}/accept")
  public AcceptInvitationResponse acceptMine(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @RequestBody(required = false) @Valid AcceptInvitationRequest request) {
    return accept(jwt, new InvitationId(id), request);
  }

  private AcceptInvitationResponse accept(
      Jwt jwt, InvitationId id, AcceptInvitationRequest request) {
    var result =
        acceptInvitationCommandHandler.handle(
            new AcceptInvitationCommand(
                jwt.getSubject(),
                id,
                request == null ? null : request.firstName(),
                request == null ? null : request.lastName()));
    posthog.ifPresent(client -> client.capture(jwt.getSubject(), "invitation_accepted"));
    return AcceptInvitationResponse.from(result);
  }

  private static NoSuchElementException notFound() {
    return new NoSuchElementException("Invitation not found");
  }

  private InvitationResult find(InvitationId id) {
    return findInvitationByIdQueryHandler
        .handle(new FindInvitationByIdQuery(id))
        .orElseThrow(InvitationController::notFound);
  }

  private void authorize(Jwt jwt, PartyId organizationId) {
    authorizeQueryHandler.handle(
        new AuthorizeQuery(jwt.getSubject(), organizationId, Permission.INVITATIONS_SEND));
  }
}
