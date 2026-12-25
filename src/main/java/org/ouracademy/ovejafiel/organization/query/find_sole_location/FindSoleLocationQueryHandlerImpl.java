package org.ouracademy.ovejafiel.organization.query.find_sole_location;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.ouracademy.ovejafiel.organization.domain.Organization;
import org.ouracademy.ovejafiel.organization.repository.OrganizationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class FindSoleLocationQueryHandlerImpl implements FindSoleLocationQueryHandler {

  private final OrganizationRepository organizationRepository;

  @Override
  @Transactional(readOnly = true)
  public Optional<FindSoleLocationResult> handle(FindSoleLocationQuery query) {
    var locations =
        organizationRepository.findTop2ByParentIdAndType(
            query.churchId(), Organization.Type.LOCATION);
    return locations.size() == 1
        ? Optional.of(new FindSoleLocationResult(locations.getFirst().getId()))
        : Optional.empty();
  }
}
