package com.sibim.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The clave SIACOR of a bien, or its claves when SIACOR counts piece by piece what SIBIM has as
 * one bien (16-dic-2026: RMP/52, 40 sillas plegables, got its 40 claves in the one field, first all
 * run together and then with spaces; read as one long clave, «Claves SIACOR desde su Excel» offered
 * the 40 to other bienes, and any of them could be put on another bien without a word).
 *
 * <p>Written separated by spaces or commas, run together, or as the first and the last
 * («5110130109I a 5110130148I»); kept as {@link #texto}: each one in capitals, separated by a space.
 */
public final class ClavesSiacor {

    private ClavesSiacor() {}

    /** A clave as SIACOR writes it: ten digits and a letter. */
    private static final Pattern UNA = Pattern.compile("\\d{10}[A-Z]");
    private static final Pattern VARIAS_JUNTAS = Pattern.compile("(?:\\d{10}[A-Z])+");
    /** «5110130109I a 5110130148I», «… al …», «… hasta …», «…-…». */
    private static final Pattern RANGO = Pattern.compile(
        "(\\d{10})([A-Z])\\s*(?:-|–|—|\\s(?:A|AL|HASTA)\\s)\\s*(\\d{10})([A-Z])");
    private static final Pattern SEPARADOR = Pattern.compile("[\\s,;/]+");
    /** Words between claves that are not claves. */
    private static final Set<String> PALABRAS = Set.of("A", "AL", "HASTA", "Y", "-", "–", "—");
    /** No more pieces than this from one range: a typo in the last clave would make thousands. */
    public static final int MAX_RANGO = 500;

    /** Each clave of {@code escrito}, in capitals, in its order and once. */
    public static List<String> lista(String escrito) {
        if (escrito == null || escrito.isBlank()) return List.of();
        String s = rangos(escrito.toUpperCase(Locale.ROOT));
        String junto = SEPARADOR.matcher(s).replaceAll("");
        Set<String> out = new LinkedHashSet<>();
        if (VARIAS_JUNTAS.matcher(junto).matches()) {
            // SIACOR's own: one typed with spaces in it, several separated or run together.
            Matcher m = UNA.matcher(junto);
            while (m.find()) out.add(m.group());
        } else {
            for (String t : SEPARADOR.split(s.trim()))
                if (!t.isEmpty() && !PALABRAS.contains(t)) out.add(t);
        }
        return List.copyOf(out);
    }

    /** As it is saved: the claves separated by a space; null when there is none. */
    public static String texto(String escrito) {
        List<String> l = lista(escrito);
        return l.isEmpty() ? null : String.join(" ", l);
    }

    /** How many claves {@code escrito} has. */
    public static int cuantas(String escrito) {
        return lista(escrito).size();
    }

    /** The same claves, however each one is written. */
    public static boolean mismas(String a, String b) {
        return new LinkedHashSet<>(lista(a)).equals(new LinkedHashSet<>(lista(b)));
    }

    /** A clave of {@code a} that {@code b} also has; null if none. */
    public static String enComun(String a, String b) {
        List<String> de = lista(b);
        if (de.isEmpty()) return null;
        for (String c : lista(a)) if (de.contains(c)) return c;
        return null;
    }

    /** {@code escrito} without the claves of {@code quitar}; null when none is left. */
    public static String sin(String escrito, String quitar) {
        List<String> fuera = lista(quitar);
        List<String> quedan = lista(escrito).stream().filter(c -> !fuera.contains(c)).toList();
        return quedan.isEmpty() ? null : String.join(" ", quedan);
    }

    /** To show it in one line: the clave; «5110130109I a 5110130148I (40 claves)» when they follow
     *  one another; «5110130109I y 3 más» when not. */
    public static String resumen(String escrito) {
        List<String> l = lista(escrito);
        if (l.isEmpty()) return "";
        if (l.size() == 1) return l.get(0);
        if (l.size() == 2) return l.get(0) + " y " + l.get(1);
        if (seguidas(l)) return l.get(0) + " a " + l.get(l.size() - 1) + " (" + l.size() + " claves)";
        return l.get(0) + " y " + (l.size() - 1) + " más";
    }

    /** Each one the number after the one before, with the same letter. */
    static boolean seguidas(List<String> l) {
        for (int i = 1; i < l.size(); i++) {
            String a = l.get(i - 1), b = l.get(i);
            if (!UNA.matcher(a).matches() || !UNA.matcher(b).matches() || a.charAt(10) != b.charAt(10)
                    || Long.parseLong(b.substring(0, 10)) != Long.parseLong(a.substring(0, 10)) + 1) return false;
        }
        return true;
    }

    /** Each range written out, piece by piece: of the same cuenta (its first six digits) and the
     *  same letter, the last after the first, and not more than {@link #MAX_RANGO}. Any other is
     *  left as written: its two claves count, the ones between do not. */
    private static String rangos(String s) {
        Matcher m = RANGO.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String desde = m.group(1), hasta = m.group(3);
            long a = Long.parseLong(desde), b = Long.parseLong(hasta);
            boolean vale = m.group(2).equals(m.group(4)) && desde.substring(0, 6).equals(hasta.substring(0, 6))
                && b > a && b - a < MAX_RANGO;
            String puesto;
            if (vale) {
                StringBuilder r = new StringBuilder();
                for (long n = a; n <= b; n++) r.append(n == a ? "" : " ").append(String.format("%010d", n)).append(m.group(2));
                puesto = r.toString();
            } else {
                puesto = desde + m.group(2) + " " + hasta + m.group(4);
            }
            m.appendReplacement(out, Matcher.quoteReplacement(puesto));
        }
        m.appendTail(out);
        return out.toString();
    }
}
