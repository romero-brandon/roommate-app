CREATE TABLE app_household (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    time_zone VARCHAR(50) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE app_chore (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(60) NOT NULL CHECK (char_length(name) >= 2),
    description VARCHAR(500),
    recurrence_rule TEXT, -- NULL means the chore produces a single occurrence.
    household_id UUID NOT NULL REFERENCES app_household(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE household_member (
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    household_id UUID NOT NULL REFERENCES app_household(id) ON DELETE CASCADE,
    joined_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    left_at TIMESTAMP WITH TIME ZONE, -- Set when a member leaves; keep the row for history.
    user_role VARCHAR(20) NOT NULL DEFAULT 'member',
    PRIMARY KEY (user_id, household_id)
);

CREATE UNIQUE INDEX household_one_active_owner_idx
    ON household_member (household_id)
    WHERE lower(user_role) = 'owner' AND left_at IS NULL;

-- Add table for chore occurrences
CREATE TABLE app_chore_occurrence (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chore_id UUID NOT NULL REFERENCES app_chore(id) ON DELETE CASCADE,
    due_date TIMESTAMP WITH TIME ZONE, 
    assignee_id UUID REFERENCES app_user(id) ON DELETE SET NULL, -- Changed reference here
    completed_at TIMESTAMP WITH TIME ZONE, 
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

-- Index for quickly finding occurrences by chore
CREATE INDEX idx_chore_occurrence_chore_id
    ON app_chore_occurrence (chore_id);

-- Index for finding occurrences by assignee
CREATE INDEX idx_chore_occurrence_assignee_id
    ON app_chore_occurrence (assignee_id);
