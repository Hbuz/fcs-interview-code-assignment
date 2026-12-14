package com.fulfilment.application.monolith.common.exceptions;

/** The requested resource does not exist (or is no longer active). Mapped to HTTP 404. */
public class ResourceNotFoundException extends DomainException {

  public ResourceNotFoundException(String message) {
    super(message);
  }
}
