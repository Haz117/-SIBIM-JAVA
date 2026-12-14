package com.sibim.repository;

import com.sibim.db.DatabaseConfig;
import com.sibim.db.offline.OfflineDocs;
import com.sibim.model.Prestamo;
import com.sibim.session.SessionManager;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class PrestamoRepository {

    private final FolioRepository folioRepo = new FolioRepository();

    /** A préstamo moves a bien FROM one área TO another, unlike Producto's
     *  single-area ownership — restricting visibility to only areaOrigen
     *  would hide it from the destination área's own staff (and vice versa),
     *  breaking the legitimate case of both sides needing to see an active
     *  transfer. Returns null for admin (no restriction), matching
     *  SessionManager.getAccessibleAreas()'s own convention. */
    private static String scopeCondicion(List<Object> params) {
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible == null) return null;
        String[] areas = accessible.toArray(new String[0]);
        params.add(areas);
        params.add(areas);
        return "(area_origen = ANY(?) OR area_destino = ANY(?))";
    }

    private static void bindParams(PreparedStatement ps, Connection conn, List<Object> params) throws SQLException {
        bindParams(ps, conn, params, 1);
    }

    /** Same as {@link #bindParams(PreparedStatement, Connection, List)} but starting at an
     *  arbitrary placeholder index — for statements that bind explicit columns first and
     *  append the área scope condition's params afterward. */
    private static void bindParams(PreparedStatement ps, Connection conn, List<Object> params, int startIndex) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object p = params.get(i);
            int idx = startIndex + i;
            if (p instanceof String[] arr) ps.setArray(idx, conn.createArrayOf("text", arr));
            else ps.setObject(idx, p);
        }
    }

    /** Offline: this PC's copy (see OfflineDocs), scoped like scopeCondicion. */
    private static List<Prestamo> locales() throws SQLException {
        Set<String> acc = SessionManager.getAccessibleAreas();
        return OfflineDocs.todos(OfflineDocs.PRESTAMO, Prestamo.class).stream()
            .filter(p -> acc == null || acc.contains(p.getAreaOrigen()) || acc.contains(p.getAreaDestino()))
            .sorted(java.util.Comparator.comparing(Prestamo::getCreadoEn,
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())))
            .toList();
    }

    /** Offline there's no nightly UPDATE turning ACTIVO into VENCIDO: decide by date. */
    private static boolean vencidoLocal(Prestamo p) {
        return Prestamo.ESTADO_VENCIDO.equals(p.getEstado())
            || (Prestamo.ESTADO_ACTIVO.equals(p.getEstado()) && p.getFechaDevolucionPrevista() != null
                && p.getFechaDevolucionPrevista().isBefore(LocalDate.now()));
    }

    private static boolean abiertoLocal(Prestamo p) {
        return Prestamo.ESTADO_ACTIVO.equals(p.getEstado()) || Prestamo.ESTADO_VENCIDO.equals(p.getEstado());
    }

    public List<Prestamo> findAll() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo()) return locales();
        List<Prestamo> list = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        String scope = scopeCondicion(params);
        String sql = "SELECT * FROM prestamos" + (scope != null ? " WHERE " + scope : "")
            + " ORDER BY created_at DESC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, conn, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        OfflineDocs.guardarTodos(OfflineDocs.PRESTAMO, list, Prestamo::getId);
        return list;
    }

    public List<Prestamo> findActivos() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo()) return locales().stream().filter(PrestamoRepository::abiertoLocal)
            .sorted(java.util.Comparator.comparing(Prestamo::getFechaDevolucionPrevista,
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
            .toList();
        List<Prestamo> list = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        String scope = scopeCondicion(params);
        String sql = "SELECT * FROM prestamos WHERE estado IN ('ACTIVO','VENCIDO')"
            + (scope != null ? " AND " + scope : "") + " ORDER BY fecha_devolucion_prevista ASC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, conn, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Prestamo findById(String id) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return null;
        if (OfflineDocs.activo())
            return locales().stream().filter(p -> p.getId().equals(id)).findFirst().orElse(null);
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "SELECT * FROM prestamos WHERE id = ?" + (scope != null ? " AND " + scope : "");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            bindParams(ps, conn, scopeParams, 2);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /** True when {@code productoId} already has an open préstamo (ACTIVO or VENCIDO) —
     *  used to stop the same bien from being lent out to two áreas at once. */
    public boolean existeActivoPorProducto(String productoId) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return false;
        if (OfflineDocs.activo()) return abiertoParaProducto(productoId);
        String sql = "SELECT 1 FROM prestamos WHERE producto_id = ? AND estado IN ('ACTIVO','VENCIDO') LIMIT 1";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, productoId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Unscoped, like the SQL checks: a bien can't be lent twice, whoever asks. */
    private static boolean abiertoParaProducto(String productoId) throws SQLException {
        return OfflineDocs.todos(OfflineDocs.PRESTAMO, Prestamo.class).stream()
            .anyMatch(p -> productoId.equals(p.getProductoId()) && abiertoLocal(p));
    }

    public Prestamo save(Prestamo prestamo) throws SQLException {
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Préstamos no disponibles en modo demo");
        if (prestamo.getId() == null) prestamo.setId(UUID.randomUUID().toString());
        com.sibim.model.Usuario u = SessionManager.getCurrentUser();
        if (u != null) {
            prestamo.setCreadoPorId(u.getId());
            prestamo.setCreadoPorNombre(u.getNombre());
        }
        if (OfflineDocs.activo()) {
            prestamo.setNumero(OfflineDocs.folioProvisional("PRS", prestamo.getId()));
            prestamo.setEstado(Prestamo.ESTADO_ACTIVO);
            if (prestamo.getFechaPrestamo() == null) prestamo.setFechaPrestamo(LocalDate.now());
            prestamo.setCreadoEn(LocalDateTime.now());
            OfflineDocs.registrar(OfflineDocs.PRESTAMO, "CREAR", prestamo.getId(), prestamo);
            return prestamo;
        }
        return saveOnline(prestamo);
    }

    /** Server write regardless of the offline flag (SyncService replays offline
     *  préstamos here); a provisional folio is replaced by the next real one. */
    public Prestamo saveOnline(Prestamo prestamo) throws SQLException {
        if (prestamo.getId() == null) prestamo.setId(UUID.randomUUID().toString());


        String sql = """
            INSERT INTO prestamos
              (id, numero, producto_id, producto_nombre, producto_codigo,
               area_origen, area_destino, responsable_nombre, responsable_cargo,
               motivo, fecha_prestamo, fecha_devolucion_prevista, estado,
               creado_por_id, creado_por_nombre, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,'ACTIVO',?,?,NOW())
            """;
        prestamo.setNumero(folioRepo.guardarConFolio("PRS", prestamo.getNumero(), (conn, numero) -> {
          try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, prestamo.getId());
            ps.setString(2, numero);
            ps.setString(3, prestamo.getProductoId());
            ps.setString(4, prestamo.getProductoNombre());
            ps.setString(5, prestamo.getProductoCodigo());
            ps.setString(6, prestamo.getAreaOrigen());
            ps.setString(7, prestamo.getAreaDestino());
            ps.setString(8, prestamo.getResponsableNombre());
            ps.setString(9, prestamo.getResponsableCargo());
            ps.setString(10, prestamo.getMotivo());
            ps.setDate(11, Date.valueOf(prestamo.getFechaPrestamo() != null
                ? prestamo.getFechaPrestamo() : LocalDate.now()));
            ps.setDate(12, Date.valueOf(prestamo.getFechaDevolucionPrevista()));
            ps.setString(13, prestamo.getCreadoPorId());
            ps.setString(14, prestamo.getCreadoPorNombre());
            ps.executeUpdate();
          }
        }));
        prestamo.setCreadoEn(LocalDateTime.now());
        return prestamo;
    }

    public void devolver(String id, LocalDate fechaDevolucionReal) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return;
        if (OfflineDocs.activo()) {
            Prestamo p = locales().stream().filter(x -> x.getId().equals(id) && abiertoLocal(x)).findFirst()
                .orElseThrow(() -> new SQLException("El préstamo no existe, ya fue devuelto, o no tienes acceso a su área (id=" + id + ")"));
            p.setEstado(Prestamo.ESTADO_DEVUELTO);
            p.setFechaDevolucionReal(fechaDevolucionReal);
            OfflineDocs.registrar(OfflineDocs.PRESTAMO, "DEVOLVER", id, p);
            return;
        }
        devolverOnline(id, fechaDevolucionReal);
    }

    public void devolverOnline(String id, LocalDate fechaDevolucionReal) throws SQLException {
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "UPDATE prestamos SET estado = 'DEVUELTO', fecha_devolucion_real = ? "
            + "WHERE id = ? AND estado IN ('ACTIVO','VENCIDO')"
            + (scope != null ? " AND " + scope : "");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(fechaDevolucionReal));
            ps.setString(2, id);
            bindParams(ps, conn, scopeParams, 3);
            if (ps.executeUpdate() == 0)
                throw new SQLException("El préstamo no existe, ya fue devuelto, o no tienes acceso a su área (id=" + id + ")");
        }
    }

    /** Ampliar plazo, Deshacer and quitar run only against the server: offline they say so. */
    public static final String SIN_CONEXION = "Sin conexión: esto se puede hacer cuando vuelva la conexión.";

    private static void exigirEnLinea() {
        if (DatabaseConfig.isDemoMode()) throw new IllegalStateException("Préstamos no disponibles en modo demo");
        if (OfflineDocs.activo()) throw new IllegalStateException(SIN_CONEXION);
    }

    /** Deshacer of a devolución: open again, VENCIDO when its date already went by. */
    public void reabrir(String id) throws SQLException {
        exigirEnLinea();
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "UPDATE prestamos SET fecha_devolucion_real = NULL, estado = CASE WHEN "
            + "fecha_devolucion_prevista < CURRENT_DATE THEN 'VENCIDO' ELSE 'ACTIVO' END "
            + "WHERE id = ? AND estado = 'DEVUELTO'" + (scope != null ? " AND " + scope : "");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            bindParams(ps, conn, scopeParams, 2);
            if (ps.executeUpdate() == 0)
                throw new SQLException("El préstamo ya no está devuelto, o no tienes acceso a su área (id=" + id + ")");
        }
    }

    /** Ampliar plazo (or its Deshacer): the new date decides whether it is ACTIVO or VENCIDO. */
    public void cambiarFechaPrevista(String id, LocalDate fecha) throws SQLException {
        exigirEnLinea();
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "UPDATE prestamos SET fecha_devolucion_prevista = ?, estado = CASE WHEN "
            + "?::date < CURRENT_DATE THEN 'VENCIDO' ELSE 'ACTIVO' END "
            + "WHERE id = ? AND estado IN ('ACTIVO','VENCIDO')" + (scope != null ? " AND " + scope : "");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(fecha));
            ps.setDate(2, Date.valueOf(fecha));
            ps.setString(3, id);
            bindParams(ps, conn, scopeParams, 4);
            if (ps.executeUpdate() == 0)
                throw new SQLException("El préstamo ya fue devuelto, o no tienes acceso a su área (id=" + id + ")");
        }
    }

    /** Deshacer right after registering: the préstamo goes away while it is still open. */
    public void eliminar(String id) throws SQLException {
        exigirEnLinea();
        List<Object> scopeParams = new ArrayList<>();
        String scope = scopeCondicion(scopeParams);
        String sql = "DELETE FROM prestamos WHERE id = ? AND estado IN ('ACTIVO','VENCIDO')"
            + (scope != null ? " AND " + scope : "");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            bindParams(ps, conn, scopeParams, 2);
            if (ps.executeUpdate() == 0)
                throw new SQLException("El préstamo ya fue devuelto, o no tienes acceso a su área (id=" + id + ")");
        }
    }

    public int updateVencidos() throws SQLException {
        if (DatabaseConfig.getLocalDataStore() != null) return 0;   // offline: decided by date on read
        // An administrator at a PC with the áreas' connection (13-dic-2026): that user can't write here, and
        // the whole screen failed to load over it. The ones past their date are told by it when shown.
        if (DatabaseConfig.esConexionDeAreas()) return 0;
        String sql = """
            UPDATE prestamos SET estado = 'VENCIDO'
            WHERE estado = 'ACTIVO' AND fecha_devolucion_prevista < CURRENT_DATE
            """;
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            return ps.executeUpdate();
        }
    }

    public List<Prestamo> findVencidos() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo()) return locales().stream().filter(PrestamoRepository::vencidoLocal).toList();
        List<Prestamo> list = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        String scope = scopeCondicion(params);
        String sql = "SELECT * FROM prestamos WHERE estado = 'VENCIDO'"
            + (scope != null ? " AND " + scope : "") + " ORDER BY fecha_devolucion_prevista ASC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, conn, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public List<Prestamo> findProximosAVencer(int days) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo()) {
            LocalDate hoy = LocalDate.now();
            return locales().stream()
                .filter(p -> Prestamo.ESTADO_ACTIVO.equals(p.getEstado()) && p.getFechaDevolucionPrevista() != null
                    && !p.getFechaDevolucionPrevista().isBefore(hoy)
                    && !p.getFechaDevolucionPrevista().isAfter(hoy.plusDays(days)))
                .toList();
        }
        List<Prestamo> list = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        params.add(days);
        String scope = scopeCondicion(params);
        String sql = "SELECT * FROM prestamos"
            + " WHERE estado = 'ACTIVO' AND fecha_devolucion_prevista BETWEEN CURRENT_DATE AND CURRENT_DATE + ?"
            + (scope != null ? " AND " + scope : "")
            + " ORDER BY fecha_devolucion_prevista ASC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, conn, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public int countVencidos() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return 0;
        if (OfflineDocs.activo()) return (int) locales().stream().filter(PrestamoRepository::vencidoLocal).count();
        List<Object> params = new ArrayList<>();
        String scope = scopeCondicion(params);
        String sql = "SELECT COUNT(*) FROM prestamos WHERE estado = 'VENCIDO'"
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

    public List<Prestamo> findByProductoId(String productoId) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo()) return locales().stream().filter(p -> productoId.equals(p.getProductoId())).toList();
        List<Object> params = new ArrayList<>();
        params.add(productoId);
        String scope = scopeCondicion(params);
        String sql = "SELECT * FROM prestamos WHERE producto_id = ?"
            + (scope != null ? " AND " + scope : "")
            + " ORDER BY created_at DESC";
        List<Prestamo> list = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindParams(ps, conn, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public boolean existsActivoForProducto(String productoId) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return false;
        if (OfflineDocs.activo()) return abiertoParaProducto(productoId);
        String sql = "SELECT 1 FROM prestamos WHERE producto_id = ? AND estado IN ('ACTIVO','VENCIDO') LIMIT 1";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, productoId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public String nextNumero() throws SQLException {
        return folioRepo.next("PRS");
    }

    public int countActivos() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return 0;
        if (OfflineDocs.activo())
            return (int) locales().stream().filter(p -> Prestamo.ESTADO_ACTIVO.equals(p.getEstado())).count();
        List<Object> params = new ArrayList<>();
        String scope = scopeCondicion(params);
        String sql = "SELECT COUNT(*) FROM prestamos WHERE estado = 'ACTIVO'"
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

    private Prestamo mapRow(ResultSet rs) throws SQLException {
        Prestamo p = new Prestamo();
        p.setId(rs.getString("id"));
        p.setNumero(rs.getString("numero"));
        p.setProductoId(rs.getString("producto_id"));
        p.setProductoNombre(rs.getString("producto_nombre"));
        p.setProductoCodigo(rs.getString("producto_codigo"));
        p.setAreaOrigen(rs.getString("area_origen"));
        p.setAreaDestino(rs.getString("area_destino"));
        p.setResponsableNombre(rs.getString("responsable_nombre"));
        p.setResponsableCargo(rs.getString("responsable_cargo"));
        p.setMotivo(rs.getString("motivo"));
        Date fp = rs.getDate("fecha_prestamo");
        if (fp != null) p.setFechaPrestamo(fp.toLocalDate());
        Date fdp = rs.getDate("fecha_devolucion_prevista");
        if (fdp != null) p.setFechaDevolucionPrevista(fdp.toLocalDate());
        Date fdr = rs.getDate("fecha_devolucion_real");
        if (fdr != null) p.setFechaDevolucionReal(fdr.toLocalDate());
        p.setEstado(rs.getString("estado"));
        p.setCreadoPorId(rs.getString("creado_por_id"));
        p.setCreadoPorNombre(rs.getString("creado_por_nombre"));
        Timestamp ts = rs.getTimestamp("created_at");
        if (ts != null) p.setCreadoEn(ts.toLocalDateTime());
        return p;
    }
}
