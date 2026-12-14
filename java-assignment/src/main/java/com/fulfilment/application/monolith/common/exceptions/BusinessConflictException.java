package com.fulfilment.application.monolith.common.exceptions;

/**
 * The request is well formed but conflicts with the current state of the system, for example a
 * duplicate business unit code or a location that is already full. The same request may succeed
 * once that state changes. Mapped to HTTP 409.
 */
public class BusinessConflictException extends DomainException {

  public BusinessConflictException(String message) {
    super(message);
  }
}
