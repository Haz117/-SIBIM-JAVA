-- 11-dic-2026: «haz el 1» — the áreas' PCs get their own database user (scripts/sql/rol_areas.sql)
-- and Patrimonio's keep sibim_app. Before changing sibim_app's password (it went in every
-- installer until now), Patrimonio needs to see which connection each PC uses, so none is
-- left without one: 'areas', 'patrimonio' or 'administracion'. Empty = a version before 1.0.54.
ALTER TABLE accesos_equipo ADD COLUMN IF NOT EXISTS conexion TEXT;
