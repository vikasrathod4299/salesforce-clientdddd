# Module contracts (source of truth for cross-module APIs)

This file pins the public APIs that modules depend on. It exists so the modules can be built in parallel. A module may add *more* public API. Changing anything listed here requires updating this file and calling out the change.

Base package: `com.powertakeoff.salesforce`. Java 21. Spring Boot 3.5.x (Spring Framework 6.2, Jackson 2).

General rules:
- Value types are immutable, with records where natural.
- Constructors and factories validate their inputs with `Objects.requireNonNull` and clear messages.
- `core` has no runtime dependencies at all (JDK only).
- Jackson usage in `client` is confined to the package `com.powertakeoff.salesforce.client.json`, so a later move to Jackson 3 / Boot 4 stays contained.

---

## 1. core

### 1.1 Annotations — `com.powertakeoff.salesforce.soql.annotation`

All are `@Retention(RUNTIME)` and `@Documented`.

| Annotation | Target(s) | Element |
|---|---|---|
| `@SObject` | `TYPE` | `String value()` — sObject API name, e.g. `"Account"`, `"Projects__c"` |
| `@SField` | `RECORD_COMPONENT, FIELD, METHOD, PARAMETER` | `String value()` — field API name, e.g. `"Name"`, `"Region__c"` |
| `@SParent` | same as `@SField` | `String value()` — parent relationship name, e.g. `"Owner"`, `"Account__r"` |
| `@SChildren` | same as `@SField` | `String value()` — child relationship name, e.g. `"Opportunities"` |
| `@SValue` | `FIELD` (enum constants) | `String value()` — picklist API value |

- `@SField` is **required** on every mapped scalar; there is no name inference.
- A DTO component or field with none of these annotations is ignored by the processor and by JSON mapping.

### 1.2 Metamodel runtime — `com.powertakeoff.salesforce.soql.meta`

**`Path`** (final, immutable) is a relationship path from the query root.
- `static Path root(String sobjectName)`
- `Path parent(String relationshipName)` returns a new path one level deeper.
- `int depth()`: 0 for the root.
- `boolean isRoot()`
- `String rootSObject()`
- `String qualify(String fieldApiName)`: `"Name"` at the root, `"Owner.Name"` at depth 1, `"Account.Owner.Name"` at depth 2.
- Construction never fails on depth. The renderer enforces SOQL's maximum of **5** parent levels when rendering.

**`SObjectPath<R, T>`** (abstract) is the base class of every generated metamodel.
- `R` is the query root DTO type. `T` is the DTO type this path points at.
- `protected SObjectPath(Path path, String sobjectName, Class<T> dtoType)`
- `public Path path()`
- `public String sobjectName()`
- `public Class<T> dtoType()`
- `public abstract List<Field<R, ?>> fields()`: every scalar `@SField` of this object, at this path, in declaration order. Generated code implements it, and `selectAll()` uses it.

**`Selectable<R>`** (sealed or plain interface)
- `String toSoql()`: the SELECT-list fragment.

**`Field<R, V>`** (abstract, implements `Selectable<R>`)
- `Path path()`, `String apiName()` (unqualified), `String qualifiedName()` (= `path.qualify(apiName)`), `toSoql()` returns `qualifiedName()`.
- `Condition<R> isNull()`, `Condition<R> isNotNull()`
- `Order<R> asc()`, `Order<R> desc()`

Concrete field types, with the constructor signatures that generated code calls:

