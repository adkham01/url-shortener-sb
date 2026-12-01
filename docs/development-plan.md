# URL Shortener: development plan

Status: The core API works: registration, sign-in, short URL creation,
redirects, and click analytics. A CI workflow builds and tests every push
to `main` and every pull request. Step 1, security fixes, is next.

Date: 2026-12-01.

This plan lists the known issues in the current code and the steps to fix them
and grow the API. The [project guide](url-shortener.md) describes how the
application works today. The step sizes are relative, not time estimates.

## Table of contents

- [1. Known issues](#1-known-issues)
- [2. Development plan](#2-development-plan)
- [3. Decisions and open questions](#3-decisions-and-open-questions)
- [4. Later work](#4-later-work)

## 1. Known issues

| Issue | Where | Suggested fix | Step |
| --- | --- | --- | --- |
| `GET /api/urls/analytics/{shortUrl}` returns any link's clicks to any signed-in user | `UrlMappingController.getUrlAnalytics`, `UrlMappingService.getClickEventsByDate` | Look the URL up by short code and user, and return `404` otherwise | 1 |
| `originalUrl` isn't validated, so any string, including `javascript:` links, can be stored and redirected to | `UrlMappingController.createShortUrl` | Accept only `http` and `https` URLs; return `400` otherwise | 1 |
| `application.yaml` commits the database password and JWT secret, and `Dockerfile` and `k8s/mysql-secret.yaml` commit MySQL passwords | `src/main/resources/application.yaml`, `Dockerfile`, `k8s/` | Read them from environment variables, keep real values out of git, and change any value used outside local development | 2 |
| `./mvnw test` needs a running MySQL with the app's credentials | `UrlShortenerSbApplicationTests` | Run tests against H2 or Testcontainers MySQL | 2 |
| An unknown short code throws `RuntimeException`, so redirects and analytics return `500` instead of `404` | `UrlMappingService` | Add a not-found exception and map it to `404` with `@RestControllerAdvice` | 3 |
| Registration doesn't check for an existing username or email | `AuthController`, `UserService.registerUser` | Add unique constraints and return `409` for duplicates | 3 |
| Short codes come from `java.util.Random` with no collision check | `UrlMappingService.generateShortUrl` | Make `shortUrl` unique, use `SecureRandom`, and retry on a collision | 3 |
| `clickCount` is read, incremented, and saved, so concurrent redirects can lose clicks | `UrlMappingService.findByShortUrl` | Increment it with a single update query | 3 |
| The analytics endpoints use different date formats | `UrlMappingController` | Use ISO dates such as `2026-11-01` for both, as `totalClicks` does | 4 |
| The `role` list in `RegisterRequest` is ignored; every user becomes `ROLE_USER` | `AuthController.registerUser` | Remove the field | 4 |
| `POST /api/urls/test` is a leftover debugging endpoint | `UrlMappingController.test` | Remove it | 4 |
| `POST /api/urls/short` reads a `Map<String, String>` body | `UrlMappingController.createShortUrl` | Use a request DTO with `@Valid` | 4 |
| The Docker and Kubernetes files cover MySQL only | `Dockerfile`, `k8s/` | Add a Dockerfile and a Deployment for the API | 6 |
| `k8s/mysql-secret.yaml` and `k8s/mysql-svc.yaml` were exported from a cluster and include `uid`, `resourceVersion`, and `clusterIP` | `k8s/` | Remove the generated fields so the manifests apply to a new cluster | 6 |

## 2. Development plan

| Step | Delivers | Done when | Size |
| --- | --- | --- | --- |
| 1. Security fixes | Owner check on analytics; only `http` and `https` URLs accepted | A user gets `404` for another user's link analytics, and `javascript:` URLs are rejected with `400` | S |
| 2. Configuration and test database | Secrets from environment variables; tests without a local MySQL; CI without the MySQL service | `git grep` finds no passwords or secrets, and `./mvnw test` passes on a machine without MySQL and in CI | S |
| 3. Error handling and data integrity | `404` for unknown codes, `409` for duplicate users, unique `SecureRandom` codes, atomic click counts | No endpoint returns `500` for bad input, and concurrent redirects count every click | M |
| 4. Cleanup | One date format, request DTO, no `role` field, no `/api/urls/test` | The API section of the project guide has no special cases or debugging endpoints | S |
| 5. Tests | Service unit tests and `@WebMvcTest` controller tests | Every endpoint has passing tests, including auth failures and validation errors | M |
| 6. Container workflow | Dockerfile for the API, Docker Compose with MySQL, clean `k8s/` manifests with an API Deployment | `docker compose up` starts the API and database, and `kubectl apply -f k8s/` works on a new cluster | M |
| 7. Manage links | `DELETE` and `PATCH /api/urls/{shortUrl}` for the owner; pagination for `GET /api/urls/myurls` | A user can change, remove, and page through their own links | M |
| 8. Custom codes and expiry | Optional custom short code and expiry date on create | A user picks a free code, and an expired link returns `410 Gone` | M |

Dependencies: step 5 is easier after step 2, because tests need their own
database. Step 6 uses the environment variables from step 2. Step 8 relies on
the unique short codes from step 3. Steps 7 and 8 are independent of each
other.

## 3. Decisions and open questions

| Question | Current proposal | Needed by |
| --- | --- | --- |
| Configuration format | Spring placeholders such as `${DB_PASSWORD}` and `${JWT_SECRET}`, with local values in an ignored `application-local.yaml` | Step 2 |
| Test database | Testcontainers MySQL, so tests match production; H2 is faster but differs in SQL | Step 2 |
| Redirect status | Switch from `301` to `302`: browsers cache `301`, so repeat visits aren't counted | Step 3 |
| Pagination style | `page` and `size` query parameters with a maximum page size, using Spring Data `Pageable` | Step 7 |
| Custom code rules | Letters, digits, and `-`, 4 to 32 characters, with reserved words such as `api` blocked | Step 8 |

## 4. Later work

- A web frontend for signing in, creating links, and viewing click charts.
- Rate limiting on sign-in, registration, and link creation.
- OpenAPI documentation with springdoc.
- Flyway migrations instead of `ddl-auto: update`.
- More click details, such as referrer, country, or device.
