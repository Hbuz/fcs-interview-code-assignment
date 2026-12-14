package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.ArchiveWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import org.jboss.logging.Logger;

@ApplicationScoped
public class ArchiveWarehouseUseCase implements ArchiveWarehouseOperation {

  private static final Logger LOGGER = Logger.getLogger(ArchiveWarehouseUseCase.class);

  private final WarehouseStore warehouseStore;

  public ArchiveWarehouseUseCase(WarehouseStore warehouseStore) {
    this.warehouseStore = warehouseStore;
  }

  /**
   * Archives the active warehouse with {@code warehouse.businessUnitCode}. The row is kept as
   * history; it just stops being an active unit.
   *
   * <p>The stored state is re-read inside the transaction rather than trusting the caller's copy.
   * When the caller's copy has an id, it must still be the active warehouse: this prevents a stale
   * request from archiving a replacement that was created in the meantime.
   */
  @Override
  @Transactional
  public void archive(Warehouse warehouse) {
    if (warehouse == null || WarehouseRules.isBlank(warehouse.businessUnitCode)) {
      throw new DomainValidationException("A warehouse with a business unit code is required.");
    }

    Warehouse current = warehouseStore.findByBusinessUnitCode(warehouse.businessUnitCode);
    if (current == null || (warehouse.id != null && !warehouse.id.equals(current.id))) {
      throw new ResourceNotFoundException(
          "No active warehouse with business unit code "
              + warehouse.businessUnitCode
              + " to archive.");
    }

    current.archivedAt = LocalDateTime.now();
    warehouseStore.update(current);
    warehouse.archivedAt = current.archivedAt;

    LOGGER.infof("Warehouse %s (id %d) archived", current.businessUnitCode, current.id);
  }
}
