package com.sibim.service;

import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ProductoMantenimientoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * MantenimientoService is now a thin mapping layer over
 * ProductoMantenimientoRepository (table producto_mantenimiento, V13) — the
 * actual storage logic lives (and is exercised against a real DB) in
 * ProductoMantenimientoRepositoryIntegrationTest. These tests only cover the
 * record-mapping and delegation this class still does itself.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MantenimientoServiceTest {

    @Mock ProductoMantenimientoRepository mockRepo;
    @Mock AuditLogRepository mockAudit;

    private MantenimientoService service;

    @BeforeEach
    void setUp() {
        service = new MantenimientoService(mockRepo, mockAudit);
    }

    /** Knowing the id of a bien or of an alert of another área is not enough. */
    @Test
    void bienDeOtraArea_niSeVeNiSeModificaSuMantenimiento() throws Exception {
        MantenimientoService ajeno = new MantenimientoService(mockRepo, mockAudit, id -> false);
        when(mockRepo.productoDe("a-1")).thenReturn("p-ajeno");

        assertTrue(ajeno.getAlertas("p-ajeno").isEmpty());
        assertThrows(SecurityException.class, () -> ajeno.agregarAlerta("p-ajeno", "Afinación", LocalDate.now()));
        assertThrows(SecurityException.class, () -> ajeno.marcarCompletada("a-1"));
        assertThrows(SecurityException.class, () -> ajeno.eliminarAlerta("a-1"));
        verify(mockRepo, never()).findByProducto(any());
        verify(mockRepo, never()).agregar(any(), any(), any());
        verify(mockRepo, never()).marcarCompletada(any());
        verify(mockRepo, never()).eliminar(any());
    }

    // ── getAlertas() ─────────────────────────────────────────────────────────

    @Test
    void getAlertas_sinEntradas_retornaListaVacia() {
        when(mockRepo.findByProducto("p1")).thenReturn(List.of());

        assertTrue(service.getAlertas("p1").isEmpty());
    }

    @Test
    void getAlertas_mapeaCamposDelRepositorio() {
        when(mockRepo.findByProducto("p1")).thenReturn(List.of(
            new ProductoMantenimientoRepository.Alerta(
                "a-1", "p1", "Cambiar aceite", LocalDate.of(2026, 12, 1), false)));

        List<MantenimientoService.Alerta> alertas = service.getAlertas("p1");

        assertEquals(1, alertas.size());
        assertEquals("a-1", alertas.get(0).id());
        assertEquals("Cambiar aceite", alertas.get(0).descripcion());
        assertEquals(LocalDate.of(2026, 12, 1), alertas.get(0).fecha());
        assertFalse(alertas.get(0).completada());
    }

    @Test
    void getAlertas_completada_preservaFlag() {
        when(mockRepo.findByProducto("p1")).thenReturn(List.of(
            new ProductoMantenimientoRepository.Alerta(
                "a-2", "p1", "Revisión general", LocalDate.of(2026, 6, 15), true)));

        assertTrue(service.getAlertas("p1").get(0).completada());
    }

    @Test
    void getAlertas_delegaElProductoIdCorrecto() {
        service.getAlertas("p1");
        verify(mockRepo).findByProducto("p1");
    }

    // ── agregarAlerta() ───────────────────────────────────────────────────────

    @Test
    void agregarAlerta_delegaAlRepositorio() throws Exception {
        service.agregarAlerta("p1", "Cambiar aceite", LocalDate.of(2026, 12, 1));
        verify(mockRepo).agregar("p1", "Cambiar aceite", LocalDate.of(2026, 12, 1));
    }

    // ── marcarCompletada() ────────────────────────────────────────────────────

    @Test
    void marcarCompletada_delegaElIdCorrecto() throws Exception {
        service.marcarCompletada("a-2");
        verify(mockRepo).marcarCompletada("a-2");
    }

    // ── eliminarAlerta() ──────────────────────────────────────────────────────

    @Test
    void eliminarAlerta_delegaElIdCorrecto() throws Exception {
        service.eliminarAlerta("a-3");
        verify(mockRepo).eliminar("a-3");
    }

    // ── comoRevisiones() ──────────────────────────────────────────────────────

    /** Each pending task of a bien the account sees is a row for Alertas, with its date and words. */
    @Test
    void comoRevisiones_unRenglonPorTareaDeLosBienesQueSeVen() {
        when(mockRepo.findProximas(30)).thenReturn(List.of(
            new ProductoMantenimientoRepository.AlertaGlobal("p1", "Cambiar aceite", LocalDate.of(2026, 12, 10)),
            new ProductoMantenimientoRepository.AlertaGlobal("p1", "Afinación", LocalDate.of(2026, 11, 2)),
            new ProductoMantenimientoRepository.AlertaGlobal("p-ajeno", "Limpieza", LocalDate.of(2026, 12, 5))));
        com.sibim.model.Producto bien = new com.sibim.model.Producto();
        bien.setId("p1");
        bien.setNombre("CAMIONETA");
        bien.setNotasMantenimiento("lo suyo");

        List<com.sibim.model.Producto> r = service.comoRevisiones(30, java.util.Map.of("p1", bien));

        assertEquals(2, r.size(), "la de un bien que no se ve no sale");
        assertEquals("Cambiar aceite", r.get(0).getNotasMantenimiento());
        assertEquals(LocalDate.of(2026, 12, 10), r.get(0).getProximaRevision());
        assertEquals("CAMIONETA", r.get(1).getNombre());
        assertNull(bien.getProximaRevision(), "el bien mismo no cambia");
        assertEquals("lo suyo", bien.getNotasMantenimiento());
    }

    @Test
    void juntas_ordenaPorFecha() {
        com.sibim.model.Producto a = new com.sibim.model.Producto(), b = new com.sibim.model.Producto();
        a.setProximaRevision(LocalDate.of(2026, 12, 20));
        b.setProximaRevision(LocalDate.of(2026, 11, 1));
        List<com.sibim.model.Producto> r = MantenimientoService.juntas(List.of(a), List.of(b));
        assertSame(b, r.get(0));
        assertSame(a, r.get(1));
    }
}