| Class | Constructor | Operations (all return `Condition<R>`) |
|---|---|---|
| `IdField<R>` | `(Path, String apiName)` | `eq(String)`, `ne(String)`, `in(Collection<String>)`, `in(String...)`, `notIn(...)` |
| `StringField<R>` | `(Path, String apiName)` | `eq`, `ne`, `in`, `notIn`, `startsWith(String)`, `endsWith(String)`, `contains(String)` (all three escape `%`/`_` in the argument), `like(String rawPattern)` (caller's `%`/`_` kept as wildcards; quotes and backslashes still escaped), `gt/ge/lt/le(String)` |
| `BooleanField<R>` | `(Path, String apiName)` | `eq(boolean)`, `isTrue()`, `isFalse()` |
| `NumberField<R, N extends Number & Comparable<N>>` | `(Path, String apiName, Class<N> javaType)` | `eq, ne, gt, ge, lt, le(N)`, `between(N lo, N hi)` (renders `(X >= lo AND X <= hi)`), `in`, `notIn` |
| `DateField<R>` | `(Path, String apiName)` | `eq, ne, gt, ge, lt, le` overloaded for `LocalDate` and `DateLiteral`, `between(LocalDate, LocalDate)` |
| `DateTimeField<R>` | `(Path, String apiName)` | `eq, ne, gt, ge, lt, le` overloaded for `OffsetDateTime`, `Instant` and `DateLiteral`, `between(...)`. Fractional seconds: rounded down for `gt`/`le`/`between` upper bound, up for `ge`/`lt`/`between` lower bound; `eq`/`ne` reject them (`IllegalArgumentException`), since Salesforce stores whole seconds |
| `PicklistField<R, E extends Enum<E>>` | `(Path, String apiName, Class<E> enumType)` | `eq, ne(E)`, `in, notIn(E...)` / `(Collection<E>)` |
| `MultiPicklistField<R, E extends Enum<E>>` | `(Path, String apiName, Class<E> enumType)` | `includes(E...)` (any of), `excludes(E...)`, `includesAll(E...)` (one `'a;b'` term) |

- A Java `String` DTO field mapped to a Salesforce picklist uses `StringField`.
- Passing `null` to any comparison operator throws `NullPointerException` with the message `use isNull()/isNotNull() for null checks`.
- Enum constants render as their `@SValue` value if present, otherwise `name()`. Resolve this reflectively and cache it per enum class.

**`ChildRelation<R, C>`**
- Constructor: `ChildRelation(Path parentPath, String relationshipName, Class<C> childDtoType)`. `C` is the child DTO type.
- `Subquery<R, C> select(Field<C, ?>... fields)`. The fields come from the child's root metamodel, e.g. `Opportunity_.opportunity.name`.
- `Subquery<R, C> selectAll(SObjectPath<C, C> childRoot)`
- Subqueries are only legal from the query root. When `parentPath` is not the root, `select` throws `IllegalStateException`.

**`Subquery<R, C>`** (immutable, implements `Selectable<R>`)
- `where(Condition<C>)`, `orderBy(Order<C>...)`, `limit(int)`
- `toSoql()` renders `(SELECT ... FROM <relationshipName> [WHERE ...] [ORDER BY ...] [LIMIT n])`.

**`Condition<R>`** (immutable)
- `Condition<R> and(Condition<R>)`, `Condition<R> or(Condition<R>)`
- static `Condition<R> not(Condition<R>)`, static `allOf(Condition<R>...)`, static `anyOf(Condition<R>...)`
- `String toSoql()`. Parenthesization must be correct: a nested group whose operator differs from its parent's is wrapped in parens, and `NOT` wraps its operand.

**`Order<R>`**
- `nullsFirst()`, `nullsLast()`, `toSoql()`

**`DateLiteral`** (final, immutable)
- Constants and factories: `today()`, `yesterday()`, `tomorrow()`, `lastWeek()`, `thisWeek()`, `nextWeek()`, `lastMonth()`, `thisMonth()`, `nextMonth()`, `lastQuarter()`, `thisQuarter()`, `nextQuarter()`, `lastYear()`, `thisYear()`, `nextYear()`, `thisFiscalQuarter()`, `lastFiscalQuarter()`, `thisFiscalYear()`, `lastFiscalYear()`
- `lastNDays(int)`, `nextNDays(int)`, `lastNWeeks(int)`, `nextNWeeks(int)`, `lastNMonths(int)`, `nextNMonths(int)`, `lastNQuarters(int)`, `nextNQuarters(int)`, `lastNYears(int)`, `nextNYears(int)`, `nDaysAgo(int)`. All require `n >= 0`.
- `toSoql()`

### 1.3 Query — `com.powertakeoff.salesforce.soql`

**`Soql`** (static entry point)
- `static <T> SoqlQuery<T> from(SObjectPath<T, T> root)`

**`SoqlQuery<T>`** (immutable; every method returns a new instance; thread-safe)
- `select(Selectable<T>... items)` (appends; duplicates are removed while preserving order), `selectAll()` (the root's `fields()` only, never relationships)
- `where(Condition<T>)` (replaces), `and(Condition<T>)` (AND with the existing where)
- `withSecurityEnforced()`, `withUserMode()` (mutually exclusive; the last call wins)
- `orderBy(Order<T>...)`, `limit(int)` (≥ 0), `offset(int)` (0..2000)
- `Class<T> resultType()`, `String sobjectName()`
- `String toSoql()`. Throws `IllegalStateException` if nothing is selected or a path is deeper than 5.
- `String toCountSoql()`: `SELECT COUNT() FROM X [WHERE] [WITH]` (same WHERE-before-WITH order as below), ignoring select, order, limit and offset.
- Clause order: `SELECT … FROM … [WHERE …] [WITH SECURITY_ENFORCED|USER_MODE] [ORDER BY …] [LIMIT n] [OFFSET n]`. Note that in SOQL, `WITH` comes **after** `WHERE`.

**Literal rendering** — `com.powertakeoff.salesforce.soql.internal.SoqlLiterals` (public but internal; `SoqlIdentifiers` in the same package validates sObject/field/relationship names against `[A-Za-z][A-Za-z0-9_]*`)
- Strings: single-quoted, with `\`→`\\`, `'`→`\'`, `"`→`\"`, newline→`\n`, CR→`\r`, tab→`\t`, `\b`, `\f`. The LIKE-safe variant also escapes `%`→`\%` and `_`→`\_`.
- Numbers: `BigDecimal` → `toPlainString()`. Other `Number` types go through `new BigDecimal(n.toString()).toPlainString()`. NaN and Infinity are rejected, and so are values whose plain form would need more than 1000 integer or fraction digits (`IllegalArgumentException`; guards against `1E2000000000`).
- Booleans: `true` / `false`.
- `LocalDate` → `yyyy-MM-dd`. Years outside 0001..9999 (e.g. `LocalDate.MAX`) are rejected with `IllegalArgumentException`; the same applies to datetimes.
- `OffsetDateTime` → `yyyy-MM-dd'T'HH:mm:ssXXX`: truncated to seconds, and `Z` for UTC. `dateTimeRoundedUp(...)` rounds a fractional second up instead; `hasFraction(OffsetDateTime)` tells them apart.
- `Instant` → the same format in UTC with `Z`.
- Ids are quoted strings.

### 1.4 Model registry — `com.powertakeoff.salesforce.soql.model`

```java
public enum FieldKind { ID, STRING, BOOLEAN, NUMBER, DATE, DATETIME, PICKLIST, MULTIPICKLIST }

public record FieldDescriptor(String javaName, String apiName, Class<?> javaType,
                              Class<?> elementType /* enum class for PICKLIST/MULTIPICKLIST, else null */,
                              FieldKind kind) {}

public record RelationshipDescriptor(String javaName, String relationshipName,
                                     Class<?> targetDtoType, String targetSObjectName) {}

public record SObjectDescriptor(String sobjectName, Class<?> dtoType,
                                List<FieldDescriptor> fields,
                                List<RelationshipDescriptor> parents,
                                List<RelationshipDescriptor> children) {}

/** SPI implemented by processor-generated code; discovered via ServiceLoader. */
public interface SalesforceModel { List<SObjectDescriptor> sobjects(); }

public final class SalesforceModelRegistry {
    public static SalesforceModelRegistry load();                    // ServiceLoader, thread context CL
    public static SalesforceModelRegistry load(ClassLoader cl);
    public static SalesforceModelRegistry of(Collection<SObjectDescriptor> descriptors);
    public List<SObjectDescriptor> sobjects();
    public Optional<SObjectDescriptor> find(Class<?> dtoType);
    public Optional<SObjectDescriptor> find(String sobjectName);
}
```

- A duplicate `dtoType` across providers is an error. The same `sobjectName` on different DTOs is allowed, because two DTOs may project the same object.
- Java type → `FieldKind` rules:

| Java type | `FieldKind` |
|---|---|
| `String` | `STRING`, or `ID` when the API name is `Id` or ends with `Id` and is not a custom field (`__c`) |
| `Boolean` / `boolean` | `BOOLEAN` |
| `Integer`, `Long`, `Double`, `BigDecimal` and primitives | `NUMBER` |
| `LocalDate` | `DATE` |
| `OffsetDateTime`, `Instant` | `DATETIME` |
| an enum | `PICKLIST` |
| `Set<enum>` / `List<enum>` | `MULTIPICKLIST` |

---

## 2. processor (generated code shape)

For each `@SObject` type `com.x.Account` (a record, or a class with fields), the processor generates `com.x.Account_` in the same package:

```java
@javax.annotation.processing.Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
public final class Account_<R> extends SObjectPath<R, Account> {
    public static final Account_<Account> account = new Account_<>(Path.root("Account"));

    public final IdField<R> id;
    public final StringField<R> name;
    public final NumberField<R, java.math.BigDecimal> annualRevenue;
    public final PicklistField<R, Industry> industry;

    public Account_(Path path) {
        super(path, "Account", Account.class);
        this.id = new IdField<>(path, "Id");
        ...
    }

    public User_<R> owner() { return new User_<>(path().parent("Owner")); }                       // @SParent
    public ChildRelation<R, Opportunity> opportunities() {                                      // @SChildren List<Opportunity>
        return new ChildRelation<>(path(), "Opportunities", Opportunity.class);
    }

    @Override public List<Field<R, ?>> fields() { return List.of(id, name, annualRevenue, industry); }
}
```

- The static root field name is the lowerCamel form of the DTO simple name. If it collides with a member name, append `Root`.
- Field member names use the Java component/field name. Primitive types are boxed (`int` → `Integer`).
- The processor also generates **one** `SalesforceModel` implementation per compilation, plus `META-INF/services/com.powertakeoff.salesforce.soql.model.SalesforceModel`.
  - The class is named `SalesforceModelIndex_<hash>` (8 hex digits of the SHA-256 of the sorted qualified DTO names), so indexes of different jars never share a class name even when their DTOs share a package (`ServiceLoader` would silently drop one). `-Asoql.registry.class=...` sets an explicit simple name. It goes in the longest common package of all `@SObject` types, which can be overridden with the `-Asoql.registry.package=...` option.
  - `SalesforceModelRegistry.load` logs a `System.Logger` WARNING when one provider class name is listed by service files at several URLs.
  - Its descriptors use the rules in §1.4.
  - The processor is registered for Gradle incremental processing as **aggregating**, through `META-INF/gradle/incremental.annotation.processors`.
- Compile-time **errors** are reported on the offending element:
  - Duplicate `@SField` API names within one DTO.
  - An unsupported Java type.
  - `@SChildren` not on `List<T>`.
  - An `@SParent` or `@SChildren` target that isn't an `@SObject`.
  - A picklist enum without an `UNKNOWN` constant.
  - `@SObject` on a non-top-level, non-static, or generic type.
  - Two annotations from `@SField`/`@SParent`/`@SChildren` on the same element.
- The generated code must compile cleanly under `-Xlint:all -Werror` in the consumer build (the model module uses `-Werror`).

### 2.1 processor — implementation notes (implemented; clarifications and additive rules)

- Mapped members: record components for records; for classes, the instance fields of the class and its superclasses (superclass fields first). Annotations on methods/parameters of classes are ignored by the processor.
- Supported scalar types are exactly the §1.4 table; the numeric primitives are `int`, `long`, `double` (`float`, `short`, `byte`, `char`, `Float`, `Short`, `BigInteger`, ... are errors). `FieldDescriptor.javaType` is the declared type (`int.class`, raw `Set.class`/`List.class` for multipicklists).
- Root field name: lowerCamel with leading acronyms lowered (`URLRecord` -> `urlRecord`); `Root` is appended while it collides with a member name **or is a Java keyword** (`Case` -> `caseRoot`). The type variable is `R` unless a referenced type is named `R`.
- The index lists DTOs sorted by qualified name, with one `describe<Simple>()` method each. It aggregates all rounds and is written in the first round after the last one that brings new `@SObject` types (never in the final round); members whose types are still unresolved (generated by another processor) are deferred to the next round.
- Additional compile-time errors: invalid sObject/field/relationship API names (`[A-Za-z][A-Za-z0-9_]*`), duplicate relationship names within one DTO (case-insensitive; `@SField` duplicates are case-insensitive too), mapping annotations on static fields, a relationship member named like an inherited no-arg method (`path`, `fields`, `toString`, ...), an `@SField` member named `com` or `java` (it would hide the package of a fully qualified name the metamodel uses in expressions; `Path` and `List` are always emitted fully qualified, so members may be named `Path`/`List`), `@SObject` on an interface/enum/annotation, a picklist enum mapping two constants to the same value, an enum/child DTO not accessible from the generated class, a DTO or enum not accessible from the index package, and an `@SParent` target from the classpath that has no `X_` metamodel.
- javac's `-Xlint:processing` reports the source-retention `@Generated` as an unclaimed annotation (claiming it would force Gradle full rebuilds), so consumer builds use `-Xlint:all,-processing -Werror` (as the root build does); the generated code itself is clean under plain `-Xlint:all -Werror`.

---

## 3. client

### 3.1 Auth — `com.powertakeoff.salesforce.client.auth`

```java
public record AccessToken(String value, URI instanceUrl, Instant issuedAt) {}   // toString() must NOT print value

public interface SalesforceAuthProvider { AccessToken fetchToken(); }          // throws SalesforceAuthenticationException

public final class ClientCredentialsAuthProvider implements SalesforceAuthProvider {
    public ClientCredentialsAuthProvider(RestClient restClient, URI tokenUrl, String clientId, String clientSecret, Clock clock);
}
public final class PasswordAuthProvider implements SalesforceAuthProvider {
    public PasswordAuthProvider(RestClient restClient, URI tokenUrl, String clientId, String clientSecret,
                                String username, String password, @Nullable String securityToken, Clock clock);
}

public final class SalesforceTokenManager {
    public SalesforceTokenManager(SalesforceAuthProvider provider, @Nullable Duration ttl, Duration refreshSkew, Clock clock);
    public AccessToken current();                  // lazy fetch; proactive refresh if ttl set and age >= ttl - skew;
                                                   // a failed proactive refresh returns the cached token while age < ttl
                                                   // (WARN, next attempt after 5s); past ttl it throws
    public AccessToken refresh(AccessToken stale); // single-flight; only re-fetches if `stale` is still current
}
```

- Both providers POST `application/x-www-form-urlencoded` to the token URL.
  - Client credentials sends `grant_type=client_credentials`.
  - Password sends `grant_type=password` and `password = password + (securityToken == null ? "" : securityToken)`.
- They parse `access_token`, `instance_url` and `issued_at` (epoch millis as a string). If `issued_at` is missing, they fall back to `clock.instant()`.
- OAuth error bodies (`{"error":"invalid_grant","error_description":"..."}`) become a `SalesforceAuthenticationException` carrying `error` and `error_description`. Secrets must never appear in exception messages or logs.
- Token-endpoint requests are never retried.
- Threads waiting on a single-flight fetch that fails each get their own `SalesforceAuthenticationException` (same status, codes and message) with the leader's exception as cause.

### 3.2 HTTP — `com.powertakeoff.salesforce.client.http`

```java
public record SalesforceResponse(int status, org.springframework.http.HttpHeaders headers, String body) {}

public final class SalesforceRestExecutor {
    public SalesforceRestExecutor(RestClient restClient, SalesforceTokenManager tokenManager, String apiVersion);
    public String apiVersion();                                   // e.g. "v62.0" (normalise "62.0" -> "v62.0")
    public String dataPath(String suffix);                        // "/services/data/v62.0" + suffix
    /** GET instanceUrl + path (path starts with "/services/..."; also accepts nextRecordsUrl as-is). */
    public SalesforceResponse get(String path, Map<String, String> queryParams, HttpHeaders extraHeaders);
}
```

- The **base URL is `AccessToken.instanceUrl()`**, re-read on every attempt because it can change after a refresh.
- Query-parameter values must be properly percent-encoded. A SOQL datetime like `2024-01-01T00:00:00+05:30` must send `+` as `%2B`. Use `UriComponentsBuilder` with the template-variable expansion + `encode()` approach, or equivalent. Never put raw SOQL into a URI string.
- Retry policy:
  - Bearer header attached.
  - On **401**: `tokenManager.refresh(tokenUsed)`, then replay **once**. A second 401 throws `SalesforceAuthenticationException`.
  - Nothing else is retried.
- `2xx` and `304` are returned as a `SalesforceResponse`. Any other status throws, after parsing the Salesforce error body `[{"errorCode":"...","message":"..."}]`, into the exceptions below.
- Exception messages never contain SOQL: the echoed query (everything up to the `ERROR at Row:..` line), any occurrence of a query-parameter value, and the content of every SOQL string literal are stripped from the server message; the raw server message is logged at DEBUG only.

### 3.3 Exceptions — `com.powertakeoff.salesforce.client.exception`

Exceptions are unchecked.

- `SalesforceException` (base): `int status()`, `String errorCode()`, `String message`
- ├ `SalesforceAuthenticationException`: 401 after replay, or token-endpoint failure. Also carries `oauthError`.
- ├ `RequestLimitExceededException`: `REQUEST_LIMIT_EXCEEDED`
- ├ `SoqlException`
- │ ├ `MalformedQueryException`: `MALFORMED_QUERY`
- │ ├ `InvalidFieldException`: `INVALID_FIELD`, `INVALID_TYPE`
- │ └ `InvalidQueryLocatorException`: `INVALID_QUERY_LOCATOR`
- └ `SalesforceApiException`: everything else

### 3.4 JSON — `com.powertakeoff.salesforce.client.json` (the only package allowed to import Jackson)

- `SalesforceErrorParser`: parses error bodies (used by the executor).
- `SalesforceObjectMappers.create()`: a **private** `ObjectMapper` that is never exposed as a bean:
  - JavaTimeModule.
  - `FAIL_ON_UNKNOWN_PROPERTIES=false`.
  - Salesforce datetime format (`2024-01-01T10:00:00.000+0000`) deserialized into `OffsetDateTime`/`Instant`.
  - The `SoqlAnnotationIntrospector`:
    - `@SField`/`@SParent`/`@SChildren` values become JSON property names.
    - Unannotated members are ignored.
    - `@SValue` maps picklist values, with an `UNKNOWN` default.
  - Child relationship wrappers (`{"totalSize":..,"done":..,"records":[...]}`) are unwrapped into `List<T>`, and `null` becomes an empty list. A paginated child result (`"done":false` or a `nextRecordsUrl`) is a mapping error rather than a silently truncated list. Self-referencing / mutually recursive `@SChildren` DTOs are supported.
  - Single-select picklist `@SField` enums use an exact-value lookup: a numeric string is never read as an ordinal; unmapped values become `UNKNOWN`.
  - The `attributes` node is ignored.
- `QueryResponseParser` / similar: whatever `SoqlTemplate` needs.

### 3.5 SOQL — `com.powertakeoff.salesforce.client.soql`

```java
public record QueryOptions(int batchSize /* 200..2000, 0 = server default */, int warnUrlLength /* default 16000 */) {}

public final class SoqlTemplate {
    public SoqlTemplate(SalesforceRestExecutor executor, QueryOptions options);
    public <T> List<T> query(SoqlQuery<T> q);          // follows all nextRecordsUrl pages
    public <T> List<T> queryAll(SoqlQuery<T> q);       // /queryAll (includes deleted/archived)
    public <T> Stream<T> stream(SoqlQuery<T> q);       // lazy pagination; must be closed or fully consumed
    public <T> Stream<T> streamAll(SoqlQuery<T> q);
    public <T> Optional<T> findFirst(SoqlQuery<T> q);  // applies LIMIT 1
    public <T> Optional<T> findOne(SoqlQuery<T> q);    // applies LIMIT 2; >1 row -> IncorrectResultSizeException (in client.exception, extends SalesforceException)
    public <T> long count(SoqlQuery<T> q);                // toCountSoql(); returns totalSize
    public <T> List<T> query(String soql, Class<T> type); // escape hatch
}
```

- `batchSize > 0` sends the header `Sforce-Query-Options: batchSize=N`.
- SOQL is logged at DEBUG only.
- A WARN is logged when the encoded request URL exceeds `warnUrlLength`.

### 3.6 Schema validation — `com.powertakeoff.salesforce.client.schema`

```java
public record SchemaIssue(Severity severity, String sobject, @Nullable String member, String message) { public enum Severity { ERROR, WARNING } }
public record ValidationReport(List<SchemaIssue> issues) { boolean hasErrors(); List<SchemaIssue> errors(); List<SchemaIssue> warnings(); String format(); }
public final class SchemaValidator {
    public SchemaValidator(SalesforceRestExecutor executor, SalesforceModelRegistry registry);
    public ValidationReport validate();
}
```

- It uses `GET dataPath("/sobjects/{name}/describe")` with an `If-Modified-Since` cache of the previous describe (a 304 reuses the cached copy).
- Checks are in PLAN.md §5.2, including the Java ↔ describe type-compatibility table.
- Describe calls are made once per distinct sObject.

---

### 3.7 client — additional public API (implemented; additive to 3.1–3.4)

- `SalesforceAuthenticationException`: `oauthError()` and `oauthErrorDescription()` (both `@Nullable`). Constructors `(int status, String errorCode, String message)` and `(status, errorCode, message, oauthError, oauthErrorDescription, Throwable cause)`.
- Every other exception class has constructors `(int status, @Nullable String errorCode, String message)` and `(..., @Nullable Throwable cause)`. `status()` is `0` when the failure was not an HTTP error response (I/O failure, client-side checks).
- `IncorrectResultSizeException(int expectedSize, int actualSize)`: `status()` 0, `errorCode()` `"INCORRECT_RESULT_SIZE"`, accessors `expectedSize()`, `actualSize()`.
- `SalesforceExceptions.fromResponse(int status, @Nullable String errorCode, String message)` (in `client.exception`): the errorCode → exception-type mapping used by the executor.
- `SalesforceRestExecutor`: convenience overloads `get(String path)` and `get(String path, Map<String,String> queryParams)`. All arguments are non-null; `path` must start with `/` and must not contain `?`, `#`, `{` or `}`. I/O failures throw `SalesforceApiException` with status 0.
- `SalesforceResponse`: headers are copied read-only, `body` is never null (empty when absent), plus `boolean isNotModified()`.
- `client.json` (no Jackson types in signatures):
  - `SalesforceErrorParser.parse(String) -> List<SalesforceError>`, `parseFirst(String) -> Optional<SalesforceError>`, `parseOAuthError(String) -> Optional<OAuthError>`. Lenient: never throws.
  - `record SalesforceError(@Nullable String errorCode, String message, List<String> fields)`, `record OAuthError(String error, @Nullable String description)`.
  - `OAuthTokenResponseParser.parse(String) -> OAuthTokenResponse(String accessToken, String instanceUrl, @Nullable Long issuedAtMillis)`, used by the auth providers so `client.auth` stays Jackson-free.

### 3.8 client — json/soql/schema additions (implemented; additive to 3.4–3.6)

- `client.json` (Jackson-free signatures except `SalesforceObjectMappers.create()` and the introspector):
  - `SalesforceJsonReader` (thread-safe facade over the private mapper): `read(String, Class<T>)`, `readQueryPage(String, Class<T>) -> QueryPage<T>`, `readTotalSize(String)`. Mapping failures throw `SalesforceApiException` (status 0) naming the JSON path, never the body.
  - `record QueryPage<T>(long totalSize, boolean done, @Nullable String nextRecordsUrl, List<T> records)`.
  - `SalesforceDateTimes.parseOffsetDateTime/parseInstant(String)` and `FORMATTER` (accepts `+0000`, `+00:00`, `Z`; offset required).
  - Mapping semantics: JSON `null` child relationship -> empty list; absent (not selected) -> `null`. Multipicklist `Set<E>`/`List<E>` from `"A;B"` (unmodifiable; unmapped -> `UNKNOWN`). POJOs: setter used when present, else the field.
- `client.soql`: `QueryOptions.defaults()`, constants `DEFAULT_WARN_URL_LENGTH`, `MIN_BATCH_SIZE`, `MAX_BATCH_SIZE`; `SoqlTemplate.QUERY_OPTIONS_HEADER`, `SoqlTemplate.options()`. `findFirst`/`findOne` replace any limit on the query. The URL-length WARN measures path + query string (host excluded) and never logs the SOQL.
- `client.schema`: `record SObjectDescribe(name, queryable, fields, childRelationships)` with nested `FieldDescribe`, `PicklistEntry`, `ChildRelationshipDescribe`; `SchemaIssue.location()`. `ValidationReport` methods are public. Picklist warnings consider active values only. A 404 describe becomes an ERROR issue; other failures propagate.

---

## 4. spring-boot-starter — `com.powertakeoff.salesforce.autoconfigure`

- `SalesforceProperties`: `@ConfigurationProperties("salesforce")`, `@Validated`. Keys:
  - `api-version` (default `v62.0`)
  - `auth.type` (`client-credentials` | `password`, required)
  - `auth.token-url`: required for client-credentials. For password it defaults to `https://login.salesforce.com/services/oauth2/token`.
  - `auth.client-id`, `auth.client-secret`, `auth.username`, `auth.password`, `auth.security-token`
  - `auth.token-ttl` (optional `Duration`), `auth.refresh-skew` (default `60s`)
  - `query.batch-size` (default 0), `query.warn-url-length` (default 16000)
  - `http.connect-timeout` (`10s`), `http.read-timeout` (`60s`)
  - `validation.mode` (`fail` | `warn` | `off`, default `warn`)
  - `validation.health.enabled` (default false)
  - Type-specific required keys are validated with clear messages naming the missing property.
- `SalesforceAutoConfiguration`, listed in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.
  - Beans (each `@ConditionalOnMissingBean`): `SalesforceAuthProvider`, `SalesforceTokenManager`, `SalesforceRestExecutor`, `SoqlTemplate`, `SalesforceModelRegistry`, `SchemaValidator`.
  - A startup validation runner (`fail` throws and aborts startup, `warn` logs the report, `off` skips it).
  - A `HealthIndicator` named `salesforceSchema`, only when actuator is on the classpath and `validation.health.enabled=true`.
- It uses Boot's `RestClient.Builder` (`builder.clone()`) with the configured timeouts.

## 5. model — `com.powertakeoff.salesforce.model`

- `Account` record with `@SObject("Account")`:
  - `@SField("Id") String id`
  - `@SField("Name") String name`
  - `@SField("Type") String type`
  - `@SField("Industry") String industry`
  - `@SField("LastModifiedDate") OffsetDateTime lastModifiedDate`
- More objects come once their API names are confirmed.

### 4.1 spring-boot-starter — implementation notes (implemented; additive to 4)

- `SalesforceProperties` is an immutable record with nested records `Auth`, `Query`, `Http`, `Validation`, `Health` and enums `AuthType`, `ValidationMode`. `Auth.effectiveTokenUrl()` applies the password-flow default; `Auth.toString()` masks secrets.
- Cross-field checks live in the class-level constraint `@ValidSalesforceProperties` (`SalesforcePropertiesValidator`), reported on the exact property (e.g. `salesforce.auth.token-url must be set when salesforce.auth.type=client-credentials`). Also checked: absolute http(s) token URL, `token-ttl > refresh-skew`, non-negative skew, positive timeouts, `batch-size` 0 or 200..2000.
- `auth.type` is not bound-required so that a user `SalesforceAuthProvider` bean works without it; when the starter must build the provider and it is missing, startup fails with `InvalidConfigurationPropertyValueException` for `salesforce.auth.type`.
- Extra key `salesforce.enabled` (default `true`) disables the whole auto-configuration.
- Startup validation is `SalesforceSchemaValidationRunner` (`SmartInitializingSingleton`, runs during context refresh); `fail` throws `SalesforceSchemaValidationException` (an `IllegalStateException` carrying the `ValidationReport`) on errors or when validation cannot run.
- Health indicator bean `salesforceSchemaHealthIndicator` (`SalesforceSchemaHealthIndicator`, exposed as `salesforceSchema`): `DOWN` on errors or failure, details `errors`/`warnings`.
- The RestClient uses `SalesforceClientRequestObservationConvention` (public, in the autoconfigure package), which drops the query string (SOQL) from the high-cardinality `http.url` key value; its name follows `management.observations.http.client.requests.name` (default `http.client.requests`).
- The RestClient (not a bean) is `RestClient.Builder` (Boot's, else `RestClient.builder()`) `.clone()` with a request factory from Boot's `ClientHttpRequestFactoryBuilder` bean (else `detect()`) and `ClientHttpRequestFactorySettings` bean (else defaults) plus the `salesforce.http.*` timeouts.
