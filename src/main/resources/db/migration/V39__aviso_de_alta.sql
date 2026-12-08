-- ============================================================
-- V39: (8-dic-2026) Las secretarías dan de alta bienes.
--
-- «Pon la opción de que los secretarios puedan subir bienes, los directores
-- no»: una secretaría registra un bien nuevo en sus áreas y el bien entra
-- directo al inventario, con su número. A Patrimonio le llega el aviso (una
-- solicitud de tipo 'alta', en la campana) para revisarlo y marcarlo
-- «Revisado»; no hay nada que aprobar.
-- Idempotente: correrla otra vez no cambia nada.
-- ============================================================

-- El tipo ahora también puede ser 'alta'. Se quita la regla anterior sin
-- depender de su nombre, como en V35.
DO $$
DECLARE
    c TEXT;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint
              WHERE conrelid = 'solicitudes'::regclass AND contype = 'c'
                AND pg_get_constraintdef(oid) LIKE '%tipo%' LOOP
        EXECUTE format('ALTER TABLE solicitudes DROP CONSTRAINT %I', c);
    END LOOP;
END $$;

ALTER TABLE solicitudes ADD CONSTRAINT solicitudes_tipo_check
    CHECK (tipo IN ('prestamo', 'resguardo', 'baja', 'alta'));

-- Un solo aviso en espera por bien.
CREATE UNIQUE INDEX IF NOT EXISTS uq_solicitudes_alta_en_espera
    ON solicitudes (producto_id) WHERE tipo = 'alta' AND estado = 'PENDIENTE';
