package com.sibim.repository;

import com.sibim.model.Movimiento;
import com.sibim.model.enums.TipoMovimiento;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** 4-dic-2026: the tabs of Movimientos without a database (demo, sin conexión) — the same rows
 *  as the SQL of {@link MovimientoRepository#condicion}. */
class MovimientosPestanasTest {

    @Test
    void movimientos_porRecibirYRecibidos() {
        Movimiento porRecibir = mov(TipoMovimiento.TRANSFERENCIA, Movimiento.ESTADO_APROBADO, null);
        Movimiento recibido = mov(TipoMovimiento.TRANSFERENCIA, Movimiento.ESTADO_APROBADO, LocalDateTime.of(2026, 12, 3, 9, 0));
        Movimiento sinAprobar = mov(TipoMovimiento.TRANSFERENCIA, Movimiento.ESTADO_PENDIENTE, null);
        Movimiento entrada = mov(TipoMovimiento.ENTRADA, null, null);

        var r = MovimientoRepository.Recepcion.POR_RECIBIR;
        assertTrue(MovimientoRepository.cumple(porRecibir, r));
        assertFalse(MovimientoRepository.cumple(recibido, r));
        assertFalse(MovimientoRepository.cumple(sinAprobar, r), "falta que lo aprueben");
        assertFalse(MovimientoRepository.cumple(entrada, r));
        r = MovimientoRepository.Recepcion.RECIBIDOS;
        assertTrue(MovimientoRepository.cumple(recibido, r));
        assertFalse(MovimientoRepository.cumple(porRecibir, r));
        assertTrue(MovimientoRepository.cumple(entrada, null), "Todos");
    }

    private static Movimiento mov(TipoMovimiento tipo, String estado, LocalDateTime recibido) {
        Movimiento m = new Movimiento();
        m.setTipo(tipo);
        m.setEstado(estado);
        m.setRecibidoEn(recibido);
        return m;
    }
}
