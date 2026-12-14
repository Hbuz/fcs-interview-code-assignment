package com.fulfilment.application.monolith.stores;

/**
 * Body of {@code PATCH /store/{id}}. A {@code null} field means "leave unchanged".
 *
 * <p>A dedicated type is needed because {@link Store#quantityProductsInStock} is a primitive
 * {@code int}: with the entity as request body, "field omitted" and "set to 0" look the same.
 */
public record StorePatchRequest(String name, Integer quantityProductsInStock) {

  boolean isEmpty() {
    return name == null && quantityProductsInStock == null;
  }
}
