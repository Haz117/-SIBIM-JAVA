package com.sibim.service;

import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Resguardos temporales (2-dic-2026), without a database. */
class ResguardoTemporalTest {

    private static ResguardoItem renglon(String codigo, String temporalDe) {
        ResguardoItem it = new ResguardoItem();
        it.setProductoId("id-" + codigo); it.setProductoCodigo(codigo); it.setProductoNombre("SILLA " + codigo);
        it.setTemporalDe(temporalDe);
        if (temporalDe != null) it.setTemporalDesde(LocalDate.of(2026, 12, 1));
        return it;
    }

    private static Resguardo resguardo(String numero, String quien, String estado, ResguardoItem... items) {
        Resguardo r = new Resguardo();
        r.setId("r-" + numero); r.setNumero(numero); r.setResguardanteNombre(quien); r.setEstado(estado);
        r.setItems(new ArrayList<>(List.of(items)));
        return r;
    }

    @Test
    void losTemporalesSeAgrupanPorPersona_aunqueSuCargoEsteEscritoDeDosFormas() {
        Resguardo jm = resguardo("RSG-357", "PERSONA QUE LOS GUARDA", Resguardo.ESTADO_ACTIVO,
            renglon("PRES/47", null), renglon("PRES/67", "PERSONA QUE SE VA · ASESOR TECNICO"));
        Resguardo br = resguardo("RSG-148", "OTRA QUE LOS GUARDA", Resguardo.ESTADO_ACTIVO,
            renglon("PRES/07", "Persona que se va · ASESOR TECNIC0"));
        Resguardo cancelado = resguardo("RSG-100", "ALGUIEN", Resguardo.ESTADO_CANCELADO,
            renglon("PRES/99", "PERSONA QUE SE VA · ASESOR TECNICO"));

        Map<String, List<ResguardoService.Temporal>> g = ResguardoService.temporales(List.of(jm, br, cancelado));

        assertEquals(1, g.size(), "una sola persona: " + g.keySet());
        assertEquals(List.of("PRES/67", "PRES/07"), g.values().iterator().next().stream()
            .map(t -> t.renglon().getProductoCodigo()).toList(), "el cancelado no cuenta");
    }

    @Test
    void laNotaDiceDeQuienEra() {
        String nota = "01/12/2026: se agregó PRES/07 SILLA EJECUTIVA NEGRO. (lo tenía PERSONA QUE SE VA). Motivo: Entrega a quien lo usa. "
            + "01/12/2026: se agregó PRES/09 LAPTOP (15.6\") CON TODO (lo tenía OTRA PERSONA). Motivo: Reacomodo del área.";
        assertEquals("PERSONA QUE SE VA", ResguardoService.nombreEnNota(nota, "PRES/07"));
        assertEquals("OTRA PERSONA", ResguardoService.nombreEnNota(nota, "PRES/09"));
        assertNull(ResguardoService.nombreEnNota(nota, "PRES/0"), "PRES/0 no es PRES/07");
        assertNull(ResguardoService.nombreEnNota(null, "PRES/07"));
    }

    @Test
    void temporalDe_conYSinCargo() {
        Resguardo r = resguardo("RSG-1", " PERSONA QUE SE VA ", Resguardo.ESTADO_ACTIVO);
        assertEquals("PERSONA QUE SE VA", ResguardoService.temporalDe(r));
        r.setResguardanteCargo("ASESOR TECNICO");
        assertEquals("PERSONA QUE SE VA · ASESOR TECNICO", ResguardoService.temporalDe(r));
        assertTrue(renglon("X", "A").isTemporal());
        assertFalse(renglon("X", "  ").isTemporal());
    }
}
