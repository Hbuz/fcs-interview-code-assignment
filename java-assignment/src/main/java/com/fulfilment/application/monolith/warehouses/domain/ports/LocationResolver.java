package com.fulfilment.application.monolith.warehouses.domain.ports;

import com.fulfilment.application.monolith.warehouses.domain.models.Location;

public interface LocationResolver {

  /**
   * @param identifier the location identifier, for example {@code AMSTERDAM-001}
   * @return the matching location, or {@code null} when no location has that identifier
   */
  Location resolveByIdentifier(String identifier);
}
