package com.sibim.util;

import com.sibim.model.Producto;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What someone wrote in a search box, and whether a text answers it: without accents or capitals
 * and with its words in any order. The windows searched so already; the big screens did not
 * (14-dic-2026: «hernandez» found 200 of its 286 bienes and «camara» 52 of 86, because the rest
 * have the accent, «silla negro» none, and no vehicle was found by its placas).
 *
 * <p>A text answers when it has what was written as it was written, or all its words. A word of one
 * or two letters counts only whole («hp», not «cHaPa») and a number only where a number begins
 * («905», not «1905»), so a factura «A 667» doesn't bring half the inventory. The SQL of the same
 * rule is {@code com.sibim.repository.Like#busca}.
 */
public final class Busqueda {

    /** Said between the words without meaning anything: «silla de oficina» is «silla oficina». */
    private static final Set<String> SOBRAN = Set.of("de", "del", "la", "las", "el", "los", "y", "en", "con", "para", "por");

    /** One of the words: whole, at the beginning of a word, or anywhere in it. */
    public record Palabra(String texto, boolean alInicio, boolean entera) {
        /** As a regular expression (of Java and of PostgreSQL), or null when it is enough that it is there. */
        public String regex() {
            return !alInicio ? null : "(^|[^a-z0-9])" + texto + (entera ? "([^a-z0-9]|$)" : "");
        }

        boolean en(String plano) {
            for (int i = plano.indexOf(texto); i >= 0; i = plano.indexOf(texto, i + 1)) {
                int fin = i + texto.length();
                if ((!alInicio || i == 0 || !signo(plano.charAt(i - 1)))
                    && (!entera || fin == plano.length() || !signo(plano.charAt(fin)))) return true;
            }
            return false;
        }

        private static boolean signo(char c) { return c >= 'a' && c <= 'z' || c >= '0' && c <= '9'; }
    }

    private final String frase, signos, sinEspacios, codigo;
    private final List<Palabra> palabras;

    private Busqueda(String escrito) {
        frase = plana(escrito).trim().replaceAll("\\s+", " ");
        signos = ProductoUtils.sinSignos(frase);
        sinEspacios = ProductoUtils.sinEspacios(escrito);
        codigo = ProductoUtils.claveCodigo(escrito);
        List<Palabra> p = new ArrayList<>();
        for (String w : frase.split("[\\s,;]+")) {
            if (w.isEmpty() || SOBRAN.contains(w)) continue;
            boolean limpia = w.matches("[a-z0-9]+"), corta = w.length() <= 2;
            p.add(new Palabra(w, limpia && (corta || w.matches("[0-9]+")), limpia && corta));
        }
        palabras = p.size() > 1 ? List.copyOf(p) : List.of();
    }

    public static Busqueda de(String escrito) { return new Busqueda(escrito == null ? "" : escrito); }

    /** Nothing written: everything answers. */
    public boolean vacia() { return frase.isEmpty(); }

    /** As it was written, without accents or capitals. */
    public String frase() { return frase; }

    /** Its words when there is more than one to look for apart; empty otherwise. */
    public List<Palabra> palabras() { return palabras; }

    /** Only its letters and digits, to find «A 667» written «A667»; "" when they are fewer than three. */
    public String signos() { return signos.length() >= 3 ? signos : ""; }

    /** When it is a número, as SIBIM writes it («sop 5» is «SOP/05»); null otherwise. */
    public String codigo() { return codigo; }

    /** Without spaces, as the old inventory numbers are compared. */
    public String sinEspacios() { return sinEspacios; }

    /** Whether these texts (those of one row) answer. */
    public boolean en(String... campos) { return en(campos, SIN_MAS); }

    private static final String[] SIN_MAS = {};

    private boolean en(String[] campos, String[] soloParaPalabras) {
        if (vacia()) return true;
        String plano = unidos(campos);
        if (palabras.isEmpty()) return plano.contains(frase);
        String todo = soloParaPalabras.length == 0 ? plano : plano + "\n" + unidos(soloParaPalabras);
        return todo.contains(frase) || palabras.stream().allMatch(p -> p.en(todo));
    }

    /**
     * Whether a bien answers: what Bienes searches in, the same in every list. Its área, its color
     * and its placas count among several words («silla tesorería», «nissan AB12345») and the área
     * alone does not: «seguridad» would bring nine hundred.
     */
    public boolean enBien(Producto p) {
        if (vacia() || codigo != null && codigo.equalsIgnoreCase(p.getCodigo())) return true;
        String placas = ProductoUtils.placas(p);
        if (en(new String[]{p.getNombre(), p.getCodigo(), p.getProveedor(), p.getUbicacion(), p.getResguardante(), p.getMarca(),
                p.getModelo(), p.getNumeroSerie(), p.getNumeroFactura(), p.getFolioFiscal(), p.getClaveSiacor(), p.getNoMotor(),
                p.getNoTarjetaCirculacion(), p.getNoPolizaSeguro()},
            new String[]{p.getArea(), p.getColor(), placas})) return true;
        if (!signos().isEmpty())
            for (String v : new String[]{p.getCodigo(), p.getNumeroSerie(), p.getNumeroFactura(), p.getFolioFiscal(), placas})
                if (v != null && ProductoUtils.sinSignos(v).contains(signos)) return true;
        return ProductoUtils.anteriorContiene(p, sinEspacios);
    }

    /** What the bien answered by when neither its nombre, its código nor its resguardante say so
     *  («Placas AB12345», «Serie 5CG1…»), to show it next to it; null when they do. */
    public String porQue(Producto p) {
        if (vacia() || codigo != null && codigo.equalsIgnoreCase(p.getCodigo()) || en(p.getNombre(), p.getCodigo(), p.getResguardante(), p.getArea(), p.getUbicacion())) return null;
        String placas = ProductoUtils.placas(p);
        String[][] datos = {{"Placas", placas}, {"Serie", p.getNumeroSerie()}, {"Factura", p.getNumeroFactura()},
            {"Folio fiscal", p.getFolioFiscal()}, {"SIACOR", p.getClaveSiacor()}, {"Marca", p.getMarca()}, {"Modelo", p.getModelo()},
            {"Motor", p.getNoMotor()}, {"Tarjeta de circulación", p.getNoTarjetaCirculacion()}, {"Póliza", p.getNoPolizaSeguro()},
            {"Proveedor", p.getProveedor()}};
        for (String[] d : datos)
            if (d[1] != null && !d[1].isBlank()
                && (en(d[1]) || !signos().isEmpty() && ProductoUtils.sinSignos(d[1]).contains(signos))) return d[0] + " " + d[1].trim();
        return ProductoUtils.anteriorContiene(p, sinEspacios) ? "Antes " + ProductoUtils.inventarioAnterior(p) : null;
    }

    private static String unidos(String[] campos) {
        StringBuilder t = new StringBuilder();
        for (String c : campos) if (c != null && !c.isEmpty()) t.append(t.isEmpty() ? "" : "\n").append(c);
        return plana(t.toString());
    }

    // Once: a list of three thousand bienes is gone through on each pause while typing.
    private static final java.util.regex.Pattern ACENTOS = java.util.regex.Pattern.compile("\\p{M}+");

    /** Lowercase and without accents: «Cámara» is «camara». */
    public static String plana(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(Locale.ROOT);
        for (int i = 0; i < t.length(); i++)
            if (t.charAt(i) > 127) return ACENTOS.matcher(Normalizer.normalize(t, Normalizer.Form.NFD)).replaceAll("");
        return t;
    }
}
