# CAR-HMS

CAR-HMS is a hiking management system for the Cairn club. It manages hiker profiles, hikes, registrations and waiting lists.

The backend uses Kotlin and Spring Boot, with an Angular frontend.

## Run with Docker

Install and start Docker Desktop (or Docker Engine with Compose). From the repository root:

```sh
docker compose up --build
```

Compose starts PostgreSQL, the backend, the Angular frontend and Mailpit for local email testing. Demo accounts, invitation codes and two sample hikes are created on the first run.

| Service | Address |
| --- | --- |
| Web application | http://localhost:4200 |
| Backend API | http://localhost:8080 |
| Backend health | http://localhost:8080/actuator/health |
| Mailpit inbox | http://localhost:8025 |

Database and SMTP ports are only available inside the Compose network. PostgreSQL data and captured emails are kept in named volumes, so stopping the stack does not erase them.

```sh
docker compose down
```

The defaults are for local testing with fictional data. Copy `.env.example` to `.env` if you need to change the ports, demo settings or database password. Set the database password before creating the database for the first time. Open the web application at http://localhost:4200. Port 8080 is the API, not the website; opening its root directly returns 401. Use the demo accounts below to log in.

## Repository structure

The domain structure is in [`src/main/kotlin/domain`](src/main/kotlin/domain). Application interfaces and request DTOs are under `application`. The test fixtures and Cucumber steps are in [`src/test/kotlin/contracts`](src/test/kotlin/contracts).

## Application commands

The interfaces are in [`application/usecases`](src/main/kotlin/application/usecases). Implementations are in `application/usecases/implementation`. The `CarHmsFacade` application class delegates to command handlers and subdomain facades. All listed commands are implemented. The first test run is preserved from before implementation started.

| Use case | Commands |
| --- | --- |
| Register Hiker | `registerHiker` |
| Update Hiker | `updateHiker`, `changeMembershipStatus`, `recordOrganizerCertification` |
| Sign Up for Hike | `signUpForHike` |
| Cancel Sign Up | `cancelSignUp` |
| Create Hike | `createHike` |
| Cancel Hike | `cancelHike` |
| Close Hike | `closeHike` |
| Send Hike Reminder | `sendHikeReminder` |
| Browse Hike | `browseHike` |

Request DTOs are in [`application/dtos/queries`](src/main/kotlin/application/dtos/queries). IDs use `UUID`, and dates without a time use `LocalDate`. A successful registration returns the new hiker ID. Signing up for a hike returns the registration ID, whether the registration is confirmed or on the waiting list.

Hiker and administrator IDs used to identify the caller must come from the authenticated session, not an unchecked client value. Membership changes and organizer certification require an administrator. For a minor, `waiverAccepted` refers to the legal guardian's acceptance, and `legalGuardianName` must be provided.

Levels and membership status are request strings that the command implementation must validate. Skill levels are `BEGINNER`, `INTERMEDIATE`, `ADVANCED` and `EXPERT`. Membership status is `ACTIVE`, `EXPIRED` or `SUSPENDED`. Organizer levels use trail difficulty: `EASY`, `MODERATE`, `DIFFICULT` and `VERY_DIFFICULT`.

## Running the contracts

Install JDK 21, then run:

```sh
./gradlew test
```

