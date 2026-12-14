package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import org.jboss.logging.Logger;

/**
 * Propagates committed {@link Store} changes to the legacy store manager.
 *
 * <p>{@link TransactionPhase#AFTER_SUCCESS} makes the container call this observer only after the
 * transaction that fired the event has committed. If the transaction rolls back (a validation
 * error, a unique-constraint violation detected at commit, ...) the observer is never called, so
 * the legacy system only ever receives data that is in our database.
 *
 * <p>The data is already committed when this runs, so a failure here cannot undo it: it is logged
 * for follow-up. Guaranteed, retried delivery would need a transactional outbox (see README).
 */
@ApplicationScoped
public class LegacyStoreSynchronizer {

  private static final Logger LOGGER = Logger.getLogger(LegacyStoreSynchronizer.class);

  private final LegacyStoreManagerGateway legacyStoreManagerGateway;

  public LegacyStoreSynchronizer(LegacyStoreManagerGateway legacyStoreManagerGateway) {
    this.legacyStoreManagerGateway = legacyStoreManagerGateway;
  }

  void onStoreChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) StoreChangedEvent event) {
    Store store = event.toStore();
    try {
      switch (event.type()) {
        case CREATED -> legacyStoreManagerGateway.createStoreOnLegacySystem(store);
        case UPDATED -> legacyStoreManagerGateway.updateStoreOnLegacySystem(store);
      }
      LOGGER.debugf("Store %d (%s) propagated to the legacy system", store.id, event.type());
    } catch (RuntimeException e) {
      LOGGER.errorf(
          e,
          "Store %d was committed but could not be propagated to the legacy system (%s)",
          store.id,
          event.type());
    }
  }
}
