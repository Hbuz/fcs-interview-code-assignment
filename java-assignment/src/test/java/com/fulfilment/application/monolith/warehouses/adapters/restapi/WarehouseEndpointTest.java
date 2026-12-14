package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.Matchers.hasItem;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * End-to-end tests of the Warehouse API against PostgreSQL (Dev Services).
 *
 * <p>All {@code @QuarkusTest} classes share one database, so every test creates its own
 * warehouses, each in a location no other test writes to, and never modifies the seed data.
 */
@QuarkusTest
class WarehouseEndpointTest {

  private static final String PATH = "warehouse";

  // --- read ---

  @Test
  void listsActiveWarehouses() {
    given()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("businessUnitCode", hasItem("MWH.012"))
        .body("businessUnitCode", hasItem("MWH.023"));
  }

  @Test
  void getsAWarehouseById() {
    given()
        .get(PATH + "/2")
        .then()
        .statusCode(200)
        .body("id", equalTo("2"))
        .body("businessUnitCode", equalTo("MWH.012"))
        .body("location", equalTo("AMSTERDAM-001"))
        .body("capacity", equalTo(50))
        .body("stock", equalTo(5));
  }

  @Test
  void returns404ForUnknownOrMalformedIds() {
    given()
        .get(PATH + "/999999")
        .then()
        .statusCode(404)
        .body("code", equalTo(404))
        .body("error", equalTo("Warehouse with id 999999 not found."));
    given().get(PATH + "/MWH.012").then().statusCode(404);
  }

  // --- create ---

  @Test
  void createsAWarehouse() {
    var response =
        create(warehouse("TST.CREATE.01", "AMSTERDAM-002", 30, 10))
            .statusCode(201)
            .body("id", notNullValue())
            .body("businessUnitCode", equalTo("TST.CREATE.01"))
            .body("location", equalTo("AMSTERDAM-002"))
            .body("capacity", equalTo(30))
            .body("stock", equalTo(10))
            .extract();
    String id = response.path("id");
    assertThat(response.header("Location")).endsWith("/warehouse/" + id);

    given().get(PATH + "/" + id).then().statusCode(200).body("businessUnitCode", equalTo("TST.CREATE.01"));
    given().get(PATH).then().body("businessUnitCode", hasItem("TST.CREATE.01"));
  }

  @Test
  void createRejectsAnActiveBusinessUnitCode() {
    create(warehouse("MWH.012", "AMSTERDAM-002", 5, 0))
        .statusCode(409)
        .body("error", equalTo("A warehouse with business unit code MWH.012 already exists."));
  }

  @Test
  void createRejectsAnUnknownLocation() {
    create(warehouse("TST.CREATE.02", "ROTTERDAM-001", 5, 0))
        .statusCode(400)
        .body("error", equalTo("Location 'ROTTERDAM-001' is not a valid location."));
  }

  @Test
  void createRejectsALocationThatIsFull() {
    // TILBURG-001 allows a single warehouse: MWH.023
    create(warehouse("TST.CREATE.03", "TILBURG-001", 5, 0))
        .statusCode(409)
        .body("error", containsString("maximum number of warehouses"));
  }

  @Test
  void createRejectsCapacityAboveTheLocationMaximum() {
    create(warehouse("TST.CREATE.04", "EINDHOVEN-001", 71, 0))
        .statusCode(400)
        .body("error", containsString("exceeds the maximum capacity of location EINDHOVEN-001"));
  }

  @Test
  void createRejectsCapacityAboveWhatIsLeftAtTheLocation() {
    // AMSTERDAM-001: 100 in total, 50 used by MWH.012
    create(warehouse("TST.CREATE.05", "AMSTERDAM-001", 60, 0))
        .statusCode(409)
        .body("error", equalTo("Location AMSTERDAM-001 has 50 capacity left, but 60 was requested."));
  }

  @Test
  void createRejectsStockAboveCapacity() {
    create(warehouse("TST.CREATE.06", "ZWOLLE-002", 10, 20))
        .statusCode(400)
        .body("error", equalTo("Stock (20) exceeds the warehouse capacity (10)."));
  }

  @Test
  void createRejectsMissingOrInvalidAttributes() {
    create(Map.of()).statusCode(400).body("error", equalTo("Business unit code is required."));
    create(warehouse("TST.CREATE.07", "ZWOLLE-002", 10, -1))
        .statusCode(400)
        .body("error", equalTo("Stock must be zero or a positive number."));
  }

