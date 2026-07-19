# Build & Run Setup

## Stack
- Spring Boot 4.0.6, Kotlin 2.3.21, Gradle (with convention plugins)
- CI build workflow provisions JDK 25; local Gradle commands require a compatible JDK and a valid `JAVA_HOME`.
- PostgreSQL (Liquibase migrations)
- LangChain4j for AI agent
- **Jackson 3** (`tools.jackson.*`), NOT Jackson 2 (`com.fasterxml.jackson.*`). Boot 4 auto-configures only the Jackson 3 `ObjectMapper`; injecting a `com.fasterxml` `ObjectMapper` fails. The toml module is `tools.jackson.dataformat:jackson-dataformat-toml` (version managed by Boot's jackson-bom, no explicit version). `jjwt-jackson` still pulls Jackson 2 transitively but that is internal to jjwt.

## Build commands
- `./gradlew compileKotlin` — compile check
- `./gradlew test` — run tests
- Frontend: `pnpm dev` (proxies /api to :6800), `pnpm build`

## Local Postgres
```
docker run -d --name stoxio-pg -e POSTGRES_PASSWORD=stoxio -e POSTGRES_DB=stoxio -p 5432:5432 postgres:16
```

## Gradle
- Wrapper points at Tencent mirror (`mirrors.cloud.tencent.com/gradle/...`) because services.gradle.org is slow
- Configuration cache enabled
- kapt K2 enabled

## DB connection (local)
- DB config comes from `conf/stoxio.toml` `[database]` (loaded by `StoxioEnvironmentPostProcessor`, default `conf/stoxio.toml`), NOT `application.yml`.
- Use `target = "127.0.0.1:5432"`, NOT `localhost`. With Colima (the Docker runtime here) port-forwarding listens on IPv4 only; `localhost` may resolve to IPv6 `::1` and fail with `UnknownHostException`/connection refused.
- `~/.gradle/gradle.properties` sets an http/https proxy (privoxy 127.0.0.1:8118). `systemProp.*.nonProxyHosts` must include `127.0.0.1|[::1]` or JDBC socket connects get routed through the proxy and throw `UnknownHostException: 127.0.0.1`.
- Run the app: `./gradlew :server:bootRun --args="start"` (CLI launcher; `start` is the command name). Serves on port 8080.

## Notes
- Kotlin sources live under `src/main/java` (convention plugin adds `kotlin.srcDir("src/main/java")`)
- First registered account becomes ADMIN
- Config layering: TOML file + env vars + database
