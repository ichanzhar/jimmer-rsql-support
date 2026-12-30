# jimmer-rsql-support

RSQL support for [Jimmer ORM](https://github.com/babyfish-ct/jimmer). Translates RSQL
query strings (parsed by a built-in, dependency-free RSQL parser) into
Jimmer `KNonNullExpression<Boolean>` predicates, with association-path support and
collection filtering via implicit EXISTS subqueries - no joins, no `DISTINCT`, no row
fanout. Ported from
[rsql-hibernate-jpa](https://github.com/ichanzhar/rsql-hibernate-jpa).

```
GET /books?query=author.name==*Tolkien*;reviews.rating>=4;publicationYear=in=(1937,1965)
```

## Installation

```kotlin
dependencies {
    implementation("com.github.ichanzhar:jimmer-rsql-support:0.2.0")
}
```

```xml
<dependency>
    <groupId>com.github.ichanzhar</groupId>
    <artifactId>jimmer-rsql-support</artifactId>
    <version>0.2.0</version>
</dependency>
```

The library declares `jimmer-sql-kotlin` as `compileOnly`: your application brings its
own Jimmer (directly or via a starter). Tested against Jimmer 0.9.96.

## Quick start

The primitive is `RsqlNode.toPredicate(table)` - usable inside any Jimmer query block:

```kotlin
val node = RsqlParserFactory.instance(ParserContext.POSTGRESQL).parse(query)
val books = sqlClient
    .createQuery(Book::class) {
        node.toPredicate(table)?.let { where(it) }
        select(table)
    }
    .execute()
```

`KSqlClient.createRsqlQuery` is the one-line sugar (parse + where + select):

```kotlin
val books = sqlClient.createRsqlQuery(Book::class, query, ParserContext.POSTGRESQL).execute()
```

Omit the `ParserContext.POSTGRESQL` argument if you do not need the JSON operators.

## Parser

`RsqlParser` is a single-pass recursive descent parser with no runtime dependencies;
it is immutable and thread-safe. `RsqlParserFactory.instance()` returns a parser
cached by the registry and rebuilt only when the registered operator set changes.

- `;` or ` and ` is AND, `,` or ` or ` is OR; AND binds tighter than OR, parentheses
  override: `(a==1,b==2);c==3`.
- Arguments are unquoted, or single/double quoted with `\` escapes:
  `title=='Hitchhiker\'s Guide'`. Multi-value operators take `(a,b,c)`.
- Blanks around tokens are ignored.
- Parentheses nested deeper than 64 levels are rejected, so hostile input cannot
  overflow the stack.
- The result is a sealed `RsqlNode` tree (`And`, `Or`, `Comparison`), so a `when`
  over it is exhaustive.

## Operator reference

| Operator | Example | Meaning |
|---|---|---|
| `==` | `title==Dune`, `title==*SQL*` | Equality; `*` wildcards translate to SQL `LIKE` (string properties only) |
| `!=` | `title!=Dune`, `title!=*SQL*` | Inequality; wildcards as above, negated |
| `>` / `=gt=` | `year>2000` | Greater than |
| `>=` / `=ge=` | `year>=2000` | Greater than or equal |
| `<` / `=lt=` | `year<2000` | Less than |
| `<=` / `=le=` | `year<=2000` | Less than or equal |
| `=in=` | `year=in=(2000,2001)` | Membership |
| `=out=` | `year=out=(2000,2001)` | Exclusion |
| `=isNull=` | `rating=isNull=true` | Null check (`true`/`false`); on a reference property it checks the foreign key without a join |
| `=eqci=` | `lastName=eqci=smith` | Case insensitive equality (ILIKE) |
| `=isEmpty=` | `reviews=isEmpty=true` | Collection emptiness (`true`/`false`, strict); collection properties only |
| `=jsonbeq=` | `attributes=jsonbeq=color\|red` | PostgreSQL jsonb path equality (see below) |
| `=jsoneq=` | `attributes=jsoneq=color\|red` | PostgreSQL json path equality (see below) |

### JSON operator argument grammar

The single argument is `path|value`: the FIRST `|` separates the path from the value
(values may contain further `|` characters, path keys cannot). The path splits on `.`
into jsonb/json object keys - `metadata=jsonbeq=publisher.name|Chilton` compares
`metadata -> 'publisher' ->> 'name'` to `Chilton`. JSON keys that themselves contain a
dot are not addressable. Keys and value are sent as bound parameters
(`jsonb_extract_path_text` / `json_extract_path_text`), so no user input reaches the
SQL text. The column may be
`jsonb`/`json` or a `text` column holding valid JSON.

## Selectors

Selectors are dotted property paths resolved against Jimmer metadata:

- **Scalar** properties compare directly: `title==Dune`.
- **Reference associations** (many-to-one, one-to-one) resolve via LEFT JOIN:
  `author.name==*Tolkien*`. A terminal reference compares the foreign key without a
  join: `author==5`, `author=isNull=true`.
- **Embedded** properties chain at any depth: `dimensions.weightGrams=gt=400`.
- **Collection associations** (one-to-many, many-to-many) become implicit EXISTS
  subqueries at any nesting depth: `reviews.rating==5`,
  `reviews.labels.label==urgent`. No joins, no `DISTINCT`, no duplicate rows.
- `=isEmpty=true/false` applies to a bare collection property: `reviews=isEmpty=true`.
- Scalar list properties (Jimmer `@Serialized` lists) are not queryable.

**Negation across collections follows EXISTS semantics:** `reviews.rating!=5` matches
entities having AT LEAST ONE review whose rating differs from 5 - not entities having
no review with rating 5. This matches the JPA library's join behavior.

Unknown properties and unsupported selectors throw with the full selector in the
message: `Unknown property 'nosuch' in selector 'tags.nosuch' on entity 'BookTag'`.

## PostgreSQL context and custom operators

`RsqlParserFactory.instance(ParserContext.POSTGRESQL)` registers the two JSON
operators before building the parser. Registration is process-wide and one-way: once
registered, parsers built afterwards (including without the context argument) also
accept the JSON operators.

Custom operators register with an `RsqlOperator`: a primary symbol (`=letters=`, `!=`,
`<`, `<=`, `>` or `>=`), optional alternative spellings, and `multiValue` for
operators that accept a list:

```kotlin
RsqlOperationsRegistry.registerOperation(RsqlOperator("=myop=", "=mo=", multiValue = true)) { params ->
    Processor { /* build a KNonNullExpression<Boolean> from params */ }
}
```

Operators are equal by primary symbol, so registering an equal operator replaces the
previous one together with its alternatives. Registering an operator whose symbol is
already used by a different operator throws `IllegalArgumentException`.

`Params` carries the resolved property expression, the `ImmutableProp`, the converted
arguments, and the table (`KProps<*>`) for subquery-building operators. Registered
overrides of the built-in JSON operators are never clobbered by later
`ParserContext.POSTGRESQL` parser construction.

## Error handling

All library exceptions extend `JimmerRsqlSupportException` (`RuntimeException`):
`UnknownPropertyException`, `UnsupportedSelectorException`,
`InvalidDateFormatException`, `InvalidEnumValueException`, `RsqlParseException` for
invalid RSQL syntax, and guard violations (malformed JSON arguments, non-boolean
`=isEmpty=`, wildcards on non-string properties). Map it to HTTP 400 with one
handler; both examples show the pattern (Spring `@RestControllerAdvice`, Ktor
`StatusPages`).

`RsqlParseException.position` is the zero-based index where parsing stopped, and the
message ends with it: `Expected ')' at position 5`.

Argument coercion converts to the property's type (numbers, booleans, UUID, dates,
enums); on conversion failure the raw string is passed through, except legacy
`Date`/`Timestamp` properties and enums, which throw (`java.time` types fall back to
the raw string).

## Version matrix

| jimmer-rsql-support | Jimmer (tested) | Kotlin | JDK |
|---|---|---|---|
| 0.2.0 | 0.9.96 | 2.3+ | 21 |
| 0.1.0 | 0.9.96 | 2.x | 21 |

## Migrating from 0.1.0

0.2.0 drops the rsql-parser dependency. Replace its types:

| rsql-parser (0.1.0) | jimmer-rsql-support (0.2.0) |
|---|---|
| `cz.jirutka.rsql.parser.RSQLParser` | `com.github.ichanzhar.rsql.jimmer.parser.RsqlParser` |
| `cz.jirutka.rsql.parser.RSQLParserException` | `com.github.ichanzhar.rsql.jimmer.exception.RsqlParseException` (a `JimmerRsqlSupportException`) |
| `cz.jirutka.rsql.parser.ast.Node` | `com.github.ichanzhar.rsql.jimmer.parser.RsqlNode` |
| `AndNode` / `OrNode` / `ComparisonNode` | `RsqlNode.And` / `RsqlNode.Or` / `RsqlNode.Comparison` |
| `ComparisonOperator` | `com.github.ichanzhar.rsql.jimmer.parser.RsqlOperator` |
| `RSQLOperators.EQUAL` etc. | `RsqlOperation.EQUAL.operator` etc. |
| `RSQLVisitor` / `node.accept(visitor, table)` | `when` over `RsqlNode` / `JimmerRsqlVisitor<E>().visit(node, table)` |

## Examples

Two fully independent example builds (own Gradle wrappers, NOT part of the root
build), each with the same 38-test Testcontainers integration suite - Docker required:

```
cd examples/spring-boot4-postgres-example && ./gradlew test
cd examples/ktor-postgres-example && ./gradlew test
```

- **spring-boot4-postgres-example** - Spring Boot 4. Note:
  `jimmer-spring-boot-starter` 0.9.96 is incompatible with Spring Boot 4.1.0, so the
  example wires a manual `KSqlClient` bean over `jimmer-sql-kotlin` +
  `spring-boot-starter-jdbc`.
- **ktor-postgres-example** - Ktor 3 with zero Spring on the classpath: HikariCP,
  manual `KSqlClient`, blocking Jimmer calls isolated in `withContext(Dispatchers.IO)`.

Both consume the library source via `includeBuild("../..")` with dependency
substitution; replace that with the published coordinate in your own project. The
example wiring uses Jimmer's `simpleConnectionManager` (no Spring/transaction
integration - demo wiring, not a transactional-production template), and the Ktor
example's schema init naively splits `schema.sql` on `;` (fine for its plain DDL).

## License

MIT
