package org.ouracademy.ovejafiel.organization.controller.dto;

import java.time.LocalDateTime;
import java.util.UUID;
import org.ouracademy.ovejafiel.organization.domain.MemberVisibility;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.domain.SocialLinks;
import org.ouracademy.ovejafiel.organization.query.FindOrganizationResult;

public record OrganizationResponse(
    UUID id,
    String name,
    String description,
    String phoneNumber,
    String address,
    Organization.Type type,
    UUID parentId,
    SocialLinks socialLinks,
    String schedule,
    MemberVisibility memberVisibility,
    boolean showOrgChart,
    /** Address of the public page: {@code /g/{slug}}. */
    String slug,
    LocalDateTime createDate,
    LocalDateTime lastModifiedDate) {

  public static OrganizationResponse from(FindOrganizationResult result) {
    return new OrganizationResponse(
        result.id().value(),
        result.name(),
        result.description(),
        result.phoneNumber(),
        result.address(),
        result.type(),
        result.parentId() == null ? null : result.parentId().value(),
        result.socialLinks(),
        result.schedule(),
        result.memberVisibility(),
        result.showOrgChart(),
        result.slug(),
        result.createDate(),
        result.lastModifiedDate());
  }

  /** The same node without its free-text schedule. */
  public OrganizationResponse withoutSchedule() {
    return new OrganizationResponse(
        id,
        name,
        description,
        phoneNumber,
        address,
        type,
        parentId,
        socialLinks,
        null,
        memberVisibility,
        showOrgChart,
        slug,
        createDate,
        lastModifiedDate);
  }
}
