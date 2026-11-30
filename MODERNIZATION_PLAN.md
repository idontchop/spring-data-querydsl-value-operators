# spring-data-querydsl-value-operators — Modernization Plan

Analysis date: 2026-11-30. Current release: `0.2.0` on Maven Central, published by hand.

**Goal.** Ship a release that works on **Spring Boot 4.1** with **OpenFeign Querydsl 7.7**, has good documentation and
real tests, and is published to Maven Central by GitHub Actions.

The library does three jobs. Every phase below supports one of them.

1. **Operator syntax.** Turn query strings like `?id=gt(1)`, `?name=ci(startsWith(jo))`, `?status=not(eq(LOCKED))`
   into Querydsl predicates.
2. **Any endpoint.** One annotation puts operators on a plain `@RestController` method.
3. **Spring Data REST.** One annotation, or Boot auto-configuration, puts operators on SDR repository search
   endpoints.

---

## 1. Decisions

| Topic | Decision |
|---|---|
| Spring Boot | Build and test against **4.1.x** (4.1.3 today: Spring Framework 7.0.11, Spring Data 2026.0.3, Spring Data REST 5.1.3). Boot 4.2.0 is GA but out of scope. |
| Querydsl | **`io.github.openfeign.querydsl` 7.7**. 7.8 and 8.0-alpha2 are on Central but not targeted. |
| Library version | **`7.7`**: major.minor follows the OpenFeign Querydsl version we build against (`0.2.0` → `7.7`). Fixes to our own code while Querydsl is still at 7.7 ship as **`7.7.1`, `7.7.2`, …**. Maven orders `7.7 < 7.7.1 < 7.8`. We publish only this library; Querydsl belongs to OpenFeign. |
| Release tag | **`v7.7`** (then `v7.7.1`, …). The release workflow strips the `v` and compares the rest to `project.version`. |
| Java | **21** baseline (`maven.compiler.release=21`). |
| Endpoint annotation | **Both.** `@EnableValueOperators` (type-level) registers support, and `@ValueOperatorPredicate(root = …)` (parameter-level) marks endpoints. Plain `@QuerydslPredicate` keeps stock Spring behavior. |
| Auto-binding | **On.** Every supported path gets operator bindings with no `QuerydslBinderCustomizer`. User `customize(...)` still runs **after** the defaults, so explicit binds, `excluding(...)` and aliases win. |
| Spring Data REST | Keep **`@EnableDataRestValueOperators`**, and add Boot **auto-configuration** (the standard `AutoConfiguration.imports` mechanism) with an on/off property and configuration metadata. |
| API stability | **Breaking changes allowed.** Move classes out of `.experimental`, drop the Boot 1.x/2.x reflection paths, and replace static global state with beans. A migration guide covers it. |
| Tests | **JUnit 5 + AssertJ + MockMvc.** Remove Spock and Groovy. Stores: **JPA (H2)** and **Collections (in-memory)**. |
| Publishing | **Maven Central only** (Central Portal), from GitHub Actions. Earlier releases were published by hand. |
| Extras in scope | java.time support (removes `Date.parse` formats); remove the dead site/antrun profile; runnable example app (**Phase 0, first**, as the developer test vehicle); `CHANGELOG.md` plus migration guide from `0.2.0`. |
| Out of scope | WebFlux/reactive, Boot 4.2, MongoDB, Renovate/Dependabot. |

| Auto-config default | **Opt-in.** The auto-configuration ships, but does nothing until `querydsl.value-operators.enabled=true` (or `…data-rest.enabled=true` for SDR) is set **or** `@EnableValueOperators` / `@EnableDataRestValueOperators` is present. Adding the jar alone never changes how existing endpoints behave. |
| Date-only values on zoned paths | Start of day in **UTC**; change it with `querydsl.value-operators.zone`. |

---

## 2. Current state

### 2.1 Things that block a Boot 4.1 / Querydsl 7.7 build (verified against the real jars)

