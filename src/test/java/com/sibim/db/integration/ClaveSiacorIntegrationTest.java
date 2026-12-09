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

    @Test
    void enBienesSeBuscaPorLaClaveSiacor() throws Exception {
        bien("s3", "TES/982", "5150010088I");
        bien("s4", "TES/983", null);
        List<Producto> hallados = productos.findPaginated(ProductoFiltro.vacio().conBusqueda("5150010088i"), 50, 0);
        assertEquals(List.of("s3"), hallados.stream().map(Producto::getId).toList());
        assertEquals(1, productos.countFiltrado(ProductoFiltro.vacio().conBusqueda("0010088")));
    }
}
