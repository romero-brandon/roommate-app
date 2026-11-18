ALTER TABLE household_member
    ADD COLUMN id UUID NOT NULL DEFAULT gen_random_uuid() UNIQUE,
    ADD COLUMN version INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN promoted_at TIMESTAMPTZ;

UPDATE household_member SET user_role = 'admin' WHERE lower(user_role) = 'administrator';
