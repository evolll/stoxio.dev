# Security & Auth - HANDOFF

## Overview

This document covers all remaining work for aligning stoxio's security, authorization, login, registration, and config key systems with lampray. The build is currently clean (no compilation errors).

---

## 1. User Model (align with lampray)

### Current State
- `UserEntity` uses `@Id var userId: String = ""` (ULID)
- `User` domain model has `userId: String`
- `UserIdentity` interface has `getUserId(): String`
- `UserRepository` extends `CommonRepository<UserEntity, String>`

### Target (lampray pattern)
- `UserEntity` uses `@Id @GeneratedValue(IDENTITY) var id: Long? = null`
- `User` domain model has `userId: Long`
- `UserIdentity` interface has `getUserId(): Long`
- `UserRepository` extends `CommonRepository<UserEntity, Long>`

### Files to Change

| File | Change |
|------|--------|
| `user/user-api/.../UserIdentity.kt` | `getUserId(): Long` instead of `String` |
| `user/user-api/.../User.kt` | `userId: Long` instead of `String` |
| `user/user-api/.../AttributedUser.kt` | Extends `UserIdentity` (check if change propagates) |
| `user/user-service/.../UserEntity.kt` | `@Id @GeneratedValue(IDENTITY) var id: Long?`, `DataEntity<Long>` |
| `user/user-service/.../UserRepository.kt` | `CommonRepository<UserEntity, Long>`, add `findByUsername()` |
| `user/user-service/.../UserRegistrarImpl.kt` | Remove `IdentifierGenerator` usage, let JPA generate ID |
| `user/user-service/.../UserFinderImpl.kt` | Query by `id: Long` instead of `userId: String` |
| `user/user-service/.../UserManageServiceImpl.kt` | Update ID references |
| `user/user-service/.../UserProfileServiceImpl.kt` | Update ID references |
| `server/.../UserView.kt` | `userId: Long` instead of `String` |
| `server/.../UserController.kt` | Update path variables / request params |

### Reference
- lampray: `/tmp/lampray/lampray-user/user-service/src/main/java/tech/lamprism/lampray/user/repository/UserEntity.kt`

---

## 2. Security Adapter Layer (Spring Security integration)

### What Exists in lampray but NOT in stoxio

These classes form the bridge between stoxio's authentication logic and Spring Security's `AuthenticationProvider` mechanism.

#### 2.1 Authentication Tokens (security-api)

| Class | Purpose |
|-------|---------|
| `TokenBasedAuthenticationToken` | Wraps raw JWT string from Authorization header |
| `PreUserAuthenticationToken` | Wraps `UserTrait` after password verification |
| `PrivilegedUserAuthenticationToken` | Final authenticated token with `PrivilegedUser` + scopes |

#### 2.2 Authentication Providers (security-api)

| Class | Purpose |
|-------|---------|
| `PrivilegedUserBasedAuthenticationProvider` | Base class, provides `check(PrivilegedUser)` for locked/disabled validation |
| `TokenBasedAuthenticationProvider` | Handles JWT token auth: parse token → load user → check status → return authenticated |
| `PreUserAuthenticationProvider` | Handles post-password-verification auth: load user → check status → return authenticated |

#### 2.3 Supporting Classes (security-api)

| Class | Purpose |
|-------|---------|
| `CanceledException` | Spring Security `AccountStatusException` for canceled accounts |
| `TokenAuthenticationException` | Wraps `CommonRuntimeException` into Spring Security's `AuthenticationException` |
| `TokenFormat` | Enum: `BEARER`, `BASIC` — parses "Bearer xxx" / "Basic xxx" format |
| `SimpleAuthorizationToken` | Simple `AuthorizationToken` implementation (token string + type) |
| `AuthorizationScopeHierarchy` | Interface: `getReachableAuthorizationScopes(scopes)` — computes transitive scopes |

#### 2.4 Bean Registration (server module)

