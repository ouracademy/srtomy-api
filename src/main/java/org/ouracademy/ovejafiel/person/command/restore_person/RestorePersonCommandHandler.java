package org.ouracademy.ovejafiel.person.command.restore_person;

public interface RestorePersonCommandHandler {
  /**
   * @throws java.util.NoSuchElementException when the person or the organization does not exist
   * @throws org.ouracademy.ovejafiel.shared.domain.ConflictException when the person already
   *     belongs to the organization
   * @throws org.ouracademy.ovejafiel.shared.domain.PlanLimitException when the church does not
   *     count the person and its plan has no room for one more
   */
  RestorePersonResult handle(RestorePersonCommand command);
}
