package com.sibim.controller;

import com.sibim.util.EtiquetasAuditoria;
import com.sibim.model.AuditLog;
import com.sibim.service.LecturaAuditoria;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/** How Auditoría reads an entry: its número, its área and each change, read once while it is on
 *  screen; and what it is about. (The table it set up until 2-dic-2026 is now the story by day,
 *  {@link AuditoriaHistoriaCelda}.) Package-private — only used by the Auditoría classes. */
final class AuditoriaColumnSetup {

    private AuditoriaColumnSetup() {}

    /** Each entry read once, as long as it is on screen. */
    private static final Map<AuditLog, LecturaAuditoria.Lectura> LECTURAS = new WeakHashMap<>();

    static synchronized LecturaAuditoria.Lectura lectura(AuditLog a) {
        return LECTURAS.computeIfAbsent(a, LecturaAuditoria::de);
    }

    /** «SSPCR/19 · LAPTOP ACER…» for a bien; «Resguardo · PERSONA…» for the rest. */
    static String sobre(AuditLog a) {
        String nombre = Objects.requireNonNullElse(a.getEntidadNombre(), "").trim();
        if ("producto".equals(a.getEntidad())) {
            String numero = lectura(a).numero();
            return numero == null ? nombre : numero + " · " + nombre;
        }
        String que = EtiquetasAuditoria.entidadSingular(a.getEntidad());
        if (nombre.isEmpty()) return que;
        return que.isEmpty() || que.equalsIgnoreCase(nombre) ? nombre : que + " · " + nombre;
    }
}
