# Lampray Framework Patterns

## ErrorCode System
- One ErrorCode enum per domain, implementing `ErrorCode` + `ErrorCodeFinder` + `ErrorCodeMessageProvider`
- Naming: `ERROR_DOMAIN_DETAIL`, code is letter + sequential number
- Encoding scheme: C=Common, M=Market, U=User, S=Security, P=Portfolio, N=News

## Exception Handling
- Single `StoxioRuntimeException` extending `CommonRuntimeException`, no domain subclasses
- `StoxioSystemExceptionHandler` (Java, aligned with LampraySystemExceptionHandler)
- Global handler with `@ControllerAdvice` + `@RestController`

## Repository Layer (lampray-aligned)
- `CommonDao<T, ID>`: Java interface extending `JpaRepository` + `JpaSpecificationExecutor`, annotated `@NoRepositoryBean`
- `CommonRepository<T, ID>`: Kotlin abstract class wrapping CommonDao via delegation, annotated `@NoRepositoryBean`
- Domain DAO: empty Java interface annotated `@Dao`, extends `CommonDao<Entity, ID>` (e.g. `InstrumentDao.java`)
- Domain Repository: Kotlin class annotated `@Component`, extends `CommonRepository<Entity, ID>`, takes DAO as constructor param
- Queries use Specification + `Entity_` metamodel (Hibernate-generated), JPQL prohibited
- All entities extend `DataEntity<String>`, each owns its @Id and audit fields

## Config System
- `config-api`: interfaces (ConfigKey, ConfigSpecification, ConfigProvider, ConfigReader, ConfigWriter)
- `config-service`: TomlConfigReader, EnvironmentConfigReader, DatabaseConfigProvider, CombinedConfigProvider
- `ConfigSpecificationSupplier`: domain modules declare config keys
- Config layering: TOML file + env vars + database. `CombinedConfigProvider` returns the first non-null across layers; the DB layer (`DatabaseConfigProvider`) is consulted last and queries `system_config` via JPA.
- `localConfigProvider` (name-qualified, env+TOML only, NO DB) vs the unqualified `@Primary configProvider` (full layered, WITH DB). `DataSourceConfiguration` must use `@Qualifier(LOCAL_CONFIG_PROVIDER)` to avoid a DB read while building the DataSource itself.

## Liquibase / changelog (lampray-aligned)
- Layout: `db/changelog.yaml` (root) includes `db/baseline/baseline-{version}.yaml` with `context: baseline`; future incrementals go under `db/changelog/{version}/{version}-NN-{desc}.yaml` with `context: incremental`.
- Baseline = ONE changeSet `id: baseline`, all tables in final form, `objectQuotingStrategy: QUOTE_ONLY_RESERVED_WORDS`, ending with a `rollback:` dropTable list (reverse order). Do NOT keep per-table include files once folded into the baseline.
- `QUOTE_ONLY_RESERVED_WORDS` quotes only reserved identifiers (e.g. table `user`); `key`/`value`/`role` are NOT reserved in Postgres and stay bare. This matches Hibernate's runtime `globally_quoted_identifiers=true` (set in `AbstractApplicationContextCommandRunner`), so JPA `@Table(name="user")` needs no manual quoting.
- Custom `springLiquibase` bean (`LiquibaseInitializeConfiguration`) replaces Boot's `LiquibaseAutoConfiguration`, which DROPS the auto-registered EMF->liquibase dependency. Must re-add it: `LiquibaseDependencyConfiguration` declares a STATIC `@Bean EntityManagerFactoryDependsOnPostProcessor("springLiquibase")` (pkg `org.springframework.boot.jpa.autoconfigure` in Boot 4) so all JPA repos init AFTER tables exist. Without it, an eager DB-backed config read at startup crashes with `relation "..." does not exist`.
- `LiquibaseInitializeConfiguration` auto-detects NEW_INSTALL vs NORMAL_UPGRADE vs LEGACY_MIGRATION; `refreshMutableBaselineChecksums` tolerates baseline edits on existing DBs (baseline is treated as mutable).

## Module Structure
- Each domain module: `xxx-api` (interfaces/models) + `xxx-service` (implementations)
- API modules: zero framework dependencies (no Spring, JPA)
- Service modules: Spring annotations, JPA entities
- Server: entry point, controllers, Liquibase

## Package Paths
- web-common: `tech.rollw.common.web`
- stoxio common: `com.lamprism.stoxio.common.error`
- stoxio config: `com.lamprism.stoxio.config`
- stoxio security: `com.lamprism.stoxio.security`
- stoxio market: `com.lamprism.stoxio.market.error`
- stoxio portfolio: `com.lamprism.stoxio.portfolio.error`

## Build Notes
- hibernate-jpamodelgen via kapt, metamodel classes generated at compile time
- Security: dual token (ACCESS + REFRESH), ApiContext for request context
