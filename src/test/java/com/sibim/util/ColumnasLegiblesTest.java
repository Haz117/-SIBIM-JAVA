package com.sibim.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** How the width is shared so that every title is whole and every column in view. */
class ColumnasLegiblesTest {

    private static ColumnasLegibles.Columna col(double original, double titulo) {
        return col(original, original, titulo);
    }

    private static ColumnasLegibles.Columna col(double original, double pref, double titulo) {
        return new ColumnasLegibles.Columna(null, original, pref, Double.MAX_VALUE, titulo);
    }

    private static double[] minimos(List<ColumnasLegibles.Columna> cols, double disponible) {
        double metas = 0, titulos = 0;
        for (var c : cols) { metas += c.meta(); titulos += c.piso(); }
        return ColumnasLegibles.minimos(cols, disponible, metas, titulos);
    }

    private static double suma(double[] xs) {
        double s = 0;
        for (double x : xs) s += x;
        return s;
    }

    @Test
    void conEspacio_cadaColumnaTieneSuTituloYLoQuePidioLaPantalla() {
        double[] m = minimos(List.of(col(160, 80), col(60, 95)), 1000);
        assertEquals(160, m[0], 0.01, "Nombre conserva su mínimo");
        assertEquals(95, m[1], 0.01, "«Cantidad» ya no se corta");
    }

    @Test
    void sinEspacio_lasDeTextoCedenLoQueSobraDeSuTitulo_yNadaSeSaleDeLaTabla() {
        // Bienes at 1366: the free-text columns asked for 160 each; the short ones need their titles.
        var cols = List.of(col(160, 60), col(160, 60), col(60, 95), col(60, 90));
        double[] m = minimos(cols, 400);
        assertEquals(400, suma(m), 0.5, "cabe justo en la tabla");
        assertEquals(95, m[2], 0.01, "el título corto entero");
        assertEquals(90, m[3], 0.01);
        assertTrue(m[0] >= 60 && m[0] < 160, "la de texto cede, sin bajar de su título: " + m[0]);
    }

    @Test
    void niLosTitulosCaben_laTablaQuedaComoLaEscribioLaPantalla() {
        double[] m = minimos(List.of(col(100, 300), col(100, 300)), 400);
        assertArrayEquals(new double[]{100, 100}, m, 0.01);
    }

    @Test
    void losAnchosLlenanLaTablaExacta_sinBajarDelMinimo() {
        var cols = List.of(col(60, 220, 60), col(90, 90, 90), col(60, 170, 100));
        double[] mins = {60, 90, 100};
        double[] w = ColumnasLegibles.anchos(cols, mins, 600);
        assertEquals(600, suma(w), 0.5, "ni falta ni sobra: la última columna queda a la vista");
        for (int i = 0; i < w.length; i++) assertTrue(w[i] >= mins[i], "columna " + i + ": " + w[i]);
        assertTrue(w[0] > w[1], "la que pidió más ancho (Nombre) se lleva más: " + w[0]);
    }

    /** 19-nov-2026: with «Texto: Grande» Movimientos read «Transfere…» and «13 nov 14…»: a fixed
     *  column (a pill, a date) keeps all it asked for; the text ones give up what is missing. */
    @Test
    void unaColumnaFija_noSeEncoge() {
        var tipo = new ColumnasLegibles.Columna(null, 140, 140, Double.MAX_VALUE, 50, true, false);
        var motivo = col(300, 70);
        double[] m = minimos(List.of(tipo, motivo), 300);
        assertEquals(140, m[0], 0.01, "la etiqueta «Transferencia» entera");
        assertEquals(160, m[1], 0.01, "el motivo cede lo que falta");
    }

    /** 30-nov-2026: on a 1920 px screen Movimientos had 270 px for «Transferencia» and the names cut. */
    @Test
    void enUnaPantallaAncha_loQueSobraEsParaLasDeTexto() {
        var nombre = new ColumnasLegibles.Columna(null, 170, 254, 600, 60, false, true);
        var tipo = new ColumnasLegibles.Columna(null, 124, 126, Double.MAX_VALUE, 60, true, false);
        double[] w = ColumnasLegibles.anchos(List.of(nombre, tipo), new double[]{170, 124}, 700);
        assertEquals(574, w[0], 0.5, "todo lo que sobra al nombre");
        assertEquals(126, w[1], 0.5, "la etiqueta se queda con lo que pidió");
        w = ColumnasLegibles.anchos(List.of(nombre, tipo), new double[]{170, 124}, 900);
        assertEquals(600, w[0], 0.5, "hasta su máximo");
        assertEquals(900, suma(w), 0.5, "y lo demás a las otras: la tabla sigue llena");
    }

    @Test
    void elTextoGrande_haceCrecerLoQuePidenLasPantallas() {
        assertEquals(1, EscalaTexto.factor(0));
        assertEquals(1.15, EscalaTexto.factor(1));
        assertEquals(1.3, EscalaTexto.factor(2));
        assertEquals(1, EscalaTexto.factor(9), "fuera de rango, como Normal");
    }
}
