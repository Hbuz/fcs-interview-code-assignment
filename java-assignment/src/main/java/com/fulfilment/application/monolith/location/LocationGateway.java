package com.fulfilment.application.monolith.location;

import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;

/**
 * Static catalogue of the locations where warehouses can be opened. In a real system this would be
 * backed by a master-data service; the port ({@link LocationResolver}) keeps that swap invisible to
 * the warehouse use cases.
 */
@ApplicationScoped
public class LocationGateway implements LocationResolver {

  private static final List<Location> locations =
      List.of(
          new Location("ZWOLLE-001", 1, 40),
          new Location("ZWOLLE-002", 2, 50),
          new Location("AMSTERDAM-001", 5, 100),
          new Location("AMSTERDAM-002", 3, 75),
          new Location("TILBURG-001", 1, 40),
          new Location("HELMOND-001", 1, 45),
          new Location("EINDHOVEN-001", 2, 70),
          new Location("VETSBY-001", 1, 90));

  /**
   * Finds a location by its exact identifier (for example {@code ZWOLLE-001}).
   *
   * @return the location, or {@code null} when the identifier is blank or unknown
   */
  @Override
  public Location resolveByIdentifier(String identifier) {
    if (identifier == null || identifier.isBlank()) {
      return null;
    }
    return locations.stream()
        .filter(location -> location.identification.equals(identifier))
        .findFirst()
        .orElse(null);
  }
}
