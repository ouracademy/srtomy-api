package org.ouracademy.ovejafiel.user.controller.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.UUID;
import org.ouracademy.ovejafiel.iam.query.find_accessible_organizations.AccessibleOrganizationResult;
import org.ouracademy.ovejafiel.organization.domain.Organization;

/**
 * A node of the user's trees; the client builds the tree from {@code parentId}.
 *
 * @param locationCount How many locations the church has, counting those the user cannot see. Only
 *     on church rows, and absent while the single-location function is not available.
 */
public record MyOrganizationResponse(
    UUID id,
    String name,
    Organization.Type type,
    UUID parentId,
    boolean accessible,
    List<String> roles,
    @JsonInclude(JsonInclude.Include.NON_NULL) Long locationCount) {

  public static MyOrganizationResponse from(
      AccessibleOrganizationResult result, Long locationCount) {
    return new MyOrganizationResponse(
        result.id().value(),
        result.name(),
        result.type(),
        result.parentId() == null ? null : result.parentId().value(),
        result.accessible(),
        result.roles(),
        locationCount);
  }
}
