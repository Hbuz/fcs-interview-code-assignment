package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.requireCapacityAvailable;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.requireMandatoryAttributes;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.requireRoomForAnotherWarehouse;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.resolveLocation;

import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.ReplaceWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import org.jboss.logging.Logger;

@ApplicationScoped
public class ReplaceWarehouseUseCase implements ReplaceWarehouseOperation {

  private static final Logger LOGGER = Logger.getLogger(ReplaceWarehouseUseCase.class);

  private final WarehouseStore warehouseStore;
  private final LocationResolver locationResolver;

  public ReplaceWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.locationResolver = locationResolver;
  }

  /**
   * Archives the active warehouse that has {@code newWarehouse.businessUnitCode} and creates
   * {@code newWarehouse} in its place, in one transaction.
   *
   * <p>Besides the creation rules, the replacement must be able to hold the stock of the warehouse
   * it replaces, and must take over exactly that stock. The replaced warehouse no longer counts
   * against the location's limits.
   */
  @Override
  @Transactional
  public void replace(Warehouse newWarehouse) {
    requireMandatoryAttributes(newWarehouse);

    Warehouse current = warehouseStore.findByBusinessUnitCode(newWarehouse.businessUnitCode);
    if (current == null) {
      throw new ResourceNotFoundException(
          "No active warehouse with business unit code "
              + newWarehouse.businessUnitCode
              + " to replace.");
    }

    // Capacity accommodation
    if (newWarehouse.capacity < current.stock) {
      throw new DomainValidationException(
          "The new warehouse capacity ("
              + newWarehouse.capacity
              + ") cannot accommodate the stock of the warehouse being replaced ("
              + current.stock
              + ").");
    }
    // Stock matching (together with the check above this also guarantees stock <= capacity)
    if (!newWarehouse.stock.equals(current.stock)) {
      throw new DomainValidationException(
          "The new warehouse stock ("
              + newWarehouse.stock
              + ") must match the stock of the warehouse being replaced ("
              + current.stock
              + ").");
    }

    Location location = resolveLocation(locationResolver, newWarehouse.location);
    List<Warehouse> otherActiveAtLocation =
        warehouseStore.findActiveByLocation(location.identification).stream()
            .filter(warehouse -> !warehouse.id.equals(current.id))
            .toList();
    requireRoomForAnotherWarehouse(location, otherActiveAtLocation);
    requireCapacityAvailable(location, otherActiveAtLocation, newWarehouse);

    LocalDateTime now = LocalDateTime.now();

    // archive first: only one active warehouse may hold a business unit code at any time
    current.archivedAt = now;
    warehouseStore.update(current);

    newWarehouse.id = null;
    newWarehouse.createdAt = now;
    newWarehouse.archivedAt = null;
    warehouseStore.create(newWarehouse);

    LOGGER.infof(
        "Warehouse %s replaced: id %d archived, id %d created at %s",
        newWarehouse.businessUnitCode,
        current.id,
        newWarehouse.id,
        newWarehouse.location);
  }
}
