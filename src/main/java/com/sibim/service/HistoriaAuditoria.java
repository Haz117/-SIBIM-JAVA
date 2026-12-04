package com.sibim.service;

import com.sibim.model.AuditLog;
import com.sibim.util.EtiquetasAuditoria;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The bitácora told as a story, day by day (2-dic-2026: «Auditoría se ve fea»; she chose the
 * story by day, with an icon for each thing, and the table of what changed when one is pressed).
 * Each entry becomes one sentence («RMP/01 SILLA PARA OFICINA pasó de ANA… a LUIS…»), and a
 * change of person, which the bitácora writes three times (the bien and its two resguardos),
 * becomes one. Without JavaFX, so it is tested on its own.
 */
public final class HistoriaAuditoria {

    private HistoriaAuditoria() {}

    /** How a piece of a sentence is drawn: the bien, a person, what was and what is now. */
    public enum Estilo { NORMAL, BIEN, PERSONA, ANTES, AHORA }

    public record Parte(String texto, Estilo estilo) {}

    /** A row of the list: the heading of a day, or one thing that happened. */
    public sealed interface Renglon permits Dia, Evento {}

    /** «Hoy» / «miércoles 2 de diciembre». */
    public record Dia(LocalDate fecha) implements Renglon {}

    /** One thing that happened.
     *  @param principal the entry it is told from (for a change of person, the bien's)
     *  @param juntos    the resguardo entries that said the same, joined to it (empty otherwise)
     *  @param frase     the sentence, in pieces
     *  @param meta      the second line: motivo, folios, área and who
     *  @param icono     the icon of its disc */
    public record Evento(AuditLog principal, List<AuditLog> juntos, List<Parte> frase, String meta, String icono)
            implements Renglon {
        /** The sentence as plain text (to read it aloud and to copy it). */
        public String texto() {
            StringBuilder sb = new StringBuilder();
            for (Parte p : frase) sb.append(p.texto());
            return sb.toString();
        }
    }

    /** Within how long the three entries of one change of person are written. */
    private static final Duration MISMO_CAMBIO = Duration.ofMinutes(2);
    private static final Pattern FOLIO_RESGUARDO = Pattern.compile("^Resguardo\\s+(\\S+?):\\s*(.*)$", Pattern.DOTALL);
    private static final Pattern PRECIO = Pattern.compile("^([^:·→]+):\\s*(.+?)\\s*→\\s*(.+)$");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-MX"));
    private static final DateTimeFormatter DIA_ANIO = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-MX"));

    // ── The list ────────────────────────────────────────────────────────────────

    /** The entries (newest first) as events, the three of a change of person joined in one. */
    public static List<Evento> eventos(List<AuditLog> entradas) {
        // Which resguardo entries go with which bien entry.
        Map<AuditLog, List<AuditLog>> grupos = new IdentityHashMap<>();
        Map<AuditLog, AuditLog> dueno = new IdentityHashMap<>();
        for (AuditLog a : entradas) {
            String numero = numeroSiCambioDePersona(a);
            if (numero == null) continue;
            List<AuditLog> suyos = new ArrayList<>();
            for (AuditLog b : entradas)
                if (b != a && !dueno.containsKey(b) && "resguardo".equals(b.getEntidad())
                        && cerca(a.getCreadoEn(), b.getCreadoEn()) && mencionaBien(b.getDetalle(), numero)) {
                    suyos.add(b);
                    dueno.put(b, a);
                    if (suyos.size() == 2) break;
                }
            grupos.put(a, suyos);
        }
        List<Evento> out = new ArrayList<>();
        Map<AuditLog, Boolean> contados = new IdentityHashMap<>();
        for (AuditLog a : entradas) {
            AuditLog principal = dueno.getOrDefault(a, a);
            if (contados.put(principal, Boolean.TRUE) != null) continue;
            out.add(evento(principal, grupos.getOrDefault(principal, List.of())));
        }
        return out;
    }

    /** The events with the heading of each day before its first one. */
    public static List<Renglon> conDias(List<Evento> eventos) {
        List<Renglon> out = new ArrayList<>();
        LocalDate dia = null;
        for (Evento e : eventos) {
            LocalDateTime t = e.principal().getCreadoEn();
            LocalDate d = t == null ? null : t.toLocalDate();
            if (out.isEmpty() || !Objects.equals(d, dia)) {
                out.add(new Dia(d));
                dia = d;
            }
            out.add(e);
        }
        return out;
    }

