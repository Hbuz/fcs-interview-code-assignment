package com.fulfilment.application.monolith.warehouses.domain.models;

import java.time.LocalDateTime;

public class Warehouse {

  // technical identifier assigned by the persistence layer; null until the warehouse is stored
  public Long id;

  // business identifier: unique among active warehouses, re-used when a warehouse is replaced
  public String businessUnitCode;

  public String location;

  public Integer capacity;

  public Integer stock;

  public LocalDateTime createdAt;

  // null while the warehouse is active
  public LocalDateTime archivedAt;
}