| # | Problem | Location | Fix |
|---|---|---|---|
| B1 | `com.mysema.commons.lang.Pair` doesn't exist in Querydsl 7.7 (mysema-commons-lang is gone) | `experimental/QuerydslAwareRootResourceInformationHandlerMethodArgumentResolver.java` | Use a private `record` |
| B2 | `org.springframework.data.util.ClassTypeInformation` was removed in Spring Data Commons 4.x | same file | `TypeInformation.of(domainType)` |
| B3 | Boot 4.1 still manages `com.querydsl:querydsl-bom:5.1.0`. It has the **same `com.querydsl.*` packages** as OpenFeign, so having both on the classpath gives split packages and random class loading | `pom.xml` (test deps use `com.querydsl:querydsl-jpa`; APT uses `com.querydsl:querydsl-apt:${querydsl.version}=5.0.0`) | Import `io.github.openfeign.querydsl:querydsl-bom:7.7` **before** the Boot BOM, use only OpenFeign coordinates, and add a Maven Enforcer `bannedDependencies` rule for `com.querydsl:*` |
| B4 | Compile-scope **`spring-boot-starter-web:2.6.0`** and **`spring-webmvc:6.2.0`** leak into every consumer | `pom.xml` | Remove them. Spring modules become `provided`/`optional`, with versions from the Boot BOM |
| B5 | Dead `com.mysema.maven:apt-maven-plugin` generates test Q-classes | `pom.xml` | Use `maven-compiler-plugin` `annotationProcessorPaths` with `io.github.openfeign.querydsl:querydsl-apt:7.7:jpa` and `jakarta.persistence-api` |
| B6 | The integration test can't run: `UserRepository.java_` and `UserDataBootstrap.java_` are disabled, and the tests use JUnit 4 (`SpringRunner`, `org.junit.Test`) | `src/test/java/.../integration/` | Rewrite them in Phase 4 |
| B7 | Spock 1.1 and Groovy 2.4 don't run on Java 21 | `pom.xml`, `src/test/groovy` | Remove; port the spec to JUnit 5 |
| B8 | The POM fails to load on Maven 3.10: `spring-boot-starter-web` is declared twice (once at `2.6.0`), so the library can't be built or installed locally at all | `pom.xml` | Covered by B4. Until Phase 1, the example app can't use a local build |
| B9 | `eq`/`ne` on an enum path return **500**: `EnumPathExpressionProviderImpl` calls `path.eq(String)`, and Hibernate 6 rejects a String for an enum parameter. Found with the example app (`status=eq(ON_LEAVE)`) | `EnumPathExpressionProviderImpl.eq/ne` | Convert with `Enum.valueOf(path.getType(), value)` (case-insensitive with `ci`); an unknown constant → 400. The example's `@Disabled` test covers it |

### 2.2 Design problems (fixed by the breaking changes)

| # | Problem | Location | Fix |
|---|---|---|---|
| D1 | `supportsUnTypedValues` is a **static mutable flag** that BeanPostProcessors flip globally | `ExpressionProviderFactory` | Remove it. The library's resolvers always pass raw strings |
| D2 | The alias registry is a static, non-thread-safe `HashMap` | `ExpressionProviderFactory.PATH_ALIAS_REGISTRY` | Make it an instance `ConcurrentHashMap` on a bean. Keep a stateless static facade for interface-default `customize` methods (Section 3.4) |
| D3 | Path dispatch uses `key.getClass().getSimpleName()` string switching, which misses subclasses and `ComparablePath`, `BooleanPath`, `TimePath` | `ExpressionProviderFactory` | Use `instanceof` pattern matching. Add Boolean, Comparable (UUID) and Time support. Unknown paths fall back to `eq` |
| D4 | Uses a Guava `LoadingCache` only to cache stateless providers | same | Use singleton providers and remove the Guava dependency |
| D5 | Operator support depends on a **ThreadLocal servlet filter** (`QuerydslHttpRequestContext*`) that strips operators before Spring converts types and restores them later. This breaks with async work, virtual-thread handoff and anything off the request thread | `experimental/QuerydslHttpRequestContext*`, `ThreadLocal…Strategy` | **Delete it.** The new resolvers skip type conversion, and each provider parses its own value (see 3.2), so no request-scoped state is needed |
| D6 | BeanPostProcessors replace Spring's resolvers through reflection (`ConstructorUtils.invokeConstructor`), with Boot 1.5/2.x fallbacks | `QuerydslPredicateArgumentResolverBeanPostProcessor`, `QuerydslAwareRoot…BeanPostProcessor` | MVC: delete it and register a new resolver through `WebMvcConfigurer`. SDR: keep one small BPP that calls the constructor directly (see 3.3) |
| D7 | `delegatedConversions` is hard-coded to `null` with a `// @TODO`, so the SDR conversion delegate never runs | `QuerydslAwareRoot…BeanPostProcessor` | Remove it; it isn't needed after D5 |
| D8 | Debug logs like `log.debug("71 …")` / `"77"` / `"82"` | both BPPs | Remove |
| D9 | `commons-collections4`, `cglib-nodep`, `objenesis 2.5.1` and Lombok are leftovers | `pom.xml` | Remove the unused ones. Lombok is optional; prefer plain Java and records |

