package com.sibim.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The área an aviso «No es de mi área» names, as the área wrote it (16-dic-2026: «Lo tiene otra área:
 * DEPORTES» is the Dirección del Deporte, «Planeacion» the Secretaría de Planeación). Only when it can
 * be only one: «Obras Públicas» is a secretaría and a dirección, and names neither.
 */
public final class AreaNombrada {

    private AreaNombrada() {}

    /** Words that don't tell one área from another. */
    private static final Set<String> COMUNES = Set.of("lo", "la", "las", "los", "el", "de", "del", "y", "en", "con", "por",
        "para", "tiene", "tienen", "otra", "otras", "area", "areas", "municipal", "municipales", "direccion", "secretaria",
        "coordinacion", "instancia", "unidad", "oficina", "oficinas", "esta", "estan", "se", "no", "que", "su", "sus", "al");
    /** What kind of área it is: it settles two with the same words («Dirección de Obras»). */
    private static final List<String> TIPOS = List.of("direccion", "secretaria", "coordinacion", "instancia", "oficialia", "unidad");

    /** The área of {@code areas} that {@code nota} names, or null when none or more than one could be. */
    public static String en(String nota, Collection<String> areas) {
        if (nota == null || nota.isBlank() || areas == null || areas.isEmpty()) return null;
        String plano = Busqueda.plana(nota);
        // «Lo tiene otra área: …»: what comes after it.
        int otra = plano.indexOf("otra area");
        int dos = otra < 0 ? -1 : plano.indexOf(':', otra);
        String n = " " + llano(dos < 0 ? plano : plano.substring(dos + 1)) + " ";
        if (n.isBlank()) return null;

        // Its whole name, the longest one written.
        String entera = null;
        for (String a : areas)
            if (n.contains(" " + llano(a) + " ") && (entera == null || a.length() > entera.length())) entera = a;
        if (entera != null) return entera;

        // Its own words: the área with most of them, if it is only one.
        List<String> escritas = palabras(n);
        if (escritas.isEmpty()) return null;
        List<String> mejores = new ArrayList<>();
        long max = 0;
        for (String a : areas) {
            long m = palabras(llano(a)).stream().filter(w -> escritas.stream().anyMatch(p -> parecida(p, w))).count();
            if (m == 0 || m < max) continue;
            if (m > max) { mejores.clear(); max = m; }
            mejores.add(a);
        }
        if (mejores.size() == 1) return mejores.get(0);
        for (String tipo : TIPOS) {
            if (!n.contains(" " + tipo + " ")) continue;
            List<String> deEse = mejores.stream().filter(a -> llano(a).startsWith(tipo + " ")).toList();
            if (deEse.size() == 1) return deEse.get(0);
        }
        return null;
    }

    /** The same word, or one with a letter or two more at the end: «deportes» is «deporte». */
    static boolean parecida(String escrita, String suya) {
        if (escrita.equals(suya)) return true;
        return Math.min(escrita.length(), suya.length()) >= 5 && (escrita.startsWith(suya) || suya.startsWith(escrita));
    }

    private static String llano(String s) {
        return Busqueda.plana(s).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static List<String> palabras(String llano) {
        List<String> out = new ArrayList<>();
        for (String w : llano.trim().split(" "))
            if (w.length() >= 3 && !COMUNES.contains(w)) out.add(w);
        return out;
    }
}
