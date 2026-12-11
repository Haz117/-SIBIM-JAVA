package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoRepository;
import com.sibim.service.ProductoService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;

/** An edit saved the whole way, against PostgreSQL, says in the Auditoría what changed.
 *  Only {@code ProductoService.cambios} was tested; in production no edit since
 *  30-oct-2026 said it (nine photos added on 3-nov showed as "Datos del bien actualizados"). */
class EdicionAuditadaIntegrationTest extends IntegrationTestBase {

    private final ProductoService service = new ProductoService();
    private final ProductoRepository repo = new ProductoRepository();

    @Test
    void editarUnBien_quedaEnAuditoriaQueCambio() throws Exception {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO categories (id, nombre, color) VALUES ('cat-aud', 'Muebles', '#3B82F6')")) {
            ps.executeUpdate();
        }
        Producto p = new Producto();
        p.setNombre("Anaquel de prueba");
        p.setCategoriaId("cat-aud");
        p.setArea("Secretaría General Municipal");
        p.setUnidad(UnidadMedida.fromCodigo("pieza"));
        p.setPrecioCompra(BigDecimal.ZERO);
        p.setStockActual(1);
        Producto alta = service.save(p);

        Producto editado = repo.findById(alta.getId()).orElseThrow();
        editado.setFotoUrl("https://ejemplo/foto-de-prueba.jpg");
        editado.setEstadoFisico("REGULAR");
        service.save(editado);

        String detalle;
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                 "SELECT detalle FROM audit_log WHERE entidad_id = ? AND accion = 'actualizar' ORDER BY created_at DESC LIMIT 1")) {
            ps.setString(1, alta.getId());
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next(), "la edición no quedó en la auditoría");
                detalle = rs.getString(1);
            }
        }
        assertTrue(detalle.contains("Cambió:") && detalle.contains("foto agregada") && detalle.contains("estado físico"), detalle);
    }

    /** 11-dic-2026: 490 entries of the Auditoría read «Se guardó sin cambios». A save that
     *  changes nothing isn't noted; one that changes only the costo keeps its own entry. */
    @Test
    void guardarSinCambiarNada_noLlenaLaAuditoria_yElCostoSigueAnotado() throws Exception {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("INSERT INTO categories (id, nombre, color) VALUES ('cat-aud2', 'Muebles', '#3B82F6')")) {
            ps.executeUpdate();
        }
        Producto p = new Producto();
        p.setNombre("Silla de prueba");
        p.setCategoriaId("cat-aud2");
        p.setArea("Secretaría General Municipal");
        p.setUnidad(UnidadMedida.fromCodigo("pieza"));
        p.setPrecioCompra(new BigDecimal("100.00"));
        p.setStockActual(1);
        Producto alta = service.save(p);

        service.save(repo.findById(alta.getId()).orElseThrow());
        assertEquals(0, cuantas(alta.getId(), "actualizar"), "guardar sin cambiar nada no es una novedad");

        Producto conOtroCosto = repo.findById(alta.getId()).orElseThrow();
        conOtroCosto.setPrecioCompra(new BigDecimal("250.00"));
        service.save(conOtroCosto);
        assertEquals(1, cuantas(alta.getId(), "cambio_precio"), "el cambio de costo tiene su propia entrada");
        assertEquals(1, cuantas(alta.getId(), "crear"));
    }

    private int cuantas(String id, String accion) throws Exception {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT count(*) FROM audit_log WHERE entidad_id = ? AND accion = ?")) {
            ps.setString(1, id);
            ps.setString(2, accion);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1); }
        }
    }
}
