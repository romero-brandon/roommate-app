CREATE TABLE app_household (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    time_zone VARCHAR(50) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE app_chore (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    description TEXT,
    household_id UUID NOT NULL REFERENCES app_household(id) ON DELETE CASCADE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE household_member (
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    household_id UUID NOT NULL REFERENCES app_household(id) ON DELETE CASCADE,
    joined_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    user_role VARCHAR(20) NOT NULL DEFAULT 'member',
    PRIMARY KEY (user_id, household_id)
);