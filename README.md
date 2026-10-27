<p align="center">
  <img src="frontend/public/logo-icon.svg" width="96" alt="Stoxio logo">
</p>

<h1 align="center">Stoxio</h1>

<p align="center">
  <strong>Self-hosted stock analysis with market data, portfolios, and AI agents.</strong>
</p>

<p align="center">
  <a href="https://github.com/roll-w/stoxio.dev">Repository</a>
  ·
  <a href="#build">Build</a>
  ·
  <a href="#running">Running</a>
  ·
  <a href="#features">Features</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white" alt="Java 25">
  <img src="https://img.shields.io/badge/Spring%20Boot-4.0.6-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot 4.0.6">
  <img src="https://img.shields.io/badge/Vue.js-3-4FC08D?logo=vuedotjs&logoColor=white" alt="Vue 3">
  <img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white" alt="PostgreSQL 16">
</p>

Stoxio combines market data, portfolio analysis, recommendations, and AI agent capabilities in one application. It is
intended for people who want to run and adapt their own investment research system.

The backend is a Spring Boot 4 multi-module application written in Kotlin and Java. The frontend uses Vue 3 and
TypeScript. PostgreSQL is used for persistence, and LangChain4j provides the AI integration.

The project is under active development. Some APIs, configuration options, and data-source integrations may change.

## Why Stoxio

Personal investment research is often split between a market-data terminal, a news reader, a portfolio tracker, and a
separate place for notes or AI queries. Stoxio combines these parts in one application:

- market data and news provide the context for an instrument;
- holdings, trades, and performance show how that context relates to a portfolio;
- the AI agent can use the same market and portfolio tools during a conversation;
- scheduled tasks can repeat a review without keeping the application open.

The application is designed to be self-hosted, so the database, configuration, data-source integrations, and model
providers can be managed for the needs of a particular installation.

## Features

- Instrument catalog, quotes, historical candles, technical indicators, valuation data, and trading calendars
- Macro indicators, financial news, board data, and multi-source collection with fallback handling
- Watchlists, holdings, trades, cash flows, performance, risk analysis, and investment plans
- Candidate recall, recommendation scoring, publication, personalization, and evaluation
- AI conversations with streaming responses, model profiles, persistent memory, and domain tools
- Web search, constrained public-page fetching, and scheduled background agent runs
- Persistent jobs, event triggers, execution history, administrator controls, and notifications

## Requirements

### Running a release

- Java Runtime Environment (JRE) 25+
- PostgreSQL 16+
- Docker, if you run Stoxio as a container

### Building from source

- JDK 25+
- Git
- Node.js and pnpm 11+ when building or developing the frontend

The repository includes the Gradle Wrapper, so a separate Gradle installation is not required.

### Database

The current server configuration uses PostgreSQL. Create the database before starting the application, or change the
database settings in [`conf/stoxio.toml`](conf/stoxio.toml). For a new checkout, create it from the safe template first:

```bash
cp conf/stoxio.example.toml conf/stoxio.toml
```

Set the local database password in the copied file or through the `DATABASE_PASSWORD` environment variable. Do not
commit the copied file after adding local credentials.

PostgreSQL is the primary and currently verified database. The configuration layer also defines connection support for
SQLite, H2, MySQL, MariaDB, Oracle, and SQL Server, but these options are not fully validated in the current project.
They may require additional JDBC drivers and database-specific migration fixes, so treat them as experimental and verify
the core flows before using them in production.

```bash
docker run -d --name stoxio-pg \
  -e POSTGRES_PASSWORD=stoxio \
  -e POSTGRES_DB=stoxio \
  -p 5432:5432 \
  postgres:16
```

## Build

Stoxio uses Gradle for its build. The commands below use the included Gradle Wrapper.

### External dependency

The backend depends on `web-common-starter` version `0.2.1`. If this artifact is not already available in your local
Maven repository, install it before running Gradle tasks. Maven is only used for this external dependency; it is not
the build system for Stoxio.

```bash
git clone https://github.com/roll-w/web-common-starter
cd web-common-starter
git checkout v0.2.1
mvn -f web-common-parent/ clean install
cd ..
```

### Backend

Compile the backend:

```bash
./gradlew compileKotlin
```

Run the backend tests:

```bash
./gradlew test
```

Build the server JAR:

```bash
./gradlew :server:bootJar
```

### Frontend

```bash
cd frontend
pnpm install
pnpm build
```

### Distribution package

To create a distribution package containing the server, startup script, and configuration:

```bash
./gradlew package
```

The package is written to `build/dist`.

To include the built frontend in the package, install the frontend dependencies first and run:

