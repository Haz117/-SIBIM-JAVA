package com.sibim.service;

import com.sibim.service.ErroresEquipoService.ErrorEquipo;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The errors the PCs reported, by problem (11-dic-2026, sample «A» of Errores de los equipos):
 * on 11-dic 24 reports were 6 problems, and each one read as the program wrote it
 * («HikariPool-1 - Connection is not available…»). Here each problem says in plain words what
 * happened, how many times, on how many PCs, and whether it was fixed or hasn't happened again.
 */
public final class ErroresAgrupados {

    private ErroresAgrupados() {}

    /** What kind of problem, its drawing and the CSS class of its color. */
    public enum Tipo {
        RED("mdi2w-wifi-off", "red"),
        SEGURIDAD("mdi2s-shield-key-outline", "seguridad"),
        COPIA("mdi2d-database-off-outline", "copia"),
        FOTO("mdi2i-image-broken-variant", "foto"),
        PROGRAMA("mdi2b-bug-outline", "programa");

        public final String icono, clase;
        Tipo(String icono, String clase) { this.icono = icono; this.clase = clase; }
    }

    /** How it stands: fixed in a version, not seen for a while, or recent. */
    public enum Nivel { ARREGLADO, SIN_REPETIRSE, RECIENTE }

    public record Grupo(Tipo tipo, String titulo, String explicacion, List<ErrorEquipo> reportes,
                        Set<String> equipos, ErrorEquipo ultimo, Nivel nivel, String estado) {}

    /** The version that fixed a kind of problem (1.0.54: a read the network cuts retries and uses the PC's copy). */
    static final Map<Tipo, String> ARREGLADO_EN = Map.of(Tipo.RED, "1.0.54");

    /** A problem not seen in this many days «hasn't happened again». */
    static final int DIAS_SIN_REPETIRSE = 30;

    public static List<Grupo> agrupar(List<ErrorEquipo> errores, LocalDateTime ahora) {
        Map<String, List<ErrorEquipo>> porClave = new LinkedHashMap<>();
        Map<String, Tipo> tipos = new LinkedHashMap<>();
        for (ErrorEquipo e : errores) {
            Tipo t = tipo(e);
            String clave = t == Tipo.PROGRAMA ? t + "|" + tituloPrograma(e) : t.name();
            porClave.computeIfAbsent(clave, k -> new ArrayList<>()).add(e);
            tipos.put(clave, t);
        }
        List<Grupo> grupos = new ArrayList<>();
        for (var entrada : porClave.entrySet()) {
            Tipo t = tipos.get(entrada.getKey());
            List<ErrorEquipo> rs = entrada.getValue().stream()
                .sorted(Comparator.comparing(ErrorEquipo::creadoEn, Comparator.nullsLast(Comparator.reverseOrder()))).toList();
            Set<String> equipos = new LinkedHashSet<>();
            rs.forEach(r -> equipos.add(r.equipo()));
            ErrorEquipo ultimo = rs.get(0);
            String titulo = t == Tipo.PROGRAMA ? tituloPrograma(ultimo) : titulo(t);
            String explicacion = explicacion(t, rs);
            Nivel nivel;
            String estado;
            String arreglo = ARREGLADO_EN.get(t);
            if (arreglo != null && rs.stream().allMatch(r -> r.version() != null
                    && com.sibim.util.UpdateChecker.isNewer(arreglo, r.version()))) {
                nivel = Nivel.ARREGLADO;
                estado = "Arreglado en la " + arreglo + ": cada PC lo tiene al actualizarse";
            } else if (ultimo.creadoEn() != null && ultimo.creadoEn().isBefore(ahora.minusDays(DIAS_SIN_REPETIRSE))) {
                nivel = Nivel.SIN_REPETIRSE;
                estado = "No ha vuelto a pasar desde el " + ultimo.creadoEn().toLocalDate()
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            } else {
                nivel = Nivel.RECIENTE;
                estado = "Reciente: pasó en los últimos " + DIAS_SIN_REPETIRSE + " días";
            }
            grupos.add(new Grupo(t, titulo, explicacion, rs, equipos, ultimo, nivel, estado));
        }
        grupos.sort(Comparator.comparing(Grupo::nivel, Comparator.reverseOrder())
            .thenComparing(g -> -g.reportes().size()));
        return grupos;
    }

