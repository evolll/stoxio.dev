# Code Style Conventions

1. **English only** inside code files (comments, KDoc, log messages, identifiers, internal string literals). Exception: genuine multilingual/user-facing content (e.g. Chinese disclaimer copy in the UI, i18n values).
2. **ASCII only**: no non-ASCII punctuation, no emoji. Minimize dashes (prefer `:`, `()`, or rewording; never em/en dashes).
3. `build.gradle.kts` may carry a short `description` = module name only (e.g. `"stoxio-config-service"`). Brief, not a sentence.
4. **Comments (all languages: Java/Kotlin/JS/TS/Vue)**: implementation-body comments explain *why* only, never *what* (no restating code). Class / public-API doc (KDoc/JSDoc/TSDoc) may describe *what it is/does* and document params. KDoc must be multi-line block form (opening `/**`, body lines start with ` *`, closing ` */`), never a single-line `/** ... */`. The same discipline applies to `//` comments in TypeScript and Vue `<script>` sections.
4b. **Braces required (all languages)**: `if`/`for`/`while` bodies must always use `{}` on separate lines, even for a single statement. Never write `if (x) return y` on one line.
4c. **Avoid regular expressions by default**: prefer explicit parsers, DOM/JSON APIs, typed date parsing, string scanning, or small readable state machines. Regex is allowed only when it is clearly simpler than the alternatives, locally documented, and bounded to avoid performance traps.
5. **Java-style Kotlin (mixed Java/Kotlin project)**: one top-level class per Kotlin file; NO multiple top-level classes in a single Kotlin file; NO file-level (top-level) functions or properties; methods live inside a class/object. Local or nested classes are acceptable when they are implementation details scoped like they would be in Java. Companion factory functions go in a companion object.
6. **Language mix**: Java + Kotlin both allowed but used with restraint ("don't write too much Kotlin"); Kotlin written Java-style. Already-written common/config Kotlin files are KEPT (not rewritten to Java).
7. **JSpecify nullability**: annotate Java with JSpecify (`@Nullable` / `@NonNull`, ideally `@NullMarked` at package level) so Kotlin/Java interop preserves nullability across the boundary.
7b. **No fully-qualified type references in code bodies**: always `import` a type and use its simple name; never write `a.b.c.Type` inline.
7c. **No BaseEntity superclass**: each JPA entity declares its own `@Id`, `created_at`, `updated_at`, and `@PrePersist`/`@PreUpdate` directly. No shared concrete/abstract entity base. (`DataEntity`/`TimeAttributed` interfaces in common are fine.) Standard audit pattern: `@Column(name = "created_at"/"updated_at") override var createdAt/updatedAt: Instant = Instant.EPOCH` + `@PrePersist fun onCreate()` (sets both to `Instant.now()`) + `@PreUpdate fun onUpdate()` (sets `updatedAt`). Reference: `SystemConfigEntity`.
7d. **Time-point columns use `xxx_at`**: any instant/timestamp column ends in `_at` (`created_at`, `updated_at`, `registered_at`, `expires_at`, `published_at`, `added_at`). Kotlin property is the camelCase form (`registeredAt`). DB type is plain `timestamp` (Instant) or `bigint` (epoch millis, e.g. token `expires_at`). EXCEPTION: `LocalDate` business dates (a calendar day, not a moment) keep `_date` (`trade_date`, `tx_date`, `report_date`, `data_date`, `buy_date`); never rename these to `_at`.
7e. **Entity ID strategy**: every JPA entity must adopt one of two ID patterns. Externally-facing entities (those whose ID is returned in API responses) use **dual identity**: auto-increment `Long id` (internal PK, for B-tree storage/sharding) + `resourceId` (ULID string, unique, externally referenced). Internal-only entities use **single auto-increment `Long id`**. String ULID as the sole primary key is forbidden. `UserEntity` is exempt (keeps its existing auto-increment Long PK as-is).

   When an entity references another entity that has a `resourceId` (ULID), the reference MUST use the `resourceId`, not the auto-increment PK. This ensures cross-entity references remain stable under sharding or migration. For example, `ChatMessageEntity.conversationId` references `ConversationEntity.resourceId`, not its auto-increment `id`.
8. **Kotlin sources live under `src/main/java`** (not `src/main/kotlin`). Convention plugin adds `kotlin.srcDir("src/main/java")`.
9. **API base path**: `/api/v1` via `@Api` annotation (`@RestController` + `@RequestMapping("/api/v1")`). Admin: `/api/v1/admin` via `@AdminApi`.
10. **Web layer**: `*Controller` classes (not `*Resource`), `*Request`/`*View` in `model/` subpackage. `@AdminApi` carries `@RolesAllowed("ADMIN")`.
11. **First registered account becomes ADMIN**.

