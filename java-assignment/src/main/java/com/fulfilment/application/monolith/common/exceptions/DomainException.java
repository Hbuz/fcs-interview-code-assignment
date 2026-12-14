package com.fulfilment.application.monolith.common.exceptions;

/**
 * Base class for business errors raised by the domain layer.
 *
 * <p>The domain only states <em>what</em> went wrong; translating each subtype into an HTTP status
 * is the job of the REST adapter ({@link
 * com.fulfilment.application.monolith.common.rest.GlobalExceptionMapper}), so use cases stay free of
 * transport concerns.
 */
public abstract class DomainException extends RuntimeException {

  protected DomainException(String message) {
    super(message);
  }
}
