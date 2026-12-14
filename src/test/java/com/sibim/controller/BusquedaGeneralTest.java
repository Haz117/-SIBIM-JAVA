package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Ctrl+K (14-dic-2026): what it finds and in which order. */
class BusquedaGeneralTest {

    private static Producto bien(String codigo, String nombre, String area) {
        Producto p = new Producto();
        p.setId(codigo); p.setCodigo(codigo); p.setNombre(nombre); p.setArea(area);
        return p;
    }

    private static Resguardo resguardo(String numero, String persona, String estado) {
        Resguardo r = new Resguardo();
        r.setNumero(numero); r.setResguardanteNombre(persona); r.setEstado(estado);
        return r;
    }

    private static List<Object> buscar(String q, List<Producto> bienes, List<Resguardo> resguardos) {
        return SearchPaletteDialog.buscar(q, List.of(new SearchPaletteDialog.NavEntry("mdi2b-bell", "Depreciación", null, () -> { })),
            bienes, resguardos, List.of(), Map.of());
    }

    @Test void unVehiculoPorSusPlacas() {
        Producto camioneta = bien("SOP/1", "CAMIONETA", "Obras Públicas");
        camioneta.setDescripcion("Placas: AB12345. Estatus: Funcionando.");
        List<Object> r = buscar("ab-12345", List.of(bien("SOP/2", "MESA", "Obras Públicas"), camioneta), List.of());
        assertEquals(List.of("BIENES", camioneta), r);
    }

    @Test void elCodigoEscritoEnteroVaPrimero() {
        List<Producto> bienes = new ArrayList<>();
        for (String c : new String[]{"SOP/170", "SOP/171", "SOP/17", "SOP/172"}) bienes.add(bien(c, "SILLA", "Obras Públicas"));
        assertEquals("SOP/17", ((Producto) buscar("sop17", bienes, List.of()).get(1)).getCodigo());
    }

    @Test void lasQueNoCabenSeVenEnBienes() {
        List<Producto> bienes = new ArrayList<>();
        for (int i = 1; i <= 40; i++) bienes.add(bien("SOP/" + i, "SILLA", "Obras Públicas"));
        List<Object> r = buscar("silla", bienes, List.of());
        assertEquals("BIENES · 40", r.get(0));
        assertEquals(new SearchPaletteDialog.VerTodos("silla", 40), r.get(r.size() - 1));
        assertEquals(8, r.size());
    }

    /** An área opens Bienes on it; with the bienes of one only (an área's account) there is nothing to choose. */
    @Test void unAreaPorSuNombreSinAcentos() {
        Producto a = bien("TES/1", "MESA", "Tesorería Municipal"), b = bien("SOP/1", "MESA", "Obras Públicas");
        assertEquals(List.of("ÁREAS", new SearchPaletteDialog.Area("Tesorería Municipal", 1)), buscar("tesoreria", List.of(a, b), List.of()));
        assertEquals(List.of(), buscar("tesoreria", List.of(a), List.of()));
    }

    @Test void lasPantallasSinAcentosYLosVigentesPrimero() {
        assertEquals(2, buscar("depreciacion", List.of(), List.of()).size());
        List<Object> r = buscar("ruiz", List.of(), List.of(resguardo("RSG-1", "ANA RUIZ", "CANCELADO"), resguardo("RSG-2", "ANA RUIZ", "ACTIVO")));
        assertEquals("RSG-2", ((Resguardo) r.get(r.indexOf("RESGUARDOS") + 1)).getNumero());
    }

    /** 9-dic-2026: every área was numbered again; a paper of before says the número of another bien. */
    @Test void elQueTuvoAntesEseNumeroVaTrasElQueLoTieneHoy() {
        Producto hoy = bien("SOP/17", "MESA", "Obras Públicas"), antes = bien("SOP/05", "SILLA", "Obras Públicas"),
            otro = bien("SOP/170", "BANCA", "Obras Públicas");
        for (String q : new String[]{"SOP/17", "sop 17", "sop-017"}) {
            List<Object> r = SearchPaletteDialog.buscar(q, List.of(), List.of(otro, antes, hoy), List.of(), List.of(),
                Map.of("SOP/17", Set.of(antes.getId())));
            assertEquals(List.of(hoy, antes), r.subList(1, 3), q);
        }
    }

    @Test void vacioEnsenaLasPantallas() {
        assertEquals("IR A", buscar("  ", List.of(bien("A/1", "MESA", "X")), List.of()).get(0));
    }
}
