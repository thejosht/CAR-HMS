# Test progress

The initial setup contained executable steps for all 11 contract files. Its local run compiled and reached all 154 scenarios. Each scenario failed at its unfinished application command, rather than at a missing step or a fixture error.

All commands are implemented. All 193 scenarios pass locally and on GitHub, covering the original contracts and additional boundary cases.

## Hiker checks

Refused hiker requests leave stored records and events unchanged. Email changes update both the profile and its account. Email uniqueness ignores capitalization. A certification must be valid on the day it is recorded; its issue and expiry dates are inclusive. Submitting an unchanged profile or membership status creates no change event.

| Command | Events when state changes |
| --- | --- |
| Register hiker | HikerRegistered, MembershipActivated, UserAccountCreated, InvitationCodeUsed |
| Update profile | HikerUpdated and, when the email changes, UserAccountEmailChanged |
| Change membership | MembershipStatusChanged |
| Record certification | CertificationRecorded and, on first approval, OrganizerApproved |

The tests check event names, aggregate IDs and timestamps, and reject duplicate events. Factories and repositories remain interfaces in the domain, with their stub implementations under test sources.

## Hike checks

Sign-ups require active membership and allow difficulty up to one level above the hiker's skill. A cancelled confirmed place goes to the first waiting hiker. Queue positions preserve that order when timestamps are equal. Cancelling a whole hike cancels its active registrations without promoting anyone. Existing registration times are preserved.

Creation requires a certificate valid on the hike date and an open trail that permits hiking. The deadline must be in the future, before the hike starts, and no more than two weeks beforehand. Cached trail information is used only during an NCC outage. An email outage keeps the notification pending without undoing a valid sign-up or cancellation. Browsing changes no stored data.

| Change | Events |
| --- | --- |
| Hike created | HikeCreated |
| Sign-up added | SignUpCreated and HikeRegistrationAdded or HikeFull |
| Sign-up cancelled or promoted | SignUpCancelled, SignUpPromotedFromWaitlist, and WaitlistPositionChanged where applicable |
| A full hike reopens | HikeReopened |
| Whole hike cancelled | HikeCancelled and SignUpCancelled for each affected registration |
| Notification delivered or retained | NotificationSent or NotificationQueued |

These contracts also check that refused requests leave stored data unchanged and that aggregate references contain the correct registration IDs.

## Model and application structure

CarHmsFacade keeps the application entry point used in the design. Profile contains ContactInfo and EmergencyContact value objects. LiabilityWaiver records acceptance and guardian details. The existing request DTOs and validation rules are unchanged.

## Scheduled tasks

Only an authenticated system task may close registrations or send reminders. Closure starts at the deadline, preserves registrations and queue order, and emits HikeClosed once. Repeating it leaves closed or terminal hikes unchanged.

Reminders use the previous calendar date in Ottawa, including daylight saving changes. Only confirmed participants are included, even when registrations are closed. Cancelled and finished hikes receive no reminder. A missing or unavailable forecast leaves out the weather warning. Email outages retain pending notifications. A stored sent or pending reminder prevents a duplicate for that hike and participant; delivering pending messages later belongs to the email adapter.

The batch operations closeExpiredHikes(now) and sendRemindersForTomorrow(now) select eligible hikes through HikeFacade and reuse the individual command logic. The supplied Instant is used consistently for Ottawa dates, lifecycle records, notifications and events. Closure returns the IDs changed; reminders return delivered and pending counts. Repeated batches return empty summaries when no further work is needed. Authorization is checked even when there are no eligible hikes.

The notification changes emit NotificationSent or NotificationQueued. The tests check that reminder delivery does not change hikes or registrations.

## GitHub Actions

The **Domain contracts** workflow is triggered manually. It runs `./gradlew test --no-daemon`, stops after 15 minutes, and uploads the Cucumber and Gradle reports. Runs with failures are kept as part of the test history.

- [Initial run](https://github.com/thejosht/CAR-HMS/actions/runs/47003995731), December 2, 2026: compilation succeeded, then all 154 scenarios failed at their unfinished command methods. The reports were saved successfully.
- [Hiker implementation run](https://github.com/thejosht/CAR-HMS/actions/runs/47006124556), December 2, 2026: all 59 hiker scenarios passed. The remaining 110 scenarios failed at unfinished hike commands.

- [Hike implementation run](https://github.com/thejosht/CAR-HMS/actions/runs/47011206080), December 2, 2026: all 158 implemented scenarios passed. The remaining 20 failed at unfinished closure and reminder commands.

- [Complete implementation run](https://github.com/thejosht/CAR-HMS/actions/runs/47011765728), December 2, 2026: all 186 scenarios passed, including event and rejected-request checks. Compilation and report upload succeeded.

- [Design alignment run](https://github.com/thejosht/CAR-HMS/actions/runs/47045129238), December 3, 2026: all 193 scenarios passed after adding batch operations and the ContactInfo, EmergencyContact and LiabilityWaiver model changes.
