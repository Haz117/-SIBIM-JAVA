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
}
