package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.repository.ProductoFiltro;
import com.sibim.repository.ProductoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The tabs of Bienes (4-dic-2026) against the real schema: the numbers they show and the
 *  bienes they list say the same, and «sin resguardo» means nobody has one in force. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PestanasDeBienesIntegrationTest extends IntegrationTestBase {

    private final ProductoRepository productos = new ProductoRepository();

    @BeforeEach
    void datos() throws SQLException {
        sql("INSERT INTO categories (id, nombre, color) VALUES ('cat-1', 'Mobiliario', '#3B82F6') ON CONFLICT DO NOTHING",
            // A: everything in order.
            "INSERT INTO products (id, nombre, codigo, categoria_id, area, unidad, precio_compra, foto_url, estado_fisico) "
                + "VALUES ('a', 'SILLA', 'T/1', 'cat-1', 'Tesorería', 'pieza', 1000, 'a.jpg', 'BUENO')",
            // B: nothing: no resguardo, no photo, $1.00, broken.
            "INSERT INTO products (id, nombre, codigo, categoria_id, area, unidad, precio_compra, foto_url, estado_fisico) "
                + "VALUES ('b', 'SILLA', 'T/2', 'cat-1', 'Tesorería', 'pieza', 1, ' ', 'MALO')",
            // C: its only resguardo was cancelled; costo 0 (the column can't be empty); deficiente.
            "INSERT INTO products (id, nombre, codigo, categoria_id, area, unidad, precio_compra, foto_url, estado_fisico) "
                + "VALUES ('c', 'MESA', 'T/3', 'cat-1', 'Tesorería', 'pieza', 0, 'c.jpg', ' Deficiente')",
            // D: in a resguardo, no photo, regular.
            "INSERT INTO products (id, nombre, codigo, categoria_id, area, unidad, precio_compra, foto_url, estado_fisico) "
                + "VALUES ('d', 'MESA', 'O/1', 'cat-1', 'Obras Públicas', 'pieza', 500, NULL, 'REGULAR')",
            "INSERT INTO resguardos (id, numero, resguardante_nombre, resguardante_area, estado) VALUES ('r-1', 'RSG-1', 'ANA', 'Tesorería', 'ACTIVO')",
            "INSERT INTO resguardos (id, numero, resguardante_nombre, resguardante_area, estado) VALUES ('r-2', 'RSG-2', 'LUIS', 'Obras Públicas', 'ACTIVO')",
            "INSERT INTO resguardos (id, numero, resguardante_nombre, resguardante_area, estado) VALUES ('r-0', 'RSG-0', 'PEDRO', 'Tesorería', 'CANCELADO')",
            "INSERT INTO resguardo_items (id, resguardo_id, producto_id, producto_nombre, producto_codigo) VALUES ('i-a', 'r-1', 'a', 'SILLA', 'T/1')",
            "INSERT INTO resguardo_items (id, resguardo_id, producto_id, producto_nombre, producto_codigo) VALUES ('i-d', 'r-2', 'd', 'MESA', 'O/1')",
            "INSERT INTO resguardo_items (id, resguardo_id, producto_id, producto_nombre, producto_codigo) VALUES ('i-c', 'r-0', 'c', 'MESA', 'T/3')");
    }

    @Test
    void cadaPestanaCuentaLoQueLista() throws Exception {
        ProductoFiltro todos = ProductoFiltro.vacio();
        ProductoRepository.Pendientes n = productos.contarPendientes(todos);
        assertEquals(4, n.total());
        assertEquals(2, n.sinResguardo(), "B nunca tuvo y el de C se canceló");
        assertEquals(2, n.sinFoto(), "una foto en blanco es no tener foto");
        assertEquals(2, n.sinCosto(), "$1.00 cuenta como sin costo");
        assertEquals(2, n.malEstado(), "Deficiente con espacio también");

        for (ProductoFiltro.Pendiente que : ProductoFiltro.Pendiente.values()) {
            ProductoFiltro f = todos.conPendiente(que);
            assertEquals(n.de(que), productos.countFiltrado(f), que.name());
            assertEquals(n.de(que), productos.findPaginated(f, 50, 0).size(), que.name());
        }
        assertEquals(Set.of("b", "c"), ids(productos.findPaginated(todos.conPendiente(ProductoFiltro.Pendiente.SIN_RESGUARDO), 50, 0)));
        assertEquals(Set.of("b", "d"), ids(productos.findPaginated(todos.conPendiente(ProductoFiltro.Pendiente.SIN_FOTO), 50, 0)));
        assertEquals(Set.of("b", "c"), ids(productos.findPaginated(todos.conPendiente(ProductoFiltro.Pendiente.SIN_COSTO), 50, 0)));
        assertEquals(Set.of("b", "c"), ids(productos.findPaginated(todos.conPendiente(ProductoFiltro.Pendiente.MAL_ESTADO), 50, 0)));
    }

    @Test
    void losNumerosSonDeLoQueYaSeFiltro_sinContarLaPestana() throws Exception {
        ProductoFiltro tesoreria = ProductoFiltro.vacio().conArea("Tesorería").conPendiente(ProductoFiltro.Pendiente.SIN_FOTO);
        ProductoRepository.Pendientes n = productos.contarPendientes(tesoreria);
        assertEquals(3, n.total(), "la pestaña elegida no achica a las demás");
        assertEquals(2, n.sinResguardo());
        assertEquals(1, n.sinFoto());
        assertEquals(1, productos.countFiltrado(tesoreria));
    }

    @Test
    void quienTieneResguardoVigente() throws Exception {
        assertEquals(Set.of("a", "d"), productos.enResguardoVigente(List.of("a", "b", "c", "d")));
        assertEquals(Set.of(), productos.enResguardoVigente(List.of()));
    }

    private static Set<String> ids(List<Producto> lista) {
        return Set.copyOf(lista.stream().map(Producto::getId).toList());
    }

    private void sql(String... sentencias) throws SQLException {
        try (Connection c = getConnection(); Statement st = c.createStatement()) {
            for (String s : sentencias) st.execute(s);
        }
    }
}
