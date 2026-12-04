package com.sibim.db.integration;

import com.sibim.model.Movimiento;
import com.sibim.model.Producto;
import com.sibim.model.enums.TipoMovimiento;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.MovimientoRepository;
import com.sibim.repository.ProductoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for {@link MovimientoRepository} against a real (embedded)
 * PostgreSQL database.
 */
class MovimientoRepositoryIntegrationTest extends IntegrationTestBase {

    private static final String AREA = "Secretaría de Finanzas";
    private static final String CAT_ID = "cat-mov-test";

    private final MovimientoRepository repo = new MovimientoRepository();
    private final ProductoRepository productoRepo = new ProductoRepository();

    @BeforeEach
    void seedCategoria() throws SQLException {
        try (Connection c = getConnection()) {
            insertCategoria(c, CAT_ID, "Cat Movimiento");
        }
    }

    private void insertCategoria(Connection c, String id, String nombre) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES (?, ?, '#3B82F6')")) {
            ps.setString(1, id);
            ps.setString(2, nombre);
            ps.executeUpdate();
        }
    }

    private Producto buildProducto(String id, int stockInicial) {
        Producto p = new Producto();
        p.setId(id);
        p.setNombre("Producto Movimiento Test");
        p.setCodigo("MOV-TEST-" + id.substring(0, 6));
        p.setCategoriaId(CAT_ID);
        p.setPrecioCompra(BigDecimal.valueOf(500));
        p.setPrecioVenta(BigDecimal.valueOf(600));
        p.setStockActual(stockInicial);
        p.setStockMinimo(1);
        p.setStockMaximo(100);
        p.setUnidad(UnidadMedida.fromCodigo("pieza"));
        p.setArea(AREA);
        p.setResguardante("Resguardante Test");
        return p;
    }

    private Movimiento buildMovimiento(String productoId, TipoMovimiento tipo, int cantidad) {
        Movimiento m = new Movimiento();
        m.setProductoId(productoId);
        m.setTipo(tipo);
        m.setCantidad(cantidad);
        m.setMotivo("Prueba integración");
        m.setUsuarioId("test-admin");
        m.setUsuarioNombre("Admin Test");
        return m;
    }

    @Test
    void addMovimientoAtomicOnline_entrada_incrementsStock() throws SQLException {
        String pid = UUID.randomUUID().toString();
        productoRepo.saveOnline(buildProducto(pid, 10));

        Movimiento m = buildMovimiento(pid, TipoMovimiento.ENTRADA, 5);
        Movimiento saved = repo.addMovimientoAtomicOnline(m, null);

        assertNotNull(saved.getId(), "El movimiento debe tener id asignado");
        assertEquals(10, saved.getStockAnterior(), "stockAnterior debe ser 10");
        assertEquals(15, saved.getStockNuevo(), "stockNuevo debe ser 10+5=15");

        // Verify stock actually updated in products table
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT stock_actual FROM products WHERE id = ?")) {
            ps.setString(1, pid);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(15, rs.getInt("stock_actual"));
            }
        }
    }

    @Test
    void transferenciaAprobada_quedaPorRecibirHastaQueElDestinoConfirma() throws SQLException {
        String pid = UUID.randomUUID().toString();
        productoRepo.saveOnline(buildProducto(pid, 1));
        Movimiento m = buildMovimiento(pid, TipoMovimiento.TRANSFERENCIA, 1);
        m.setAreaDestino("Archivo Municipal");
        repo.addMovimientoPendiente(m);
        assertTrue(repo.findPorRecibir(null).stream().noneMatch(x -> x.getId().equals(m.getId())),
            "pendiente de aprobar todavía no es 'por recibir'");

        repo.aprobarTransferencia(m.getId());

        assertTrue(repo.findPorRecibir(java.util.Set.of(AREA)).stream().noneMatch(x -> x.getId().equals(m.getId())));
        List<Movimiento> porRecibir = repo.findPorRecibir(java.util.Set.of("Archivo Municipal"));
        assertEquals(1, porRecibir.stream().filter(x -> x.getId().equals(m.getId())).count());
        assertNull(porRecibir.get(0).getRecibidoEn());

        assertTrue(repo.confirmarRecepcion(m.getId(), "Archivo"));
        assertFalse(repo.confirmarRecepcion(m.getId(), "Archivo"), "no se confirma dos veces");
        assertTrue(repo.findPorRecibir(null).stream().noneMatch(x -> x.getId().equals(m.getId())));
        Movimiento recibido = repo.findByProducto(pid).stream()
            .filter(x -> x.getId().equals(m.getId())).findFirst().orElseThrow();
        assertEquals("Archivo", recibido.getRecibidoPor());
        assertNotNull(recibido.getRecibidoEn());
    }

    /** 4-dic-2026, the tabs of Movimientos: «Todos 4 · Por recibir 1 · Recibidos 1» in one
     *  query, each tab its own rows, and the categoría of the bien for its drawing. */
    @Test
    void pestanas_porRecibirYRecibidos() throws SQLException {
        String pid = UUID.randomUUID().toString();
        Producto p = buildProducto(pid, 5);
        String nombre = "BIEN PESTANAS " + pid.substring(0, 8);
        p.setNombre(nombre);
        productoRepo.saveOnline(p);

        Movimiento porRecibir = buildMovimiento(pid, TipoMovimiento.TRANSFERENCIA, 1);
        porRecibir.setAreaDestino("Archivo Municipal");
        repo.addMovimientoPendiente(porRecibir);
        repo.aprobarTransferencia(porRecibir.getId());
        Movimiento recibido = buildMovimiento(pid, TipoMovimiento.TRANSFERENCIA, 1);
        recibido.setAreaDestino("Archivo Municipal");
        repo.addMovimientoPendiente(recibido);
        repo.aprobarTransferencia(recibido.getId());
        assertTrue(repo.confirmarRecepcion(recibido.getId(), "Archivo"));
        Movimiento sinAprobar = buildMovimiento(pid, TipoMovimiento.TRANSFERENCIA, 1);
        sinAprobar.setAreaDestino("Archivo Municipal");
        repo.addMovimientoPendiente(sinAprobar);
        repo.addMovimientoAtomicOnline(buildMovimiento(pid, TipoMovimiento.ENTRADA, 2), null);

        assertArrayEquals(new int[]{4, 1, 1}, repo.contarPestanas(null, null, nombre, null, null, null));

        List<Movimiento> enPorRecibir = repo.findPaginated(null, null, nombre, null, null, null,
            MovimientoRepository.Recepcion.POR_RECIBIR, 50, 0);
        assertEquals(List.of(porRecibir.getId()), enPorRecibir.stream().map(Movimiento::getId).toList());
        assertEquals("Cat Movimiento", enPorRecibir.get(0).getCategoriaNombre());
        assertEquals(List.of(recibido.getId()), repo.findPaginated(null, null, nombre, null, null, null,
            MovimientoRepository.Recepcion.RECIBIDOS, 50, 0).stream().map(Movimiento::getId).toList());
        assertEquals(1, repo.countFiltrado(null, null, nombre, null, null, null, MovimientoRepository.Recepcion.RECIBIDOS));
        assertEquals(4, repo.countFiltrado(null, null, nombre, null, null, null, null));
        assertArrayEquals(new int[]{0, 0, 0}, repo.contarPestanas(null, null, nombre, "Salida", null, null),
            "los demás filtros también cuentan");
    }

    @Test
    void addMovimientoAtomicOnline_salida_decrementsStock() throws SQLException {
        String pid = UUID.randomUUID().toString();
        productoRepo.saveOnline(buildProducto(pid, 20));

        Movimiento m = buildMovimiento(pid, TipoMovimiento.SALIDA, 7);
        Movimiento saved = repo.addMovimientoAtomicOnline(m, null);

        assertEquals(20, saved.getStockAnterior());
        assertEquals(13, saved.getStockNuevo());
    }

    @Test
    void findAll_returnsMovimientosForCurrentUser() throws SQLException {
        String pid = UUID.randomUUID().toString();
        productoRepo.saveOnline(buildProducto(pid, 50));

        repo.addMovimientoAtomicOnline(buildMovimiento(pid, TipoMovimiento.ENTRADA, 3), null);
        repo.addMovimientoAtomicOnline(buildMovimiento(pid, TipoMovimiento.ENTRADA, 2), null);

        // Admin session → no area filter → returns all movements
        List<Movimiento> movs = repo.findAll();
        assertEquals(2, movs.size(), "findAll debe retornar los dos movimientos insertados");
    }

    @Test
    void findByProducto_returnsOnlyThatProductsMovements() throws SQLException {
        String pid1 = UUID.randomUUID().toString();
        String pid2 = UUID.randomUUID().toString();
        productoRepo.saveOnline(buildProducto(pid1, 30));
        productoRepo.saveOnline(buildProducto(pid2, 30));

        repo.addMovimientoAtomicOnline(buildMovimiento(pid1, TipoMovimiento.ENTRADA, 1), null);
        repo.addMovimientoAtomicOnline(buildMovimiento(pid1, TipoMovimiento.ENTRADA, 2), null);
        repo.addMovimientoAtomicOnline(buildMovimiento(pid2, TipoMovimiento.SALIDA,  5), null);

        List<Movimiento> pid1Movs = repo.findByProducto(pid1);
        assertEquals(2, pid1Movs.size(), "Solo deben aparecer los 2 movimientos del producto 1");
        assertTrue(pid1Movs.stream().allMatch(m -> pid1.equals(m.getProductoId())));
    }

    /** tipo is stored in lower case ('entrada'); the monthly chart compared it
     *  with 'ENTRADA' and always drew zero. */
    @Test
    void findMonthlyStats_cuentaEntradasYSalidasDelMes() throws SQLException {
        String pid = UUID.randomUUID().toString();
        productoRepo.saveOnline(buildProducto(pid, 10));
        repo.addMovimientoAtomicOnline(buildMovimiento(pid, TipoMovimiento.ENTRADA, 5), null);
        repo.addMovimientoAtomicOnline(buildMovimiento(pid, TipoMovimiento.SALIDA, 2), null);

        var meses = repo.findMonthlyStats(6);
        var actual = meses.get(meses.size() - 1);
        assertEquals(5, actual.entradas());
        assertEquals(2, actual.salidas());
        var valor = repo.findMonthlyValorStats(6);
        assertEquals(0, BigDecimal.valueOf(2500).compareTo(valor.get(valor.size() - 1).valorEntradas()));
    }

    @Test
    void rechazarTransferencia_yaAtendida_noSeRechazaDosVeces() throws SQLException {
        String pid = UUID.randomUUID().toString();
        productoRepo.saveOnline(buildProducto(pid, 1));
        Movimiento m = buildMovimiento(pid, TipoMovimiento.TRANSFERENCIA, 1);
        m.setAreaDestino("Archivo Municipal");
        repo.addMovimientoPendiente(m);
        repo.rechazarTransferencia(m.getId(), "no procede");
        SQLException e = assertThrows(SQLException.class, () -> repo.rechazarTransferencia(m.getId(), "otra vez"));
        assertEquals(com.sibim.service.MovimientoService.YA_ATENDIDA, e.getMessage());
    }

    /** An overdue revision stays listed, and only for the caller's áreas. */
    @Test
    void findProximasRevisiones_incluyeVencidas_ySoloDeMisAreas() throws SQLException {
        Producto vencida = buildProducto(UUID.randomUUID().toString(), 1);
        vencida.setProximaRevision(java.time.LocalDate.now().minusDays(10));
        productoRepo.saveOnline(vencida);
        Producto ajena = buildProducto(UUID.randomUUID().toString(), 1);
        ajena.setArea("Archivo Municipal");
        ajena.setProximaRevision(java.time.LocalDate.now().plusDays(5));
        productoRepo.saveOnline(ajena);
        Producto lejana = buildProducto(UUID.randomUUID().toString(), 1);
        lejana.setProximaRevision(java.time.LocalDate.now().plusDays(90));
        productoRepo.saveOnline(lejana);

        var comoAdmin = productoRepo.findProximasRevisiones(30).stream().map(Producto::getId).toList();
        assertTrue(comoAdmin.contains(vencida.getId()) && comoAdmin.contains(ajena.getId()));
        assertFalse(comoAdmin.contains(lejana.getId()));

        var antes = com.sibim.session.SessionManager.getCurrentUser();
        com.sibim.model.Usuario direccion = new com.sibim.model.Usuario();
        direccion.setId("u-dir");
        direccion.setRol(com.sibim.model.enums.Rol.DIRECCION);
        direccion.setArea(AREA);
        com.sibim.session.SessionManager.setCurrentUser(direccion);
        try {
            var suyas = productoRepo.findProximasRevisiones(30).stream().map(Producto::getId).toList();
            assertEquals(List.of(vencida.getId()), suyas);
        } finally {
            com.sibim.session.SessionManager.setCurrentUser(antes);
        }
    }
}