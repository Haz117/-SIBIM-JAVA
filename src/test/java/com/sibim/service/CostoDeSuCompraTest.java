package com.sibim.service;

import com.sibim.model.Producto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 19-nov-2026: bienes of one purchase with the same name and different costos — 7 without the
 *  IVA their twins have, others with a digit typed wrong, and centavos that are only rounding. */
class CostoDeSuCompraTest {

    private static Producto bien(String codigo, String nombre, String folio, String costo) {
        Producto p = new Producto();
        p.setId(codigo); p.setCodigo(codigo); p.setNombre(nombre); p.setFolioFiscal(folio);
        p.setPrecioCompra(new BigDecimal(costo));
        return p;
    }

    private static final String F1 = "A0000000-0000-4000-8000-000000000001", F2 = "A0000000-0000-4000-8000-000000000002",
        F3 = "A0000000-0000-4000-8000-000000000003";

    @Test
    void sinIva_conElNumeroMalTecleado_yLosCentavosNoCuentan() {
        List<Producto> todos = List.of(
            bien("PRUE/01", "ANAQUEL DE 5 REPISAS", F1, "3180.69"), bien("PRUE/02", "anaquel de 5 repisas", F1, "3180.69"),
            bien("PRUE/03", "ANAQUEL DE 5 REPISAS", F1, "3689.60"),
            // Another name in the same factura: its own costo.
            bien("PRUE/04", "SILLA DE VISITA", F1, "481.40"),
            bien("PRUE/05", "MESA DE TRABAJO", F2, "12905.00"), bien("PRUE/06", "MESA DE TRABAJO", F2, "12905.00"),
            bien("PRUE/07", "MESA DE TRABAJO", F2, "1905.00"),
            bien("PRUE/08", "SILLA", F3, "676.76"), bien("PRUE/09", "SILLA", F3, "676.77"));

        List<CostoDeSuCompra.Grupo> grupos = CostoDeSuCompra.grupos(todos);

        assertEquals(2, grupos.size(), "los centavos son redondeo: " + grupos);
        CostoDeSuCompra.Grupo iva = grupos.get(0);
        assertTrue(iva.faltaIva(), "primero los que no tienen el IVA");
        assertEquals(0, new BigDecimal("3689.60").compareTo(iva.propuesto()));
        assertEquals(List.of("PRUE/01", "PRUE/02"), iva.cambian(iva.propuesto()).stream().map(Producto::getCodigo).toList());
        assertEquals("2 × $3,180.69 · 1 × $3,689.60", iva.resumen());

        CostoDeSuCompra.Grupo mesa = grupos.get(1);
        assertFalse(mesa.faltaIva());
        assertEquals(0, new BigDecimal("12905.00").compareTo(mesa.propuesto()), "el que tienen más");
        assertEquals(3, CostoDeSuCompra.cuantos(grupos));

        var renglones = CostoDeSuCompra.renglones(Map.of(mesa, new BigDecimal("12905.00")));
        assertEquals(1, renglones.size());
        assertEquals("PRUE/07", renglones.get(0).bien().getCodigo());
        assertEquals(0, new BigDecimal("12905.00").compareTo(renglones.get(0).nuevo().getPrecioCompra()));
        assertEquals(List.of(EditarVarios.Dato.COSTO), renglones.get(0).cambian());
    }

    /** 1-dic-2026: 3 of the 8 without IVA had a word more or less in the name than their twins. */
    @Test
    void sinIva_aunqueElNombreCambieUnaPalabra_peroNoOtroTipoDeBien() {
        List<Producto> todos = List.of(
            bien("PRUE/21", "VENTILADOR DE TORRE 40 PULGADAS", F1, "1110.40"),
            bien("PRUE/22", "VENTILADOR TORRE 40 PULGADAS", F1, "1288.06"), bien("PRUE/23", "VENTILADOR TORRE 40 PULGADAS", F1, "1288.06"),
            // A desk that happens to cost what a chair does plus 16 %: another kind of bien.
            bien("PRUE/24", "SILLA", F2, "100.00"), bien("PRUE/25", "ESCRITORIO", F2, "116.00"));

        List<CostoDeSuCompra.Grupo> grupos = CostoDeSuCompra.grupos(todos);

        assertEquals(1, grupos.size(), grupos.toString());
        assertTrue(grupos.get(0).faltaIva());
        assertEquals("VENTILADOR DE TORRE 40 PULGADAS", grupos.get(0).nombre());
        assertEquals(List.of("PRUE/21"), grupos.get(0).cambian(grupos.get(0).propuesto()).stream().map(Producto::getCodigo).toList());
        assertEquals(1, CostoDeSuCompra.cuantos(grupos));
    }

    /** One without the IVA is said once, though its twins are some of its name and some of another. */
    @Test
    void elQueYaEstaEnSuGrupo_noSaleOtraVez() {
        List<Producto> todos = List.of(
            bien("PRUE/31", "CASCO", F1, "3568.65"), bien("PRUE/32", "CASCO", F1, "4139.63"), bien("PRUE/33", "CASCO DE MOTO", F1, "4139.63"));
        assertEquals(1, CostoDeSuCompra.grupos(todos).size());
        assertEquals(1, CostoDeSuCompra.cuantos(CostoDeSuCompra.grupos(todos)));
    }

