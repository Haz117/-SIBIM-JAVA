package com.sibim.service;

import com.sibim.model.Producto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 14-dic-2026: no bien is without vida útil any more, and 27 names have bienes with two. */
class VidaUtilDeIgualesTest {

    private static Producto bien(String codigo, String nombre, String categoria, Integer anios) {
        Producto p = new Producto();
        p.setId(codigo); p.setCodigo(codigo); p.setNombre(nombre); p.setCategoriaId(categoria); p.setVidaUtilAnios(anios);
        return p;
    }

    private static List<Producto> inventario() {
        Producto deBaja = bien("PRUE/09", "SILLA DE VISITA", "mueble", 3);
        deBaja.setFechaBaja(LocalDate.of(2026, 1, 1));
        return List.of(
            bien("PRUE/10", "SILLA DE VISITA", "mueble", 5), bien("PRUE/02", "silla  de visita", "mueble", 10),
            bien("PRUE/03", "SILLA DE VISITA", "mueble", 10), bien("PRUE/04", "SILLA DE VISITA", "mueble", null), deBaja,
            // The same name in another categoría is another kind of bien.
            bien("PRUE/05", "SILLA DE VISITA", "otro", 3),
            bien("PRUE/06", "ANAQUEL", "mueble", 5), bien("PRUE/07", "ANAQUEL", "mueble", 10),
            bien("PRUE/08", "MESA", "mueble", 10), bien("PRUE/11", "MESA", "mueble", 10));
    }

    @Test
    void elMismoNombreConDistintosAnios_yLaQueTienenMas() {
        List<VidaUtilDeIguales.Grupo> grupos = VidaUtilDeIguales.grupos(inventario(), Map.of());

        assertEquals(List.of("SILLA DE VISITA", "ANAQUEL"), grupos.stream().map(VidaUtilDeIguales.Grupo::nombre).toList());
        VidaUtilDeIguales.Grupo silla = grupos.get(0);
        assertEquals("2 con 10 años · 1 con 5 años", silla.resumen());
        assertEquals("1 con 10 años · 1 con 5 años", grupos.get(1).resumen(), "en empate, la más larga primero");

        var renglones = VidaUtilDeIguales.renglones(Map.of(silla, 10));
        assertEquals(1, renglones.size(), "solo el que no la tiene");
        assertEquals("Vida útil: 5 años → 10 años", renglones.get(0).resumen());
        assertEquals(List.of("PRUE/02", "PRUE/03"),
            VidaUtilDeIguales.renglones(Map.of(silla, 5)).stream().map(r -> r.bien().getCodigo()).toList());
    }

    @Test
    void estanBienAsi_noSeVuelveAPreguntar_hastaQueAparezcaOtraVidaUtil() {
        VidaUtilDeIguales.Grupo silla = VidaUtilDeIguales.grupos(inventario(), Map.of()).get(0);
        Map<String, String> config = Map.of(VidaUtilDeIguales.claveDe(silla), "1");
        assertEquals(List.of("ANAQUEL"), VidaUtilDeIguales.grupos(inventario(), config).stream().map(VidaUtilDeIguales.Grupo::nombre).toList());

        List<Producto> conOtra = new java.util.ArrayList<>(inventario());
        conOtra.add(bien("PRUE/12", "SILLA DE VISITA", "mueble", 2));
        assertEquals(2, VidaUtilDeIguales.grupos(conOtra, config).size(), "con 2 años es otra cosa: se pregunta");
    }
}