```bash
./gradlew -PbuildFrontend=true package
```

## Container image

The repository includes a `Containerfile` and Gradle tasks for building OCI-compatible images. Install the frontend
dependencies first if the image should contain the frontend:

### Image tags

| Tag             | Meaning                                                                                 |
|-----------------|-----------------------------------------------------------------------------------------|
| `main`          | Rolling image built continuously from the current `master` branch. This tag is mutable. |
| `latest`        | The latest stable release. This tag is updated only when a formal release is published. |
| `vX.Y.Z`        | An immutable stable release, for example `v0.1.0`.                                      |
| `vX.Y.Z-beta.N` | A beta/pre-release, for example `v0.1.0-beta.1`. Beta tags do not update `latest`.      |

Continuous builds may also publish a CI version tag containing the project version and commit id. Use a version tag for
reproducible deployments and `main` only when you want the current development build.

```bash
cd frontend
pnpm install
cd ..
./gradlew -PbuildFrontend=true buildImage
```

The image tag contains the project version and the target architecture, for example `stoxio:0.1.0-amd64`. The exact tag
is printed by Gradle after the image is built.

To build images for both `amd64` and `arm64`:

```bash
./gradlew -PbuildFrontend=true buildImageMultiArch
```

To export the image as a compressed archive instead of keeping it only in the local container runtime:

```bash
./gradlew -PbuildFrontend=true packageImage
```

### Run with Docker

The database must be reachable from the application container. In particular, `127.0.0.1` inside the container refers to
the application container itself. One possible local setup is:

```bash
docker network create stoxio

docker run -d --name stoxio-pg --network stoxio \
  -e POSTGRES_PASSWORD=stoxio \
  -e POSTGRES_DB=stoxio \
  postgres:16
```

In the mounted configuration file, use the database container name as the target:

```toml
[database]
type = "postgresql"
target = "stoxio-pg:5432"
name = "stoxio"
username = "postgres"
password = "stoxio"
```

Run the image with the configuration directory mounted into the container:

```bash
docker run --rm --name stoxio --network stoxio \
  -p 6900:8080 \
  -v "$PWD/conf:/app/stoxio/conf:ro" \
  stoxio:main
```

The command maps host port `6900` to the default application port `8080`. If `server.port` is set in the mounted
configuration, change the port mapping accordingly.

## Configuration

Stoxio uses TOML configuration. By default, the application loads [`conf/stoxio.toml`](conf/stoxio.toml).

[`conf/stoxio.example.toml`](conf/stoxio.example.toml) is the committed configuration template. It contains no local
credentials and can be copied to `conf/stoxio.toml` for a new installation.

Configuration values can be provided by:

- the local TOML file;
- environment variables;
- database-stored configuration;
- a custom file passed with `--config` or `-c`.

For example:

```bash
./gradlew :server:bootRun --args="start --config /path/to/stoxio.toml"
```

Do not commit database passwords, authentication secrets, market-data keys, or AI provider credentials.

## Running

### From Gradle

```bash
./gradlew :server:bootRun --args="start"
```

The API base path is `/api/v1`. Administrator endpoints use `/api/v1/admin`.

### From a distribution package

After extracting the package from `build/dist`, run:

```bash
bin/stoxio start
```

Use the following command to view the available command-line options:

```bash
bin/stoxio --help
```

The default HTTP port is `8080` when no port is specified in the configuration file.

### Frontend development server

```bash
cd frontend
pnpm dev
```

The Vite development server uses port `6800`. The frontend API address is configured in [
`frontend/public/config.js`](frontend/public/config.js). The checked-in file points to `http://localhost:6900/api/v1`;
update it when the backend uses another port.

## Project structure

| Directory         | Description                                                                          |
|-------------------|--------------------------------------------------------------------------------------|
| `server/`         | Spring Boot application, REST/SSE endpoints, database migrations, and administration |
| `market/`         | Instruments, market data, macro data, news, boards, and data collection              |
| `portfolio/`      | Holdings, trades, performance, risk analysis, and investment plans                   |
| `recommendation/` | Recommendation generation, publication, and evaluation                               |
| `agent/`          | AI advisor, model catalog, conversation memory, tools, and scheduled runs            |
| `job/`            | Persistent schedules, triggers, and executions                                       |
| `frontend/`       | Vue 3 and TypeScript single-page application                                         |

The backend is organized as a Gradle multi-module project. API modules are separated from service modules, and external
market-data and AI integrations use provider abstractions.

## Contributing

Issues and pull requests are welcome. Please keep changes within the existing module boundaries and include tests or a
verification note where practical.

## License

The Stoxio project is licensed under the [Apache License, Version 2.0](LICENSE).