    @Test
    void alGuardar_avisaSiLeFaltaElIva_oSiEsOtroCosto() {
        List<Producto> todos = List.of(bien("PRUE/41", "CASCO PARA MOTOCICLETA", F1, "4139.63"),
            bien("PRUE/42", "CASCO PARA MOTOCICLETA", F1, "4139.63"), bien("PRUE/43", "CHALECO", F1, "900.00"));

        var sinIva = CostoDeSuCompra.alGuardar(bien(null, "CASCO PARA MOTOCICLETA", F1, "3568.65"), null, todos).orElseThrow();
        assertTrue(sinIva.faltaIva());
        assertEquals(0, new BigDecimal("4139.63").compareTo(sinIva.costo()));
        assertEquals(2, sinIva.otros().size());
        assertTrue(CostoDeSuCompra.alGuardar(bien(null, "CASCO DE MOTO", F1, "3568.65"), null, todos).orElseThrow().faltaIva(),
            "con otro nombre, pero lo mismo sin IVA");

        var otro = CostoDeSuCompra.alGuardar(bien(null, "casco para motocicleta", F1, "413.96"), null, todos).orElseThrow();
        assertFalse(otro.faltaIva(), "un número mal tecleado");

        assertTrue(CostoDeSuCompra.alGuardar(bien(null, "CASCO PARA MOTOCICLETA", F1, "4139.63"), null, todos).isEmpty());
        assertTrue(CostoDeSuCompra.alGuardar(bien(null, "CASCO PARA MOTOCICLETA", F1, "4139.10"), null, todos).isEmpty(), "centavos");
        assertTrue(CostoDeSuCompra.alGuardar(bien(null, "CASCO PARA MOTOCICLETA", F2, "3568.65"), null, todos).isEmpty(), "otra compra");
        assertTrue(CostoDeSuCompra.alGuardar(bien(null, "CASCO PARA MOTOCICLETA", F1, "0"), null, todos).isEmpty(), "sin costo");
        assertTrue(CostoDeSuCompra.alGuardar(bien(null, "SILLA", F1, "500.00"), null, todos).isEmpty(), "ninguno se llama así");
    }

    @Test
    void alEditar_soloSiEsteGuardadoLoPoneAsi_ySiNoEsLaCorreccion() {
        Producto a = bien("PRUE/51", "CASCO", F1, "3568.65"), b = bien("PRUE/52", "CASCO", F1, "4139.63");
        List<Producto> todos = List.of(a, b, bien("PRUE/53", "CASCO", F1, "4139.63"));

        Producto otroColor = a.copia();
        otroColor.setColor("NEGRO");
        assertTrue(CostoDeSuCompra.alGuardar(otroColor, a, todos).isEmpty(), "no cambió ni el costo ni la compra");
        Producto suFolio = a.copia();
        Producto sinFolio = a.copia();
        sinFolio.setFolioFiscal(null);
        assertTrue(CostoDeSuCompra.alGuardar(suFolio, sinFolio, todos).orElseThrow().faltaIva(), "ahora se sabe con quién se compró");

        // All of them without it: raising one to the IVA is the correction, offered to the rest afterwards.
        List<Producto> todosSin = List.of(bien("PRUE/61", "MESA", F2, "1000.00"), bien("PRUE/62", "MESA", F2, "1000.00"));
        Producto conIva = todosSin.get(0).copia();
        conIva.setPrecioCompra(new BigDecimal("1160.00"));
        assertTrue(CostoDeSuCompra.alGuardar(conIva, todosSin.get(0), todosSin).isEmpty());
        assertTrue(CostoDeSuCompra.alGuardar(bien(null, "MESA", F2, "1160.00"), null, todosSin).isEmpty(), "al nuevo no le falta nada");
        // It had the costo of the others and somebody gives it another on purpose.
        Producto aProposito = todosSin.get(0).copia();
        aProposito.setPrecioCompra(new BigDecimal("1250.00"));
        assertTrue(CostoDeSuCompra.alGuardar(aProposito, todosSin.get(0), todosSin).isEmpty());
    }

    @Test
    void poner_llevaElValorResidualQueEraEl15PorCiento_yDejaElEscritoAMano() {
        Producto p = bien("PRUE/71", "CASCO", F1, "3568.65");
        p.setValorResidual(new BigDecimal("535.30"));
        CostoDeSuCompra.poner(p, new BigDecimal("4139.63"));
        assertEquals(0, new BigDecimal("4139.63").compareTo(p.getPrecioCompra()));
        assertEquals(0, new BigDecimal("4139.63").compareTo(p.getPrecioVenta()));
        assertEquals(0, new BigDecimal("620.94").compareTo(p.getValorResidual()));

        Producto aMano = bien("PRUE/72", "CASCO", F1, "3568.65");
        aMano.setValorResidual(new BigDecimal("100.00"));
        CostoDeSuCompra.poner(aMano, new BigDecimal("4139.63"));
        assertEquals(0, new BigDecimal("100.00").compareTo(aMano.getValorResidual()));
    }

    @Test
    void otraCompraOSinCosto_noSeJuntan() {
        List<Producto> todos = List.of(
            bien("PRUE/11", "LAPTOP", F1, "15000.00"), bien("PRUE/12", "LAPTOP", F2, "17400.00"),
            bien("PRUE/13", "LAPTOP", F3, "0"), bien("PRUE/14", "LAPTOP", F3, "15000.00"));
        assertTrue(CostoDeSuCompra.grupos(todos).isEmpty());
    }
}
