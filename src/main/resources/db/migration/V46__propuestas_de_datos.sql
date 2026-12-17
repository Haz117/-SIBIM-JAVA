-- ============================================================
-- V46: (17-dic-2026) Las áreas proponen marca, modelo, serie y color.
--
-- El 17-dic faltaban marca en 1,292 bienes, modelo en 1,437, serie en 1,595
-- y color en 666, y Patrimonio los escribía uno por uno (287 colores a mano en
-- diciembre), mientras las áreas, que tienen el bien enfrente, no podían
-- escribirlos. Ahora los escriben en «Actualizar datos» y a Patrimonio le
-- llega una solicitud de tipo 'datos' (en la campana y en Inicio › Por hacer)
-- para ponerlos con un clic o decir por qué no. El bien no cambia hasta que
-- Patrimonio los pone.
--
-- Los datos van en «motivo», un renglón por dato («Marca: HP»). La conexión
-- de las áreas ya puede agregar solicitudes (rol_areas.sql): no cambia nada
-- de sus permisos.
-- Idempotente: correrla otra vez no cambia nada.
-- ============================================================

-- El tipo ahora también puede ser 'datos'. Se quita la regla anterior sin
-- depender de su nombre, como en V35 y V39.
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
    CHECK (tipo IN ('prestamo', 'resguardo', 'baja', 'alta', 'datos'));

-- Las propuestas de un bien se leen juntas (la más reciente de cada dato gana).
CREATE INDEX IF NOT EXISTS idx_solicitudes_datos_por_bien
    ON solicitudes (producto_id, creado_en DESC) WHERE tipo = 'datos';
