package com.fulfilment.application.monolith.fulfilment;

import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;
import java.time.LocalDateTime;
import java.util.List;

/** Endpoints to manage which warehouses fulfil which products for which stores. */
@Path("fulfilment-assignment")
@ApplicationScoped
@Produces("application/json")
@Consumes("application/json")
public class FulfilmentAssignmentResource {

  public record AssignmentRequest(Long storeId, Long productId, String warehouseBusinessUnitCode) {}

  public record AssignmentResponse(
      Long id,
      Long storeId,
      Long productId,
      String warehouseBusinessUnitCode,
      LocalDateTime createdAt) {

    static AssignmentResponse from(FulfilmentAssignment assignment) {
      return new AssignmentResponse(
          assignment.id,
          assignment.store.id,
          assignment.product.id,
          assignment.warehouseBusinessUnitCode,
          assignment.createdAt);
    }
  }

  private final FulfilmentService fulfilmentService;

  public FulfilmentAssignmentResource(FulfilmentService fulfilmentService) {
    this.fulfilmentService = fulfilmentService;
  }

  @GET
  public List<AssignmentResponse> search(
      @QueryParam("storeId") Long storeId,
      @QueryParam("productId") Long productId,
      @QueryParam("warehouseBusinessUnitCode") String warehouseBusinessUnitCode) {
    return fulfilmentService.search(storeId, productId, warehouseBusinessUnitCode).stream()
        .map(AssignmentResponse::from)
        .toList();
  }

  @POST
  public Response assign(AssignmentRequest request) {
    if (request == null) {
      throw new DomainValidationException("Request body is required.");
    }
    FulfilmentAssignment assignment =
        fulfilmentService.assign(
            request.storeId(), request.productId(), request.warehouseBusinessUnitCode());
    return Response.status(201).entity(AssignmentResponse.from(assignment)).build();
  }

  @DELETE
  @Path("{id}")
  public Response remove(Long id) {
    fulfilmentService.remove(id);
    return Response.noContent().build();
  }
}
