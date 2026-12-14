package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.InMemoryWarehouseStore.warehouse;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.TestLocations.SHARED;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.TestLocations.SINGLE;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.TestLocations.SMALL;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.TestLocations.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fulfilment.application.monolith.common.exceptions.BusinessConflictException;
import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class CreateWarehouseUseCaseTest {

  private final InMemoryWarehouseStore store = new InMemoryWarehouseStore();
  private final CreateWarehouseUseCase useCase =
      new CreateWarehouseUseCase(store, TestLocations.RESOLVER);

  @Nested
  @DisplayName("positive cases")
  class Positive {

    @Test
    void createsAnActiveWarehouseWithGeneratedIdAndCreationDate() {
      Warehouse warehouse = warehouse("MWH.100", SHARED, 40, 10);
      LocalDateTime before = LocalDateTime.now();

      useCase.create(warehouse);

      assertThat(warehouse.id).isNotNull();
      assertThat(warehouse.createdAt).isBetween(before, LocalDateTime.now());
      assertThat(warehouse.archivedAt).isNull();
      Warehouse stored = store.findByBusinessUnitCode("MWH.100");
      assertThat(stored.id).isEqualTo(warehouse.id);
      assertThat(stored.location).isEqualTo(SHARED);
      assertThat(stored.capacity).isEqualTo(40);
      assertThat(stored.stock).isEqualTo(10);
    }

    @Test
    void ignoresAnIdSentByTheClient() {
      store.givenActive("MWH.001", SHARED, 10, 0);
      Warehouse warehouse = warehouse("MWH.100", SHARED, 10, 0);
      warehouse.id = 1L;

      useCase.create(warehouse);

      assertThat(warehouse.id).isNotEqualTo(1L);
      assertThat(store.getAll()).hasSize(2);
    }

    @Test
    void reusesTheCodeOfAnArchivedWarehouse() {
      store.givenArchived("MWH.100", SHARED, 10, 0);

      useCase.create(warehouse("MWH.100", SHARED, 10, 0));

      assertThat(store.findByBusinessUnitCode("MWH.100")).isNotNull();
    }

    @Test
    void archivedWarehousesDoNotCountAgainstTheLocationLimits() {
      store.givenArchived("MWH.001", SINGLE, 100, 0);

      useCase.create(warehouse("MWH.100", SINGLE, 100, 0));

      assertThat(store.findActiveByLocation(SINGLE)).hasSize(1);
    }

    @Test
    void acceptsCapacityThatExactlyFillsTheLocation() {
      store.givenActive("MWH.001", SHARED, 60, 0);

      useCase.create(warehouse("MWH.100", SHARED, 40, 40));

      assertThat(store.findActiveByLocation(SHARED)).hasSize(2);
    }

    @Test
    void acceptsZeroStock() {
      useCase.create(warehouse("MWH.100", SMALL, 10, 0));

      assertThat(store.findByBusinessUnitCode("MWH.100").stock).isZero();
    }
  }

  @Nested
  @DisplayName("negative cases: invalid request (400)")
  class InvalidRequest {

    static Stream<Arguments> invalidAttributes() {
      return Stream.of(
          Arguments.of("missing code", warehouse(null, SHARED, 10, 0), "Business unit code"),
          Arguments.of("blank code", warehouse("  ", SHARED, 10, 0), "Business unit code"),
          Arguments.of("missing location", warehouse("MWH.1", null, 10, 0), "Location"),
          Arguments.of("blank location", warehouse("MWH.1", "", 10, 0), "Location"),
          Arguments.of("zero capacity", warehouse("MWH.1", SHARED, 0, 0), "Capacity"),
          Arguments.of("negative capacity", warehouse("MWH.1", SHARED, -5, 0), "Capacity"),
          Arguments.of("negative stock", warehouse("MWH.1", SHARED, 10, -1), "Stock"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidAttributes")
    void rejectsInvalidAttributes(String description, Warehouse warehouse, String message) {
      assertThatThrownBy(() -> useCase.create(warehouse))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining(message);
      assertThat(store.allRows()).isEmpty();
    }

    @Test
    void rejectsMissingCapacityAndStock() {
      Warehouse noCapacity = warehouse("MWH.1", SHARED, 1, 0);
      noCapacity.capacity = null;
      Warehouse noStock = warehouse("MWH.1", SHARED, 1, 0);
      noStock.stock = null;

      assertThatThrownBy(() -> useCase.create(noCapacity))
          .isInstanceOf(DomainValidationException.class);
      assertThatThrownBy(() -> useCase.create(noStock))
          .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void rejectsNullWarehouse() {
      assertThatThrownBy(() -> useCase.create(null))
          .isInstanceOf(DomainValidationException.class)
          .hasMessage("Warehouse data is required.");
    }

    @Test
    void rejectsUnknownLocation() {
      assertThatThrownBy(() -> useCase.create(warehouse("MWH.100", UNKNOWN, 10, 0)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessage("Location 'UNKNOWN-001' is not a valid location.");
    }

    @Test
    void rejectsCapacityAboveTheLocationMaximum() {
      assertThatThrownBy(() -> useCase.create(warehouse("MWH.100", SMALL, 51, 0)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("exceeds the maximum capacity of location SMALL-001 (50)");
    }

    @Test
    void rejectsStockAboveCapacity() {
      assertThatThrownBy(() -> useCase.create(warehouse("MWH.100", SHARED, 10, 11)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessage("Stock (11) exceeds the warehouse capacity (10).");
      assertThat(store.allRows()).isEmpty();
    }
  }

  @Nested
  @DisplayName("negative cases: conflict with stored data (409)")
  class Conflict {

    @Test
    void rejectsBusinessUnitCodeOfAnActiveWarehouse() {
      store.givenActive("MWH.100", SHARED, 10, 0);

      assertThatThrownBy(() -> useCase.create(warehouse("MWH.100", SMALL, 10, 0)))
          .isInstanceOf(BusinessConflictException.class)
          .hasMessage("A warehouse with business unit code MWH.100 already exists.");
      assertThat(store.allRows()).hasSize(1);
    }

    @Test
    void rejectsLocationThatReachedItsMaximumNumberOfWarehouses() {
      store.givenActive("MWH.001", SINGLE, 10, 0);

      assertThatThrownBy(() -> useCase.create(warehouse("MWH.100", SINGLE, 10, 0)))
          .isInstanceOf(BusinessConflictException.class)
          .hasMessage("Location SINGLE-001 already has the maximum number of warehouses (1).");
    }

    @Test
    void rejectsCapacityAboveWhatIsLeftAtTheLocation() {
      store.givenActive("MWH.001", SHARED, 60, 0);

      assertThatThrownBy(() -> useCase.create(warehouse("MWH.100", SHARED, 41, 0)))
          .isInstanceOf(BusinessConflictException.class)
          .hasMessage("Location SHARED-001 has 40 capacity left, but 41 was requested.");
    }

    @Test
    void reportsNoCapacityLeftWhenTheLocationIsAlreadyOverbooked() {
      // legacy data can exceed today's limits (MWH.001 in import.sql has 100 at a 40 location)
      store.givenActive("MWH.001", SMALL, 55, 0);

      assertThatThrownBy(() -> useCase.create(warehouse("MWH.100", SMALL, 1, 0)))
          .isInstanceOf(BusinessConflictException.class)
          .hasMessage("Location SMALL-001 has 0 capacity left, but 1 was requested.");
    }
  }
}