### 2.3 Build, release and docs problems

| # | Problem | Fix |
|---|---|---|
| R1 | The workflow runs `mvn deploy` with `GITHUB_TOKEN` (GitHub Packages), but the POM has **no `distributionManagement`**, and `central-publishing-maven-plugin` 0.6.0 takes over `deploy` and sends it to Central. As configured, the workflow can't succeed | Rewrite it for Central (Phase 6) |
| R2 | `maven-gpg-plugin` (1.6) signs in `verify` **for every build**, so local and CI builds fail without a key | Move signing into a `release` profile |
| R3 | `build-tools/deploy/private-key.gpg.enc` and `settings.xml` belong to the retired OSSRH flow | Delete them; the key goes in GitHub secrets |
| R4 | The `reporting` profile copies `../README.md` and `../examples/...`, which don't exist | Delete the profile, `build-tools/site/` and the antrun/site/doxia plugins |
| R5 | Checkstyle 2.17 is skipped by default, and JaCoCo exists only in a profile | Optional: upgrade Checkstyle or drop it. Run JaCoCo in CI |
| R6 | The README describes Boot 2.0.5, Java 8, a Querydsl 4.1.4 dependency list and Boot 1.x notes. Many links point to the original Bitbucket repo, and the Maven coordinates say "(in development)" | Rewrite it (Phase 5) |
| R7 | No CI on pull requests | Add `ci.yml` (Phase 6) |

---

## 3. Target design

### 3.1 Packages

```
com.idontchop.spring.data.querydsl.value.operators
├── Operator, OperatorAndValue                 (public; unchanged syntax)
├── ValueOperators                              (static, stateless facade: predicate(path, values))
├── ExpressionProvider, ExpressionProviderRegistry (bean; replaces ExpressionProviderFactory)
├── provider/   String/Number/Enum/Boolean/Comparable/Date/DateTime/Time providers
├── binding/    ValueOperatorBindingsCustomizer (auto-binds every supported path)
├── web/        @EnableValueOperators, @ValueOperatorPredicate, ValueOperatorPredicateArgumentResolver
├── rest/       @EnableDataRestValueOperators, SDR resolver + BPP
└── autoconfigure/ ValueOperatorsAutoConfiguration, ValueOperatorsProperties
```

`.experimental` goes away. The operator syntax (`eq ne gt gte lt lte contains startsWith starts-with endsWith
ends-with matches ci not and or`) and the default rules (implicit `eq`, implicit `or` between repeated parameters) **do
not change**.

### 3.2 Conversion model (replaces D1, D5, D7)

- The library's resolvers create `QuerydslPredicateBuilder` with a `ConversionService` that **never converts**, so
  bindings receive the raw request strings.
- Each `ExpressionProvider` parses its own operand: `Number` by the path's `getType()`, `Enum` with `valueOf` (`eq`/`ne`
  exact; `contains`/`startsWith` match against enum names), Boolean, UUID/Comparable, and java.time (3.5).
- Parse errors become a single `InvalidValueOperatorException`, which maps to **400** through a
  `@ResponseStatus`/`ProblemDetail` advice the library contributes. A bad value never causes a 500.
