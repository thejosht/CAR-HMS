ALTER TABLE user_accounts ALTER COLUMN hiker_id DROP NOT NULL;
ALTER TABLE user_accounts ADD CONSTRAINT account_profile_required
    CHECK (hiker_id IS NOT NULL OR roles = '["ADMIN"]'::jsonb);
