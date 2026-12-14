package com.fulfilment.application.monolith.stores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class LegacyStoreManagerGatewayTest {

  private final LegacyStoreManagerGateway gateway = new LegacyStoreManagerGateway();

  @Test
  void createAndUpdateCompleteAndCleanUpTheirTemporaryFile() throws IOException {
    Store store = new Store("name/with/slashes");
    store.id = 42L;
    store.quantityProductsInStock = 5;

    assertThatCode(() -> gateway.createStoreOnLegacySystem(store)).doesNotThrowAnyException();
    assertThatCode(() -> gateway.updateStoreOnLegacySystem(store)).doesNotThrowAnyException();

    try (Stream<Path> leftovers = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
      assertThat(leftovers.map(path -> path.getFileName().toString()))
          .noneMatch(name -> name.startsWith("legacy-store-"));
    }
  }
}
