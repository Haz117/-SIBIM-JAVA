package com.sibim.service;

import com.sibim.model.Resguardo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 17-dic-2026: the titular of Reglamentos handed over all his bienes on 7-dic, and the formats still
 *  printed his name ten days later. Made-up names; the notes are the ones «Pasar todo a otra persona»
 *  and «Juntar resguardos» write. */
class TitularesAreaYaEntregaronTest {

    private static final String REG = "Dirección de Reglamentos", CAT = "Dirección de Catastro";

    private static Resguardo r(String area, String nombre, boolean activo, String nota) {
        Resguardo x = new Resguardo();
        x.setResguardanteArea(area);
        x.setResguardanteNombre(nombre);
        x.setEstado(activo ? Resguardo.ESTADO_ACTIVO : "CANCELADO");
        x.setObservaciones(nota);
        return x;
    }

    private static String paso(String fecha, String aQuien) {
        return fecha + ": sus bienes pasaron a " + aQuien + " en el resguardo RSG-2026-000400. Motivo: Cambio de titular.";
    }

    @Test
    void elTitularQueEntregoSusBienes_yAQuienPonerEnSuLugar() {
        var ya = TitularesArea.yaEntregaron(Map.of(REG, "Lic. Beto Prueba Dos"), List.of(
            r(REG, "BETO PRUEBA DOS", false, paso("07/12/2026", "ANA PRUEBA UNO")),
            r(REG, "ANA PRUEBA UNO", true, null)));
        var e = ya.get(REG);
        assertNotNull(e);
        assertEquals("07/12/2026", e.fecha());
        assertEquals("ANA PRUEBA UNO", e.aQuien());
        assertEquals("ANA PRUEBA UNO", e.sugerido());
        assertEquals("entregó sus bienes el 07/12/2026 a ANA PRUEBA UNO", e.texto());
    }

    @Test
    void siQuienLosRecibioTambienLosEntrego_seSugiereQuienLosTieneHoy() {
        var e = TitularesArea.yaEntregaron(Map.of(REG, "BETO PRUEBA DOS"), List.of(
            r(REG, "BETO PRUEBA DOS", false, paso("07/12/2026", "ANA PRUEBA UNO")),
            r(REG, "ANA PRUEBA UNO", false, paso("10/12/2026", "CARLA PRUEBA TRES")),
            r(REG, "CARLA PRUEBA TRES", true, null))).get(REG);
        assertEquals("ANA PRUEBA UNO", e.aQuien());
        assertEquals("CARLA PRUEBA TRES", e.sugerido());
    }

    @Test
    void juntarResguardos_tambienCuentaComoEntregar() {
        var e = TitularesArea.yaEntregaron(Map.of(CAT, "EVA PRUEBA CINCO"), List.of(
            r(CAT, "EVA PRUEBA CINCO", false, "05/12/2026: se juntó en el resguardo RSG-2026-000390 de FER PRUEBA SEIS, "
                + "que recibe los bienes de EVA PRUEBA CINCO."),
            r(CAT, "FER PRUEBA SEIS", true, null))).get(CAT);
        assertEquals("FER PRUEBA SEIS", e.sugerido());
    }

    @Test
    void sinAviso_siSigueConBienes_siNuncaEntrego_oSiFueElQueRecibio() {
        assertEquals(Set.of(), TitularesArea.yaEntregaron(Map.of(REG, "BETO PRUEBA DOS"), List.of(
            r(REG, "BETO PRUEBA DOS", true, null),
            r(REG, "BETO PRUEBA DOS", false, paso("07/12/2026", "ANA PRUEBA UNO")))).keySet(), "aún tiene un resguardo vigente ahí");
        assertEquals(Set.of(), TitularesArea.yaEntregaron(Map.of(REG, "BETO PRUEBA DOS"), List.of()).keySet(), "nunca entregó");
        assertEquals(Set.of(), TitularesArea.yaEntregaron(Map.of(REG, "BETO PRUEBA DOS"), List.of(
            r(REG, "BETO PRUEBA DOS", false, paso("07/12/2026", "BETO PRUEBA DOS")))).keySet(), "la nota del que recibe");
        assertEquals(Set.of(), TitularesArea.yaEntregaron(Map.of(REG, " "), List.of()).keySet());
        assertEquals(Set.of(), TitularesArea.yaEntregaron(Map.of(CAT, "BETO PRUEBA DOS"), List.of(
            r(REG, "BETO PRUEBA DOS", false, paso("07/12/2026", "ANA PRUEBA UNO")))).keySet(), "lo que entregó en otra área");
    }

    @Test
    void sinNadieConLosBienesHoy_noSeSugiereANadie() {
        var e = TitularesArea.yaEntregaron(Map.of(REG, "BETO PRUEBA DOS"), List.of(
            r(REG, "BETO PRUEBA DOS", false, paso("07/12/2026", "ANA PRUEBA UNO")))).get(REG);
        assertEquals("ANA PRUEBA UNO", e.aQuien());
        assertNull(e.sugerido());
    }

    /** The card of Inicio › Por hacer that opens «Datos de los formatos» at the titulares. */
    @Test
    void porHacer_avisaDelTitularQueYaEntrego() {
        var lista = CalidadDatosService.porHacer(List.of(), List.of(
                r(REG, "BETO PRUEBA DOS", false, paso("07/12/2026", "ANA PRUEBA UNO")), r(REG, "ANA PRUEBA UNO", true, null)),
            Set.of(), Map.of(TitularesArea.clave(REG), "BETO PRUEBA DOS"));
        var tarjeta = lista.stream().filter(p -> "titulares".equals(p.abrir())).findFirst().orElseThrow();
        assertEquals(1, tarjeta.cantidad());
        assertEquals("configuracion", tarjeta.vista());
        assertEquals("Cambiar titular", tarjeta.accion());
    }
}