    /** «HOY» and «miércoles 2 de diciembre»; «AYER»; for an older one, only the date. */
    public static String[] nombreDelDia(LocalDate d, LocalDate hoy) {
        if (d == null) return new String[]{"SIN FECHA", ""};
        String fecha = d.format(d.getYear() == hoy.getYear() ? DIA : DIA_ANIO);
        if (d.equals(hoy)) return new String[]{"HOY", fecha};
        if (d.equals(hoy.minusDays(1))) return new String[]{"AYER", fecha};
        return new String[]{fecha.toUpperCase(Locale.forLanguageTag("es-MX")), ""};
    }

    // ── One event ───────────────────────────────────────────────────────────────

    static Evento evento(AuditLog a, List<AuditLog> juntos) {
        LecturaAuditoria.Lectura l = LecturaAuditoria.de(a);
        List<Parte> frase = frase(a, l);
        List<String> meta = new ArrayList<>();
        if (!juntos.isEmpty()) {
            String motivo = null, de = null, a2 = null;
            for (AuditLog j : juntos) {
                String d = Objects.requireNonNullElse(j.getDetalle(), "");
                Matcher m = FOLIO_RESGUARDO.matcher(d);
                String folio = m.find() ? m.group(1) : null;
                if (d.contains("se quitó")) de = folio; else if (d.contains("se agregó")) a2 = folio;
                if (motivo == null) motivo = motivo(d);
            }
            if (motivo != null) meta.add(motivo);
            if (de != null && a2 != null) meta.add(de + " → " + a2);
            else if (a2 != null) meta.add("a " + a2);
            else if (de != null) meta.add("de " + de);
        } else if (!"producto".equals(a.getEntidad()) || List.of("eliminar", "baja").contains(accion(a))) {
            // What the sentence doesn't say: the reason of a baja, a note.
            String resto = resto(a, l);
            if (resto != null) meta.add(resto);
        }
        if (l.area() != null && !l.area().isBlank()) meta.add(l.area());
        if (!esSesion(a) && a.getUsuarioNombre() != null && !a.getUsuarioNombre().isBlank()) meta.add(a.getUsuarioNombre());
        return new Evento(a, List.copyOf(juntos), frase, String.join(" · ", meta), icono(a, l));
    }

