package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static com.fulfilment.application.monolith.warehouses.domain.usecases.InMemoryWarehouseStore.warehouse;
import static com.fulfilment.application.monolith.warehouses.domain.usecases.TestLocations.SHARED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fulfilment.application.monolith.common.exceptions.DomainValidationException;
import com.fulfilment.application.monolith.common.exceptions.ResourceNotFoundException;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ArchiveWarehouseUseCaseTest {

  private final InMemoryWarehouseStore store = new InMemoryWarehouseStore();
  private final ArchiveWarehouseUseCase useCase = new ArchiveWarehouseUseCase(store);

  @Test
  void archivesTheActiveWarehouseAndKeepsItAsHistory() {
    Warehouse warehouse = store.givenActive("MWH.001", SHARED, 30, 10);
    LocalDateTime before = LocalDateTime.now();

    useCase.archive(warehouse);

    Warehouse stored = store.row(warehouse.id);
    assertThat(stored.archivedAt).isBetween(before, LocalDateTime.now());
    assertThat(warehouse.archivedAt).isEqualTo(stored.archivedAt);
    assertThat(store.findByBusinessUnitCode("MWH.001")).isNull();
    assertThat(store.getAll()).isEmpty();
    assertThat(store.allRows()).hasSize(1);
  }

  @Test
  void archivesByBusinessUnitCodeWhenNoIdIsGiven() {
    Warehouse stored = store.givenActive("MWH.001", SHARED, 30, 10);

    useCase.archive(warehouse("MWH.001", SHARED, 30, 10));

    assertThat(store.row(stored.id).archivedAt).isNotNull();
  }

  @Test
  void onlyArchivesTheWarehouseWithTheGivenCode() {
    Warehouse target = store.givenActive("MWH.001", SHARED, 30, 10);
    Warehouse other = store.givenActive("MWH.002", SHARED, 30, 10);

    useCase.archive(target);

    assertThat(store.row(other.id).archivedAt).isNull();
  }

  @Test
  void failsWhenTheWarehouseDoesNotExist() {
    assertThatThrownBy(() -> useCase.archive(warehouse("MWH.404", SHARED, 1, 0)))
        .isInstanceOf(ResourceNotFoundException.class)
        .hasMessage("No active warehouse with business unit code MWH.404 to archive.");
  }

  @Test
  void failsWhenTheWarehouseIsAlreadyArchived() {
    Warehouse archived = store.givenArchived("MWH.001", SHARED, 30, 10);

    assertThatThrownBy(() -> useCase.archive(archived))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void doesNotArchiveAReplacementThroughAStaleCopyOfThePreviousWarehouse() {
    // the caller loaded MWH.001 (id 1), then it was replaced by a new active row
    Warehouse stale = store.givenArchived("MWH.001", SHARED, 30, 10);
    stale.archivedAt = null;
    Warehouse replacement = store.givenActive("MWH.001", SHARED, 30, 10);

    assertThatThrownBy(() -> useCase.archive(stale))
        .isInstanceOf(ResourceNotFoundException.class);
    assertThat(store.row(replacement.id).archivedAt).isNull();
  }

  @Test
  void rejectsNullWarehouse() {
    assertThatThrownBy(() -> useCase.archive(null))
        .isInstanceOf(DomainValidationException.class)
        .hasMessage("A warehouse with a business unit code is required.");
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" "})
  void rejectsMissingBusinessUnitCode(String businessUnitCode) {
    assertThatThrownBy(() -> useCase.archive(warehouse(businessUnitCode, SHARED, 1, 0)))
        .isInstanceOf(DomainValidationException.class);
  }
}
