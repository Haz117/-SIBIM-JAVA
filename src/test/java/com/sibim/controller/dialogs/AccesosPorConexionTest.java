package com.sibim.controller.dialogs;

import com.sibim.db.ConexionDelEquipo.Tipo;
import com.sibim.service.AccesosEquipoService.Cuenta;
import com.sibim.service.AccesosEquipoService.Equipo;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 11-dic-2026: before changing Patrimonio's password, which PCs use it and which haven't said yet. */
class AccesosPorConexionTest {

    private static final LocalDateTime AHORA = LocalDateTime.now();

    @Test
    void cadaPcSegunSuUltimoIngreso() {
        List<Cuenta> cuentas = List.of(
            new Cuenta("patrimonio", "Patrimonio", "Recursos Materiales", true, List.of(
                new Equipo("PC-PATRIMONIO", AHORA.minusHours(1), "1.0.54", Tipo.PATRIMONIO),
                new Equipo("PC-MIXTA", AHORA.minusDays(2), "1.0.47", null))),
            new Cuenta("tesoreria", "Tesorería", "Tesorería Municipal", true, List.of(
                // the same PC, later and already with 1.0.54: that is what counts
                new Equipo("pc-mixta", AHORA.minusHours(2), "1.0.54", Tipo.AREAS),
                new Equipo("PC-VIEJA", AHORA.minusDays(3), "1.0.47", null),
                new Equipo("PC-OLVIDADA", AHORA.minusDays(90), "1.0.20", null))),
            new Cuenta("sin.entrar", "Nadie", "Archivo", true, List.of()));

        String t = AccesosEquipoDialog.porConexion(cuentas);
        assertTrue(t.startsWith("Con la conexión de Patrimonio: PC-PATRIMONIO"), t);
        assertTrue(t.contains("con la de las áreas: 1 computadora"), t);
        assertTrue(t.contains("sin dato todavía (abren una versión anterior a la 1.0.54): PC-VIEJA."), t);
        assertFalse(t.contains("PC-OLVIDADA"), "sin usarse en 30 días no detiene a nadie");
    }

    @Test
    void sinEquipos_nadaQueDecir() {
        assertNull(AccesosEquipoDialog.porConexion(List.of(new Cuenta("x", "X", "A", true, List.of()))));
    }

    /** 11-dic-2026 (sample «B»): the four numbers on top of the window. */
    @Test
    void elResumen_cuentaCadaPcUnaVez_ySoloLasCuentasActivas() {
        List<Cuenta> cuentas = List.of(
            new Cuenta("patrimonio", "Patrimonio", "Recursos Materiales", true, List.of(
                new Equipo("PC-1", AHORA.minusHours(1), "1.0.56", Tipo.PATRIMONIO),
                new Equipo("PC-2", AHORA.minusDays(2), "1.0.47", null)), "admin"),
            new Cuenta("tesoreria", "Tesorería", "Tesorería Municipal", true, List.of(
                new Equipo("pc-2", AHORA.minusDays(1), "1.0.47", null)), "secretario"),
            new Cuenta("archivo", "Archivo", "Archivo Municipal", true, List.of(), "direccion"),
            new Cuenta("vieja", "Vieja", "X", false, List.of(), "direccion"));
        var r = AccesosEquipoDialog.resumen(cuentas, AHORA);
        assertEquals(2, r.entraron());
        assertEquals(3, r.activas());
        assertEquals(2, r.computadoras(), "PC-2 y pc-2 son la misma");
        assertEquals(1, r.sinIngreso(), "la cuenta desactivada no cuenta");
        assertEquals(1, r.sinDato());
    }

    @Test
    void hace_comoSeDice() {
        LocalDateTime ahora = LocalDateTime.of(2026, 12, 11, 9, 0);
        assertEquals("hoy", AccesosEquipoDialog.hace(ahora.minusHours(8), ahora));
        assertEquals("ayer", AccesosEquipoDialog.hace(ahora.minusHours(10), ahora));
        assertEquals("hace 5 días", AccesosEquipoDialog.hace(ahora.minusDays(5), ahora));
        assertEquals("—", AccesosEquipoDialog.hace(null, ahora));
    }
}
