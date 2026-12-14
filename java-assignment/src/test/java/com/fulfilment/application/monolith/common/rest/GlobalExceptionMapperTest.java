package com.fulfilment.application.monolith.common.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.fulfilment.application.monolith.common.exceptions.BusinessConflictException;
import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.RollbackException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.sql.SQLException;
import org.hibernate.StaleObjectStateException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;

class GlobalExceptionMapperTest {

  private final GlobalExceptionMapper mapper = new GlobalExceptionMapper();

  @Test
  void keepsTheStatusAndMessageOfAWebApplicationException() {
    Response response = mapper.toResponse(new WebApplicationException("Store not found", 404));

    assertThat(response.getStatus()).isEqualTo(404);
    assertThat(response.getMediaType()).isEqualTo(MediaType.APPLICATION_JSON_TYPE);
    assertThat(response.getEntity()).isEqualTo(new ErrorResponse(404, "Store not found"));
  }

  @Test
  void hidesTheMessageOfAServerSideWebApplicationException() {
    ErrorResponse body = mapper.toErrorResponse(new WebApplicationException("db password", 503));

    assertThat(body).isEqualTo(new ErrorResponse(503, GlobalExceptionMapper.INTERNAL_ERROR_MESSAGE));
  }

  @Test
  void mapsDomainExceptionsToTheirStatus() {
    assertThat(mapper.toErrorResponse(new ResourceNotFoundException("missing")))
        .isEqualTo(new ErrorResponse(404, "missing"));
    assertThat(mapper.toErrorResponse(new DomainValidationException("invalid")))
        .isEqualTo(new ErrorResponse(400, "invalid"));
    assertThat(mapper.toErrorResponse(new BusinessConflictException("conflict")))
        .isEqualTo(new ErrorResponse(409, "conflict"));
  }

  @Test
  void mapsAUniqueConstraintViolationFoundDeepInTheCauseChainToConflict() {
    var violation =
        new ConstraintViolationException("duplicate key", new SQLException("23505"), "uk_name");
    var rollback = new RollbackException("commit failed");
    rollback.initCause(violation);

    ErrorResponse body = mapper.toErrorResponse(new RuntimeException(rollback));

    assertThat(body)
        .isEqualTo(new ErrorResponse(409, GlobalExceptionMapper.DATA_CONFLICT_MESSAGE));
  }

  @Test
  void mapsOptimisticLockingFailuresToConflict() {
    assertThat(mapper.toErrorResponse(new OptimisticLockException("stale")).code()).isEqualTo(409);
    assertThat(
            mapper
                .toErrorResponse(
                    new IllegalStateException(new StaleObjectStateException("Warehouse", 1L)))
                .code())
        .isEqualTo(409);
  }

  @Test
  void mapsUnexpectedExceptionsToInternalErrorWithoutLeakingDetails() {
    Response response = mapper.toResponse(new NullPointerException("secret internals"));

    assertThat(response.getStatus()).isEqualTo(500);
    assertThat(response.getEntity())
        .isEqualTo(new ErrorResponse(500, GlobalExceptionMapper.INTERNAL_ERROR_MESSAGE));
  }

  @Test
  void survivesACyclicCauseChain() {
    var first = new RuntimeException("first");
    var second = new RuntimeException("second");
    first.initCause(second);
    second.initCause(first);

    assertThat(GlobalExceptionMapper.isDataConflict(first)).isFalse();
  }
}
