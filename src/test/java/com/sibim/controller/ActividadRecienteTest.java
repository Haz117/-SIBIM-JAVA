package com.sibim.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 30-nov-2026: «Actividad reciente» was 190 px whatever its rows, and the last one showed only its upper half. */
class ActividadRecienteTest {

    @Test
    void laTablaTerminaEnUnRenglonEntero() {
        assertEquals(42 + 5 * 32, DashboardTablaRecienteSetup.altoDeRenglones(190, 42, 32, 8), "filas compactas: 5");
        assertEquals(42 + 3 * 52, DashboardTablaRecienteSetup.altoDeRenglones(190, 42, 52, 8), "normales: 3");
        assertEquals(42 + 3 * 58, DashboardTablaRecienteSetup.altoDeRenglones(190, 42, 58, 8), "cómodas: nunca menos de 3");
    }

    @Test
    void conPocosMovimientos_noDejaRenglonesVacios() {
        assertEquals(42 + 2 * 32, DashboardTablaRecienteSetup.altoDeRenglones(190, 42, 32, 2));
    }
}