    /** The sentence: what happened, with the bien, the people and the values marked. */
    static List<Parte> frase(AuditLog a, LecturaAuditoria.Lectura l) {
        List<Parte> f = new ArrayList<>();
        String acc = accion(a);
        String bien = bien(a, l);
        String nombre = Objects.requireNonNullElse(a.getEntidadNombre(), "").trim();
        if (esSesion(a)) {
            String quien = a.getUsuarioNombre() != null && !a.getUsuarioNombre().isBlank() ? a.getUsuarioNombre() : nombre;
            switch (acc) {
                case "login" -> { f.add(per(quien)); f.add(txt(" entró a SIBIM")); }
                case "logout" -> { f.add(per(quien)); f.add(txt(" salió de SIBIM")); }
                case "login_fallido" -> {
                    f.add(txt("Intento fallido de entrar"));
                    if (!nombre.isEmpty()) { f.add(txt(" con la cuenta ")); f.add(per(nombre)); }
                }
                default -> { f.add(per(quien)); f.add(txt(": " + l.resumen())); }
            }
            return f;
        }
        if ("producto".equals(a.getEntidad())) {
            switch (acc) {
                case "crear" -> { f.add(txt("Se registró ")); f.add(b(bien)); return f; }
                case "eliminar" -> { f.add(txt("Se eliminó ")); f.add(b(bien)); return f; }
                case "baja" -> { f.add(txt("Se dio de baja ")); f.add(b(bien)); return f; }
                case "reactivar" -> { f.add(txt("Se reactivó ")); f.add(b(bien)); return f; }
                default -> { }
            }
            List<LecturaAuditoria.Cambio> cambios = cambios(a, l);
            LecturaAuditoria.Cambio persona = cambios.stream().filter(c -> "resguardante".equals(c.campo())).findFirst().orElse(null);
            if (persona != null && (persona.antes() != null || persona.ahora() != null)) {
                f.add(b(bien));
                if (persona.antes() != null && persona.ahora() != null) {
                    f.add(txt(" pasó de ")); f.add(per(persona.antes())); f.add(txt(" a ")); f.add(per(persona.ahora()));
                } else if (persona.ahora() != null) {
                    f.add(txt(" quedó a cargo de ")); f.add(per(persona.ahora()));
                } else {
                    f.add(txt(" ya no está a cargo de ")); f.add(per(persona.antes()));
                }
                if (cambios.size() > 1) f.add(txt(cambios.size() == 2 ? " (y 1 cambio más)" : " (y " + (cambios.size() - 1) + " cambios más)"));
                return f;
            }
            if (cambios.size() == 1) {
                LecturaAuditoria.Cambio c = cambios.get(0);
                f.add(b(bien));
                if (c.antes() != null && c.ahora() != null) {
                    f.add(txt(": " + c.campo() + " de ")); f.add(new Parte(c.antes(), Estilo.ANTES));
                    f.add(txt(" a ")); f.add(new Parte(c.ahora(), Estilo.AHORA));
                } else if (c.ahora() != null) {
                    f.add(txt(": " + c.campo() + " ")); f.add(new Parte(c.ahora(), Estilo.AHORA));
                } else if (c.antes() != null) {
                    f.add(txt(": se quitó " + c.campo() + " ")); f.add(new Parte(c.antes(), Estilo.ANTES));
                } else {
                    f.add(txt(": " + c.campo()));
                }
                return f;
            }
            if (cambios.size() > 1) {
                f.add(b(bien));
                f.add(txt(": cambió " + enumera(cambios.stream().map(LecturaAuditoria.Cambio::campo).distinct().toList())));
                return f;
            }
            f.add(b(bien));
            f.add(txt(": " + (l.resumen().isBlank() ? EtiquetasAuditoria.accion(a.getAccion()).toLowerCase(Locale.ROOT) : l.resumen())));
            return f;
        }
        if ("resguardo".equals(a.getEntidad())) {
            Matcher m = FOLIO_RESGUARDO.matcher(Objects.requireNonNullElse(a.getDetalle(), ""));
            if (m.find()) {
                f.add(txt("Resguardo ")); f.add(b(m.group(1)));
                if (!nombre.isEmpty()) { f.add(txt(" de ")); f.add(per(nombre)); }
                String que = sinMotivo(m.group(2));
                if (!que.isBlank()) f.add(txt(": " + que));
                return f;
            }
        }
        // Everything else: what it is about, and what the entry says.
        String sobre = sobre(a, l);
        f.add(b(sobre));
        String resumen = l.resumen();
        String que = EtiquetasAuditoria.accion(a.getAccion());
        if (resumen != null && !resumen.isBlank() && !resumen.equalsIgnoreCase(sobre)) f.add(txt(": " + resumen));
        else if (!que.isBlank()) f.add(txt(" · " + que.toLowerCase(Locale.ROOT)));
        return f;
    }

    /** What changed, for the table: what the bitácora lists, or «Precio de compra: $A → $B». */
    public static List<LecturaAuditoria.Cambio> cambios(AuditLog a, LecturaAuditoria.Lectura l) {
        if (!l.cambios().isEmpty()) return l.cambios();
        String d = Objects.requireNonNullElse(a.getDetalle(), "").trim();
        if (!d.contains("Cambió:") && !d.contains("\n")) {
            Matcher m = PRECIO.matcher(d);
            if (m.find()) return List.of(new LecturaAuditoria.Cambio(m.group(1).trim().toLowerCase(Locale.ROOT),
                m.group(2).trim(), m.group(3).trim()));
        }
        return List.of();
    }

    /** The icon of an event's disc. */
    static String icono(AuditLog a, LecturaAuditoria.Lectura l) {
        String acc = accion(a);
        if (numeroSiCambioDePersona(a) != null || l.cambios().stream().anyMatch(c -> "resguardante".equals(c.campo())))
            return "mdi2s-swap-horizontal";
        return switch (acc) {
            case "login" -> "mdi2k-key-outline";
            case "logout" -> "mdi2l-logout";
            case "login_fallido" -> "mdi2a-alert-outline";
            case "crear" -> "mdi2p-plus";
            case "eliminar", "baja", "cancelar" -> "mdi2d-delete-outline";
            case "reactivar", "restaurar" -> "mdi2r-restore";
            case "cambio_precio" -> "mdi2c-currency-usd";
            default -> {
                if (l.cambios().stream().anyMatch(c -> c.campo().startsWith("foto"))) yield "mdi2c-camera-outline";
                if ("resguardo".equals(a.getEntidad()) || "area_resguardo".equals(a.getEntidad())) yield "mdi2c-clipboard-account-outline";
                if ("configuracion".equals(a.getEntidad()) || "sistema".equals(a.getEntidad())) yield "mdi2c-cog-outline";
                if ("usuario".equals(a.getEntidad()) || "persona".equals(a.getEntidad())) yield "mdi2a-account-outline";
                yield "mdi2p-pencil-outline";
            }
        };
    }

