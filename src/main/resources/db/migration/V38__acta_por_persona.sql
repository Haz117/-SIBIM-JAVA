-- 2-dic-2026: the acta de entrega-recepción of one person (who leaves: renuncia, cambio de
-- adscripción…) or of one área, not only of the whole municipio; and what was handed over is kept,
-- so an acta reprinted months later says what was given that day (it printed today's inventory).
--   alcance  PERSONA | AREA | MUNICIPIO (the ones before this were all of the municipio)
--   area     the área of a PERSONA or AREA acta
--   motivo   why: «Renuncia», «Cambio de titular»…
ALTER TABLE actas_entrega_recepcion ADD COLUMN IF NOT EXISTS alcance TEXT NOT NULL DEFAULT 'MUNICIPIO';
ALTER TABLE actas_entrega_recepcion ADD COLUMN IF NOT EXISTS area    TEXT;
ALTER TABLE actas_entrega_recepcion ADD COLUMN IF NOT EXISTS motivo  TEXT;

-- One renglón per bien handed over, as it was that day.
CREATE TABLE IF NOT EXISTS acta_items (
    id            TEXT PRIMARY KEY,
    acta_id       TEXT NOT NULL REFERENCES actas_entrega_recepcion(id) ON DELETE CASCADE,
    producto_id   TEXT REFERENCES products(id) ON DELETE SET NULL,
    orden         INTEGER NOT NULL DEFAULT 0,
    codigo        TEXT,
    nombre        TEXT,
    numero_serie  TEXT,
    area          TEXT,
    resguardante  TEXT,
    resguardo     TEXT,
    valor         NUMERIC(18,2)
);
CREATE INDEX IF NOT EXISTS idx_acta_items_acta ON acta_items(acta_id);

-- Row Level Security like the other tables (see V34): only the app's role, when it exists.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sibim_app') THEN
        ALTER TABLE acta_items ENABLE ROW LEVEL SECURITY;
        DROP POLICY IF EXISTS sibim_app_todo ON acta_items;
        CREATE POLICY sibim_app_todo ON acta_items FOR ALL TO sibim_app USING (true) WITH CHECK (true);
    END IF;
END $$;
