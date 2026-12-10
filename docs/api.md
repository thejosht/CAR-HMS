# CAR-HMS API

These are the API routes for the Angular frontend and Spring Boot backend. Requests and responses use JSON over HTTP. All listed routes are implemented. The scheduled-task demo routes require demo mode.

## Connection and login

- Use relative URLs starting with `/api`. For local development, set the Angular proxy to `http://localhost:8080`. The frontend Docker proxy should forward the full `/api` path to `http://backend:8080` on the Compose network. Keep the browser requests on the frontend origin so session cookies and CSRF work.
- Send JSON request bodies with `Content-Type: application/json`.
- Login uses a server session with an HttpOnly cookie (`JSESSIONID`). No bearer token or local storage is needed.
- Call `GET /api/auth/csrf` before the first POST or PUT, and again after login or logout. This sets the `XSRF-TOKEN` cookie. Keep XSRF protection enabled so Angular's HttpClient can send the token in the `X-XSRF-TOKEN` header.
- Call `GET /api/auth/me` when the app loads or after changes to the profile or roles. If it returns 401, treat the user as signed out.
- The backend gets the user's identity and permissions from the session. Don't send an actor ID, administrator ID, organizer ID or role to authorize an action.

Visitors can browse hikes, register with an invitation code, log in and request the CSRF cookie. Everything else requires a session and the right permissions.

## Routes

A dash in the Body column means no request body. A 204 response is empty. Lists return plain JSON arrays.

### Account and profile

| Method and path | Access | Body | Success |
| --- | --- | --- | --- |
| `GET /api/auth/csrf` | Anyone | - | 204, sets CSRF cookie |
| `POST /api/auth/login` | Signed out | `LoginInput` | 200 `SessionUser` |
| `GET /api/auth/me` | Signed in | - | 200 `SessionUser` |
| `POST /api/auth/logout` | Signed in | - | 204, ends session |
| `POST /api/hikers` | Signed out with invitation | `RegisterHikerInput` | 201 `{ "hikerId": "UUID" }` |
| `GET /api/me/profile` | Hiker or organizer | - | 200 `HikerProfile` |
| `PUT /api/me/profile` | Hiker or organizer | `ProfileInput` | 200 `HikerProfile` |
| `GET /api/admin/hikers` | Admin | - | 200 `AdminHiker[]` |
| `PUT /api/admin/hikers/{hikerId}/membership` | Admin | `MembershipInput` | 204 |
| `POST /api/admin/hikers/{hikerId}/certifications` | Admin | `CertificationInput` | 204 |

Registering creates a hiker account with an active membership. The new user still needs to log in after registering. The admin list includes the details needed to manage memberships and certifications. It leaves out addresses, dates of birth and emergency contacts.

### Hikes and registrations

| Method and path | Access | Body | Success |
| --- | --- | --- | --- |
| `GET /api/hikes` | Anyone | - | 200 `HikeView[]` |
| `GET /api/trails` | Signed in | - | 200 `TrailView[]` |
| `GET /api/hikes/manage` | Organizer or admin | - | 200 `HikeView[]` |
| `POST /api/hikes` | Organizer | `CreateHikeInput` | 201 `HikeView` |
| `POST /api/hikes/{hikeId}/registrations` | Hiker or organizer | - | 201 `RegistrationView` |
| `GET /api/me/registrations` | Hiker or organizer | - | 200 `RegistrationView[]` |
| `POST /api/registrations/{registrationId}/cancel` | Registration owner | - | 204 |
| `POST /api/hikes/{hikeId}/cancel` | Hike organizer or admin | `CancelHikeInput` | 204 |

`GET /api/hikes` takes four optional filters: `trailName`, `date` (YYYY-MM-DD), `difficulty` and `includeFull` (default `false`). They can be used together. By default, the list shows upcoming open hikes whose registration deadlines have not passed, in order of start time. Trail names are matched regardless of capitalization.