In `WebSecurityConfiguration.java`, add:
```java
@Bean
public AuthenticationManager authenticationManager(
        TokenBasedAuthenticationProvider tokenProvider,
        PreUserAuthenticationProvider preUserProvider) {
    return new ProviderManager(List.of(tokenProvider, preUserProvider));
}

@Bean
public TokenBasedAuthenticationProvider tokenBasedAuthenticationProvider(
        AuthorizationTokenManager authorizationTokenManager,
        PrivilegedUserProvider privilegedUserProvider,
        TokenSubjectSignKeyProvider tokenSubjectSignKeyProvider,
        AuthorizationScopeHierarchy authorizationScopeHierarchy) { ... }

@Bean
public PreUserAuthenticationProvider preUserAuthenticationProvider(
        PrivilegedUserProvider privilegedUserProvider) { ... }
```

And update `TokenAuthenticationFilter` to use `AuthenticationManager.authenticate()`.

### Key Differences from lampray

1. lampray's `PrivilegedUser` has `isLocked()`, `isEnabled()`, `isCanceled()` boolean methods. stoxio's `PrivilegedUser` has `getStatus(): UserStatus` enum. The `check()` method needs to use `user.getStatus() == UserStatus.LOCKED` etc.

2. lampray's `TokenSubject.getId()` returns `String`, `PrivilegedUserProvider.loadPrivilegedUserById()` takes `long`. In stoxio, `loadPrivilegedUserById()` takes `String`. Adjust accordingly.

3. lampray uses `ContextThreadAware<ApiContext>` for context management. stoxio's `ApiContextAware` has `setApiContext(ContextThreadAware<ApiContext>)` — the filter needs to use the `ContextThreadAware` pattern.

### Reference Files
- `/tmp/lampray/lampray-iam/authentication-api/src/main/java/tech/lamprism/lampray/security/authentication/adapter/` (all files)
- `/tmp/lampray/lampray-iam/authentication-api/src/main/java/tech/lamprism/lampray/security/authorization/adapter/PrivilegedUserAuthenticationToken.java`
- `/tmp/lampray/lampray-iam/authentication-api/src/main/java/tech/lamprism/lampray/security/authorization/hierarchy/AuthorizationScopeHierarchy.kt`

---

## 3. Login & Registration Flow

### What Exists in stoxio (stubs)
- `LoginRegisterService.kt` — empty `@Service`
- `PasswordLoginStrategy.kt` — stub
- `EmailTokenLoginStrategy.kt` — stub
- `FirstUserRegistrationInterceptor.kt` — stub

### What lampray Has
- `LoginRegisterService` — full implementation of `LoginProvider`, `RegisterTokenProvider`, `RegisterProvider`
- `PasswordLoginStrategy` — uses `PasswordEncoder.matches()` for verification
- `LoginPasswordToken` / `LoginConfirmToken` — token types for different login flows
- `RegisterVerificationToken` — email-based registration verification
- `OnUserRegistrationEventListener` — publishes `OnUserRegistrationEvent` after successful registration

### Key Flow (lampray)
1. User sends login request → `LoginRegisterService.login()`
2. Finds user by identity → calls `LoginStrategy.verify()` (password check)
3. Creates `PreUserAuthenticationToken` → calls `authenticationManager.authenticate()`
4. `PreUserAuthenticationProvider` loads `PrivilegedUser`, checks status
5. Returns `PrivilegedUserAuthenticationToken` → set in `SecurityContext`
6. Publishes `OnUserLoginEvent`

### Files to Port/Implement
- `LoginRegisterService` — full implementation
- `PasswordLoginStrategy` — wire `PasswordEncoder`
- `LoginPasswordToken`, `LoginConfirmToken` — token types
- `RegisterVerificationToken` — email verification
- `OnUserRegistrationEventListener` — event listener

