-- ============================================================
-- V43: (12-dic-2026) «si es baja no, ahí sí desaparece el número, pero borrar por error
-- de subida sí se puede recuperar el número de inventario».
--
-- Desde esta versión, borrar un bien registrado por error saca su número de codigos_usados
-- (ProductoRepository.liberarNumeros) y lo toma el siguiente bien del área. Aquí, los que ya
-- se habían borrado así (1.0.40 a 1.0.58: DJ/21, DJ/34, DGOB/18 y TESRH/05). Solo esos: el
-- número de un bien dado de baja, transferido o juntado con su repetido sigue guardado.
-- Idempotente: correrla otra vez no cambia nada.
-- ============================================================
WITH libres AS (
    DELETE FROM codigos_usados u
     WHERE EXISTS (SELECT 1 FROM audit_log a
                    WHERE a.entidad = 'producto' AND a.entidad_id = u.producto_id AND a.accion = 'eliminar'
                      AND a.detalle LIKE 'Bien borrado: se registró por error%')
       AND NOT EXISTS (SELECT 1 FROM products p WHERE p.id = u.producto_id OR UPPER(TRIM(p.codigo)) = u.codigo)
       AND NOT EXISTS (SELECT 1 FROM movements m
                        WHERE u.codigo IN (UPPER(TRIM(m.codigo_anterior)), UPPER(TRIM(m.codigo_nuevo))))
    RETURNING u.codigo, u.producto_id
)
INSERT INTO audit_log (id, entidad, entidad_id, entidad_nombre, accion, detalle, usuario_nombre)
SELECT gen_random_uuid()::text, 'producto', l.producto_id, l.codigo, 'actualizar',
       'Número recuperado: ' || l.codigo || ' era de un bien borrado por error y lo toma el siguiente bien de su área', 'Sistema'
  FROM libres l;

-- La conexión de Patrimonio ya puede borrar de esta tabla por los permisos por defecto de
-- rol_app_minimo.sql; se reafirma para que borrar un bien no dependa de ello.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'sibim_app') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON codigos_usados TO sibim_app;
    END IF;
END $$;