Hikers and organizers who are logged in can use `includeFull=true` to see full hikes with an open waiting list. Visitors can only see open hikes. The backend also checks whether each hike suits the current hiker. It uses the session, so the frontend doesn't need to send a hiker ID. The difficulty may be at most one level above the hiker's skill.

`GET /api/hikes/manage` lists an organizer's own hikes or all hikes for an admin, sorted by start time. It includes closed, cancelled and finished hikes. All signed-in users can browse the NCC trail catalog using `GET /api/trails`. Organizers also use it for the trail selector. The optional `name` filter searches for NCC trails by name. The chosen trail determines the difficulty and meeting point.

A new signup is either `CONFIRMED` or `WAITLISTED`. `waitlistPosition` starts at 1 and is null for confirmed or cancelled registrations. Refresh the hike and registration lists after a signup or cancellation so the UI shows the latest places and waiting list positions. The backend handles promotions and notifications automatically. Use `canCancel` and `canRegister` to control the buttons. The server checks permissions and deadlines again when processing the action.

### Reports and scheduled tasks

| Method and path | Access | Body | Success |
| --- | --- | --- | --- |
| `POST /api/admin/reports/trail-usage` | Admin | `TrailUsageInput` | 201 `TrailUsageView` |
| `POST /api/admin/demo/close-hikes` | Admin, demo mode only | `DemoTimeInput` | 200 `CloseSummary` |
| `POST /api/admin/demo/send-reminders` | Admin, demo mode only | `DemoTimeInput` | 200 `ReminderSummary` |

The report includes both the start and end dates. It counts hikes on the selected trail by their start date, confirmed participants on hikes that were not cancelled, and cancelled hikes. If the period has no hikes, the counts are zero.

