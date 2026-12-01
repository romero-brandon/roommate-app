CREATE TABLE app_message (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id UUID NOT NULL REFERENCES app_household(id) ON DELETE CASCADE,
    author_id UUID NOT NULL,
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    pinned_at TIMESTAMPTZ,
    away_start DATE,
    away_end DATE,
    FOREIGN KEY (author_id, household_id)
        REFERENCES household_member (user_id, household_id) ON DELETE CASCADE,
    CONSTRAINT message_body_valid CHECK (
        char_length(body) BETWEEN 1 AND 2000 AND body !~ '^[[:space:]]|[[:space:]]$'
    ),
    CONSTRAINT message_away_range_valid CHECK (
        (away_start IS NULL AND away_end IS NULL) OR
        (away_start IS NOT NULL AND away_end IS NOT NULL AND away_end >= away_start)
    )
);

CREATE INDEX message_board_order_idx
    ON app_message (household_id, (pinned_at IS NOT NULL) DESC, created_at DESC, id DESC);
