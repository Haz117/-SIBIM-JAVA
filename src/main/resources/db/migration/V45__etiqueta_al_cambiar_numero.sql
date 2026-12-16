-- 16-dic-2026: a bien whose número changes (transferred to another área, an área separated or
-- renamed, reactivated with another número, corrected by hand) still counted as «ya tiene su
-- etiqueta», though the one stuck on it shows the old número: it never came out in «Sin etiqueta»
-- and nobody printed the new one. Like the área's revision (V34, trg_revision_al_cambiar_area),
-- the database takes the mark away whatever changed it. Idempotente.
CREATE OR REPLACE FUNCTION sibim_etiqueta_al_cambiar_codigo() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.codigo IS DISTINCT FROM OLD.codigo THEN
        NEW.etiquetado := FALSE;
    END IF;
    RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS trg_etiqueta_al_cambiar_codigo ON products;
CREATE TRIGGER trg_etiqueta_al_cambiar_codigo
    BEFORE UPDATE OF codigo ON products
    FOR EACH ROW EXECUTE FUNCTION sibim_etiqueta_al_cambiar_codigo();