Closure and reminders run on a schedule. For the demo, admins can run either task manually using the supplied time or the current time if none is given. This does not change the actual clock. These routes only work in demo mode. The closure task also marks past closed hikes as finished. The response lists the IDs newly closed by that run. The UI can include buttons for these tasks, or use the terminal instructions in the [README](../README.md#scheduled-tasks).

## Data formats

UUIDs and NCC trail IDs are strings. Dates use `YYYY-MM-DD`. Hike times use Ottawa local time (`YYYY-MM-DDTHH:mm:ss`, without an offset). Registration times and other timestamps use ISO 8601 with a UTC offset (for example `2026-12-07T18:30:00Z`). Counts are integers and JSON uses camelCase. Nullable fields return `null`. Fields marked `?` can be left out of a request.

Use these TypeScript types in the frontend. The field names and enum values match the API.

```typescript
type Role = 'HIKER' | 'ORGANIZER' | 'ADMIN';
type SkillLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED' | 'EXPERT';
type Difficulty = 'EASY' | 'MODERATE' | 'DIFFICULT' | 'VERY_DIFFICULT';
type MembershipStatus = 'ACTIVE' | 'EXPIRED' | 'SUSPENDED';
type HikeStatus = 'OPEN' | 'FULL' | 'CLOSED' | 'CANCELLED' | 'FINISHED';
type RegistrationStatus = 'CONFIRMED' | 'WAITLISTED' | 'CANCELLED';

interface LoginInput {
  email: string;
  password: string;
}

interface SessionUser {
  userId: string;
  hikerId: string | null;
  name: string;
  email: string;
  roles: Role[];
}

interface ProfileInput {
  name: string;
  email: string;
  phone: string;
  address: string;
  dateOfBirth: string;
  emergencyContactName: string;
  emergencyContactPhone: string;
  skillLevel: SkillLevel;
}

interface RegisterHikerInput extends ProfileInput {
  invitationCode: string;
  password: string;
  waiverAccepted: boolean;
  legalGuardianName?: string | null;
}

interface CertificationInput {
  certificateNumber: string;
  issuedOn: string;
  expiresOn: string;
  organizerLevel: Difficulty;
}

interface HikerProfile extends ProfileInput {
  hikerId: string;
  membershipStatus: MembershipStatus;
  roles: Role[];
  certifications: CertificationInput[];
  waiverAccepted: boolean;
  legalGuardianName: string | null;
}

interface AdminHiker {
  hikerId: string;
  name: string;
  email: string;
  membershipStatus: MembershipStatus;
  roles: Role[];
  certifications: CertificationInput[];
}

interface MembershipInput {
  membershipStatus: MembershipStatus;
}

interface TrailView {
  trailId: string;
  name: string;
  difficulty: Difficulty;
  meetingPoint: string;
  hikingPermitted: boolean;
  opensOn: string;
  closesOn: string;
}

interface CreateHikeInput {
  title: string;
  description: string;
  trailId: string;
  startsAt: string;
  expectedDurationMinutes: number;
  registrationDeadline: string;
  capacity: number;
}

interface HikeView extends CreateHikeInput {
  hikeId: string;
  trailName: string;
  difficulty: Difficulty;
  meetingPoint: string;
  organizerId: string;
  organizerName: string;
  status: HikeStatus;
  remainingPlaces: number;
  matchesHikerSkill: boolean | null;
  canRegister: boolean;
  canCancel: boolean;
}

interface RegistrationView {
  registrationId: string;
  hikeId: string;
  hikeTitle: string;
  trailName: string;
  meetingPoint: string;
  startsAt: string;
  registrationDeadline: string;
  hikeStatus: HikeStatus;
  status: RegistrationStatus;
  registeredAt: string;
  waitlistPosition: number | null;
  canCancel: boolean;
}

interface CancelHikeInput {
  reason: string;
}

interface TrailUsageInput {
  trailId: string;
  from: string;
  to: string;
}

interface TrailUsageView extends TrailUsageInput {
  reportId: string;
  trailName: string;
  hikeCount: number;
  participantCount: number;
  cancelledHikeCount: number;
}

interface DemoTimeInput {
  now?: string;
}

interface CloseSummary {
  closedHikeIds: string[];
}

interface ReminderSummary {
  sent: number;
  queued: number;
}

interface ApiError {
  code: string;
  message: string;
}
```

For minors, registration requires guardian consent (`waiverAccepted: true`) and a nonempty `legalGuardianName`. The profile edit form uses the same personal information fields as registration, without passwords, invitation codes or waiver changes.

Approved organizers have HIKER and ORGANIZER permissions. Use the roles and `hikerId` to decide which navigation items to show. An admin without a hiker profile cannot use hiker actions.

## Error responses

Errors use the `ApiError` JSON format, including login and permission errors. Show `message` in the UI. Use the HTTP status or `code` to decide what to do next, since the message wording can change.

| HTTP status | Code | Meaning |
| --- | --- | --- |
| 400 | `INVALID_REQUEST` | Missing or invalid input, dates, invitation or domain validation |
| 401 | `UNAUTHENTICATED` | Login failed or session is missing or expired |
| 403 | `FORBIDDEN` | Caller lacks permission or the CSRF token is invalid |
| 404 | `NOT_FOUND` | Record missing or route unavailable |
| 409 | `CONFLICT` | Duplicate signup/email or action refused because of current state |
| 503 | `SERVICE_UNAVAILABLE` | Required external information cannot be obtained |
| 500 | `INTERNAL_ERROR` | Unexpected server error |

Example: `{"code":"CONFLICT","message":"The hiker is already registered."}`

If the email service is down, valid signups and cancellations still succeed and their emails are queued. If the forecast is unavailable, reminders go out without a weather warning. During an NCC outage, the backend can use suitable cached trail data. If none is available, creating the hike fails, but the rest of the app still works.

## Integration notes

Test accounts and invitation codes are listed in the [README](../README.md#demo-accounts). Demo controls are available when demo mode is enabled. Keep credentials and passwords out of the frontend source files. The backend uses the local NCC catalog and the configured weather and SMTP services.

Authentication references: [Angular HTTP security](https://angular.dev/best-practices/security) and [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).