- Stock `@QuerydslPredicate` endpoints aren't touched.

### 3.3 Wiring

**Plain MVC (goal 2)**

```java
@SpringBootApplication
@EnableValueOperators             // or set querydsl.value-operators.enabled=true
class App {}

@GetMapping("/users")
Page<User> search(@ValueOperatorPredicate(root = User.class) Predicate predicate, Pageable pageable) {
    return users.findAll(predicate, pageable);
}
```

- `@EnableValueOperators` → `@Import(ValueOperatorsMvcConfiguration)`, a `WebMvcConfigurer` that adds
  `ValueOperatorPredicateArgumentResolver`. No reflection and no BeanPostProcessor.
- `@ValueOperatorPredicate` has the same attributes as `@QuerydslPredicate` (`root`, `bindings`). It builds
  bindings as follows: `ValueOperatorBindingsCustomizer` defaults first, then the `bindings` customizer or the
  repository's `QuerydslBinderCustomizer`.
- Spike (S1): confirm the cleanest way to bind **every** path by type. Options, in order of preference:
  `QuerydslBindings.bind(Class)` per supported Java type; a `QuerydslBindingsFactory` subclass scoped to our resolver;
  or walking the Q-class paths. **The defaults must apply only in our resolvers**, not as a global
  `QuerydslBinderCustomizerDefaults` bean, so that `@QuerydslPredicate` behavior stays unchanged.

**Spring Data REST (goal 3)**

```java
@SpringBootApplication
@EnableDataRestValueOperators      // or set querydsl.value-operators.data-rest.enabled=true
class App {}
```

- SDR's own `getCollectionResource` uses `@QuerydslPredicate RootResourceInformation`, so its
  `repoRequestArgumentResolver` bean has to be replaced. Keep one small `BeanPostProcessor` that calls the
  constructor of our `RootResourceInformationHandlerMethodArgumentResolver` subclass **directly**.
- Spike (S2): check whether SDR 5.1's own `QuerydslAwareRootResourceInformationHandlerMethodArgumentResolver` (it still
  exists in 5.1.3) can be extended or configured instead of keeping our copy of Oliver Gierke's class. Prefer
  extending it.

**Boot auto-configuration**

- `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` →
  `ValueOperatorsAutoConfiguration`, plus nested `Mvc` and `DataRest` configurations.
- Conditions: `@ConditionalOnClass(Predicate, QuerydslPredicateArgumentResolver)`,
  `@ConditionalOnWebApplication(type = SERVLET)`, and `@ConditionalOnBooleanProperty("querydsl.value-operators.enabled")`
  (**opt-in**: no `matchIfMissing`). The `DataRest` part also needs `@ConditionalOnClass(RepositoryRestMvcConfiguration)`
  and `querydsl.value-operators.data-rest.enabled=true`. The `@Enable…` annotations turn it on regardless of the
  property.
- Ordering: `@AutoConfiguration(after = …)` the Boot 4 Spring Data web and Data REST auto-configurations. Boot 4 is
  split into modules, so **check the exact class names and packages** against `spring-boot-data-rest` /
  `spring-boot-data-commons` 4.1.
- `@ConfigurationProperties("querydsl.value-operators")` record `ValueOperatorsProperties { enabled, zone,
  dataRest.enabled }`. Add `spring-boot-configuration-processor` (optional) so IDEs get metadata.
- The `@Enable…` annotations and auto-config import the same configuration classes, guarded with
  `@ConditionalOnMissingBean`, so using both does nothing extra.
- Spring Boot deps are `optional`. The core (`Operator`, providers, `ValueOperators`) needs only `querydsl-core` and
  `spring-data-commons`.

### 3.4 Manual bindings stay possible

Users who write `QuerydslBinderCustomizer.customize` as an interface default method can't inject beans, so a static,
**stateless** facade stays:

```java
bindings.bind(root.emails.any().address).as("emails.address")
        .all(ValueOperators::predicate);
```

Aliases: S3 checks whether the alias can be read from the `QuerydslBindings`/`PathInformation` passed in. If it can,
remove `registerAlias`. If not, keep the registry as a `ConcurrentHashMap` and document it.

