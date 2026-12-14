package com.fulfilment.application.monolith.warehouses.adapters.database;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** Each test runs in a transaction that is rolled back afterwards. */
@QuarkusTest
@TestTransaction
class WarehouseRepositoryTest {

  @Inject WarehouseRepository repository;

  @Test
  void createAssignsAnIdAndTheWarehouseCanBeFoundByEveryActiveQuery() {
    Warehouse warehouse = warehouse("REPO.001", "ZWOLLE-002");

    repository.create(warehouse);

    assertThat(warehouse.id).isNotNull();
    assertThat(repository.findActiveById(warehouse.id).businessUnitCode).isEqualTo("REPO.001");
    assertThat(repository.findByBusinessUnitCode("REPO.001").id).isEqualTo(warehouse.id);
    assertThat(repository.findActiveByLocation("ZWOLLE-002"))
        .extracting(w -> w.businessUnitCode)
        .contains("REPO.001");
    assertThat(repository.getAll()).extracting(w -> w.businessUnitCode).contains("REPO.001");
  }

  @Test
  void archivedWarehousesAreKeptButHiddenFromActiveQueries() {
    Warehouse warehouse = warehouse("REPO.002", "ZWOLLE-002");
    repository.create(warehouse);

    warehouse.archivedAt = LocalDateTime.now();
    repository.update(warehouse);

    assertThat(repository.findById(warehouse.id).archivedAt).isNotNull();
    assertThat(repository.findActiveById(warehouse.id)).isNull();
    assertThat(repository.findByBusinessUnitCode("REPO.002")).isNull();
    assertThat(repository.findActiveByLocation("ZWOLLE-002"))
        .extracting(w -> w.businessUnitCode)
        .doesNotContain("REPO.002");
    assertThat(repository.getAll()).extracting(w -> w.businessUnitCode).doesNotContain("REPO.002");
  }

  @Test
  void updateCopiesEveryAttribute() {
    Warehouse warehouse = warehouse("REPO.003", "ZWOLLE-002");
    repository.create(warehouse);

    warehouse.capacity = 25;
    warehouse.stock = 12;
    repository.update(warehouse);

    DbWarehouse stored = repository.findById(warehouse.id);
    assertThat(stored.capacity).isEqualTo(25);
    assertThat(stored.stock).isEqualTo(12);
    assertThat(stored.version).isEqualTo(1L);
  }

  @Test
  void removeDeletesTheRow() {
    Warehouse warehouse = warehouse("REPO.004", "ZWOLLE-002");
    repository.create(warehouse);

    repository.remove(warehouse);

    assertThat(repository.findById(warehouse.id)).isNull();
  }

  @Test
  void updateOfAnUnknownWarehouseFails() {
    Warehouse unknown = warehouse("REPO.404", "ZWOLLE-002");
    unknown.id = 999_999L;

    assertThatThrownBy(() -> repository.update(unknown))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThatThrownBy(() -> repository.update(warehouse("REPO.405", "ZWOLLE-002")))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void theDatabaseRejectsTwoActiveWarehousesWithTheSameCode() {
    repository.create(warehouse("REPO.005", "ZWOLLE-002"));
    repository.create(warehouse("REPO.005", "AMSTERDAM-002"));

    assertThatThrownBy(() -> repository.flush())
        .isInstanceOf(PersistenceException.class)
        .hasMessageContaining("ux_warehouse_active_business_unit_code");
  }

  private static Warehouse warehouse(String businessUnitCode, String location) {
    Warehouse warehouse = new Warehouse();
    warehouse.businessUnitCode = businessUnitCode;
    warehouse.location = location;
    warehouse.capacity = 10;
    warehouse.stock = 1;
    warehouse.createdAt = LocalDateTime.now();
    return warehouse;
  }
}
