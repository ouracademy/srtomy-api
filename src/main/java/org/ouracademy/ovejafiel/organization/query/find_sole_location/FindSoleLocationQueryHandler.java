package org.ouracademy.ovejafiel.organization.query.find_sole_location;

import java.util.Optional;

public interface FindSoleLocationQueryHandler {
  Optional<FindSoleLocationResult> handle(FindSoleLocationQuery query);
}