    // ── Pieces ──────────────────────────────────────────────────────────────────

    /** «RMP/01 SILLA PARA OFICINA» for a bien; «Resguardo · PERSONA» for the rest. */
    public static String sobre(AuditLog a, LecturaAuditoria.Lectura l) {
        String nombre = Objects.requireNonNullElse(a.getEntidadNombre(), "").trim();
        if ("producto".equals(a.getEntidad())) return bien(a, l);
        String que = EtiquetasAuditoria.entidadSingular(a.getEntidad());
        if (nombre.isEmpty()) return que;
        return que.isEmpty() || que.equalsIgnoreCase(nombre) ? nombre : que + " · " + nombre;
    }

    private static String bien(AuditLog a, LecturaAuditoria.Lectura l) {
        String nombre = Objects.requireNonNullElse(a.getEntidadNombre(), "").trim();
        if (!"producto".equals(a.getEntidad())) return nombre;
        return l.numero() == null ? nombre : (l.numero() + " " + nombre).trim();
    }

    /** The bien's número when the entry is a change of its resguardante, else null. */
    static String numeroSiCambioDePersona(AuditLog a) {
        if (!"producto".equals(a.getEntidad())) return null;
        String acc = accion(a);
        if (!acc.equals("actualizar") && !acc.equals("editar")) return null;
        LecturaAuditoria.Lectura l = LecturaAuditoria.de(a);
        if (l.numero() == null) return null;
        return l.cambios().stream().anyMatch(c -> "resguardante".equals(c.campo())) ? l.numero() : null;
    }

    /** «se agregó RMP/01 …» or «se quitó RMP/01 …», RMP/01 whole (RMP/0 isn't RMP/01). */
    static boolean mencionaBien(String detalle, String numero) {
        if (detalle == null || numero == null) return false;
        return Pattern.compile("se (agregó|quitó) " + Pattern.quote(numero) + "(\\s|$|,|\\.)").matcher(detalle).find();
    }

    private static boolean cerca(LocalDateTime a, LocalDateTime b) {
        if (a == null || b == null) return false;
        return Duration.between(a, b).abs().compareTo(MISMO_CAMBIO) <= 0;
    }

    /** The motivo at the end of a resguardo entry («… (lo tenía X) · Entrega a quien lo usa»). */
    static String motivo(String detalle) {
        int i = detalle == null ? -1 : detalle.lastIndexOf(" · ");
        if (i < 0) return null;
        String m = detalle.substring(i + 3).trim();
        return m.isEmpty() || m.contains("(") && !m.contains(")") ? null : m;
    }

    private static String sinMotivo(String texto) {
        String t = texto.trim();
        int i = t.lastIndexOf(" · ");
        return i < 0 ? t : t.substring(0, i).trim();
    }

    /** What an entry says beyond its sentence (the reason of a baja, a note), or null. */
    private static String resto(AuditLog a, LecturaAuditoria.Lectura l) {
        if (esSesion(a)) return null;
        if ("resguardo".equals(a.getEntidad())) {
            String m = motivo(Objects.requireNonNullElse(a.getDetalle(), ""));
            return m;
        }
        if (!"producto".equals(a.getEntidad())) return null;
        String r = l.resumen();
        if (r == null || r.isBlank()) return null;
        return r.length() > 160 ? r.substring(0, 157).trim() + "…" : r;
    }

    private static boolean esSesion(AuditLog a) {
        return "sesion".equals(a.getEntidad());
    }

    private static String accion(AuditLog a) {
        return Objects.requireNonNullElse(a.getAccion(), "").toLowerCase(Locale.ROOT);
    }

    /** «color, marca y serie»; past four, «y N más». */
    static String enumera(List<String> cosas) {
        List<String> c = cosas.size() > 4 ? new ArrayList<>(cosas.subList(0, 3)) : new ArrayList<>(cosas);
        if (cosas.size() > 4) c.add((cosas.size() - 3) + " datos más");
        if (c.size() == 1) return c.get(0);
        return String.join(", ", c.subList(0, c.size() - 1)) + " y " + c.get(c.size() - 1);
    }

    private static Parte txt(String s) { return new Parte(s, Estilo.NORMAL); }
    private static Parte b(String s) { return new Parte(s, Estilo.BIEN); }
    private static Parte per(String s) { return new Parte(s, Estilo.PERSONA); }
}
