package com.fulfilment.application.monolith.stores;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@QuarkusTest
class StoreEndpointTest {

  private static final String PATH = "store";

  @InjectMock LegacyStoreManagerGateway legacyGateway;

  // --- legacy system synchronisation (task 2) ---

  @Test
  void createdStoreIsSentToTheLegacySystemOnlyAfterItIsCommitted() {
    AtomicReference<Boolean> committedWhenSent = new AtomicReference<>();
    doAnswer(
            invocation -> {
              Store sent = invocation.getArgument(0);
              // a separate transaction can only see the row once it has been committed
              committedWhenSent.set(
                  QuarkusTransaction.requiringNew().call(() -> Store.findById(sent.id) != null));
              return null;
            })
        .when(legacyGateway)
        .createStoreOnLegacySystem(any());

    long id = createStore(uniqueName(), 4);

    ArgumentCaptor<Store> sent = ArgumentCaptor.forClass(Store.class);
    verify(legacyGateway).createStoreOnLegacySystem(sent.capture());
    assertThat(sent.getValue().id).isEqualTo(id);
    assertThat(sent.getValue().quantityProductsInStock).isEqualTo(4);
    assertThat(committedWhenSent.get()).isTrue();
  }

  @Test
  void nothingIsSentWhenTheTransactionRollsBack() {
    // the unique constraint on the name is only checked when the transaction commits,
    // after the change event has been fired
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", "KALLAX", "quantityProductsInStock", 1))
        .post(PATH)
        .then()
        .statusCode(409)
        .body("code", equalTo(409));

    verify(legacyGateway, never()).createStoreOnLegacySystem(any());
  }

  @Test
  void updateSendsTheCommittedEntityIncludingItsId() {
    long id = createStore(uniqueName(), 4);
    String newName = uniqueName();

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", newName, "quantityProductsInStock", 9))
        .put(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(newName))
        .body("quantityProductsInStock", equalTo(9));

    ArgumentCaptor<Store> sent = ArgumentCaptor.forClass(Store.class);
    verify(legacyGateway).updateStoreOnLegacySystem(sent.capture());
    assertThat(sent.getValue().id).isEqualTo(id);
    assertThat(sent.getValue().name).isEqualTo(newName);
    assertThat(sent.getValue().quantityProductsInStock).isEqualTo(9);
  }

  @Test
  void aLegacyFailureDoesNotUndoTheCommittedChange() {
    doThrow(new UncheckedIOException(new IOException("legacy system down")))
        .when(legacyGateway)
        .createStoreOnLegacySystem(any());

    long id = createStore(uniqueName(), 1);

    given().get(PATH + "/" + id).then().statusCode(200);
  }

  @Test
  void invalidRequestsAreNeverSent() {
    given().contentType(ContentType.JSON).body("{}").post(PATH).then().statusCode(422);
    given().contentType(ContentType.JSON).body("{}").put(PATH + "/1").then().statusCode(422);
    given().contentType(ContentType.JSON).body("{}").patch(PATH + "/1").then().statusCode(422);

    verify(legacyGateway, never()).createStoreOnLegacySystem(any());
    verify(legacyGateway, never()).updateStoreOnLegacySystem(any());
  }

  // --- CRUD and validation ---

  @Test
  void listsStoresSortedByName() {
    given()
        .get(PATH)
        .then()
        .statusCode(200)
        .body(containsString("KALLAX"), containsString("BESTÅ"));
  }

  @Test
  void getsASingleStore() {
    given().get(PATH + "/2").then().statusCode(200).body("name", equalTo("KALLAX"));
  }

  @Test
  void returns404WithAnErrorBodyForAnUnknownStore() {
    given()
        .get(PATH + "/999999")
        .then()
        .statusCode(404)
        .body("code", equalTo(404))
        .body("error", equalTo("Store with id of 999999 does not exist."));
  }

  @Test
  void createRejectsInvalidInput() {
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("id", 5, "name", uniqueName()))
        .post(PATH)
        .then()
        .statusCode(422)
        .body("error", equalTo("Id was invalidly set on request."));
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", " "))
        .post(PATH)
        .then()
        .statusCode(422);
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", uniqueName(), "quantityProductsInStock", -1))
        .post(PATH)
        .then()
        .statusCode(422)
        .body("error", equalTo("quantityProductsInStock must not be negative."));
  }

  @Test
  void updateRejectsUnknownStore() {
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", uniqueName()))
        .put(PATH + "/999999")
        .then()
        .statusCode(404);
  }

  @Test
  void patchChangesOnlyTheFieldsThatAreSent() {
    String name = uniqueName();
    long id = createStore(name, 4);

    // 0 is a real value, not "absent"
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("quantityProductsInStock", 0))
        .patch(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(name))
        .body("quantityProductsInStock", equalTo(0));

    String newName = uniqueName();
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", newName))
        .patch(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(newName))
        .body("quantityProductsInStock", equalTo(0));

    verify(legacyGateway, times(2)).updateStoreOnLegacySystem(any());
  }

  @Test
  void patchRejectsInvalidInput() {
    long id = createStore(uniqueName(), 4);

    given()
        .contentType(ContentType.JSON)
        .body(Map.of("quantityProductsInStock", -3))
        .patch(PATH + "/" + id)
        .then()
        .statusCode(422);
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", ""))
        .patch(PATH + "/" + id)
        .then()
        .statusCode(422);
    given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", uniqueName()))
        .patch(PATH + "/999999")
        .then()
        .statusCode(404);
  }

  @Test
  void deletesAStore() {
    long id = createStore(uniqueName(), 0);

    given().delete(PATH + "/" + id).then().statusCode(204);
    given().get(PATH + "/" + id).then().statusCode(404);
    given().delete(PATH + "/" + id).then().statusCode(404);
  }

  static long createStore(String name, int quantity) {
    return given()
        .contentType(ContentType.JSON)
        .body(Map.of("name", name, "quantityProductsInStock", quantity))
        .post(PATH)
        .then()
        .statusCode(201)
        .body("name", equalTo(name))
        .extract()
        .jsonPath()
        .getLong("id");
  }

  static String uniqueName() {
    return "STORE-" + UUID.randomUUID().toString().substring(0, 8);
  }
}