## Naming Conventions

12. **Avoid `Service`/`Manager` suffixes**: prefer role-revealing names (e.g. `CurrencyConverter`, `HoldingProvider`, `CollectorRegistry`). Only fall back to `Service`/`Manager` when nothing more specific fits.
13. **Spring bean interfaces**: interface + `*Impl` pattern. The role name applies to the interface.
14. **Instrument ID**: canonical format is `TYPE.REGION.code` (e.g. `STOCK.CN.600519`). `Instrument.id` is the computed
    canonical string, `Instrument.code` is the bare market code. Never use `symbol` for the canonical id or `market` as
    an alias for `type`.
15. **Agent tool parameters**: use `@P` annotation with descriptive name and description. Single `instrumentId` parameter (canonical id) instead of separate `symbol` + `market`.

## Clean Code & Object-Oriented Design

15a. **Design before code**: before implementing or refactoring production code, identify the core business concepts, the responsibilities that own them, and the dependency direction. Do not start by adding helper methods to the nearest existing class.
15b. **Small cohesive classes**: each class should have one clear responsibility and one primary reason to change. Avoid god classes, god services, and broad `Manager`/`Helper` objects that collect unrelated behavior.
15c. **Small single-purpose methods**: methods should do one thing at one abstraction level. Prefer guard clauses and small private methods over deeply nested `if`/`for` blocks. Avoid methods that mix persistence, business rules, conversion policy, DTO construction, and logging.
15d. **SOLID by default**:
   - Single Responsibility: a class owns one role.
   - Open/Closed: add new strategy objects or implementations instead of growing large conditional blocks.
   - Liskov Substitution: implementations must preserve interface semantics and must not silently weaken contracts.
   - Interface Segregation: expose small role-specific interfaces; avoid fat application interfaces.
   - Dependency Inversion: high-level business code depends on role interfaces, not concrete infrastructure implementations.
15e. **Encapsulate business rules**: domain rules belong in role-revealing objects (`PortfolioFxValuator`, `HoldingProvider`, `CollectorRegistry`), not scattered as ad-hoc conditionals across callers.
15f. **Low coupling, high cohesion**: depend on the narrowest abstraction needed. Do not let UI/controller/application code know storage details, cache policy, upstream collector behavior, or fallback internals unless that is its explicit responsibility.
15f-1. **Persistence isolation**: `Entity`, `Dao`, and `Repository` classes belong to their owning feature's `persistence` package and should be used only inside that feature. Cross-feature services must depend on role interfaces or domain/read models, not another feature's repositories or entities. External modules such as `server` must not inject portfolio repositories directly.
15f-2. **Minimum viable persistence schema**: add the fewest tables and columns that preserve a clean domain model and the required access patterns.
   A new table must have an independently owned lifecycle, cardinality, consistency/retention boundary, or query/index need. Except for a cohesive owner payload, a new scalar column must participate in querying, filtering, sorting, joins, constraints, or independent/high-frequency updates. Optional details that are always loaded with their owner and are not independently queried should be stored in the smallest number of versioned, typed JSON payloads instead of being flattened into columns or normalized into child tables.
   Default to one payload per owner; split it only when parts have independent update, concurrency, or retention boundaries. JSON payloads must use explicit typed models and schema/version discriminators, never free-form `Map` values or EAV semantics. Fields required for identity, integrity, indexing, or common predicates remain relational columns.
   Do not reuse unrelated tables through sentinel or magic rows merely to avoid a justified table. Before changing the schema, document the access patterns and explain why each new table and column is necessary.
