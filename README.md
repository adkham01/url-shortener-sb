# URL Shortener

A REST API that turns long links into short ones and counts their clicks. Users
register, sign in for a JWT, create short URLs, and see click analytics per
link and per day. Anyone can open a short URL and gets redirected. Built with
Spring Boot 4, Java 25, Spring Security with JWT, Spring Data JPA, and MySQL.

The [project guide](docs/url-shortener.md) describes the scope, architecture,
and API. The [development plan](docs/development-plan.md) lists known issues
and next steps.

## Install

Requirements:

- Java 25. The project includes the Maven wrapper, so Maven itself is
  optional.
- MySQL 8. The easiest way is [Docker Engine](https://docs.docker.com/engine/);
  the commands below start MySQL in a container.

## Quick start

Start MySQL with the database and user the application expects:

```sh
docker run -d --name mysql-urlshrtener \
  -e MYSQL_ROOT_PASSWORD=rootpassword \
  -e MYSQL_DATABASE=urlshrtenerdb \
  -e MYSQL_USER=appuser \
  -e MYSQL_PASSWORD=apppass123 \
  -p 3306:3306 -v mysql_data:/var/lib/mysql mysql:8.0
```

Start the API:

```sh
./mvnw spring-boot:run
```

Register, sign in, and shorten a link:

```sh
curl -H 'Content-Type: application/json' \
  -d '{"username":"ada","email":"ada@example.com","password":"change-me"}' \
  http://localhost:8080/api/auth/public/register

curl -H 'Content-Type: application/json' \
  -d '{"username":"ada","password":"change-me"}' \
  http://localhost:8080/api/auth/public/login

curl -H 'Authorization: Bearer <token>' -H 'Content-Type: application/json' \
  -d '{"originalUrl":"https://example.com/a/very/long/link"}' \
  http://localhost:8080/api/urls/short
```

Open `http://localhost:8080/<shortUrl>` in a browser to follow the short link.

## Commands

| Command | What it does |
| --- | --- |
| `./mvnw spring-boot:run` | Start the API on port `8080` |
| `./mvnw test` | Run the tests (needs MySQL running) |
| `./mvnw package` | Build the JAR into `target/` |
| `docker build -t url-shortener-mysql .` | Build the MySQL image described by `Dockerfile` |
| `kubectl apply -f k8s/` | Deploy MySQL to Kubernetes with its secret, service, and volume |
| `docker exec -it mysql-urlshrtener mysql -uappuser -papppass123 -D urlshrtenerdb` | Open a MySQL shell in the container |

## When something goes wrong

| You see | It means |
| --- | --- |
| `release version 25 not supported` | Install Java 25 and point `JAVA_HOME` at it |
| `Communications link failure` | MySQL isn't running on `localhost:3306`; start the container from Quick start |
| `Access denied for user 'appuser'` | The MySQL user or password differs from `application.yaml` |
| `401 Unauthorized` or `403 Forbidden` on `/api/urls/...` | Send `Authorization: Bearer <token>` from the login response; tokens last 2 days |
| `500` when opening a short URL | The short code doesn't exist; check it in `GET /api/urls/myurls` |
| `Port 8080 was already in use` | Another process is using the port; stop it or set `server.port` |

## Develop

| Path | What |
| --- | --- |
| `src/main/java/com/url/shortener/controller/` | Auth, URL management, and redirect endpoints |
| `src/main/java/com/url/shortener/service/` | Short URL generation, click tracking, and user sign-in |
| `src/main/java/com/url/shortener/security/` | Security rules and the JWT filter and utilities |
| `src/main/java/com/url/shortener/models/` | JPA entities: `User`, `UrlMapping`, `ClickEvent` |
| `src/main/resources/application.yaml` | Database, JWT, and security path settings |
| `src/main/resources/important.txt` | MySQL container commands and sample users for testing |
| `Dockerfile` | MySQL 8 image with the application's database and user |
| `k8s/` | Kubernetes manifests for MySQL |
| `.github/workflows/ci.yml` | CI: builds and tests every push to `main` and every pull request, with MySQL as a service |
| `docs/url-shortener.md` | Scope, architecture, API, and data model |
| `docs/development-plan.md` | Known issues and planned steps |

`application.yaml` sets the database URL and credentials, the JWT secret and
expiry (`security.jwt`), and which paths are public (`security.matchers`).