  @Test
  void createRejectsAMissingOrMalformedBody() {
    given().contentType(ContentType.JSON).post(PATH).then().statusCode(400);
    given().contentType(ContentType.JSON).body("{\"capacity\":").post(PATH).then().statusCode(400);
  }

  // --- archive ---

  @Test
  void archivesAWarehouseAndFreesItsSlotAtTheLocation() {
    // HELMOND-001 allows a single warehouse
    String id =
        create(warehouse("TST.ARCHIVE.01", "HELMOND-001", 20, 5))
            .statusCode(201)
            .extract()
            .path("id");

    given().delete(PATH + "/" + id).then().statusCode(204);

    given().get(PATH + "/" + id).then().statusCode(404);
    given().get(PATH).then().body("businessUnitCode", not(hasItem("TST.ARCHIVE.01")));
    given().delete(PATH + "/" + id).then().statusCode(404);

    // the archived warehouse no longer occupies HELMOND-001, and its code can be reused
    create(warehouse("TST.ARCHIVE.01", "HELMOND-001", 45, 5)).statusCode(201);
  }

  @Test
  void archiveReturns404ForUnknownIds() {
    given().delete(PATH + "/999999").then().statusCode(404);
    given().delete(PATH + "/not-a-number").then().statusCode(404);
  }

  // --- replace ---

  @Test
  void replacesAWarehouseKeepingItsBusinessUnitCode() {
    // VETSBY-001 allows a single warehouse: the replaced one must not count
    String oldId =
        create(warehouse("TST.REPLACE.01", "VETSBY-001", 50, 20))
            .statusCode(201)
            .extract()
            .path("id");

    String newId =
        replace("TST.REPLACE.01", warehouse(null, "VETSBY-001", 80, 20))
            .statusCode(200)
            .body("businessUnitCode", equalTo("TST.REPLACE.01"))
            .body("capacity", equalTo(80))
            .body("stock", equalTo(20))
            .body("id", not(equalTo(oldId)))
            .extract()
            .path("id");

    given().get(PATH + "/" + oldId).then().statusCode(404);
    given().get(PATH + "/" + newId).then().statusCode(200).body("capacity", equalTo(80));
  }

  @Test
  void replaceReturns404WhenThereIsNothingToReplace() {
    replace("TST.UNKNOWN", warehouse(null, "ZWOLLE-002", 10, 0))
        .statusCode(404)
        .body("error", equalTo("No active warehouse with business unit code TST.UNKNOWN to replace."));
  }

  @Test
  void replaceRejectsStockThatDoesNotMatch() {
    replace("MWH.012", warehouse("MWH.012", "AMSTERDAM-001", 50, 6))
        .statusCode(400)
        .body("error", containsString("must match the stock of the warehouse being replaced (5)"));
    given().get(PATH + "/2").then().statusCode(200);
  }

  @Test
  void replaceRejectsCapacityThatCannotHoldTheCurrentStock() {
    // MWH.023 holds 27
    replace("MWH.023", warehouse(null, "TILBURG-001", 20, 27))
        .statusCode(400)
        .body("error", containsString("cannot accommodate the stock"));
  }

  @Test
  void replaceRejectsADifferentBusinessUnitCodeInTheBody() {
    replace("MWH.012", warehouse("MWH.999", "AMSTERDAM-001", 50, 5))
        .statusCode(400)
        .body("error", containsString("does not match the one in the path"));
  }

  @Test
  void replaceRejectsMovingToAFullLocation() {
    replace("MWH.012", warehouse(null, "TILBURG-001", 10, 5))
        .statusCode(409)
        .body("error", containsString("maximum number of warehouses"));
  }

  private static ValidatableResponse create(Map<String, Object> body) {
    return given().contentType(ContentType.JSON).body(body).post(PATH).then();
  }

  private static ValidatableResponse replace(String businessUnitCode, Map<String, Object> body) {
    return given()
        .contentType(ContentType.JSON)
        .body(body)
        .post(PATH + "/" + businessUnitCode + "/replacement")
        .then();
  }

  private static Map<String, Object> warehouse(
      String businessUnitCode, String location, int capacity, int stock) {
    Map<String, Object> body = new HashMap<>();
    if (businessUnitCode != null) {
      body.put("businessUnitCode", businessUnitCode);
    }
    body.put("location", location);
    body.put("capacity", capacity);
    body.put("stock", stock);
    return body;
  }
}
