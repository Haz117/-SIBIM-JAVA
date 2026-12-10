-- 10-dic-2026: «agrega PDF con campos AcroForms, como para trámites de visa o formularios; el
-- objetivo es llenar los PDF desde el sistema».
-- A PDF with fields to fill (AcroForm) that Patrimonio uploads once, and what SIBIM puts in each
-- of its fields: a dato of the bien («codigo», «numero_serie»…), a dato of the municipio or a
-- fixed text («=MUNICIPIO DE IXMIQUILPAN»). Every PC fills it the same way.
--   archivo  the PDF as uploaded (a form is a few hundred KB; SIBIM accepts up to 10 MB)
--   campos   JSON: field of the PDF → what fills it
-- Idempotente.
CREATE TABLE IF NOT EXISTS formularios_pdf (
    id               TEXT PRIMARY KEY,
    nombre           TEXT NOT NULL,
    archivo_nombre   TEXT,
    archivo          BYTEA NOT NULL,
    campos           TEXT NOT NULL DEFAULT '{}',
    creado_por       TEXT,
    created_at       TIMESTAMPTZ DEFAULT NOW(),
    updated_at       TIMESTAMPTZ DEFAULT NOW()
);

-- Row Level Security like the other tables (see V34, V38): only the app's role, when it exists;
-- the áreas' role may read them (it fills them, it doesn't change them).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sibim_app') THEN
        ALTER TABLE formularios_pdf ENABLE ROW LEVEL SECURITY;
        DROP POLICY IF EXISTS sibim_app_todo ON formularios_pdf;
        CREATE POLICY sibim_app_todo ON formularios_pdf FOR ALL TO sibim_app USING (true) WITH CHECK (true);
        IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sibim_areas') THEN
            DROP POLICY IF EXISTS sibim_areas_leer ON formularios_pdf;
            CREATE POLICY sibim_areas_leer ON formularios_pdf FOR SELECT TO sibim_areas USING (true);
        END IF;
    END IF;
END $$;