### 3.5 java.time

| Querydsl path / Java type | Accepted input | Notes |
|---|---|---|
| `DatePath<LocalDate>` | `2026-01-31` | ISO-8601 |
| `DateTimePath<LocalDateTime>` | `2026-01-31T10:15:30`, `2026-01-31` | date-only = start of day |
| `DateTimePath<Instant / OffsetDateTime / ZonedDateTime>` | `2026-01-31T10:15:30Z`, `…+02:00`, `2026-01-31` | date-only = start of day in the configured zone (default UTC) |
| `TimePath<LocalTime>` | `10:15`, `10:15:30` | new |
| `java.util.Date`, `java.sql.Timestamp`, `java.sql.Date` | ISO-8601 as above | **breaking:** the `Date.parse` formats (`02/28/2019 15:00:33 UTC`) are gone |

Supported operators: `eq ne gt gte lt lte`. `contains`, `startsWith` and the other string operators on temporal paths
return 400.

---

## 4. Phase 0 — Example application (test vehicle) ✅

Done first, so every later phase has a running app to check against.
[examples/value-operators-example](examples/value-operators-example) is a separate small Boot app with its own
`pom.xml` and parent. It is **not** a reactor module of the published artifact, so it never gets released.
[DEVELOPMENT.md](DEVELOPMENT.md) explains how to run it and test it with Postman.

- JPA + H2 with seed data: `Employee` (String, Integer `salary`, enum `status`, `LocalDate hiredOn`), nested
  `Department`, and an embeddable collection `skills` (`skills.name`, `skills.years`).
- The same data on two endpoints: `GET /employees` (plain `@RestController`) and `GET /api/employees` (Spring Data
  REST).
- A Postman collection (`postman/`) with every operator grouped by field type, for both endpoints.
- `ValueOperatorsExampleTests` (MockMvc) runs each query against both endpoints.
- Run: `mvn -f examples/value-operators-example spring-boot:run`. The library version is the
  `value-operators.version` property (default: `0.2.0` from Central; override it to use a locally installed build).

**Starting point.** It runs against the published `0.2.0` on Boot 3.4.13 and OpenFeign Querydsl 6.8, using 0.2.0's
API (`@QuerydslPredicate`, `QuerydslPredicateArgumentResolverBeanPostProcessor`, `@EnableDataRestValueOperators`,
per-repository `customize(...)` bindings). This records today's behavior as the baseline.

**How it moves forward.** Each later phase updates the example in the same change:

| Phase | Example change |
|---|---|
| 1–2 | Point it at the local `7.7` build; Boot 4.1.3, OpenFeign Querydsl 7.7. Same API, all tests still green |
| 3 | Switch to `@EnableValueOperators` + `@ValueOperatorPredicate`; delete the BPP config and the manual `customize(...)` bindings (auto-bind); enable the `@Disabled` enum test; change 500 expectations to 400; add `Instant`/`OffsetDateTime` fields for java.time |
| 6 | CI builds and tests it against the installed library; after release, against the published `7.7` |

**Findings from running it** (added to Section 2): B8 and B9, plus the 500-on-unsupported-operator behavior that
Section 3.2 already covers.

## 5. Phase 1 — Build and dependencies

