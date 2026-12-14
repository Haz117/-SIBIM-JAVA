package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoFiltro;
import com.sibim.repository.ProductoRepository;
import com.sibim.util.Busqueda;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** 14-dic-2026: the search of Bienes is SQL and that of Ctrl+K, Alertas, Depreciación and the rest
 *  is {@link Busqueda#enBien}: the same words have to bring the same bienes. */
class BusquedaIntegrationTest extends IntegrationTestBase {

    private final ProductoRepository productos = new ProductoRepository();

    @BeforeEach
    void bienes() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES ('cat-bus', 'Muebles de prueba', '#6366F1')")) {
            ps.executeUpdate();
        }
        Producto silla = bien("b1", "TES/901", "SILLA SECRETARIAL");
        silla.setColor("NEGRO"); silla.setResguardante("ANA HERNÁNDEZ RUIZ"); silla.setNumeroFactura("A 667");
        silla.setDescripcion("Inventario anterior: TES- ADM-012. Observaciones: ninguna.");
        productos.saveOnline(silla);
        Producto camara = bien("b2", "TES/902", "CÁMARA DE SEGURIDAD");
        camara.setMarca("HIKVISION"); camara.setResguardante("LUIS HERNANDEZ SOTO"); camara.setNumeroFactura("CFDI 1905");
        productos.saveOnline(camara);
        Producto camioneta = bien("b3", "TES/903", "CAMIONETA PICK UP");
        camioneta.setMarca("NISSAN"); camioneta.setNumeroSerie("3N6AD33A-9LK"); camioneta.setClaveSiacor("5410-123");
        camioneta.setDescripcion("NP300 doble cabina. Placas: AB12345. Estatus: Funcionando.");
        productos.saveOnline(camioneta);
        Producto laptop = bien("b4", "TES/904", "LAPTOP 50% ALUMINIO");
        laptop.setMarca("HP"); laptop.setResguardante("JOSÉ NÚÑEZ"); laptop.setNumeroFactura("CFDI 905");
        productos.saveOnline(laptop);
    }

    private Producto bien(String id, String codigo, String nombre) {
        Producto p = new Producto();
        p.setId(id); p.setNombre(nombre); p.setCodigo(codigo); p.setCategoriaId("cat-bus");
        p.setPrecioCompra(BigDecimal.TEN); p.setPrecioVenta(BigDecimal.TEN);
        p.setStockActual(1); p.setStockMinimo(0); p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA); p.setArea("Tesorería Municipal");
        return p;
    }

    private Set<String> enLaBase(String q) throws Exception {
        ProductoFiltro f = ProductoFiltro.vacio().conBusqueda(q);
        Set<String> r = productos.findPaginated(f, 100, 0).stream().map(Producto::getId).collect(Collectors.toCollection(TreeSet::new));
        assertEquals(r.size(), productos.countFiltrado(f), q);
        return r;
    }

    @Test
    void hallaSinAcentosYConLasPalabrasEnCualquierOrden() throws Exception {
        assertEquals(Set.of("b1", "b2"), enLaBase("hernandez"));
        assertEquals(Set.of("b1", "b2"), enLaBase("HERNÁNDEZ"));
        assertEquals(Set.of("b2"), enLaBase("camara"));
        assertEquals(Set.of("b2"), enLaBase("hikvision cámara"));
        assertEquals(Set.of("b1"), enLaBase("negro silla"));
        assertEquals(Set.of("b1"), enLaBase("silla de tesoreria"));
        assertEquals(Set.of("b4"), enLaBase("nunez"));
    }

    @Test
    void hallaPorPlacasSerieFacturaYNumeroAnterior() throws Exception {
        assertEquals(Set.of("b3"), enLaBase("ab-12345"));
        assertEquals(Set.of("b3"), enLaBase("nissan AB12345"));
        assertEquals(Set.of("b3"), enLaBase("3n6ad33a9lk"));
        assertEquals(Set.of("b3"), enLaBase("5410"));
        assertEquals(Set.of("b1"), enLaBase("A667"));
        assertEquals(Set.of("b1"), enLaBase("tes-adm-012"));
        assertEquals(Set.of("b4"), enLaBase("cfdi 905"));
    }

    /** 9-dic-2026: 942 of the números of before are another bien's now; a transfer changes it too. */
    @Test
    void elNumeroQueTuvoAntes() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO audit_log (id, entidad, entidad_id, entidad_nombre, accion, detalle) VALUES"
                + " ('a1', 'producto', 'b1', 'SILLA', 'actualizar', 'Número de inventario reiniciado el 9-dic-2026 · TES/902 → TES/901'),"
                + " ('a2', 'producto', 'b2', 'CÁMARA', 'actualizar', 'Cambió: costo $10.00 → $20.00')");
             PreparedStatement mov = c.prepareStatement(
                "INSERT INTO movements (id, producto_id, tipo, cantidad, stock_anterior, stock_nuevo, codigo_anterior, codigo_nuevo, usuario_nombre)"
                + " VALUES ('m1', 'b3', 'transferencia', 1, 1, 1, 'SOP/7', 'TES/903', 'Patrimonio')")) {
            ps.executeUpdate();
            mov.executeUpdate();
        }
        var servicio = new com.sibim.service.ProductoService();
        assertEquals(java.util.Map.of("TES/902", Set.of("b1"), "SOP/07", Set.of("b3")), servicio.numerosAnteriores());
        assertEquals("TES/901", servicio.tuvieronElNumero("tes 902").get(0).getCodigo());
        assertEquals("b3", servicio.tuvieronElNumero("sop-07").get(0).getId());
        assertEquals(List.of(), servicio.tuvieronElNumero("TES/901"), "it is the one it has now");
        assertEquals(List.of(), servicio.tuvieronElNumero("silla negro"));
    }

    @Test
    void laBaseYLasPantallasRespondenLoMismo() throws Exception {
        List<Producto> todos = productos.findAll(false);
        for (String q : new String[]{"hernandez", "camara", "negro silla", "laptop hp", "hp", "50%", "_", "\\", "(", "'", "a 667", "cfdi 905",
                "905", "tes/90", "tes90", "tesoreria", "silla tesorería", "camioneta nissan ab", "ñ", "  ruiz   ana ", "c/ x", "de la", "5410-123", "tes 901", "TES/0901"}) {
            Busqueda b = Busqueda.de(q);
            assertEquals(todos.stream().filter(b::enBien).map(Producto::getId).collect(Collectors.toCollection(TreeSet::new)), enLaBase(q), q);
        }
    }
}