### Reference
- `/tmp/lampray/lampray-iam/authentication-service/src/main/java/tech/lamprism/lampray/security/authentication/registration/service/LoginRegisterService.java`
- `/tmp/lampray/lampray-iam/authentication-service/src/main/java/tech/lamprism/lampray/security/authentication/login/PasswordLoginStrategy.java`

---

## 4. ConfigKeys (Security)

### What lampray Has
- `SecurityConfigKeys` — defines CORS, JWT, and other security-related config specifications
- Used by `WebSecurityConfiguration` for CORS origin configuration
- Used by JWT providers for token configuration

### What stoxio Has
- `SecurityConfigKeys.kt` in `security-service` module — exists but may need updating

### Action
- Verify `SecurityConfigKeys` has all necessary keys from lampray
- Ensure `WebSecurityConfiguration` uses `ConfigSpecification` instead of raw string keys
- Wire CORS configuration through config system

### Reference
- `/tmp/lampray/lampray-iam/authentication-api/src/main/java/tech/lamprism/lampray/security/authentication/SecurityConfigKeys.java`

---

## 5. Data Model Changes (see DATA-MODEL-REFACTOR-TODO.md)

The `baseline-2.0.0.yaml` changelog has been rewritten with:
- User: `id BIGINT AUTO_INCREMENT` primary key
- External-facing: `id BIGINT` + `resource_id VARCHAR(64)` ULID
- Internal-only: `id BIGINT AUTO_INCREMENT` primary key
- Foreign keys: `user_id` changed to `BIGINT`

Entity classes need to be updated to match. See separate TODO document.

---

## 6. Files Already Ported (completed this session)

### Configuration Files (server module)
| File | Status |
|------|--------|
| `WebSecurityConfiguration.java` | ✅ Created (with TODOs for auth providers) |
| `SecurityComponentConfiguration.java` | ✅ Created (PasswordEncoder, SecurityContextRepository) |
| `WebMvcConfiguration.java` | ✅ Created (ErrorCode JSON serialization) |
| `AsyncConfiguration.java` | ✅ Created (thread pool) |
| `CacheConfiguration.java` | ✅ Created (Caffeine cache) |
| `filter/TokenAuthenticationFilter.java` | ✅ Created (stub, needs AuthenticationManager) |
| `filter/ApiContextInitializeFilter.java` | ✅ Created (needs ContextThreadAware wiring) |
| `filter/CorsConfigFilter.java` | ✅ Created |
| `json/ErrorCodeSerializer.java` | ✅ Created (Jackson 3) |
| `json/ErrorCodeDeserializer.java` | ✅ Created (Jackson 3) |

### CLI & Startup Files (server module)
| File | Status |
|------|--------|
| `StoxioApplication.java` | ✅ Created (Java, with CLI) |
| `Version.java` | ✅ Created |
| `StoxioCommandLineManager.java` | ✅ Created |
| `AbstractApplicationContextCommandRunner.java` | ✅ Created |
| `StartApplicationCommandRunner.java` | ✅ Created |
| `ResourcesExportCommandRunner.kt` | ✅ Created |
| `HelpRenderer.kt` | ✅ Created |
| Console package (interfaces, enums) | ✅ Created |
| `StoxioEnvironmentPostProcessor.java` | ✅ Created (new Spring Boot 4.x interface) |
| `StoxioBanner.java` | ✅ Created |
| `StoxioEnvKeys.java` | ✅ Created |
| `LoggingPostApplicationPreparedEventListener.java` | ✅ Created |
| `ColorConverter.java` | ✅ Created |
| `LiquibaseInitializeConfiguration.java` | ✅ Created (with lowercase table names) |

### Database & Changelog
| File | Status |
|------|--------|
| `baseline-2.0.0.yaml` | ✅ Rewritten with new schema |
| `stoxio.toml` | ✅ Created |
| `spring.factories` | ✅ Created (EnvironmentPostProcessor registration) |

---

## 7. Build Status

```
BUILD SUCCESSFUL — no compilation errors
```

All existing code compiles. The TODOs above are for new functionality, not fixing broken code.
