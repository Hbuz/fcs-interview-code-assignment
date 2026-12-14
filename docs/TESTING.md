# Testing

This document describes how the Java assignment is tested: the strategy, the tools, how to run
the tests, what each test class covers (positive, negative and error cases), and how coverage
is measured and enforced.

## 1. Strategy

Tests follow the test pyramid. Each risk is tested at the cheapest level that can actually
catch it.

| Level | What it proves | Tools | Speed |
|---|---|---|---|
| **Unit** (67 tests) | Business rules in isolation: warehouse validations, location lookup, error mapping, legacy-sync routing | JUnit 5, AssertJ, Mockito, an in-memory fake of the `WarehouseStore` port | ~0.2 s in total |
| **Integration** (64 tests, `@QuarkusTest`) | What only a running application with a real database can show: transactions (legacy call *after* commit, nothing on rollback), constraints, optimistic locking, flush ordering, JSON and HTTP status codes | Quarkus test framework, RestAssured, PostgreSQL via Dev Services (Testcontainers), `@InjectMock`, `@TestTransaction` | a few seconds plus container start-up |
| **Packaged-artifact smoke** (3 tests, `@QuarkusIntegrationTest`) | The built jar starts, connects to PostgreSQL, serves the API and reports *ready* | failsafe, RestAssured | ~10 s |

Why these choices:

