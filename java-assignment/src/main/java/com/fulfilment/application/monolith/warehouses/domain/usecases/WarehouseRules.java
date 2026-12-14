package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.common.exceptions.BusinessConflictException;
import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import java.util.List;

/**
 * Business rules shared by the create and replace use cases.
 *
 * <p>Rules about the request alone throw {@link DomainValidationException} (400); rules that
 * depend on what is already stored throw {@link BusinessConflictException} (409).
 */
final class WarehouseRules {

  private WarehouseRules() {}

  static void requireMandatoryAttributes(Warehouse warehouse) {
    if (warehouse == null) {
      throw new DomainValidationException("Warehouse data is required.");
    }
    if (isBlank(warehouse.businessUnitCode)) {
      throw new DomainValidationException("Business unit code is required.");
    }
    if (isBlank(warehouse.location)) {
      throw new DomainValidationException("Location is required.");
    }
    if (warehouse.capacity == null || warehouse.capacity <= 0) {
      throw new DomainValidationException("Capacity must be a positive number.");
    }
    if (warehouse.stock == null || warehouse.stock < 0) {
      throw new DomainValidationException("Stock must be zero or a positive number.");
    }
  }

  /** Location validation: the location must exist in the location catalogue. */
  static Location resolveLocation(LocationResolver locationResolver, String identifier) {
    Location location = locationResolver.resolveByIdentifier(identifier);
    if (location == null) {
      throw new DomainValidationException(
          "Location '" + identifier + "' is not a valid location.");
    }
    return location;
  }

  /**
   * Creation feasibility: the location must not already hold its maximum number of warehouses.
   *
   * @param activeAtLocation active warehouses at the location, excluding one being replaced
   */
  static void requireRoomForAnotherWarehouse(Location location, List<Warehouse> activeAtLocation) {
    if (activeAtLocation.size() >= location.maxNumberOfWarehouses) {
      throw new BusinessConflictException(
          "Location "
              + location.identification
              + " already has the maximum number of warehouses ("
              + location.maxNumberOfWarehouses
              + ").");
    }
  }

  /**
   * Capacity validation: the sum of the capacities of all warehouses at a location must not
   * exceed the location's maximum capacity.
   *
   * @param activeAtLocation active warehouses at the location, excluding one being replaced
   */
  static void requireCapacityAvailable(
      Location location, List<Warehouse> activeAtLocation, Warehouse candidate) {
    if (candidate.capacity > location.maxCapacity) {
      throw new DomainValidationException(
          "Capacity "
              + candidate.capacity
              + " exceeds the maximum capacity of location "
              + location.identification
              + " ("
              + location.maxCapacity
              + ").");
    }
    int usedCapacity =
        activeAtLocation.stream()
            .mapToInt(warehouse -> warehouse.capacity == null ? 0 : warehouse.capacity)
            .sum();
    int availableCapacity = location.maxCapacity - usedCapacity;
    if (candidate.capacity > availableCapacity) {
      throw new BusinessConflictException(
          "Location "
              + location.identification
              + " has "
              + Math.max(availableCapacity, 0)
              + " capacity left, but "
              + candidate.capacity
              + " was requested.");
    }
  }

  /** Stock validation: a warehouse cannot hold more stock than its capacity. */
  static void requireStockWithinCapacity(Warehouse warehouse) {
    if (warehouse.stock > warehouse.capacity) {
      throw new DomainValidationException(
          "Stock ("
              + warehouse.stock
              + ") exceeds the warehouse capacity ("
              + warehouse.capacity
              + ").");
    }
  }

  static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
