CREATE TABLE user_accounts (
    id UUID PRIMARY KEY,
    hiker_id UUID NOT NULL UNIQUE,
    email TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    roles JSONB NOT NULL CHECK (jsonb_typeof(roles) = 'array' AND roles <@ '["HIKER", "ORGANIZER", "ADMIN"]'::jsonb AND jsonb_array_length(roles) > 0)
);
CREATE UNIQUE INDEX user_accounts_email ON user_accounts (lower(email));

CREATE TABLE hikers (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE REFERENCES user_accounts(id) DEFERRABLE INITIALLY DEFERRED,
    name TEXT NOT NULL,
    email TEXT NOT NULL,
    phone TEXT NOT NULL,
    address TEXT NOT NULL,
    date_of_birth DATE NOT NULL,
    emergency_contact_name TEXT NOT NULL,
    emergency_contact_phone TEXT NOT NULL,
    skill_level TEXT NOT NULL CHECK (skill_level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT')),
    waiver_accepted BOOLEAN NOT NULL,
    waiver_accepted_at TIMESTAMPTZ,
    guardian_name TEXT
);
CREATE UNIQUE INDEX hikers_email ON hikers (lower(email));
ALTER TABLE user_accounts ADD CONSTRAINT account_hiker_fk FOREIGN KEY (hiker_id)
    REFERENCES hikers(id) DEFERRABLE INITIALLY DEFERRED;

CREATE TABLE memberships (
    id UUID PRIMARY KEY,
    hiker_id UUID NOT NULL UNIQUE REFERENCES hikers(id),
    status TEXT NOT NULL CHECK (status IN ('ACTIVE', 'EXPIRED', 'SUSPENDED')),
    activated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE certifications (
    id UUID PRIMARY KEY,
    hiker_id UUID NOT NULL REFERENCES hikers(id),
    number TEXT NOT NULL,
    issued_on DATE NOT NULL,
    expires_on DATE NOT NULL CHECK (expires_on >= issued_on),
    organizer_level TEXT NOT NULL CHECK (organizer_level IN ('EASY', 'MODERATE', 'DIFFICULT', 'VERY_DIFFICULT'))
);
CREATE INDEX certifications_hiker ON certifications(hiker_id);

CREATE TABLE invitation_codes (
    id UUID PRIMARY KEY,
    code TEXT NOT NULL UNIQUE,
    used_by UUID REFERENCES user_accounts(id),
    used_at TIMESTAMPTZ,
    CHECK ((used_by IS NULL) = (used_at IS NULL))
);

CREATE TABLE trails (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    difficulty TEXT NOT NULL CHECK (difficulty IN ('EASY', 'MODERATE', 'DIFFICULT', 'VERY_DIFFICULT')),
    meeting_point TEXT NOT NULL,
    hiking_permitted BOOLEAN NOT NULL,
    opens_on DATE NOT NULL,
    closes_on DATE NOT NULL CHECK (closes_on >= opens_on)
);

CREATE TABLE hikes (
    id UUID PRIMARY KEY,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    starts_at TIMESTAMP NOT NULL,
    expected_duration_minutes INTEGER NOT NULL CHECK (expected_duration_minutes > 0),
    registration_deadline TIMESTAMP NOT NULL CHECK (registration_deadline < starts_at),
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    trail_id TEXT NOT NULL REFERENCES trails(id),
    trail_name TEXT NOT NULL,
    difficulty TEXT NOT NULL CHECK (difficulty IN ('EASY', 'MODERATE', 'DIFFICULT', 'VERY_DIFFICULT')),
    meeting_point TEXT NOT NULL,
    organizer_id UUID NOT NULL REFERENCES hikers(id),
    status TEXT NOT NULL CHECK (status IN ('OPEN', 'FULL', 'CLOSED', 'CANCELLED', 'FINISHED')),
    sign_up_ids JSONB NOT NULL CHECK (jsonb_typeof(sign_up_ids) = 'array'),
    history JSONB NOT NULL CHECK (jsonb_typeof(history) = 'array')
);
CREATE INDEX hikes_trail_date ON hikes(trail_id, starts_at);
CREATE INDEX hikes_status_deadline ON hikes(status, registration_deadline);

CREATE TABLE sign_ups (
    id UUID PRIMARY KEY,
    hike_id UUID NOT NULL REFERENCES hikes(id),
    hiker_id UUID NOT NULL REFERENCES hikers(id),
    status TEXT NOT NULL CHECK (status IN ('CONFIRMED', 'WAITLISTED', 'CANCELLED')),
    registered_at TIMESTAMPTZ NOT NULL,
    waitlist_position INTEGER,
    CHECK ((status = 'WAITLISTED' AND waitlist_position IS NOT NULL AND waitlist_position > 0)
        OR (status <> 'WAITLISTED' AND waitlist_position IS NULL))
);
CREATE UNIQUE INDEX sign_ups_active_hiker ON sign_ups(hike_id, hiker_id) WHERE status <> 'CANCELLED';
CREATE INDEX sign_ups_hiker ON sign_ups(hiker_id);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL REFERENCES hikers(id),
    hike_id UUID REFERENCES hikes(id),
    type TEXT NOT NULL,
    subject TEXT NOT NULL,
    body TEXT NOT NULL,
    sent_at TIMESTAMPTZ,
    weather_warning TEXT,
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'SENT')),
    created_at TIMESTAMPTZ,
    CHECK ((status = 'SENT') = (sent_at IS NOT NULL))
);
CREATE UNIQUE INDEX notifications_hike_reminder ON notifications(hike_id, recipient_id) WHERE type = 'HIKE_REMINDER';
CREATE INDEX notifications_pending ON notifications(status, created_at);

CREATE TABLE trail_usage_reports (
    id UUID PRIMARY KEY,
    trail_id TEXT NOT NULL REFERENCES trails(id),
    period_from DATE NOT NULL,
    period_to DATE NOT NULL CHECK (period_to >= period_from),
    hike_count INTEGER NOT NULL CHECK (hike_count >= 0),
    participant_count INTEGER NOT NULL CHECK (participant_count >= 0),
    cancelled_hike_count INTEGER NOT NULL CHECK (cancelled_hike_count BETWEEN 0 AND hike_count),
    generated_by UUID NOT NULL REFERENCES user_accounts(id)
);

CREATE TABLE domain_events (
    id UUID PRIMARY KEY,
    name TEXT NOT NULL,
    aggregate_id UUID NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    details JSONB NOT NULL CHECK (jsonb_typeof(details) = 'object')
);
CREATE INDEX domain_events_aggregate ON domain_events(aggregate_id, occurred_at);
