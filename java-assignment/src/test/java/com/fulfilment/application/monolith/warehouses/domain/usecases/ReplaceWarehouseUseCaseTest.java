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
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ReplaceWarehouseUseCaseTest {

  private final InMemoryWarehouseStore store = new InMemoryWarehouseStore();
  private final ReplaceWarehouseUseCase useCase =
      new ReplaceWarehouseUseCase(store, TestLocations.RESOLVER);

  @Nested
  @DisplayName("positive cases")
  class Positive {

    @Test
    void archivesTheCurrentWarehouseAndCreatesTheReplacementWithTheSameCode() {
      Warehouse current = store.givenActive("MWH.001", SHARED, 30, 20);
      Warehouse replacement = warehouse("MWH.001", SHARED, 50, 20);

      useCase.replace(replacement);

      Warehouse archived = store.row(current.id);
      assertThat(archived.archivedAt).isNotNull();
      assertThat(replacement.id).isNotNull().isNotEqualTo(current.id);
      assertThat(replacement.createdAt).isEqualTo(archived.archivedAt);
      assertThat(replacement.archivedAt).isNull();

      Warehouse active = store.findByBusinessUnitCode("MWH.001");
      assertThat(active.id).isEqualTo(replacement.id);
      assertThat(active.capacity).isEqualTo(50);
      assertThat(store.allRows()).hasSize(2);
    }

    @Test
    void theReplacedWarehouseDoesNotCountAgainstTheLocationLimits() {
      // SINGLE holds one warehouse only: replacing it in place must still be possible
      store.givenActive("MWH.001", SINGLE, 100, 10);

      useCase.replace(warehouse("MWH.001", SINGLE, 100, 10));

      assertThat(store.findActiveByLocation(SINGLE)).hasSize(1);
    }

    @Test
    void canMoveTheBusinessUnitToAnotherLocation() {
      store.givenActive("MWH.001", SHARED, 30, 10);

      useCase.replace(warehouse("MWH.001", SMALL, 30, 10));

      assertThat(store.findByBusinessUnitCode("MWH.001").location).isEqualTo(SMALL);
      assertThat(store.findActiveByLocation(SHARED)).isEmpty();
    }

    @Test
    void acceptsCapacityEqualToTheStockBeingTakenOver() {
      store.givenActive("MWH.001", SHARED, 30, 25);

      useCase.replace(warehouse("MWH.001", SHARED, 25, 25));

      assertThat(store.findByBusinessUnitCode("MWH.001").capacity).isEqualTo(25);
    }

    @Test
    void usesTheCapacityLeftByOtherWarehousesAtTheLocation() {
      store.givenActive("MWH.001", SHARED, 60, 10);
      store.givenActive("MWH.002", SHARED, 30, 0);

      // 30 used by MWH.002, so up to 70 is available for the replacement of MWH.001
      useCase.replace(warehouse("MWH.001", SHARED, 70, 10));

      assertThat(store.findByBusinessUnitCode("MWH.001").capacity).isEqualTo(70);
    }
  }

  @Nested
  @DisplayName("negative cases")
  class Negative {

    @Test
    void failsWhenThereIsNoActiveWarehouseToReplace() {
      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.404", SHARED, 10, 0)))
          .isInstanceOf(ResourceNotFoundException.class)
          .hasMessage("No active warehouse with business unit code MWH.404 to replace.");
    }

    @Test
    void failsWhenTheWarehouseIsAlreadyArchived() {
      store.givenArchived("MWH.001", SHARED, 10, 0);

      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", SHARED, 10, 0)))
          .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsCapacityThatCannotAccommodateTheCurrentStock() {
      Warehouse current = store.givenActive("MWH.001", SHARED, 50, 30);

      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", SHARED, 29, 30)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessage(
              "The new warehouse capacity (29) cannot accommodate the stock of the warehouse"
                  + " being replaced (30).");
      assertUnchanged(current);
    }

    @Test
    void rejectsStockThatDoesNotMatchTheCurrentStock() {
      Warehouse current = store.givenActive("MWH.001", SHARED, 50, 30);

      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", SHARED, 50, 31)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessage(
              "The new warehouse stock (31) must match the stock of the warehouse being"
                  + " replaced (30).");
      assertUnchanged(current);
    }

    @Test
    void rejectsInvalidAttributes() {
      store.givenActive("MWH.001", SHARED, 50, 30);

      assertThatThrownBy(() -> useCase.replace(null))
          .isInstanceOf(DomainValidationException.class);
      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", SHARED, -1, 30)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("Capacity");
    }

    @Test
    void rejectsUnknownLocation() {
      Warehouse current = store.givenActive("MWH.001", SHARED, 50, 30);

      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", UNKNOWN, 50, 30)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("is not a valid location");
      assertUnchanged(current);
    }

    @Test
    void rejectsMovingToALocationThatIsFull() {
      Warehouse current = store.givenActive("MWH.001", SHARED, 50, 30);
      store.givenActive("MWH.002", SINGLE, 10, 0);

      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", SINGLE, 50, 30)))
          .isInstanceOf(BusinessConflictException.class)
          .hasMessageContaining("maximum number of warehouses");
      assertUnchanged(current);
    }

    @Test
    void rejectsCapacityAboveWhatOtherWarehousesLeaveAtTheLocation() {
      Warehouse current = store.givenActive("MWH.001", SHARED, 60, 10);
      store.givenActive("MWH.002", SHARED, 30, 0);

      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", SHARED, 71, 10)))
          .isInstanceOf(BusinessConflictException.class)
          .hasMessage("Location SHARED-001 has 70 capacity left, but 71 was requested.");
      assertUnchanged(current);
    }

    @Test
    void rejectsCapacityAboveTheLocationMaximum() {
      store.givenActive("MWH.001", SMALL, 40, 10);

      assertThatThrownBy(() -> useCase.replace(warehouse("MWH.001", SMALL, 51, 10)))
          .isInstanceOf(DomainValidationException.class)
          .hasMessageContaining("exceeds the maximum capacity");
    }

    private void assertUnchanged(Warehouse current) {
      Warehouse stored = store.row(current.id);
      assertThat(stored.archivedAt).isNull();
      assertThat(store.findByBusinessUnitCode(current.businessUnitCode).id).isEqualTo(current.id);
      assertThat(store.allRows())
          .filteredOn(w -> w.businessUnitCode.equals(current.businessUnitCode))
          .hasSize(1);
    }
  }
}
