package com.fulfilment.application.monolith.fulfilment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fulfilment.application.monolith.common.exceptions.BusinessConflictException;
import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.products.Product;
import com.fulfilment.application.monolith.products.ProductRepository;
import com.fulfilment.application.monolith.stores.Store;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Business rules of the bonus task, against the real database. Each test runs in a transaction
 * that is rolled back afterwards, so it can build exactly the data it needs. A failed assignment
 * marks that transaction for rollback, so the failing call is always the last one of a test.
 */
@QuarkusTest
@TestTransaction
class FulfilmentServiceTest {

  @Inject FulfilmentService service;
  @Inject ProductRepository productRepository;
  @Inject WarehouseStore warehouseStore;

  // --- positive cases ---

  @Test
  void assignsAWarehouseToAProductForAStore() {
    Long store = store();
    Long product = product();
    String warehouse = warehouse();

    FulfilmentAssignment assignment = service.assign(store, product, warehouse);

    assertThat(assignment.id).isNotNull();
    assertThat(assignment.createdAt).isNotNull();
    assertThat(service.search(store, null, null))
        .singleElement()
        .satisfies(a -> assertThat(a.warehouseBusinessUnitCode).isEqualTo(warehouse));
  }

  @Test
  void searchFiltersOnEveryGivenCriterion() {
    Long store = store();
    Long productA = product();
    Long productB = product();
    String warehouse = warehouse();
    service.assign(store, productA, warehouse);
    service.assign(store, productB, warehouse);

    assertThat(service.search(store, null, null)).hasSize(2);
    assertThat(service.search(null, productA, null)).hasSize(1);
    assertThat(service.search(null, null, warehouse)).hasSize(2);
    assertThat(service.search(store, productB, warehouse)).hasSize(1);
    assertThat(service.search(null, null, null)).hasSizeGreaterThanOrEqualTo(2);
  }

  @Test
  void removesAnAssignment() {
    FulfilmentAssignment assignment = service.assign(store(), product(), warehouse());

    service.remove(assignment.id);

    assertThat(service.search(null, null, assignment.warehouseBusinessUnitCode)).isEmpty();
  }

  // --- rule 1: max 2 warehouses per product and store ---

  @Test
  void aProductCanBeFulfilledByAtMostTwoWarehousesPerStore() {
    Long store = store();
    Long product = product();
    service.assign(store, product, warehouse());
    service.assign(store, product, warehouse());
    // the limit is per store: another store can still use two other warehouses
    Long otherStore = store();
    service.assign(otherStore, product, warehouse());

    String third = warehouse();
    assertThatThrownBy(() -> service.assign(store, product, third))
        .isInstanceOf(BusinessConflictException.class)
        .hasMessageContaining("already fulfilled by 2 warehouses for store " + store);
  }

  // --- rule 2: max 3 warehouses per store ---

  @Test
  void aStoreCanBeFulfilledByAtMostThreeWarehouses() {
    Long store = store();
    String w1 = warehouse();
    service.assign(store, product(), w1);
    service.assign(store, product(), warehouse());
    service.assign(store, product(), warehouse());
    // a warehouse that already serves the store can take more products
    service.assign(store, product(), w1);

    Long product = product();
    String fourth = warehouse();
    assertThatThrownBy(() -> service.assign(store, product, fourth))
        .isInstanceOf(BusinessConflictException.class)
        .hasMessage("Store " + store + " is already fulfilled by 3 different warehouses.");
  }

  // --- rule 3: max 5 product types per warehouse ---

  @Test
  void aWarehouseCanStoreAtMostFiveProductTypes() {
    String warehouse = warehouse();
    Long firstProduct = product();
    service.assign(store(), firstProduct, warehouse);
    for (int i = 0; i < 4; i++) {
      service.assign(store(), product(), warehouse);
    }
    // a product type it already stores can be fulfilled for another store
    service.assign(store(), firstProduct, warehouse);

    Long store = store();
    Long sixthProduct = product();
    assertThatThrownBy(() -> service.assign(store, sixthProduct, warehouse))
        .isInstanceOf(BusinessConflictException.class)
        .hasMessage("Warehouse " + warehouse + " already stores 5 product types.");
  }

  // --- negative cases ---

  @Test
  void rejectsADuplicateAssignment() {
    Long store = store();
    Long product = product();
    String warehouse = warehouse();
    service.assign(store, product, warehouse);

    assertThatThrownBy(() -> service.assign(store, product, warehouse))
        .isInstanceOf(BusinessConflictException.class)
        .hasMessageContaining("already fulfils product");
  }

  @Test
  void rejectsMissingIdentifiers() {
    assertThatThrownBy(() -> service.assign(null, 1L, "MWH.012"))
        .isInstanceOf(DomainValidationException.class);
    assertThatThrownBy(() -> service.assign(1L, null, "MWH.012"))
        .isInstanceOf(DomainValidationException.class);
    assertThatThrownBy(() -> service.assign(1L, 1L, " "))
        .isInstanceOf(DomainValidationException.class);
  }

  @Test
  void rejectsAnUnknownStore() {
    Long product = product();
    String warehouse = warehouse();
    assertThatThrownBy(() -> service.assign(999_999L, product, warehouse))
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("Store with id 999999 not found.");
  }

  @Test
  void rejectsAnUnknownProduct() {
    Long store = store();
    String warehouse = warehouse();
    assertThatThrownBy(() -> service.assign(store, 999_999L, warehouse))
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("Product with id 999999 not found.");
  }

  @Test
  void rejectsAnUnknownOrArchivedWarehouse() {
    Long store = store();
    Long product = product();
    Warehouse archived = warehouseStore.findByBusinessUnitCode(warehouse());
    archived.archivedAt = LocalDateTime.now();
    warehouseStore.update(archived);

    assertThatThrownBy(() -> service.assign(store, product, archived.businessUnitCode))
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("No active warehouse with business unit code " + archived.businessUnitCode + ".");
  }

  @Test
  void removeRejectsAnUnknownAssignment() {
    assertThatThrownBy(() -> service.remove(999_999L))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  // --- test data, rolled back with the test transaction ---

  private static Long store() {
    Store store = new Store("FS-" + shortId());
    store.persist();
    return store.id;
  }

  private Long product() {
    Product product = new Product("FP-" + shortId());
    productRepository.persist(product);
    return product.id;
  }

  /** Stored directly through the port: location limits are not what these tests are about. */
  private String warehouse() {
    Warehouse warehouse = new Warehouse();
    warehouse.businessUnitCode = "FW-" + shortId();
    warehouse.location = "AMSTERDAM-002";
    warehouse.capacity = 10;
    warehouse.stock = 0;
    warehouse.createdAt = LocalDateTime.now();
    warehouseStore.create(warehouse);
    return warehouse.businessUnitCode;
  }

  private static String shortId() {
    return UUID.randomUUID().toString().substring(0, 8);
  }
}
