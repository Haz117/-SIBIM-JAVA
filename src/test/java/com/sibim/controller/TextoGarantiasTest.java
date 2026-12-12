package com.sibim.controller;

import com.sibim.model.Producto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 11-dic-2026: Inicio and the bell said «1 garantía por vencer» for a silla whose warranty
 *  ended 93 days before. */
class TextoGarantiasTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 11);

    private static Producto vence(LocalDate fecha) {
        Producto p = new Producto();
        p.setFechaVencimiento(fecha);
        return p;
    }

    @Test
    void unaQueYaVencio_diceVencidaYNoPorVencer() {
        assertEquals("1 garantía vencida",
            DashboardController.textoGarantias(List.of(vence(LocalDate.of(2026, 9, 9))), HOY));
    }

    @Test
    void lasQueVencenPronto_siguenDiciendoPorVencer() {
        assertEquals("2 garantías por vencer",
            DashboardController.textoGarantias(List.of(vence(HOY), vence(HOY.plusDays(20))), HOY));
        assertEquals("1 garantía por vencer",
            DashboardController.textoGarantias(List.of(vence(HOY.plusDays(3))), HOY));
    }

    /** 12-dic-2026: the banner of Inicio had said «1 garantía vencida — requiere atención» for 94 days. */
    @Test
    void laQueVencioHaceMasDe30Dias_yaNoSeAnuncia() {
        Producto vieja = vence(HOY.minusDays(94)), limite = vence(HOY.minusDays(30)), ayer = vence(HOY.minusDays(1)), pronto = vence(HOY.plusDays(10));
        assertEquals(List.of(limite, ayer, pronto),
            com.sibim.service.ProductoService.porAvisar(List.of(vieja, limite, ayer, pronto), HOY));
    }

    @Test
    void deLasDos_seDicenAparte() {
        assertEquals("2 garantías vencidas · 1 por vencer",
            DashboardController.textoGarantias(List.of(
                vence(HOY.minusDays(1)), vence(HOY.minusDays(40)), vence(HOY.plusDays(10))), HOY));
    }
}
