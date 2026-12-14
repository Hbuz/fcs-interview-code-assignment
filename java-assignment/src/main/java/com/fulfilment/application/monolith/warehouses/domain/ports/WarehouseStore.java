package com.fulfilment.application.monolith.warehouses.domain.ports;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import java.util.List;

/**
 * Persistence port for warehouses.
 *
 * <p>Archived warehouses are kept as history, but they are not warehouse units any more: every
 * query method below returns <strong>active</strong> (non-archived) warehouses only.
 */
public interface WarehouseStore {

  /** All active warehouses. */
  List<Warehouse> getAll();

  /** Stores a new warehouse and assigns its generated {@link Warehouse#id}. */
  void create(Warehouse warehouse);

  /** Saves every attribute of the stored warehouse identified by {@link Warehouse#id}. */
  void update(Warehouse warehouse);

  /** Physically deletes the warehouse identified by {@link Warehouse#id}. */
  void remove(Warehouse warehouse);

  /** The active warehouse with this business unit code, or {@code null}. */
  Warehouse findByBusinessUnitCode(String buCode);

  /** The active warehouse with this technical id, or {@code null}. */
  Warehouse findActiveById(Long id);

  /** All active warehouses at the given location. */
  List<Warehouse> findActiveByLocation(String location);
}
