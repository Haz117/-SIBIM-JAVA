package com.sibim.service;

import com.sibim.model.AuditLog;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Auditoría told as a story by day (2-dic-2026), without a database. */
class HistoriaAuditoriaTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 1, 23, 39, 10);

    private static AuditLog entrada(String entidad, String accion, String nombre, String detalle, LocalDateTime t) {
        AuditLog a = new AuditLog();
        a.setEntidad(entidad); a.setAccion(accion); a.setEntidadNombre(nombre); a.setDetalle(detalle);
        a.setEntidadId("id-" + nombre); a.setUsuarioNombre("Administrador del Sistema"); a.setCreadoEn(t);
        return a;
    }

    private static List<AuditLog> cambioDePersona(String numero, LocalDateTime t) {
        return List.of(
            entrada("resguardo", "actualizar", "PERSONA QUE RECIBE",
                "Resguardo RSG-2026-000205: se agregó " + numero + " SILLA PARA OFICINA (lo tenía PERSONA QUE ENTREGA) · Entrega a quien lo usa", t),
            entrada("resguardo", "actualizar", "PERSONA QUE ENTREGA",
                "Resguardo RSG-2026-000203: se quitó " + numero + " SILLA PARA OFICINA (pasó a PERSONA QUE RECIBE) · Entrega a quien lo usa", t),
            entrada("producto", "actualizar", "SILLA PARA OFICINA",
                "Datos del bien actualizados · número " + numero + " · Recursos Materiales y Patrimonio · Cambió: resguardante (PERSONA QUE ENTREGA → PERSONA QUE RECIBE)", t.minusSeconds(1)));
    }

    @Test
    void unCambioDePersona_sonTresEntradas_yUnSoloRenglon() {
        List<HistoriaAuditoria.Evento> ev = HistoriaAuditoria.eventos(cambioDePersona("RMP/01", T));
        assertEquals(1, ev.size());
        HistoriaAuditoria.Evento e = ev.get(0);
        assertEquals("producto", e.principal().getEntidad(), "se cuenta desde el bien");
        assertEquals(2, e.juntos().size());
        assertEquals("RMP/01 SILLA PARA OFICINA pasó de PERSONA QUE ENTREGA a PERSONA QUE RECIBE", e.texto());
        assertEquals("Entrega a quien lo usa · RSG-2026-000203 → RSG-2026-000205 · Recursos Materiales y Patrimonio · Administrador del Sistema", e.meta());
        assertEquals("mdi2s-swap-horizontal", e.icono());
        assertTrue(e.frase().stream().anyMatch(p -> p.estilo() == HistoriaAuditoria.Estilo.PERSONA && p.texto().equals("PERSONA QUE RECIBE")));
    }

    @Test
    void noSeJuntaLoDeOtroBien_niLoDeOtraHora() {
        List<AuditLog> entradas = new java.util.ArrayList<>(cambioDePersona("RMP/01", T));
        // RMP/010 isn't RMP/01; an hour later is another change.
        entradas.add(entrada("resguardo", "actualizar", "OTRA", "Resguardo RSG-2026-000300: se agregó RMP/010 MESA (lo tenía X)", T));
        entradas.add(entrada("resguardo", "actualizar", "OTRA", "Resguardo RSG-2026-000301: se quitó RMP/01 SILLA PARA OFICINA (pasó a Y)", T.plusHours(1)));
        List<HistoriaAuditoria.Evento> ev = HistoriaAuditoria.eventos(entradas);
        assertEquals(3, ev.size());
        assertEquals(2, ev.get(0).juntos().size());
        assertTrue(ev.get(1).juntos().isEmpty());
        assertEquals("Resguardo RSG-2026-000300 de OTRA: se agregó RMP/010 MESA (lo tenía X)", ev.get(1).texto());
    }

    @Test
    void lasFrases_dicenLoQuePaso() {
        assertEquals("RMP/30 SILLA: foto quitada", texto(entrada("producto", "actualizar", "SILLA",
            "Datos del bien actualizados · número RMP/30 · Área · Cambió: foto quitada", T)));
        assertEquals("RMP/30 SILLA: cambió proveedor y folio fiscal", texto(entrada("producto", "actualizar", "SILLA",
            "Datos del bien actualizados · número RMP/30 · Área · Cambió: proveedor (sin dato → OFFICE DEPOT), folio fiscal (sin dato → EA2C)", T)));
        assertEquals("RMP/30 SILLA: color de NEGRO a GRIS", texto(entrada("producto", "actualizar", "SILLA",
            "Datos del bien actualizados · número RMP/30 · Área · Cambió: color (NEGRO → GRIS)", T)));
        assertEquals("SILLA: precio de compra de $2,299.00 a $1,339.30", texto(entrada("producto", "cambio_precio", "SILLA",
            "Precio de compra: $2,299.00 → $1,339.30", T)));
        assertEquals("Se registró RCE/85 TALADRO", texto(entrada("producto", "crear", "TALADRO",
            "Bien registrado · número RCE/85 · Reglamentos, Comercio y Espectáculos", T)));
        assertEquals("Administrador del Sistema entró a SIBIM", texto(entrada("sesion", "login", "Administrador del Sistema",
            "Inicio de sesión — base de datos", T)));
        HistoriaAuditoria.Evento baja = HistoriaAuditoria.eventos(List.of(entrada("producto", "eliminar", "SILLA OPERATIVA",
            "Repetido: es el mismo bien que SOP/16", T))).get(0);
        assertEquals("Se eliminó SILLA OPERATIVA", baja.texto());
        assertTrue(baja.meta().startsWith("Repetido: es el mismo bien que SOP/16"), baja.meta());
    }

    @Test
    void elPrecio_vaALaTablaDeCambios() {
        AuditLog a = entrada("producto", "cambio_precio", "SILLA", "Precio de compra: $2,299.00 → $1,339.30", T);
        List<LecturaAuditoria.Cambio> c = HistoriaAuditoria.cambios(a, LecturaAuditoria.de(a));
        assertEquals(List.of(new LecturaAuditoria.Cambio("precio de compra", "$2,299.00", "$1,339.30")), c);
    }

    @Test
    void cadaDiaConSuEncabezado() {
        List<AuditLog> e = List.of(
            entrada("sesion", "login", "A", "Inicio de sesión", T.plusDays(1)),
            entrada("sesion", "login", "B", "Inicio de sesión", T),
            entrada("sesion", "logout", "B", "Cierre de sesión", T.minusHours(1)));
        List<HistoriaAuditoria.Renglon> r = HistoriaAuditoria.conDias(HistoriaAuditoria.eventos(e));
        assertEquals(5, r.size());
        assertInstanceOf(HistoriaAuditoria.Dia.class, r.get(0));
        assertInstanceOf(HistoriaAuditoria.Dia.class, r.get(2));
        LocalDate hoy = LocalDate.of(2026, 12, 2);
        assertArrayEquals(new String[]{"HOY", "miércoles 2 de diciembre"}, HistoriaAuditoria.nombreDelDia(hoy, hoy));
        assertArrayEquals(new String[]{"AYER", "martes 1 de diciembre"}, HistoriaAuditoria.nombreDelDia(hoy.minusDays(1), hoy));
        assertEquals("LUNES 30 DE NOVIEMBRE", HistoriaAuditoria.nombreDelDia(hoy.minusDays(2), hoy)[0]);
        assertEquals("MIÉRCOLES 31 DE DICIEMBRE DE 2025", HistoriaAuditoria.nombreDelDia(LocalDate.of(2025, 12, 31), hoy)[0]);
    }

    @Test
    void enumera() {
        assertEquals("color", HistoriaAuditoria.enumera(List.of("color")));
        assertEquals("color y marca", HistoriaAuditoria.enumera(List.of("color", "marca")));
        assertEquals("a, b, c y 2 datos más", HistoriaAuditoria.enumera(List.of("a", "b", "c", "d", "e")));
    }

    private static String texto(AuditLog a) {
        return HistoriaAuditoria.eventos(List.of(a)).get(0).texto();
    }
}
