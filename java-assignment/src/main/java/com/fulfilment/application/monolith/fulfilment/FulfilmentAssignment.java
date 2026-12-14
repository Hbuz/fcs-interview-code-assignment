package com.fulfilment.application.monolith.fulfilment;

import com.fulfilment.application.monolith.products.Product;
import com.fulfilment.application.monolith.stores.Store;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * States that a warehouse is a fulfilment unit of a product for a store.
 *
 * <p>The warehouse is referenced by business unit code rather than by row id on purpose: when a
 * warehouse is replaced, the replacement takes over its business unit code and therefore its
 * assignments, with no data migration.
 */
@Entity
@Table(
    name = "fulfilment_assignment",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_fulfilment_assignment",
            columnNames = {"store_id", "product_id", "warehouseBusinessUnitCode"}))
public class FulfilmentAssignment {

  @Id @GeneratedValue public Long id;

  @ManyToOne(optional = false)
  @JoinColumn(name = "store_id")
  public Store store;

  @ManyToOne(optional = false)
  @JoinColumn(name = "product_id")
  public Product product;

  @Column(nullable = false)
  public String warehouseBusinessUnitCode;

  @Column(nullable = false)
  public LocalDateTime createdAt;

  public FulfilmentAssignment() {}

  public FulfilmentAssignment(Store store, Product product, String warehouseBusinessUnitCode) {
    this.store = store;
    this.product = product;
    this.warehouseBusinessUnitCode = warehouseBusinessUnitCode;
    this.createdAt = LocalDateTime.now();
  }
}
