-- 2-dic-2026: Patrimonio asked for the cilindraje of the vehicles; the resguardo vehicular has its
-- box (CILINDRAJE) and it was always left blank to fill by hand. Free text: «4 CIL.», «2.5 L», «1600 CC».
ALTER TABLE products ADD COLUMN IF NOT EXISTS cilindraje TEXT;
