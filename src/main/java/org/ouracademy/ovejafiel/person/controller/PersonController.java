package org.ouracademy.ovejafiel.person.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import org.ouracademy.ovejafiel.accountability.command.set_node_membership.SetNodeMembershipCommand;
import org.ouracademy.ovejafiel.accountability.command.set_node_membership.SetNodeMembershipCommandHandler;
import org.ouracademy.ovejafiel.accountability.domain.AccountabilityTypeId;
import org.ouracademy.ovejafiel.accountability.query.find_organizations_of_member.FindOrganizationsOfMemberQuery;
import org.ouracademy.ovejafiel.accountability.query.find_organizations_of_member.FindOrganizationsOfMemberQueryHandler;
import org.ouracademy.ovejafiel.iam.domain.Permission;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQuery;
import org.ouracademy.ovejafiel.iam.query.authorize.AuthorizeQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQuery;
import org.ouracademy.ovejafiel.organization.query.find_church_of_organization.FindChurchOfOrganizationQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_ancestors.FindOrganizationAncestorsQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_ancestors.FindOrganizationAncestorsQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_organization_subtree.FindOrganizationSubtreeQuery;
import org.ouracademy.ovejafiel.organization.query.find_organization_subtree.FindOrganizationSubtreeQueryHandler;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQuery;
import org.ouracademy.ovejafiel.organization.query.find_sole_location.FindSoleLocationQueryHandler;
import org.ouracademy.ovejafiel.party.domain.PartyId;
import org.ouracademy.ovejafiel.person.command.PersonInfo;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonCommand;
import org.ouracademy.ovejafiel.person.command.create_person.CreatePersonCommandHandler;
import org.ouracademy.ovejafiel.person.command.delete_person.DeletePersonCommand;
import org.ouracademy.ovejafiel.person.command.delete_person.DeletePersonCommandHandler;
import org.ouracademy.ovejafiel.person.command.restore_person.RestorePersonCommand;
import org.ouracademy.ovejafiel.person.command.restore_person.RestorePersonCommandHandler;
import org.ouracademy.ovejafiel.person.command.update_person.UpdatePersonCommand;
import org.ouracademy.ovejafiel.person.command.update_person.UpdatePersonCommandHandler;
import org.ouracademy.ovejafiel.person.controller.dto.CreatePersonRequest;
import org.ouracademy.ovejafiel.person.controller.dto.MembershipRequest;
import org.ouracademy.ovejafiel.person.controller.dto.MembershipResponse;
import org.ouracademy.ovejafiel.person.controller.dto.PersonMatchResponse;
import org.ouracademy.ovejafiel.person.controller.dto.PersonResponse;
import org.ouracademy.ovejafiel.person.controller.dto.UpdatePersonRequest;
import org.ouracademy.ovejafiel.person.domain.MemberState;
import org.ouracademy.ovejafiel.person.query.find_person_by_id.FindPersonByIdQuery;
import org.ouracademy.ovejafiel.person.query.find_person_by_id.FindPersonByIdQueryHandler;
import org.ouracademy.ovejafiel.person.query.find_person_matches.FindPersonMatchesQuery;
import org.ouracademy.ovejafiel.person.query.find_person_matches.FindPersonMatchesQueryHandler;
import org.ouracademy.ovejafiel.person.query.get_person_memberships.GetPersonMembershipsQuery;
import org.ouracademy.ovejafiel.person.query.get_person_memberships.GetPersonMembershipsQueryHandler;
import org.ouracademy.ovejafiel.person.query.search_people.SearchPeopleQuery;
import org.ouracademy.ovejafiel.person.query.search_people.SearchPeopleQueryHandler;
import org.ouracademy.ovejafiel.shared.domain.ConflictException;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlagRegistry;
import org.ouracademy.ovejafiel.shared.flags.FeatureFlags;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("people")
@AllArgsConstructor
@Tag(name = "people")
public class PersonController {

