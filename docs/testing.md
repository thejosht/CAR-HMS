# Test progress

The initial setup contained executable steps for all 11 contract files. Its local run compiled and reached all 154 scenarios. Each scenario failed at its unfinished application command, rather than at a missing step or a fixture error.

Registration, profile updates, membership changes and organizer certification are now implemented. All 59 hiker scenarios pass, including the added boundary cases. The other 110 scenarios still fail at unfinished hike commands.

## Hiker checks

Refused hiker requests leave stored records and events unchanged. Email changes update both the profile and its account. Email uniqueness ignores capitalization. A certification must be valid on the day it is recorded; its issue and expiry dates are inclusive. Submitting an unchanged profile or membership status creates no change event.

| Command | Events when state changes |
| --- | --- |
| Register hiker | HikerRegistered, MembershipActivated, UserAccountCreated, InvitationCodeUsed |
| Update profile | HikerUpdated and, when the email changes, UserAccountEmailChanged |
| Change membership | MembershipStatusChanged |
| Record certification | CertificationRecorded and, on first approval, OrganizerApproved |

The tests check event names, aggregate IDs and timestamps, and reject duplicate events. Factories and repositories remain interfaces in the domain, with their stub implementations under test sources.

## GitHub Actions

The **Domain contracts** workflow is triggered manually. It runs `./gradlew test --no-daemon`, stops after 15 minutes, and uploads the Cucumber and Gradle reports. Runs with failures are kept as part of the test history.

- [Initial run](https://github.com/thejosht/CAR-HMS/actions/runs/47003995731), December 2, 2026: compilation succeeded, then all 154 scenarios failed at their unfinished command methods. The reports were saved successfully.
- [Hiker implementation run](https://github.com/thejosht/CAR-HMS/actions/runs/47006124556), December 2, 2026: all 59 hiker scenarios passed. The remaining 110 scenarios failed at unfinished hike commands.

A passing run will be linked once all command implementations meet their contracts.
