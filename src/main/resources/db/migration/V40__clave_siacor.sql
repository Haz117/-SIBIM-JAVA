-- 9-dic-2026: «mete la clave SIACOR a los bienes y en la ficha técnica abajo de la otra clave».
-- The number each bien has in SIACOR, the accounting system («5110010049I», the NÚM. DE
-- INVENTARIO of its report of bienes muebles). Free text: SIACOR gives it, SIBIM only keeps it.
ALTER TABLE products ADD COLUMN IF NOT EXISTS clave_siacor TEXT;
