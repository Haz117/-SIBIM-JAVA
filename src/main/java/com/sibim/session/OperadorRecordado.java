package com.sibim.session;

import java.util.prefs.Preferences;

/**
 * Who uses a shared área account on this PC, offered at every sign-in already
 * typed in; the user menu changes it. Kept per account in this Windows user's
 * registry, with the names used on this PC (any account) as suggestions.
 */
public final class OperadorRecordado {

    /** Tests point it elsewhere: the names they write would be offered at this PC's next sign-in. */
    public static final String PREFS_NODE_PROPERTY = "sibim.operador.prefs";

    private static Preferences prefs() {
        return Preferences.userRoot().node(System.getProperty(PREFS_NODE_PROPERTY, "sibim/operador"));
    }

    private OperadorRecordado() {}

    /** The name given last time on this PC for {@code cuentaId}, or null. */
    public static String de(String cuentaId) {
        if (cuentaId == null) return null;
        try {
            String n = prefs().get(cuentaId, null);
            return n != null && n.trim().length() >= 3 ? n.trim() : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static void recordar(String cuentaId, String persona) {
        if (cuentaId == null || persona == null || persona.trim().length() < 3) return;
        try {
            prefs().put(cuentaId, persona.trim());
            prefs().put(RECIENTES, String.join(SEPARADOR, conPrimero(recientes(), persona.trim())));
        } catch (Exception ignored) {
            // Not remembered: it is asked again at the next sign-in.
        }
    }

    // ── The names used on this PC, whatever the account (15-dic-2026) ──────────────────────────
    // At Tesorería one person went through four shared accounts in a row; each one asked for the
    // name with an empty field, and the bitácora had one name without its accent in two and with it in the rest.

    /** Not an account id (those are UUIDs). */
    static final String RECIENTES = "_recientes";
    private static final String SEPARADOR = "\n";
    static final int MAXIMO = 8;

    /** The names given on this PC, the last one first; each person once. */
    public static java.util.List<String> recientes() {
        try {
            String v = prefs().get(RECIENTES, "");
            return java.util.Arrays.stream(v.split(SEPARADOR)).map(String::trim)
                .filter(n -> n.length() >= 3).distinct().limit(MAXIMO).toList();
        } catch (Exception e) {
            return java.util.List.of();
        }
    }

    /** The name to offer at the sign-in of {@code cuentaId}: the one of that account, or else the last
     *  one given on this PC (whoever changes of account is the same person sitting there); null if none. */
    public static String paraOfrecer(String cuentaId) {
        String deLaCuenta = de(cuentaId);
        if (deLaCuenta != null) return deLaCuenta;
        var r = recientes();
        return r.isEmpty() ? null : r.get(0);
    }

    /** {@code nuevo} first, without another spelling of the same name («RAUL» and «RAÚL» are one
     *  person: the one just typed stays, so a correction is kept). */
    static java.util.List<String> conPrimero(java.util.List<String> antes, String nuevo) {
        String clave = clave(nuevo);
        java.util.List<String> todo = new java.util.ArrayList<>();
        todo.add(nuevo);
        for (String n : antes) if (!clave(n).equals(clave) && todo.size() < MAXIMO) todo.add(n);
        return todo;
    }

    private static String clave(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
            .toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]+", " ").trim();
    }
}
