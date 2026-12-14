package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.requireCapacityAvailable;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.requireMandatoryAttributes;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.requireRoomForAnotherWarehouse;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.requireStockWithinCapacity;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.WarehouseRules.resolveLocation;

import com.fulfilment.application.monolith.common.exceptions.BusinessConflictException;
import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.CreateWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import org.jboss.logging.Logger;

@ApplicationScoped
public class CreateWarehouseUseCase implements CreateWarehouseOperation {

  private static final Logger LOGGER = Logger.getLogger(CreateWarehouseUseCase.class);

  private final WarehouseStore warehouseStore;
  private final LocationResolver locationResolver;

  public CreateWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.locationResolver = locationResolver;
  }

  /**
   * Creates a warehouse after checking, in order: mandatory attributes, business unit code
   * uniqueness, location validity, creation feasibility, location capacity and stock.
   *
   * <p>On success {@code warehouse} carries its generated id and creation timestamp.
   */
  @Override
  @Transactional
  public void create(Warehouse warehouse) {
    requireMandatoryAttributes(warehouse);

    if (warehouseStore.findByBusinessUnitCode(warehouse.businessUnitCode) != null) {
      throw new BusinessConflictException(
          "A warehouse with business unit code " + warehouse.businessUnitCode + " already exists.");
    }

    Location location = resolveLocation(locationResolver, warehouse.location);
    List<Warehouse> activeAtLocation = warehouseStore.findActiveByLocation(location.identification);
    requireRoomForAnotherWarehouse(location, activeAtLocation);
    requireCapacityAvailable(location, activeAtLocation, warehouse);
    requireStockWithinCapacity(warehouse);

    warehouse.id = null;
    warehouse.createdAt = LocalDateTime.now();
    warehouse.archivedAt = null;
    warehouseStore.create(warehouse);

    LOGGER.infof(
        "Warehouse %s created at %s (capacity %d, stock %d)",
        warehouse.businessUnitCode,
        warehouse.location,
        warehouse.capacity,
        warehouse.stock);
  }
}
