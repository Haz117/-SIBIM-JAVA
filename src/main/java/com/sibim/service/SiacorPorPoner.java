package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.util.Busqueda;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The claves of SIACOR's Excel that no bien has yet, each with the bienes without clave that look
 * most like it (15-dic-2026: the nine «MODULO COMPLETO» of Tesorería were put by hand, telling them
 * apart by who has each one). Nothing is put here: Patrimonio chooses, one click each.
 * <p>What counts, and how much: the same serie (100), its old número in the description (80), the
 * same person (40), the same costo (30), described alike (25, or 12 when only partly), the same date
 * of purchase (15), and 60 less when each has a real serie and they are not the same nor almost.
 * A bien is offered only if it is described alike or has the serie or the old número: same person
 * and costo are not enough for a chair to be a desk.
 */
public final class SiacorPorPoner {

    private SiacorPorPoner() {}

    public static final int MAXIMO = 6;

    /** {@code otraSerie}: SIACOR and the bien each have a real serie, and they are not the same. */
    public record Candidato(Producto bien, int puntos, List<String> porque, boolean otraSerie) {
        /** Same serie or same old número, with something else that agrees; never with another serie
         *  (16-dic-2026: radios of Seguridad Pública alike in all but the serie came out clear). */
        public boolean seguro() { return !otraSerie && (puntos >= 100 + 25 || porque.size() >= 4); }
    }

    public record Pendiente(SiacorExcel.Renglon renglon, List<Candidato> candidatos) {
        public Candidato mejor() { return candidatos.isEmpty() ? null : candidatos.get(0); }

        /** The candidates still without a clave: a bien gets one, so the ones that got another
         *  clave here ({@code usados}, by id) are no longer offered. */
        public List<Candidato> libres(Set<String> usados) {
            return candidatos.stream().filter(c -> !usados.contains(c.bien().getId())).toList();
        }

        /** The one to put without asking: the best one still free, if it is {@link Candidato#seguro()}
         *  and the next one is behind it (two just alike can't be told apart); null otherwise. */
        public Candidato claro(Set<String> usados) {
            List<Candidato> l = libres(usados);
            if (l.isEmpty() || !l.get(0).seguro()) return null;
            if (l.size() > 1 && l.get(1).puntos() >= l.get(0).puntos()) return null;
            return l.get(0);
        }
    }

    /** A clave and the bien it is clearly of. */
    public record Clara(Pendiente pendiente, Candidato candidato) {}

    /** The claves that can be put without asking, each in its {@link Pendiente#claro} bien, in the
     *  Excel's order. A bien that is the clear one of two claves is left for Patrimonio to choose. */
    public static List<Clara> claras(List<Pendiente> pendientes, Set<String> usados) {
        List<Clara> out = new ArrayList<>();
        Map<String, Integer> veces = new HashMap<>();
        for (Pendiente p : pendientes) {
            Candidato c = p.claro(usados);
            if (c == null) continue;
            out.add(new Clara(p, c));
            veces.merge(c.bien().getId(), 1, Integer::sum);
        }
        out.removeIf(c -> veces.get(c.candidato().bien().getId()) > 1);
        return out;
    }

    /** {@code yaPuestas}: claves of the Excel that a bien already has. */
    public record Propuesta(List<Pendiente> pendientes, int yaPuestas) {}

    public static Propuesta proponer(SiacorExcel.Lectura lectura, Collection<Producto> inventario) {
        Set<String> puestas = new HashSet<>();
        List<Producto> libres = new ArrayList<>();
        for (Producto p : inventario) {
            if (p.isDadoDeBaja()) continue;
            // Each one of a bien of several pieces (RMP/52: 40 sillas, 40 claves) is already put.
            List<String> suyas = com.sibim.util.ClavesSiacor.lista(p.getClaveSiacor());
            if (!suyas.isEmpty()) puestas.addAll(suyas);
            else libres.add(p);
        }
        Map<String, Datos> datos = new HashMap<>();
        for (Producto p : libres) datos.put(p.getId(), new Datos(p));
        List<Pendiente> out = new ArrayList<>();
        int ya = 0;
        Set<String> vistas = new HashSet<>();
        for (SiacorExcel.Renglon r : lectura.renglones()) {
            if (puestas.contains(r.clave())) { ya++; continue; }
            if (!vistas.add(r.clave())) continue;   // the same clave twice in the Excel: once
            out.add(new Pendiente(r, candidatos(r, libres, datos)));
        }
        return new Propuesta(out, ya);
    }

    /** The bienes without clave that look like {@code r}, best first; at most {@link #MAXIMO}. */
    public static List<Candidato> candidatos(SiacorExcel.Renglon r, Collection<Producto> libres) {
        Map<String, Datos> datos = new HashMap<>();
        for (Producto p : libres) datos.put(p.getId(), new Datos(p));
        return candidatos(r, libres, datos);
    }

