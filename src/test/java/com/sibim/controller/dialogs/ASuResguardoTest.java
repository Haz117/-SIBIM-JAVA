package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.service.ResguardoService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 30-nov-2026: of 31 bienes registered that month with a resguardante, none in a resguardo. After
 *  saving one, the resguardo its person already has in its área is offered. */
class ASuResguardoTest {

    private static final String AREA = "Seguridad Pública — Área Operativa";

    private static Producto bien(String id, String quien, String area) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo("PRUE/" + id); p.setNombre("CASCO"); p.setResguardante(quien); p.setArea(area);
        p.setStockActual(1);
        return p;
    }

    private static Resguardo resguardo(String numero, String quien, String area, String estado, String... ids) {
        Resguardo r = new Resguardo();
        r.setId(numero); r.setNumero(numero); r.setResguardanteNombre(quien); r.setResguardanteArea(area); r.setEstado(estado);
        r.setItems(java.util.Arrays.stream(ids).map(id -> {
            ResguardoItem it = new ResguardoItem();
            it.setProductoId(id);
            return it;
        }).toList());
        return r;
    }

    private static String ofrece(Producto antes, Producto p, List<Resguardo> rs, Producto... inventario) {
        return ASuResguardo.paraOfrecer(antes, p, rs, List.of(inventario)).map(Resguardo::getNumero).orElse(null);
    }

    @Test
    void elQueSuPersonaYaTieneEnEsaArea_aunqueEsteEnOtroOrden() {
        List<Resguardo> rs = List.of(
            resguardo("R-1", "EJEMPLO FICTICIO ANA", AREA, Resguardo.ESTADO_ACTIVO, "90", "91"),
            resguardo("R-2", "ANA EJEMPLO FICTICIO", "Tesorería Municipal", Resguardo.ESTADO_ACTIVO, "92"),
            resguardo("R-3", "LUIS PRUEBA SOTO", AREA, Resguardo.ESTADO_CANCELADO, "93"));
        assertEquals("R-1", ofrece(null, bien("1", "ANA EJEMPLO FICTICIO", AREA), rs));
        assertNull(ofrece(null, bien("2", "LUIS PRUEBA SOTO", AREA), rs), "el suyo está cancelado");
        assertNull(ofrece(null, bien("3", "ANA EJEMPLO FICTICIO", "Contraloría Municipal"), rs), "ahí no tiene");
        assertNull(ofrece(null, bien("4", " ", AREA), rs));
        assertNull(ofrece(null, bien("90", "ANA EJEMPLO FICTICIO", AREA), rs), "ya está en uno");
        Producto deBaja = bien("5", "ANA EJEMPLO FICTICIO", AREA);
        deBaja.setFechaBaja(LocalDate.of(2026, 12, 1));
        assertNull(ofrece(null, deBaja, rs));
    }

    @Test
    void alEditar_soloSiCambioQuienLoTiene() {
        List<Resguardo> rs = List.of(resguardo("R-11", "ANA EJEMPLO FICTICIO", AREA, Resguardo.ESTADO_ACTIVO, "90"));
        Producto ahora = bien("1", "ANA EJEMPLO FICTICIO", AREA);
        assertNull(ofrece(bien("1", "ANA EJEMPLO FICTICIO", AREA), ahora, rs));
        assertNull(ofrece(bien("1", "EJEMPLO FICTICIO ANA", AREA), ahora, rs), "la misma, en otro orden");
        assertEquals("R-11", ofrece(bien("1", null, AREA), ahora, rs));
        assertEquals("R-11", ofrece(bien("1", "LUIS PRUEBA SOTO", AREA), ahora, rs));
    }

    /** A resguardo of vehicles only prints the municipio's vehicle sheet: a chair in it, and it no longer does. */
    @Test
    void losVehiculosAparte() {
        Producto camioneta = bien("80", "ANA EJEMPLO FICTICIO", AREA), otra = bien("81", "ANA EJEMPLO FICTICIO", AREA);
        camioneta.setClaveArmonizada("1.2.4.4.1.541");
        otra.setClaveArmonizada("1.2.4.4.1.541");
        Resguardo deVehiculos = resguardo("R-21", "ANA EJEMPLO FICTICIO", AREA, Resguardo.ESTADO_ACTIVO, "80");
        assertNull(ofrece(null, bien("1", "ANA EJEMPLO FICTICIO", AREA), List.of(deVehiculos), camioneta));
        Resguardo deMuebles = resguardo("R-22", "ANA EJEMPLO FICTICIO", AREA, Resguardo.ESTADO_ACTIVO, "90");
        assertEquals("R-22", ofrece(null, bien("1", "ANA EJEMPLO FICTICIO", AREA), List.of(deVehiculos, deMuebles), camioneta));
        assertNull(ofrece(null, otra, List.of(deVehiculos, deMuebles), camioneta, otra), "un vehículo lleva el suyo");
    }

    @Test
    void laPregunta_diceElFolio_cuantosTiene_yElNombreSiEstaEscritoDeOtraForma() {
        Resguardo r = resguardo("RSG-2026-000901", "EJEMPLO FICTICIO ANA", AREA, Resguardo.ESTADO_ACTIVO, "90", "91");
        String otra = ASuResguardo.pregunta(bien("1", "ANA EJEMPLO FICTICIO", AREA), r);
        assertTrue(otra.contains("RSG-2026-000901") && otra.contains("2 bienes") && otra.contains("a nombre de EJEMPLO FICTICIO ANA")
            && otra.contains("PRUE/1") && otra.contains("toma el nombre"), otra);
        String igual = ASuResguardo.pregunta(bien("1", "Ejemplo Ficticio Ana", AREA), r);
        assertFalse(igual.contains("a nombre de"), igual);
    }

    @Test
    void elRenglon_llevaLasPiezasDelLote() {
        Producto lote = bien("1", "ANA EJEMPLO FICTICIO", AREA);
        lote.setStockActual(18);
        assertEquals(18, ResguardoService.renglon(lote).getCantidad());
        lote.setStockActual(0);
        assertEquals(1, ResguardoService.renglon(lote).getCantidad());
    }
}
