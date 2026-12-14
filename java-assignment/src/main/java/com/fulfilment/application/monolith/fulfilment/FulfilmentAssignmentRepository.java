package com.fulfilment.application.monolith.fulfilment;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

@ApplicationScoped
public class FulfilmentAssignmentRepository implements PanacheRepository<FulfilmentAssignment> {

  boolean exists(Long storeId, Long productId, String warehouseBusinessUnitCode) {
    return count(
            "store.id = ?1 and product.id = ?2 and warehouseBusinessUnitCode = ?3",
            storeId,
            productId,
            warehouseBusinessUnitCode)
        > 0;
  }

  /** Distinct warehouses fulfilling the product for the store (rows are unique per warehouse). */
  long countWarehousesForProductInStore(Long storeId, Long productId) {
    return count("store.id = ?1 and product.id = ?2", storeId, productId);
  }

  List<String> findWarehouseCodesForStore(Long storeId) {
    return getEntityManager()
        .createQuery(
            "select distinct a.warehouseBusinessUnitCode from FulfilmentAssignment a"
                + " where a.store.id = :storeId",
            String.class)
        .setParameter("storeId", storeId)
        .getResultList();
  }

  List<Long> findProductIdsForWarehouse(String warehouseBusinessUnitCode) {
    return getEntityManager()
        .createQuery(
            "select distinct a.product.id from FulfilmentAssignment a"
                + " where a.warehouseBusinessUnitCode = :code",
            Long.class)
        .setParameter("code", warehouseBusinessUnitCode)
        .getResultList();
  }

  /** Assignments matching every filter that is not {@code null}; all of them without filters. */
  List<FulfilmentAssignment> search(Long storeId, Long productId, String warehouseBusinessUnitCode) {
    StringJoiner query = new StringJoiner(" and ");
    Map<String, Object> parameters = new HashMap<>();
    if (storeId != null) {
      query.add("store.id = :storeId");
      parameters.put("storeId", storeId);
    }
    if (productId != null) {
      query.add("product.id = :productId");
      parameters.put("productId", productId);
    }
    if (warehouseBusinessUnitCode != null) {
      query.add("warehouseBusinessUnitCode = :code");
      parameters.put("code", warehouseBusinessUnitCode);
    }
    if (parameters.isEmpty()) {
      return listAll(Sort.by("id"));
    }
    return list(query.toString(), Sort.by("id"), parameters);
  }
}