    private static List<Candidato> candidatos(SiacorExcel.Renglon r, Collection<Producto> libres, Map<String, Datos> datos) {
        String serie = serieReal(r.serie());
        String interno = numero(r.interno());
        Set<String> desc = palabras(r.descripcion() + " " + r.marca() + " " + r.modelo());
        Set<String> persona = palabras(r.persona());
        List<Candidato> out = new ArrayList<>();
        for (Producto b : libres) {
            Datos d = datos.get(b.getId());
            int puntos = 0;
            List<String> porque = new ArrayList<>();
            boolean fuerte = false;
            if (serie != null && serie.equals(d.serie)) { puntos += 100; porque.add("misma serie"); fuerte = true; }
            if (interno != null && interno.equals(d.anterior)) { puntos += 80; porque.add("su número de antes"); fuerte = true; }
            double parecido = parecido(desc, d.palabras);
            if (parecido >= 0.5) { puntos += 25; porque.add("se describe igual"); }
            else if (parecido >= 0.34) { puntos += 12; porque.add("descripción parecida"); }
            if (!fuerte && parecido < 0.34) continue;
            boolean otra = serie != null && d.serie != null && !serie.equals(d.serie);
            if (otra && casiIgual(serie, d.serie)) porque.add("serie casi igual");
            else if (otra) { puntos -= 60; porque.add("otra serie"); }
            if (mismaPersona(persona, d.persona)) { puntos += 40; porque.add("misma persona"); }
            if (mismoCosto(r.costo(), b.getPrecioCompra())) { puntos += 30; porque.add("mismo costo"); }
            if (r.fecha() != null && r.fecha().equals(b.getFechaAdquisicion())) { puntos += 15; porque.add("misma fecha de compra"); }
            out.add(new Candidato(b, puntos, List.copyOf(porque), otra));
        }
        out.sort(Comparator.comparingInt(Candidato::puntos).reversed()
            .thenComparing(c -> Objects.requireNonNullElse(c.bien().getCodigo(), "")));
        return out.size() > MAXIMO ? List.copyOf(out.subList(0, MAXIMO)) : List.copyOf(out);
    }

    /** What is compared of a bien, worked out once for the whole Excel. */
    private static final class Datos {
        final String serie, anterior;
        final Set<String> palabras, persona;
        Datos(Producto p) {
            serie = serieReal(p.getNumeroSerie());
            anterior = numero(JuntarBienes.inventarioAnterior(p));
            String d = p.getDescripcion() == null ? "" : ANTERIOR.matcher(p.getDescripcion()).replaceAll(" ");
            palabras = palabras(p.getNombre() + " " + d + " " + p.getMarca() + " " + p.getModelo());
            persona = palabras(p.getResguardante());
        }
    }

    private static final Pattern ANTERIOR = Pattern.compile("Inventario anterior:[^.]*\\.?");
    private static final Set<String> VACIAS = Set.of(("sin serie marca modelo con de la el los las en color para del por "
        + "cms mts una uno pza piezas pieza inventario anterior tambien tenia numero hoja copia null").split(" "));
    private static final Pattern PALABRA = Pattern.compile("[a-z0-9]+");

    static Set<String> palabras(String t) {
        Set<String> out = new HashSet<>();
        Matcher m = PALABRA.matcher(Busqueda.plana(t));
        while (m.find()) {
            String w = m.group();
            if (w.length() > 2 && !VACIAS.contains(w) && !w.chars().allMatch(Character::isDigit)) out.add(w);
        }
        return out;
    }

    /** Of the words of the shorter one, how many are in the other. */
    static double parecido(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        Set<String> chico = a.size() <= b.size() ? a : b, grande = chico == a ? b : a;
        long comunes = chico.stream().filter(grande::contains).count();
        return (double) comunes / chico.size();
    }

    /** Two words of the name in common, or the whole name when it is one word. */
    static boolean mismaPersona(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) return false;
        long comunes = a.stream().filter(b::contains).count();
        return comunes >= 2 || comunes == Math.min(a.size(), b.size());
    }

    static boolean mismoCosto(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(BigDecimal.ONE) > 0 && a.subtract(b).abs().compareTo(BigDecimal.ONE) < 0;
    }

    private static final Pattern SIN_SERIE = Pattern.compile(
        "(SERIE\\s*\\S{1,6}|S/?S|SIN SERIE|SIN NUMERO DE SERIE|SIN NUM.*|N/?A|NO TIENE|NO VISIBLE|PND|S/?N|0+)");

    /** A serie that tells a bien apart: in capitals, letters and digits only; null for «SERIE 31»,
     *  «S/N» and the like, and for anything shorter than five. */
    static String serieReal(String s) {
        String t = Busqueda.plana(s).toUpperCase(Locale.ROOT).trim();
        if (t.isEmpty() || SIN_SERIE.matcher(t).matches()) return null;
        String k = t.replaceAll("[^A-Z0-9]", "");
        return k.length() >= 5 && !k.matches("(.)\\1+") ? k : null;
    }

    /** Two series of eight or more that differ in at most two letters (1CZ00000AB and 1C2D0000AB): a
     *  slip when typing it, or the next bien of the same purchase; either way, Patrimonio looks. */
    static boolean casiIgual(String a, String b) {
        if (a.length() < 8 || b.length() < 8 || Math.abs(a.length() - b.length()) > 2) return false;
        int[] antes = new int[b.length() + 1], ahora = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) antes[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            ahora[0] = i;
            for (int j = 1; j <= b.length(); j++)
                ahora[j] = Math.min(Math.min(ahora[j - 1], antes[j]) + 1, antes[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = antes; antes = ahora; ahora = t;
        }
        return antes[b.length()] <= 2;
    }

    /** An old número to compare: lowercase and without spaces; null when empty. */
    static String numero(String n) {
        if (n == null) return null;
        String k = n.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        return k.isEmpty() ? null : k;
    }
}
