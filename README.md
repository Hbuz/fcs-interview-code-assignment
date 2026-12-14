# Fulfilment monolith: code assignment

[![CI](https://github.com/Hbuz/fcs-interview-code-assignment/actions/workflows/ci.yml/badge.svg)](https://github.com/Hbuz/fcs-interview-code-assignment/actions/workflows/ci.yml)

Solution to the [Java code assignment](java-assignment/CODE_ASSIGNMENT.md): a Quarkus 3 / Hibernate ORM
Panache / PostgreSQL service that manages **stores, products, warehouses** and the **fulfilment
assignments** between them.

| | Where |
|---|---|
| Tasks 1–3 and the bonus task | [`java-assignment/src`](java-assignment/src/main/java/com/fulfilment/application/monolith) |
| Answers to the code questions | [`java-assignment/QUESTIONS.md`](java-assignment/QUESTIONS.md) |
| Case study: challenges and strategies | [`case-study/CASE_STUDY.md`](case-study/CASE_STUDY.md) |
| Unit testing documentation and coverage | [`docs/TESTING.md`](docs/TESTING.md) |
| CI/CD pipeline | [`.github/workflows/ci.yml`](.github/workflows/ci.yml) |

## Status

| Item | Status |
|---|---|
| 1. Location: `resolveByIdentifier` | ✅ |
| 2. Store: legacy system notified **only after commit** | ✅ (plus 3 bugs fixed, see below) |
| 3. Warehouse: create, get, list, archive, replace with every validation | ✅ |
| Bonus: warehouses as fulfilment units of products per store | ✅ |
| JUnit tests for positive, negative and error cases | ✅ 131 tests + 3 integration tests on the packaged jar |
| Coverage ≥ 80 % (JaCoCo, enforced by the build) | ✅ 99.6 % lines, 97.0 % branches |
| Exception handling and logging | ✅ one global exception mapper, structured log levels |
| Health checks | ✅ `/q/health/live`, `/q/health/ready` (database included) |
| CI/CD | ✅ GitHub Actions: build and test on JDK 17 and 21, coverage report, container image |

## Running it

**Prerequisites:** JDK 17 or 21, and Docker or Podman (Quarkus Dev Services starts PostgreSQL for
dev and test).

```bash
cd java-assignment
./mvnw quarkus:dev        # http://localhost:8080, Swagger UI at /q/swagger-ui
./mvnw verify             # all tests, integration tests on the jar, coverage report + 80 % gate
```

Coverage report: `java-assignment/target/site/jacoco/index.html`. On JDK 25 or with rootless
Podman, see the notes in [docs/TESTING.md](docs/TESTING.md#2-running-the-tests).

**Production mode** reads the database from `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (defaults match the
original README):

```bash
docker run -d --rm --name quarkus_test -e POSTGRES_USER=quarkus_test -e POSTGRES_PASSWORD=quarkus_test \
  -e POSTGRES_DB=quarkus_test -p 15432:5432 postgres:16
./mvnw package && java -jar target/quarkus-app/quarkus-run.jar
```

## API

| Method and path | Success | Errors |
|---|---|---|
| `GET /warehouse` | 200: active warehouses | |
| `POST /warehouse` | **201** + `Location` | 400 invalid, 409 conflict |
| `GET /warehouse/{id}` | 200 | 404 |
| `DELETE /warehouse/{id}` (archive) | 204 | 404 |
| `POST /warehouse/{businessUnitCode}/replacement` | 200: the new warehouse | 400, 404, 409 |
| `GET / POST / PUT / PATCH / DELETE /store[/{id}]` | 200 / 201 / 204 | 404, 409, 422 |
| `GET / POST / PUT / DELETE /product[/{id}]` | 200 / 201 / 204 | 404, 422 |
| `GET /fulfilment-assignment?storeId=&productId=&warehouseBusinessUnitCode=` | 200 | |
| `POST /fulfilment-assignment` `{storeId, productId, warehouseBusinessUnitCode}` | 201 | 400, 404, 409 |
| `DELETE /fulfilment-assignment/{id}` | 204 | 404 |

Every error has the same JSON body: `{"code": 409, "error": "Location TILBURG-001 already has the maximum number of warehouses (1)."}`.
The full OpenAPI document is served at `/q/openapi`.

## Design decisions

### Task 1: Location
`LocationGateway` became a CDI bean (it is injected into the use cases), uses an immutable
catalogue and returns `null` for unknown or blank identifiers, as documented on the
`LocationResolver` port. The use cases turn that `null` into a 400.

### Task 2: Store → legacy system only after commit
`StoreResource` no longer calls `LegacyStoreManagerGateway`. Inside the transaction it fires a
`StoreChangedEvent`, and `LegacyStoreSynchronizer` observes it with
`@Observes(during = TransactionPhase.AFTER_SUCCESS)`. The container invokes the observer **only
after a successful commit**, and never after a rollback, including a rollback caused by a
constraint that fails at commit time. `StoreEndpointTest` checks both. When the observer runs,
the new row is already visible to a separate transaction; for a duplicate name, the legacy
system is never called.

- The event is an immutable snapshot of the committed values, not the managed entity.
- A legacy failure after the commit cannot undo the commit. It is logged as an error and the
  client still gets its 201/200. The gateway now reports I/O failures instead of
  `printStackTrace()`.
- **Trade-off:** this is *at most once*. If the process dies between commit and call, that
  update is lost. Guaranteed delivery needs a **transactional outbox** (an outbox row written in
  the same transaction, then a relay with retries and idempotent delivery). That is the next step
  if the legacy sync is business critical.

Bugs found and fixed along the way (each covered by a regression test):
1. PUT and PATCH sent the **request body** (no id) to the legacy system instead of the saved store.
2. PATCH checked the **stored** values instead of the request (`if (entity.name != null)`).
3. PATCH could not set the quantity to `0`, because the primitive `int` cannot express "absent".
   It now takes a `StorePatchRequest` with nullable fields.

### Task 3: Warehouse
The use cases hold the rules; the REST adapter only maps between the API and domain models.

| Rule | Check | Status |
|---|---|---|
| Business unit code verification | no **active** warehouse already has the code | 409 |
| Location validation | the location exists in the catalogue | 400 |
| Creation feasibility | active warehouses at the location < `maxNumberOfWarehouses` | 409 |
| Capacity | capacity ≤ the location's `maxCapacity` (400), **and** the sum of active capacities at the location + new capacity ≤ `maxCapacity` (409) | 400 / 409 |
| Stock | 0 ≤ stock ≤ capacity | 400 |
| Replacement: capacity accommodation | new capacity ≥ stock of the replaced warehouse | 400 |
| Replacement: stock matching | new stock = stock of the replaced warehouse | 400 |

400 means "this request can never succeed"; 409 means "it conflicts with what is stored now".

**Assumptions** (documented in the code and spec):
- Archived warehouses are history, not units: they are not listed, `GET`/`DELETE` by id returns
  404, and they do not count against location limits. A business unit code only has to be unique
  among **active** warehouses, otherwise replacement could not reuse it.
- `{id}` in `GET`/`DELETE /warehouse/{id}` is the technical id returned in the `id` field (the
  original integration test archives `/warehouse/1`).
- A replacement may move the business unit to another valid location. The replaced warehouse is
  excluded from the location limits, so an in-place replacement at a single-slot location works.
- Seed data can break today's rules (MWH.001 has capacity 100 at a location with a 40 maximum). The
  rules are enforced on writes; existing rows are left as they are.

**Concurrency.** Two simultaneous requests could both pass the checks:
- a **partial unique index** `(businessUnitCode) WHERE archivedAt IS NULL` makes the database the
  final judge of "one active warehouse per code" (409 via the global mapper);
- **`@Version` optimistic locking** on `DbWarehouse` stops two concurrent replacements or archives of the
  same row;
- `WarehouseRepository.update` **flushes immediately**. Hibernate runs INSERTs before UPDATEs, so a
  replacement would otherwise be inserted while its predecessor was still active, and the index
  would reject it.
- Not covered: two concurrent creates at *different codes* in the same location could exceed its
  limits. A per-location lock (for example a PostgreSQL advisory lock) would close that gap.

**HTTP 201.** RESTEasy reads status annotations from the *generated* interface, so
`@ResponseStatus(201)` on the implementation was ignored. Instead the spec sets
`x-codegen-returnType: jakarta.ws.rs.core.Response` on that operation, and the implementation
returns `201 Created` with a `Location` header.

### Bonus: fulfilment assignments
`FulfilmentAssignment(store, product, warehouseBusinessUnitCode)` with the three limits (2
warehouses per product per store, 3 warehouses per store, 5 product types per warehouse), plus
duplicate and existence checks.
- The warehouse is referenced by **business unit code**, so a replacement inherits the
  assignments with no migration.
- Store and product are foreign keys: deleting a store that is still referenced returns 409.
- The store row is locked (`PESSIMISTIC_WRITE`) while assigning, so concurrent requests cannot
  together exceed the per-store limits.
- Open question for the business: should archiving a warehouse *without* replacement remove its
  assignments? Today they stay, and new assignments require an active warehouse.

### Cross-cutting
- **Exception handling:** domain exceptions (`ResourceNotFoundException`, `DomainValidationException`,
  `BusinessConflictException`) carry no HTTP knowledge. One `GlobalExceptionMapper` replaces the two
  conflicting `ExceptionMapper<Exception>` classes from the original code. It also maps database
  conflicts found anywhere in the cause chain to 409, and never leaks internal messages on 500.
- **Logging:** JBoss Logging everywhere (no `System.out`); INFO for state changes, WARN for rejected
  requests (no stack trace), ERROR with the stack trace for server errors and failed legacy syncs;
  SQL logging only in dev mode.
- **Configuration:** production credentials come from environment variables.
- **Health:** SmallRye Health with the built-in datasource readiness check, used by the packaged-jar IT.

## CI/CD

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs on every push and pull request:
1. **Build and test** on JDK 17 and 21 against a PostgreSQL service container: unit,
   `@QuarkusTest` and packaged-jar integration tests, then the JaCoCo 80 % gate. It publishes a
   coverage summary on the run page and the HTML report as an artifact.
2. **Container image** from `src/main/docker/Dockerfile.jvm`, built on every run and pushed to
   GitHub Container Registry only for `v*` tags.

## What I would do next
- Transactional outbox for the legacy store sync (guaranteed delivery).
- Flyway migrations instead of `drop-and-create` + `import.sql`.
- Move Store and Product to DTOs and repositories, and to OpenAPI specs (see [QUESTIONS.md](java-assignment/QUESTIONS.md)).
- Per-location locking for concurrent warehouse creation; parallel-request tests.
- Mutation testing (PIT) and an OpenAPI breaking-change check in CI.

---
The original code base is based on [quarkusio/quarkus-quickstarts](https://github.com/quarkusio/quarkus-quickstarts).
