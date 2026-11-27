# 💸 Subscription Alert

A small, self-hosted personal finance app. Use it to track **subscriptions** (monthly or yearly), **income**, and
**fixed bills** such as rent, electricity, and internet. It groups everything into **categories**, calculates **how much
money is left each month**, and alerts you about upcoming payments with **red highlighting**, a dashboard alert banner,
in-app notifications, and optional e-mail reminders.

- [Features](#features)
- [Tech stack](#tech-stack)
- [Architecture](#architecture)
- [How the calculations work](#how-the-calculations-work)
- [Quick start (self-hosting with Docker)](#quick-start-self-hosting-with-docker)
- [Configuration reference](#configuration-reference)
- [HTTPS options](#https-options)
- [Backups, restores and upgrades](#backups-restores-and-upgrades)
- [Local development](#local-development)
- [Testing](#testing)
- [REST API](#rest-api)
- [Project layout](#project-layout)
- [Security notes](#security-notes)
- [Troubleshooting](#troubleshooting)

---

## Features

| Area | What you get |
|---|---|
| **Subscriptions** | Name, price, **monthly or yearly** billing, renewal (first payment) date, optional **expiration date**, category, website, notes, and pause/active status. Click **Name**, **Amount**, or **Next payment** to sort; click again to reverse the order. Entries without a next payment stay at the bottom. |
| **Income & bills** | Salary and other income, plus rent, electricity, internet, insurance, and similar bills. All entries share the same monthly/yearly model and sortable table columns as Subscriptions. |
| **Categories** | Nine defaults (Salary, Housing, Utilities, Internet & Phone, Streaming, Software, Transport, Insurance, and Other). You can add, rename, recolor, or delete categories. Entries from a deleted category become *Uncategorised*. |
| **Money left** | Two numbers each month: **cash flow**, meaning what is actually charged this month, and **budget**, meaning the average month with yearly costs ÷ 12. |
| **Category breakdown** | For each category, shows what is charged this month and the monthly average. |
| **Red alerts** | Upcoming payments are color-coded: **amber** in the warning window, **light red** in the danger window, and **strong red** in the critical window. Every color also has an icon and text, such as "Due today" or "In 2 days". |
| **Alert banner** | The dashboard shows a message such as "⚠ 2 payments due within 7 days totalling €65.99. 1 due today!" |
| **Notifications** | A background job creates reminders for payments in the danger window and for subscriptions that will expire soon. The 🔔 badge shows the unread count. |
| **E-mail reminders** | Optional. Uses any SMTP server, retries failed sends up to 5 times, and never sends the same reminder twice. |
| **Calendar** | Shows that month's balance and groups entries into **Income**, **Bill**, and **Subscription**, in that order. Past income is marked **Received** and past expenses are marked **Paid**. |
| **Hide salary** | A header button replaces income, salary, and money-left amounts with dots. The choice is remembered in the browser. |
| **Settings** | Currency, time zone, alert thresholds, e-mail address, and password change. |
| **Self-hosted** | Run it with one `docker compose up`. Caddy handles automatic HTTPS, PostgreSQL stores the data, and backup/restore scripts are included. |

## Tech stack

| Layer | Technology |
|---|---|
| Language / runtime | **Kotlin 2.4** on **Java 25 (LTS)** |
| Backend framework | **Spring Boot 4.2** (Spring MVC, Spring Data JPA/Hibernate, Spring Security 7, Bean Validation, Actuator, Spring Mail, Jackson 3) |
| Database | **PostgreSQL 19**, with schema migrations managed by **Flyway** |
| Build | Gradle 9 (wrapper included) |
| Frontend | **React 19**, **TypeScript**, **Vite 8**, and React Router. Styling uses plain CSS, including dark mode. |
| Tests | JUnit 5, Spring MockMvc, and **Testcontainers** with a real PostgreSQL instance; Vitest, Testing Library, and jsdom |
| Lint | oxlint for the frontend |
| Deployment | Docker Compose, **Caddy 2** as the web server, reverse proxy, and automatic TLS provider, and the Eclipse Temurin 25 JRE |

## Architecture

```mermaid
flowchart LR
    B[Browser<br/>React SPA] -- HTTPS --> C[Caddy<br/>static files + TLS]
    C -- /api/*, /actuator/health --> K[Spring Boot backend<br/>Kotlin / Java 25]
    K -- JDBC --> P[(PostgreSQL 19)]
    K -. optional SMTP .-> M[Mail server]
    subgraph Docker Compose
      C
      K
      P
    end
```

The backend is a **modular monolith**. Each package owns its entity, repository, service, and controller:

| Package | Responsibility |
|---|---|
| `user` | Users, login/logout, session handling, settings, admin bootstrap, and default categories |
| `category` | Category CRUD, with duplicate names rejected regardless of letter case |
| `item` | Income, bills, and subscriptions. `PaymentSchedule` contains the pure date logic, and `Urgency` contains the color rules. |
| `forecast` | `ForecastCalculator`, which is pure and unit-tested, calculates monthly totals, category breakdowns, and upcoming payments. |
| `notification` | Scheduled reminder generation, e-mail delivery with retries, and the notifications API |
| `config`, `web` | Security, clock, configuration properties, and error handling with RFC 9457 `ProblemDetail` |

The calculation code (`PaymentSchedule`, `Urgency`, and `ForecastCalculator`) has no Spring or database dependencies. The
current date comes from an injected `Clock`, which makes the tests deterministic.

## How the calculations work

### Payment schedule

Each entry has a **start date** (the first payment or renewal date), a **billing cycle**, and an optional **expiration
date**.

- Payment *n* is calculated as `startDate + n × cycle`, always counting from the original start date. As a result, dates
  never drift. A subscription that starts on **Jan 31** is charged on Feb 28 (or Feb 29), Mar 31, Apr 30, and so on.
- A yearly entry that starts on **Feb 29** is charged on Feb 28 in non-leap years.
- The **expiration date is exclusive**: no payment is due on or after it. Use it when you cancelled a subscription or
  when a contract ends.
- A **paused** (inactive) entry is ignored by every calculation and alert.
- An entry whose start date is in the future does not count until that date.

### Money left each month: cash flow vs. budget

The dashboard shows two numbers because yearly subscriptions can make the monthly view misleading:

| View | How yearly entries are counted | Answers the question |
|---|---|---|
| **Cash flow** | Counted in full, but only in the month in which they are charged | "How much will really leave my account *this month*?" |
| **Budget** | Spread evenly as `amount ÷ 12`, rounded half-up to cents, and counted every month while the entry is active | "What does my lifestyle cost in an average month?" |

`left = income − bills − subscriptions`. A negative value is shown in red.

**Worked example** for November 2026. This exact scenario is covered by `ForecastCalculatorTest`.

| Entry | Type | Amount | Cycle |
|---|---|---|---|
| Salary | Income | 2,000.00 | monthly |
| Rent | Bill | 750.00 | monthly |
| Electricity | Bill | 100.00 | monthly |
| Internet | Bill | 50.00 | monthly |
| Streaming | Subscription | 50.00 | monthly |
| Cloud storage | Subscription | 120.00 | yearly, renews **Nov 28** |

| | Cash flow (Nov) | Budget (Nov) | Cash flow (Dec) |
|---|---|---|---|
| Income | 2,000 | 2,000 | 2,000 |
| Bills | 900 | 900 | 900 |
| Subscriptions | 50 + **120** = 170 | 50 + **10** = 60 | 50 |
| **Left** | **930** | **1,040** | **1,050** |

### Red alerts (urgency)

For each upcoming **expense**, the app counts the days until the next payment in **your** time zone. Income never shows
an urgency color.

| Days until payment | Urgency | Look | Default threshold |
|---|---|---|---|
| ≤ critical | `CRITICAL` | 🔴 strong red, for example "Due today" or "Due tomorrow" | 3 days |
| ≤ danger | `HIGH` | ⏰ light red | 7 days |
| ≤ warning | `WARNING` | ⚠ amber | 14 days |
| later | `NONE` | neutral | – |

You can change all three thresholds under **Settings**. They must satisfy `critical ≤ danger ≤ warning`. The dashboard alert
banner counts the `HIGH` and `CRITICAL` payments, which are the payments in the danger window.

### Notifications and e-mail

The reminder job runs once after startup and then according to `APP_REMINDER_CRON`, which is **hourly** by default. It
creates:

- **Upcoming payment** reminders for active expenses due within the **danger** window, for example "Netflix renews in 2 days
  (2026-11-23)".
- **Expiring** reminders for entries whose expiration date falls within the **warning** window.

Each reminder is unique for each *(entry, type, due date)* combination, so repeated job runs and restarts never create
duplicates. When e-mail is enabled in Settings and SMTP is configured on the server, the job also sends the reminder by
e-mail. A failed send is retried on the next run, up to 5 times, and is then marked `FAILED`.

## Quick start (self-hosting with Docker)

Requirements: a machine with **Docker** and the **Docker Compose plugin**. A small VPS, home server, Raspberry Pi 5, or NAS
is enough. Java and Node are **not** required on the server because the images build themselves.

```bash
git clone <this repo> subscription-alert && cd subscription-alert
cp .env.example .env
# Edit .env: at minimum set DB_PASSWORD, APP_ADMIN_PASSWORD, and SITE_ADDRESS
docker compose up -d --build
docker compose ps        # wait until backend is "healthy"
```

Open the site address and log in with `APP_ADMIN_USERNAME` / `APP_ADMIN_PASSWORD`. Change the password under
**Settings**, and set your **currency** and **time zone** there. The time zone controls what counts as "today" for alerts.

> The admin account is created **only when the database contains no users**. Changing `APP_ADMIN_PASSWORD` later has
> no effect; change the password in the app instead. The app has no public sign-up page.

### Trying it locally on plain HTTP

To try it on your own computer, set `SITE_ADDRESS=:80` (the default) and open <http://localhost>. Browsers accept secure
cookies on `localhost`. If you open the app from **another device over plain HTTP**, also set
`SESSION_COOKIE_SECURE=false`; otherwise the login cookie is not stored. Prefer one of the HTTPS options below instead.

## Configuration reference

All settings are environment variables in `.env`. `compose.yaml` reads this file and also passes it to the backend container, so every variable below reaches the app.

| Variable | Default | Description |
|---|---|---|
| `DB_PASSWORD` | – (**required**) | Password of the PostgreSQL user `subalert` |
| `APP_ADMIN_USERNAME` | `admin` | Initial user, created only on an empty database |
| `APP_ADMIN_PASSWORD` | – | Initial password, minimum 8 characters. If it is empty, no user is created and a warning is logged. If it is too short, the backend refuses to start. |
| `SITE_ADDRESS` | `:80` | Caddy site address: a domain for automatic HTTPS, an IP address, or `:80` |
| `CADDY_EXTRA_DIRECTIVES` | – | Extra directives inserted into the Caddy site block, for example `tls internal` |
| `HTTP_PORT` / `HTTPS_PORT` | `80` / `443` | Host ports published by Caddy |
| `APP_URL` | `http://localhost` | Public URL used in e-mail links |
| `SESSION_COOKIE_SECURE` | `true` | Sends the session cookie only over HTTPS |
| `SESSION_TIMEOUT` | `7d` | Session idle timeout |
| `APP_REMINDER_CRON` | `0 0 * * * *` | Spring cron expression (`sec min hour day month weekday`) for the reminder job. `-` disables it. |
| `TZ` | `Europe/Berlin` | Time zone of all containers (backend, PostgreSQL, and Caddy log timestamps) and of `APP_REMINDER_CRON`. Alert calculations use each user's time-zone setting. `docker compose logs --timestamps` always prints its own prefix in UTC. |
| `SPRING_MAIL_HOST` | – | SMTP host. When unset, e-mail is disabled. |
| `SPRING_MAIL_PORT` | – | SMTP port, usually `587` for STARTTLS |
| `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` | – | SMTP credentials. For Gmail, use an app password. |
| `MAIL_FROM` | – | Sender address. **E-mails are sent only when this value and `SPRING_MAIL_HOST` are both set.** |
| `MAIL_SMTP_AUTH` / `MAIL_STARTTLS` | `true` / `true` | SMTP authentication and STARTTLS flags |

Leave the `SPRING_MAIL_*` lines **commented out** when you do not use e-mail. Even an empty `SPRING_MAIL_HOST=` value turns
on Spring's mail auto-configuration. Mail health checks are disabled, so an SMTP outage never marks the app as unhealthy.

When running the backend outside Docker, these settings are also available: `DB_URL`, which defaults to
`jdbc:postgresql://localhost:5432/subscription_alert`, and `DB_USERNAME`.

## HTTPS options

| Scenario | `.env` |
|---|---|
| **Public domain** (VPS, or home server with ports 80/443 forwarded) | `SITE_ADDRESS=money.example.com`, `APP_URL=https://money.example.com`. Point the DNS A/AAAA record to the server. Caddy obtains and renews Let's Encrypt certificates automatically. |
| **LAN only / home network** | `SITE_ADDRESS=192.168.1.10` (or `subalert.lan`) and `CADDY_EXTRA_DIRECTIVES=tls internal`. Caddy issues a certificate from its own local CA. Trust it on your devices by importing `docker compose exec web cat /data/caddy/pki/authorities/local/root.crt`, or accept the browser warning once. |
| **Behind a VPN** (Tailscale, WireGuard) | Use the VPN hostname with `tls internal`, or terminate TLS through the VPN, for example with `tailscale serve`, and keep `SITE_ADDRESS=:80`. |
| **Behind another reverse proxy** (Traefik, nginx, Cloudflare Tunnel) | `SITE_ADDRESS=:80` and set `HTTP_PORT` to a free port. The outer proxy must send `X-Forwarded-Proto`. |

Caddy data, including certificates, is persisted in the `caddy-data` volume.

## Backups, restores and upgrades

All data is stored in the PostgreSQL volume `db-data`.

```bash
./scripts/backup.sh                 # -> backups/subalert-YYYYMMDD-HHMMSS.dump (keeps newest 14; KEEP=30 to change)
./scripts/backup.sh /mnt/nas/backup # custom target directory
./scripts/restore.sh backups/subalert-20261121-162945.dump   # asks for confirmation, replaces all data
```

`backup.sh` uses `pg_dump --format=custom`, which creates a consistent backup while the app is running. Copy the dumps to
another machine. To create a nightly backup, add this cron entry on the host:

```cron
0 3 * * * cd /opt/subscription-alert && ./scripts/backup.sh >> backups/backup.log 2>&1
```

On Windows hosts, run the scripts from Git Bash or WSL.

**Upgrading the app**

```bash
./scripts/backup.sh
git pull
docker compose up -d --build
```

Flyway applies new database migrations automatically at startup. Hibernate then validates the schema, and the backend
refuses to start if the schema does not match.

**Upgrading PostgreSQL to a new major version** (for example 19 → 20): back up, stop the stack, delete the volume with
`docker volume rm subscription-alert_db-data`, change the image tag, start the stack, and restore. Minor updates such as
`19.0` → `19.1` only require changing the tag.

## Local development

Requirements: **JDK 25**, **Node 22.12+** (developed with Node 26), and **Docker**. Testcontainers uses Docker to start PostgreSQL automatically.

```bash
# Terminal 1 – backend on :8080 with a throw-away PostgreSQL container
cd backend
./gradlew bootTestRun            # Windows: .\gradlew.bat bootTestRun
```

`bootTestRun` starts `TestBackendApplication`. It starts PostgreSQL 19 through Testcontainers and enables the `dev` profile,
which creates the user **`admin` / `admin12345`**. No local database setup is required.

```bash
# Terminal 2 – frontend on :5173 with hot reload
cd frontend
npm install
npm run dev
```

Open <http://localhost:5173>. Vite proxies `/api` and `/actuator` to `localhost:8080`, so the browser uses a single origin,
just as it does in production behind Caddy.

To run the backend against your own PostgreSQL instance instead, use the following command:

```bash
DB_URL=jdbc:postgresql://localhost:5432/subalert DB_USERNAME=subalert DB_PASSWORD=secret \
APP_ADMIN_PASSWORD=admin12345 ./gradlew bootRun
```

## Testing

```bash
cd backend && ./gradlew test        # 40 tests – unit + integration with real PostgreSQL (needs Docker running)
cd frontend && npm test             # 24 tests – Vitest + Testing Library
cd frontend && npm run lint         # oxlint
cd frontend && npm run build        # type-check (tsc) + production build
```

The backend HTML report is generated at `backend/build/reports/tests/test/index.html`.

**Backend tests**

| Test | Covers |
|---|---|
| `PaymentScheduleTest` | Monthly and yearly occurrences, month-end clamping (Jan 31 → Feb 28/29), leap days, exclusive expiration, future start dates, paused entries, and ÷12 rounding |
| `UrgencyTest` | Threshold boundaries for each urgency level |
| `ForecastCalculatorTest` | Cash flow vs. budget, including the worked example above; category breakdown; upcoming payments; the alert summary; and expiring entries |
| `AuthApiTest` | 401 without a session, a public health endpoint, the CSRF double-submit check (login and authenticated mutations without a token → 403), the full login and logout flow, a wrong password, password change, and malformed JSON → 400 |
| `ItemApiTest` | CRUD, validation errors, kind filter, computed fields (`nextPaymentDate`, `urgency`, `monthlyEquivalent`), **isolation between users** (including categories), and deleting a category that is used by entries |
| `CategoryAndSettingsApiTest` | Default categories, duplicate names → 409, color validation, and settings validation (thresholds, time zone, currency, and e-mail) |
| `ForecastAndReminderApiTest` | Forecast and upcoming endpoints through HTTP, idempotent reminder generation, e-mail delivery, retries and `FAILED` after 5 attempts, and marking notifications as read |

Integration tests run against a **real PostgreSQL 19** container with a **fixed clock** (`2026-11-21T10:00Z`) and a
recording mailer, so results are deterministic and no e-mail is sent.

**Frontend tests**

| Test | Covers |
|---|---|
| `format.test.ts` | Month arithmetic, relative-day text, and currency formatting fallback |
| `client.test.ts` | CSRF cookie fetching and the header, ProblemDetail → `ApiError` with field errors, the 401 handler, and query parameters |
| `alerts.test.tsx` | Urgency badge colors and text, the alert banner (including "due today"), and payment-list highlighting |
| `ItemForm.test.tsx` | Creating a yearly subscription, local validation, server field errors, and editing or pre-filling entries |
| `App.test.tsx` | Login (wrong and correct password), dashboard totals, red rows, expiring entries, the unread badge, a negative balance in red, and hiding salary/money-left amounts |

## REST API

All endpoints are under `/api` and use JSON. Authentication uses a session cookie (`JSESSIONID`). Every non-GET request
must send the CSRF header `X-XSRF-TOKEN` with the same value as the `XSRF-TOKEN` cookie. Call `GET /api/auth/csrf`
first to obtain that cookie. Errors are returned as [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) Problem Details,
with an `errors` map for validation failures.

| Method & path | Description |
|---|---|
| `GET /api/auth/csrf` | Issues the `XSRF-TOKEN` cookie |
| `POST /api/auth/login` | `{username, password}` → `{id, username}` and starts a session |
| `POST /api/auth/logout` | Ends the session → `204` |
| `GET /api/auth/me` | Current user |
| `PUT /api/auth/password` | `{currentPassword, newPassword}` → `204` |
| `GET /api/settings` / `PUT /api/settings` | `{currency, timeZone, warningDays, dangerDays, criticalDays, email, emailNotifications}` |
| `GET /api/categories` | List categories |
| `POST /api/categories` / `PUT /api/categories/{id}` | `{name, color: "#rrggbb"}` |
| `DELETE /api/categories/{id}` | Delete a category; its entries become uncategorised |
| `GET /api/items[?kind=INCOME\|BILL\|SUBSCRIPTION]` | List entries with the computed fields `monthlyEquivalent`, `nextPaymentDate`, `daysUntilNextPayment`, `urgency`, and `expiresSoon` |
| `GET /api/items/{id}` | Single entry |
| `POST /api/items` / `PUT /api/items/{id}` | `{kind, name, amount, billingCycle: MONTHLY\|YEARLY, startDate, expirationDate?, categoryId?, active, notes?, url?}` |
| `DELETE /api/items/{id}` | Delete an entry |
| `GET /api/forecast[?month=YYYY-MM]` | `{month, cashFlow, budget, categories[], payments[]}` (defaults to the current month) |
| `GET /api/upcoming[?days=30]` | `{today, horizonDays, alert{count,total,withinDays}, payments[], expiring[]}`, with `days` from 0 to 366 |
| `GET /api/notifications` | `{unreadCount, notifications[]}` (newest 100) |
| `POST /api/notifications/{id}/read` | Mark one notification as read |
| `POST /api/notifications/read-all` | Mark all notifications as read → `204` |
| `GET /actuator/health` (+ `/liveness`, `/readiness`) | Public health check |

Example with `curl`:

```bash
curl -c jar -b jar https://money.example.com/api/auth/csrf
TOKEN=$(grep XSRF-TOKEN jar | cut -f7)
curl -c jar -b jar -H "X-XSRF-TOKEN: $TOKEN" -H 'Content-Type: application/json' \
     -d '{"username":"admin","password":"..."}' https://money.example.com/api/auth/login
curl -b jar -H "X-XSRF-TOKEN: $TOKEN" -H 'Content-Type: application/json' \
     -d '{"kind":"SUBSCRIPTION","name":"Netflix","amount":15.99,"billingCycle":"MONTHLY","startDate":"2026-11-23"}' \
     https://money.example.com/api/items
```

## Project layout

```text
.
├── compose.yaml            # db + backend + web (Caddy)
├── .env.example            # configuration template – copy to .env
├── scripts/                # backup.sh, restore.sh
├── backend/                # Kotlin / Spring Boot
│   ├── Dockerfile          # JDK 25 build → layered JRE 25 image, non-root, healthcheck
│   ├── build.gradle.kts
│   └── src/
│       ├── main/kotlin/dev/subalert/{user,category,item,forecast,notification,config,web}
│       ├── main/resources/application.yaml
│       ├── main/resources/db/migration/V1__init.sql
│       └── test/…          # unit + Testcontainers integration tests, TestBackendApplication (dev runner)
└── frontend/               # React / TypeScript / Vite
    ├── Dockerfile          # Node build → Caddy image serving dist/
    ├── Caddyfile           # static files, /api proxy, security headers, TLS
    └── src/
        ├── api/            # typed API client (CSRF, errors) + DTO types
        ├── components/     # Layout, AlertBanner, UrgencyBadge, PaymentList, ItemForm, …
        ├── pages/          # Dashboard, Items, Calendar, Categories, Notifications, Settings, Login
        └── lib/            # formatting, session context, useAsync
```

## Security notes

- **No public registration.** The admin account is created once through environment variables.
- Passwords are hashed with **bcrypt** through Spring's delegating password encoder.
- Sessions use `HttpOnly`, `SameSite=Strict`, and `Secure` cookies. Session IDs change at login, and sessions are stored in
  memory, so **a backend restart logs everyone out**.
- **CSRF protection** uses the double-submit cookie pattern (`XSRF-TOKEN` cookie + `X-XSRF-TOKEN` header).
- Every database query is scoped to the logged-in user, and other users' entries return `404`.
- Caddy sends a strict `Content-Security-Policy`, `X-Content-Type-Options`, and `Referrer-Policy`. API responses use
  `default-src 'none'`.
- The backend container runs as a non-root user. PostgreSQL is **not** exposed outside the Compose network, and only Caddy
  publishes ports.
- Keep `.env` private because it contains your passwords. It is listed in `.gitignore`.

## Troubleshooting

| Symptom | Fix |
|---|---|
| Login succeeds but you are immediately logged out, or you get 403 on save | You are using plain HTTP from a non-localhost address while `SESSION_COOKIE_SECURE=true`. Use HTTPS or set it to `false`. |
| "No user exists and APP_ADMIN_PASSWORD is not set" warning in the backend logs, and login is impossible | `APP_ADMIN_PASSWORD` was empty on the first start. Set it and run `docker compose up -d backend`. A password shorter than 8 characters stops startup with an explicit error. |
| Backend stays `unhealthy` | Run `docker compose logs backend`. The usual causes are a wrong `DB_PASSWORD` after the volume was already initialised, or a schema validation error. |
| E-mails are not sent | Set `SPRING_MAIL_HOST` **and** `MAIL_FROM`, enable e-mail in Settings with an address, and look for "e-mail" in the logs. The notification list shows "e-mail failed" for failed sends. |
| Alert says "Due today" too early or too late | Set your **time zone** in Settings. |
| Tests fail with "Could not find a valid Docker environment" | Start Docker Desktop or the Docker daemon. Backend integration tests need it. |
