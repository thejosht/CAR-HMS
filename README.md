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

The 12 feature files in [`src/test/resources/contracts`](src/test/resources/contracts) contain 193 scenarios, including outline examples. Tests use a fixed clock and in-memory stubs. They do not connect to a database, send real email or call NCC or weather services.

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

With JDK 21 installed, run `./gradlew bootRun`. The server listens on `http://localhost:8080`, and `/actuator/health` reports its status. Build the executable JAR with `./gradlew bootJar`.

The Spring configuration is under `infrastructure`. Application and domain code still use their existing interfaces. The web server can start before the database and service adapters are ready; set `carhms.domain-enabled=true` once those adapters are configured. Test stubs remain under `src/test`.

See [API routes](docs/api.md) for the planned frontend interface.
