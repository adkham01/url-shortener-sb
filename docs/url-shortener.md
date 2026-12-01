# URL Shortener: project guide

Status: Working API. Registration, sign-in, short URL creation, redirects, and
click analytics work. Known issues and next steps are in the
[development plan](development-plan.md).

Date: 2026-12-01.

The application is a link shortener with analytics, similar in spirit to
Bitly. A registered user creates short codes for long URLs; anyone who opens a
short code is redirected, and each visit is recorded so the owner can see
clicks per day.

The stack is Spring Boot 4.1 on Java 25, with Spring Web MVC, Spring Data JPA,
Spring Security, JJWT 0.13 for JSON Web Tokens, Lombok, and MySQL 8. Maven
builds it. MySQL can run in Docker or Kubernetes using the files in this
repository.

## Table of contents

- [1. Scope](#1-scope)
- [2. Where the application sits](#2-where-the-application-sits)
- [3. User flows and API](#3-user-flows-and-api)
- [4. Data model](#4-data-model)
- [5. Known issues and next steps](#5-known-issues-and-next-steps)

## 1. Scope

The application:

- Registers users and signs them in with a JWT.
- Creates an 8-character random short code for a URL, owned by the signed-in
  user.
- Lists the signed-in user's short URLs with their click counts.
- Redirects anyone who opens `/{shortUrl}` to the original URL with a `301`,
  and records the click.
- Reports clicks per day for one short URL, and total clicks per day across
  all of a user's URLs.

It does not include a frontend, custom short codes, link expiry, editing or
deleting links, or rate limiting.

## 2. Where the application sits

- The Spring Boot API runs on port `8080` and is the whole application.
- Public paths: `/api/auth/**` (set by `security.matchers.authPattern`),
  `/{shortUrl}` redirects, and `OPTIONS` requests. `/api/urls/**` (set by
  `security.matchers.urls`) and everything else need a valid JWT.
- Sign-in uses Spring's `AuthenticationManager` with users from the `users`
  table and BCrypt password hashes. On success, `JwtUtils` issues an HMAC-signed
  token with the username and a `roles` claim. Tokens expire after
  `security.jwt.expiration` milliseconds, 2 days by default.
- `JwtAuthenticationFilter` reads `Authorization: Bearer <token>` on every
  request and sets the authenticated user. Sessions aren't used.
- URL endpoints use `@PreAuthorize("hasRole('USER')")`; new users get
  `ROLE_USER`.
- MySQL holds the data. `ddl-auto: update` creates and updates the tables on
  startup.
- `Dockerfile` builds a MySQL 8 image with the `urlshrtenerdb` database and
  `appuser` user; it doesn't package the Java application. `k8s/` runs the same
  MySQL in Kubernetes with a secret, a NodePort service on port `30684`, and a
  1 GiB `hostPath` volume.

| Component | Output |
| --- | --- |
| API | `target/url-shortener-sb-0.0.1-SNAPSHOT.jar` from `./mvnw package` |
| Database | MySQL database `urlshrtenerdb` on `localhost:3306` |

## 3. User flows and API

| User | Flow | Main behavior |
| --- | --- | --- |
| Visitor | Register | `POST /api/auth/public/register` with username, email, and password |
| User | Sign in | `POST /api/auth/public/login` returns `{"token": "..."}` |
| User | Shorten a link | `POST /api/urls/short` with `{"originalUrl": "..."}` |
| User | See links | `GET /api/urls/myurls` |
| User | See analytics | Per-link and per-day click reports |
| Anyone | Follow a short link | `GET /{shortUrl}` redirects and records a click |

| Method and path | Auth | What it does |
| --- | --- | --- |
| `POST /api/auth/public/register` | None | Creates a user with `ROLE_USER` |
| `POST /api/auth/public/login` | None | Returns a JWT |
| `POST /api/urls/short` | JWT | Creates a short URL; returns its id, code, original URL, clicks, date, and owner |
| `GET /api/urls/myurls` | JWT | Lists the user's short URLs |
| `GET /api/urls/analytics/{shortUrl}?startDate=&endDate=` | JWT | Clicks per day for one short URL; dates are ISO date-times such as `2026-11-01T00:00:00` |
| `GET /api/urls/totalClicks?startDate=&endDate=` | JWT | Clicks per day across all the user's URLs; dates are ISO dates such as `2026-11-01` |
| `POST /api/urls/test` | JWT | Echoes the `test` field; for debugging |
| `GET /{shortUrl}` | None | `301` redirect to the original URL |

## 4. Data model

| Entity | Fields | Notes |
| --- | --- | --- |
| `User` (table `users`) | `id`, `username`, `email`, `password` (BCrypt), `role` | Default role `ROLE_USER` |
| `UrlMapping` | `id`, `originalUrl`, `shortUrl`, `clickCount`, `createdDate` | Belongs to one user; has many click events |
| `ClickEvent` | `id`, `clickDate` | Belongs to one URL mapping; one row per redirect |

## 5. Known issues and next steps

The [development plan](development-plan.md) lists the known issues and the
steps planned to fix them and extend the API.
