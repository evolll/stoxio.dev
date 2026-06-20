# Code Style Conventions

1. **English only** inside code files (comments, KDoc, log messages, identifiers, internal string literals). Exception: genuine multilingual/user-facing content (e.g. Chinese disclaimer copy in the UI, i18n values).
2. **ASCII only**: no non-ASCII punctuation, no emoji. Minimize dashes (prefer `:`, `()`, or rewording; never em/en dashes).
3. `build.gradle.kts` may carry a short `description` = module name only (e.g. `"stoxio-config-service"`). Brief, not a sentence.
4. **Comments (all languages: Java/Kotlin/JS/TS/Vue)**: implementation-body comments explain *why* only, never *what* (no restating code). Class / public-API doc (KDoc/JSDoc/TSDoc) may describe *what it is/does* and document params. KDoc must be multi-line block form (opening `/**`, body lines start with ` *`, closing ` */`), never a single-line `/** ... */`. The same discipline applies to `//` comments in TypeScript and Vue `<script>` sections.
4b. **Braces required (all languages)**: `if`/`for`/`while` bodies must always use `{}` on separate lines, even for a single statement. Never write `if (x) return y` on one line.
5. **Java-style Kotlin (mixed Java/Kotlin project)**: one class per file; NO multiple classes in a single Kotlin file; NO file-level (top-level) functions or properties; methods live inside a class/object. Companion factory functions go in a companion object.
6. **Language mix**: Java + Kotlin both allowed but used with restraint ("don't write too much Kotlin"); Kotlin written Java-style. Already-written common/config Kotlin files are KEPT (not rewritten to Java).
7. **JSpecify nullability**: annotate Java with JSpecify (`@Nullable` / `@NonNull`, ideally `@NullMarked` at package level) so Kotlin/Java interop preserves nullability across the boundary.
7b. **No fully-qualified type references in code bodies**: always `import` a type and use its simple name; never write `a.b.c.Type` inline.
7c. **No BaseEntity superclass**: each JPA entity declares its own `@Id`, `created_at`, `updated_at`, and `@PrePersist`/`@PreUpdate` directly. No shared concrete/abstract entity base. (`DataEntity`/`TimeAttributed` interfaces in common are fine.) Standard audit pattern: `@Column(name = "created_at"/"updated_at") override var createdAt/updatedAt: Instant = Instant.EPOCH` + `@PrePersist fun onCreate()` (sets both to `Instant.now()`) + `@PreUpdate fun onUpdate()` (sets `updatedAt`). Reference: `SystemConfigEntity`.
7d. **Time-point columns use `xxx_at`**: any instant/timestamp column ends in `_at` (`created_at`, `updated_at`, `registered_at`, `expires_at`, `published_at`, `added_at`). Kotlin property is the camelCase form (`registeredAt`). DB type is plain `timestamp` (Instant) or `bigint` (epoch millis, e.g. token `expires_at`). EXCEPTION: `LocalDate` business dates (a calendar day, not a moment) keep `_date` (`trade_date`, `tx_date`, `report_date`, `data_date`, `buy_date`); never rename these to `_at`.
8. **Kotlin sources live under `src/main/java`** (not `src/main/kotlin`). Convention plugin adds `kotlin.srcDir("src/main/java")`.
9. **API base path**: `/api/v1` via `@Api` annotation (`@RestController` + `@RequestMapping("/api/v1")`). Admin: `/api/v1/admin` via `@AdminApi`.
10. **Web layer**: `*Controller` classes (not `*Resource`), `*Request`/`*View` in `model/` subpackage. `@AdminApi` carries `@RolesAllowed("ADMIN")`.
11. **First registered account becomes ADMIN**.

## Naming Conventions

12. **Avoid `Service`/`Manager` suffixes**: prefer role-revealing names (e.g. `CurrencyConverter`, `HoldingProvider`, `CollectorRegistry`). Only fall back to `Service`/`Manager` when nothing more specific fits.
13. **Spring bean interfaces**: interface + `*Impl` pattern. The role name applies to the interface.
14. **Instrument ID**: canonical format is `TYPE.code` (e.g. `STOCK_CN.600519`). `Instrument.id` is the computed canonical string, `Instrument.code` is the bare market code. Never use `symbol` for the canonical id or `market` as an alias for `type`.
15. **Agent tool parameters**: use `@P` annotation with descriptive name and description. Single `instrumentId` parameter (canonical id) instead of separate `symbol` + `market`.

## Money & Precision

16. **Money type**: all price/amount fields use `Money(amount: BigDecimal, currency: String)`. `changePercent` stays `Double`, `volume` stays `Long`.
17. **Internal layer** stores and returns native-currency Money. REST interface layer converts to user's preferred display currency.
18. **ExchangeRateProvider.convert(from: Money, toCurrency, time?)**: returns Money (falls back to original on rate unavailable, never null). `sum(values, toCurrency)` for multi-currency aggregation.
19. **Agent tool DTOs**: use `Money.toCompactString()` (e.g. "CNY1800.00") for LLM-facing output.
20. **DB columns**: `numeric(20,6)` for price fields, separate `currency varchar(8)` column.

## API Design

21. **Nested over flat**: when a response carries multiple perspectives of the same metric (e.g. today vs total P/L), nest them under named keys (`today: {profitLoss, percent}, total: {profitLoss, percent}`), not flat-prefixed fields.
22. **instrumentId in path**: all portfolio/watchlist operations use canonical instrument id in the URL path. Internal lot/holding ids are never exposed to frontend or agent.
23. **Unified trade**: `POST /portfolio/{instrumentId}/trade` with signed `amount` (positive=buy, negative=sell). No separate buy/sell endpoints.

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
