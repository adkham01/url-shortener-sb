# URL Shortener

A REST API that turns long links into short ones and counts their clicks. Users
register, sign in for a JWT, create short URLs (random or custom, optionally
expiring), and see click analytics per link and per day. Anyone can open a
short URL and gets redirected. Built with Spring Boot 4, Java 25, Spring
Security with JWT, Spring Data JPA, Flyway, MySQL, and Redis, with OpenAPI
documentation.

The [project guide](docs/url-shortener.md) describes the scope, architecture,
and API. The [development plan](docs/development-plan.md) lists known issues
and next steps.

## Install

Requirements:

- [Docker Engine](https://docs.docker.com/engine/) with Docker Compose. This
  is enough to run everything, including the tests.
- [just](https://github.com/casey/just) to run the commands below, and
  `openssl` to generate secrets.
- Java 25, only to run the API or tests outside Docker.

## Quick start

Create `.env` with random secrets, then build the API image and start it with
MySQL and Redis:

```sh
just up
```

The API is on `http://localhost:8080`, and its health on
`http://localhost:8081/actuator/health`.

The interactive API documentation is at
`http://localhost:8080/swagger-ui.html`, and the OpenAPI document at
`http://localhost:8080/v3/api-docs`. To call protected endpoints from Swagger
UI, sign in, then click **Authorize** and paste the token.

Register, sign in, and shorten a link:

```sh
curl -H 'Content-Type: application/json' \
  -d '{"username":"ada","email":"ada@example.com","password":"change-me-123"}' \
  http://localhost:8080/api/auth/public/register

curl -H 'Content-Type: application/json' \
  -d '{"username":"ada","password":"change-me-123"}' \
  http://localhost:8080/api/auth/public/login

curl -H 'Authorization: Bearer <token>' -H 'Content-Type: application/json' \
  -d '{"originalUrl":"https://example.com/a/very/long/link"}' \
  http://localhost:8080/api/urls/short
```

Open `http://localhost:8080/<shortUrl>` in a browser to follow the short link.

## Commands

| Command | What it does |
| --- | --- |
| `just up` | Create `.env` if needed, build the API image, and start the API, MySQL, and Redis |
| `just down` | Stop the containers; the database is kept |
| `just reset` | Stop the containers and delete the database |
| `just logs` | Follow the API logs |
| `just deps` | Start only MySQL and Redis, to run the API from your IDE |
| `just run` | Start MySQL and Redis, then run the API with Maven (needs Java 25) |
| `just test` | Run all tests; Testcontainers starts MySQL and Redis (needs Java 25 and Docker) |
| `just test-docker` | Run all tests inside a Java 25 container (needs only Docker) |
| `just build` | Build the API image, tagged with the current git commit |
| `just db` | Open a MySQL shell |
| `just k8s-up` | Build the image, create the Kubernetes secret from `.env`, and deploy |
| `just k8s-down` | Remove the Kubernetes deployment |

Images are tagged with the git commit, such as `url-shortener-sb:2f95523`, or
`2f95523-dirty` when there are uncommitted changes.

## When something goes wrong

| You see | It means |
| --- | --- |
| `env file ... .env not found` | `.env` is missing; run `just env` or `just up` |
| `JWT_SECRET is not set` on startup | The API can't find `.env` or the variable; run it from the project root, or set `JWT_SECRET` |
| `Bind for 0.0.0.0:3306 failed: port is already allocated` | Another MySQL is running, such as the old `mysql-urlshrtener` container; stop it with `docker stop mysql-urlshrtener` |
| `Communications link failure` | MySQL isn't running; start it with `just deps` |
| `Migration ... failed` | The database has data the new constraints reject, such as duplicate usernames; fix the rows or run `just reset` |
| `401 Unauthorized` on `/api/urls/...` | Send `Authorization: Bearer <token>` from the login response; tokens last 2 days, and tokens from before this version must be renewed |
| `404` when opening a short URL | The code doesn't exist or was deleted |
| `410 Gone` when opening a short URL | The link has expired |
| `400` with an `errors` object | A field is invalid; the object names each field and the reason |
| `404` on `/swagger-ui.html` | `OPENAPI_ENABLED` is `false` |

## Develop

| Path | What |
| --- | --- |
| `src/main/java/com/url/shortener/controller/` | Auth, link management, and redirect endpoints |
| `src/main/java/com/url/shortener/service/` | Short codes, the redirect cache, buffered click recording, and sign-in |
| `src/main/java/com/url/shortener/repository/` | JPA repositories and the SQL analytics queries |
| `src/main/java/com/url/shortener/security/` | Security rules and the JWT filter and utilities |
| `src/main/java/com/url/shortener/config/` | Redis cache and OpenAPI settings |
| `src/main/java/com/url/shortener/exception/` | Error responses as RFC 9457 problem details |
| `src/main/java/com/url/shortener/models/` | JPA entities: `User`, `UrlMapping`, `ClickEvent` |
| `src/main/resources/application.yaml` | Settings, all overridable with environment variables |
| `src/main/resources/db/migration/` | Flyway migrations; the schema's source of truth |
| `src/test/` | Integration tests with Testcontainers, and unit tests |
| `Dockerfile` | Multi-stage build of the API image |
| `compose.yaml` | The API, MySQL, and Redis as containers |
| `justfile` | The commands above |
| `.env.example` | The settings `.env` needs; copied and filled in by `just env` |
| `k8s/` | Kubernetes manifests: MySQL, Redis, the API, and an autoscaler |
| `.github/workflows/ci.yml` | CI: tests with Testcontainers and an image build on every push to `main` and every pull request |
| `docs/url-shortener.md` | Scope, architecture, API, and data model |
| `docs/development-plan.md` | Known issues and planned steps |

`application.yaml` reads every setting from an environment variable with a
local default. Secrets (`MYSQL_PASSWORD` or `DB_PASSWORD`, and `JWT_SECRET`)
have no default and come from `.env` or the environment.