    static Tipo tipo(ErrorEquipo e) {
        String m = minus(e.mensaje()), d = minus(e.detalle());
        if (m.contains("supabase_service_key")) return Tipo.SEGURIDAD;
        if (m.contains("modo offline") || m.contains("almacén offline") || m.contains("cachear usuario")) return Tipo.COPIA;
        String todo = m + " " + d;
        for (String red : new String[]{"i/o error occurred", "sqltransientconnectionexception", "connection is not available",
                "connection refused", "connectexception", "sockettimeoutexception", "unknownhostexception",
                "connection attempt failed", "timed out"})
            if (todo.contains(red)) return Tipo.RED;
        if (m.contains("procesar imagen") || d.contains("iioexception")) return Tipo.FOTO;
        return Tipo.PROGRAMA;
    }

    private static String titulo(Tipo t) {
        return switch (t) {
            case RED -> "Se cortó el internet o la base no contestó";
            case SEGURIDAD -> "La PC tenía la clave de servicio de Supabase";
            case COPIA -> "No se guardó la copia para entrar sin internet";
            case FOTO -> "No se pudo leer una foto";
            case PROGRAMA -> "Falla del programa";
        };
    }

    static String tituloPrograma(ErrorEquipo e) {
        String d = e.detalle() == null ? "" : e.detalle();
        if (d.contains("TextInputControl")) return "Falla del programa al escribir en un campo";
        if (d.contains("IndexOutOfBounds") && d.contains("size: 0")) return "Falla del programa al abrir una lista vacía";
        String primera = d.lines().findFirst().orElse("").trim();
        int dos = primera.indexOf(':');
        String clase = dos > 0 ? primera.substring(0, dos) : primera;
        clase = clase.substring(clase.lastIndexOf('.') + 1);
        return clase.isBlank() ? "Falla del programa" : "Falla del programa (" + clase + ")";
    }

    private static String explicacion(Tipo t, List<ErrorEquipo> rs) {
        return switch (t) {
            case RED -> {
                Set<String> donde = new LinkedHashSet<>();
                rs.forEach(r -> donde.add(donde(r)));
                yield "SIBIM no pudo hablar con la base " + unir(new ArrayList<>(donde)) + ".";
            }
            case SEGURIDAD -> "El archivo de conexión de esa computadora traía una clave que da control total del "
                + "almacenamiento de fotos. SIBIM avisaba cada vez que abría.";
            case COPIA -> "Esa computadora no pudo guardar los datos de la cuenta para entrar sin internet. "
                + "En el siguiente ingreso con internet lo vuelve a intentar.";
            case FOTO -> "La foto elegida ya no estaba en esa carpeta de la computadora al guardar el bien.";
            case PROGRAMA -> "Un error interno de SIBIM, no de quien lo estaba usando.";
        };
    }

    /** Where it happened, as Patrimonio says it. */
    static String donde(ErrorEquipo e) {
        String o = e.origen() == null ? "" : e.origen();
        String m = minus(e.mensaje());
        if (m.contains("categorías para el filtro") || m.contains("categorias para el filtro")) return "al cargar las categorías del filtro";
        if (o.endsWith("SchedulerService")) return "en la revisión automática de alertas";
        if (m.contains("formulario de bien")) return "al abrir el formulario de un bien";
        if (o.endsWith("BajasController")) return "al cargar Bajas";
        if (o.endsWith("AuthService")) return "al iniciar sesión";
        return "en otra pantalla";
    }

    private static String unir(List<String> partes) {
        if (partes.size() <= 1) return partes.isEmpty() ? "" : partes.get(0);
        return String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.get(partes.size() - 1);
    }

    private static String minus(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }
}
