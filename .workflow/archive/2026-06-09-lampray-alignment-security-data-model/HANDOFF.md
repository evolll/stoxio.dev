# Handoff Document

## Project Overview

**Stoxio** — Personal investment portfolio + AI advisor. Kotlin, Spring Boot 4.0.6, PostgreSQL, LangChain4j.

Data source: EastMoney (push2 for quotes/candles, clist for discovery, datacenter for macro).

---

## Architecture

```
common          shared types (DataEntity, ErrorCode, ConfigProvider)
common-data     CommonDao, CommonRepository, @Dao, ResourceIdGenerator
config          ConfigKey, ConfigSpecification, ConfigReader/Writer, DatabaseConfigProvider
security        Auth API (TokenIssuer, Authenticator, PrivilegedUser) + service impls
user            User domain model + persistence
market          Market data collectors, instruments, quotes, candles
portfolio       Holdings, watchlist, transactions
agent           LangChain4j AI advisor tools
server          REST controllers, Liquibase, startup, web config
```

### Conventions (MUST follow)
- English only in code, ASCII only, no emoji
- Comments: body comments explain WHY only. KDoc describes WHAT and documents params
- Java-style Kotlin: one class per file, no top-level functions, companion objects for factories
- Kotlin sources under `src/main/java` (not `src/main/kotlin`)
- No BaseEntity superclass, each entity owns its @Id and audit fields
- JPQL prohibited, use JPA Criteria + Specification + Entity_ metamodel
- No fully-qualified type references in code bodies (always import)
- API base path: `/api/v1` via `@Api` annotation (`@RestController` + `@RequestMapping("/api/v1")`)
- Admin base path: `/api/v1/admin` via `@AdminApi` annotation
- Web layer: `*Controller` (not `*Resource`), `*Request`/`*View` in `model/` subpackage
- Jackson 3 (`tools.jackson.*`), NOT Jackson 2 (`com.fasterxml.jackson.*`)
- Spring Boot 4.x: `org.springframework.boot.EnvironmentPostProcessor` (not `org.springframework.boot.env.*`)
- Config system uses "Config" naming (not "Setting" like lampray)
- Liquibase table names: all lowercase for cross-database compatibility

---

## What Was Done (previous session)

### Completed
1. **ErrorCode system** — aligned with lampray (web-common-core)
2. **Repository layer** — CommonDao, CommonRepository, @Dao, 14 DAO interfaces, 14 repositories rewritten to Specification pattern
3. **Config module** — 15 new files, 15 updated files, aligned with lampray
4. **Security API** — 38 files ported (TokenType, AuthorizationScope, Privilege, Firewall, etc.)
5. **Security Service** — 23 files ported (many simplified to stubs)
6. **Database infrastructure** — 18 files ported (DatabaseUrlBuilder, DataSource, etc.)
7. **Startup flow** — StoxioApplication.java, CLI system, EnvironmentPostProcessor, Banner
8. **Web configuration** — WebSecurity, WebMvc, Async, Cache, Filters, JSON serialization
9. **Liquibase** — LiquibaseInitializeConfiguration with lowercase table names
10. **Changelog** — baseline-2.0.0.yaml rewritten with new schema (Long PKs + ULID)
11. **stoxio.toml** — configuration file created

### Build Status
```
BUILD SUCCESSFUL — no compilation errors
```

---

## Remaining Work

Two TODO documents detail the remaining work:

### 1. Data Model Refactor (`DATA-MODEL-TODO.md`)
- User entity: change to auto-increment Long PK (align with lampray)
- External-facing entities: add hidden Long id + ULID resource_id
- Internal-only entities: change to auto-increment Long PK
- Update all repositories, services, views, and foreign keys

### 2. Security & Auth (`SECURITY-AUTH-HANDOFF.md`)
- Security adapter layer (TokenBasedAuthenticationProvider, PreUserAuthenticationProvider, etc.)
- Login & registration flow implementation
- ConfigKeys alignment
- User model PK change (depends on data model refactor)

---

## Key Files Reference

| Area | Lampray Path | Stoxio Path |
|------|-------------|-------------|
| User entity | `/tmp/lampray/lampray-user/user-service/.../UserEntity.kt` | `user/user-service/.../UserEntity.kt` |
| Auth adapters | `/tmp/lampray/lampray-iam/authentication-api/.../adapter/` | `security/security-api/.../authentication/adapter/` (to be created) |
| Security config | `/tmp/lampray/lampray-web/.../WebSecurityConfiguration.java` | `server/.../WebSecurityConfiguration.java` |
| Login service | `/tmp/lampray/lampray-iam/authentication-service/.../LoginRegisterService.java` | `security/security-service/.../LoginRegisterService.kt` (stub) |
| ConfigKeys | `/tmp/lampray/lampray-iam/authentication-api/.../SecurityConfigKeys.java` | `security/security-service/.../SecurityConfigKeys.kt` |
| ReviewJobEntity pattern | `/tmp/lampray/lampray-content/review-service/.../ReviewJobEntity.kt` | Reference for dual-key entity pattern |