1. `pom.xml`:
   - `<version>7.7</version>`; `maven.compiler.release=21`; remove `java.source/target.version`.
   - `dependencyManagement`: `io.github.openfeign.querydsl:querydsl-bom:7.7` **first**, then
     `spring-boot-dependencies:4.1.3` (property `spring-boot.version`, `querydsl.version=7.7`).
   - Main deps: `querydsl-core`; `spring-data-commons` (provided); `spring-webmvc`, `spring-data-rest-webmvc`,
     `spring-boot-autoconfigure`, `jakarta.servlet-api` (optional/provided); `slf4j-api`. Remove Guava,
     commons-collections4, commons-lang3 (only if trivially replaceable), `querydsl-collections` in main scope (moves to
     test), Lombok (unless kept on purpose), and the stray `spring-boot-starter-web:2.6.0` / `spring-webmvc:6.2.0`.
   - Test deps: `spring-boot-starter-test`, `spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`,
     `spring-boot-starter-data-rest`, `h2`, `io.github.openfeign.querydsl:querydsl-jpa`,
     `io.github.openfeign.querydsl:querydsl-collections`. (Boot 4 starter names are modular; check against 4.1.)
   - Plugins: compiler (`annotationProcessorPaths` → `querydsl-apt:7.7:jpa`, `jakarta.persistence-api`,
     `spring-boot-configuration-processor`); surefire (unit `*Test`) and failsafe (`*IT`) always on (no profile); JaCoCo
     always on; `maven-enforcer-plugin` (Java ≥ 21, Maven ≥ 3.9, ban `com.querydsl:*`, `dependencyConvergence`); source and
     javadoc jars stay.
   - Delete: `apt-maven-plugin`, `build-helper` groovy source roots, `gmavenplus`, `reporting` profile, the duplicate
     gpg executions (moves to `release`, Phase 6).
2. Add the Maven Wrapper (`mvn wrapper:wrapper`) so the build is reproducible locally and in CI.
3. Delete `build-tools/site/`, `build-tools/deploy/`, `src/test/groovy/`. Keep `build-tools/code_quality/checkstyle.xml`
   only if Checkstyle stays (R5).

**Exit:** `./mvnw -B verify` compiles main code on Boot 4.1.3 and Querydsl 7.7 (B1–B5 and B8 fixed). Tests may
still be red. `mvn install` works, so the example app can use the local build.

## 6. Phase 2 — Compatibility fixes (no redesign yet)

Fix B1 and B2, and remove the reflection fallbacks (D6, D8), so the **existing** behavior compiles and runs on Boot 4.1.
This keeps "upgrade" separate from "redesign" in the git history and gives a known-good checkpoint.

**Exit:** the ported `UsersSearchIT` (Phase 4, first slice) passes against the old wiring, and the example app's
tests pass on Boot 4.1.3 against the local `7.7` build.

## 7. Phase 3 — Redesign (Section 3)

In order: provider dispatch and parsing (D3, D4, B9, 3.2) → `ValueOperators` facade and registry bean (D1, D2) →
`@ValueOperatorPredicate` + resolver + auto-bind (S1) → SDR resolver (S2) → auto-configuration and properties → delete
`.experimental`, the filter and the ThreadLocal classes (D5, D7) → java.time (3.5) → 400 error mapping.

Add JSpecify `@NullMarked` package annotations to match Spring Framework 7's null-safety conventions.

**Exit:** all of Phase 4 passes, no class from `.experimental` remains, and the example app uses only the new API
(see the Phase 0 table) with no `@Disabled` tests.

## 8. Phase 4 — Tests

| Layer | Scope | Tooling |
|---|---|---|
| Unit: operator parsing | `OperatorAndValue` and the grammar: nesting (`not(ci(eq(x)))`), kebab aliases, implicit `eq`/`or`, escaping of `(` `)` `,` inside values, empty values, malformed input → exception | JUnit 5 parameterized |
| Unit: providers | Each provider × each operator × single and multi value, evaluated against **in-memory collections** with `querydsl-collections` (`CollQueryFactory.from(q, list).where(p)`). Covers String (ci, regex), Number (Integer/Long/BigDecimal), Enum, Boolean, UUID, every java.time type in 3.5, `java.util.Date` | JUnit 5 + AssertJ |
| Unit: bindings | Auto-bind covers every supported path type; user `customize` overrides defaults; `excluding` and aliases work; unsupported paths fall back to `eq` | JUnit 5 |
| Auto-config | **Off by default** (the jar alone changes nothing); `enabled=true` or `@EnableValueOperators` turns it on; DataRest part only with SDR on the classpath and its flag or annotation; `@Enable…` + property doesn't register beans twice; property metadata exists | `ApplicationContextRunner` / `WebApplicationContextRunner` |
| Integration: MVC | `@ValueOperatorPredicate` endpoint on JPA/H2: port **every** case in `UsersSearchIT` plus java.time, enum `contains`, 400 for bad values, pagination and sort still work, a plain `@QuerydslPredicate` endpoint in the same app **keeps stock behavior** | `@SpringBootTest` + `MockMvc` (`*IT`, failsafe) |
| Integration: SDR | Same matrix through `/users/search/...` with `@EnableDataRestValueOperators` and with auto-config only | `@SpringBootTest` + `MockMvc` |
| Concurrency | Run parallel requests with different operators to prove there's no shared mutable state (a guard against D1/D2/D5 coming back) | `@SpringBootTest`, parallel executor |

