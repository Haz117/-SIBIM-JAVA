package com.sibim.db.offline;

import com.sibim.db.DatabaseConfig;
import com.sibim.db.integration.IntegrationTestBase;
import com.sibim.model.Producto;
import com.sibim.model.enums.UnidadMedida;
import org.junit.jupiter.api.*;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for SyncService: verifies that every outbox table
 * (category, product, movement, audit_log) is correctly replayed against
 * Postgres and that the outbox row status is updated accordingly.
 *
 * Runs against embedded Postgres (via IntegrationTestBase) + the real
 * local SQLite file (~/.sibim/offline.db) — the outbox tables are
 * truncated before each test so tests are fully isolated.
 *
 * Tests are in the same package (com.sibim.db.offline) as SyncService
 * and OfflineStore so they can access package-private methods directly,
 * bypassing Platform.runLater() / MainController dependencies entirely.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SyncServiceTest extends IntegrationTestBase {

    // ─── SQLite setup / teardown ─────────────────────────────────────────

    @BeforeEach
    void clearOutboxTables() throws SQLException {
        Connection c = OfflineStore.sharedConnection();
        try (Statement st = c.createStatement()) {
            st.executeUpdate("DELETE FROM audit_log_outbox");
            st.executeUpdate("DELETE FROM conteo_items_outbox");
            st.executeUpdate("DELETE FROM conteo_outbox");
            st.executeUpdate("DELETE FROM movement_outbox");
            st.executeUpdate("DELETE FROM product_outbox");
            st.executeUpdate("DELETE FROM category_outbox");
            st.executeUpdate("DELETE FROM doc_outbox");
        }
        // Tests run with offline mode off so resolveConflicto doesn't call Platform.runLater()
        DatabaseConfig.setOfflineMode(false);
    }

    // ─── SQLite insert helpers ───────────────────────────────────────────

    private int insertCategoryOutbox(String operacion, String catId, String nombre) throws SQLException {
        String sql = """
            INSERT INTO category_outbox (operacion, categoria_id, nombre, descripcion, color, created_at, status)
            VALUES (?, ?, ?, null, '#3B82F6', datetime('now'), 'PENDING')
            """;
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, operacion);
            ps.setString(2, catId);
            ps.setString(3, nombre);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    private int insertProductOutbox(String operacion, String productoId, String nombre,
                                     String codigo, String catId,
                                     String serverSnapshotAt, String motivoBaja) throws SQLException {
        String sql = """
            INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, descripcion,
                categoria_id, precio_compra, precio_venta, stock_actual, stock_minimo, stock_maximo,
                unidad, area, created_at, status, server_snapshot_at, motivo_baja)
            VALUES (?, ?, ?, ?, null, ?, 0, 0, 10, 0, 100, 'pieza', 'Almacen',
                    datetime('now'), 'PENDING', ?, ?)
            """;
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, operacion);
            ps.setString(2, productoId);
            ps.setString(3, nombre);
            ps.setString(4, codigo);
            ps.setString(5, catId);
            ps.setString(6, serverSnapshotAt);
            ps.setString(7, motivoBaja);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    private int insertMovementOutbox(String movId, String productoId,
                                      String tipo, int cantidad) throws SQLException {
        String sql = """
            INSERT INTO movement_outbox (operacion, movimiento_id, producto_id, tipo, cantidad,
                motivo, referencia, area_destino, usuario_id, usuario_nombre, estado, created_at, status)
            VALUES ('ADD', ?, ?, ?, ?, 'Sincronización offline', null, null,
                    'test-admin', 'Admin Test', 'APROBADO', datetime('now'), 'PENDING')
            """;
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, movId);
            ps.setString(2, productoId);
            ps.setString(3, tipo);
            ps.setInt(4, cantidad);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    private int insertAuditOutbox(String auditId, String entidadId) throws SQLException {
        String sql = """
            INSERT INTO audit_log_outbox (audit_id, entidad, entidad_id, entidad_nombre,
                accion, detalle, usuario_id, usuario_nombre, created_at, status)
            VALUES (?, 'producto', ?, 'Bien de prueba', 'save', 'Creado offline',
                    'test-admin', 'Admin Test', strftime('%Y-%m-%dT%H:%M:%S', 'now'), 'PENDING')
            """;
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, auditId);
            ps.setString(2, entidadId);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    private String getOutboxStatus(String table, int rowId) throws SQLException {
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                "SELECT status FROM " + table + " WHERE id = ?")) {
            ps.setInt(1, rowId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    // ─── Postgres insert / query helpers ─────────────────────────────────

    private String insertPgCategory(String nombre) throws SQLException {
        String id = UUID.randomUUID().toString();
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, descripcion, color, created_at) " +
                "VALUES (?, ?, null, '#3B82F6', NOW())")) {
            ps.setString(1, id);
            ps.setString(2, nombre);
            ps.executeUpdate();
        }
        return id;
    }

    private String insertPgProduct(String nombre, String codigo, String catId) throws SQLException {
        String id = UUID.randomUUID().toString();
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "INSERT INTO products (id, nombre, codigo, categoria_id, area, " +
                "precio_compra, precio_venta, stock_actual, stock_minimo, stock_maximo, " +
                "unidad, valor_residual, created_at, updated_at) " +
                "VALUES (?, ?, ?, ?, 'Almacen', 0, 0, 10, 0, 100, 'pieza', 0, NOW(), NOW())")) {
            ps.setString(1, id);
            ps.setString(2, nombre);
            ps.setString(3, codigo);
            ps.setString(4, catId);
            ps.executeUpdate();
        }
        return id;
    }

    private boolean pgExists(String table, String id) throws SQLException {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM " + table + " WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private int outboxId(String table, String idColumn, String value) throws SQLException {
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                "SELECT id FROM " + table + " WHERE " + idColumn + " = ?")) {
            ps.setString(1, value);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : -1;
            }
        }
    }

    // ════════════════════ syncCategorias ═════════════════════════════════

    @Test
    void syncCategorias_SAVE_replicaEnPostgresYMarcaSynced() throws Exception {
        String catId = UUID.randomUUID().toString();
        int rowId = insertCategoryOutbox("SAVE", catId, "Electrónica");
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncCategorias(synced, failed);

        assertEquals(1, synced.get());
        assertEquals(0, failed.get());
        assertTrue(pgExists("categories", catId));
        assertEquals("SYNCED", getOutboxStatus("category_outbox", rowId));
    }

    @Test
    void syncCategorias_DELETE_eliminaDePostgresYMarcaSynced() throws Exception {
        String catId = insertPgCategory("Mobiliario");
        int rowId = insertCategoryOutbox("DELETE", catId, "Mobiliario");
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncCategorias(synced, failed);

        assertEquals(1, synced.get());
        assertFalse(pgExists("categories", catId));
        assertEquals("SYNCED", getOutboxStatus("category_outbox", rowId));
    }

    @Test
    void syncCategorias_violacionUNIQUE_marcaDiscarded() throws Exception {
        // Categoria existente con nombre "Vehículos" → intentar SAVE con mismo nombre, distinto id
        insertPgCategory("Vehículos");
        int rowId = insertCategoryOutbox("SAVE", UUID.randomUUID().toString(), "Vehículos");
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncCategorias(synced, failed);

        // UNIQUE violation is a permanent failure — marked DISCARDED, not FAILED,
        // so requeueFailedChanges() doesn't loop on it forever.
        assertEquals(0, synced.get());
        assertEquals(1, failed.get());
        assertEquals("DISCARDED", getOutboxStatus("category_outbox", rowId));
    }

    // ════════════════════ syncProductos ══════════════════════════════════

    @Test
    void syncProductos_SAVE_sinConflicto_replicaEnPostgres() throws Exception {
        String catId = insertPgCategory("Cómputo");
        String prodId = UUID.randomUUID().toString();
        int rowId = insertProductOutbox("SAVE", prodId, "Laptop HP", "LAP-001", catId, null, null);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        List<ConflictoInfo> conflicts = SyncService.syncProductos(synced, failed);

        assertEquals(1, synced.get());
        assertEquals(0, failed.get());
        assertTrue(conflicts.isEmpty());
        assertTrue(pgExists("products", prodId));
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
    }

    @Test
    void syncProductos_SAVE_sinCamposExtendidos_noBorraLosDelServidor() throws Exception {
        String catId = insertPgCategory("Vehículos");
        String prodId = insertPgProduct("Camioneta", "VEH-001", catId);
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE products SET fecha_adquisicion = DATE '2020-05-01', "
                 + "vida_util_anios = 5, valor_residual = 1000, no_motor = 'MTR-77', estado_fisico = 'BUENO', "
                 + "numero_factura = 'F-123' WHERE id = ?")) {
            ps.setString(1, prodId);
            ps.executeUpdate();
        }
        // Queued the way an older SIBIM did it: none of those columns.
        insertProductOutbox("SAVE", prodId, "Camioneta editada", "VEH-001", catId, null, null);

        SyncService.syncProductos(new AtomicInteger(), new AtomicInteger());

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT nombre, fecha_adquisicion, vida_util_anios, "
                 + "valor_residual, no_motor, estado_fisico, numero_factura FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("Camioneta editada", rs.getString("nombre"), "la edición offline sí se aplica");
                assertEquals(java.sql.Date.valueOf("2020-05-01"), rs.getDate("fecha_adquisicion"));
                assertEquals(5, rs.getInt("vida_util_anios"));
                assertEquals(0, new java.math.BigDecimal("1000").compareTo(rs.getBigDecimal("valor_residual")));
                assertEquals("MTR-77", rs.getString("no_motor"));
                assertEquals("BUENO", rs.getString("estado_fisico"));
                assertEquals("F-123", rs.getString("numero_factura"));
            }
        }
    }

    @Test
    void syncProductos_SAVE_camposExtendidosEditadosOffline_llegan() throws Exception {
        String catId = insertPgCategory("Mobiliario");
        String prodId = insertPgProduct("Escritorio", "MOB-001", catId);
        int rowId = insertProductOutbox("SAVE", prodId, "Escritorio", "MOB-001", catId, null, null);
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                "UPDATE product_outbox SET fecha_adquisicion = '2021-03-15', vida_util_anios = '10', "
                + "color = 'Nogal' WHERE id = ?")) {
            ps.setInt(1, rowId);
            ps.executeUpdate();
        }

        SyncService.syncProductos(new AtomicInteger(), new AtomicInteger());

        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                 "SELECT fecha_adquisicion, vida_util_anios, color FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(java.sql.Date.valueOf("2021-03-15"), rs.getDate("fecha_adquisicion"));
                assertEquals(10, rs.getInt("vida_util_anios"));
                assertEquals("Nogal", rs.getString("color"));
            }
        }
    }

    @Test
    void syncProductos_dosEdicionesOfflineDelMismoBien_noChocanEntreSi() throws Exception {
        String catId = insertPgCategory("Cómputo dos ediciones");
        String prodId = insertPgProduct("Impresora", "IMP-001", catId);
        String baseline = pgUpdatedAt(prodId);
        // Both queued with the baseline the PC had before going offline.
        int primera = insertProductOutbox("SAVE", prodId, "Impresora (ed. 1)", "IMP-001", catId, baseline, null);
        int segunda = insertProductOutbox("SAVE", prodId, "Impresora (ed. 2)", "IMP-001", catId, baseline, null);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        List<ConflictoInfo> conflicts = SyncService.syncProductos(synced, failed);

        assertTrue(conflicts.isEmpty(), "aplicar la 1a edición no debe hacer que la 2a parezca un conflicto");
        assertEquals(2, synced.get());
        assertEquals("SYNCED", getOutboxStatus("product_outbox", primera));
        assertEquals("SYNCED", getOutboxStatus("product_outbox", segunda));
        assertEquals("Impresora (ed. 2)", pgString("SELECT nombre FROM products WHERE id = ?", prodId));
    }

    @Test
    void syncProductosLuegoMovimientos_edicionOfflineConStockYaSumado_noDuplicaElStock() throws Exception {
        String catId = insertPgCategory("Cómputo stock");
        String prodId = insertPgProduct("Tóner", "TON-001", catId);   // stock 10 on the server
        // Offline: ENTRADA of 5 (local stock → 15), then an edit of the same bien,
        // whose queued copy therefore already carries stock 15.
        int edicion = insertProductOutbox("SAVE", prodId, "Tóner negro", "TON-001", catId, pgUpdatedAt(prodId), null);
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                "UPDATE product_outbox SET stock_actual = 15 WHERE id = ?")) {
            ps.setInt(1, edicion);
            ps.executeUpdate();
        }
        insertMovementOutbox(UUID.randomUUID().toString(), prodId, "entrada", 5);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncProductos(synced, failed);
        SyncService.syncMovimientos(synced, failed);

        assertEquals(0, failed.get());
        assertEquals("15", pgString("SELECT stock_actual::text FROM products WHERE id = ?", prodId),
            "el movimiento se aplica una sola vez: 10 + 5");
    }

    private String pgUpdatedAt(String prodId) throws SQLException {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT updated_at FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getTimestamp(1).toLocalDateTime().toString();
            }
        }
    }

    private String pgString(String sql, String id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    @Test
    void syncProductos_SAVE_snapshotAtNulo_omiteDeteccionDeConflicto() throws Exception {
        String catId = insertPgCategory("Cómputo 2");
        String prodId = insertPgProduct("Monitor LG", "MON-001", catId);
        // server_snapshot_at null → conflict check skipped, upsert proceeds
        int rowId = insertProductOutbox("SAVE", prodId, "Monitor LG actualizado", "MON-001", catId, null, null);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        List<ConflictoInfo> conflicts = SyncService.syncProductos(synced, failed);

        assertEquals(1, synced.get());
        assertTrue(conflicts.isEmpty());
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
    }

    @Test
    void syncProductos_SAVE_servidorModificadoDespuesDelSnapshot_marcaConflicto() throws Exception {
        String catId = insertPgCategory("Cómputo 3");
        // Product inserted NOW() → updated_at is current
        String prodId = insertPgProduct("Router Cisco", "ROU-001", catId);
        // Snapshot from yesterday → server is newer → CONFLICT
        String snapshotAyer = LocalDateTime.now().minusDays(1).toString();
        int rowId = insertProductOutbox("SAVE", prodId, "Router Cisco offline", "ROU-001", catId, snapshotAyer, null);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        List<ConflictoInfo> conflicts = SyncService.syncProductos(synced, failed);

        assertEquals(0, synced.get());
        assertEquals(1, conflicts.size());
        assertEquals(prodId, conflicts.get(0).versionOffline().getId());
        assertEquals("Router Cisco offline", conflicts.get(0).versionOffline().getNombre());
        assertEquals("CONFLICT", getOutboxStatus("product_outbox", rowId));
    }

    @Test
    void conflictoQueNadieResolvio_vuelveAPresentarseEnLaSiguientePasada() throws Exception {
        String catId = insertPgCategory("Cómputo 3b");
        String prodId = insertPgProduct("Switch HP", "SWI-001", catId);
        String snapshotAyer = LocalDateTime.now().minusDays(1).toString();
        int rowId = insertProductOutbox("SAVE", prodId, "Switch HP offline", "SWI-001", catId, snapshotAyer, null);

        // First pass flags it; the app is closed with the dialog still open.
        List<ConflictoInfo> primera = SyncService.syncProductos(new AtomicInteger(), new AtomicInteger());
        assertEquals(1, primera.size());
        assertTrue(SyncService.conflictosSinResolver(primera).isEmpty(),
            "los de esta pasada no se repiten en el mismo diálogo");

        // Next pass: nothing PENDING, but the conflict is still there to decide.
        List<ConflictoInfo> segunda = SyncService.syncProductos(new AtomicInteger(), new AtomicInteger());
        assertTrue(segunda.isEmpty());
        List<ConflictoInfo> sinResolver = SyncService.conflictosSinResolver(segunda);
        assertEquals(1, sinResolver.size());
        assertEquals(rowId, sinResolver.get(0).outboxId());
        assertEquals("Switch HP offline", sinResolver.get(0).versionOffline().getNombre());
        assertEquals("Switch HP", sinResolver.get(0).versionServidor().getNombre());

        // Once decided it is gone for good.
        SyncService.resolveConflicto(rowId, null, "SAVE");
        assertTrue(SyncService.conflictosSinResolver(List.of()).isEmpty());
    }

    @Test
    void unSoloFalloDeConexion_noPasaAModoOffline() {
        assertFalse(SyncService.debePasarAOffline(1), "un pool ocupado unos segundos falla igual que un servidor caído");
        assertTrue(SyncService.debePasarAOffline(2));
    }

    @Test
    void syncProductos_SAVE_snapshotMasRecienteQueServidor_sincronizaSinConflicto() throws Exception {
        String catId = insertPgCategory("Cómputo 4");
        String prodId = insertPgProduct("Impresora HP", "IMP-001", catId);
        // Force server updated_at to 3 days ago
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "UPDATE products SET updated_at = ? WHERE id = ?")) {
            ps.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now().minusDays(3)));
            ps.setString(2, prodId);
            ps.executeUpdate();
        }
        // Snapshot from yesterday → newer than server → no conflict
        String snapshotAyer = LocalDateTime.now().minusDays(1).toString();
        int rowId = insertProductOutbox("SAVE", prodId, "Impresora HP actualizada", "IMP-001", catId, snapshotAyer, null);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        List<ConflictoInfo> conflicts = SyncService.syncProductos(synced, failed);

        assertEquals(1, synced.get());
        assertTrue(conflicts.isEmpty());
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
    }

    @Test
    void syncProductos_BAJA_aplicaDarDeBajaEnPostgres() throws Exception {
        String catId = insertPgCategory("Maquinaria");
        String prodId = insertPgProduct("Compresor Ingersoll", "COM-001", catId);
        int rowId = insertProductOutbox("BAJA", prodId, "Compresor Ingersoll", "COM-001", catId, null, "Obsoleto");
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncProductos(synced, failed);

        assertEquals(1, synced.get());
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT fecha_baja FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertNotNull(rs.getDate("fecha_baja"), "fecha_baja debe ser no nula tras la baja patrimonial");
            }
        }
    }

    @Test
    void syncProductos_REACTIVAR_quitaFechaBaja() throws Exception {
        String catId = insertPgCategory("Herramientas");
        String prodId = insertPgProduct("Taladro Bosch", "TAL-001", catId);
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "UPDATE products SET fecha_baja = CURRENT_DATE, motivo_baja = 'Prueba' WHERE id = ?")) {
            ps.setString(1, prodId);
            ps.executeUpdate();
        }
        int rowId = insertProductOutbox("REACTIVAR", prodId, "Taladro Bosch", "TAL-001", catId, null, null);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncProductos(synced, failed);

        assertEquals(1, synced.get());
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT fecha_baja FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertNull(rs.getDate("fecha_baja"), "fecha_baja debe ser null tras reactivar");
            }
        }
    }

    // ════════════════════ syncMovimientos ════════════════════════════════

    @Test
    void syncMovimientos_ADD_creaMovimientoEnPostgresYActualizaStock() throws Exception {
        String catId = insertPgCategory("Transporte");
        String prodId = insertPgProduct("Camioneta Ford", "CAM-001", catId);
        String movId = UUID.randomUUID().toString();
        int rowId = insertMovementOutbox(movId, prodId, "entrada", 5);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncMovimientos(synced, failed);

        assertEquals(1, synced.get());
        assertEquals(0, failed.get());
        assertTrue(pgExists("movements", movId));
        assertEquals("SYNCED", getOutboxStatus("movement_outbox", rowId));
        // Stock should have increased by 5 (from 10 to 15)
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT stock_actual FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(15, rs.getInt(1), "El stock debe incrementar en 5 tras la entrada");
            }
        }
    }

    // ════════════════════ syncConteos ════════════════════════════════════

    private int insertConteoOutbox(String conteoId, String usuarioId, String usuarioNombre,
                                   int totalContados, int totalDiscrepancias) throws SQLException {
        String sql = """
            INSERT INTO conteo_outbox (conteo_id, usuario_id, usuario_nombre,
                total_contados, total_discrepancias, created_at, status)
            VALUES (?, ?, ?, ?, ?, strftime('%Y-%m-%dT%H:%M:%S', 'now'), 'PENDING')
            """;
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, conteoId);
            ps.setString(2, usuarioId);
            ps.setString(3, usuarioNombre);
            ps.setInt(4, totalContados);
            ps.setInt(5, totalDiscrepancias);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) { return rs.next() ? rs.getInt(1) : -1; }
        }
    }

    private void insertConteoItemOutbox(String conteoId, String itemId, String productoId,
                                        String productoNombre, String area,
                                        int stockSistema, int stockContado, boolean ajustado) throws SQLException {
        String sql = """
            INSERT INTO conteo_items_outbox (conteo_id, item_id, producto_id, producto_nombre,
                area, stock_sistema, stock_contado, ajustado)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(sql)) {
            ps.setString(1, conteoId);
            ps.setString(2, itemId);
            ps.setString(3, productoId);
            ps.setString(4, productoNombre);
            ps.setString(5, area);
            ps.setInt(6, stockSistema);
            ps.setInt(7, stockContado);
            ps.setInt(8, ajustado ? 1 : 0);
            ps.executeUpdate();
        }
    }

    @Test
    void syncConteos_SAVE_replicaEnPostgresYMarcaSynced() throws Exception {
        String catId  = insertPgCategory("Mobiliario Conteo");
        String prodId = insertPgProduct("Escritorio Roble", "ESC-001", catId);
        String conteoId = UUID.randomUUID().toString();
        String itemId   = UUID.randomUUID().toString();
        int rowId = insertConteoOutbox(conteoId, "test-admin", "Admin Test", 3, 1);
        insertConteoItemOutbox(conteoId, itemId, prodId, "Escritorio", "Almacen", 10, 8, true);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncConteos(synced, failed);

        assertEquals(1, synced.get());
        assertEquals(0, failed.get());
        assertTrue(pgExists("conteos_fisicos", conteoId), "conteo debe existir en Postgres");
        assertEquals("SYNCED", getOutboxStatus("conteo_outbox", rowId));
        // Verify item was replicated
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM conteo_items WHERE conteo_id = ?")) {
            ps.setString(1, conteoId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(1, rs.getInt(1), "Debe haber 1 item replicado en Postgres");
            }
        }
    }

    @Test
    void syncConteos_conteoYaExisteEnPostgres_marcaFailed() throws Exception {
        String conteoId = UUID.randomUUID().toString();
        // Pre-insert conteo in Postgres so the sync will hit a PK duplicate
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "INSERT INTO conteos_fisicos (id, usuario_id, usuario_nombre, " +
                "total_contados, total_discrepancias, created_at) VALUES (?,?,?,?,?,NOW())")) {
            ps.setString(1, conteoId);
            ps.setString(2, "test-admin");
            ps.setString(3, "Admin Test");
            ps.setInt(4, 1);
            ps.setInt(5, 0);
            ps.executeUpdate();
        }
        int rowId = insertConteoOutbox(conteoId, "test-admin", "Admin Test", 1, 0);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncConteos(synced, failed);

        // Duplicate primary key is a permanent failure — marked DISCARDED so
        // requeueFailedChanges() doesn't retry it on every subsequent poll.
        assertEquals(0, synced.get());
        assertEquals(1, failed.get());
        assertEquals("DISCARDED", getOutboxStatus("conteo_outbox", rowId));
        // …and it must show up in the list of discarded changes (conteo_outbox has no
        // "operacion" column: the query used to fail and the entry was counted but invisible).
        assertTrue(SyncService.getDiscarded().stream().anyMatch(e -> e.rowId() == rowId && e.tableLabel().startsWith("Conteo")),
            "el conteo descartado aparece en la lista de cambios descartados");
    }

    // ════════════════════ syncAuditLog ═══════════════════════════════════

    @Test
    void syncAuditLog_replicaEntradaEnPostgres() throws Exception {
        String auditId = UUID.randomUUID().toString();
        String entidadId = UUID.randomUUID().toString();
        int rowId = insertAuditOutbox(auditId, entidadId);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncAuditLog(synced, failed);

        assertEquals(1, synced.get());
        assertTrue(pgExists("audit_log", auditId));
        assertEquals("SYNCED", getOutboxStatus("audit_log_outbox", rowId));
    }

    // ════════════════════ requeueFailedChanges ═══════════════════════════

    @Test
    void requeueFailedChanges_convierteFailedEnPendingEnTodasLasTablas() throws Exception {
        Connection c = OfflineStore.sharedConnection();
        try (Statement st = c.createStatement()) {
            st.executeUpdate("""
                INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, categoria_id,
                    stock_actual, stock_minimo, stock_maximo, area, created_at, status)
                VALUES ('SAVE','prod-fail','Prod Fail','COD-F','cat-f',0,0,100,'A',datetime('now'),'FAILED')
                """);
            st.executeUpdate("""
                INSERT INTO category_outbox (operacion, categoria_id, nombre, color, created_at, status)
                VALUES ('SAVE','cat-fail','Cat Fail','#fff',datetime('now'),'FAILED')
                """);
            st.executeUpdate("""
                INSERT INTO movement_outbox (operacion, movimiento_id, producto_id, tipo, cantidad,
                    motivo, usuario_nombre, estado, created_at, status)
                VALUES ('ADD','mov-fail','prod-fail','entrada',1,'x','Test','APROBADO',datetime('now'),'FAILED')
                """);
        }

        SyncService.requeueFailedChanges();

        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM product_outbox WHERE producto_id = 'prod-fail'");
             ResultSet rs = ps.executeQuery()) {
            assertTrue(rs.next());
            assertEquals("PENDING", rs.getString(1), "product_outbox FAILED debe quedar PENDING");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM category_outbox WHERE categoria_id = 'cat-fail'");
             ResultSet rs = ps.executeQuery()) {
            assertTrue(rs.next());
            assertEquals("PENDING", rs.getString(1), "category_outbox FAILED debe quedar PENDING");
        }
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM movement_outbox WHERE movimiento_id = 'mov-fail'");
             ResultSet rs = ps.executeQuery()) {
            assertTrue(rs.next());
            assertEquals("PENDING", rs.getString(1), "movement_outbox FAILED debe quedar PENDING");
        }
    }

    // ════════════════════ countPending ═══════════════════════════════════

    @Test
    void countPending_sumaPendingYFailed_ignoraSyncedConflictDiscarded() throws Exception {
        Connection c = OfflineStore.sharedConnection();
        try (Statement st = c.createStatement()) {
            // product_outbox: 2 PENDING, 1 FAILED, 1 SYNCED, 1 CONFLICT  → contribuye 3
            for (String s : new String[]{"PENDING", "PENDING", "FAILED", "SYNCED", "CONFLICT"}) {
                st.executeUpdate(
                    "INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, categoria_id," +
                    "stock_actual, stock_minimo, stock_maximo, area, created_at, status) VALUES " +
                    "('SAVE','" + UUID.randomUUID() + "','N','C-" + UUID.randomUUID() + "','cat-x'," +
                    "0,0,100,'A',datetime('now'),'" + s + "')");
            }
            // category_outbox: 1 PENDING → contribuye 1
            st.executeUpdate(
                "INSERT INTO category_outbox (operacion, categoria_id, nombre, color, created_at, status) " +
                "VALUES ('SAVE','" + UUID.randomUUID() + "','Cat P','#f00',datetime('now'),'PENDING')");
        }

        int count = SyncService.countPending();

        assertEquals(4, count, "2 PENDING + 1 FAILED de products + 1 PENDING de categories = 4");
    }

    // ════════════════════ resolveConflicto ═══════════════════════════════

    @Test
    void resolveConflicto_conVersionOffline_guardaEnPostgresYMarcaSynced() throws Exception {
        String catId = insertPgCategory("Informática");
        String prodId = UUID.randomUUID().toString();
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement("""
            INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, categoria_id,
                stock_actual, stock_minimo, stock_maximo, area, created_at, status)
            VALUES ('SAVE', ?, 'PC Escritorio', 'PC-001', ?, 0, 0, 100, 'Almacen', datetime('now'), 'CONFLICT')
            """)) {
            ps.setString(1, prodId);
            ps.setString(2, catId);
            ps.executeUpdate();
        }
        int rowId = outboxId("product_outbox", "producto_id", prodId);

        Producto offline = new Producto();
        offline.setId(prodId);
        offline.setNombre("PC Escritorio");
        offline.setCodigo("PC-001");
        offline.setCategoriaId(catId);
        offline.setPrecioCompra(BigDecimal.ZERO);
        offline.setPrecioVenta(BigDecimal.ZERO);
        offline.setStockActual(0);
        offline.setStockMinimo(0);
        offline.setStockMaximo(100);
        offline.setUnidad(UnidadMedida.PIEZA);
        offline.setArea("Almacen");

        SyncService.resolveConflicto(rowId, offline, "SAVE");

        assertTrue(pgExists("products", prodId));
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
    }

    /** An área's "usar mi versión" carried its whole stale offline copy: the
     *  precio and código Patrimonio had changed on the server went back. Only
     *  what an área may edit (ubicación, descripción, estado físico, fotos) goes. */
    @Test
    void resolveConflicto_comoCuentaDeArea_soloAplicaLoQueElAreaEdita() throws Exception {
        String area = "Secretaría General Municipal";
        String catId = insertPgCategory("Mobiliario conflicto");
        var repo = new com.sibim.repository.ProductoRepository();
        Producto enServidor = bienSgm(catId, "Escritorio", "SGM/07", area);
        enServidor.setPrecioCompra(new BigDecimal("5000"));
        enServidor.setPrecioVenta(new BigDecimal("5000"));
        enServidor.setUbicacion("Oficina 1");
        repo.saveOnline(enServidor);

        Producto offline = enServidor.copia();
        offline.setPrecioCompra(new BigDecimal("100"));   // the área's copy, from before Patrimonio's change
        offline.setPrecioVenta(new BigDecimal("100"));
        offline.setCodigo("SGM/99");
        offline.setUbicacion("Bodega");                   // what the área actually changed
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement("""
            INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, categoria_id,
                stock_actual, stock_minimo, stock_maximo, area, created_at, status)
            VALUES ('SAVE', ?, 'Escritorio', 'SGM/99', ?, 1, 0, 1, ?, datetime('now'), 'CONFLICT')
            """)) {
            ps.setString(1, enServidor.getId());
            ps.setString(2, catId);
            ps.setString(3, area);
            ps.executeUpdate();
        }
        int rowId = outboxId("product_outbox", "producto_id", enServidor.getId());

        com.sibim.model.Usuario secretaria = new com.sibim.model.Usuario();
        secretaria.setId("u-sgm"); secretaria.setRol(com.sibim.model.enums.Rol.SECRETARIO); secretaria.setArea(area);
        com.sibim.session.SessionManager.setCurrentUser(secretaria);
        try {
            SyncService.resolveConflicto(rowId, offline, "SAVE");
        } finally {
            com.sibim.session.SessionManager.logout();
        }

        Producto r = repo.findByIdOnline(enServidor.getId()).orElseThrow();
        assertEquals("Bodega", r.getUbicacion());
        assertEquals(0, new BigDecimal("5000").compareTo(r.getPrecioCompra()), "el precio de Patrimonio se queda");
        assertEquals("SGM/07", r.getCodigo());
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
    }

    /** A bien captured offline took its número from this PC's copy; if another
     *  PC used it meanwhile it gets the next free one instead of being discarded. */
    @Test
    void altaOffline_conCodigoYaOcupadoEnElServidor_tomaElSiguienteLibre() throws Exception {
        String area = "Secretaría General Municipal";   // prefijo SGM
        String catId = insertPgCategory("Mobiliario sync");
        var repo = new com.sibim.repository.ProductoRepository();
        Producto enServidor = bienSgm(catId, "Silla de otra PC", "SGM/01", area);
        repo.saveOnline(enServidor);

        Producto offline = bienSgm(catId, "Silla capturada sin conexión", "SGM/01", area);
        SyncService.guardarReplicado(repo, offline);

        assertEquals("SGM/02", repo.findByIdOnline(offline.getId()).orElseThrow().getCodigo());
        assertEquals("SGM/01", repo.findByIdOnline(enServidor.getId()).orElseThrow().getCodigo());
    }

    private static Producto bienSgm(String catId, String nombre, String codigo, String area) {
        Producto p = new Producto();
        p.setId(UUID.randomUUID().toString());
        p.setNombre(nombre);
        p.setCodigo(codigo);
        p.setCategoriaId(catId);
        p.setPrecioCompra(BigDecimal.ZERO);
        p.setPrecioVenta(BigDecimal.ZERO);
        p.setStockActual(1);
        p.setStockMinimo(0);
        p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA);
        p.setArea(area);
        return p;
    }

    @Test
    void resolveConflicto_sinVersionOffline_descartaYMarcaDiscarded() throws Exception {
        String prodId = UUID.randomUUID().toString();
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement("""
            INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, categoria_id,
                stock_actual, stock_minimo, stock_maximo, area, created_at, status)
            VALUES ('SAVE', ?, 'Laptop Obsoleta', 'LAP-DIS', 'cat-dis', 0, 0, 100, 'Almacen', datetime('now'), 'CONFLICT')
            """)) {
            ps.setString(1, prodId);
            ps.executeUpdate();
        }
        int rowId = outboxId("product_outbox", "producto_id", prodId);

        // offlineMode=false → early return before Platform.runLater()
        SyncService.resolveConflicto(rowId, null, "SAVE");

        assertEquals("DISCARDED", getOutboxStatus("product_outbox", rowId));
    }

    // ════════════════════ nuevos tests ═══════════════════════════════════

    @Test
    void syncMovimientos_SALIDA_decrementaStock() throws Exception {
        String catId = insertPgCategory("Logística");
        String prodId = insertPgProduct("Caja de herramientas", "CAJ-001", catId);
        String movId = UUID.randomUUID().toString();
        int rowId = insertMovementOutbox(movId, prodId, "salida", 5);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncMovimientos(synced, failed);

        assertEquals(1, synced.get());
        assertEquals(0, failed.get());
        assertTrue(pgExists("movements", movId));
        assertEquals("SYNCED", getOutboxStatus("movement_outbox", rowId));
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT stock_actual FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals(5, rs.getInt(1), "El stock debe decrementar en 5 tras la salida (10 - 5 = 5)");
            }
        }
    }

    @Test
    void syncMovimientos_productoInexistente_marcaDiscarded() throws Exception {
        String movId = UUID.randomUUID().toString();
        String prodIdInexistente = UUID.randomUUID().toString();
        int rowId = insertMovementOutbox(movId, prodIdInexistente, "entrada", 3);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncMovimientos(synced, failed);

        assertEquals(0, synced.get());
        assertEquals(1, failed.get());
        assertEquals("DISCARDED", getOutboxStatus("movement_outbox", rowId));
    }

    @Test
    void syncMovimientos_multiplesPendientes_todosSynced() throws Exception {
        String catId = insertPgCategory("Almacén General");
        String prodId1 = insertPgProduct("Escritorio Ejecutivo", "ESC-E01", catId);
        String prodId2 = insertPgProduct("Silla Ergonómica", "SIL-E02", catId);
        String prodId3 = insertPgProduct("Archivero Metálico", "ARC-E03", catId);
        String movId1 = UUID.randomUUID().toString();
        String movId2 = UUID.randomUUID().toString();
        String movId3 = UUID.randomUUID().toString();
        int rowId1 = insertMovementOutbox(movId1, prodId1, "entrada", 1);
        int rowId2 = insertMovementOutbox(movId2, prodId2, "entrada", 2);
        int rowId3 = insertMovementOutbox(movId3, prodId3, "entrada", 3);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        SyncService.syncMovimientos(synced, failed);

        assertEquals(3, synced.get());
        assertEquals(0, failed.get());
        assertTrue(pgExists("movements", movId1));
        assertTrue(pgExists("movements", movId2));
        assertTrue(pgExists("movements", movId3));
        assertEquals("SYNCED", getOutboxStatus("movement_outbox", rowId1));
        assertEquals("SYNCED", getOutboxStatus("movement_outbox", rowId2));
        assertEquals("SYNCED", getOutboxStatus("movement_outbox", rowId3));
    }

    @Test
    void resolveConflicto_operacionBAJA_aplicaDarDeBaja() throws Exception {
        String catId = insertPgCategory("Patrimonio");
        String prodId = insertPgProduct("Proyector Epson", "PRO-B01", catId);
        int rowId = insertProductOutbox("BAJA", prodId, "Proyector Epson", "PRO-B01", catId, null, "Prueba");
        // Actualizar el status a CONFLICT directamente
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                "UPDATE product_outbox SET status = 'CONFLICT' WHERE id = ?")) {
            ps.setInt(1, rowId);
            ps.executeUpdate();
        }

        Producto versionOffline = new Producto();
        versionOffline.setId(prodId);
        versionOffline.setNombre("Proyector Epson");
        versionOffline.setCodigo("PRO-B01");
        versionOffline.setCategoriaId(catId);
        versionOffline.setMotivoBaja("Prueba");
        versionOffline.setPrecioCompra(java.math.BigDecimal.ZERO);
        versionOffline.setPrecioVenta(java.math.BigDecimal.ZERO);
        versionOffline.setStockActual(0);
        versionOffline.setStockMinimo(0);
        versionOffline.setStockMaximo(100);
        versionOffline.setUnidad(com.sibim.model.enums.UnidadMedida.PIEZA);
        versionOffline.setArea("Almacen");

        SyncService.resolveConflicto(rowId, versionOffline, "BAJA");

        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT fecha_baja FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertNotNull(rs.getDate("fecha_baja"), "fecha_baja debe ser no nula tras aplicar BAJA");
            }
        }
    }

    @Test
    void resolveConflicto_operacionREACTIVAR_limpiaBaja() throws Exception {
        String catId = insertPgCategory("Equipo Médico");
        String prodId = insertPgProduct("Tensiómetro Digital", "TEN-R01", catId);
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "UPDATE products SET fecha_baja = CURRENT_DATE, motivo_baja = 'Prueba' WHERE id = ?")) {
            ps.setString(1, prodId);
            ps.executeUpdate();
        }
        int rowId = insertProductOutbox("REACTIVAR", prodId, "Tensiómetro Digital", "TEN-R01", catId, null, null);
        try (PreparedStatement ps = OfflineStore.sharedConnection().prepareStatement(
                "UPDATE product_outbox SET status = 'CONFLICT' WHERE id = ?")) {
            ps.setInt(1, rowId);
            ps.executeUpdate();
        }

        Producto versionOffline = new Producto();
        versionOffline.setId(prodId);
        versionOffline.setNombre("Tensiómetro Digital");
        versionOffline.setCodigo("TEN-R01");
        versionOffline.setCategoriaId(catId);
        versionOffline.setPrecioCompra(java.math.BigDecimal.ZERO);
        versionOffline.setPrecioVenta(java.math.BigDecimal.ZERO);
        versionOffline.setStockActual(0);
        versionOffline.setStockMinimo(0);
        versionOffline.setStockMaximo(100);
        versionOffline.setUnidad(com.sibim.model.enums.UnidadMedida.PIEZA);
        versionOffline.setArea("Almacen");

        SyncService.resolveConflicto(rowId, versionOffline, "REACTIVAR");

        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId));
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                "SELECT fecha_baja FROM products WHERE id = ?")) {
            ps.setString(1, prodId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertNull(rs.getDate("fecha_baja"), "fecha_baja debe ser null tras reactivar");
            }
        }
    }

    @Test
    void countPending_outboxVacio_retornaCero() throws Exception {
        // @BeforeEach ya truncó todas las tablas de outbox
        int count = SyncService.countPending();

        assertEquals(0, count, "Sin filas pendientes, countPending debe retornar 0");
    }

    @Test
    void requeueFailedChanges_noReencola_DISCARDED() throws Exception {
        String prodIdDiscarded = UUID.randomUUID().toString();
        String prodIdFailed    = UUID.randomUUID().toString();
        Connection c = OfflineStore.sharedConnection();
        try (Statement st = c.createStatement()) {
            st.executeUpdate(
                "INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, categoria_id, " +
                "stock_actual, stock_minimo, stock_maximo, area, created_at, status) VALUES " +
                "('SAVE','" + prodIdDiscarded + "','Prod Discarded','COD-DISC','cat-x'," +
                "0,0,100,'A',datetime('now'),'DISCARDED')");
            st.executeUpdate(
                "INSERT INTO product_outbox (operacion, producto_id, nombre, codigo, categoria_id, " +
                "stock_actual, stock_minimo, stock_maximo, area, created_at, status) VALUES " +
                "('SAVE','" + prodIdFailed + "','Prod Failed','COD-FAIL','cat-x'," +
                "0,0,100,'A',datetime('now'),'FAILED')");
        }

        SyncService.requeueFailedChanges();

        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM product_outbox WHERE producto_id = ?")) {
            ps.setString(1, prodIdDiscarded);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("DISCARDED", rs.getString(1), "Las filas DISCARDED no deben reencolar");
            }
        }
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM product_outbox WHERE producto_id = ?")) {
            ps.setString(1, prodIdFailed);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertEquals("PENDING", rs.getString(1), "Las filas FAILED deben pasar a PENDING");
            }
        }
    }

    @Test
    void syncProductos_multiplesSAVE_todosSynced() throws Exception {
        String catId = insertPgCategory("Nuevos Bienes");
        String prodId1 = UUID.randomUUID().toString();
        String prodId2 = UUID.randomUUID().toString();
        String prodId3 = UUID.randomUUID().toString();
        int rowId1 = insertProductOutbox("SAVE", prodId1, "Bien Nuevo 1", "BN-001", catId, null, null);
        int rowId2 = insertProductOutbox("SAVE", prodId2, "Bien Nuevo 2", "BN-002", catId, null, null);
        int rowId3 = insertProductOutbox("SAVE", prodId3, "Bien Nuevo 3", "BN-003", catId, null, null);
        AtomicInteger synced = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        List<ConflictoInfo> conflicts = SyncService.syncProductos(synced, failed);

        assertEquals(3, synced.get());
        assertEquals(0, failed.get());
        assertTrue(conflicts.isEmpty());
        assertTrue(pgExists("products", prodId1));
        assertTrue(pgExists("products", prodId2));
        assertTrue(pgExists("products", prodId3));
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId1));
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId2));
        assertEquals("SYNCED", getOutboxStatus("product_outbox", rowId3));
    }

    // ── Cuando vuelve el internet (9-dic-2026) ───────────────────────────────

    /** «que cuando vuelva el internet se conecte a la base de datos y se suban los cambios»: while the
     *  server's door is shut it doesn't try; the moment it opens it tries at once, even after failures. */
    @Test
    void sinConexion_tocaLaPuerta_yEnCuantoSeAbreIntenta() {
        java.net.InetSocketAddress dir = java.net.InetSocketAddress.createUnresolved("servidor.prueba", 5432);
        java.util.function.Predicate<java.net.InetSocketAddress> antes = SyncService.puerta;
        boolean[] abierta = {false};
        SyncService.puerta = d -> abierta[0];
        try {
            SyncService.reiniciarSondeo();
            assertFalse(SyncService.tocaIntentarConexion(dir), "sin internet no intenta conectarse");
            SyncService.anotarIntentoFallido();
            abierta[0] = true;
            assertTrue(SyncService.tocaIntentarConexion(dir), "volvió el internet: intenta ya");
            SyncService.anotarIntentoFallido();
            assertFalse(SyncService.tocaIntentarConexion(dir), "con la puerta abierta pero sin lograrlo, espera su turno");
            assertEquals(SyncService.SONDEO_SIN_CONEXION_SEGUNDOS, SyncService.esperaSinConexion(60, dir), "revisa cada 20 s");
            assertEquals(120, SyncService.esperaSinConexion(60, null), "sin la dirección del servidor, como antes");
            assertEquals(300, SyncService.esperaSinConexion(300, null));
            SyncService.reiniciarSondeo();
            assertTrue(SyncService.tocaIntentarConexion(null), "sin la dirección, siempre intenta");
        } finally {
            SyncService.puerta = antes;
            SyncService.reiniciarSondeo();
        }
    }

    @Test
    void laPuerta_estaAbiertaSoloSiAlguienEscucha() throws Exception {
        try (java.net.ServerSocket ss = new java.net.ServerSocket(0)) {
            assertTrue(SyncService.tocarLaPuerta(java.net.InetSocketAddress.createUnresolved("127.0.0.1", ss.getLocalPort())));
        }
        int libre;
        try (java.net.ServerSocket ss = new java.net.ServerSocket(0)) { libre = ss.getLocalPort(); }
        assertFalse(SyncService.tocarLaPuerta(java.net.InetSocketAddress.createUnresolved("127.0.0.1", libre)));
        assertFalse(SyncService.tocarLaPuerta(java.net.InetSocketAddress.createUnresolved("no-existe.invalid", 5432)));
    }
}
