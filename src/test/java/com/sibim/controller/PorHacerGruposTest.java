package com.sibim.controller;

import com.sibim.service.CalidadDatosService.PorHacer;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 12-nov-2026: «Por hacer» goes by kind of work and in the order it is best done. */
class PorHacerGruposTest {

    private static PorHacer p(String abrir) {
        return new PorHacer(1, abrir == null ? "días sin respaldo" : abrir, "Ir", "productos", abrir);
    }

    @Test
    void cadaTareaVaEnSuGrupo_yElFolioFiscalVaPrimero() {
        assertEquals(PorHacerPanel.Grupo.PRIMERO, PorHacerPanel.grupo(p(null)), "el respaldo atrasado");
        assertEquals(PorHacerPanel.Grupo.PRIMERO, PorHacerPanel.grupo(p("solicitudes")));
        assertEquals(PorHacerPanel.Grupo.RAPIDO, PorHacerPanel.grupo(p("proveedores")));
        assertEquals(PorHacerPanel.Grupo.CAPTURA, PorHacerPanel.grupo(p("completar:PRECIO")));
        assertEquals(PorHacerPanel.Grupo.CAPTURA, PorHacerPanel.grupo(p("formatos")));
        assertEquals(PorHacerPanel.Grupo.SEGUIMIENTO, PorHacerPanel.grupo(p("etiquetas")));

        List<String> rapidos = List.of(p("series"), p("unir"), p("factura"), p("proveedores"), p("seguro")).stream()
            .sorted(Comparator.comparingInt(PorHacerPanel::orden)).map(PorHacer::abrir).toList();
        assertEquals(List.of("seguro", "proveedores", "factura", "unir", "series"), rapidos, "lo seguro (con el folio fiscal) primero");
        List<String> captura = List.of(p("completar:PRECIO"), p("completar:FOLIO_REVISAR"), p("formatos")).stream()
            .sorted(Comparator.comparingInt(PorHacerPanel::orden)).map(PorHacer::abrir).toList();
        assertEquals(List.of("completar:FOLIO_REVISAR", "formatos", "completar:PRECIO"), captura);
    }

    /** 24-nov-2026: «Completar por factura», «por grupos» and the photos are captured with the
     *  factura or the bien in view, in that order; «Lo seguro» is proposed by SIBIM. */
    @Test
    void facturaGruposYFotosSeCapturan_yLoSeguroSePropone() {
        for (String a : List.of("porfactura", "grupos", "fotoscarpeta"))
            assertEquals(PorHacerPanel.Grupo.CAPTURA, PorHacerPanel.grupo(p(a)), a);
        assertEquals(PorHacerPanel.Grupo.RAPIDO, PorHacerPanel.grupo(p("seguro")));
        List<String> captura = List.of(p("completar:PRECIO"), p("completar:FOLIO_REVISAR"), p("grupos"), p("porfactura")).stream()
            .sorted(Comparator.comparingInt(PorHacerPanel::orden)).map(PorHacer::abrir).toList();
        assertEquals(List.of("porfactura", "grupos", "completar:FOLIO_REVISAR", "completar:PRECIO"), captura);
    }

    /** 11-dic-2026: the bienes of a separated área still «Por recibir» are followed up first: two clicks close them. */
    @Test
    void lasSeparacionesPorCerrar_sonSeguimiento_antesDeLosEquipos() {
        List<PorHacer> lista = PorHacerPanel.conEquipos(2, PorHacerPanel.conSeparaciones(75, List.of(p("etiquetas"))));
        PorHacer sep = lista.stream().filter(x -> "por-recibir".equals(x.abrir())).findFirst().orElseThrow();
        assertEquals(75, sep.cantidad());
        assertEquals("movimientos", sep.vista());
        assertTrue(sep.titulo().contains("sin entrega física"), sep.titulo());
        assertEquals(PorHacerPanel.Grupo.SEGUIMIENTO, PorHacerPanel.grupo(sep));
        assertEquals(List.of("por-recibir", "etiquetas", "equipos"), lista.stream()
            .sorted(Comparator.comparingInt(PorHacerPanel::orden)).map(PorHacer::abrir).toList());
        assertSame(List.of(), PorHacerPanel.conSeparaciones(0, List.of()));
    }

    /** 14-dic-2026: a week after making the accounts, 52 of the 58 áreas had not entered, and «Por hacer» didn't say so. */
    @Test
    void lasAreasQueNoEntran_vanPrimeroEnParaSeguir_yAbrenElAvance() {
        List<PorHacer> lista = PorHacerPanel.conAreas(52, PorHacerPanel.conSeparaciones(75, List.of(p("etiquetas"))));
        PorHacer areas = lista.stream().filter(x -> "avance".equals(x.abrir())).findFirst().orElseThrow();
        assertEquals(52, areas.cantidad());
        assertEquals("organigrama", areas.vista());
        assertEquals(PorHacerPanel.Grupo.SEGUIMIENTO, PorHacerPanel.grupo(areas));
        assertEquals(List.of("avance", "por-recibir", "etiquetas"), lista.stream()
            .sorted(Comparator.comparingInt(PorHacerPanel::orden)).map(PorHacer::abrir).toList());
        assertSame(List.of(), PorHacerPanel.conAreas(0, List.of()));
    }

    /** 12-dic-2026: folded, as it starts on a low screen, the line says what goes first. */
    @Test
    void plegado_diceLoPrimeroYCuantoMas() {
        PorHacer aviso = new PorHacer(1, "bien que su área dice que no es suyo", "Revisar avisos", "productos", "observados");
        assertEquals("Lo primero: 1 bien que su área dice que no es suyo", PorHacerPanel.plegada(List.of(aviso)));
        assertEquals("Lo primero: 1 bien que su área dice que no es suyo · y 2 cosas más",
            PorHacerPanel.plegada(List.of(p("etiquetas"), p("completar:PRECIO"), aviso)));
    }

    /** 19-nov-2026: «Se arreglan en un momento» had 9 tasks; 4 show and «Ver 5 más», but one more
     *  than 4 shows whole (a link for one task is no saving), and a kind left open shows all. */
    @Test
    void cuatroALaVista_yVerLasDemas() {
        assertEquals(4, PorHacerPanel.aLaVista(9, false));
        assertEquals(9, PorHacerPanel.aLaVista(9, true));
        assertEquals(5, PorHacerPanel.aLaVista(5, false));
        assertEquals(3, PorHacerPanel.aLaVista(3, false));
    }
}
