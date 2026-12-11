package com.sibim.repository;

import com.sibim.db.DatabaseConfig;
import com.sibim.db.offline.OfflineDocs;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.session.SessionManager;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ResguardoRepository {

    private final FolioRepository folioRepo = new FolioRepository();

    /** Resguardos belong to one área (resguardanteArea), unlike Préstamos
     *  which cross two — mirrors ProductoRepository's single-column area
     *  scoping. Returns null for admin (no restriction). */
    private static String scopeCondicion(List<Object> params) {
        java.util.Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible == null) return null;
        params.add(accessible.toArray(new String[0]));
        return "r.resguardante_area = ANY(?)";
    }

    private static void bindParams(PreparedStatement ps, Connection conn, List<Object> params) throws SQLException {
        bindParams(ps, conn, params, 1);
    }

    private static void bindParams(PreparedStatement ps, Connection conn, List<Object> params, int startIndex) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object p = params.get(i);
            int idx = startIndex + i;
            if (p instanceof String[] arr) ps.setArray(idx, conn.createArrayOf("text", arr));
            else ps.setObject(idx, p);
        }
    }

    /** The renglones of a resguardo as the PDF and the screen list them: by código
     *  (RCE/2 before RCE/10), the ones without código last. The rows themselves have no
     *  order of their own: their id is random. */
    public static final java.util.Comparator<ResguardoItem> EN_ORDEN = java.util.Comparator.comparing(
        ResguardoItem::getProductoCodigo, java.util.Comparator.nullsLast(com.sibim.util.OrdenCodigo.POR_CODIGO));

    /** Puts the renglones of {@code r} in {@link #EN_ORDEN} (in a list of its own: the one
     *  it had may not be changeable). */
    public static void ordenar(Resguardo r) {
        if (r.getItems() == null || r.getItems().size() < 2) return;
        List<ResguardoItem> items = new ArrayList<>(r.getItems());
        items.sort(EN_ORDEN);
        r.setItems(items);
    }

    /** Offline: this PC's copy (see OfflineDocs), with the same área scope. */
    private static List<Resguardo> locales() throws SQLException {
        java.util.Set<String> acc = SessionManager.getAccessibleAreas();
        return OfflineDocs.todos(OfflineDocs.RESGUARDO, Resguardo.class).stream()
            .filter(r -> acc == null || acc.contains(r.getResguardanteArea()))
            .peek(ResguardoRepository::ordenar)
            .sorted(java.util.Comparator.comparing(Resguardo::getCreadoEn,
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())))
            .toList();
    }

    public List<Resguardo> findAll() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo()) return locales();
        List<Resguardo> list = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        String scope = scopeCondicion(params);
        String sql = "SELECT r.*, "
            + "(SELECT COUNT(*) FROM resguardo_items i WHERE i.resguardo_id = r.id) AS total_items "
            + "FROM resguardos r"
            + (scope != null ? " WHERE " + scope : "")
            + " ORDER BY r.created_at DESC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, conn, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
            cargarItems(list, conn);
        }
        OfflineDocs.guardarTodos(OfflineDocs.RESGUARDO, list, Resguardo::getId);
        return list;
    }

    /** Items of every resguardo in one query — the offline copy needs them to
     *  print a resguardo without a connection. */
    private void cargarItems(List<Resguardo> resguardos, Connection conn) throws SQLException {
        if (resguardos.isEmpty()) return;
        java.util.Map<String, Resguardo> porId = new java.util.HashMap<>();
        resguardos.forEach(r -> { r.setItems(new ArrayList<>()); porId.put(r.getId(), r); });
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM resguardo_items WHERE resguardo_id = ANY(?) ORDER BY id")) {
            ps.setArray(1, conn.createArrayOf("text", porId.keySet().toArray(new String[0])));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ResguardoItem item = mapItem(rs);
                    Resguardo r = porId.get(item.getResguardoId());
                    if (r != null) r.getItems().add(item);
                }
            }
        }
        resguardos.forEach(ResguardoRepository::ordenar);
    }

    public Resguardo findById(String id) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return null;
        if (OfflineDocs.activo())
            return locales().stream().filter(r -> r.getId().equals(id)).findFirst().orElse(null);
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "SELECT * FROM resguardos r WHERE r.id = ?" + (scope != null ? " AND " + scope : "");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            bindParams(ps, conn, scopeParams, 2);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Resguardo r = mapRow(rs);
                    r.setItems(findItems(id, conn));
                    return r;
                }
            }
        }
        return null;
    }

    public Resguardo save(Resguardo resguardo) throws SQLException {
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Resguardos no disponibles en modo demo");
        if (resguardo.getId() == null) resguardo.setId(UUID.randomUUID().toString());
        com.sibim.model.Usuario u = SessionManager.getCurrentUser();
        if (u != null) {
            resguardo.setCreadoPorId(u.getId());
            resguardo.setCreadoPorNombre(u.getNombre());
        }
        if (OfflineDocs.activo()) {
            // Saved on this PC with a provisional folio; SyncService creates it
            // on the server (real folio) when the connection is back.
            resguardo.setNumero(OfflineDocs.folioProvisional("RSG", resguardo.getId()));
            resguardo.setEstado(Resguardo.ESTADO_ACTIVO);
            resguardo.setCreadoEn(LocalDateTime.now());
            for (ResguardoItem item : resguardo.getItems()) {
                if (item.getId() == null) item.setId(UUID.randomUUID().toString());
                item.setResguardoId(resguardo.getId());
            }
            OfflineDocs.registrar(OfflineDocs.RESGUARDO, "CREAR", resguardo.getId(), resguardo);
            com.sibim.db.offline.OfflineStore.asignarResguardanteLocal(resguardo.getItems().stream()
                .map(ResguardoItem::getProductoId).filter(java.util.Objects::nonNull).toList(),
                resguardo.getResguardanteNombre());
            return resguardo;
        }
        return saveOnline(resguardo);
    }

    /** Writes to the server whatever the offline flag says — SyncService
     *  replays offline resguardos through here. A provisional folio is
     *  replaced by the next real one. */
    public Resguardo saveOnline(Resguardo resguardo) throws SQLException {
        if (resguardo.getId() == null) resguardo.setId(UUID.randomUUID().toString());


        String sql = """
            INSERT INTO resguardos
              (id, numero, resguardante_nombre, resguardante_cargo, resguardante_area,
               creado_por_id, creado_por_nombre, observaciones, estado, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,NOW())
            """;
        resguardo.setNumero(folioRepo.guardarConFolio("RSG", resguardo.getNumero(), (conn, numero) -> {
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, resguardo.getId());
                ps.setString(2, numero);
                ps.setString(3, resguardo.getResguardanteNombre());
                ps.setString(4, resguardo.getResguardanteCargo());
                ps.setString(5, resguardo.getResguardanteArea());
                ps.setString(6, resguardo.getCreadoPorId());
                ps.setString(7, resguardo.getCreadoPorNombre());
                ps.setString(8, resguardo.getObservaciones());
                ps.setString(9, Resguardo.ESTADO_ACTIVO);
                ps.executeUpdate();
            }
            saveItems(resguardo.getId(), resguardo.getItems(), conn);
            asignarResguardante(conn, resguardo);
        }));
        resguardo.setCreadoEn(LocalDateTime.now());
        return resguardo;
    }

    /** Cancels {@code juntados} — they keep their bienes listed, as they were signed —
     *  and creates {@code nuevo} with all of them, in one transaction: nothing changes
     *  if one of them is no longer in force. {@code nota} goes to each cancelled one,
     *  with "{folio}" replaced by the new folio. Online only.
     *  @return the new resguardo with its folio */
    public Resguardo juntar(Resguardo nuevo, List<String> juntados, String nota) throws SQLException {
        if (!SessionManager.isAdmin())
            throw new SecurityException("Solo el administrador puede juntar resguardos");
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Resguardos no disponibles en modo demo");
        if (OfflineDocs.activo())
            throw new IllegalStateException("Juntar resguardos requiere conexión con el servidor");
        if (nuevo.getId() == null) nuevo.setId(UUID.randomUUID().toString());
        com.sibim.model.Usuario u = SessionManager.getCurrentUser();
        if (u != null) {
            nuevo.setCreadoPorId(u.getId());
            nuevo.setCreadoPorNombre(u.getNombre());
        }
        String insertar = """
            INSERT INTO resguardos
              (id, numero, resguardante_nombre, resguardante_cargo, resguardante_area,
               creado_por_id, creado_por_nombre, observaciones, estado, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,NOW())
            """;
        nuevo.setNumero(folioRepo.guardarConFolio("RSG", null, (conn, numero) -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE resguardos SET estado = 'CANCELADO', observaciones = CONCAT_WS(' ', NULLIF(observaciones, ''), ?) "
                    + "WHERE id = ANY(?) AND estado = 'ACTIVO'")) {
                ps.setString(1, nota.replace("{folio}", numero));
                ps.setArray(2, conn.createArrayOf("text", juntados.toArray(new String[0])));
                if (ps.executeUpdate() != juntados.size())
                    throw new SQLException("Alguno de esos resguardos ya no estaba vigente; no se juntó nada");
            }
            try (PreparedStatement ps = conn.prepareStatement(insertar)) {
                ps.setString(1, nuevo.getId());
                ps.setString(2, numero);
                ps.setString(3, nuevo.getResguardanteNombre());
                ps.setString(4, nuevo.getResguardanteCargo());
                ps.setString(5, nuevo.getResguardanteArea());
                ps.setString(6, nuevo.getCreadoPorId());
                ps.setString(7, nuevo.getCreadoPorNombre());
                ps.setString(8, nuevo.getObservaciones());
                ps.setString(9, Resguardo.ESTADO_ACTIVO);
                ps.executeUpdate();
            }
            for (ResguardoItem it : nuevo.getItems()) it.setId(null);   // new renglones, the old ones stay with their paper
            saveItems(nuevo.getId(), nuevo.getItems(), conn);
            asignarResguardante(conn, nuevo);
        }));
        nuevo.setEstado(Resguardo.ESTADO_ACTIVO);
        nuevo.setCreadoEn(LocalDateTime.now());
        return nuevo;
    }

    /** Marks (or, with {@code temporalDe} null, unmarks) bienes of a resguardo in force as held
     *  only until whoever takes the post arrives. Online only.
     *  @return how many renglones changed */
    public int marcarTemporal(String resguardoId, java.util.Collection<String> productoIds, String temporalDe) throws SQLException {
        if (!SessionManager.isAdmin())
            throw new SecurityException("Solo el administrador marca bienes como temporales");
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Resguardos no disponibles en modo demo");
        if (OfflineDocs.activo())
            throw new IllegalStateException("Marcar como temporal requiere conexión con el servidor");
        String sql = """
            UPDATE resguardo_items i SET temporal_de = ?, temporal_desde = CASE WHEN CAST(? AS TEXT) IS NULL THEN NULL ELSE CURRENT_DATE END
            FROM resguardos r
            WHERE r.id = i.resguardo_id AND r.estado = 'ACTIVO' AND i.resguardo_id = ? AND i.producto_id = ANY(?)
            """;
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, temporalDe);
            ps.setString(2, temporalDe);
            ps.setString(3, resguardoId);
            ps.setArray(4, conn.createArrayOf("text", productoIds.toArray(new String[0])));
            return ps.executeUpdate();
        }
    }

    /** The signed resguardo is the source of truth for who holds each bien:
     *  products.resguardante follows it instead of being typed separately,
     *  so the column in Bienes and the documents can't disagree. */
    private static void asignarResguardante(Connection conn, Resguardo resguardo) throws SQLException {
        List<String> ids = resguardo.getItems() == null ? List.of() : resguardo.getItems().stream()
            .map(ResguardoItem::getProductoId).filter(java.util.Objects::nonNull).toList();
        if (ids.isEmpty()) return;
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE products SET resguardante = ?, updated_at = NOW() WHERE id = ANY(?)")) {
            ps.setString(1, resguardo.getResguardanteNombre());
            ps.setArray(2, conn.createArrayOf("text", ids.toArray(new String[0])));
            ps.executeUpdate();
        }
    }

    public void cancelar(String id) throws SQLException {
        if (!SessionManager.isAdmin())
            throw new SecurityException("Solo el administrador puede cancelar resguardos");
        if (DatabaseConfig.isDemoMode()) return;
        if (OfflineDocs.activo()) {
            Resguardo r = OfflineDocs.uno(OfflineDocs.RESGUARDO, id, Resguardo.class)
                .orElseThrow(() -> new SQLException("Resguardo no encontrado en esta PC: " + id));
            r.setEstado(Resguardo.ESTADO_CANCELADO);
            OfflineDocs.registrar(OfflineDocs.RESGUARDO, "CANCELAR", id, r);
            return;
        }
        cancelarOnline(id);
    }

    public void cancelarOnline(String id) throws SQLException {
        // The bienes of a cancelled resguardo are left without resguardante —
        // unless another active resguardo still covers them.
        String liberar = """
            UPDATE products p SET resguardante = NULL, updated_at = NOW()
            WHERE p.id IN (SELECT producto_id FROM resguardo_items WHERE resguardo_id = ?)
              AND p.resguardante = (SELECT resguardante_nombre FROM resguardos WHERE id = ?)
              AND NOT EXISTS (SELECT 1 FROM resguardo_items i JOIN resguardos r ON r.id = i.resguardo_id
                              WHERE i.producto_id = p.id AND r.estado = 'ACTIVO' AND r.id <> ?)
            """;
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(liberar)) {
                    ps.setString(1, id); ps.setString(2, id); ps.setString(3, id);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE resguardos SET estado = 'CANCELADO' WHERE id = ?")) {
                    ps.setString(1, id);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /** Takes one bien out of an active resguardo, so it can be dado de baja or
     *  transferred without cancelling the document for everything else it
     *  covers. The bien is left without resguardante, {@code nota} is added to
     *  the resguardo's observaciones (the signed paper still lists the bien),
     *  and a resguardo left empty is cancelled.
     *  Online only, like the baja it usually comes before.
     *  @return true if the resguardo was cancelled because nothing was left */
    public boolean quitarBien(String resguardoId, String productoId, String nota) throws SQLException {
        if (!SessionManager.isAdmin())
            throw new SecurityException("Solo el administrador puede quitar bienes de un resguardo");
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Resguardos no disponibles en modo demo");
        if (OfflineDocs.activo())
            throw new IllegalStateException("Quitar un bien de un resguardo requiere conexión con el servidor");
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean vacio = quitarBienEn(conn, resguardoId, productoId, nota);
                conn.commit();
                return vacio;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /** {@link #quitarBien} inside a transaction someone else opened and commits: a bien erased
     *  as registered by mistake leaves its resguardo in the same transaction that erases it
     *  (10-dic-2026), so a connection lost halfway leaves both as they were.
     *  @return true if the resguardo was cancelled because nothing was left */
    public static boolean quitarBienEn(Connection conn, String resguardoId, String productoId, String nota) throws SQLException {
        String resguardante;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT estado, resguardante_nombre FROM resguardos WHERE id = ? FOR UPDATE")) {
            ps.setString(1, resguardoId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("El resguardo ya no existe");
                if (!Resguardo.ESTADO_ACTIVO.equals(rs.getString("estado")))
                    throw new IllegalStateException("El resguardo ya está cancelado");
                resguardante = rs.getString("resguardante_nombre");
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM resguardo_items WHERE resguardo_id = ? AND producto_id = ?")) {
            ps.setString(1, resguardoId);
            ps.setString(2, productoId);
            if (ps.executeUpdate() == 0)
                throw new IllegalStateException("Ese bien ya no está en el resguardo");
        }
        // Same rule as cancelarOnline: only if this resguardo is what named its resguardante.
        try (PreparedStatement ps = conn.prepareStatement("""
                UPDATE products p SET resguardante = NULL, updated_at = NOW()
                WHERE p.id = ? AND p.resguardante = ?
                  AND NOT EXISTS (SELECT 1 FROM resguardo_items i JOIN resguardos r ON r.id = i.resguardo_id
                                  WHERE i.producto_id = p.id AND r.estado = 'ACTIVO')
                """)) {
            ps.setString(1, productoId);
            ps.setString(2, resguardante);
            ps.executeUpdate();
        }
        boolean vacio;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT NOT EXISTS (SELECT 1 FROM resguardo_items WHERE resguardo_id = ?)")) {
            ps.setString(1, resguardoId);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); vacio = rs.getBoolean(1); }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE resguardos SET observaciones = CONCAT_WS(' ', NULLIF(observaciones, ''), ?)"
                + (vacio ? ", estado = 'CANCELADO'" : "") + " WHERE id = ?")) {
            ps.setString(1, nota);
            ps.setString(2, resguardoId);
            ps.executeUpdate();
        }
        return vacio;
    }

    /** Undoes {@link #quitarBien} (Transferir arrastrando › Deshacer): the renglón
     *  goes back in, the bien names that resguardante again, {@code nota} is added
     *  to the observaciones and — when taking it out had left the resguardo empty
     *  and cancelled ({@code reactivar}) — the resguardo is in force again.
     *  Online only, like quitarBien. */
    public void regresarBien(String resguardoId, ResguardoItem item, String nota, boolean reactivar) throws SQLException {
        if (!SessionManager.isAdmin())
            throw new SecurityException("Solo el administrador puede regresar bienes a un resguardo");
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Resguardos no disponibles en modo demo");
        if (OfflineDocs.activo())
            throw new IllegalStateException("Regresar un bien a un resguardo requiere conexión con el servidor");
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String resguardante;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT estado, resguardante_nombre FROM resguardos WHERE id = ? FOR UPDATE")) {
                    ps.setString(1, resguardoId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new SQLException("El resguardo ya no existe");
                        if (!reactivar && !Resguardo.ESTADO_ACTIVO.equals(rs.getString("estado")))
                            throw new IllegalStateException("El resguardo ya está cancelado");
                        resguardante = rs.getString("resguardante_nombre");
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("""
                        SELECT r.numero FROM resguardo_items i JOIN resguardos r ON r.id = i.resguardo_id
                        WHERE i.producto_id = ? AND r.estado = 'ACTIVO' AND r.id <> ? LIMIT 1
                        """)) {
                    ps.setString(1, item.getProductoId());
                    ps.setString(2, resguardoId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) throw new IllegalStateException("El bien ya está en el resguardo vigente " + rs.getString(1));
                    }
                }
                saveItems(resguardoId, List.of(item), conn);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE products SET resguardante = ?, updated_at = NOW() WHERE id = ?")) {
                    ps.setString(1, resguardante);
                    ps.setString(2, item.getProductoId());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE resguardos SET observaciones = CONCAT_WS(' ', NULLIF(observaciones, ''), ?), "
                        + "estado = 'ACTIVO' WHERE id = ?")) {
                    ps.setString(1, nota);
                    ps.setString(2, resguardoId);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /** A bien that changes hands inside its área ({@link #cambiarDeManos}).
     *  @param saleDe       the resguardo it leaves, null when it was in none
     *  @param entraA       the one it goes into (one of {@code nuevos} or in force), null for none
     *  @param renglon      its line there
     *  @param resguardante who holds it from now on (null: nobody) */
    public record CambioDeManos(String productoId, String codigo, String area, String saleDe, String entraA,
                                ResguardoItem renglon, String resguardante) {}

    /** Bienes out of a resguardo and into another in one transaction: a bien is never left between two
     *  people, and an exchange (two resguardos of one bien each) doesn't cancel the one that gets the
     *  other's. What is left empty is cancelled at the end. Online only.
     *  @param nuevos    resguardos to create, with their id, for who had none to go into
     *  @param notas     what each resguardo's observaciones get, by id; «{id}» is the folio of that new one
     *  @param reactivar the ones the change being undone left empty and cancelled: in force again
     *  @return the ids of the ones cancelled for being empty */
    public java.util.Set<String> cambiarDeManos(List<CambioDeManos> cambios, List<Resguardo> nuevos,
                                                java.util.Map<String, String> notas, java.util.Set<String> reactivar) throws SQLException {
        if (!SessionManager.isAdmin())
            throw new SecurityException("Solo el administrador puede cambiar de persona un bien");
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Resguardos no disponibles en modo demo");
        if (OfflineDocs.activo())
            throw new IllegalStateException("Cambiar de persona un bien requiere conexión con el servidor");
        com.sibim.model.Usuario u = SessionManager.getCurrentUser();
        java.util.Set<String> idsNuevos = new java.util.HashSet<>();
        nuevos.forEach(r -> idsNuevos.add(r.getId()));
        java.util.TreeSet<String> previos = new java.util.TreeSet<>();
        for (CambioDeManos c : cambios) {
            if (c.saleDe() != null && !idsNuevos.contains(c.saleDe())) previos.add(c.saleDe());
            if (c.entraA() != null && !idsNuevos.contains(c.entraA())) previos.add(c.entraA());
        }
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // All of them, always in the same order: two PCs changing the same people don't block each other.
                int hay = 0;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id, numero, estado FROM resguardos WHERE id = ANY(?) ORDER BY id FOR UPDATE")) {
                    ps.setArray(1, conn.createArrayOf("text", previos.toArray(new String[0])));
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            hay++;
                            if (!Resguardo.ESTADO_ACTIVO.equals(rs.getString("estado")) && !reactivar.contains(rs.getString("id")))
                                throw new IllegalStateException("El resguardo " + rs.getString("numero") + " ya no está vigente; vuelve a intentarlo");
                        }
                    }
                }
                if (hay != previos.size()) throw new IllegalStateException("Uno de los resguardos ya no existe; vuelve a intentarlo");
                if (!reactivar.isEmpty()) {
                    try (PreparedStatement ps = conn.prepareStatement("UPDATE resguardos SET estado = 'ACTIVO' WHERE id = ANY(?)")) {
                        ps.setArray(1, conn.createArrayOf("text", reactivar.toArray(new String[0])));
                        ps.executeUpdate();
                    }
                }
                for (CambioDeManos c : cambios) {
                    if (c.saleDe() != null) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "DELETE FROM resguardo_items WHERE resguardo_id = ? AND producto_id = ?")) {
                            ps.setString(1, c.saleDe());
                            ps.setString(2, c.productoId());
                            if (ps.executeUpdate() == 0)
                                throw new IllegalStateException(c.codigo() + " ya no está en ese resguardo; vuelve a intentarlo");
                        }
                    }
                    try (PreparedStatement ps = conn.prepareStatement("""
                            SELECT r.numero FROM resguardo_items i JOIN resguardos r ON r.id = i.resguardo_id
                            WHERE i.producto_id = ? AND r.estado = 'ACTIVO' LIMIT 1
                            """)) {
                        ps.setString(1, c.productoId());
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) throw new IllegalStateException(c.codigo() + " está en el resguardo vigente " + rs.getString(1) + "; vuelve a intentarlo");
                        }
                    }
                }
                java.util.Map<String, String> folios = new java.util.HashMap<>();
                for (Resguardo r : nuevos) {
                    if (u != null) {
                        r.setCreadoPorId(u.getId());
                        r.setCreadoPorNombre(u.getNombre());
                    }
                    r.setNumero(folioRepo.next(conn, "RSG"));
                    folios.put(r.getId(), r.getNumero());
                    try (PreparedStatement ps = conn.prepareStatement("""
                            INSERT INTO resguardos
                              (id, numero, resguardante_nombre, resguardante_cargo, resguardante_area,
                               creado_por_id, creado_por_nombre, observaciones, estado, created_at)
                            VALUES (?,?,?,?,?,?,?,?,?,NOW())
                            """)) {
                        ps.setString(1, r.getId());
                        ps.setString(2, r.getNumero());
                        ps.setString(3, r.getResguardanteNombre());
                        ps.setString(4, r.getResguardanteCargo());
                        ps.setString(5, r.getResguardanteArea());
                        ps.setString(6, r.getCreadoPorId());
                        ps.setString(7, r.getCreadoPorNombre());
                        ps.setString(8, r.getObservaciones());
                        ps.setString(9, Resguardo.ESTADO_ACTIVO);
                        ps.executeUpdate();
                    }
                    r.setEstado(Resguardo.ESTADO_ACTIVO);
                    r.setCreadoEn(LocalDateTime.now());
                }
                for (CambioDeManos c : cambios) {
                    if (c.entraA() != null) {
                        c.renglon().setId(null);   // a new line: the one it had stays with its paper
                        saveItems(c.entraA(), List.of(c.renglon()), conn);
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE products SET resguardante = ?, updated_at = NOW() WHERE id = ? AND area = ? AND fecha_baja IS NULL")) {
                        ps.setString(1, c.resguardante());
                        ps.setString(2, c.productoId());
                        ps.setString(3, c.area());
                        if (ps.executeUpdate() == 0)
                            throw new IllegalStateException(c.codigo() + " cambió de área o se dio de baja mientras tanto; vuelve a intentarlo");
                    }
                }
                for (java.util.Map.Entry<String, String> n : notas.entrySet()) {
                    String nota = n.getValue();
                    for (java.util.Map.Entry<String, String> f : folios.entrySet()) nota = nota.replace("{" + f.getKey() + "}", f.getValue());
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE resguardos SET observaciones = CONCAT_WS(' ', NULLIF(observaciones, ''), ?) WHERE id = ?")) {
                        ps.setString(1, nota);
                        ps.setString(2, n.getKey());
                        ps.executeUpdate();
                    }
                }
                java.util.Set<String> vacios = new java.util.HashSet<>();
                try (PreparedStatement ps = conn.prepareStatement("""
                        UPDATE resguardos r SET estado = 'CANCELADO'
                        WHERE r.id = ANY(?) AND r.estado = 'ACTIVO'
                          AND NOT EXISTS (SELECT 1 FROM resguardo_items i WHERE i.resguardo_id = r.id)
                        RETURNING r.id
                        """)) {
                    ps.setArray(1, conn.createArrayOf("text", previos.toArray(new String[0])));
                    try (ResultSet rs = ps.executeQuery()) { while (rs.next()) vacios.add(rs.getString(1)); }
                }
                conn.commit();
                return vacios;
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /** The active resguardo that covers {@code productoId}, if any. */
    /** The folio of the resguardo in force of each of {@code productoIds} that has one,
     *  in one query: asking bien by bien took ~85 ms each against the server, eight
     *  seconds for a resguardo of a hundred bienes. Same scope as {@link #findByProductoId}. */
    public java.util.Map<String, String> foliosActivos(java.util.Collection<String> productoIds) throws SQLException {
        java.util.Map<String, String> folios = new java.util.HashMap<>();
        if (productoIds == null || productoIds.isEmpty() || DatabaseConfig.isDemoMode()) return folios;
        if (OfflineDocs.activo()) {
            for (Resguardo r : locales()) {
                if (!Resguardo.ESTADO_ACTIVO.equals(r.getEstado()) || r.getItems() == null) continue;
                for (ResguardoItem it : r.getItems())
                    if (productoIds.contains(it.getProductoId())) folios.putIfAbsent(it.getProductoId(), r.getNumero());
            }
            return folios;
        }
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "SELECT i.producto_id, r.numero FROM resguardos r"
            + " JOIN resguardo_items i ON i.resguardo_id = r.id"
            + " WHERE i.producto_id = ANY(?) AND r.estado = ?"
            + (scope != null ? " AND " + scope : "")
            + " ORDER BY r.created_at DESC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setArray(1, conn.createArrayOf("text", productoIds.toArray(new String[0])));
            ps.setString(2, Resguardo.ESTADO_ACTIVO);
            bindParams(ps, conn, scopeParams, 3);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) folios.putIfAbsent(rs.getString(1), rs.getString(2));
            }
        }
        return folios;
    }

    public java.util.Optional<Resguardo> findActivoByProductoId(String productoId) throws SQLException {
        return findByProductoId(productoId).stream()
            .filter(r -> Resguardo.ESTADO_ACTIVO.equals(r.getEstado()))
            .findFirst();
    }

    public List<Resguardo> findByProductoId(String productoId) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo()) return locales().stream()
            .filter(r -> r.getItems().stream().anyMatch(i -> productoId.equals(i.getProductoId())))
            .toList();
        List<Resguardo> list = new ArrayList<>();
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "SELECT DISTINCT r.* FROM resguardos r"
            + " JOIN resguardo_items i ON i.resguardo_id = r.id"
            + " WHERE i.producto_id = ?"
            + (scope != null ? " AND " + scope : "")
            + " ORDER BY r.created_at DESC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, productoId);
            bindParams(ps, conn, scopeParams, 2);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public String nextNumero() throws SQLException {
        return folioRepo.next("RSG");
    }

    private List<ResguardoItem> findItems(String resguardoId, Connection conn) throws SQLException {
        List<ResguardoItem> items = new ArrayList<>();
        String sql = "SELECT * FROM resguardo_items WHERE resguardo_id = ? ORDER BY id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, resguardoId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) items.add(mapItem(rs));
            }
        }
        items.sort(EN_ORDEN);
        return items;
    }

    private void saveItems(String resguardoId, List<ResguardoItem> items, Connection conn) throws SQLException {
        String sql = """
            INSERT INTO resguardo_items
              (id, resguardo_id, producto_id, producto_nombre, producto_codigo,
               area, cantidad, descripcion, numero_serie, valor_unitario, temporal_de, temporal_desde)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
            """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (ResguardoItem item : items) {
                if (item.getId() == null) item.setId(UUID.randomUUID().toString());
                item.setResguardoId(resguardoId);
                ps.setString(1, item.getId());
                ps.setString(2, resguardoId);
                ps.setString(3, item.getProductoId());
                ps.setString(4, item.getProductoNombre());
                ps.setString(5, item.getProductoCodigo());
                ps.setString(6, item.getArea());
                ps.setInt(7, item.getCantidad());
                ps.setString(8, item.getDescripcion());
                ps.setString(9, item.getNumeroSerie());
                if (item.getValorUnitario() != null)
                    ps.setBigDecimal(10, item.getValorUnitario());
                else
                    ps.setNull(10, Types.NUMERIC);
                ps.setString(11, item.isTemporal() ? item.getTemporalDe() : null);
                if (item.isTemporal() && item.getTemporalDesde() != null) ps.setDate(12, Date.valueOf(item.getTemporalDesde()));
                else ps.setNull(12, Types.DATE);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private Resguardo mapRow(ResultSet rs) throws SQLException {
        Resguardo r = new Resguardo();
        r.setId(rs.getString("id"));
        r.setNumero(rs.getString("numero"));
        r.setResguardanteNombre(rs.getString("resguardante_nombre"));
        r.setResguardanteCargo(rs.getString("resguardante_cargo"));
        r.setResguardanteArea(rs.getString("resguardante_area"));
        r.setCreadoPorId(rs.getString("creado_por_id"));
        r.setCreadoPorNombre(rs.getString("creado_por_nombre"));
        r.setObservaciones(rs.getString("observaciones"));
        r.setEstado(rs.getString("estado"));
        Timestamp ts = rs.getTimestamp("created_at");
        if (ts != null) r.setCreadoEn(ts.toLocalDateTime());
        return r;
    }

    public int countActivos() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return 0;
        if (OfflineDocs.activo())
            return (int) locales().stream().filter(r -> Resguardo.ESTADO_ACTIVO.equals(r.getEstado())).count();
        List<Object> params = new ArrayList<>();
        String scope = scopeCondicion(params);
        String sql = "SELECT COUNT(*) FROM resguardos WHERE estado = 'ACTIVO'"
            + (scope != null ? " AND " + scope : "");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, conn, params);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private ResguardoItem mapItem(ResultSet rs) throws SQLException {
        ResguardoItem i = new ResguardoItem();
        i.setId(rs.getString("id"));
        i.setResguardoId(rs.getString("resguardo_id"));
        i.setProductoId(rs.getString("producto_id"));
        i.setProductoNombre(rs.getString("producto_nombre"));
        i.setProductoCodigo(rs.getString("producto_codigo"));
        i.setArea(rs.getString("area"));
        i.setCantidad(rs.getInt("cantidad"));
        i.setDescripcion(rs.getString("descripcion"));
        i.setNumeroSerie(rs.getString("numero_serie"));
        BigDecimal val = rs.getBigDecimal("valor_unitario");
        if (val != null) i.setValorUnitario(val);
        i.setTemporalDe(rs.getString("temporal_de"));
        Date desde = rs.getDate("temporal_desde");
        if (desde != null) i.setTemporalDesde(desde.toLocalDate());
        return i;
    }
}
