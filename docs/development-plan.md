# URL Shortener: development plan

Status: Steps 1 to 8 and the OpenAPI documentation are done. The API is secure, tested against real MySQL
and Redis, runs as containers, and scales out behind a load balancer. Step 9,
rate limiting, is next.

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
| The old database password and JWT secret are still in git history, in `application.yaml`, `Dockerfile`, `k8s/mysql-secret.yaml`, and `important.txt` | Git history | Treat those values as public: don't use them anywhere, and use the random ones from `just env` | Now |
| Sign-in and registration have no rate limit, so passwords can be guessed quickly | `AuthController` | Limit attempts per IP and per username, shared through Redis | 9 |
| Clicks waiting in the in-memory buffer (up to 1 second) are lost if a process is killed | `ClickRecorder` | Send clicks to a durable queue such as Redis Streams or Kafka | 10 |
| `click_event` grows by one row per redirect forever | `click_event` table | Keep a daily-counts table and delete or archive raw clicks after a retention period | 10 |
| `user_id` and `url_mapping_id` allow `NULL` in SQL, because MySQL can't change a column used by a foreign key; the entities require them | `V2` migration | Recreate the foreign keys with known names in a later migration | 11 |
| Redirects and expiry use the server's local time | `RedirectController`, `ClickRecorder` | Store and compare times in UTC | 11 |

## 2. Development plan

| Step | Delivers | Done when | Size |
| --- | --- | --- | --- |
| 1. Security fixes ✅ | Owner checks on every link endpoint; only `http` and `https` URLs | Another user's link returns `404`, and `javascript:` URLs return `400` | S |
| 2. Configuration and tests ✅ | Secrets from `.env` or environment variables; Testcontainers; CI without a database service | No secret in the code, and `mvn verify` passes in CI | S |
| 3. Errors and data integrity ✅ | Problem-detail errors; `404`, `409`, `410`; unique `SecureRandom` codes with retry; atomic click counts; Flyway migrations | No endpoint returns `500` for bad input | M |
| 4. Cleanup ✅ | ISO dates for both analytics endpoints; request DTOs with validation; no `role` field or `/api/urls/test` | The API has no special cases or debugging endpoints | S |
| 5. Tests ✅ | 12 integration tests and 14 unit tests | Every endpoint is tested, including auth failures and validation | M |
| 6. Containers ✅ | API image, Docker Compose, `justfile`, Kubernetes manifests with probes and an autoscaler | `just up` starts everything, and `just k8s-up` deploys to a cluster | M |
| 7. Manage links ✅ | `GET`, `PATCH`, and `DELETE /api/urls/{shortUrl}`; paginated `myurls` | A user can change, remove, and page through their links | M |
| 8. Scale ✅ | Redis redirect cache, buffered batch click writes, SQL analytics, indexes, `302` redirects, virtual threads | A redirect costs one cache read and no database write | M |
| OpenAPI documentation ✅ | springdoc with Swagger UI, JWT **Authorize**, summaries, examples, and response codes | `/swagger-ui.html` lists every endpoint and can call protected ones | S |
| 9. Rate limiting | Limits on sign-in, registration, and link creation | Repeated failed sign-ins return `429` | S |
| 10. Durable click pipeline | Clicks through a queue; daily counts table; raw click retention | No clicks are lost on a crash, and analytics read daily counts | L |
| 11. Schema and time cleanup | Named foreign keys with `NOT NULL`; UTC timestamps | The schema matches the entities exactly | S |

Dependencies: step 9 uses Redis from step 8. Step 10 replaces the buffer in
`ClickRecorder` from step 8.

## 3. Decisions and open questions

| Question | Decision or proposal | Needed by |
| --- | --- | --- |
| Configuration | Decided: environment variables, with `.env` imported for local runs and created by `just env` | Done |
| Test database | Decided: Testcontainers with MySQL and Redis, so tests match production | Done |
| Redirect status | Decided: `302` with `Cache-Control: no-store`, so every visit is counted | Done |
| Image tags | Decided: the git commit, `-dirty` for uncommitted changes | Done |
| Custom code rules | Decided: 4 to 32 letters, digits, `_`, and `-`, case-sensitive; words such as `api` are reserved | Done |
| Rate limit store | Proposal: Bucket4j with Redis, so limits hold across instances | Step 9 |
| API documentation in production | Proposal: keep it on for now; set `OPENAPI_ENABLED=false` if the API shouldn't advertise itself | Before a public launch |
| Click queue | Proposal: Redis Streams, since Redis is already running; Kafka only at much larger scale | Step 10 |

## 4. Later work

- A web frontend for signing in, creating links, and viewing click charts.
- More click details, such as referrer, country, or device.
- QR codes for short links.
- Publishing the image to a registry from CI.
