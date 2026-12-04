package com.sibim.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** A filtro guardado of Bienes, kept on this PC. Since 3-dic-2026 it also keeps the dates of
 *  «Registrado desde / hasta» (ISO, as text) and «sin etiquetar»: a filtro of dates was saved
 *  empty and, opened, did nothing. A filtro saved before has them null. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FilterPreset(
    String name,
    String search,
    String categoriaId,
    String area,
    String resguardante,
    String estado,
    String desde,
    String hasta,
    Boolean sinEtiquetar
) {
    public FilterPreset(String name, String search, String categoriaId, String area, String resguardante, String estado) {
        this(name, search, categoriaId, area, resguardante, estado, null, null, null);
    }
}
