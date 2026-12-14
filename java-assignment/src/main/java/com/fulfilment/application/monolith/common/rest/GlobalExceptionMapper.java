package com.fulfilment.application.monolith.common.rest;

import com.fulfilment.application.monolith.common.exceptions.BusinessConflictException;
import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import jakarta.persistence.OptimisticLockException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.hibernate.StaleStateException;
import org.hibernate.exception.ConstraintViolationException;
import org.jboss.logging.Logger;

/**
 * Single place where exceptions become HTTP responses, for every endpoint.
 *
 * <ul>
 *   <li>{@link WebApplicationException}: keeps the status chosen by the code that threw it.
 *   <li>Domain exceptions: 404 / 400 / 409, see the {@code common.exceptions} package.
 *   <li>Database unique-constraint violations and optimistic-lock failures: 409. They are the
 *       last line of defence against concurrent requests that both passed the business checks.
 *   <li>Anything else: 500 with a generic message. Internal details stay in the log.
 * </ul>
 *
 * <p>Client errors (4xx) are logged at WARN without a stack trace; server errors (5xx) at ERROR
 * with the full stack trace.
 */
@Provider
public class GlobalExceptionMapper implements ExceptionMapper<Exception> {

  static final String INTERNAL_ERROR_MESSAGE =
      "An unexpected error occurred. Please try again later.";
  static final String DATA_CONFLICT_MESSAGE =
      "The request conflicts with existing data: a unique value is already taken"
          + " or the resource was modified concurrently.";

  private static final Logger LOGGER = Logger.getLogger(GlobalExceptionMapper.class);

  @Override
  public Response toResponse(Exception exception) {
    ErrorResponse body = toErrorResponse(exception);

    if (body.code() >= 500) {
      LOGGER.error("Unexpected error while handling the request", exception);
    } else {
      LOGGER.warnf("Request rejected with status %d: %s", body.code(), body.error());
    }

    return Response.status(body.code()).type(MediaType.APPLICATION_JSON).entity(body).build();
  }

  ErrorResponse toErrorResponse(Exception exception) {
    if (exception instanceof WebApplicationException webApplicationException) {
      int status = webApplicationException.getResponse().getStatus();
      String message = status >= 500 ? INTERNAL_ERROR_MESSAGE : exception.getMessage();
      return new ErrorResponse(status, message);
    }
    if (exception instanceof ResourceNotFoundException) {
      return new ErrorResponse(404, exception.getMessage());
    }
    if (exception instanceof DomainValidationException) {
      return new ErrorResponse(400, exception.getMessage());
    }
    if (exception instanceof BusinessConflictException) {
      return new ErrorResponse(409, exception.getMessage());
    }
    if (isDataConflict(exception)) {
      return new ErrorResponse(409, DATA_CONFLICT_MESSAGE);
    }
    return new ErrorResponse(500, INTERNAL_ERROR_MESSAGE);
  }

  /**
   * Persistence errors usually arrive wrapped (for example in a {@code RollbackException} when
   * they surface at commit time), so the whole cause chain is inspected.
   */
  static boolean isDataConflict(Throwable throwable) {
    Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
    for (Throwable current = throwable;
        current != null && visited.add(current);
        current = current.getCause()) {
      if (current instanceof ConstraintViolationException
          || current instanceof OptimisticLockException
          || current instanceof StaleStateException) {
        return true;
      }
    }
    return false;
  }
}
