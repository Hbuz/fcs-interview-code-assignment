# Questions

Here we have 3 questions related to the code base for you to answer. It is not about right or wrong, but more about what's the reasoning behind your decisions.

1. In this code base, we have some different implementation strategies when it comes to database access layer and manipulation. If you would maintain this code base, would you refactor any of those? Why?

**Answer:**
```txt
There are three strategies side by side:

- Store: Active Record. The entity extends PanacheEntity and is persisted and queried
  through its own static methods (Store.findById, store.persist()).
- Product: Repository. A plain JPA entity plus ProductRepository (PanacheRepository).
- Warehouse: Ports and adapters. A persistence-free domain model (Warehouse), a port
  (WarehouseStore) used by the use cases, and an adapter (WarehouseRepository) that maps
  the domain model to a separate JPA entity (DbWarehouse).

Each is fine on its own; three in one small code base is the problem. Every new
contributor has to learn all three, and the choice for new code becomes arbitrary.
Yes, I would refactor towards two clearly scoped options, and do it gradually, when a
module is touched anyway, not as a big-bang rewrite:

1. Ports and adapters where there is real business logic (Warehouse, and the new
   fulfilment assignments). The use cases can then be unit tested against an in-memory
   fake of the port (which is what CreateWarehouseUseCaseTest and friends do, in
   milliseconds, without a database), and persistence details such as the partial
   unique index or the flush ordering stay inside the adapter.
2. A plain repository for simple CRUD (Product, Store). Adding a port to a CRUD module
   only adds mapping code.

The first refactoring would be Store: it moves from Active Record to a repository. Active
Record mixes persistence into the model. Its static methods can only be mocked with extra
tooling (PanacheMock), and as a result Store is also used directly as the request and
response body. That is how the PATCH endpoint ended up unable to tell "quantity omitted"
from "quantity 0". I fixed that with a dedicated StorePatchRequest, but left the
repository move out of this change to keep the diff focused on the tasks.

Two related changes I would make next:
- Request/response DTOs instead of entities in the Store and Product APIs, so that the
  database schema is not the public contract (today a client can, for example, send an
  "id" on POST).
- Versioned schema migrations (Flyway) instead of drop-and-create plus import.sql. The
  partial unique index on active business unit codes added in this change already shows
  the limit: it lives in import.sql because Hibernate cannot generate it, and it would be
  lost in any environment that does not run that script.
```
----
2. When it comes to API spec and endpoints handlers, we have an Open API yaml file for the `Warehouse` API from which we generate code, but for the other endpoints - `Product` and `Store` - we just coded directly everything. What would be your thoughts about what are the pros and cons of each approach and what would be your choice?

**Answer:**
```txt
API-first (spec -> generated interface, as for Warehouse)

Pros
- The contract is the source of truth. It is written and reviewed before any code, and
  consumers can generate clients or mocks and work in parallel.
- The implementation cannot silently drift from the documentation: the generated
  interface does not compile against a handler that does not match.
- Breaking changes can be caught mechanically (for example an openapi-diff step in CI).
- It forces a separate API model, and therefore a mapping layer between API and domain.
  That is extra code, but it decouples the public contract from the database schema.

Cons
- Generator constraints. I hit one while implementing this: RESTEasy takes the HTTP
  status annotations from the generated interface, so a @ResponseStatus(201) on the
  implementation was ignored and POST /warehouse answered 200. The fix had to go into the
  spec (x-codegen-returnType: jakarta.ws.rs.core.Response) rather than into the code.
- Extra tooling: generator versions tied to the framework, IDE setup for generated
  sources, and generated code style you do not control.
- Slower for small changes, and the spec needs owners and review discipline.

Code-first (handlers written by hand, as for Product and Store)

Pros
- Fastest to write and change, with full control over annotations and types.
- Quarkus can still publish an OpenAPI document generated from the code (this project now
  serves one at /q/openapi for all endpoints), so documentation is not lost entirely.

Cons
- The contract is whatever the code happens to do. Accidental breaking changes are easy,
  for example renaming an entity field that is serialised straight to clients.
- The two styles have already diverged here: Store/Product answer 422 for invalid input,
  the Warehouse spec says 400.

My choice: API-first for every API that crosses a team or system boundary, which in this
domain is most of them: stores sync with a legacy system, and warehouses and fulfilment
are consumed by other parts of the business. I would add a contract check in CI and
migrate Store and Product to specs when they next change. Code-first with a generated
spec is acceptable for internal, short-lived or prototype endpoints with a single
consumer owned by the same team. Whichever is chosen, it should be one convention per
code base.
```
----
3. Given the need to balance thorough testing with time and resource constraints, how would you prioritize and implement tests for this project? Which types of tests would you focus on, and how would you ensure test coverage remains effective over time?

**Answer:**
```txt
Prioritise by risk, and test each risk with the cheapest kind of test that can actually
catch it.

1. Unit tests for the business rules (most tests, written first). The warehouse
   validations and the fulfilment limits are where a bug costs real money or inventory,
   and they are pure logic. With the persistence port replaced by an in-memory fake they
   run in milliseconds, so it is cheap to cover every rule with a positive case, a
   negative case and the boundary (stock == capacity, capacity exactly filling a
   location, a replacement at a single-slot location). Parameterised tests cover many
   invalid inputs at little cost.

2. Integration tests where unit tests cannot prove anything (fewer, but essential):
   - transactions: the legacy system must only be called after the commit, and never
     after a rollback. Only a real transaction manager and database can show this;
   - database behaviour: unique constraints, the partial index on active business unit
     codes, optimistic locking, and Hibernate's flush ordering (archive before insert);
   - the HTTP contract: status codes, error bodies, the Location header, JSON mapping.
   These use @QuarkusTest against a real PostgreSQL started by Dev Services
   (Testcontainers). An in-memory H2 would not have behaved like PostgreSQL for the
   partial index.

3. A few smoke tests on the packaged artifact (@QuarkusIntegrationTest): does the built
   jar start, connect to a database, serve the API and report ready on /q/health.

Things I would deliberately not spend time on: trivial getters and pass-through CRUD
beyond one happy path and one error, and UI-level end-to-end tests.

Keeping coverage effective over time:
- CI runs the whole suite on every push and pull request; nothing merges red.
- JaCoCo fails the build below 80% line and branch coverage. That is a floor, not the
  goal: branch coverage and the per-class report matter more than the total.
- Every bug fix comes with a test that reproduces the bug (StoreEndpointTest does this for
  the PUT/PATCH legacy-sync bugs found in this assignment).
- Mutation testing (PIT) from time to time on the domain package, to check that the tests
  actually assert something and not just execute lines.
- Tests stay fast and isolated (unique test data, rolled-back transactions where possible),
  so people keep running them; flaky tests are fixed or quarantined immediately.
- Tests are reviewed like production code, and contract tests protect the API specs.
```
