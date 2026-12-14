package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import java.util.Map;

/**
 * A small, explicit location catalogue for the use case tests, so that each test states the
 * limits it relies on instead of depending on the production catalogue.
 */
final class TestLocations {

  /** Holds 1 warehouse, 100 capacity. */
  static final String SINGLE = "SINGLE-001";

  /** Holds 3 warehouses, 100 capacity in total. */
  static final String SHARED = "SHARED-001";

  /** Holds 2 warehouses, 50 capacity in total. */
  static final String SMALL = "SMALL-001";

  static final String UNKNOWN = "UNKNOWN-001";

  private static final Map<String, Location> LOCATIONS =
      Map.of(
          SINGLE, new Location(SINGLE, 1, 100),
          SHARED, new Location(SHARED, 3, 100),
          SMALL, new Location(SMALL, 2, 50));

  static final LocationResolver RESOLVER = LOCATIONS::get;

  private TestLocations() {}
}
