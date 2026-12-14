package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jboss.logging.Logger;

/**
 * Emulates the integration with the legacy store manager: instead of a remote call it writes the
 * store to a temporary file, reads it back and deletes it.
 *
 * <p>Failures are reported to the caller as {@link UncheckedIOException} rather than swallowed, so
 * the caller can decide how to react (see {@link LegacyStoreSynchronizer}).
 */
@ApplicationScoped
public class LegacyStoreManagerGateway {

  private static final Logger LOGGER = Logger.getLogger(LegacyStoreManagerGateway.class);

  public void createStoreOnLegacySystem(Store store) {
    writeToFile("created", store);
  }

  public void updateStoreOnLegacySystem(Store store) {
    writeToFile("updated", store);
  }

  private void writeToFile(String operation, Store store) {
    try {
      // a fixed prefix: the store name is user input and may not be a valid file name
      Path tempFile = Files.createTempFile("legacy-store-", ".txt");
      try {
        String content =
            "Store "
                + operation
                + ". [ id = "
                + store.id
                + " ] [ name = "
                + store.name
                + " ] [ items on stock = "
                + store.quantityProductsInStock
                + " ]";
        Files.writeString(tempFile, content);
        LOGGER.infof("Sent to legacy system: %s", Files.readString(tempFile));
      } finally {
        Files.deleteIfExists(tempFile);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(
          "Could not send store " + store.id + " to the legacy system", e);
    }
  }
}
