# Server deployment

Run these commands from the repository root. Docker Engine and Docker Compose are required; Java, Node.js, pnpm and Maven run inside the build containers.

Agents maintaining this deployment should follow [AGENTS.md](AGENTS.md), which documents the server layout, update workflow, verification, troubleshooting, backups and rollback.

## First installation

Copy `deploy/.env.example` to `deploy/.env`, replace `DATABASE_PASSWORD` with a random password, and restrict the file permissions with `chmod 600 deploy/.env`. The local `.env` file is ignored by Git and excluded from the image build context.

```sh
docker compose -f deploy/compose.yaml up -d --build
docker compose -f deploy/compose.yaml ps
```

Open `http://SERVER_IP:6900`. The frontend and API share this address; runtime frontend configuration follows the incoming request. The first registered account becomes an active administrator. Configure AI model providers and email delivery in the administration interface as needed.

The database is available only on the Compose network. PostgreSQL data, application runtime state, firewall rules, legal documents and application logs are persisted in Docker volumes. The image links the application's fixed `conf/filtertable` location to `data/filtertable` so firewall updates use the writable data volume. Both services restart automatically when Docker starts. The application runs as a non-root user.

To change the published port or bind address, update `STOXIO_PORT` or `STOXIO_BIND_ADDRESS` in `deploy/.env`, then run `docker compose -f deploy/compose.yaml up -d`. For a domain or reverse proxy, set `api-address` and `web-address` under `[server.http.external]` in `deploy/stoxio.toml` to the public origin and restart the application. TLS termination is handled by the reverse proxy.

## Operations

```sh
# Service status and logs
docker compose -f deploy/compose.yaml ps
docker compose -f deploy/compose.yaml logs --tail 100 -f app

# Restart the application
docker compose -f deploy/compose.yaml restart app

# Rebuild and apply the current source
docker compose -f deploy/compose.yaml up -d --build

# Stop services while retaining persistent data
docker compose -f deploy/compose.yaml down
```

Do not use `down -v` unless you intend to delete the database and application data. Changing `DATABASE_PASSWORD` in `.env` does not rotate the password in an already initialized database.

## Database backup

```sh
mkdir -p deploy/backups
chmod 700 deploy/backups
docker compose -f deploy/compose.yaml exec -T database pg_dump -U stoxio -d stoxio -Fc > deploy/backups/stoxio.dump
```

Also retain `deploy/.env`, `deploy/stoxio.toml` and the `stoxio_app-data` volume for recovery. Database backups contain private user data. Keep backups outside the server as appropriate.

## Verification

```sh
curl --fail http://127.0.0.1:6900/ > /dev/null
curl --fail http://127.0.0.1:6900/config.js
curl --fail http://127.0.0.1:6900/api/v1/auth/register/policy
```

The application health check verifies that the packaged frontend is served. Database readiness is checked separately with `pg_isready`; startup performs Liquibase migrations before serving requests.
