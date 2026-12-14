package com.fulfilment.application.monolith.common.exceptions;

/**
 * The request itself is invalid: a missing or malformed attribute, or a value that breaks a rule
 * no matter what else is stored. Retrying the same request can never succeed. Mapped to HTTP 400.
 */
public class DomainValidationException extends DomainException {

  public DomainValidationException(String message) {
    super(message);
  }
}
