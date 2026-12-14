package com.fulfilment.application.monolith.stores;

/**
 * Raised by {@link StoreResource} inside the transaction that changes a {@link Store}.
 *
 * <p>It is an immutable snapshot of the values being committed rather than a reference to the
 * managed entity, so observers that run after the commit see exactly what was stored.
 */
public record StoreChangedEvent(
    ChangeType type, Long storeId, String name, int quantityProductsInStock) {

  public enum ChangeType {
    CREATED,
    UPDATED
  }

  public static StoreChangedEvent created(Store store) {
    return new StoreChangedEvent(
        ChangeType.CREATED, store.id, store.name, store.quantityProductsInStock);
  }

  public static StoreChangedEvent updated(Store store) {
    return new StoreChangedEvent(
        ChangeType.UPDATED, store.id, store.name, store.quantityProductsInStock);
  }

  /** A detached {@link Store} carrying the committed values, as the legacy gateway expects. */
  Store toStore() {
    Store store = new Store(name);
    store.id = storeId;
    store.quantityProductsInStock = quantityProductsInStock;
    return store;
  }
}
