package com.sibim.controller;

import com.sibim.model.Movimiento;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 11-dic-2026: Mercado Municipal has 35 bienes of its separation and a transfer of 1-dic «Por recibir».
 *  The button of the área closes only the separation's; the transfer keeps its acuse. */
class PorRecibirGrupoTest {

    private static Movimiento m(String motivo) {
        Movimiento x = new Movimiento();
        x.setMotivo(motivo);
        return x;
    }

    @Test
    void conSeparacionYOtra_elBotonMarcaSoloLasDeLaSeparacion() {
        Movimiento a = m("Separación del Mercado Municipal de Reglamentos, Comercio y Espectáculos");
        Movimiento b = m("Separación del Mercado Municipal de Reglamentos, Comercio y Espectáculos");
        Movimiento otra = m("REASIGNACIÓN");
        List<Movimiento> suyos = List.of(a, otra, b);
        assertEquals("Marcar las 2 sin entrega", PorRecibirDialog.rotulo(suyos));
        assertEquals(List.of(a, b), PorRecibirDialog.delBoton(suyos));

        assertEquals("Marcar 1 sin entrega", PorRecibirDialog.rotulo(List.of(a, otra)));
        assertEquals(List.of(a), PorRecibirDialog.delBoton(List.of(a, otra)));
    }

    @Test
    void sinSeparacion_confirmaTodas() {
        Movimiento x = m("REASIGNACIÓN"), y = m(null);
        assertEquals("Confirmar las 2", PorRecibirDialog.rotulo(List.of(x, y)));
        assertEquals(List.of(x, y), PorRecibirDialog.delBoton(List.of(x, y)));
        assertEquals("Confirmar la", PorRecibirDialog.rotulo(List.of(x)));
    }
}
