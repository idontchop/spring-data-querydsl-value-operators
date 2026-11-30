# Development

This library has no UI. To try it by hand, run the example app in
[examples/value-operators-example](examples/value-operators-example) and send it requests with Postman (or curl).
The example app is also the test vehicle while you change the library.

## Prerequisites

- JDK 21 or newer
- Maven 3.9 or newer
- [Postman](https://www.postman.com/downloads/) (optional)

## Run the example app

From the repository root:

```shell
mvn -f examples/value-operators-example spring-boot:run
```

The app starts on <http://localhost:8080> with an in-memory H2 database seeded from
[data.sql](examples/value-operators-example/src/main/resources/data.sql) (8 employees, 3 departments). It
exposes the same data twice:

| Endpoint | How it gets value operators |
|---|---|
| `GET /employees` | Plain `@RestController` with `@QuerydslPredicate` ([EmployeeController](examples/value-operators-example/src/main/java/com/idontchop/valueoperators/example/EmployeeController.java)) |
| `GET /api/employees` | Spring Data REST, enabled by `@EnableDataRestValueOperators` ([ExampleApplication](examples/value-operators-example/src/main/java/com/idontchop/valueoperators/example/ExampleApplication.java)) |

Try it:

```shell
curl "http://localhost:8080/employees?lastName=ci(startsWith(sm))"
curl "http://localhost:8080/api/employees?salary=gt(90000)&salary=and(lt(140000))"
```

The H2 console is at <http://localhost:8080/h2-console> (JDBC URL `jdbc:h2:mem:example`, user `sa`, no password).
SQL is logged to the console, so you can see the query each request produces.

To run the example's automated checks: `mvn -f examples/value-operators-example test`.

## Test endpoints with Postman

1. In Postman, choose **Import** and select
   [value-operators-example.postman_collection.json](examples/value-operators-example/postman/value-operators-example.postman_collection.json).
2. The collection has two folders with the same requests: **Controller (/employees)** and
   **Spring Data REST (/api/employees)**. Requests are grouped by field type (strings, numbers, enums, dates, nested
   and collections, paging).
3. Every request uses the collection variable `baseUrl` (default `http://localhost:8080`). Change it under the
   collection's **Variables** tab if you run on another port.
4. To try a new query, duplicate a request and edit the **Params** tab. Each operator goes in the value, for example
   key `salary`, value `gte(100000)`. Repeat a key to combine values: `or(...)` is the default, `and(...)` is explicit.

The operators are `eq ne gt gte lt lte contains startsWith starts-with endsWith ends-with matches`, plus the
modifiers `ci(...)` (ignore case) and `not(...)`. They nest, for example `not(ci(contains(smith)))`.

## Change what the example searches

The search fields are whatever the repository binds:

1. **Add a field** to [Employee](examples/value-operators-example/src/main/java/com/idontchop/valueoperators/example/Employee.java)
   (with getter and setter), and add its column to the inserts in `data.sql`. Hibernate recreates the schema on every
   start.
2. **Bind it** in `customize(...)` in
   [EmployeeRepository](examples/value-operators-example/src/main/java/com/idontchop/valueoperators/example/EmployeeRepository.java):
   ```java
   bindings.bind(root.myNewField).all(ExpressionProviderFactory::getPredicate);
   ```
   Querydsl regenerates `QEmployee` when you compile, so `root.myNewField` exists after the next build. Fields of a
   collection need an alias, as `skills.name` shows.
3. **Restart** the app, and add a request for the new field to the Postman collection. If you want to share it,
   export the collection over the file in `postman/`.
4. **Add an assertion** for it to
   [ValueOperatorsExampleTests](examples/value-operators-example/src/test/java/com/idontchop/valueoperators/example/ValueOperatorsExampleTests.java),
   which runs every query against both endpoints.

To add an endpoint instead, write a controller method that takes
`@QuerydslPredicate(root = Employee.class) Predicate predicate` and passes it to `employees.findAll(predicate, ...)`.

## Use your local library build

By default the example uses the released library from Maven Central (`value-operators.version` in the
[example POM](examples/value-operators-example/pom.xml)). To test your changes to the library, install it locally
and point the example at it:

```shell
mvn install -DskipTests -Dgpg.skip
mvn -f examples/value-operators-example spring-boot:run -Dvalue-operators.version=<version in the root pom.xml>
```

If the library's public API changes, update the example in the same change so it keeps compiling and its tests keep
passing.

> **Note:** At `0.2.0`, the library's own `pom.xml` fails to load on Maven 3.10 because it declares
> `spring-boot-starter-web` twice. Until Phase 1 of [MODERNIZATION_PLAN.md](MODERNIZATION_PLAN.md) fixes the build,
> the example can only use the published `0.2.0`.

## Debugging

- Debug the app from your IDE by running `ExampleApplication`, or attach a debugger to
  `mvn -f examples/value-operators-example spring-boot:run -Dspring-boot.run.jvmArguments="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=5005"`.
- The library's log level is set in
  [application.yml](examples/value-operators-example/src/main/resources/application.yml). At `0.2.0`, `DEBUG`
  logs every bean at startup, so the example sets it to `INFO`.

## Known issues in 0.2.0 (shown by the example)

- `status=eq(ON_LEAVE)` / `ne(...)` on an enum field returns 500: the library compares the enum column to a
  String. `contains`, `startsWith`, `ci(...)` and the other string operators work on enums.
- An operator that doesn't apply to the field type (for example `salary=contains(1)`) returns 500 instead of 400.
- `any()` on a collection of simple values (`List<String>`) isn't supported by Spring Data. Use a collection of
  embeddables and bind one of its properties.

These are tracked in [MODERNIZATION_PLAN.md](MODERNIZATION_PLAN.md).