15f-3. **Persistence API boundary**: domain `Dao` interfaces remain empty marker interfaces; custom persistence methods belong in the feature `Repository` implementation. Use `Specification` with generated metamodel types and inherited Spring Data repository operations for queries and batch work. Do not use native `@Query`, `JdbcTemplate`, or direct `EntityManager` access for ordinary reads, inserts, updates, or deletes. Batch mutations should load bounded pages and use `saveAll` or `deleteAllInBatch`. Direct `EntityManager` use is an exception allowed only inside a persistence `Repository` for a narrowly scoped row lock that cannot be expressed through the repository API, using standard JPA lock modes and no native SQL. Do not use `EntityManager` Criteria bulk update/delete as a default batch implementation.
15g. **Composition over inheritance**: prefer constructor-injected collaborators over inheritance for reuse and policy variation. Do not inherit from concrete implementations to reuse behavior.
15h. **Explicit state over magic values**: represent business states with enums/value objects/result objects, not `null`, zero, empty string, or `BigDecimal.ONE` fallback when those values can be mistaken for real data.
15i. **Avoid unnecessary abstraction**: do not add hierarchy, sealed result families, or strategy layers unless they reduce coupling or clarify a real variation point. Simpler explicit objects are preferred when they preserve the same semantics.
15j. **Tell, do not ask**: callers should request a business operation from the responsible object instead of pulling low-level data and reimplementing that object's rules.
15k. **Law of Demeter**: avoid chained access through multiple collaborators. Use role methods that express intent instead of navigating internal object graphs.
15l. **No hidden fallback semantics**: fallback behavior must be visible in type names, method names, status fields, or documentation. Never silently convert cross-currency values 1:1 or relabel native amounts as display currency.
15m. **Readable over clever**: prefer straightforward code and role-revealing names over compact, generic, or highly abstract constructs. If a reader needs to reverse-engineer intent, the design is not clean enough.

## Money & Precision

16. **Money type**: all price/amount fields use `Money(amount: BigDecimal, currency: String)`. `changePercent` stays `Double`, `volume` stays `Long`.
17. **Internal layer** stores and returns native-currency Money. REST interface layer converts to user's preferred display currency.
18. **ExchangeRateProvider.convert(from: Money, toCurrency, time?)**: returns Money (falls back to original on rate unavailable, never null). `sum(values, toCurrency)` for multi-currency aggregation.
19. **Agent tool DTOs**: use `Money.toCompactString()` (e.g. "CNY1800.00") for LLM-facing output.
20. **DB columns**: `numeric(20,6)` for price fields, separate `currency CIVARCHAR(8)` column. Liquibase schemas must not use raw `varchar(...)`; use `CIVARCHAR(...)` or `CSVARCHAR(...)` so case sensitivity is explicit.

## API Design

21. **RESTful HTTP APIs are mandatory**: controller endpoints must be resource-oriented REST APIs,
    not RPC/action-style paths. Use nouns and resource hierarchy in paths, HTTP methods for state
    transitions, query parameters for filtering/searching, and semantic path variables
    (`{instrumentId}`, `{tradeId}`, `{taskId}`, `{conversationId}`) instead of generic `{id}`.
21a. **No compatibility aliases by default**: when an API is redesigned, remove obsolete paths unless
     the task explicitly requires backward compatibility.
21b. **Action-like operations model state or sub-resources**: prefer `PUT /notifications/read`,
     `PUT /announcements/{announcementId}/read`, or
     `POST /user/portfolio/instruments/{instrumentId}/trades` over verb suffixes such as
     `/read-all` or `/trade`.
22. **Nested over flat**: when a response carries multiple perspectives of the same metric (e.g. today vs total P/L), nest them under named keys (`today: {profitLoss, percent}, total: {profitLoss, percent}`), not flat-prefixed fields.
23. **instrumentId in path**: all portfolio/watchlist operations use canonical instrument id in the URL path. Internal lot/holding ids are never exposed to frontend or agent.
23a. **Unified trade resource**: `POST /user/portfolio/instruments/{instrumentId}/trades` with
     signed `amount` (positive=buy, negative=sell). No separate buy/sell endpoints.

## Frontend

24. **Font sizes**: `text-xs` only for labels/badges/captions. `text-sm` for secondary content. `text-base` for primary content/body. Never use `text-xs`/`text-sm` for main content text.
25. **No Card overuse**: prefer clean border divs (`rounded-lg border border-border/60`) over Card/CardHeader/CardContent wrappers for simple list items.
26. **Navbar**: lives in App.vue (not per-page). Pages never include their own `<AppNavbar />`.
27. **Instrument display**: show `code` + type `Badge` separately, not the combined canonical id.
28. **formatMoney**: accepts both `number` and `Money` object (`{ amount, currency }`).

## Chat / Agent

29. **Chat storage**: Anthropic content-blocks style. One user row + one assistant row per turn. Assistant content = ordered list of `ContentBlock(type, text?, toolName?, toolArgs?, toolResult?)`.
30. **SSE format**: JSON objects discriminated by `type` field via `ChatStreamEvent` sealed interface. No raw text SSE.
31. **Token statistics**: stored in `metadata` column (separate from content) as `ChatMessageMetadata(model?, inputTokens?, outputTokens?, totalTokens?)`.
32. **JPA Converters**: use `@Component` + inject Spring's global `ObjectMapper` (not self-created instances).
33. **jackson-module-kotlin**: required for Kotlin data class serialization. Register via `findAndAddModules()` in `JacksonConfiguration`.