The wrapper downloads Gradle on the first run. If your terminal uses another Java version, set `JAVA_HOME` to JDK 21. On macOS:

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew test
```

The 12 feature files in [`src/test/resources/contracts`](src/test/resources/contracts) contain 193 scenarios, including outline examples. The contract tests use a fixed clock and in-memory stubs. They do not connect to a database, send real email or call NCC or weather services.

`closeExpiredHikes(now)` and `sendRemindersForTomorrow(now)` process batches for an authorized system task and return summaries. Their `now` argument is an `Instant`; when omitted, it comes from the injected clock. The individual `closeHike` and `sendHikeReminder` commands remain available.

Scheduled tasks use Ottawa calendar dates. Repeated closure creates no duplicate history, and repeated reminders do not create duplicate sent or pending notifications.

Reports are written to `build/reports/cucumber/contracts.html` and `build/reports/tests/test/index.html`.

The **Domain contracts** workflow runs manually from the repository's Actions tab. It has a 15-minute timeout and saves the test reports even when tests fail. See [test progress](docs/testing.md) for the recorded runs.

## Working in the repository

The `main` branch holds the shared version of the project. Changes are made on separate branches and checked before merging.

To get a local copy:

```sh
git clone https://github.com/thejosht/CAR-HMS.git
cd CAR-HMS
```

## Running the frontend during development

With the backend listening on port 8080, install Node.js 24 and run:

```sh
cd frontend
npm ci
npm start
```

Open http://localhost:4200. The development proxy forwards API requests to the backend. Run `npm test -- --watch=false` to check the frontend tests.

## Running the backend without Compose

For local development without Compose, the backend needs JDK 21 and PostgreSQL. Set up a local database named `carhms` with a user named `carhms` and set its password in the environment. For example, with Docker running:

```sh
export CARHMS_DB_PASSWORD='<your-local-password>'
docker run -d --name carhms-db -p 127.0.0.1:5432:5432 \
  -e POSTGRES_DB=carhms -e POSTGRES_USER=carhms \
  -e POSTGRES_PASSWORD="$CARHMS_DB_PASSWORD" -v carhms-db:/var/lib/postgresql/data postgres:16
./gradlew bootRun
```

Use `CARHMS_DB_URL` and `CARHMS_DB_USER` if your database uses a different address or user. Flyway creates the tables on the first start. The server listens on `http://localhost:8080`; `/actuator/health` reports its status. Build the executable JAR with `./gradlew bootJar`.

The Spring configuration and JDBC repositories are under `infrastructure`. Each command that writes records should run inside `CommandTransactions.write` so related changes commit together. The transaction locks other writes until it finishes, which prevents two requests from taking the last place at once. Domain events are saved in the same transaction. Application and domain code still use their own interfaces.

The business API is enabled by default. It uses PostgreSQL, NCC trail data, Open-Meteo and SMTP. Test stubs remain under `src/test`.

### Trail data and weather