- **Fakes rather than mocks for the domain.** `InMemoryWarehouseStore` behaves like the
  database adapter: it assigns ids and hands out copies, so a use case can only change stored
  data through the port, exactly as in production. Tests then assert on *state* ("the old
  warehouse is archived and the new one is active") rather than on *interactions*, so they do not
  break when the implementation is refactored. Mockito is used where the interaction itself is
  the behaviour under test (which legacy method was called, and with which data).
- **A real PostgreSQL rather than H2.** The partial unique index on active business unit codes
  and the error raised at commit time are PostgreSQL behaviours. An in-memory database would not
  reproduce them.
- **An explicit test location catalogue** (`TestLocations`) for the unit tests, so every test
  states the limits it relies on instead of depending on the production catalogue.

## 2. Running the tests

Prerequisites: JDK 17 or 21, and Docker or Podman (for the PostgreSQL started by Dev Services).

```bash
cd java-assignment
./mvnw test                     # unit + @QuarkusTest
./mvnw verify                   # + integration tests on the packaged jar + coverage report and gate
./mvnw test -Dtest=CreateWarehouseUseCaseTest   # a single class
```

<details>
<summary>Running on JDK 25, or with rootless Podman</summary>

- Quarkus 3.13 ships a ByteBuddy version that does not recognise Java 25 class files. Either use
  JDK 17/21 (as CI does), or set `JDK_JAVA_OPTIONS=-Dnet.bytebuddy.experimental=true`.
- With Podman instead of Docker, start the API socket and point Testcontainers at it:
  `systemctl --user start podman.socket`,
  `export DOCKER_HOST=unix:///run/user/$(id -u)/podman/podman.sock TESTCONTAINERS_RYUK_DISABLED=true`.
</details>

## 3. Conventions

- **Names describe behaviour**, for example `rejectsCapacityAboveWhatIsLeftAtTheLocation`, and
  test bodies follow *given / when / then*.
- **Positive and negative cases are grouped** (`@Nested` classes `Positive`, `InvalidRequest`,
  `Conflict` in the use case tests), so a reader can check each rule against its counter-example.
- **Boundaries are tested explicitly:** stock equal to capacity, a capacity that exactly fills a
  location, a replacement at a location that holds a single warehouse, zero stock.
- **Assertions check the message as well as the type of a failure**, because the message is
  returned to API clients.
- **Data isolation in the shared database.** All `@QuarkusTest` classes share one database:
  - repository and service tests run in a rolled-back transaction (`@TestTransaction`);
  - REST tests create their own data with unique names (`STORE-<uuid>`, `TST.CREATE.01`), each
    writing to a location no other test uses, and never modify the seed warehouses;
  - the packaged-jar IT gets its own fresh database, and orders its methods because it archives
    seed data.

## 4. Test inventory

### Unit tests

| Test class | Positive cases | Negative / error cases |
|---|---|---|
| `location/LocationGatewayTest` (9) | resolves known identifiers with their limits | unknown, wrong-case, padded identifiers → `null`; `null`, empty, blank → `null` |
| `warehouses/.../CreateWarehouseUseCaseTest` (22) | creates with generated id and timestamp; ignores a client-sent id; reuses an *archived* code; archived warehouses free their slot; capacity exactly filling the location; zero stock | **400:** missing/blank code or location, zero/negative/missing capacity, negative/missing stock, `null` body, unknown location, capacity above the location maximum, stock above capacity. **409:** active code already used, location at its maximum number of warehouses, not enough capacity left, already over-booked legacy location. Nothing is stored after a failure. |
| `warehouses/.../ReplaceWarehouseUseCaseTest` (14) | archives the old warehouse and creates the new one with the same code and timestamp; the replaced warehouse does not count against the location (single-slot location); moving to another location; capacity equal to the stock taken over; uses the capacity left by the other warehouses | **404:** nothing to replace, only an archived one exists. **400:** capacity cannot hold the current stock, stock mismatch, invalid attributes, unknown location, capacity above the location maximum. **409:** target location full, not enough capacity left. The old warehouse stays active after any failure. |
| `warehouses/.../ArchiveWarehouseUseCaseTest` (10) | archives and keeps the row as history; archives by code when no id is given; leaves other warehouses alone | **404:** unknown, already archived, a stale copy whose code was meanwhile taken by a replacement. **400:** `null` warehouse, missing/blank code. |
| `common/rest/GlobalExceptionMapperTest` (7) | `WebApplicationException` keeps its status and message; domain exceptions → 404/400/409 | constraint violation deep in a commit-time cause chain → 409; optimistic-lock / stale-state → 409; unexpected exceptions and 5xx → 500 **without** leaking the message; a cyclic cause chain does not loop |
| `stores/LegacyStoreSynchronizerTest` (4) | CREATED → legacy create, UPDATED → legacy update, with the committed values; the event is an immutable snapshot | a legacy failure is logged and not propagated |
| `stores/LegacyStoreManagerGatewayTest` (1) | create and update complete with a name that is not a valid file name, and leave no temp files behind | – |

### Integration tests (`@QuarkusTest`, PostgreSQL)

| Test class | Positive cases | Negative / error cases |
|---|---|---|
| `stores/StoreEndpointTest` (13) | **Task 2:** when the legacy gateway is called, the new store is already visible to a *separate* transaction, i.e. committed. Update sends the saved entity *including its id* (regression test for the original bug). PATCH changes only the fields sent, and `0` counts as a value. List, get, delete. | **Rollback:** a duplicate name fails at commit → 409 and the legacy system is **never** called. A legacy outage does not undo the committed store. Invalid requests (422) never reach the legacy system. 404 for unknown ids on get/put/patch/delete. |
| `products/ProductEndpointTest` (6) | original CRUD test; get single; create → update → read back in a new request → delete | 422 for an id on create or a missing name on update; 404 on get/put/delete of unknown ids; 400 for malformed JSON |
| `warehouses/.../WarehouseEndpointTest` (20) | list active warehouses; get by id; create → 201 with `Location` header and readable afterwards; archive → 204, gone from list and get, and the location slot is reused; replace → 200, new id, old id 404 | **404:** unknown or non-numeric id on get/archive, nothing to replace. **400:** unknown location, capacity above the location maximum, stock above capacity, missing attributes, missing or malformed body, replacement stock mismatch, replacement capacity too small, code in body ≠ code in path. **409:** active code exists, location full, not enough capacity left, replacement into a full location. |
| `warehouses/.../WarehouseRepositoryTest` (6) | create assigns an id and is visible to every active query; archived rows are kept but hidden; update copies every attribute and bumps the optimistic-lock version; remove deletes | update of an unknown id → 404 exception, without an id → NPE; **the database rejects two active warehouses with the same code** (partial unique index) |
| `fulfilment/FulfilmentServiceTest` (12) | assign; search on every filter combination; remove | **rule 1** (max 2 warehouses per product per store); **rule 2** (max 3 warehouses per store, while an existing warehouse can still take new products); **rule 3** (max 5 product types per warehouse, while an existing product can still go to new stores); duplicate → 409; missing ids → 400; unknown store/product, unknown or **archived** warehouse → 404; remove unknown → 404 |
| `fulfilment/FulfilmentAssignmentEndpointTest` (4) | assign → 201, filter, delete → 204 | duplicate → 409; deleting a store that is still referenced → 409 (foreign key); 404 for unknown store/product/warehouse/assignment; 400 for missing body or fields |
| `health/HealthCheckTest` (3) | liveness UP; readiness UP including the database check; `/q/openapi` documents all APIs | – |

### Packaged-artifact tests (`@QuarkusIntegrationTest`)

| Test class | Cases |
|---|---|
| `warehouses/.../WarehouseEndpointIT` (3) | the original list and archive scenarios (now enabled), plus readiness of the packaged jar |

## 5. Coverage

**Tooling.** `@QuarkusTest` classes run on bytecode that Quarkus transforms at build time (Panache
entities, interceptors). A plain JaCoCo agent would instrument the transformed classes, which no
longer match `target/classes`, and report them as uncovered. So:

- the `quarkus-jacoco` extension records coverage for `@QuarkusTest` classes on the original
  bytecode;
- `jacoco-maven-plugin`'s agent records the plain unit tests, skipping the Quarkus class loader;
- both write to `target/jacoco-quarkus.exec`, from which `mvn verify` produces one report.

**Report:** `java-assignment/target/site/jacoco/index.html` (also uploaded as a CI artifact).

**Gate:** the build fails below **80 % line** and **80 % branch** coverage (`jacoco:check`;
thresholds in `pom.xml`). The code generated from the OpenAPI spec (`com.warehouse.api`) is
excluded.

**Current result** (`mvn verify` on this branch):

| Metric | Coverage |
|---|---|
| Lines | **99.6 %** |
| Branches | **97.0 %** |
| Instructions | 99.4 % |
| Methods | 100 % |

Every class has 100 % line coverage except `LegacyStoreManagerGateway` (86.7 %): its
`IOException` branch would need a broken file system to trigger.

## 6. Known gaps and next steps

- **Concurrency** is protected by database mechanisms (partial unique index, `@Version`, a
  pessimistic lock on the store for fulfilment assignments). The unique index is tested; true
  parallel-request tests (for example two simultaneous replacements) are not automated yet.
- **Mutation testing** (PIT) on the `domain` and `fulfilment` packages would show whether the
  assertions are strong enough, beyond the lines executed.
- **Contract testing** of the OpenAPI spec (for example an openapi-diff step in CI) would catch
  breaking API changes.
