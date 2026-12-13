-- Vienkartinis senos PostgreSQL bibliotekos perkėlimas. Prieš vykdant: DB kopija ir sustabdyta programa.
-- Naujoje tuščioje DB šio scenarijaus nereikia: lenteles sukuria Hibernate.
BEGIN;

ALTER TABLE song ADD COLUMN IF NOT EXISTS workspace_id bigint;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_schema = 'public' AND table_name = 'song' AND column_name = 'user_id') THEN
        -- Šalinamos tik senos demonstracinės paskyros be slaptažodžio ir be erdvių narysčių.
        DELETE FROM song WHERE user_id IN (
            SELECT u.id FROM app_users u
            WHERE u.email IN ('demo-a@example.com', 'demo-b@example.com') AND u.password IS NULL
              AND NOT EXISTS (SELECT 1 FROM workspace_memberships m WHERE m.user_id = u.id)
        );
        DELETE FROM app_users u
        WHERE u.email IN ('demo-a@example.com', 'demo-b@example.com') AND u.password IS NULL
          AND NOT EXISTS (SELECT 1 FROM workspace_memberships m WHERE m.user_id = u.id);

        IF EXISTS (SELECT 1 FROM song s WHERE s.workspace_id IS NULL AND
            (SELECT count(*) FROM workspace_memberships m WHERE m.user_id = s.user_id AND m.role = 'OWNER') <> 1) THEN
            RAISE EXCEPTION 'Ne visi seni kuriniai turi viena savininko erdve. Perkelimas atsauktas.';
        END IF;

        UPDATE song s SET workspace_id = m.workspace_id FROM workspace_memberships m
        WHERE s.workspace_id IS NULL AND m.user_id = s.user_id AND m.role = 'OWNER';
        ALTER TABLE song DROP COLUMN user_id;
    END IF;
END $$;

ALTER TABLE song ALTER COLUMN workspace_id SET NOT NULL;
ALTER TABLE song ALTER COLUMN title SET NOT NULL;
ALTER TABLE song ALTER COLUMN progression TYPE text;
CREATE INDEX IF NOT EXISTS idx_song_workspace ON song(workspace_id);
COMMIT;
