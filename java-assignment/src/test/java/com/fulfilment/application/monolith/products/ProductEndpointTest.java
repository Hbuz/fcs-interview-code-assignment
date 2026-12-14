package com.fulfilment.application.monolith.products;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.core.IsNot.not;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

@QuarkusTest
public class ProductEndpointTest {

  private static final String PATH = "product";

  @Test
  public void testCrudProduct() {
    final String path = "product";

    // List all, should have all 3 products the database has initially:
    given()
        .when()
        .get(path)
        .then()
        .statusCode(200)
        .body(containsString("TONSTAD"), containsString("KALLAX"), containsString("BESTÅ"));

    // Delete the TONSTAD:
    given().when().delete(path + "/1").then().statusCode(204);

    // List all, TONSTAD should be missing now:
    given()
        .when()
        .get(path)
        .then()
        .statusCode(200)
        .body(not(containsString("TONSTAD")), containsString("KALLAX"), containsString("BESTÅ"));
  }

  @Test
  void getsASingleProduct() {
    given().get(PATH + "/2").then().statusCode(200).body("name", equalTo("KALLAX"));
  }

  @Test
  void returns404ForAnUnknownProduct() {
    given()
        .get(PATH + "/999999")
        .then()
        .statusCode(404)
        .body("error", equalTo("Product with id of 999999 does not exist."));
  }

  @Test
  void createsUpdatesAndDeletesAProduct() {
    String name = uniqueName();
    long id =
        given()
            .contentType(ContentType.JSON)
            .body(Map.of("name", name, "stock", 7, "price", 12.5))
            .post(PATH)
            .then()
            .statusCode(201)
            .body("name", equalTo(name))
            .extract()
            .jsonPath()
            .getLong("id");

    String newName = uniqueName();
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", newName, "description", "updated", "stock", 3))
        .put(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(newName));

    // read back in a new request: the update was committed
    given()
        .get(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(newName))
        .body("description", equalTo("updated"))
        .body("stock", equalTo(3));

    given().delete(PATH + "/" + id).then().statusCode(204);
    given().get(PATH + "/" + id).then().statusCode(404);
  }

  @Test
  void rejectsInvalidRequests() {
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("id", 9, "name", uniqueName()))
        .post(PATH)
        .then()
        .statusCode(422);
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("stock", 1))
        .put(PATH + "/2")
        .then()
        .statusCode(422)
        .body("error", equalTo("Product Name was not set on request."));
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", uniqueName()))
        .put(PATH + "/999999")
        .then()
        .statusCode(404);
    given().delete(PATH + "/999999").then().statusCode(404);
  }

  @Test
  void rejectsMalformedJson() {
    given().contentType(ContentType.JSON).body("{not json").post(PATH).then().statusCode(400);
  }

  private static String uniqueName() {
    return "PRODUCT-" + UUID.randomUUID().toString().substring(0, 8);
  }
}
