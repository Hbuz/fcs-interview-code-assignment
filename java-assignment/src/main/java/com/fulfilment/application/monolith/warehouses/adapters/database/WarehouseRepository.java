package com.fulfilment.application.monolith.warehouses.adapters.database;

import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.Objects;

@ApplicationScoped
public class WarehouseRepository implements WarehouseStore, PanacheRepository<DbWarehouse> {

  private static final String ACTIVE = "archivedAt is null";

  @Override
  public List<Warehouse> getAll() {
    return list(ACTIVE, Sort.by("businessUnitCode")).stream()
        .map(DbWarehouse::toWarehouse)
        .toList();
  }

  @Override
  public void create(Warehouse warehouse) {
    DbWarehouse entity = DbWarehouse.fromWarehouse(warehouse);
    persist(entity);
    warehouse.id = entity.id;
  }

  /**
   * Flushes immediately. Hibernate runs INSERTs before UPDATEs when it flushes, so without this a
   * replacement would be inserted while the warehouse it replaces is still active, and the unique
   * index on active business unit codes would reject it. Optimistic-lock conflicts also surface
   * here instead of at commit.
   */
  @Override
  public void update(Warehouse warehouse) {
    findStored(warehouse).copyFrom(warehouse);
    flush();
  }

  @Override
  public void remove(Warehouse warehouse) {
    delete(findStored(warehouse));
  }

  @Override
  public Warehouse findByBusinessUnitCode(String buCode) {
    return find("businessUnitCode = ?1 and " + ACTIVE, buCode)
        .firstResultOptional()
        .map(DbWarehouse::toWarehouse)
        .orElse(null);
  }

  @Override
  public Warehouse findActiveById(Long id) {
    return find("id = ?1 and " + ACTIVE, id)
        .firstResultOptional()
        .map(DbWarehouse::toWarehouse)
        .orElse(null);
  }

  @Override
  public List<Warehouse> findActiveByLocation(String location) {
    return list("location = ?1 and " + ACTIVE, location).stream()
        .map(DbWarehouse::toWarehouse)
        .toList();
  }

  private DbWarehouse findStored(Warehouse warehouse) {
    Objects.requireNonNull(warehouse.id, "warehouse id is required to locate the stored row");
    return findByIdOptional(warehouse.id)
        .orElseThrow(
            () -> new ResourceNotFoundException("Warehouse with id " + warehouse.id + " not found"));
  }
}
