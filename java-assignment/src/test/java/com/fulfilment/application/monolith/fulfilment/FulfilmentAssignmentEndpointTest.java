package com.fulfilment.application.monolith.fulfilment;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.Matchers.hasSize;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** HTTP contract of the fulfilment assignment API. The business rules are in FulfilmentServiceTest. */
@QuarkusTest
class FulfilmentAssignmentEndpointTest {

  private static final String PATH = "fulfilment-assignment";

  @Test
  void assignsListsAndRemovesAnAssignment() {
    long store = createStore();
    long product = createProduct();

    long id =
        assign(Map.of("storeId", store, "productId", product, "warehouseBusinessUnitCode", "MWH.012"))
            .statusCode(201)
            .body("id", notNullValue())
            .body("storeId", equalTo((int) store))
            .body("productId", equalTo((int) product))
            .body("warehouseBusinessUnitCode", equalTo("MWH.012"))
            .body("createdAt", notNullValue())
            .extract()
            .jsonPath()
            .getLong("id");

    given().queryParam("storeId", store).get(PATH).then().statusCode(200).body("$", hasSize(1));
    given()
        .queryParam("productId", product)
        .queryParam("warehouseBusinessUnitCode", "MWH.012")
        .get(PATH)
        .then()
        .statusCode(200)
        .body("[0].id", equalTo((int) id));

    // duplicate
    assign(Map.of("storeId", store, "productId", product, "warehouseBusinessUnitCode", "MWH.012"))
        .statusCode(409);

    // a store that is still referenced cannot be deleted (foreign key)
    given().delete("store/" + store).then().statusCode(409);

    given().delete(PATH + "/" + id).then().statusCode(204);
    given().delete(PATH + "/" + id).then().statusCode(404);
    given().queryParam("storeId", store).get(PATH).then().body("$", hasSize(0));
    given().delete("store/" + store).then().statusCode(204);
  }

  @Test
  void listsAllAssignmentsWithoutFilters() {
    given().get(PATH).then().statusCode(200);
  }

  @Test
  void returns404ForUnknownReferences() {
    long store = createStore();
    long product = createProduct();

    assign(Map.of("storeId", 999999, "productId", product, "warehouseBusinessUnitCode", "MWH.012"))
        .statusCode(404);
    assign(Map.of("storeId", store, "productId", 999999, "warehouseBusinessUnitCode", "MWH.012"))
        .statusCode(404);
    assign(Map.of("storeId", store, "productId", product, "warehouseBusinessUnitCode", "MWH.404"))
        .statusCode(404)
        .body("error", equalTo("No active warehouse with business unit code MWH.404."));
  }

  @Test
  void returns400ForAnIncompleteRequest() {
    given().contentType(ContentType.JSON).post(PATH).then().statusCode(400);
    assign(Map.of("storeId", 1))
        .statusCode(400)
        .body("error", equalTo("storeId, productId and warehouseBusinessUnitCode are required."));
  }

  private static ValidatableResponse assign(Map<String, Object> body) {
    return given().contentType(ContentType.JSON).body(body).post(PATH).then();
  }

  private static long createStore() {
    return given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "FE-STORE-" + shortId()))
        .post("store")
        .then()
        .statusCode(201)
        .extract()
        .jsonPath()
        .getLong("id");
  }

  private static long createProduct() {
    return given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "FE-PRODUCT-" + shortId()))
        .post("product")
        .then()
        .statusCode(201)
        .extract()
        .jsonPath()
        .getLong("id");
  }

  private static String shortId() {
    return UUID.randomUUID().toString().substring(0, 8);
  }
}
