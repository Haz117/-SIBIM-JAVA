package com.sibim.util;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The name a person reads for a file SIBIM just made (7-dic-2026): «Resguardo»,
 * «Ficha TES/12», «Inventario fotográfico» — not «sibim_resguardo_5187070986004325316.pdf»,
 * which is what {@code File.createTempFile} leaves. And the name «Guardar como…»
 * proposes: «Resguardo 07-12-2026.pdf».
 */
public final class NombreDelArchivo {

    private NombreDelArchivo() {}

    /** Whole names first (the longest that the file's words start with wins). */
    private static final Map<String, String> FRASES = new LinkedHashMap<>();
    static {
        FRASES.put("auditoria consolidada", "Auditoría consolidada");
        FRASES.put("bienes baja", "Bienes dados de baja");
        FRASES.put("acta baja", "Acta de baja");
        FRASES.put("dictamen baja en blanco", "Dictamen de baja en blanco");
        FRASES.put("dictamen baja", "Dictamen de baja");
        FRASES.put("solicitud baja", "Solicitud de baja");
        FRASES.put("candidatos baja", "Candidatos a baja");
        FRASES.put("cambio resguardante", "Cambio de resguardante");
        FRASES.put("saldos cuenta conac", "Saldos por cuenta CONAC");
        FRASES.put("relacion bienes muebles", "Relación de bienes muebles");
        FRASES.put("cuentas por area", "Cuentas por área");
        FRASES.put("entrega recepcion", "Entrega-recepción");
        FRASES.put("inventario fotografico", "Inventario fotográfico");
        FRASES.put("fichas tecnicas", "Fichas técnicas");
        FRASES.put("ficha qr", "Ficha con QR");
        FRASES.put("conteo fisico", "Conteo físico");
        FRASES.put("situacion vehiculos", "Situación de los vehículos");
        FRASES.put("etiquetas qr", "Etiquetas QR");
        FRASES.put("etiquetas fisicas", "Etiquetas físicas");
        FRASES.put("guia rapida sibim", "Guía rápida");
        FRASES.put("guia rapida", "Guía rápida");
        FRASES.put("dashboard", "Panel ejecutivo");
        FRASES.put("paginas", "Documento");
        FRASES.put("lote", "Documentos");
        FRASES.put("fact", "Factura");
    }

    /** Single words with their accents. */
    private static final Map<String, String> PALABRAS = Map.ofEntries(
        Map.entry("auditoria", "auditoría"), Map.entry("depreciacion", "depreciación"),
        Map.entry("distribucion", "distribución"), Map.entry("tecnica", "técnica"),
        Map.entry("tecnicas", "técnicas"), Map.entry("fotografico", "fotográfico"),
        Map.entry("situacion", "situación"), Map.entry("vehiculos", "vehículos"),
        Map.entry("guia", "guía"), Map.entry("rapida", "rápida"), Map.entry("recepcion", "recepción"),
        Map.entry("fisico", "físico"), Map.entry("fisicas", "físicas"), Map.entry("prestamo", "préstamo"),
        Map.entry("prestamos", "préstamos"), Map.entry("area", "área"), Map.entry("conac", "CONAC"),
        Map.entry("qr", "QR"), Map.entry("relacion", "relación"), Map.entry("paginas", "páginas"));

    /** «Resguardo», «Ficha TES/12», «Inventario»: what the file is, for a person. */
    public static String titulo(File archivo) {
        return archivo == null ? "Archivo" : titulo(archivo.getName());
    }

