# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Kotlin library translating RSQL query strings (parsed by the built-in, dependency-free `RsqlParser`) into Jimmer ORM `KNonNullExpression<Boolean>` predicates, ported from `rsql-hibernate-jpa` (https://github.com/ichanzhar/rsql-hibernate-jpa). Published to Maven Central as `com.github.ichanzhar:jimmer-rsql-support`.

**Current state: 0.2.0 - built-in RSQL parser replaced `rsql-parser`, Kotlin 2.4.21, JDK 21.** 0.1.0 shipped all six phases: full operator set
(parser layer, SelectorResolver with EXISTS collections, all COMMON operators,
Postgres `=jsonbeq=`/`=jsoneq=` with bound-parameter fragments), behavior guards
(strict `=isEmpty=` booleans, wildcard-requires-string), README with the operator
reference, and both example suites at 38 tests each. Release is owner-triggered via
the manual GitHub release workflow (nmcp -> Maven Central, tags `v<version>`). Note:
jimmer-spring-boot-starter 0.9.96 is incompatible with Spring Boot 4.1.0; the Boot
example wires a manual `KSqlClient` bean over `jimmer-sql-kotlin` instead.

## Commands

Root build contains exactly one module (`jimmer-rsql-support`), JDK 21:

```
./gradlew build
```

Examples under `examples/` are fully independent Gradle builds (own wrapper, own `settings.gradle.kts`), NOT included in the root build or CI. They consume the library via `includeBuild("../..")`. Run their tests from inside each example directory:

```
cd examples/spring-boot4-postgres-example && ./gradlew test
cd examples/ktor-postgres-example && ./gradlew test
```

The library module has plain unit tests (kotlin.test, no Docker) for the parser and the operations registry under `jimmer-rsql-support/src/test`; they run as part of `./gradlew build`. All integration tests live in the examples, Testcontainers-based (Docker required). Run a single test class: `./gradlew test --tests 'BookControllerIntegrationTest'`.

## Architecture

Package root: `com.github.ichanzhar.rsql.jimmer`.

Data flow: RSQL string → `RsqlParserFactory` (returns the `RsqlParser` cached in `RsqlOperationsRegistry`) → sealed `RsqlNode` tree (`And`/`Or`/`Comparison`) → `JimmerRsqlVisitor` (pure fold, no mutation) → `SelectorResolver` (walks dotted selectors against `ImmutableType`/`ImmutableProp` metadata) → operator `Processor` from `ProcessorsFactory` → composed predicate via null-ignoring `and(...)`/`or(...)`.

Three layers:

- **Parser layer** (ORM-agnostic): `parser/` holds the built-in `RsqlParser` (recursive descent, rejects nesting deeper than 64, `RsqlParseException` carries the position, operators sharing a symbol are rejected at construction), `RsqlOperator` (equal by primary symbol) and the sealed `RsqlNode`. Ported from rsql-hibernate-jpa: `RsqlOperation`, `ParserContext` (COMMON/POSTGRESQL), `utils/RsqlOperationsRegistry`, `utils/RsqlParserFactory`, `utils/ArgumentConvertor`, `utils/JavaTypeUtil`, exceptions. Target types come from `ImmutableProp.returnClass` instead of the JPA metamodel.
- **Resolution** (new): `SelectorResolver` resolves `a.b.c` selectors — reference associations via `outerJoin`, embedded props via chained `get`, **collection associations via Jimmer implicit EXISTS subqueries, never joins** (this eliminates the JPA version's `distinct(true)` workaround; the EXISTS wrapper is applied by the visitor after `process()`, processors never see it).
- **Processors** (`operations/`): `fun interface Processor`, one per operator (`==`, `!=`, `>`, `>=`, `<`, `<=`, `=in=`, `=out=`, `=isNull=`, `=eqci=`, `=isEmpty=`, Postgres-only `=jsonbeq=`/`=jsoneq=`). Wildcards `*` translate to SQL `LIKE %`. Custom operators register via `RsqlOperationsRegistry.registerOperation`. Registry tests must restore global state via the internal `RsqlOperationsRegistry.restore`.

Public API: top-level extension functions in `Api.kt` — `RsqlNode.toPredicate(table)` (the primitive) and `KSqlClient.createRsqlQuery(...)` (sugar). All exceptions extend `JimmerRsqlSupportException : RuntimeException`.

## Hard constraints

- No Spring dependencies in the library — framework-agnostic (must work in Spring Boot 4 and Ktor). `jimmer-sql-kotlin` is `compileOnly`; consumers bring their own Jimmer.
- Kotlin `explicitApi()` mode; binary-compatibility-validator with committed `.api` dump.
- Pure functional core: stateless visitor/resolver/processors, `val` only, expression bodies, sealed types over nullable flags, no `!!`, no mocks in tests. The operations registry (an `AtomicReference` to an immutable `State` holding the processors and the `RsqlParser` built from their keys, written at startup only) is the sole mutable state. Intentional exception to "val only": `RsqlParser`'s private `Cursor` uses a mutable position and imperative loops for speed; it never escapes a single `parse` call, so the parser stays immutable and thread-safe.
- Section 6 of the plan doc lists the full Kotlin/FP conventions — follow them for all new code.
- Plain hyphens in docs and comments, no em dashes.
