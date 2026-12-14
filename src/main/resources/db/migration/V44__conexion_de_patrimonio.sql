-- 14-dic-2026: «quise guardar unos cambios y no me permitía». The installer carries the áreas'
-- connection, so a Patrimonio PC that updates is left with it until somebody brings the file on a
-- USB. Now SIBIM can give that PC Patrimonio's connection when an administrator signs in.
--
-- One row per administrator account: the connection, encrypted (AES-GCM) with a key taken from that
-- account's password (PBKDF2). The server never sees the password nor the open connection; whoever
-- reads this table (the áreas' user can) gets nothing without the password of an administrator.
-- The áreas' user cannot write here, so nobody at an área's PC can plant another connection.
-- Idempotente.
CREATE TABLE IF NOT EXISTS conexion_patrimonio (
    user_id      TEXT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    sal          TEXT NOT NULL,
    nonce        TEXT NOT NULL,
    iteraciones  INT  NOT NULL,
    datos        TEXT NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- A password that was changed, or an account that is no longer an administrator's, opens nothing.
-- Only for administrators: the áreas' user changes áreas' passwords and has no right to this table.
CREATE OR REPLACE FUNCTION olvidar_conexion_patrimonio() RETURNS trigger
LANGUAGE plpgsql SET search_path = public AS $$
BEGIN
    DELETE FROM conexion_patrimonio WHERE user_id = NEW.id;
    RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS users_olvidar_conexion_patrimonio ON users;
CREATE TRIGGER users_olvidar_conexion_patrimonio AFTER UPDATE ON users FOR EACH ROW
    WHEN (OLD.role = 'admin' AND (NEW.password IS DISTINCT FROM OLD.password
                                  OR NEW.role <> 'admin' OR NEW.activo IS FALSE))
    EXECUTE FUNCTION olvidar_conexion_patrimonio();

-- Row Level Security like the other tables (see V41).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sibim_app') THEN
        ALTER TABLE conexion_patrimonio ENABLE ROW LEVEL SECURITY;
        GRANT SELECT, INSERT, UPDATE, DELETE ON conexion_patrimonio TO sibim_app;
        DROP POLICY IF EXISTS sibim_app_todo ON conexion_patrimonio;
        CREATE POLICY sibim_app_todo ON conexion_patrimonio FOR ALL TO sibim_app USING (true) WITH CHECK (true);
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sibim_areas') THEN
            GRANT SELECT ON conexion_patrimonio TO sibim_areas;
            DROP POLICY IF EXISTS sibim_areas_leer ON conexion_patrimonio;
            CREATE POLICY sibim_areas_leer ON conexion_patrimonio FOR SELECT TO sibim_areas USING (true);
        END IF;
    END IF;
END $$;
