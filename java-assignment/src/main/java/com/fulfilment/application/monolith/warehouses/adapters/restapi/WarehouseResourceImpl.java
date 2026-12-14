package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.ports.ArchiveWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.CreateWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.ReplaceWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import com.warehouse.api.WarehouseResource;
import com.warehouse.api.beans.Warehouse;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.List;

/**
 * REST adapter for the API generated from {@code warehouse-openapi.yaml}. It only translates
 * between the API model and the domain model; the business rules live in the use cases.
 *
 * <p>The {@code {id}} path parameter of {@code GET} and {@code DELETE} is the technical id that
 * this API returns in the {@code id} field; replacement is addressed by business unit code.
 *
 * <p>Creation returns {@code 201 Created} with a {@code Location} header: the spec marks that
 * operation with {@code x-codegen-returnType: jakarta.ws.rs.core.Response} because RESTEasy reads
 * status annotations from the generated interface, not from this implementation.
 */
@RequestScoped
public class WarehouseResourceImpl implements WarehouseResource {

  private static final String WAREHOUSE_PATH = "warehouse";

  private final WarehouseStore warehouseStore;
  private final CreateWarehouseOperation createWarehouseOperation;
  private final ReplaceWarehouseOperation replaceWarehouseOperation;
  private final ArchiveWarehouseOperation archiveWarehouseOperation;

  @Inject
  public WarehouseResourceImpl(
      WarehouseStore warehouseStore,
      CreateWarehouseOperation createWarehouseOperation,
      ReplaceWarehouseOperation replaceWarehouseOperation,
      ArchiveWarehouseOperation archiveWarehouseOperation) {
    this.warehouseStore = warehouseStore;
    this.createWarehouseOperation = createWarehouseOperation;
    this.replaceWarehouseOperation = replaceWarehouseOperation;
    this.archiveWarehouseOperation = archiveWarehouseOperation;
  }

  @Override
  public List<Warehouse> listAllWarehousesUnits() {
    return warehouseStore.getAll().stream().map(this::toWarehouseResponse).toList();
  }

  // The @NotNull constraint on the body is inherited from the generated interface: Bean
  // Validation forbids re-declaring parameter constraints on an overriding method.
  @Override
  public Response createANewWarehouseUnit(Warehouse data) {
    var warehouse = toDomain(data);
    createWarehouseOperation.create(warehouse);
    // relative URIs are resolved against the application's base URI
    return Response.created(URI.create(WAREHOUSE_PATH + "/" + warehouse.id))
        .entity(toWarehouseResponse(warehouse))
        .build();
  }

  @Override
  public Warehouse getAWarehouseUnitByID(String id) {
    return toWarehouseResponse(findActive(id));
  }

  @Override
  public void archiveAWarehouseUnitByID(String id) {
    archiveWarehouseOperation.archive(findActive(id));
  }

  @Override
  public Warehouse replaceTheCurrentActiveWarehouse(String businessUnitCode, Warehouse data) {
    if (data.getBusinessUnitCode() != null
        && !data.getBusinessUnitCode().equals(businessUnitCode)) {
      throw new DomainValidationException(
          "The business unit code in the body ("
              + data.getBusinessUnitCode()
              + ") does not match the one in the path ("
              + businessUnitCode
              + ").");
    }
    var replacement = toDomain(data);
    replacement.businessUnitCode = businessUnitCode;
    replaceWarehouseOperation.replace(replacement);
    return toWarehouseResponse(replacement);
  }

  private com.fulfilment.application.monolith.warehouses.domain.models.Warehouse findActive(
      String id) {
    Long technicalId = parseId(id);
    var warehouse = technicalId == null ? null : warehouseStore.findActiveById(technicalId);
    if (warehouse == null) {
      throw new ResourceNotFoundException("Warehouse with id " + id + " not found.");
    }
    return warehouse;
  }

  private static Long parseId(String id) {
    try {
      return Long.valueOf(id);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private com.fulfilment.application.monolith.warehouses.domain.models.Warehouse toDomain(
      Warehouse data) {
    var warehouse = new com.fulfilment.application.monolith.warehouses.domain.models.Warehouse();
    warehouse.businessUnitCode = data.getBusinessUnitCode();
    warehouse.location = data.getLocation();
    warehouse.capacity = data.getCapacity();
    warehouse.stock = data.getStock();
    return warehouse;
  }

  private Warehouse toWarehouseResponse(
      com.fulfilment.application.monolith.warehouses.domain.models.Warehouse warehouse) {
    var response = new Warehouse();
    response.setId(warehouse.id == null ? null : warehouse.id.toString());
    response.setBusinessUnitCode(warehouse.businessUnitCode);
    response.setLocation(warehouse.location);
    response.setCapacity(warehouse.capacity);
    response.setStock(warehouse.stock);

    return response;
  }
}
