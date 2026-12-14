package com.fulfilment.application.monolith.stores;

import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.List;
import org.jboss.logging.Logger;

/**
 * CRUD endpoints for stores.
 *
 * <p>Every change is mirrored to the legacy store manager. This class never calls the legacy
 * gateway directly: it fires a {@link StoreChangedEvent} inside the transaction, and {@link
 * LegacyStoreSynchronizer} forwards it only after the transaction has committed.
 */
@Path("store")
@ApplicationScoped
@Produces("application/json")
@Consumes("application/json")
public class StoreResource {

  private static final Logger LOGGER = Logger.getLogger(StoreResource.class);

  @Inject Event<StoreChangedEvent> storeChanged;

  @GET
  public List<Store> get() {
    return Store.listAll(Sort.by("name"));
  }

  @GET
  @Path("{id}")
  public Store getSingle(Long id) {
    return findExisting(id);
  }

  @POST
  @Transactional
  public Response create(Store store) {
    if (store.id != null) {
      throw new WebApplicationException("Id was invalidly set on request.", 422);
    }
    requireValidName(store.name);
    requireValidQuantity(store.quantityProductsInStock);

    store.persist();
    storeChanged.fire(StoreChangedEvent.created(store));

    LOGGER.infof("Store %d (%s) created", store.id, store.name);
    return Response.ok(store).status(201).build();
  }

  @PUT
  @Path("{id}")
  @Transactional
  public Store update(Long id, Store updatedStore) {
    requireValidName(updatedStore.name);
    requireValidQuantity(updatedStore.quantityProductsInStock);

    Store entity = findExisting(id);
    entity.name = updatedStore.name;
    entity.quantityProductsInStock = updatedStore.quantityProductsInStock;

    storeChanged.fire(StoreChangedEvent.updated(entity));

    LOGGER.infof("Store %d updated", id);
    return entity;
  }

  @PATCH
  @Path("{id}")
  @Transactional
  public Store patch(Long id, StorePatchRequest patch) {
    if (patch == null || patch.isEmpty()) {
      throw new WebApplicationException(
          "At least one of name or quantityProductsInStock must be set on request.", 422);
    }

    Store entity = findExisting(id);

    if (patch.name() != null) {
      requireValidName(patch.name());
      entity.name = patch.name();
    }
    if (patch.quantityProductsInStock() != null) {
      requireValidQuantity(patch.quantityProductsInStock());
      entity.quantityProductsInStock = patch.quantityProductsInStock();
    }

    storeChanged.fire(StoreChangedEvent.updated(entity));

    LOGGER.infof("Store %d patched", id);
    return entity;
  }

  @DELETE
  @Path("{id}")
  @Transactional
  public Response delete(Long id) {
    Store entity = findExisting(id);
    entity.delete();
    LOGGER.infof("Store %d deleted", id);
    return Response.status(204).build();
  }

  private Store findExisting(Long id) {
    Store entity = Store.findById(id);
    if (entity == null) {
      throw new WebApplicationException("Store with id of " + id + " does not exist.", 404);
    }
    return entity;
  }

  private static void requireValidName(String name) {
    if (name == null || name.isBlank()) {
      throw new WebApplicationException("Store Name was not set on request.", 422);
    }
  }

  private static void requireValidQuantity(int quantityProductsInStock) {
    if (quantityProductsInStock < 0) {
      throw new WebApplicationException("quantityProductsInStock must not be negative.", 422);
    }
  }
}
