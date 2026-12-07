# CAR-HMS API

The frontend uses JSON over HTTP. This is the interface for the Angular app and Spring Boot backend. The routes below are planned for the complete application and will be implemented on the backend branch.

## Connection and login

- Use relative URLs starting with `/api`. During development, point the Angular development proxy at `http://localhost:8080`. Docker will serve the frontend and proxy `/api` to the backend on the same origin.
- Send JSON request bodies with `Content-Type: application/json`.
- Login uses a server session and an HttpOnly session cookie (`JSESSIONID`). There is no bearer token to store in local storage.
- Call `GET /api/auth/csrf` before the first POST or PUT and again after login or logout. The backend sets an `XSRF-TOKEN` cookie. Angular's HttpClient can send it as the `X-XSRF-TOKEN` header on these requests. Keep HttpClient's XSRF protection enabled.
- Call `GET /api/auth/me` when the app loads and after profile or role changes. A 401 means there is no active session. Handle it as a signed-out state.
- The backend derives the caller's identity and permissions from the session. Do not submit an actor ID, administrator ID, organizer ID or role to authorize an operation.

The public routes are browsing, account registration with an invitation code, login and CSRF initialization. The other routes require authentication and the appropriate permissions.

## Routes

Types used in this table are defined below. A dash means the request has no body. A 204 response has no body. Lists are JSON arrays without a pagination wrapper.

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

Registration creates an active membership and a hiker account; it does not log the new user in. After registration, send the user to login. The admin list gives enough information for membership and certification screens without exposing addresses, dates of birth or emergency contacts.

### Hikes and registrations

| Method and path | Access | Body | Success |
| --- | --- | --- | --- |
| `GET /api/hikes` | Anyone | - | 200 `HikeView[]` |
| `GET /api/trails` | Organizer or admin | - | 200 `TrailView[]` |
| `GET /api/hikes/manage` | Organizer or admin | - | 200 `HikeView[]` |
| `POST /api/hikes` | Organizer | `CreateHikeInput` | 201 `HikeView` |
| `POST /api/hikes/{hikeId}/registrations` | Hiker or organizer | - | 201 `RegistrationView` |
| `GET /api/me/registrations` | Hiker or organizer | - | 200 `RegistrationView[]` |
| `POST /api/registrations/{registrationId}/cancel` | Registration owner | - | 204 |
| `POST /api/hikes/{hikeId}/cancel` | Hike organizer or admin | `CancelHikeInput` | 204 |

`GET /api/hikes` accepts optional query parameters `trailName`, `date` (YYYY-MM-DD), `difficulty` and `includeFull` (default `false`). Filters can be combined. It returns upcoming open hikes before their registration deadline, sorted by start time. Trail name matching ignores case. Signed-in hikers and organizers can use `includeFull=true` to also see full hikes that still accept waiting-list registrations. This option is unavailable to visitors. The signed-in hiker's skill compatibility is returned automatically; no hiker ID is needed. A hike is compatible if its difficulty is at most one level above the hiker's skill.

`GET /api/hikes/manage` returns the organizer's own hikes, or all hikes for an admin, including closed, cancelled and finished hikes. Sort by start time. `GET /api/trails` returns available NCC trail records for the trail selector; the optional `name` query filters the list by name. The selected trail supplies the difficulty and meeting point.

Signing up returns either `CONFIRMED` or `WAITLISTED`. `waitlistPosition` starts at 1 and is null for confirmed or cancelled registrations. Refresh the hike and registration lists after a signup or cancellation, since places and positions may change. The backend handles promotion and notification without another frontend request. `canCancel` and `canRegister` are convenience flags; the server still checks permission and deadlines when the action is submitted.

### Reports and scheduled tasks

| Method and path | Access | Body | Success |
| --- | --- | --- | --- |
| `POST /api/admin/reports/trail-usage` | Admin | `TrailUsageInput` | 201 `TrailUsageView` |
| `POST /api/admin/demo/close-hikes` | Admin, demo mode only | `DemoTimeInput` | 200 `CloseSummary` |
| `POST /api/admin/demo/send-reminders` | Admin, demo mode only | `DemoTimeInput` | 200 `ReminderSummary` |

Report dates are inclusive. Count hikes on the selected trail whose start date is in the period. Count confirmed participants on those hikes, excluding cancelled hikes, and count cancelled hikes separately. Empty periods return zero counts. The scheduler runs automatically. The two demo routes allow manual execution at the supplied time (or the current time if omitted), without changing the real clock. They are disabled outside demo mode. The backend checks administrator access before invoking a scheduled task. These controls are optional on the frontend and can also be called during the demo from the command line.

## Data formats

All UUIDs are strings. Trail IDs are strings from the NCC data. Dates use `YYYY-MM-DD`; hike times use Ottawa local time (`YYYY-MM-DDTHH:mm:ss`, without an offset). Timestamps such as registration time use ISO 8601 with a UTC offset (for example `2026-12-07T18:30:00Z`). Numeric counts are integers. JSON keys are camelCase. A nullable field is returned as `null`; a field marked `?` may be omitted in a request.

The following TypeScript definitions can be used when building the frontend. Keep the fields and enum values as written.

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

For the registration form, a minor must have guardian consent (`waiverAccepted: true`) and a nonempty `legalGuardianName`. Use the same profile fields for registration and editing. Do not send passwords, invitation codes or waiver changes when updating a profile. An organizer is also a hiker; render navigation based on the roles and whether `hikerId` is present. An approved organizer has both HIKER and ORGANIZER permissions. An admin without a hiker profile has no hiker actions.

## Error responses

All API errors return `ApiError` in JSON, including authentication and authorization errors. Display `message` to the user and use the status or `code` for handling failures. Do not depend on the exact wording of messages.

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

A successfully saved signup or cancellation is still successful if its email is queued because the email service is down. If the weather forecast is unavailable, the reminder is sent without a weather warning. When NCC data cannot be retrieved, the backend uses previously obtained data if it is suitable; otherwise it refuses creation and leaves other features available.

## Integration notes

The backend will supply test accounts and invitation codes in the README. Do not put credentials or passwords into frontend source files. The frontend can start with mock responses using the types above. The backend will also expose its local demo controls once the infrastructure is running.

Authentication references: [Angular HTTP security](https://angular.dev/best-practices/security) and [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).
