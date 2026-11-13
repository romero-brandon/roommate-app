CREATE TABLE app_invitation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id UUID NOT NULL REFERENCES app_household(id) ON DELETE CASCADE,
    code_hash VARCHAR(64) NOT NULL UNIQUE, 
    created_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL, 
    revoked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_inivitation_household_id ON app_invitation (household_id);