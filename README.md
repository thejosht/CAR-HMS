# CAR-HMS

CAR-HMS is a hiking management system for the Cairn club. It manages hiker profiles, hikes, registrations and waiting lists.

The backend uses Kotlin and Spring Boot.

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

## Starting the backend

The backend needs JDK 21 and PostgreSQL. Set up a local database named `carhms` with a user named `carhms` and set its password in the environment. For example, with Docker running:

```sh
export CARHMS_DB_PASSWORD='<your-local-password>'
docker run -d --name carhms-db -p 127.0.0.1:5432:5432 \
  -e POSTGRES_DB=carhms -e POSTGRES_USER=carhms \
  -e POSTGRES_PASSWORD="$CARHMS_DB_PASSWORD" -v carhms-db:/var/lib/postgresql/data postgres:16
./gradlew bootRun
```

Use `CARHMS_DB_URL` and `CARHMS_DB_USER` if your database uses a different address or user. Flyway creates the tables on the first start. The server listens on `http://localhost:8080`; `/actuator/health` reports its status. Build the executable JAR with `./gradlew bootJar`.

The Spring configuration and JDBC repositories are under `infrastructure`. Each command that writes records should run inside `CommandTransactions.write` so related changes commit together. The transaction locks other writes until it finishes, which prevents two requests from taking the last place at once. Domain events are saved in the same transaction. Application and domain code still use their own interfaces.

Login, logout and session checks are available. The business API routes have been implemented and tested against PostgreSQL with test-only external service adapters. They will be enabled in the running backend (`carhms.domain-enabled=true`) once the remaining service adapters are connected. Test stubs remain under `src/test`.

### Demo accounts

For local testing, set `CARHMS_DEMO_MODE=true` before starting the backend. This creates the following fictional accounts if they do not already exist.

| Role | Email | Password |
| --- | --- | --- |
| Administrator | admin@example.test | CairnDemoAdmin26! |
| Organizer | organizer@example.test | CairnDemoOrganizer26! |
| Hiker | hiker@example.test | CairnDemoHiker26! |

Invitation codes: `CAIRN-DEMO-01`, `CAIRN-DEMO-02` and `CAIRN-DEMO-03`. Each code can be used once. The demo organizer has an active membership and a valid certification. Restarting does not reset used invitations or changed accounts.

Demo mode is off by default. Use a separate demo database with fictional data only; do not deploy these accounts or codes to a public service. Passwords are stored as salted PBKDF2 hashes. Sessions expire after 30 minutes of inactivity. Set `CARHMS_SECURE_COOKIES=true` when serving the app over HTTPS. The API uses session cookies and CSRF protection as described in the [API guide](docs/api.md).

### Testing persistence

Use a separate PostgreSQL test database. If using the Docker command above, create it with `docker exec carhms-db createdb -U carhms carhms_test`. The integration tests create a new schema for each run, so they do not need to clear existing tables.

```sh
export CARHMS_TEST_DB_URL='jdbc:postgresql://localhost:5432/carhms_test'
export CARHMS_TEST_DB_USER=carhms
export CARHMS_TEST_DB_PASSWORD="$CARHMS_DB_PASSWORD"
./gradlew postgresTest
```

These tests check the API, access permissions, saved records, events, concurrent signups and rollback. The regular `./gradlew test` still runs without PostgreSQL.

See [API routes](docs/api.md) for the planned frontend interface.
