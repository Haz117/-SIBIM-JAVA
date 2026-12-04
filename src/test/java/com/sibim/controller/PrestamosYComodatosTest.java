package com.sibim.controller;

import com.sibim.controller.dialogs.SelectorDeBienes;
import com.sibim.model.Comodato;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.service.ComodatoService;
import com.sibim.service.PrestamoService;
import com.sibim.util.DialogUtil;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Préstamos y Comodatos, revisados con datos reales el 2-dic-2026: lo que buscaba mal,
 *  lo que decía «Vencido» de un comodato rescindido y lo que se decía tarde. */
class PrestamosYComodatosTest {

    private static Producto bien(String id, String codigo, String area, String anterior, String serie) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo(codigo); p.setNombre("LIBRERO HORIZONTAL " + codigo); p.setArea(area);
        p.setStockActual(1); p.setResguardante("PERSONA DE PRUEBA");
        if (anterior != null) p.setDescripcion("Inventario anterior: " + anterior + ".");
        p.setNumeroSerie(serie);
        return p;
    }

    private static Prestamo prestamo(String numero, Producto b, String estado) {
        Prestamo p = new Prestamo();
        p.setId("id-" + numero); p.setNumero(numero); p.setProductoId(b.getId()); p.setProductoCodigo(b.getCodigo());
        p.setProductoNombre(b.getNombre()); p.setAreaOrigen("Tesorería Municipal"); p.setAreaDestino("Despacho de Presidencia");
        p.setResponsableNombre("Persona de prueba"); p.setEstado(estado);
        p.setFechaPrestamo(LocalDate.now().minusDays(3)); p.setFechaDevolucionPrevista(LocalDate.now().plusDays(4));
        return p;
    }

    @Test
    void elBuscadorDePrestamosEncuentraPorCodigoAnteriorSerieYSinAcentos() {
        Producto b = bien("b1", "TES/58", "Tesorería Municipal", "STM-02", "6D82SW3");
        Prestamo p = prestamo("PRS-2026-000001", b, Prestamo.ESTADO_ACTIVO);
        List<Prestamo> uno = List.of(p);
        for (String q : List.of("TES/58", "stm-02", "6d82sw3", "tesoreria", "despacho", "PRS-2026", "persona prueba"))
            assertEquals(1, DialogUtil.coincidencias(uno, x -> PrestamosController.textoDeBusqueda(x, b), q).size(), q);
        assertEquals(0, DialogUtil.coincidencias(uno, x -> PrestamosController.textoDeBusqueda(x, b), "catastro").size());
    }

    @Test
    void elBuscadorDeComodatosEncuentraLaEntidadSinAcentosYElAreaDelBien() {
        Producto b = bien("b1", "TES/59", "Tesorería Municipal", "STM-03", null);
        Comodato c = new Comodato();
        c.setNumero("CDT-2026-000001"); c.setProductoId("b1"); c.setProductoCodigo("TES/59"); c.setProductoNombre(b.getNombre());
        c.setEntidadReceptora("Asociación de Colonos"); c.setContactoNombre("Contacto de prueba");
        for (String q : List.of("asociacion", "TES/59", "STM-03", "tesoreria", "colonos contacto"))
            assertEquals(1, DialogUtil.coincidencias(List.of(c), x -> ComodatosController.textoDeBusqueda(x, b), q).size(), q);
    }

    @Test
    void unComodatoRescindidoOConcluidoNoEsVencidoAunqueSuFinYaPaso() {
        Comodato c = new Comodato();
        c.setFechaFin(LocalDate.now().minusDays(5));
        c.setEstado(Comodato.ESTADO_RESCINDIDO);
        assertFalse(c.isVencido());
        assertEquals(Comodato.ESTADO_RESCINDIDO, c.getEstadoEfectivo());
        c.setEstado(Comodato.ESTADO_CONCLUIDO);
        assertFalse(c.isVencido());
        c.setEstado(Comodato.ESTADO_VIGENTE);
        assertTrue(c.isVencido(), "uno vigente con su fin pasado sí está vencido");
    }

    @Test
    void loQueNoSePuedePrestarSeDiceConSuCodigo() {
        Producto b = bien("b1", "TES/58", "Tesorería Municipal", null, null);
        Map<String, String> ocupados = Map.of("b2", "PRS-2026-000003");
        assertEquals("TES/58 ya es de Tesorería Municipal", PrestamoService.porQueNo(b, "Tesorería Municipal", ocupados));
        assertNull(PrestamoService.porQueNo(b, "Despacho de Presidencia", ocupados));
        Producto prestado = bien("b2", "TES/61", "Tesorería Municipal", null, null);
        assertEquals("TES/61 ya está prestado (PRS-2026-000003)", PrestamoService.porQueNo(prestado, "Despacho de Presidencia", ocupados));
        b.setStockActual(0);
        assertEquals("TES/58 tiene cantidad 0", PrestamoService.porQueNo(b, null, ocupados));
    }

    @Test
    void ocupadosSonLosPrestamosAbiertosYLosComodatosVigentes() {
        Producto b1 = bien("b1", "TES/1", "A", null, null), b2 = bien("b2", "TES/2", "A", null, null), b3 = bien("b3", "TES/3", "A", null, null);
        Comodato vigente = new Comodato(); vigente.setProductoId("b3"); vigente.setNumero("CDT-1"); vigente.setEstado(Comodato.ESTADO_VIGENTE);
        Comodato cerrado = new Comodato(); cerrado.setProductoId("b2"); cerrado.setNumero("CDT-2"); cerrado.setEstado(Comodato.ESTADO_CONCLUIDO);
        Map<String, String> m = PrestamoService.ocupados(
            List.of(prestamo("PRS-1", b1, Prestamo.ESTADO_VENCIDO), prestamo("PRS-2", b2, Prestamo.ESTADO_DEVUELTO)),
            List.of(vigente, cerrado));
        assertEquals(Map.of("b1", "PRS-1", "b3", "CDT-1"), m);
    }

    @Test
    void laFechaDeDevolucionNoPuedeSerFuturaNiAntesDelPrestamo() {
        Prestamo p = prestamo("PRS-1", bien("b1", "TES/1", "A", null, null), Prestamo.ESTADO_ACTIVO);
        assertNull(PrestamoService.fechaDeDevolucionInvalida(p, LocalDate.now()));
        assertNotNull(PrestamoService.fechaDeDevolucionInvalida(p, LocalDate.now().plusDays(1)));
        assertNotNull(PrestamoService.fechaDeDevolucionInvalida(p, LocalDate.now().minusDays(10)));
        Comodato c = new Comodato(); c.setFechaInicio(LocalDate.now().minusDays(2));
        assertNull(ComodatoService.fechaDeDevolucionInvalida(c, LocalDate.now()));
        assertNotNull(ComodatoService.fechaDeDevolucionInvalida(c, LocalDate.now().minusDays(3)));
    }

    @Test
    void elEstadoSeDiceConPalabras() {
        LocalDate hoy = LocalDate.of(2026, 12, 2);
        Prestamo p = prestamo("PRS-1", bien("b1", "TES/1", "A", null, null), Prestamo.ESTADO_ACTIVO);
        p.setFechaDevolucionPrevista(hoy.plusDays(3));
        assertEquals("Prestado · se devuelve en 3 días", PrestamosController.estadoLegible(p, hoy));
        p.setFechaDevolucionPrevista(hoy.minusDays(1));
        assertEquals("Vencido hace 1 día", PrestamosController.estadoLegible(p, hoy));
        p.setEstado(Prestamo.ESTADO_DEVUELTO); p.setFechaDevolucionReal(hoy);
        assertEquals("Devuelto el 02/12/2026", PrestamosController.estadoLegible(p, hoy));
        Comodato c = new Comodato(); c.setEstado(Comodato.ESTADO_VIGENTE);
        assertEquals("Vigente · sin fecha de término", ComodatosController.estadoLegible(c, hoy));
        c.setEstado(Comodato.ESTADO_RESCINDIDO); c.setFechaFin(hoy.minusDays(4));
        assertEquals("Rescindido", ComodatosController.estadoLegible(c, hoy));
    }

    @Test
    void elNumeroExactoVaPrimero_STM02NoEsSTM028() {
        Producto tes16 = bien("b16", "TES/16", "A", "STM-028", null);
        Producto tes58 = bien("b58", "TES/58", "A", "STM-02", null);
        List<Producto> encontrados = List.of(tes16, tes58);
        assertEquals("TES/58", SelectorDeBienes.exactosPrimero(encontrados, "STM-02").get(0).getCodigo());
        assertEquals("TES/58", SelectorDeBienes.exactosPrimero(encontrados, " stm-02 ").get(0).getCodigo());
        assertEquals(encontrados, SelectorDeBienes.exactosPrimero(encontrados, "STM"), "sin exacto, el orden de antes");
        assertEquals("TES/16", SelectorDeBienes.exactosPrimero(List.of(tes58, tes16), "tes/16").get(0).getCodigo());
    }

    @Test
    void bajasYActasBuscanSinAcentosYPorNumeroAnterior() {
        assertTrue(DialogUtil.coincide("Tesorería Municipal · TES/58", "tesoreria tes/58"));
        assertFalse(DialogUtil.coincide("Tesorería Municipal", "catastro"));
        assertTrue(DialogUtil.coincide("cualquier cosa", "  "));
        Producto b = bien("b1", "TES/58", "Tesorería Municipal", "STM-02", "6D82SW3");
        b.setMotivoBaja("Daño irreparable");
        for (String q : List.of("dano", "stm-02", "6d82sw3", "tesoreria"))
            assertTrue(DialogUtil.coincide(BajasController.textoDeBusqueda(b), q), q);
    }

    @Test
    void laColumnaBienLlevaElCodigoPrimero() {
        assertEquals("TES/58 · LIBRERO", PrestamosController.bienConCodigo("TES/58", "LIBRERO"));
        assertEquals("LIBRERO", PrestamosController.bienConCodigo(null, "LIBRERO"));
    }

    /** 3-dic-2026 («A»): each row in two lines; what the second one says. */
    @Test
    void cadaRenglonEnDosLineas() {
        LocalDate hoy = LocalDate.of(2026, 12, 3);
        Prestamo p = prestamo("PRS-1", bien("b1", "RMP/70", "A", null, null), Prestamo.ESTADO_ACTIVO);
        p.setFechaDevolucionPrevista(LocalDate.of(2026, 12, 15));
        com.sibim.util.CeldaDosLineas.Lineas l = PrestamosController.seDevuelve(p, hoy);
        assertEquals("15 dic 2026", l.arriba());
        assertEquals("faltan 12 días", l.abajo());
        assertNull(l.marca());
        p.setFechaDevolucionPrevista(LocalDate.of(2026, 12, 4));
        assertEquals("falta 1 día", PrestamosController.seDevuelve(p, hoy).abajo());
        p.setFechaDevolucionPrevista(LocalDate.of(2026, 12, 2));
        l = PrestamosController.seDevuelve(p, hoy);
        assertEquals("venció ayer", l.abajo());
        assertEquals(com.sibim.util.CeldaDosLineas.TARDE, l.marca(), "lo vencido, en ámbar");
        p.setFechaDevolucionPrevista(LocalDate.of(2026, 11, 30));
        assertEquals("venció hace 3 días", PrestamosController.seDevuelve(p, hoy).abajo());
        p.setEstado(Prestamo.ESTADO_DEVUELTO);
        p.setFechaDevolucionReal(LocalDate.of(2026, 11, 14));
        assertEquals("devuelto el 14 nov", PrestamosController.seDevuelve(p, hoy).abajo());
        assertEquals("Devuelto", PrestamosController.estadoDe(p).palabra());

        Producto b = bien("b2", "MM/32", "A", null, null);
        Prestamo vencido = prestamo("PRS-2", b, Prestamo.ESTADO_VENCIDO);
        assertEquals("Vencido", PrestamosController.estadoDe(vencido).palabra());
        assertEquals("Prestado", PrestamosController.estadoDe(prestamo("PRS-3", b, Prestamo.ESTADO_ACTIVO)).palabra());
        assertEquals("2 prestados · 1 vencido · 1 devuelto", PrestamosController.totales(List.of(
            prestamo("PRS-3", b, Prestamo.ESTADO_ACTIVO), prestamo("PRS-4", b, Prestamo.ESTADO_ACTIVO), vencido, p)));
        assertEquals("Sin préstamos", PrestamosController.totales(List.of()));

        Comodato c = new Comodato();
        c.setEstado(Comodato.ESTADO_VIGENTE);
        c.setFechaInicio(LocalDate.of(2026, 10, 1));
        c.setFechaFin(LocalDate.of(2027, 2, 28));
        l = ComodatosController.periodo(c, hoy);
        assertEquals("1 oct 2026 – 28 feb 2027", l.arriba());
        assertEquals("faltan 87 días", l.abajo());
        c.setFechaFin(LocalDate.of(2026, 11, 30));
        assertEquals("venció hace 3 días", ComodatosController.periodo(c, hoy).abajo());
        c.setEstado(Comodato.ESTADO_CONCLUIDO);
        c.setFechaDevolucionReal(LocalDate.of(2026, 10, 31));
        assertEquals("devuelto el 31 oct", ComodatosController.periodo(c, hoy).abajo());
        assertEquals("Concluido", ComodatosController.estadoDe(c).palabra());
        assertEquals("2 concluidos", ComodatosController.totales(List.of(c, c)));
        c.setContactoNombre("ROSA DEMO");
        c.setContactoCargo("PRESIDENTA DEL COMISARIADO");
        assertEquals("ROSA DEMO · PRESIDENTA DEL COMISARIADO", ComodatosController.contacto(c));

        com.sibim.model.ActaEntregaRecepcion acta = new com.sibim.model.ActaEntregaRecepcion();
        acta.setAlcance(com.sibim.model.ActaEntregaRecepcion.PERSONA);
        acta.setAdminSaliente("ANA EJEMPLO");
        acta.setArea("Despacho de Presidencia");
        acta.setMotivo("Renuncia");
        l = ActasController.queSeEntrega(acta);
        assertEquals("Los bienes de ANA EJEMPLO", l.arriba());
        assertEquals("Despacho de Presidencia · Renuncia", l.abajo());
        assertEquals("mdi2a-account-arrow-right-outline", l.icono(), "quien entrega sus bienes");
        acta.setAlcance(com.sibim.model.ActaEntregaRecepcion.AREA);
        acta.setArea("Rastro Municipal");
        acta.setMotivo("Cambio de titular");
        l = ActasController.queSeEntrega(acta);
        assertEquals("Rastro Municipal", l.arriba());
        assertEquals("El área completa · Cambio de titular", l.abajo());
        acta.setAlcance(com.sibim.model.ActaEntregaRecepcion.MUNICIPIO);
        acta.setMotivo(null);
        assertEquals("Todo el municipio", ActasController.queSeEntrega(acta).arriba());

        assertEquals("Se ven 3 · 5 prestados", BaseDocumentController.cuenta("5 prestados", 3, true, 0));
        assertEquals("2 marcados de 7", BaseDocumentController.cuenta("7 actas", 7, false, 2));
    }
}
