package com.fulfilment.application.monolith.common.rest;

/**
 * JSON body returned for every failed request.
 *
 * @param code the HTTP status code, repeated in the body for clients that only log the payload
 * @param error a human-readable explanation that is safe to show to API consumers
 */
public record ErrorResponse(int code, String error) {}