The catalog is a local copy of [NCC Paths and Trails](https://ncc-hub-ncc-ccn.hub.arcgis.com/datasets/c0b7abc0c9a74a0285807ea257ae4e00_1/about), downloaded December 7, 2026. It contains 669 named NCC trail segments with hiking permitted and known difficulty, season and coordinates. Source IDs distinguish segments with the same name. The meeting point is the first published coordinate of the selected segment, not necessarily a parking lot.

The NCC layer specifies seasons rather than exact dates. For scheduling, summer means May 1 through November 30, winter means December 1 through April 30, and year-round trails have no seasonal restriction. Check [current NCC closures](https://ncc-ccn.gc.ca/closures) before a real outing. These dates are planning assumptions, not live access conditions.

Refresh the catalog with `python3 scripts/refresh-ncc-trails.py` (requires curl), then rebuild. Contains information from the NCC licensed under the [Open Government Licence – Canada](https://open.canada.ca/en/open-government-licence-canada/).

Weather forecasts come from [Open-Meteo](https://open-meteo.com/en/docs) using the trail's saved coordinates. If a forecast cannot be obtained, reminders contain no weather warning. Set `CARHMS_WEATHER_URL` to an invalid address to test an outage.

### Email

For local testing, start [Mailpit](https://mailpit.axllent.org/docs/) with Docker:

```sh
docker run --rm -p 127.0.0.1:1025:1025 -p 127.0.0.1:8025:8025 axllent/mailpit:v1.34.1
```

View captured messages at http://localhost:8025. The backend sends via SMTP at localhost:1025. Mailpit keeps the messages in its local inbox rather than sending them to real addresses. The application saves failed deliveries as pending, so a mail outage does not undo a signup or cancellation. The scheduler retries pending emails and discards ones that are no longer relevant.

To use another SMTP server, configure `CARHMS_SMTP_HOST`, `CARHMS_SMTP_PORT`, `CARHMS_SMTP_FROM`, `CARHMS_SMTP_USERNAME`, `CARHMS_SMTP_PASSWORD` and `CARHMS_SMTP_STARTTLS=true` for authenticated SMTP. Keep credentials out of the repository.

### Demo accounts

For local testing, set `CARHMS_DEMO_MODE=true` before starting the backend. This creates the following fictional accounts if they do not already exist.

| Role | Email | Password |
| --- | --- | --- |
| Administrator | admin@example.test | CairnDemoAdmin26! |
| Organizer | organizer@example.test | CairnDemoOrganizer26! |
| Hiker | hiker@example.test | CairnDemoHiker26! |

Invitation codes: `CAIRN-DEMO-01`, `CAIRN-DEMO-02` and `CAIRN-DEMO-03`. Each code can be used once. The demo organizer has an active membership and a valid certification. Restarting does not reset used invitations or changed accounts.

On an empty demo database, the app caches the NCC trail catalog and creates two sample hikes using the demo organizer. Existing hikes are left unchanged. Demo mode is off by default. Use a separate demo database with fictional data only; do not deploy these accounts or codes to a public service. Passwords are stored as salted PBKDF2 hashes. Sessions expire after 30 minutes of inactivity. Set `CARHMS_SECURE_COOKIES=true` when serving the app over HTTPS. The API uses session cookies and CSRF protection as described in the [API guide](docs/api.md).

### Scheduled tasks

The backend checks registration deadlines every 30 seconds, sends reminders throughout the day before each hike, and retries pending emails every minute. A hike that has passed its calendar date becomes finished unless it was cancelled. These tasks use Ottawa time and record the system task as the actor.

For a repeatable demo, set `CARHMS_DEMO_MODE=true`. Set `CARHMS_SCHEDULING_ENABLED=false` if you want to trigger the tasks manually without waiting for the scheduler. The admin can call the following routes:

| Route | Action |
| --- | --- |
| `POST /api/admin/demo/close-hikes` | Close hikes that reached their deadline and finish past hikes |
| `POST /api/admin/demo/send-reminders` | Send reminders for the next Ottawa calendar day |

Send `{}` to use the current time, or a body such as `{"now":"2026-12-08T18:00:00-05:00"}` to test a specific time. This does not change the system clock, but the resulting changes are saved to the demo database.

You can also run the tasks from a terminal after starting the backend:

```sh
base=http://localhost:8080
cookies=$(mktemp)
csrf() {
  curl -fsS -b "$cookies" -c "$cookies" "$base/api/auth/csrf" >/dev/null
  awk '$6 == "XSRF-TOKEN" { print $7 }' "$cookies"
}
token=$(csrf)
curl -fsS -b "$cookies" -c "$cookies" -H "X-XSRF-TOKEN: $token" \
  -H 'Content-Type: application/json' \
  --data '{"email":"admin@example.test","password":"CairnDemoAdmin26!"}' "$base/api/auth/login"
token=$(csrf)
curl -fsS -b "$cookies" -H "X-XSRF-TOKEN: $token" \
  -H 'Content-Type: application/json' --data '{}' "$base/api/admin/demo/send-reminders"
curl -fsS -b "$cookies" -H "X-XSRF-TOKEN: $token" \
  -H 'Content-Type: application/json' --data '{}' "$base/api/admin/demo/close-hikes"
rm -f "$cookies"
```

To demonstrate a weather outage with Compose, restart only the backend with an unreachable weather URL:

```sh
CARHMS_WEATHER_URL=http://127.0.0.1:1/forecast CARHMS_SCHEDULING_ENABLED=false docker compose up -d --force-recreate backend
```

Create a hike for tomorrow, register a hiker and trigger the reminders. The Mailpit email should include the hike details without a weather warning. Use a new hike if a reminder has already been sent. Restore the normal backend settings with `docker compose up -d --force-recreate backend`.

### Testing persistence

Use a separate PostgreSQL test database. If using the Docker command above, create it with `docker exec carhms-db createdb -U carhms carhms_test`. The integration tests create a new schema for each run, so they do not need to clear existing tables.

```sh
export CARHMS_TEST_DB_URL='jdbc:postgresql://localhost:5432/carhms_test'
export CARHMS_TEST_DB_USER=carhms
export CARHMS_TEST_DB_PASSWORD="$CARHMS_DB_PASSWORD"
./gradlew postgresTest
```

These tests check the API, access permissions, saved records, events, scheduled tasks, concurrent signups and rollback. The regular `./gradlew test` still runs without PostgreSQL.

See [API routes](docs/api.md) for the frontend interface.