  SearchPeopleQueryHandler searchPeopleQueryHandler;
  FindPersonByIdQueryHandler findPersonByIdQueryHandler;
  CreatePersonCommandHandler createPersonCommandHandler;
  UpdatePersonCommandHandler updatePersonCommandHandler;
  FindOrganizationsOfMemberQueryHandler findOrganizationsOfMemberQueryHandler;
  AuthorizeQueryHandler authorizeQueryHandler;
  DeletePersonCommandHandler deletePersonCommandHandler;
  RestorePersonCommandHandler restorePersonCommandHandler;
  FindPersonMatchesQueryHandler findPersonMatchesQueryHandler;
  FindOrganizationSubtreeQueryHandler findOrganizationSubtreeQueryHandler;
  FindChurchOfOrganizationQueryHandler findChurchOfOrganizationQueryHandler;
  FindOrganizationAncestorsQueryHandler findOrganizationAncestorsQueryHandler;
  SetNodeMembershipCommandHandler setNodeMembershipCommandHandler;
  GetPersonMembershipsQueryHandler getPersonMembershipsQueryHandler;
  FindSoleLocationQueryHandler findSoleLocationQueryHandler;
  FeatureFlags featureFlags;

  /**
   * Searches the people of a node, one page at a time. Filters by part of the name and by how
   * involved they are. Needs {@code members.read} on the node.
   *
   * @param organizationId Id of the node (church, location, group or ministry) whose people are
   *     listed.
   * @param searchText Part of a first or last name; upper and lower case are the same. Optional.
   * @param memberState Only the people in this state in the node. Optional.
   */
  @GetMapping
  public Page<PersonResponse> findAll(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = true) UUID organizationId,
      String searchText,
      @RequestParam(required = false) MemberState memberState,
      @ParameterObject Pageable pageable) {
    authorize(jwt, new PartyId(organizationId), Permission.MEMBERS_READ);
    var result =
        searchPeopleQueryHandler.handle(
            new SearchPeopleQuery(new PartyId(organizationId), searchText, memberState, pageable));
    return result
        .people()
        .map(person -> PersonResponse.from(person, result.states().get(person.id())));
  }

  /**
   * Lists the nodes a person belongs to, with their state, leadership and positions in each. Only
   * the nodes whose people the caller can read are included.
   *
   * @param id Id of the person.
   */
  @GetMapping("{id}/memberships")
  public List<MembershipResponse> memberships(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    authorizeQueryHandler.handle(
        new AuthorizeQuery(jwt.getSubject(), organizationsOf(id), Permission.MEMBERS_READ));
    return getPersonMembershipsQueryHandler
        .handle(new GetPersonMembershipsQuery(new PartyId(id)))
        .stream()
        .filter(membership -> canRead(jwt, membership.organizationId()))
        .map(MembershipResponse::from)
        .toList();
  }

  /**
   * Puts an existing person in a node (a location, group or ministry) with a state, or changes the
   * state they have there. The person must already belong to the same church; the church and the
   * nodes in between get to know them too. Needs {@code members.write} on the node.
   *
   * @param id Id of the person.
   * @param organizationId Id of the node the person is put in.
   */
  @PutMapping("{id}/memberships/{organizationId}")
  @ResponseStatus(code = HttpStatus.NO_CONTENT)
  public void setMembership(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @PathVariable UUID organizationId,
      @RequestBody @Valid MembershipRequest request) {
    var node = new PartyId(organizationId);
    authorize(jwt, node, Permission.MEMBERS_WRITE);
    var person = new PartyId(id);
    findPersonByIdQueryHandler
        .handle(new FindPersonByIdQuery(person))
        .orElseThrow(() -> new NoSuchElementException("Person not found: " + id));
    var churchId =
        findChurchOfOrganizationQueryHandler
            .handle(new FindChurchOfOrganizationQuery(node))
            .orElseThrow(
                () -> new NoSuchElementException("Organization not found: " + organizationId))
            .churchId();
    // Otherwise a writer of one church could take in anyone by naming their id.
    var church =
        findOrganizationSubtreeQueryHandler
            .handle(new FindOrganizationSubtreeQuery(churchId))
            .ids();
    if (organizationsOf(id).stream().noneMatch(church::contains)) {
      throw new AccessDeniedException("La persona no pertenece a esta iglesia");
    }
    setNodeMembershipCommandHandler.handle(
        new SetNodeMembershipCommand(
            person,
            node,
            findOrganizationAncestorsQueryHandler
                .handle(new FindOrganizationAncestorsQuery(node))
                .ids(),
            request.getMemberState().typeId()));
  }

  /**
   * Gets the record of one person: name, phone, email, birthdate and the rest of their details.
   * Needs {@code members.read} on any node the person belongs to.
   *
   * @param id Id of the person.
   */
  @GetMapping("{id}")
  public ResponseEntity<PersonResponse> findById(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    // A person may belong to several nodes; reading it needs the permission on any of them.
    authorizeQueryHandler.handle(
        new AuthorizeQuery(jwt.getSubject(), organizationsOf(id), Permission.MEMBERS_READ));
    return ResponseEntity.of(
        findPersonByIdQueryHandler
            .handle(new FindPersonByIdQuery(new PartyId(id)))
            .map(PersonResponse::from));
  }

  /**
   * Registers a new person in a node and returns their id. Look for people who look alike first
   * ({@code GET /v1/people/matches}) so nobody is registered twice. Needs {@code members.write} on
   * the node. When the church already has as many people as its plan allows, it answers 402 {@code
   * limit.people} and nobody is registered.
   */
  @PostMapping
  @ResponseStatus(code = HttpStatus.CREATED)
  public UUID create(
      @AuthenticationPrincipal Jwt jwt, @RequestBody @Valid CreatePersonRequest request) {
    var organizationId = new PartyId(request.getOrganizationId());
    authorize(jwt, organizationId, Permission.MEMBERS_WRITE);
    return createPersonCommandHandler
        .handle(
            new CreatePersonCommand(
                jwt.getSubject(),
                info(request),
                organizationId,
                positionIds(request.getPositionIds()),
                request.getMemberState()))
        .id()
        .value();
  }

  /**
   * Changes the record of a person. Send the whole record, not only what changes: a field left out
   * is cleared. {@code organizationId} must be a node the person belongs to. Needs {@code
   * members.write} on that node.
   *
   * @param id Id of the person.
   */
  @PutMapping("{id}")
  public ResponseEntity<UUID> edit(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @RequestBody @Valid UpdatePersonRequest request) {
    var organizationId = new PartyId(request.getOrganizationId());
    authorize(jwt, organizationId, Permission.MEMBERS_WRITE);
    // Otherwise a writer of one node could edit anyone by naming their own node.
    if (!organizationsOf(id).contains(organizationId)) {
      throw new AccessDeniedException("La persona no pertenece a este grupo");
    }
    return ResponseEntity.of(
        updatePersonCommandHandler
            .handle(
                new UpdatePersonCommand(
                    jwt.getSubject(),
                    new PartyId(id),
                    info(request),
                    organizationId,
                    positionIds(request.getPositionIds()),
                    request.getMemberState()))
            .map(result -> result.id().value()));
  }

  /**
   * Finds people of the church who look like the one about to be registered, by name or email.
   * Removed people are included, so they can be restored instead of creating a duplicate. Needs
   * {@code members.write} on the node.
   *
   * @param organizationId Id of the node where the person would be registered.
   * @param searchText The name of the person being registered. Optional.
   * @param email The email of the person being registered. Optional.
   */
  @GetMapping("matches")
  public List<PersonMatchResponse> findMatches(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam UUID organizationId,
      @RequestParam(required = false) String searchText,
      @RequestParam(required = false) String email) {
    var node = new PartyId(organizationId);
    authorize(jwt, node, Permission.MEMBERS_WRITE);
    return findPersonMatchesQueryHandler
        .handle(new FindPersonMatchesQuery(node, searchText, email))
        .matches()
        .stream()
        .map(PersonMatchResponse::from)
        .toList();
  }

  /**
   * Removes a person from a node and from what hangs from it. From the church itself it removes
   * them from the church altogether; if the person has an account it answers 409 {@code
   * PERSON_HAS_ACCOUNT} until {@code confirmUnlinkUser} is sent. Needs {@code members.delete} on
   * the node. While the single-location function is available, removing from the only location of a
   * church is removing from the church, and the permission is then needed on the church.
   *
   * @param id Id of the person.
   * @param organizationId Id of the node the person is removed from.
   * @param confirmUnlinkUser true to remove a person who has an account; the account loses its
   *     access to the church.
   */
  @DeleteMapping("{id}")
  @ResponseStatus(code = HttpStatus.NO_CONTENT)
  public void delete(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID id,
      @RequestParam UUID organizationId,
      @RequestParam(defaultValue = "false") boolean confirmUnlinkUser) {
    var node = nodeToRemoveFrom(new PartyId(organizationId));
    authorize(jwt, node, Permission.MEMBERS_DELETE);
    // Otherwise a deleter of one node could remove anyone by naming their own node.
    var subtree =
        findOrganizationSubtreeQueryHandler.handle(new FindOrganizationSubtreeQuery(node)).ids();
    if (organizationsOf(id).stream().noneMatch(subtree::contains)) {
      throw new AccessDeniedException("La persona no pertenece a este grupo");
    }
    var result =
        deletePersonCommandHandler.handle(
            new DeletePersonCommand(new PartyId(id), node, confirmUnlinkUser));
    switch (result.outcome()) {
      case NOT_FOUND -> throw new NoSuchElementException("Person not found: " + id);
      case REQUIRES_USER_UNLINK ->
          throw new ConflictException(
              "PERSON_HAS_ACCOUNT",
              "La persona tiene una cuenta. Si la eliminas, perderá el acceso a esta iglesia.");
      case DELETED, REMOVED_FROM_NODE -> {
        // done
      }
    }
  }

  /**
   * Brings back a removed person as a visitor of a node. It is a new membership; their history is
   * kept. Needs {@code members.write} on the node. When the church already has as many people as
   * its plan allows and does not count this person, it answers 402 {@code limit.people}.
   *
   * @param id Id of the person.
   * @param organizationId Id of the node the person comes back to.
   */
  @PostMapping("{id}/restore")
  public UUID restore(
      @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestParam UUID organizationId) {
    var node = new PartyId(organizationId);
    authorize(jwt, node, Permission.MEMBERS_WRITE);
    return restorePersonCommandHandler
        .handle(new RestorePersonCommand(new PartyId(id), node))
        .id()
        .value();
  }

  /** The only location of a church is that church, so removing from it removes from the church. */
  private PartyId nodeToRemoveFrom(PartyId node) {
    if (!featureFlags.isEnabled(FeatureFlagRegistry.SINGLE_LOCATION)) {
      return node;
    }
    return findChurchOfOrganizationQueryHandler
        .handle(new FindChurchOfOrganizationQuery(node))
        .map(church -> church.churchId())
        .filter(
            churchId ->
                findSoleLocationQueryHandler
                    .handle(new FindSoleLocationQuery(churchId))
                    .filter(sole -> sole.locationId().equals(node))
                    .isPresent())
        .orElse(node);
  }

  private static PersonInfo info(CreatePersonRequest request) {
    return new PersonInfo(
        request.getFirstName(),
        request.getLastName(),
        request.getPhoneNumber(),
        request.getEmail(),
        request.getAge(),
        request.getBirthdate(),
        request.getHasBeenBaptized(),
        request.getWhatsappConsent());
  }

  private boolean canRead(Jwt jwt, PartyId organizationId) {
    try {
      authorize(jwt, organizationId, Permission.MEMBERS_READ);
      return true;
    } catch (AccessDeniedException e) {
      return false;
    }
  }

  private void authorize(Jwt jwt, PartyId organizationId, Permission permission) {
    authorizeQueryHandler.handle(new AuthorizeQuery(jwt.getSubject(), organizationId, permission));
  }

  private List<PartyId> organizationsOf(UUID personId) {
    return findOrganizationsOfMemberQueryHandler
        .handle(new FindOrganizationsOfMemberQuery(new PartyId(personId)))
        .organizationIds();
  }

  private static Set<AccountabilityTypeId> positionIds(Set<UUID> ids) {
    return ids.stream().map(AccountabilityTypeId::new).collect(Collectors.toSet());
  }
}
