package com.sibim.util;

import com.sibim.service.ReporteEtiquetasService;

import java.util.prefs.Preferences;

/**
 * Where the last sheet of labels of each kind was left on this PC, so the next ones start in the
 * places it still has free instead of a new sheet (15-dic-2026: «se desperdicia mucho espacio»).
 * A sheet of sticky labels is not used twice by the printer once it is cut, so only the first free
 * place is kept: the labels go one after another.
 */
public final class HojaDeEtiquetas {

    /** The two kinds of sheet: each one has its own size of label, and its own sheet in the printer. */
    public enum Tipo {
        OFICIAL("oficial", "etiquetas oficiales", ReporteEtiquetasService.ETQ_COLUMNAS, ReporteEtiquetasService.ETQ_POR_HOJA,
            ReporteEtiquetasService.ETQ_MAXIMO),
        QR("qr", "etiquetas QR", ReporteEtiquetasService.QR_COLUMNAS, ReporteEtiquetasService.QR_POR_HOJA,
            ReporteEtiquetasService.QR_MAXIMO);

        final String clave;
        public final String nombre;
        public final int columnas;
        public final int porHoja;
        /** At most this many go in one PDF (the rest are left out by the service). */
        public final int maximo;

        Tipo(String clave, String nombre, int columnas, int porHoja, int maximo) {
            this.clave = clave;
            this.nombre = nombre;
            this.columnas = columnas;
            this.porHoja = porHoja;
            this.maximo = maximo;
        }

        public int filas() { return porHoja / columnas; }
    }

    /** Tests point it elsewhere: what they print would be offered at this PC's next sheet. */
    public static final String PREFS_NODE_PROPERTY = "sibim.etiquetas.prefs";

    private static Preferences prefs() {
        return Preferences.userRoot().node(System.getProperty(PREFS_NODE_PROPERTY, "sibim/etiquetas"));
    }

    private HojaDeEtiquetas() {}

    /** The first free place (0-based) of the last sheet of {@code tipo} printed on this PC;
     *  0 when it was used up, or none was printed yet. */
    public static int libreDesde(Tipo tipo) {
        try {
            int v = prefs().getInt(tipo.clave, 0);
            return v > 0 && v < tipo.porHoja ? v : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** After printing {@code cuantas} labels from place {@code desde}: where the next ones start. */
    public static void recordar(Tipo tipo, int desde, int cuantas) {
        try {
            prefs().putInt(tipo.clave, siguiente(tipo, desde, cuantas));
        } catch (Exception ignored) {
            // Not remembered: the next labels start on a new sheet, as before.
        }
    }

    /** The place after the last label printed, on its sheet; 0 when that sheet was filled. */
    public static int siguiente(Tipo tipo, int desde, int cuantas) {
        int n = Math.max(0, Math.min(cuantas, tipo.maximo));
        int inicio = Math.max(0, Math.min(desde, tipo.porHoja - 1));
        return n == 0 ? inicio : (inicio + n) % tipo.porHoja;
    }

    /** How many of {@code cuantas} labels go in the sheet that starts at {@code desde}. */
    public static int enEsaHoja(Tipo tipo, int desde, int cuantas) {
        return Math.max(0, Math.min(Math.min(cuantas, tipo.maximo), tipo.porHoja - desde));
    }

    /** How many sheets {@code cuantas} labels use when they start at {@code desde}. */
    public static int hojas(Tipo tipo, int desde, int cuantas) {
        int n = Math.min(cuantas, tipo.maximo);
        return n <= 0 ? 0 : (desde + n + tipo.porHoja - 1) / tipo.porHoja;
    }
}
