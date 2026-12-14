package com.fulfilment.application.monolith.location;

import static org.assertj.core.api.Assertions.assertThat;

import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LocationGatewayTest {

  private final LocationGateway locationGateway = new LocationGateway();

  @Test
  void testWhenResolveExistingLocationShouldReturn() {
    // given
    // when
    Location location = locationGateway.resolveByIdentifier("ZWOLLE-001");

    // then
    assertThat(location).isNotNull();
    assertThat(location.identification).isEqualTo("ZWOLLE-001");
    assertThat(location.maxNumberOfWarehouses).isEqualTo(1);
    assertThat(location.maxCapacity).isEqualTo(40);
  }

  @Test
  void resolvesEveryLocationOfTheCatalogue() {
    assertThat(locationGateway.resolveByIdentifier("AMSTERDAM-001").maxNumberOfWarehouses)
        .isEqualTo(5);
    assertThat(locationGateway.resolveByIdentifier("VETSBY-001").maxCapacity).isEqualTo(90);
  }

  @ParameterizedTest
  @ValueSource(strings = {"UNKNOWN-001", "zwolle-001", "ZWOLLE-001 ", "ZWOLLE"})
  void returnsNullForUnknownIdentifier(String identifier) {
    assertThat(locationGateway.resolveByIdentifier(identifier)).isNull();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  void returnsNullForMissingIdentifier(String identifier) {
    assertThat(locationGateway.resolveByIdentifier(identifier)).isNull();
  }
}
