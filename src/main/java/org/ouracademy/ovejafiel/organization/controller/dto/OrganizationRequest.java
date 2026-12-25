package org.ouracademy.ovejafiel.organization.controller.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import lombok.Data;
import org.ouracademy.ovejafiel.organization.domain.MemberVisibility;
import org.ouracademy.ovejafiel.shared.PhoneNumber;
import org.ouracademy.ovejafiel.shared.PhoneNumbers;

@Data
public class OrganizationRequest {
  /** Name of the node. */
  @NotBlank String name;

  /** What the node is about. Optional. */
  String description;

  /** Street address where it meets. Optional. */
  String address;

  /**
   * Contact phone number in international format: {@code +}, country code and number, 8 to 15
   * digits, with spaces or dashes allowed between digits (+51 987 654 321). Stored as sent.
   * Optional: a country code alone (+51) counts as no phone.
   */
  @PhoneNumber String phoneNumber;

  /** Its website and social networks. Optional. */
  @Valid SocialLinksRequest socialLinks;

  /**
   * When the node meets (free text). Ignored, and the stored text kept, while the schedule is built
   * from the regular meetings: there, mark the recurring event with {@code regularMeeting}.
   */
  String schedule;

  /** Who sees the list of people; omitted keeps the current one (public for a new node). */
  MemberVisibility memberVisibility;

  /** Whether the public page shows the org chart; omitted keeps the current value. */
  Boolean showOrgChart;

  /**
   * Id of the node it hangs from: the church of a location, or the location, group or ministry of a
   * group or ministry.
   */
  UUID parentId;

  public void setPhoneNumber(String phoneNumber) {
    this.phoneNumber = PhoneNumbers.orNone(phoneNumber);
  }
}
