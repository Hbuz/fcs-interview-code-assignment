package com.fulfilment.application.monolith.fulfilment;

import com.fulfilment.application.monolith.common.exceptions.BusinessConflictException;
import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.products.Product;
import com.fulfilment.application.monolith.products.ProductRepository;
import com.fulfilment.application.monolith.stores.Store;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import java.util.List;
import org.jboss.logging.Logger;

/**
 * Assigns warehouses as fulfilment units of products for stores, enforcing:
 *
 * <ol>
 *   <li>a product is fulfilled by at most {@value #MAX_WAREHOUSES_PER_PRODUCT_AND_STORE}
 *       warehouses per store;
 *   <li>a store is fulfilled by at most {@value #MAX_WAREHOUSES_PER_STORE} warehouses;
 *   <li>a warehouse stores at most {@value #MAX_PRODUCT_TYPES_PER_WAREHOUSE} product types.
 * </ol>
 */
@ApplicationScoped
public class FulfilmentService {

  static final int MAX_WAREHOUSES_PER_PRODUCT_AND_STORE = 2;
  static final int MAX_WAREHOUSES_PER_STORE = 3;
  static final int MAX_PRODUCT_TYPES_PER_WAREHOUSE = 5;

  private static final Logger LOGGER = Logger.getLogger(FulfilmentService.class);

  private final FulfilmentAssignmentRepository assignmentRepository;
  private final ProductRepository productRepository;
  private final WarehouseStore warehouseStore;

  public FulfilmentService(
      FulfilmentAssignmentRepository assignmentRepository,
      ProductRepository productRepository,
      WarehouseStore warehouseStore) {
    this.assignmentRepository = assignmentRepository;
    this.productRepository = productRepository;
    this.warehouseStore = warehouseStore;
  }

  @Transactional
  public FulfilmentAssignment assign(
      Long storeId, Long productId, String warehouseBusinessUnitCode) {
    if (storeId == null || productId == null || isBlank(warehouseBusinessUnitCode)) {
      throw new DomainValidationException(
          "storeId, productId and warehouseBusinessUnitCode are required.");
    }

    // Locking the store row serialises concurrent assignments for the same store, so two requests
    // cannot both pass the per-store checks below and together exceed a limit.
    Store store = Store.findById(storeId, LockModeType.PESSIMISTIC_WRITE);
    if (store == null) {
      throw new ResourceNotFoundException("Store with id " + storeId + " not found.");
    }
    Product product = productRepository.findById(productId);
    if (product == null) {
      throw new ResourceNotFoundException("Product with id " + productId + " not found.");
    }
    if (warehouseStore.findByBusinessUnitCode(warehouseBusinessUnitCode) == null) {
      throw new ResourceNotFoundException(
          "No active warehouse with business unit code " + warehouseBusinessUnitCode + ".");
    }

    if (assignmentRepository.exists(storeId, productId, warehouseBusinessUnitCode)) {
      throw new BusinessConflictException(
          "Warehouse "
              + warehouseBusinessUnitCode
              + " already fulfils product "
              + productId
              + " for store "
              + storeId
              + ".");
    }
    requireProductLimitPerStore(storeId, productId);
    requireWarehouseLimitPerStore(storeId, warehouseBusinessUnitCode);
    requireProductTypeLimitPerWarehouse(productId, warehouseBusinessUnitCode);

    var assignment = new FulfilmentAssignment(store, product, warehouseBusinessUnitCode);
    assignmentRepository.persist(assignment);

    LOGGER.infof(
        "Warehouse %s now fulfils product %d for store %d",
        warehouseBusinessUnitCode,
        productId,
        storeId);
    return assignment;
  }

  public List<FulfilmentAssignment> search(
      Long storeId, Long productId, String warehouseBusinessUnitCode) {
    return assignmentRepository.search(storeId, productId, warehouseBusinessUnitCode);
  }

  @Transactional
  public void remove(Long assignmentId) {
    if (!assignmentRepository.deleteById(assignmentId)) {
      throw new ResourceNotFoundException(
          "Fulfilment assignment with id " + assignmentId + " not found.");
    }
    LOGGER.infof("Fulfilment assignment %d removed", assignmentId);
  }

  private void requireProductLimitPerStore(Long storeId, Long productId) {
    long warehouses = assignmentRepository.countWarehousesForProductInStore(storeId, productId);
    if (warehouses >= MAX_WAREHOUSES_PER_PRODUCT_AND_STORE) {
      throw new BusinessConflictException(
          "Product "
              + productId
              + " is already fulfilled by "
              + MAX_WAREHOUSES_PER_PRODUCT_AND_STORE
              + " warehouses for store "
              + storeId
              + ".");
    }
  }

  private void requireWarehouseLimitPerStore(Long storeId, String warehouseBusinessUnitCode) {
    List<String> storeWarehouses = assignmentRepository.findWarehouseCodesForStore(storeId);
    if (!storeWarehouses.contains(warehouseBusinessUnitCode)
        && storeWarehouses.size() >= MAX_WAREHOUSES_PER_STORE) {
      throw new BusinessConflictException(
          "Store "
              + storeId
              + " is already fulfilled by "
              + MAX_WAREHOUSES_PER_STORE
              + " different warehouses.");
    }
  }

  private void requireProductTypeLimitPerWarehouse(
      Long productId, String warehouseBusinessUnitCode) {
    List<Long> warehouseProducts =
        assignmentRepository.findProductIdsForWarehouse(warehouseBusinessUnitCode);
    if (!warehouseProducts.contains(productId)
        && warehouseProducts.size() >= MAX_PRODUCT_TYPES_PER_WAREHOUSE) {
      throw new BusinessConflictException(
          "Warehouse "
              + warehouseBusinessUnitCode
              + " already stores "
              + MAX_PRODUCT_TYPES_PER_WAREHOUSE
              + " product types.");
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
