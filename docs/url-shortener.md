# URL Shortener: project guide

Status: Working API, built to scale out. Registration, sign-in, random and
custom short codes, link expiry, editing and deleting links, redirects, and
click analytics work, with tests against real MySQL and Redis. Known issues
and next steps are in the [development plan](development-plan.md).

Date: 2026-12-01.

The application is a link shortener with analytics, similar in spirit to
Bitly. A registered user creates short codes for long URLs; anyone who opens a
short code is redirected, and each visit is recorded so the owner can see
clicks per day.

The stack is Spring Boot 4.1 on Java 25 with virtual threads, Spring Web MVC,
Spring Data JPA, Spring Security, JJWT 0.13 for JSON Web Tokens, Flyway, MySQL
8, Redis 7 as a cache, and springdoc for OpenAPI documentation. Maven builds it. It runs as containers with Docker
Compose or Kubernetes using the files in this repository.

## Table of contents

- [1. Scope](#1-scope)
- [2. Where the application sits](#2-where-the-application-sits)
- [3. User flows and API](#3-user-flows-and-api)
- [4. Data model](#4-data-model)
- [5. Known issues and next steps](#5-known-issues-and-next-steps)

## 1. Scope

The application:

- Registers users and signs them in with a JWT.
- Creates a short code for an `http` or `https` URL: 8 random characters, or a
  custom code of 4 to 32 characters. A link can have an expiry time.
- Lists the signed-in user's links, newest first, a page at a time.
- Lets the owner change a link's target or expiry, or delete it.
- Redirects anyone who opens `/{shortUrl}` with a `302`, and records the click.
- Reports clicks per day for one link, and total clicks per day across all of
  a user's links.
- Allows only a link's owner to see, change, delete, or analyse it.

It does not include a frontend, rate limiting, or user roles beyond
`ROLE_USER`.

## 2. Where the application sits

- The API serves requests on port `8080`. Health and Prometheus metrics are
  on a separate management port, `8081`, that isn't meant to be public.
- Public paths: `/api/auth/**`, `GET /{shortUrl}` redirects, the API
  documentation, and `OPTIONS` requests. `/api/urls/**` and everything else need a valid JWT; without one
  the API returns `401`.
- Sign-in checks the password with BCrypt against the `users` table. On
  success, `JwtUtils` issues an HMAC-signed token with the username, the user
  id (`uid`), and the roles. Tokens expire after 2 days by default.
- `JwtAuthenticationFilter` builds the signed-in user from the token's claims,
  so authenticated requests don't query the database for the user. Sessions
  aren't used.
- **Redirects** are the hot path. `LinkLookupService` reads the code from
  Redis and only goes to MySQL on a cache miss. Entries live for 1 hour and
  are evicted when a link is changed or deleted. If Redis is down, requests
  fall back to MySQL.
- **Clicks** don't slow redirects down. `ClickRecorder` adds each click to an
  in-memory buffer; every second it writes the buffer to MySQL as one batch
  insert and one atomic `click_count = click_count + n` update per link.
  Clicks still in the buffer are lost if a process is killed; a normal
  shutdown writes them first.
- **Analytics** are counted by MySQL with `GROUP BY` over the
  `(url_mapping_id, click_date)` index, so they never load individual clicks.
  Date ranges are limited to 366 days.
- springdoc generates the OpenAPI 3 document at `/v3/api-docs` and Swagger
  UI at `/swagger-ui.html`, both public. Setting `OPENAPI_ENABLED=false` turns
  both off.
- Errors are RFC 9457 problem details: `{"type", "title", "status", "detail",
  "instance"}`, with an `errors` object for validation failures.
- Flyway creates and updates the schema from `src/main/resources/db/migration`;
  Hibernate only validates it. A database created by the old `ddl-auto` setup
  is baselined at version 1 and gets only the newer migrations.
- Settings come from environment variables, with `.env` imported for local
  runs. Secrets have no defaults, and the API refuses to start without a
  `JWT_SECRET` of at least 32 bytes.

Because the API keeps no session state, any number of copies can run behind a
load balancer. The Kubernetes autoscaler runs 2 to 10 copies based on CPU.

| Component | Output |
| --- | --- |
| API | Image `url-shortener-sb:<git commit>` from `just build`, or the JAR from `mvn package` |
| Database | MySQL database `urlshrtenerdb`, port `3306` |
| Cache | Redis, port `6379`, 256 MB with least-recently-used eviction |

## 3. User flows and API

| User | Flow | Main behavior |
| --- | --- | --- |
| Visitor | Register | `POST /api/auth/public/register` with username, email, and password |
| User | Sign in | `POST /api/auth/public/login` returns `{"token": "..."}` |
| User | Shorten a link | `POST /api/urls/short` with `originalUrl`, and optionally `customCode` and `expiresAt` |
| User | See links | `GET /api/urls/myurls?page=0&size=20` |
| User | Change or remove a link | `PATCH` or `DELETE /api/urls/{shortUrl}` |
| User | See analytics | Per-link and per-user clicks per day |
| Anyone | Follow a short link | `GET /{shortUrl}` redirects and records a click |

| Method and path | Auth | What it does |
| --- | --- | --- |
| `POST /api/auth/public/register` | None | Creates a user; `201` with id, username, and email; `409` if the username or email is taken |
| `POST /api/auth/public/login` | None | Returns a JWT; `401` for wrong credentials |
| `POST /api/urls/short` | JWT | Creates a link; `201` with its id, code, URL, clicks, dates, and owner. `400` for a non-http URL or a reserved code, `409` for a taken custom code |
| `GET /api/urls/myurls?page=&size=` | JWT | The user's links, newest first; `size` is at most 100 |
| `GET /api/urls/{shortUrl}` | JWT, owner | One link |
| `PATCH /api/urls/{shortUrl}` | JWT, owner | Changes `originalUrl` and/or `expiresAt` |
| `DELETE /api/urls/{shortUrl}` | JWT, owner | Deletes the link and its clicks; `204` |
| `GET /api/urls/analytics/{shortUrl}?startDate=&endDate=` | JWT, owner | `[{"clickDate", "count"}]` per day; ISO dates such as `2026-11-01` |
| `GET /api/urls/totalClicks?startDate=&endDate=` | JWT | `{"2026-11-01": 12, ...}` across all the user's links |
| `GET /{shortUrl}` | None | `302` to the original URL; `404` if unknown, `410` if expired |
| `GET /v3/api-docs` | None | The OpenAPI 3 document; Swagger UI is at `/swagger-ui.html` |

Another user's link returns `404`, not `403`, so codes can't be probed.

Example create body:

```json
{
  "originalUrl": "https://example.com/a/very/long/link",
  "customCode": "spring-sale",
  "expiresAt": "2026-12-31T23:59:59"
}
```

## 4. Data model

The Flyway migrations in `src/main/resources/db/migration` create these tables:

| Table | Columns | Notes |
| --- | --- | --- |
| `users` | `id`, `username` (unique), `email` (unique), `password` (BCrypt), `role` | Default role `ROLE_USER` |
| `url_mapping` | `id`, `original_url` (up to 2048), `short_url` (unique, case-sensitive), `click_count`, `created_date`, `expires_at`, `user_id` | Indexed by `(user_id, created_date)` for the link list |
| `click_event` | `id`, `click_date`, `url_mapping_id` | One row per redirect; indexed by `(url_mapping_id, click_date)` for analytics |

## 5. Known issues and next steps

The [development plan](development-plan.md) lists the known issues and the
steps planned to fix them and extend the API.
