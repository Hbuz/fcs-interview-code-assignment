package com.fulfilment.application.monolith.stores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fulfilment.application.monolith.stores.StoreChangedEvent.ChangeType;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Unit tests of the routing logic; the after-commit timing is covered by StoreEndpointTest. */
class LegacyStoreSynchronizerTest {

  private final LegacyStoreManagerGateway gateway = mock(LegacyStoreManagerGateway.class);
  private final LegacyStoreSynchronizer synchronizer = new LegacyStoreSynchronizer(gateway);

  @Test
  void sendsCreatedStoresToTheLegacyCreateOperation() {
    synchronizer.onStoreChanged(new StoreChangedEvent(ChangeType.CREATED, 7L, "HEMNES", 12));

    ArgumentCaptor<Store> sent = ArgumentCaptor.forClass(Store.class);
    verify(gateway).createStoreOnLegacySystem(sent.capture());
    verify(gateway, never()).updateStoreOnLegacySystem(any());
    assertThat(sent.getValue().id).isEqualTo(7L);
    assertThat(sent.getValue().name).isEqualTo("HEMNES");
    assertThat(sent.getValue().quantityProductsInStock).isEqualTo(12);
  }

  @Test
  void sendsUpdatedStoresToTheLegacyUpdateOperation() {
    synchronizer.onStoreChanged(new StoreChangedEvent(ChangeType.UPDATED, 7L, "HEMNES", 3));

    verify(gateway).updateStoreOnLegacySystem(any(Store.class));
    verify(gateway, never()).createStoreOnLegacySystem(any());
  }

  @Test
  void aLegacyFailureIsLoggedAndNotPropagated() {
    doThrow(new UncheckedIOException(new IOException("legacy system down")))
        .when(gateway)
        .createStoreOnLegacySystem(any());

    assertThatCode(
            () ->
                synchronizer.onStoreChanged(
                    new StoreChangedEvent(ChangeType.CREATED, 7L, "HEMNES", 12)))
        .doesNotThrowAnyException();
  }

  @Test
  void eventsSnapshotTheStoreValues() {
    Store store = new Store("BILLY");
    store.id = 3L;
    store.quantityProductsInStock = 8;

    StoreChangedEvent event = StoreChangedEvent.created(store);
    store.name = "changed after the event was fired";

    assertThat(event).isEqualTo(new StoreChangedEvent(ChangeType.CREATED, 3L, "BILLY", 8));
    assertThat(StoreChangedEvent.updated(store).type()).isEqualTo(ChangeType.UPDATED);
  }
}
