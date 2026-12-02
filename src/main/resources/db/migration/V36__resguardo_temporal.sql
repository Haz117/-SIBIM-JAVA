-- 2-dic-2026: a bien held by someone only until whoever takes the post of the one who left
-- arrives (Patrimonio, 1-dic: an asesor técnico resigned and his bienes went to two people of
-- his área «en lo que llega la nueva persona»). The mark goes on the renglón, not on the whole
-- resguardo: the person who keeps them also has their own bienes in that same resguardo.
--   temporal_de    whose they were and what post they wait for («NOMBRE · CARGO»); NULL = not temporal
--   temporal_desde since when
-- Moving a bien writes a new renglón, so the mark goes away by itself when the bien is passed
-- to the person who arrived.
ALTER TABLE resguardo_items ADD COLUMN IF NOT EXISTS temporal_de    TEXT;
ALTER TABLE resguardo_items ADD COLUMN IF NOT EXISTS temporal_desde DATE;