Notes:
- Prefer `MockMvc` (or Boot 4's `RestTestClient`) to `TestRestTemplate`, which moved to a separate module in Boot 4.
  JSON is Jackson 3 (`tools.jackson`) in Boot 4.
- Re-enable and modernize the test fixtures (`UserRepository`, data bootstrap → `data.sql` or an
  `ApplicationRunner`, and the `users/*.json` fixtures).
- Coverage target: ≥ 85% line coverage on `provider/` and the operator parser, measured with JaCoCo in CI. Report it,
  but don't gate on it at first.

## 9. Phase 5 — Documentation

Rewrite `README.md` for people who use the library, and move background material out of it:

1. **What it does.** Three sentences and one before/after URL example.
2. **Install.** Maven and Gradle coordinates `com.idontchop:spring-data-querydsl-value-operators:7.7`, plus the
   compatibility table (library ↔ Querydsl ↔ Boot ↔ Java) and the versioning rule (major.minor = OpenFeign Querydsl;
   the patch digit is for library-only fixes).
3. **Quick start, plain controller.** Q-class generation with `querydsl-apt:7.7:jpa` → repository extends
   `QuerydslPredicateExecutor` → `@ValueOperatorPredicate`. Copy-paste ready.
4. **Quick start, Spring Data REST.** `querydsl.value-operators.data-rest.enabled=true` or
   `@EnableDataRestValueOperators`, with an example URL.
5. **Operator reference.** One table: operator, applies to (types), example URL, resulting predicate. Includes the
   defaults, nesting, `ci`, `not`, `and`/`or`, and value escaping.
6. **Types and formats.** The java.time table from 3.5; Enum, Boolean and UUID rules; error responses (400 +
   `ProblemDetail` example).
7. **Customizing.** `excluding`, `excludeUnlistedProperties`, aliases for collection paths, overriding a single path,
   the `ValueOperators::predicate` facade for manual bindings.
8. **Configuration properties.** A table for `querydsl.value-operators.*`.
9. **Avoiding the `com.querydsl` / OpenFeign clash.** Why it happens and how to fix it (BOM order, the enforcer rule).
10. **Example app** (link to DEVELOPMENT.md), **Contributing** (build, test and release commands), **License**, and **Credits** (gt_tech and
    galegofer forks, kept short).

Also:
- `CHANGELOG.md` in Keep a Changelog format, starting at `7.7`.
- `docs/MIGRATING-0.2-to-7.7.md`: package moves, removed classes (filter, ThreadLocal holders, BPPs,
  `setSupportsUnTypedValues`), `ExpressionProviderFactory.getPredicate` → `ValueOperators.predicate`, date format
  change, the new annotations, Boot 4.1 / Java 21 baseline, and switching `com.querydsl` → `io.github.openfeign.querydsl`.
- Javadoc on every public type, with `package-info.java` per package. The javadoc build runs with `-Xdoclint` and must
  produce no warnings.
- Update the `<description>` in the POM: remove "Maintained for personal usage…" and describe the library.
- Fix every Bitbucket link, and point Spring and Querydsl API links at the current docs.

## 10. Phase 6 — CI and release to Maven Central

The namespace `com.idontchop` is already verified on Central (`0.2.0` is there), so only credentials and automation
are needed.

1. **`release` profile** in `pom.xml`:
   - `maven-gpg-plugin` 3.x, `sign` in `verify`, passphrase from `MAVEN_GPG_PASSPHRASE` (no `gpg.passphrase` in
     settings).
   - `central-publishing-maven-plugin` **0.12.0** (latest), `publishingServerId=central`, `autoPublish=true`,
     `waitUntil=published`.
   - Source and javadoc jars (already present). Central requires them along with signatures and a complete POM
     (name, description, url, licenses, developers, scm). Fix the SCM `developerConnection` to
     `scm:git:ssh://git@github.com/idontchop/spring-data-querydsl-value-operators.git`.
2. **`.github/workflows/ci.yml`**, on push and PR: `actions/checkout@v4`, `actions/setup-java@v4` (Temurin 21, Maven
   cache), `./mvnw -B verify`, `./mvnw -B install -DskipTests`, then
   `mvn -B -f examples/value-operators-example verify -Dvalue-operators.version=<project.version>`. Upload the JaCoCo report.
3. **Replace `.github/workflows/github-packages-publish.yml`** with `release.yml`:
   - Trigger: `release: types: [published]`.
   - A guard step fails if the tag without its `v` (`v7.7` → `7.7`) ≠ `project.version`.
   - `setup-java` with `server-id: central`, `server-username: CENTRAL_TOKEN_USERNAME`,
     `server-password: CENTRAL_TOKEN_PASSWORD`, `gpg-private-key: ${{ secrets.GPG_PRIVATE_KEY }}`,
     `gpg-passphrase: MAVEN_GPG_PASSPHRASE`.
   - `./mvnw -B -P release deploy`.
   - Permissions: `contents: read` (it no longer needs `packages: write`).
4. **Repository secrets to create** (manual): `CENTRAL_TOKEN_USERNAME`, `CENTRAL_TOKEN_PASSWORD` (a Central Portal
   user token, not the account password), `GPG_PRIVATE_KEY` (ASCII-armored), `GPG_PASSPHRASE`. Check that the public
   key is on `keyserver.ubuntu.com` / `keys.openpgp.org`.
5. **Dry run.** Before the real tag, run `./mvnw -P release deploy` with `autoPublish=false` from a branch (or use
   `workflow_dispatch`), check the bundle in the Central Portal UI, then drop it.
6. Release: tag `v7.7`, create the GitHub release with CHANGELOG notes, and the workflow publishes. Check it on
   `repo1.maven.org` and in a clean consumer project, the example app pointed at the released version.

---

## 11. Definition of done

- [ ] `./mvnw -B verify` is green on Java 21 with Boot 4.1.3 and Querydsl 7.7. The enforcer finds no `com.querydsl:*`
      artifacts.
- [ ] The published POM has no compile-scope Spring Boot starters. `mvn dependency:tree` of a consumer shows only
      `querydsl-core` and its transitive dependencies.
- [ ] Goal 1: every operator in the README table has a unit test **and** an integration test.
- [ ] Goal 2: a new Boot 4.1 app gets operators on a controller with **one dependency + `@ValueOperatorPredicate`**,
      and no `QuerydslBinderCustomizer`.
- [ ] Goal 3: SDR search gets operators with one dependency plus **one property or `@EnableDataRestValueOperators`**.
- [ ] Adding the jar without the property or annotation changes no existing endpoint.
- [ ] No static mutable state, ThreadLocals or reflection-based constructor swaps remain.
- [ ] README, CHANGELOG, migration guide, DEVELOPMENT.md and javadoc are complete. The example app uses the new API
      and its tests pass in CI.
- [ ] `7.7` is on Maven Central, published by `release.yml`, and the example app works against the released artifact.

## 12. Risks

| Risk | Mitigation |
|---|---|
| Spring Data 2026.0 is compiled against `com.querydsl` 5.1 APIs, and OpenFeign 7.7 may differ in signatures used at runtime | The integration tests exercise the real Spring Data paths. OpenFeign's own build tests against Boot 4.1.x |
| SDR internals (`RootResourceInformationHandlerMethodArgumentResolver`, the `repoRequestArgumentResolver` bean name) change in a 4.1.x patch | Keep the SDR adapter small and isolated (S2). The SDR integration test fails fast on such changes |
| Auto-binding every path exposes fields that weren't searchable before | Document `excludeUnlistedProperties`. The migration guide calls this out |
| Removing the `Date.parse` formats breaks existing clients | Documented as breaking. ISO-8601 is the only supported format |
