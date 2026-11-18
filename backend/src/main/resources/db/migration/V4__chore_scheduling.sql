ALTER TABLE app_chore
    ADD COLUMN creator_id UUID REFERENCES app_user(id) ON DELETE SET NULL,
    ADD COLUMN canceled_at TIMESTAMPTZ;

CREATE TABLE chore_recurrence (
    chore_id UUID PRIMARY KEY REFERENCES app_chore(id) ON DELETE CASCADE,
    frequency VARCHAR(10) NOT NULL CHECK (frequency IN ('DAILY', 'WEEKLY', 'BIWEEKLY', 'MONTHLY')),
    anchor_local TIMESTAMP NOT NULL,
    next_period INTEGER NOT NULL CHECK (next_period >= 0),
    next_start TIMESTAMPTZ NOT NULL,
    due_offset_days INTEGER NOT NULL CHECK (due_offset_days >= 0),
    member_ids UUID[] NOT NULL,
    next_member INTEGER NOT NULL CHECK (next_member >= 0),
    paused BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX chore_recurrence_due_idx ON chore_recurrence (next_start) WHERE enabled AND NOT paused;

ALTER TABLE app_chore_occurrence
    ADD COLUMN name VARCHAR(60),
    ADD COLUMN description VARCHAR(500),
    ADD COLUMN scheduled_start TIMESTAMPTZ,
    ADD COLUMN canceled_at TIMESTAMPTZ,
    ADD COLUMN version INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN due_version INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT chore_occurrence_period_unique UNIQUE (chore_id, scheduled_start);

INSERT INTO app_chore_occurrence (chore_id)
SELECT c.id FROM app_chore c
WHERE NOT EXISTS (SELECT 1 FROM app_chore_occurrence o WHERE o.chore_id = c.id);

UPDATE app_chore_occurrence o
SET name = c.name, description = c.description
FROM app_chore c WHERE c.id = o.chore_id;

ALTER TABLE app_chore_occurrence ALTER COLUMN name SET NOT NULL;

CREATE TABLE chore_completion_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_order BIGINT GENERATED ALWAYS AS IDENTITY,
    occurrence_id UUID NOT NULL REFERENCES app_chore_occurrence(id) ON DELETE CASCADE,
    kind VARCHAR(8) NOT NULL CHECK (kind IN ('COMPLETE', 'UNDO')),
    actor_id UUID REFERENCES app_user(id) ON DELETE SET NULL,
    actor_name VARCHAR(255),
    assignee_name VARCHAR(255),
    chore_name VARCHAR(60) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    undo_of UUID UNIQUE REFERENCES chore_completion_event(id)
);

CREATE INDEX chore_completion_event_occurrence_idx ON chore_completion_event (occurrence_id);

INSERT INTO chore_completion_event (occurrence_id, kind, assignee_name, chore_name, occurred_at)
SELECT o.id, 'COMPLETE', u.username, o.name, o.completed_at
FROM app_chore_occurrence o LEFT JOIN app_user u ON u.id = o.assignee_id
WHERE o.completed_at IS NOT NULL;

CREATE TABLE chore_email_job (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    occurrence_id UUID NOT NULL REFERENCES app_chore_occurrence(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    kind VARCHAR(15) NOT NULL CHECK (kind IN ('ASSIGNMENT', 'DUE_SOON', 'OVERDUE')),
    due_version INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    available_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_token UUID,
    leased_until TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    suppressed_at TIMESTAMPTZ,
    failed_at TIMESTAMPTZ,
    UNIQUE (occurrence_id, kind, due_version)
);

CREATE INDEX chore_email_job_pending_idx ON chore_email_job (available_at)
    WHERE delivered_at IS NULL AND suppressed_at IS NULL AND failed_at IS NULL;

CREATE TABLE chore_request_result (
    household_id UUID NOT NULL REFERENCES app_household(id) ON DELETE CASCADE,
    actor_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    operation TEXT NOT NULL,
    request_key VARCHAR(128) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response JSONB NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (household_id, actor_id, operation, request_key)
);

CREATE INDEX chore_request_result_expiry_idx ON chore_request_result (expires_at);
