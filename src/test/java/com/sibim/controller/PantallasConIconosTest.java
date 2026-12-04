package com.sibim.controller;

import com.sibim.model.Comodato;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.util.CeldaDosLineas;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** 4-dic-2026: the icons and tabs of Bienes «A» in the other lists — what each tab holds and
 *  which drawing and words each row gets. */
class PantallasConIconosTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 4);

    @Test
    void alertas_cuantoFalta() {
        assertNull(AlertasColumnSetup.falta(null, HOY));
        assertEquals(new AlertasColumnSetup.Falta("Vencida hace 5 días", "cell-badge-danger", "mdi2s-shield-alert-outline"),
            AlertasColumnSetup.falta(HOY.minusDays(5), HOY));
        assertEquals("Venció ayer", AlertasColumnSetup.falta(HOY.minusDays(1), HOY).texto());
        assertEquals("Vence hoy", AlertasColumnSetup.falta(HOY, HOY).texto());
        assertEquals("cell-badge-danger", AlertasColumnSetup.falta(HOY, HOY).clase());
        assertEquals("Falta 1 día", AlertasColumnSetup.falta(HOY.plusDays(1), HOY).texto());
        assertEquals(new AlertasColumnSetup.Falta("Faltan 30 días", "cell-badge-warning", "mdi2c-clock-outline"),
            AlertasColumnSetup.falta(HOY.plusDays(30), HOY));
        assertEquals(new AlertasColumnSetup.Falta("Faltan 1,200 días", "cell-badge-muted", "mdi2c-clock-outline"),
            AlertasColumnSetup.falta(HOY.plusDays(1200), HOY), "lejos: en gris y con sus miles");
    }

    @Test
    void bajas_elDibujoDelMotivo_yLasPestanas() {
        assertEquals("mdi2h-hammer-wrench", BajasController.iconoDeMotivo("Inservible"));
        assertEquals("mdi2t-timer-sand", BajasController.iconoDeMotivo("OBSOLETO"));
        assertEquals("mdi2a-alert-octagon-outline", BajasController.iconoDeMotivo("Robo"));
        assertEquals("mdi2m-map-marker-question-outline", BajasController.iconoDeMotivo("Extravío"), "con o sin acento");
        assertEquals("mdi2f-fire", BajasController.iconoDeMotivo("Siniestro"));
        assertEquals("mdi2f-file-document-edit-outline", BajasController.iconoDeMotivo(null));

        Producto enProceso = new Producto();
        enProceso.setFechaBaja(HOY);
        Producto definitiva = new Producto();
        definitiva.setFechaBaja(HOY);
        definitiva.setBajaDefinitivaFecha(HOY);
        assertTrue(BajasController.enPestana(enProceso, BajasController.EN_PROCESO));
        assertFalse(BajasController.enPestana(enProceso, BajasController.DEFINITIVAS));
        assertTrue(BajasController.enPestana(definitiva, BajasController.DEFINITIVAS));
        assertFalse(BajasController.enPestana(definitiva, BajasController.EN_PROCESO));
        assertTrue(BajasController.enPestana(definitiva, BajasController.TODAS));
    }

    @Test
    void prestamos_cadaPestanaSusRenglones() {
        Prestamo prestado = new Prestamo();
        prestado.setEstado(Prestamo.ESTADO_ACTIVO);
        prestado.setFechaDevolucionPrevista(LocalDate.now().plusDays(10));
        Prestamo vencido = new Prestamo();
        vencido.setEstado(Prestamo.ESTADO_ACTIVO);
        vencido.setFechaDevolucionPrevista(LocalDate.now().minusDays(1));
        Prestamo devuelto = new Prestamo();
        devuelto.setEstado(Prestamo.ESTADO_DEVUELTO);
        devuelto.setFechaDevolucionPrevista(LocalDate.now().minusDays(30));

        assertTrue(PrestamosController.enEstado(prestado, PrestamosController.PRESTADOS));
        assertFalse(PrestamosController.enEstado(vencido, PrestamosController.PRESTADOS), "el vencido va en su pestaña");
        assertTrue(PrestamosController.enEstado(vencido, PrestamosController.VENCIDOS));
        assertFalse(PrestamosController.enEstado(devuelto, PrestamosController.VENCIDOS), "devuelto ya no está vencido");
        assertTrue(PrestamosController.enEstado(devuelto, PrestamosController.DEVUELTOS));
        assertTrue(PrestamosController.enEstado(devuelto, BaseDocumentController.TODOS_LOS_ESTADOS));
        assertTrue(PrestamosController.enEstado(devuelto, null));
    }

    @Test
    void comodatos_cadaPestanaSusRenglones() {
        Comodato vigente = comodato(Comodato.ESTADO_VIGENTE, LocalDate.now().plusMonths(6));
        Comodato pasado = comodato(Comodato.ESTADO_VIGENTE, LocalDate.now().minusDays(3));
        Comodato rescindido = comodato(Comodato.ESTADO_RESCINDIDO, null);
        Comodato concluido = comodato(Comodato.ESTADO_CONCLUIDO, LocalDate.now().minusDays(3));

        assertTrue(ComodatosController.enEstado(vigente, ComodatosController.VIGENTES));
        assertFalse(ComodatosController.enEstado(pasado, ComodatosController.VIGENTES));
        assertTrue(ComodatosController.enEstado(pasado, ComodatosController.VENCIDOS), "vigente con la fecha pasada");
        assertFalse(ComodatosController.enEstado(concluido, ComodatosController.VENCIDOS), "concluido no se vence");
        assertTrue(ComodatosController.enEstado(concluido, ComodatosController.CONCLUIDOS));
        assertTrue(ComodatosController.enEstado(rescindido, ComodatosController.RESCINDIDOS));
        assertTrue(ComodatosController.enEstado(rescindido, BaseDocumentController.TODOS_LOS_ESTADOS));
    }

    private static Comodato comodato(String estado, LocalDate fin) {
        Comodato c = new Comodato();
        c.setEstado(estado);
        c.setFechaFin(fin);
        return c;
    }

    @Test
    void elDibujoDeLaCategoria_diceQueEsAlPasar() {
        CeldaDosLineas.Lineas l = CeldaDosLineas.Lineas.de("SILLA", "Tesorería").conCategoria("  Mobiliario  ", "#3B82F6");
        assertEquals("Mobiliario", l.queEs());
        assertEquals("#3B82F6", l.color());
        assertNotNull(l.icono());
        assertEquals("Sin categoría", CeldaDosLineas.Lineas.de("SILLA", null).conCategoria(null, null).queEs());
        assertEquals("Sin categoría", CeldaDosLineas.Lineas.de("SILLA", null).conCategoria(" ", null).queEs());
        CeldaDosLineas.Lineas despues = l.conIconoAbajo("mdi2b-barcode").marcada(CeldaDosLineas.GRIS);
        assertEquals("Mobiliario", despues.queEs(), "lo demás no lo borra");
        assertNull(CeldaDosLineas.Lineas.de("A", "B").queEs());
    }
}
