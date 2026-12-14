package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Test double for the {@link WarehouseStore} port that behaves like the database adapter: it
 * assigns ids and hands out copies, so a use case only changes stored data through the port.
 */
class InMemoryWarehouseStore implements WarehouseStore {

  private final Map<Long, Warehouse> rows = new LinkedHashMap<>();
  private long nextId = 1;

  /** Seeds an active warehouse and returns a copy of what was stored. */
  Warehouse givenActive(String businessUnitCode, String location, int capacity, int stock) {
    Warehouse warehouse = warehouse(businessUnitCode, location, capacity, stock);
    warehouse.createdAt = LocalDateTime.now().minusYears(1);
    create(warehouse);
    return copy(warehouse);
  }

  /** Seeds an archived warehouse and returns a copy of what was stored. */
  Warehouse givenArchived(String businessUnitCode, String location, int capacity, int stock) {
    Warehouse warehouse = givenActive(businessUnitCode, location, capacity, stock);
    warehouse.archivedAt = LocalDateTime.now().minusMonths(1);
    update(warehouse);
    return warehouse;
  }

  /** Every stored row, archived ones included. */
  List<Warehouse> allRows() {
    return rows.values().stream().map(InMemoryWarehouseStore::copy).toList();
  }

  Warehouse row(Long id) {
    return copy(rows.get(id));
  }

  static Warehouse warehouse(String businessUnitCode, String location, int capacity, int stock) {
    Warehouse warehouse = new Warehouse();
    warehouse.businessUnitCode = businessUnitCode;
    warehouse.location = location;
    warehouse.capacity = capacity;
    warehouse.stock = stock;
    return warehouse;
  }

  @Override
  public List<Warehouse> getAll() {
    return active().toList();
  }

  @Override
  public void create(Warehouse warehouse) {
    warehouse.id = nextId++;
    rows.put(warehouse.id, copy(warehouse));
  }

  @Override
  public void update(Warehouse warehouse) {
    Objects.requireNonNull(warehouse.id);
    if (!rows.containsKey(warehouse.id)) {
      throw new ResourceNotFoundException("Warehouse with id " + warehouse.id + " not found");
    }
    rows.put(warehouse.id, copy(warehouse));
  }

  @Override
  public void remove(Warehouse warehouse) {
    rows.remove(warehouse.id);
  }

  @Override
  public Warehouse findByBusinessUnitCode(String buCode) {
    return active().filter(w -> w.businessUnitCode.equals(buCode)).findFirst().orElse(null);
  }

  @Override
  public Warehouse findActiveById(Long id) {
    return active().filter(w -> w.id.equals(id)).findFirst().orElse(null);
  }

  @Override
  public List<Warehouse> findActiveByLocation(String location) {
    return new ArrayList<>(active().filter(w -> w.location.equals(location)).toList());
  }

  private Stream<Warehouse> active() {
    return rows.values().stream().filter(w -> w.archivedAt == null).map(InMemoryWarehouseStore::copy);
  }

  private static Warehouse copy(Warehouse source) {
    if (source == null) {
      return null;
    }
    Warehouse copy = new Warehouse();
    copy.id = source.id;
    copy.businessUnitCode = source.businessUnitCode;
    copy.location = source.location;
    copy.capacity = source.capacity;
    copy.stock = source.stock;
    copy.createdAt = source.createdAt;
    copy.archivedAt = source.archivedAt;
    return copy;
  }
}
