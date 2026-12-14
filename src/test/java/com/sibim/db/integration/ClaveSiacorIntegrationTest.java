package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoFiltro;
import com.sibim.repository.ProductoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 9-dic-2026: «mete la clave SIACOR a los bienes» (V40), against PostgreSQL. */
class ClaveSiacorIntegrationTest extends IntegrationTestBase {

    private final ProductoRepository productos = new ProductoRepository();

    @BeforeEach
    void categoria() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES ('cat-sia', 'Muebles de prueba', '#6366F1')")) {
            ps.executeUpdate();
        }
    }

    private Producto bien(String id, String codigo, String siacor) throws Exception {
        Producto p = new Producto();
        p.setId(id); p.setNombre("ESCRITORIO " + id); p.setCodigo(codigo); p.setCategoriaId("cat-sia");
        p.setPrecioCompra(BigDecimal.TEN); p.setPrecioVenta(BigDecimal.TEN);
        p.setStockActual(1); p.setStockMinimo(0); p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA); p.setArea("Tesorería Municipal");
        p.setClaveSiacor(siacor);
        productos.saveOnline(p);
        return productos.findById(id).orElseThrow();
    }

    @Test
    void laClaveSiacorSeGuardaYSeLee() throws Exception {
        Producto p = bien("s1", "TES/980", "5110010049I");
        assertEquals("5110010049I", p.getClaveSiacor());
        p.setNombre("ESCRITORIO EJECUTIVO");
        productos.saveOnline(p);
        assertEquals("5110010049I", productos.findById("s1").orElseThrow().getClaveSiacor());
    }

    /** An older SIBIM saves the bien without the column: what it doesn't name, it doesn't erase. */
    @Test
    void guardarSinTocarlaNoLaBorra() throws Exception {
        bien("s2", "TES/981", "5110020002I");
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO products (id, nombre, codigo, categoria_id, precio_compra, precio_venta, stock_actual,"
                + " stock_minimo, stock_maximo, unidad, area) VALUES ('s2','ARCHIVERO','TES/981','cat-sia',10,10,1,0,1,'pieza',"
                + "'Tesorería Municipal') ON CONFLICT (id) DO UPDATE SET nombre = EXCLUDED.nombre")) {
            ps.executeUpdate();
        }
        assertEquals("5110020002I", productos.findById("s2").orElseThrow().getClaveSiacor());
    }

    /** 12-dic-2026: «poder modificar el número de SIACOR»: only that dato changes, and it is told in the Auditoría. */
    @Test
    void cambiarSoloLaClaveSiacor() throws Exception {
        com.sibim.model.Usuario deLaBase = com.sibim.session.SessionManager.getCurrentUser();
        com.sibim.model.Usuario direccion = new com.sibim.model.Usuario();
        direccion.setId(deLaBase.getId()); direccion.setNombre("DIRECCIÓN"); direccion.setUsername("dir-sia");
        direccion.setRol(com.sibim.model.enums.Rol.DIRECCION);
        direccion.setArea("Tesorería Municipal");
        try {
            var servicio = new com.sibim.service.ProductoService();
            Producto p = bien("s5", "TES/984", "5110010049I");
            servicio.cambiarClaveSiacor("s5", "5110010050I");
            Producto q = productos.findById("s5").orElseThrow();
            assertEquals("5110010050I", q.getClaveSiacor());
            assertEquals(List.of(p.getCodigo(), p.getNombre(), p.getArea()), List.of(q.getCodigo(), q.getNombre(), q.getArea()));
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                    "SELECT detalle FROM audit_log WHERE entidad_id = 's5' ORDER BY created_at DESC LIMIT 1");
                 var rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertTrue(rs.getString(1).contains("clave SIACOR (5110010049I → 5110010050I)"), rs.getString(1));
            }
            servicio.cambiarClaveSiacor("s5", " ");
            assertNull(productos.findById("s5").orElseThrow().getClaveSiacor(), "vacía: se queda sin clave");

            com.sibim.session.SessionManager.setCurrentUser(direccion);
            assertThrows(com.sibim.service.ProductoService.ValidationException.class,
                () -> servicio.cambiarClaveSiacor("s5", "5110010049I"), "solo Patrimonio");
        } finally {
            com.sibim.session.SessionManager.setCurrentUser(deLaBase);
        }
    }

    @Test
    void enBienesSeBuscaPorLaClaveSiacor() throws Exception {
        bien("s3", "TES/982", "5150010088I");
        bien("s4", "TES/983", null);
        List<Producto> hallados = productos.findPaginated(ProductoFiltro.vacio().conBusqueda("5150010088i"), 50, 0);
        assertEquals(List.of("s3"), hallados.stream().map(Producto::getId).toList());
        assertEquals(1, productos.countFiltrado(ProductoFiltro.vacio().conBusqueda("0010088")));
    }

    /** 14-dic-2026: «agrega un filtro para filtrar por los que tienen los de SIACOR». */
    @Test
    void filtrarLosQueTienenSuClaveYLosQueNo() throws Exception {
        bien("f1", "TES/990", "5110010091I");
        bien("f2", "TES/991", null);
        bien("f3", "TES/992", "  ");   // a blank one is none
        ProductoFiltro con = ProductoFiltro.vacio().conSiacor(ProductoFiltro.Siacor.CON_CLAVE);
        ProductoFiltro sin = ProductoFiltro.vacio().conSiacor(ProductoFiltro.Siacor.SIN_CLAVE);
        assertEquals(List.of("f1"), productos.findAllFiltrado(con).stream().map(Producto::getId).toList());
        assertEquals(List.of("f2", "f3"), productos.findAllFiltrado(sin).stream().map(Producto::getId).sorted().toList());
        assertEquals(1, productos.countFiltrado(con));
        assertEquals(2, productos.countFiltrado(sin));
        assertEquals(3, productos.countFiltrado(ProductoFiltro.vacio()));
        // With the other filters, and the numbers of the tabs are of those on screen.
        assertEquals(0, productos.countFiltrado(con.conBusqueda("TES/991")));
        assertEquals(1, productos.countFiltrado(sin.conBusqueda("TES/991").conArea("Tesorería Municipal")));
        assertEquals(1, productos.contarPendientes(con).de(null));
        assertEquals(1, productos.contarPendientes(con).de(ProductoFiltro.Pendiente.SIN_FOTO));
        assertEquals(2, productos.contarPendientes(sin).de(null));
    }
}
