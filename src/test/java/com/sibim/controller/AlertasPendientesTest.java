package com.sibim.controller;

import com.sibim.model.Producto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 18-nov-2026: Alertas › Pendientes said «2961» (every bien waiting for its área to confirm
 *  its label) and not the 256 without resguardo, which are Patrimonio's to do. */
class AlertasPendientesTest {

    private static Producto bien(String id, String area, String quien, boolean etiquetado) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo("PRU/" + id); p.setNombre("Bien " + id); p.setArea(area);
        p.setResguardante(quien); p.setEtiquetado(etiquetado); p.setStockActual(1);
        return p;
    }

    @Test
    void sinResguardoPrimero_yElNumeroEsLoDePatrimonio() {
        Producto conTodo = bien("1", "Área A", "PERSONA FICTICIA", true);
        Producto soloEtiqueta = bien("2", "Área A", "PERSONA FICTICIA", false);
        Producto sinResguardo = bien("3", "Área B", "PERSONA FICTICIA", false);
        Producto sinNadie = bien("4", "Área B", null, false);
        Producto deBaja = bien("5", "Área B", null, false);
        deBaja.setFechaBaja(LocalDate.of(2026, 10, 1));

        var p = AlertasPatrimonialesSection.pendientes(List.of(conTodo, soloEtiqueta, sinResguardo, sinNadie, deBaja), Set.of("1", "2"));

        assertEquals(3, p.size(), "el de baja no es pendiente; el completo tampoco");
        assertEquals(2, AlertasPatrimonialesSection.contar(p, AlertasPatrimonialesSection.SIN_RESGUARDO));
        assertEquals(1, AlertasPatrimonialesSection.contar(p, AlertasPatrimonialesSection.SIN_RESGUARDANTE));
        assertEquals(3, AlertasPatrimonialesSection.contar(p, AlertasPatrimonialesSection.SIN_ETIQUETAR));
        assertEquals(2, AlertasPatrimonialesSection.dePatrimonio(p), "la etiqueta la confirman las áreas");

        var porArea = AlertasPatrimonialesSection.porArea(p);
        assertEquals("Área B", porArea.get(0).area(), "primero la que tiene más sin resguardo");
        assertEquals(2, porArea.get(0).sinResguardo());
    }

    @Test
    void conLosBienesDeUnaSolaArea_noHayNadaQueAgruparPorArea() {
        var deUna = AlertasPatrimonialesSection.pendientes(List.of(
            bien("1", "Área A", null, false), bien("2", "Área A", null, false)), Set.of());
        assertFalse(AlertasPatrimonialesSection.deVariasAreas(deUna), "una cuenta de área ve una fila que repite el total");

        var deDos = AlertasPatrimonialesSection.pendientes(List.of(
            bien("1", "Área A", null, false), bien("2", "Área B", null, false)), Set.of());
        assertTrue(AlertasPatrimonialesSection.deVariasAreas(deDos));
        assertFalse(AlertasPatrimonialesSection.deVariasAreas(List.of()));
    }

    /** 12-dic-2026: an área read «Pendientes 0 · 0 sin resguardo» over the list of its 34 bienes «Sin etiquetar». */
    @Test
    void elNumeroDeUnArea_sonSusEtiquetas_yElDePatrimonioSusPapeles() {
        var p = AlertasPatrimonialesSection.pendientes(List.of(
            bien("1", "Área A", "PERSONA FICTICIA", false), bien("2", "Área A", "PERSONA FICTICIA", false)), Set.of("1", "2"));
        var deArea = AlertasPatrimonialesSection.resumen(p, false);
        assertEquals(2, deArea.numero());
        assertEquals("etiquetas por confirmar", deArea.detalle());
        assertEquals("2 bienes esperan que confirmes que ya traen su etiqueta pegada", deArea.linea());
        assertEquals(0, AlertasPatrimonialesSection.resumen(p, true).numero(), "a Patrimonio no le toca ninguno");

        var conPapeles = AlertasPatrimonialesSection.pendientes(List.of(
            bien("1", "Área A", "PERSONA FICTICIA", false), bien("2", "Área A", null, true)), Set.of("1"));
        assertEquals("1 etiqueta por confirmar · Patrimonio ve 1 sin resguardo y 1 sin resguardante",
            AlertasPatrimonialesSection.resumen(conPapeles, false).linea());
        assertEquals("1 sin resguardo · 1 sin resguardante · 1 sin etiqueta (la confirman las áreas)",
            AlertasPatrimonialesSection.resumen(conPapeles, true).linea());
        assertEquals("Ya confirmaste todas tus etiquetas · Patrimonio ve 1 sin resguardo",
            AlertasPatrimonialesSection.resumen(AlertasPatrimonialesSection.pendientes(
                List.of(bien("3", "Área A", "PERSONA FICTICIA", true)), Set.of()), false).linea());
    }

    @Test
    void aPatrimonioLeSalenPrimero_losQueNoTienenResguardo() {
        var p = AlertasPatrimonialesSection.pendientes(List.of(
            bien("1", "Área A", "PERSONA FICTICIA", false), bien("2", "Área A", "PERSONA FICTICIA", false),
            bien("3", "Área A", "PERSONA FICTICIA", false)), Set.of("1", "3"));
        java.util.function.Function<List<AlertasPatrimonialesSection.Pendiente>, List<String>> ids =
            l -> l.stream().map(x -> x.producto().getId()).toList();
        assertEquals(List.of("2", "1", "3"), ids.apply(AlertasPatrimonialesSection.enOrden(p, true)));
        assertEquals(List.of("1", "2", "3"), ids.apply(AlertasPatrimonialesSection.enOrden(p, false)), "al área, como venían");
    }

    @Test
    void sinPoderLeerLosResguardos_nadieQuedaSinResguardo() {
        var p = AlertasPatrimonialesSection.pendientes(List.of(bien("1", "Área A", "PERSONA FICTICIA", true)), null);
        assertTrue(p.isEmpty());
    }
}