    static String titulo(String nombre) {
        String base = nombre;
        int punto = base.lastIndexOf('.');
        if (punto > 0) base = base.substring(0, punto);
        // A name someone wrote (no underscores, no «sibim»), e.g. one saved earlier: as it is.
        boolean deSibim = base.toLowerCase(Locale.ROOT).startsWith("sibim") || base.contains("_");
        if (!deSibim) return base.isBlank() ? "Archivo" : base.trim();

        base = base.replaceFirst("(?i)^sibim[_-]*", "");
        // createTempFile's random number, then a yyyyMMdd some reports add: both go.
        String antes;
        do {
            antes = base;
            base = base.replaceFirst("[_-]+\\d{6,}$", "").replaceFirst("[_-]+$", "").replaceFirst("^\\d{6,}$", "");
        } while (!base.equals(antes));
        String[] partes = base.split("[_\\-]+");
        List<String> palabras = new ArrayList<>();
        for (String p : partes) if (!p.isBlank()) palabras.add(p);
        if (palabras.isEmpty()) return "Archivo";

        String minus = String.join(" ", palabras).toLowerCase(Locale.ROOT);
        String frase = null;
        int usadas = 0;
        for (Map.Entry<String, String> e : FRASES.entrySet()) {
            String k = e.getKey();
            if ((minus.equals(k) || minus.startsWith(k + " ")) && k.split(" ").length > usadas) {
                frase = e.getValue();
                usadas = k.split(" ").length;
            }
        }
        StringBuilder sb = new StringBuilder();
        if (frase != null) sb.append(frase);
        List<String> resto = palabras.subList(usadas, palabras.size());
        for (int i = 0; i < resto.size(); i++) {
            String w = resto.get(i);
            // «TES_12» was the code TES/12 (the reports write «/» as «_» in file names).
            if (w.matches("[A-Z]{2,}") && i + 1 < resto.size() && resto.get(i + 1).matches("\\d+")) {
                agregar(sb, w + "/" + resto.get(i + 1));
                i++;
                continue;
            }
            if (w.matches(".*[A-Z].*") && !w.equals(capital(w.toLowerCase(Locale.ROOT)))) {
                agregar(sb, w);                     // a code or a name in capitals: as written
                continue;
            }
            String bajo = w.toLowerCase(Locale.ROOT);
            agregar(sb, PALABRAS.getOrDefault(bajo, bajo));
        }
        String t = sb.toString().trim();
        return t.isEmpty() ? "Archivo" : capital(t);
    }

    private static void agregar(StringBuilder sb, String w) {
        if (!sb.isEmpty()) sb.append(' ');
        sb.append(w);
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** «Resguardo 07-12-2026.pdf»: what «Guardar como…» proposes (no «/», which Windows refuses). */
    public static String paraGuardar(File archivo, LocalDate dia) {
        String nombre = archivo == null ? "archivo" : archivo.getName();
        int punto = nombre.lastIndexOf('.');
        String ext = punto > 0 ? nombre.substring(punto).toLowerCase(Locale.ROOT) : "";
        String t = titulo(nombre).replaceAll("[\\\\/:*?\"<>|]", "-");
        return t + " " + String.format("%02d-%02d-%d", dia.getDayOfMonth(), dia.getMonthValue(), dia.getYear()) + ext;
    }

    /** The same name in {@code carpeta}, with « (2)», « (3)»… if it is taken there. */
    public static File libre(File carpeta, String nombre) {
        File f = new File(carpeta, nombre);
        if (!f.exists()) return f;
        int punto = nombre.lastIndexOf('.');
        String base = punto > 0 ? nombre.substring(0, punto) : nombre;
        String ext = punto > 0 ? nombre.substring(punto) : "";
        for (int n = 2; ; n++) {
            f = new File(carpeta, base + " (" + n + ")" + ext);
            if (!f.exists()) return f;
        }
    }

    /** «58 KB», «1.4 MB». */
    public static String tamano(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return (bytes / 1024) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
    }

    /** «PDF», «Excel», «CSV». */
    public static String tipo(File archivo) {
        String n = archivo == null ? "" : archivo.getName().toLowerCase(Locale.ROOT);
        if (n.endsWith(".pdf")) return "PDF";
        if (n.endsWith(".xlsx") || n.endsWith(".xls")) return "Excel";
        if (n.endsWith(".csv")) return "CSV";
        if (n.endsWith(".zip")) return "ZIP";
        int punto = n.lastIndexOf('.');
        return punto > 0 ? n.substring(punto + 1).toUpperCase(Locale.ROOT) : "Archivo";
    }
}
