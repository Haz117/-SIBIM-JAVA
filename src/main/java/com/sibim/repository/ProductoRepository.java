package com.sibim.repository;

import com.sibim.config.AreaCodigos;
import com.sibim.db.DatabaseConfig;
import com.sibim.db.LocalDataStore;
import com.sibim.db.DemoDataStore;
import com.sibim.db.offline.OfflineStore;
import com.sibim.model.Producto;
import com.sibim.model.enums.EstadoProducto;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.session.SessionManager;
import com.sibim.util.Busqueda;
import com.sibim.util.ProductoUtils;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ProductoRepository {

    private static final String BASE_SELECT = """
        SELECT p.*, c.nombre AS categoria_nombre, c.color AS categoria_color
        FROM products p
        LEFT JOIN categories c ON c.id = p.categoria_id
        """;

    /** Active inventory only (excludes bienes dados de baja) — this is what
     *  every screen/report should use by default. */
    public List<Producto> findAll() throws SQLException {
        return findAll(false);
    }

    /** @param incluirBaja true to also include bienes formally decommissioned
     *  (soft-deleted) — used only by the "dados de baja" history view. */
    public List<Producto> findAll(boolean incluirBaja) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            List<Producto> all = local.findAllProductos(SessionManager.getAccessibleAreas());
            return incluirBaja ? all : all.stream().filter(p -> !p.isDadoDeBaja()).toList();
        }
        // 11-dic-2026: when the server doesn't answer, this PC's copy instead of an error
        // («No se pudieron cargar las bajas», 5-nov) — see LecturaConCopia.
        return com.sibim.db.LecturaConCopia.leer("los bienes", () -> findAllEnServidor(incluirBaja), () -> {
            List<Producto> all = OfflineStore.findAllProductos(SessionManager.getAccessibleAreas());
            return incluirBaja ? all : all.stream().filter(p -> !p.isDadoDeBaja()).toList();
        });
    }

    private List<Producto> findAllEnServidor(boolean incluirBaja) throws SQLException {
        StringBuilder sb = new StringBuilder(BASE_SELECT);
        List<Object> params = new ArrayList<>();
        List<String> conditions = new ArrayList<>();
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            conditions.add("p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        if (!incluirBaja) conditions.add("p.fecha_baja IS NULL");
        if (!conditions.isEmpty()) sb.append(" WHERE ").append(String.join(" AND ", conditions));
        sb.append(" ORDER BY p.nombre");
        List<Producto> result = queryDynamic(sb.toString(), params);
        // Keeps OfflineStore's local mirror fresh with real data while
        // connected, so a later mid-session disconnect (see SyncService)
        // falls back to what was actually on screen instead of an empty
        // inventory. Best-effort — never allowed to affect this read, and done
        // in the background: the first write of a session also opens the
        // SQLite store (~5 s measured), which used to hold up the screen.
        com.sibim.util.AppExecutor.submit(() -> OfflineStore.cacheProductos(result));
        return result;
    }

    // ── Server-side filtering & pagination ───────────────────────────────────

    /** Aggregate stats for the Bienes screen stat cards — one round-trip. */
    public record InventarioStats(long total, BigDecimal valorTotal, long alertas, long sinEtiquetar) {}

    /** SQL expression that mirrors ProductoUtils.computeEstado logic. */
    private static final String ESTADO_SQL =
        "CASE WHEN p.fecha_vencimiento IS NOT NULL AND p.fecha_vencimiento < CURRENT_DATE THEN 'vencido' " +
        "ELSE 'activo' END";

    /** The old inventory number ({@link ProductoUtils#inventarioAnterior}), lowercase and
     *  without spaces — the number on the labels still stuck on the bienes. */
    private static final String ANTERIOR_SQL = "REGEXP_REPLACE(LOWER(COALESCE(SUBSTRING(p.descripcion FROM '"
        + ProductoUtils.INVENTARIO_ANTERIOR_REGEX + "'), '')), '\\s', '', 'g')";

    private static final String PLACAS_SQL = "SUBSTRING(p.descripcion FROM '" + ProductoUtils.PLACAS_REGEX + "')";
    /** Where the search looks ({@link Busqueda#enBien} says the same of the other lists). */
    private static final String BUSCA_EN = Like.unidos("p.nombre", "p.codigo", "p.proveedor", "p.ubicacion", "p.resguardante",
        "p.marca", "p.modelo", "p.numero_serie", "p.numero_factura", "p.folio_fiscal", "p.clave_siacor", "p.no_motor",
        "p.no_tarjeta_circulacion", "p.no_poliza_seguro");
    private static final String BUSCA_PALABRAS = Like.unidos(BUSCA_EN, "p.area", "p.color", PLACAS_SQL);
    private static final String SIN_SIGNOS = "REGEXP_REPLACE(" + Like.plano("CONCAT_WS('|', p.codigo, p.numero_serie, "
        + "p.numero_factura, p.folio_fiscal, " + PLACAS_SQL + ")") + ", '[^a-z0-9|]', '', 'g')";

    /** The clave SIACOR as {@link ProductoFiltro#claveSiacor} compares it, of the row {@code x}. */
    private static final String SIACOR_SQL = "UPPER(REGEXP_REPLACE(COALESCE(x.clave_siacor, ''), '\\s', '', 'g'))";

    /** Each clave SIACOR of the row {@code x}, as {@link com.sibim.util.ClavesSiacor#lista} reads them: SIACOR's
     *  own (ten digits and a letter), however separated or run together; any other, split where it is
     *  separated. One bien may have several: the pieces SIACOR counts one by one (16-dic-2026). */
    private static final String CLAVES_SQL;
    static {
        String junto = "UPPER(REGEXP_REPLACE(COALESCE(x.clave_siacor, ''), '[\\s,;/]', '', 'g'))";
        CLAVES_SQL = "(CASE WHEN " + junto + " ~ '^([0-9]{10}[A-Z])+$'"
            + " THEN regexp_split_to_array(TRIM(regexp_replace(" + junto + ", '([0-9]{10}[A-Z])', '\\1 ', 'g')), ' ')"
            + " ELSE regexp_split_to_array(UPPER(TRIM(COALESCE(x.clave_siacor, ''))), '[\\s,;/]+') END)";
    }

    /** Builds a WHERE clause (with leading space) and populates {@code params}
     *  for all server-side filter queries. */
    private static String buildFiltroWhere(ProductoFiltro f, List<Object> params) {
        List<String> conds = new ArrayList<>();
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            conds.add("p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        if (!f.incluirBaja()) conds.add("p.fecha_baja IS NULL");
        if (f.soloSinEtiquetar()) conds.add("p.etiquetado = FALSE");
        if (f.busqueda() != null && !f.busqueda().isBlank()) {
            // Without accents and with the words in any order (14-dic-2026); the factura's number, its
            // folio fiscal, the serie, the código and the placas also without their spaces or dashes:
            // «A667» finds «A 667». The same as Busqueda.enBien, which answers for the other lists.
            Busqueda b = Busqueda.de(f.busqueda());
            String algo = Like.busca(b, BUSCA_EN, BUSCA_PALABRAS, params);
            if (!b.signos().isEmpty()) {
                algo += " OR " + SIN_SIGNOS + " LIKE ?";
                params.add(Like.contiene(b.signos()));
            }
            if (b.codigo() != null) {
                algo += " OR UPPER(p.codigo) = ?";
                params.add(b.codigo());
            }
            algo += " OR " + ANTERIOR_SQL + " LIKE ?";
            params.add(Like.contiene(b.sinEspacios()));
            conds.add("(" + algo + ")");
        }
        if (f.categoriaId() != null) { conds.add("p.categoria_id = ?"); params.add(f.categoriaId()); }
        if (f.area() != null) { conds.add("p.area = ?"); params.add(f.area()); }
        if (f.resguardante() != null) { conds.add("p.resguardante = ?"); params.add(f.resguardante()); }
        if (f.estado() != null) {
            conds.add("(" + ESTADO_SQL + ") = ?");
            params.add(f.estado().getCodigo());
        }
        if (f.desdeReg() != null) { conds.add("p.created_at >= ?"); params.add(Timestamp.valueOf(f.desdeReg().atStartOfDay())); }
        if (f.hastaReg() != null) { conds.add("p.created_at < ?"); params.add(Timestamp.valueOf(f.hastaReg().plusDays(1).atStartOfDay())); }
        if (f.siacor() == ProductoFiltro.Siacor.REPETIDA)
            // A clave that two bienes in use have, alone or among the claves of a bien of several pieces.
            conds.add("p.id IN (SELECT x.id FROM products x CROSS JOIN LATERAL unnest(" + CLAVES_SQL + ") AS c(clave)"
                + " WHERE x.fecha_baja IS NULL AND c.clave <> '' AND c.clave IN (SELECT c2.clave FROM products y"
                + " CROSS JOIN LATERAL unnest(" + CLAVES_SQL.replace("x.", "y.") + ") AS c2(clave)"
                + " WHERE y.fecha_baja IS NULL AND c2.clave <> '' GROUP BY c2.clave HAVING COUNT(DISTINCT y.id) > 1))");
        else if (f.siacor() != null)
            conds.add("COALESCE(TRIM(p.clave_siacor), '') " + (f.siacor() == ProductoFiltro.Siacor.CON_CLAVE ? "<>" : "=") + " ''");
        if (f.pendiente() != null) conds.add(condicion(f.pendiente()));
        return conds.isEmpty() ? "" : " WHERE " + String.join(" AND ", conds);
    }

    // ── The tabs of Bienes: what a bien is missing (3-dic-2026) ──────────────

    /** The SQL of each tab of Bienes; {@link #falta} is the same thing in memory. */
    static String condicion(ProductoFiltro.Pendiente que) {
        return switch (que) {
            case SIN_RESGUARDO -> "NOT EXISTS (SELECT 1 FROM resguardo_items ri JOIN resguardos r ON r.id = ri.resguardo_id"
                + " WHERE ri.producto_id = p.id AND r.estado = '" + com.sibim.model.Resguardo.ESTADO_ACTIVO + "')";
            case SIN_FOTO -> "COALESCE(TRIM(p.foto_url), '') = ''";
            case SIN_COSTO -> "COALESCE(p.precio_compra, 0) <= 1";
            case MAL_ESTADO -> "UPPER(TRIM(COALESCE(p.estado_fisico, ''))) IN ('MALO', 'DEFICIENTE')";
        };
    }

    /** Whether {@code p} is missing what the tab {@code que} looks for.
     *  @param enResguardo the bienes in a resguardo in force; null when that can't be known
     *                     (the demo has no resguardos): then nobody is «sin resguardo» */
    public static boolean falta(Producto p, ProductoFiltro.Pendiente que, Set<String> enResguardo) {
        return switch (que) {
            case SIN_RESGUARDO -> enResguardo != null && !enResguardo.contains(p.getId());
            case SIN_FOTO -> p.getFotoUrl() == null || p.getFotoUrl().isBlank();
            case SIN_COSTO -> p.getPrecioCompra() == null || p.getPrecioCompra().compareTo(BigDecimal.ONE) <= 0;
            case MAL_ESTADO -> malEstado(p.getEstadoFisico());
        };
    }

    public static boolean malEstado(String estadoFisico) {
        return estadoFisico != null && (estadoFisico.strip().equalsIgnoreCase("MALO") || estadoFisico.strip().equalsIgnoreCase("DEFICIENTE"));
    }

    /** How many of the bienes of a filter (its tab left aside) each tab has.
     *  {@code sinResguardo} is null when it can't be known (the demo has no resguardos). */
    public record Pendientes(int total, Integer sinResguardo, int sinFoto, int sinCosto, int malEstado) {
        /** The number of a tab; null for «Todos». */
        public Integer de(ProductoFiltro.Pendiente que) {
            if (que == null) return total;
            return switch (que) {
                case SIN_RESGUARDO -> sinResguardo;
                case SIN_FOTO -> sinFoto;
                case SIN_COSTO -> sinCosto;
                case MAL_ESTADO -> malEstado;
            };
        }
    }

    public Pendientes contarPendientes(ProductoFiltro f) throws SQLException {
        ProductoFiltro todos = f.conPendiente(null);
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            List<Producto> lista = applyClientFilters(findAll(f.incluirBaja()), todos);
            Set<String> en = enResguardoVigente(lista.stream().map(Producto::getId).toList());
            int[] n = new int[4];
            ProductoFiltro.Pendiente[] tabs = ProductoFiltro.Pendiente.values();
            for (Producto p : lista)
                for (int i = 0; i < tabs.length; i++) if (falta(p, tabs[i], en)) n[i]++;
            return new Pendientes(lista.size(), en == null ? null : n[0], n[1], n[2], n[3]);
        }
        List<Object> params = new ArrayList<>();
        String where = buildFiltroWhere(todos, params);
        StringBuilder sql = new StringBuilder("SELECT COUNT(*)");
        for (ProductoFiltro.Pendiente que : ProductoFiltro.Pendiente.values())
            sql.append(", COUNT(*) FILTER (WHERE ").append(condicion(que)).append(")");
        sql.append(" FROM products p").append(where);
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sql.toString(), params);
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) return new Pendientes(0, 0, 0, 0, 0);
            return new Pendientes(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getInt(5));
        }
    }

    /** Which of {@code ids} are in a resguardo in force, whoever's área it is (the same as
     *  {@link #condicion} SIN_RESGUARDO); null when that can't be known (the demo). */
    public Set<String> enResguardoVigente(Collection<String> ids) throws SQLException {
        if (DatabaseConfig.isDemoMode()) return null;
        if (ids == null || ids.isEmpty()) return new HashSet<>();
        if (DatabaseConfig.getLocalDataStore() != null)
            return new HashSet<>(new ResguardoRepository().foliosActivos(ids).keySet());
        Set<String> en = new HashSet<>();
        String sql = "SELECT DISTINCT ri.producto_id FROM resguardo_items ri JOIN resguardos r ON r.id = ri.resguardo_id"
            + " WHERE r.estado = ? AND ri.producto_id = ANY(?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, com.sibim.model.Resguardo.ESTADO_ACTIVO);
            ps.setArray(2, conn.createArrayOf("text", ids.toArray(new String[0])));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) en.add(rs.getString(1));
            }
        }
        return en;
    }

    /** {@link #applyClientFilters} and then the tab, which needs the resguardos. */
    private List<Producto> filtrarLocal(List<Producto> all, ProductoFiltro f) throws SQLException {
        List<Producto> lista = applyClientFilters(all, f);
        if (f.pendiente() == null) return lista;
        Set<String> en = f.pendiente() == ProductoFiltro.Pendiente.SIN_RESGUARDO
            ? enResguardoVigente(lista.stream().map(Producto::getId).toList()) : null;
        return lista.stream().filter(p -> falta(p, f.pendiente(), en)).toList();
    }

    /** A search comes out by name; without it, what was touched last goes first: by name, the screen of
     *  Bienes always opened on seven identical cameras whose name starts with «[» (1-dic-2026). */
    private static boolean porNombre(ProductoFiltro f) { return f.busqueda() != null && !f.busqueda().isBlank(); }

    static java.util.Comparator<Producto> ordenDeLista(ProductoFiltro f) {
        java.util.Comparator<Producto> nombre = java.util.Comparator.comparing(Producto::getNombre, java.util.Comparator.nullsLast(String::compareTo));
        // The two bienes of each repeated clave SIACOR one after the other, to compare them (15-dic-2026).
        if (f.siacor() == ProductoFiltro.Siacor.REPETIDA)
            return java.util.Comparator.comparing((Producto p) -> ProductoFiltro.claveSiacor(p.getClaveSiacor()),
                java.util.Comparator.nullsLast(String::compareTo)).thenComparing(Producto::getCodigo, java.util.Comparator.nullsLast(String::compareTo));
        if (porNombre(f)) return nombre;
        return java.util.Comparator.comparing(Producto::getActualizadoEn, java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))
            .thenComparing(Producto::getArea, java.util.Comparator.nullsLast(String::compareTo))
            .thenComparing(p -> p.getCodigo() == null ? 0 : p.getCodigo().length())
            .thenComparing(Producto::getCodigo, java.util.Comparator.nullsLast(String::compareTo));
    }

    /** Returns one page of products matching the given filters (LIMIT/OFFSET). */
    public List<Producto> findPaginated(ProductoFiltro f, int limit, int offset) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            List<Producto> all = findAll(f.incluirBaja());
            return filtrarLocal(all, f).stream().sorted(ordenDeLista(f)).skip(offset).limit(limit).toList();
        }
        List<Object> params = new ArrayList<>();
        String where = buildFiltroWhere(f, params);
        String orden = f.siacor() == ProductoFiltro.Siacor.REPETIDA ? " ORDER BY " + SIACOR_SQL.replace("x.", "p.") + ", p.codigo"
            : porNombre(f) ? " ORDER BY p.nombre"
            : " ORDER BY p.updated_at DESC NULLS LAST, p.area, LENGTH(p.codigo), p.codigo";
        String sql = BASE_SELECT + where + orden + " LIMIT ? OFFSET ?";
        params.add(limit); params.add(offset);
        return queryDynamic(sql, params);
    }

    /** Returns the COUNT(*) of products matching the given filters — for pagination. */
    public int countFiltrado(ProductoFiltro f) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            List<Producto> all = findAll(f.incluirBaja());
            return filtrarLocal(all, f).size();
        }
        List<Object> params = new ArrayList<>();
        String where = buildFiltroWhere(f, params);
        String sql = "SELECT COUNT(*) FROM products p" + where;
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sql, params);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /** Returns ALL products matching the given filters — for export and conteo físico
     *  (no LIMIT/OFFSET, always excludes bienes dados de baja). */
    public List<Producto> findAllFiltrado(ProductoFiltro f) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            return filtrarLocal(local.findAllProductos(SessionManager.getAccessibleAreas()), f);
        }
        List<Object> params = new ArrayList<>();
        String where = buildFiltroWhere(f, params);
        return queryDynamic(BASE_SELECT + where + " ORDER BY p.nombre", params);
    }

    /** The área's review of these bienes (see Producto#isRevisadoPorArea): {@code en}
     *  null takes it back, and then {@code nota} is what Patrimonio tells the área
     *  (Producto#getMensajePatrimonio). updated_at stays: it isn't the bien's data, and an
     *  "Actualizar datos" opened right after must not say someone else changed it. */
    public void marcarRevision(List<String> ids, LocalDateTime en, String por, String nota) throws SQLException {
        if (ids == null || ids.isEmpty()) return;
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            for (String id : ids) {
                var opt = local.findProductoById(id);
                if (opt.isEmpty()) continue;
                Producto p = opt.get();
                p.setRevisadoAreaEn(en);
                p.setRevisadoAreaPor(en == null ? null : por);
                p.setRevisionAreaNota(nota);
                local.saveProducto(p);
            }
            return;
        }
        String sql = "UPDATE products SET revisado_area_en = ?, revisado_area_por = ?, revision_area_nota = ? "
                   + "WHERE id = ANY(?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setObject(1, en);
            ps.setString(2, en == null ? null : por);
            ps.setString(3, nota);
            ps.setArray(4, conn.createArrayOf("text", ids.toArray(new String[0])));
            ps.executeUpdate();
        }
    }

    /** Marks the given product IDs as etiquetado = {@code valor} in one round-trip. */
    public void marcarEtiquetado(List<String> ids, boolean valor) throws SQLException {
        if (ids == null || ids.isEmpty()) return;
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            for (String id : ids) {
                var opt = local.findProductoById(id);
                if (opt.isPresent()) {
                    Producto p = opt.get();
                    p.setEtiquetado(valor);
                    local.saveProducto(p);
                }
            }
            return;
        }
        String sql = "UPDATE products SET etiquetado = ?, updated_at = NOW() WHERE id = ANY(?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, valor);
            ps.setArray(2, conn.createArrayOf("text", ids.toArray(new String[0])));
            ps.executeUpdate();
        }
    }

    /** Returns distinct non-blank resguardante values (for the dropdown). */
    public List<String> findDistinctResguardantes() throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            return local.findAllProductos(SessionManager.getAccessibleAreas()).stream()
                .map(Producto::getResguardante).filter(r -> r != null && !r.isBlank())
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        StringBuilder sb = new StringBuilder(
            "SELECT DISTINCT resguardante FROM products WHERE fecha_baja IS NULL AND resguardante IS NOT NULL AND resguardante <> ''");
        Set<String> accessible = SessionManager.getAccessibleAreas();
        List<Object> params = new ArrayList<>();
        if (accessible != null) { sb.append(" AND area = ANY(?)"); params.add(accessible.toArray(new String[0])); }
        sb.append(" ORDER BY 1");
        List<String> result = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sb.toString(), params);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) result.add(rs.getString(1));
        }
        return result;
    }

    public List<String> findDistinctMarcas()      { return findDistinctField("marca", Producto::getMarca); }
    public List<String> findDistinctModelos()     { return findDistinctField("modelo", Producto::getModelo); }
    public List<String> findDistinctProveedores() { return findDistinctField("proveedor", Producto::getProveedor); }
    public List<String> findDistinctUbicaciones() { return findDistinctField("ubicacion", Producto::getUbicacion); }
    public List<String> findDistinctColores()     { return findDistinctField("color", Producto::getColor); }
    public List<String> findDistinctTiposBien()   { return findDistinctField("tipo_bien", Producto::getTipoBien); }

    /** Suggestions for an autocomplete field: the values used in the caller's
     *  áreas, most used first. (The first 120 in alphabetical order, from every
     *  área, left most ubicaciones of a 3 000-bien inventory out.) */
    static final int MAX_SUGERENCIAS = 2000;

    private List<String> findDistinctField(String column, java.util.function.Function<Producto, String> campo) {
        Set<String> accessible = SessionManager.getAccessibleAreas();
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        try {
            if (local != null) return masUsados(local.findAllProductos(accessible), campo);
            List<Object> params = new ArrayList<>();
            String sql = "SELECT " + column + " FROM products WHERE fecha_baja IS NULL AND "
                + column + " IS NOT NULL AND " + column + " <> ''";
            if (accessible != null) { sql += " AND area = ANY(?)"; params.add(accessible.toArray(new String[0])); }
            sql += " GROUP BY " + column + " ORDER BY COUNT(*) DESC, " + column + " LIMIT " + MAX_SUGERENCIAS;
            List<String> result = new ArrayList<>();
            try (Connection conn = DatabaseConfig.getConnection();
                 PreparedStatement ps = buildStatement(conn, sql, params);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) result.add(rs.getString(1));
            }
            return result;
        } catch (Exception e) {
            // Best-effort — autocomplete isn't critical. With the internet gone, this PC's
            // copy of the inventory has them (11-dic-2026: the áreas' form came up without
            // its ubicaciones while the base didn't answer).
            if (local == null && DatabaseConfig.esFallaDeRed(e)) {
                try { return masUsados(OfflineStore.findAllProductos(accessible), campo); }
                catch (Exception sinCopia) { /* no copy either: no suggestions this time */ }
            }
            return List.of();
        }
    }

    private static List<String> masUsados(List<Producto> bienes, java.util.function.Function<Producto, String> campo) {
        return bienes.stream()
            .filter(p -> !p.isDadoDeBaja())
            .map(campo).filter(v -> v != null && !v.isBlank())
            .collect(Collectors.groupingBy(v -> v, Collectors.counting()))
            .entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()))
            .limit(MAX_SUGERENCIAS).map(Map.Entry::getKey).toList();
    }

    /** Aggregate stats for the Bienes stat cards — one round-trip, full inventory. */
    public InventarioStats findStats() throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            List<Producto> all = findAll(false);
            long total = all.size();
            BigDecimal valor = all.stream()
                .map(Producto::getValorTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            long alertas = all.stream()
                .filter(p -> p.getEstado() != EstadoProducto.ACTIVO).count();
            long sinEtiq = all.stream().filter(p -> !p.isEtiquetado()).count();
            return new InventarioStats(total, valor, alertas, sinEtiq);
        }
        String sql = """
            SELECT COUNT(*) AS total,
                   COALESCE(SUM(precio_compra * stock_actual), 0) AS valor_total,
                   COUNT(*) FILTER (WHERE %s IN ('agotado','bajo_stock','vencido')) AS alertas,
                   COUNT(*) FILTER (WHERE etiquetado = FALSE) AS sin_etiquetar
            FROM products p
            WHERE fecha_baja IS NULL
            """.formatted(ESTADO_SQL);
        Set<String> accessible = SessionManager.getAccessibleAreas();
        List<Object> params = new ArrayList<>();
        if (accessible != null) {
            sql += " AND p.area = ANY(?)";
            params.add(accessible.toArray(new String[0]));
        }
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sql, params);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return new InventarioStats(rs.getLong("total"),
                    rs.getBigDecimal("valor_total"), rs.getLong("alertas"),
                    rs.getLong("sin_etiquetar"));
            }
        }
        return new InventarioStats(0, BigDecimal.ZERO, 0, 0);
    }

    /** In-memory filter for offline/demo mode — mirrors {@link #buildFiltroWhere}. */
    private static List<Producto> applyClientFilters(List<Producto> all, ProductoFiltro f) {
        Busqueda busca = Busqueda.de(f.busqueda());
        Stream<Producto> stream = all.stream()
            .filter(busca::enBien)
            .filter(p -> f.categoriaId() == null || f.categoriaId().equals(p.getCategoriaId()))
            .filter(p -> f.area() == null || f.area().equals(p.getArea()))
            .filter(p -> f.resguardante() == null || f.resguardante().equals(p.getResguardante()))
            .filter(p -> f.estado() == null || p.getEstado() == f.estado())
            .filter(p -> !f.soloSinEtiquetar() || !p.isEtiquetado())
            .filter(p -> f.siacor() == null || f.siacor() == ProductoFiltro.Siacor.REPETIDA
                || (f.siacor() == ProductoFiltro.Siacor.CON_CLAVE) == (p.getClaveSiacor() != null && !p.getClaveSiacor().isBlank()));
        if (f.siacor() == ProductoFiltro.Siacor.REPETIDA) {
            java.util.Set<String> repetidas = siacorRepetidas(all);
            stream = stream.filter(p -> com.sibim.util.ClavesSiacor.lista(p.getClaveSiacor()).stream().anyMatch(repetidas::contains));
        }
        if (f.desdeReg() != null) stream = stream.filter(p -> p.getCreadoEn() != null && !p.getCreadoEn().toLocalDate().isBefore(f.desdeReg()));
        if (f.hastaReg() != null) stream = stream.filter(p -> p.getCreadoEn() != null && !p.getCreadoEn().toLocalDate().isAfter(f.hastaReg()));
        return stream
            .sorted(Comparator.comparing(Producto::getNombre, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    /** Builds a PreparedStatement with heterogeneous param types (String[], Object). */
    private static PreparedStatement buildStatement(Connection conn, String sql, List<Object> params) throws SQLException {
        PreparedStatement ps = conn.prepareStatement(sql);
        for (int i = 0; i < params.size(); i++) {
            Object v = params.get(i);
            if (v instanceof String[] arr) ps.setArray(i + 1, conn.createArrayOf("text", arr));
            else ps.setObject(i + 1, v);
        }
        return ps;
    }

    // ── Existing methods ─────────────────────────────────────────────────────

    public List<Producto> findByDateRange(LocalDate desde, LocalDate hasta) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            List<Producto> all = local.findAllProductos(SessionManager.getAccessibleAreas());
            return all.stream()
                .filter(p -> !p.isDadoDeBaja())
                .filter(p -> {
                    if (p.getCreadoEn() == null) return true;
                    LocalDate fecha = p.getCreadoEn().toLocalDate();
                    return (desde == null || !fecha.isBefore(desde))
                        && (hasta == null || !fecha.isAfter(hasta));
                })
                .toList();
        }
        StringBuilder sb = new StringBuilder(BASE_SELECT);
        List<Object> params = new ArrayList<>();
        List<String> conditions = new ArrayList<>();
        conditions.add("p.fecha_baja IS NULL");
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            conditions.add("p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        if (desde != null) { conditions.add("p.created_at >= ?"); params.add(Timestamp.valueOf(desde.atStartOfDay())); }
        if (hasta != null) { conditions.add("p.created_at <= ?"); params.add(Timestamp.valueOf(hasta.atTime(23, 59, 59))); }
        if (!conditions.isEmpty()) sb.append(" WHERE ").append(String.join(" AND ", conditions));
        sb.append(" ORDER BY p.nombre");
        return queryDynamic(sb.toString(), params);
    }

    public List<Producto> findByArea(String area) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) return local.findAllProductos(Set.of(area));
        String sql = BASE_SELECT + " WHERE p.area = ? ORDER BY p.nombre";
        return query(sql, area);
    }

    public Optional<Producto> findById(String id) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            Set<String> accessible = SessionManager.getAccessibleAreas();
            return local.findProductoById(id)
                .filter(p -> accessible == null || accessible.contains(p.getArea()));
        }
        Set<String> accessible = SessionManager.getAccessibleAreas();
        StringBuilder sb = new StringBuilder(BASE_SELECT).append(" WHERE p.id = ?");
        List<Object> params = new ArrayList<>();
        params.add(id);
        if (accessible != null) { sb.append(" AND p.area = ANY(?)"); params.add(accessible.toArray(new String[0])); }
        List<Producto> results = queryDynamic(sb.toString(), params);
        return results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
    }

    /** Unlike {@link #existsByCodigo}, which intentionally checks
     *  uniqueness across ALL areas (codes are globally unique), this is a
     *  lookup meant to hand back a product's full details — so it respects
     *  the caller's area scope the same way {@link #findAll} does, instead
     *  of exposing another area's product to a lookup/barcode-scan flow. */
    public Optional<Producto> findByCodigo(String codigo) throws SQLException {
        Set<String> accessible = SessionManager.getAccessibleAreas();
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            return local.findProductoByCodigo(codigo)
                .filter(p -> accessible == null || accessible.contains(p.getArea()));
        }
        List<Object> params = new ArrayList<>();
        params.add(codigo);
        StringBuilder sb = new StringBuilder(BASE_SELECT).append(" WHERE LOWER(p.codigo) = LOWER(?)");
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        List<Producto> results = queryDynamic(sb.toString(), params);
        return results.isEmpty() ? Optional.empty() : Optional.of(results.get(0));
    }

    /**
     * The códigos some bienes had in SIBIM and no longer have, by {@link ProductoUtils#claveCodigo},
     * with the ids of who had each: changed by a transfer, or on 9-dic-2026 when every área was
     * numbered again from 01. Of the 1,403 of then, 942 are another bien's now: a paper printed
     * before leads to the wrong one. The Auditoría, where the change of 9-dic is, is not for the
     * áreas' connection to read: for them only what the transfers say. Empty offline.
     */
    public Map<String, Set<String>> numerosAnteriores() throws SQLException {
        Map<String, Set<String>> out = new HashMap<>();
        if (DatabaseConfig.getLocalDataStore() != null) return out;
        Set<String> accessible = SessionManager.getAccessibleAreas();
        String deQuien = " JOIN products p ON p.id = v.producto_id WHERE p.fecha_baja IS NULL AND v.codigo IS NOT NULL"
            + " AND UPPER(TRIM(v.codigo)) <> UPPER(TRIM(p.codigo))" + (accessible != null ? " AND p.area = ANY(?)" : "");
        anotarAnteriores(out, accessible, "SELECT v.codigo, p.id FROM (SELECT codigo_anterior AS codigo, producto_id FROM movements) v" + deQuien);
        try {
            anotarAnteriores(out, accessible, "SELECT v.codigo, p.id FROM (SELECT SUBSTRING(detalle FROM"
                + " '([A-Z]{2,8}/[0-9]+) → [A-Z]{2,8}/[0-9]+') AS codigo, entidad_id AS producto_id FROM audit_log"
                + " WHERE entidad = 'producto' AND accion = 'actualizar' AND detalle LIKE '% → %') v" + deQuien);
        } catch (SQLException e) {
            if (!"42501".equals(e.getSQLState())) throw e;   // the áreas' connection may only write there
        }
        return out;
    }

    private static void anotarAnteriores(Map<String, Set<String>> out, Set<String> accessible, String sql) throws SQLException {
        try (Connection c = DatabaseConfig.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (accessible != null) ps.setArray(1, c.createArrayOf("text", accessible.toArray(new String[0])));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String clave = ProductoUtils.claveCodigo(rs.getString(1));
                    if (clave != null) out.computeIfAbsent(clave, k -> new LinkedHashSet<>()).add(rs.getString(2));
                }
            }
        }
    }

    /** The bienes (not dados de baja, in the caller's areas) whose old inventory number is
     *  {@code leido}, case and spaces ignored. Old numbers were not unique: 34 were repeated
     *  on 3-nov-2026, hence a list. */
    public List<Producto> findByInventarioAnterior(String leido) throws SQLException {
        String buscado = ProductoUtils.sinEspacios(leido);
        if (buscado.isEmpty()) return List.of();
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            return local.findAllProductos(SessionManager.getAccessibleAreas()).stream()
                .filter(p -> p.getFechaBaja() == null && ProductoUtils.esInventarioAnterior(p, leido)).toList();
        }
        List<Object> params = new ArrayList<>();
        StringBuilder sb = new StringBuilder(BASE_SELECT)
            .append(" WHERE p.fecha_baja IS NULL AND p.descripcion LIKE '%Inventario anterior:%' AND ")
            .append(ANTERIOR_SQL).append(" = ?");
        params.add(buscado);
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        return queryDynamic(sb.append(" ORDER BY p.codigo").toString(), params);
    }

    public Producto save(Producto p) throws SQLException {
        if (p.getId() == null) p.setId(UUID.randomUUID().toString());
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            if (p.getCreadoEn() == null) p.setCreadoEn(LocalDateTime.now());
            p.setActualizadoEn(LocalDateTime.now());
            local.saveProducto(p);
            return p;
        }
        return saveOnline(p);
    }

    /** The real-Postgres half of {@link #save}, callable directly — used by
     *  SyncService to replay a queued offline product write once the
     *  connection to Postgres comes back, so replay goes through the exact
     *  same upsert (and its ON CONFLICT semantics) as a normal online save.
     *
     *  On UPDATE, stock_actual and area are deliberately left alone: they
     *  only change through movimientos (addMovimientoAtomicOnline,
     *  aprobarTransferencia), which lock the row. Writing them back from a
     *  form or an offline snapshot would undo concurrent movements, and on
     *  sync it double-counts: the offline copy already includes the movement
     *  that SyncService replays right after the product. */
    /** The bien as the server has it, whatever the offline flag says and
     *  with no área filter — SyncService needs it while still offline. */
    public Optional<Producto> findByIdOnline(String id) throws SQLException {
        List<Producto> r = queryDynamic(BASE_SELECT + " WHERE p.id = ?", List.of(id));
        return r.isEmpty() ? Optional.empty() : Optional.of(r.get(0));
    }

    /** The id of every bien the server has, de baja included and whatever the
     *  caller's áreas: what exists, not what this account may see. */
    public java.util.Set<String> idsEnServidor() throws SQLException {
        java.util.Set<String> ids = new java.util.HashSet<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT id FROM products");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) ids.add(rs.getString(1));
        }
        return ids;
    }

    public Producto saveOnline(Producto p) throws SQLException {
        // A secretaría or dirección only changes the descriptive data of an
        // existing bien (ProductoService.soloLoQueEditaUnArea): writing just
        // those columns lets the áreas' PCs connect with a database user that
        // can't change the rest (scripts/sql/rol_areas.sql). Offline changes
        // replayed by SyncService come through here too.
        if (SessionManager.isLoggedIn() && !com.sibim.session.Permisos.editaFichaCompleta()
                && p.getId() != null && guardarDatosDeAreaOnline(p))
            return p;
        String sql = """
            INSERT INTO products (id, nombre, codigo, descripcion, categoria_id, precio_compra,
                precio_venta, stock_actual, stock_minimo, stock_maximo, unidad, proveedor,
                fecha_vencimiento, foto_url, factura_url, numero_serie, marca, modelo, ubicacion, area, resguardante,
                fecha_adquisicion, vida_util_anios, valor_residual, etiquetado,
                proxima_revision, notas_mantenimiento, estado_fisico, numero_factura,
                clave_armonizada, color, no_motor, tipo_bien, no_tarjeta_circulacion, no_poliza_seguro,
                folio_fiscal, cilindraje, clave_siacor, created_at, updated_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,COALESCE(?, NOW()),NOW())
            ON CONFLICT (id) DO UPDATE SET
                nombre = EXCLUDED.nombre,
                codigo = EXCLUDED.codigo,
                descripcion = EXCLUDED.descripcion,
                categoria_id = EXCLUDED.categoria_id,
                precio_compra = EXCLUDED.precio_compra,
                precio_venta = EXCLUDED.precio_venta,
                stock_minimo = EXCLUDED.stock_minimo,
                stock_maximo = EXCLUDED.stock_maximo,
                unidad = EXCLUDED.unidad,
                proveedor = EXCLUDED.proveedor,
                fecha_vencimiento = EXCLUDED.fecha_vencimiento,
                foto_url = EXCLUDED.foto_url,
                factura_url = EXCLUDED.factura_url,
                numero_serie = EXCLUDED.numero_serie,
                marca = EXCLUDED.marca,
                modelo = EXCLUDED.modelo,
                ubicacion = EXCLUDED.ubicacion,
                resguardante = EXCLUDED.resguardante,
                fecha_adquisicion = EXCLUDED.fecha_adquisicion,
                vida_util_anios = EXCLUDED.vida_util_anios,
                valor_residual = EXCLUDED.valor_residual,
                etiquetado = EXCLUDED.etiquetado,
                proxima_revision = EXCLUDED.proxima_revision,
                notas_mantenimiento = EXCLUDED.notas_mantenimiento,
                estado_fisico = EXCLUDED.estado_fisico,
                numero_factura = EXCLUDED.numero_factura,
                clave_armonizada = EXCLUDED.clave_armonizada,
                color = EXCLUDED.color,
                no_motor = EXCLUDED.no_motor,
                tipo_bien = EXCLUDED.tipo_bien,
                no_tarjeta_circulacion = EXCLUDED.no_tarjeta_circulacion,
                no_poliza_seguro = EXCLUDED.no_poliza_seguro,
                folio_fiscal = EXCLUDED.folio_fiscal,
                cilindraje = EXCLUDED.cilindraje,
                clave_siacor = EXCLUDED.clave_siacor,
                updated_at = NOW()
            RETURNING stock_actual, area, created_at, updated_at
            """;
        // A secretaría giving de alta a bien (8-dic-2026; the bien isn't on the server, see
        // above): a plain INSERT. ON CONFLICT DO UPDATE needs the right to change every column
        // it names even when nothing conflicts, and sibim_areas only has the four of an área.
        if (SessionManager.isLoggedIn() && !com.sibim.session.Permisos.editaFichaCompleta())
            sql = sql.substring(0, sql.indexOf("ON CONFLICT")) + "RETURNING stock_actual, area, created_at, updated_at\n";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, p.getId());
            ps.setString(2, p.getNombre());
            ps.setString(3, p.getCodigo());
            ps.setString(4, p.getDescripcion());
            ps.setString(5, p.getCategoriaId());
            ps.setBigDecimal(6, p.getPrecioCompra());
            ps.setBigDecimal(7, p.getPrecioVenta());
            ps.setInt(8, p.getStockActual());
            ps.setInt(9, p.getStockMinimo());
            ps.setInt(10, p.getStockMaximo());
            ps.setString(11, p.getUnidad() != null ? p.getUnidad().getCodigo() : "pieza");
            ps.setString(12, p.getProveedor());
            ps.setObject(13, p.getFechaVencimiento());
            ps.setString(14, p.getFotoUrl());
            ps.setString(15, p.getFacturaUrl());
            ps.setString(16, p.getNumeroSerie());
            ps.setString(17, p.getMarca());
            ps.setString(18, p.getModelo());
            ps.setString(19, p.getUbicacion());
            ps.setString(20, p.getArea());
            ps.setString(21, p.getResguardante());
            ps.setObject(22, p.getFechaAdquisicion());
            ps.setObject(23, p.getVidaUtilAnios());
            ps.setBigDecimal(24, p.getValorResidual() != null ? p.getValorResidual() : BigDecimal.ZERO);
            ps.setBoolean(25, p.isEtiquetado());
            ps.setObject(26, p.getProximaRevision());
            ps.setString(27, p.getNotasMantenimiento());
            ps.setString(28, p.getEstadoFisico());
            ps.setString(29, p.getNumeroFactura());
            ps.setString(30, p.getClaveArmonizada());
            ps.setString(31, p.getColor());
            ps.setString(32, p.getNoMotor());
            ps.setString(33, p.getTipoBien());
            ps.setString(34, p.getNoTarjetaCirculacion());
            ps.setString(35, p.getNoPolizaSeguro());
            ps.setString(36, p.getFolioFiscal());
            ps.setString(37, p.getCilindraje());
            ps.setString(38, p.getClaveSiacor());
            // Dates come from the server's clock, not this PC's: the "someone else
            // changed it" check compares updated_at values, and a PC with the
            // wrong time would make an edit look older or newer than it is. A
            // bien that already has its created_at (made offline, restored) keeps it.
            if (p.getCreadoEn() != null) ps.setTimestamp(39, Timestamp.valueOf(p.getCreadoEn()));
            else ps.setNull(39, Types.TIMESTAMP);
            // Reflect what the row actually holds now (stock/área may differ
            // from the object's on an update), and the new updated_at so a
            // second edit of this same object isn't rejected as stale.
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) leerLoQueQuedo(rs, p);
            }
        }
        return p;
    }

    /** The four things an área keeps current, and nothing else. False when the
     *  bien isn't on the server (an área doesn't register bienes). */
    private boolean guardarDatosDeAreaOnline(Producto p) throws SQLException {
        String sql = "UPDATE products SET ubicacion = ?, descripcion = ?, estado_fisico = ?, foto_url = ?, "
                   + "updated_at = NOW() WHERE id = ? RETURNING stock_actual, area, created_at, updated_at";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, p.getUbicacion());
            ps.setString(2, p.getDescripcion());
            ps.setString(3, p.getEstadoFisico());
            ps.setString(4, p.getFotoUrl());
            ps.setString(5, p.getId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return false;
                leerLoQueQuedo(rs, p);
                return true;
            }
        }
    }

    /** Reflects what the row actually holds now (stock/área may differ from
     *  the object's on an update), and the new updated_at so a second edit of
     *  this same object isn't rejected as stale. */
    private static void leerLoQueQuedo(ResultSet rs, Producto p) throws SQLException {
        p.setStockActual(rs.getInt("stock_actual"));
        p.setArea(rs.getString("area"));
        Timestamp creado = rs.getTimestamp("created_at");
        if (creado != null) p.setCreadoEn(creado.toLocalDateTime());
        Timestamp ua = rs.getTimestamp("updated_at");
        if (ua != null) p.setActualizadoEn(ua.toLocalDateTime());
    }


    /** Formal baja patrimonial (decommission) — soft-delete: the record and
     *  its movement history stay in the database, it's just excluded from
     *  the active inventory (see {@link #findAll()}). This is what the UI's
     *  "Dar de baja" action should call, not {@link #delete}. */
    public void darDeBaja(String id, String motivo) throws SQLException {
        darDeBaja(id, motivo, null, null, null, null);
    }

    /** Full baja patrimonial with committee dictamen data. If {@code tipoDestino}
     *  and the other optional fields are null, behaves exactly like the simple overload. */
    public void darDeBaja(String id, String motivo,
                          String tipoDestino, String dictamen,
                          String numeroActa, LocalDate fechaDictamen) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            // LocalDataStore interface only supports motivo — use simple path
            local.darDeBajaProducto(id, motivo);
            return;
        }
        darDeBajaOnline(id, motivo, tipoDestino, dictamen, numeroActa, fechaDictamen);
    }

    /** Replay target for SyncService — see {@link #saveOnline}. Simple overload. */
    public void darDeBajaOnline(String id, String motivo) throws SQLException {
        darDeBajaOnline(id, motivo, null, null, null, null);
    }

    /** Replay target for SyncService — full overload with dictamen fields. */
    public void darDeBajaOnline(String id, String motivo,
                                String tipoDestino, String dictamen,
                                String numeroActa, LocalDate fechaDictamen) throws SQLException {
        String sql = """
            UPDATE products
            SET fecha_baja        = CURRENT_DATE,
                motivo_baja       = ?,
                tipo_destino_baja = ?,
                dictamen_baja     = ?,
                numero_acta_baja  = ?,
                fecha_dictamen    = ?,
                updated_at        = NOW()
            WHERE id = ? AND fecha_baja IS NULL
            """;
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, motivo);
            ps.setString(2, tipoDestino);
            ps.setString(3, dictamen);
            ps.setString(4, numeroActa);
            ps.setObject(5, fechaDictamen);
            ps.setString(6, id);
            if (ps.executeUpdate() == 0)
                throw new SQLException("El bien no existe o ya estaba dado de baja (id=" + id + ")");
        }
    }

    /** Baja definitiva of bienes already dados de baja (or, with {@code fecha}
     *  null, takes it back). Online only: every PC must see it at once.
     *  @return how many changed */
    public int marcarBajaDefinitiva(List<String> ids, LocalDate fecha, String documento, String tipoDestino) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            if (DatabaseConfig.isOfflineMode())
                throw new SQLException("La baja definitiva requiere conexión con el servidor");
            int n = 0;
            for (String id : ids) {
                Optional<Producto> p = local.findProductoById(id);
                if (p.isEmpty() || !p.get().isDadoDeBaja() || (fecha != null) == p.get().isBajaDefinitiva()) continue;
                p.get().setBajaDefinitivaFecha(fecha);
                p.get().setBajaDefinitivaDocumento(fecha == null ? null : documento);
                if (fecha != null && tipoDestino != null) p.get().setTipoDestinoBaja(tipoDestino);
                local.saveProducto(p.get());
                n++;
            }
            return n;
        }
        String sql = fecha != null
            ? "UPDATE products SET baja_definitiva_fecha = ?, baja_definitiva_documento = ?, "
              + "tipo_destino_baja = COALESCE(?, tipo_destino_baja), updated_at = NOW() "
              + "WHERE id = ANY(?) AND fecha_baja IS NOT NULL AND baja_definitiva_fecha IS NULL"
            : "UPDATE products SET baja_definitiva_fecha = NULL, baja_definitiva_documento = NULL, updated_at = NOW() "
              + "WHERE id = ANY(?) AND baja_definitiva_fecha IS NOT NULL";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            if (fecha != null) {
                ps.setObject(i++, fecha);
                ps.setString(i++, documento);
                ps.setString(i++, tipoDestino);
            }
            ps.setArray(i, conn.createArrayOf("text", ids.toArray(new String[0])));
            return ps.executeUpdate();
        }
    }

    /** Reverses a baja patrimonial — puts the bien back into active
     *  inventory. Kept separate from {@link #save} so it can't accidentally
     *  be triggered by an unrelated edit. */
    public void reactivar(String id) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            local.reactivarProducto(id);
            return;
        }
        reactivarOnline(id);
    }

    /** Replay target for SyncService — see {@link #saveOnline}. */
    public void reactivarOnline(String id) throws SQLException {
        // It comes back with its own número — números are never handed to
        // another bien (V34) — unless an active bien has it (only data from
        // before that rule) or it isn't one of its área: then the next one,
        // picked here, in the same transaction that reactivates it.
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                String area, propio;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT area, codigo FROM products WHERE id = ? AND fecha_baja IS NOT NULL FOR UPDATE")) {
                    ps.setString(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next())
                            throw new SQLException("El bien no existe o no estaba dado de baja (id=" + id + ")");
                        area = rs.getString("area");
                        propio = rs.getString("codigo");
                    }
                }
                String codigo = AreaCodigos.tienePrefijo(area)
                    ? codigoPreferido(conn, area, AreaCodigos.normalizar(area, propio).orElse(null)) : null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE products SET fecha_baja = NULL, motivo_baja = NULL, codigo = COALESCE(?, codigo), "
                        + "updated_at = NOW() WHERE id = ?")) {
                    ps.setString(1, codigo);
                    ps.setString(2, id);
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

    /** Same as {@link #reactivar}, but also assigns {@code nuevoCodigo} (from
     *  {@link #codigoAlReactivar}) in demo and offline. Online the código is
     *  picked inside the reactivation's own transaction. */
    public void reactivarConCodigo(String id, String nuevoCodigo) throws SQLException {
        if (DatabaseConfig.getLocalDataStore() != null) {
            // Demo and offline follow the same rule: without this the bien
            // came back with its old número even when another one had it.
            reactivar(id);
            if (DatabaseConfig.isOfflineMode()) OfflineStore.updateProductoCodigo(id, nuevoCodigo);
            else DemoDataStore.cambiarCodigo(id, nuevoCodigo);
            return;
        }
        // Online the número is picked inside the reactivation's own transaction.
        reactivarOnline(id);
    }

    /** Next código for {@code area}: the lowest no bien has used there — one
     *  freed by a bien erased as registered by mistake, or the one after the
     *  highest (the rule itself lives in AreaCodigos#siguienteCodigo). Online it
     *  reads every código with that prefix — of any bien, active or not, and
     *  those no bien has any more — straight from SQL instead of loading the
     *  whole inventory. */
    public String siguienteCodigo(String area) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) return AreaCodigos.siguienteCodigo(area, local.codigosUsados());
        try (Connection conn = DatabaseConfig.getConnection()) {
            return siguienteCodigo(conn, area);
        }
    }

    /** The next free código as the server has it, whatever the offline flag
     *  says — SyncService needs it while replaying. */
    public String siguienteCodigoOnline(String area) throws SQLException {
        try (Connection conn = DatabaseConfig.getConnection()) {
            return siguienteCodigo(conn, area);
        }
    }

    /** Every código ever used (bienes active or de baja, and table codigos_usados):
     *  the transfer board shows with it which número each bien will take. */
    public List<String> codigosUsados() throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) return local.codigosUsados();
        List<String> codigos = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT codigo FROM products UNION SELECT codigo FROM codigos_usados");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) codigos.add(rs.getString(1));
        }
        return codigos;
    }

    /** The código a bien de baja gets back on reactivation, in demo and offline:
     *  its own unless an active bien has it, else the next never used. */
    public String codigoAlReactivar(Producto p) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local == null || !AreaCodigos.tienePrefijo(p.getArea())) return null;
        List<String> activos = local.findAllProductos(null).stream().filter(x -> !x.isDadoDeBaja())
            .filter(x -> !x.getId().equals(p.getId())).map(Producto::getCodigo).toList();
        return AreaCodigos.codigoPreferido(p.getArea(), AreaCodigos.normalizar(p.getArea(), p.getCodigo()).orElse(null),
            activos, local.codigosUsados());
    }

    /** Same as {@link #siguienteCodigo(String)}, on the caller's connection —
     *  so a transfer can pick the código inside its own transaction. */
    public static String siguienteCodigo(Connection conn, String area) throws SQLException {
        // Inside a transaction (a transfer), one área is numbered by one PC at
        // a time: two transfers into the same área used to pick the same
        // número, and the second failed on the unique index.
        if (!conn.getAutoCommit()) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT pg_advisory_xact_lock(hashtext(?))")) {
                ps.setString(1, "sibim-codigo:" + AreaCodigos.prefijo(area));
                ps.execute();
            }
        }
        List<String> codigos = new ArrayList<>();
        // Bienes de baja too, and the códigos no bien has any more (a transfer
        // changed them): only a bien erased by mistake leaves its número free.
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT codigo FROM products WHERE UPPER(codigo) LIKE ? "
                + "UNION SELECT codigo FROM codigos_usados WHERE codigo LIKE ?")) {
            ps.setString(1, AreaCodigos.prefijo(area) + "/%");
            ps.setString(2, AreaCodigos.prefijo(area).toUpperCase(java.util.Locale.ROOT) + "/%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) codigos.add(rs.getString(1));
            }
        }
        return AreaCodigos.siguienteCodigo(area, codigos);
    }

    /** {@code preferido} if no active bien has it, else {@link #siguienteCodigo(Connection, String)}
     *  — on the caller's connection, under the same lock of the área's numbering. */
    public static String codigoPreferido(Connection conn, String area, String preferido) throws SQLException {
        String siguiente = siguienteCodigo(conn, area);
        if (preferido == null || preferido.isBlank()) return siguiente;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT 1 FROM products WHERE UPPER(TRIM(codigo)) = UPPER(?) AND fecha_baja IS NULL LIMIT 1")) {
            ps.setString(1, preferido.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? siguiente : preferido.trim();
            }
        }
    }

    public void delete(String id) throws SQLException {
        if (DatabaseConfig.isOfflineMode()) {
            // A hard delete isn't queueable in this version's offline scope
            // (product_outbox only supports SAVE/BAJA/REACTIVAR) — "Dar de
            // baja" (darDeBaja, a soft-delete that DOES queue) is the normal
            // path the UI uses anyway; this is the rarely-used hard-delete
            // action, which genuinely needs a live connection.
            throw new SQLException("Esta acción requiere conexión a internet. Usa \"Dar de baja\" para "
                + "quitar el bien del inventario activo mientras estás sin conexión.");
        }
        if (DatabaseConfig.isDemoMode()) {
            DemoDataStore.deleteProducto(id);
            return;
        }
        String sql = "DELETE FROM products WHERE id = ?";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    /** What went with a bien erased as registered by mistake.
     *  @param libres the números it had and no other bien did: free for the next one */
    public record HistorialBorrado(int movimientos, int conteos, int prestamos, int comodatos, boolean resguardoCancelado,
                                   List<String> libres) {
        public HistorialBorrado(int movimientos, int conteos, int prestamos, int comodatos) {
            this(movimientos, conteos, prestamos, comodatos, false, List.of());
        }
        public int total() { return movimientos + conteos + prestamos + comodatos; }
    }

    /** What would go with {@code id} if it were erased: shown before confirming (10-dic-2026). */
    public HistorialBorrado historialDe(String id) throws SQLException {
        if (DatabaseConfig.isOfflineMode() || DatabaseConfig.isDemoMode()) return new HistorialBorrado(0, 0, 0, 0);
        String sql = "SELECT (SELECT COUNT(*) FROM movements WHERE producto_id = ?), "
            + "(SELECT COUNT(*) FROM conteo_items WHERE producto_id = ?), "
            + "(SELECT COUNT(*) FROM prestamos WHERE producto_id = ?), "
            + "(SELECT COUNT(*) FROM comodatos WHERE producto_id = ?)";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 1; i <= 4; i++) ps.setString(i, id);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new HistorialBorrado(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getInt(4));
            }
        }
    }

    /** A bien registered by mistake and everything that hangs from it (10-dic-2026: «que se pueda
     *  borrar siempre, solo Recursos Materiales»): its movimientos, the renglones of the conteos
     *  where it was counted and its préstamos/comodatos already closed, which the database would
     *  not let go. One transaction: all of it or nothing. Fotos, precios, mantenimiento and
     *  solicitudes leave with it (ON DELETE CASCADE); its renglón of an acta stays, unlinked. */
    public HistorialBorrado borrarConSuHistorial(String id) throws SQLException {
        return borrarConSuHistorial(id, null, null);
    }

    /** The same, first taking it out of the resguardo {@code resguardoId} (with {@code nota} in
     *  its observaciones), in the same transaction: a connection lost halfway leaves the bien in
     *  its resguardo and in the inventory, as it was (10-dic-2026). */
    public HistorialBorrado borrarConSuHistorial(String id, String resguardoId, String nota) throws SQLException {
        if (DatabaseConfig.isOfflineMode())
            throw new SQLException("Borrar un bien requiere conexión a internet");
        if (DatabaseConfig.isDemoMode())
            return new HistorialBorrado(0, 0, 0, 0, false, DemoDataStore.borrarProductoPorError(id));
        try (Connection conn = DatabaseConfig.getConnection()) {
            boolean auto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                boolean cancelado = resguardoId != null && ResguardoRepository.quitarBienEn(conn, resguardoId, id, nota);
                int mov = borrarDe(conn, "DELETE FROM movements WHERE producto_id = ?", id);
                int con = borrarDe(conn, "DELETE FROM conteo_items WHERE producto_id = ?", id);
                int pre = borrarDe(conn, "DELETE FROM prestamos WHERE producto_id = ?", id);
                int com = borrarDe(conn, "DELETE FROM comodatos WHERE producto_id = ?", id);
                borrarDe(conn, "DELETE FROM products WHERE id = ?", id);
                List<String> libres = liberarNumeros(conn, id);
                conn.commit();
                return new HistorialBorrado(mov, con, pre, com, cancelado, libres);
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(auto);
            }
        }
    }

    /** 12-dic-2026: «borrar por error de subida sí se puede recuperar el número». The números only
     *  the erased bien {@code id} had (its own and those of its transfers) leave codigos_usados, so
     *  the next bien of the área takes them. One that another bien has or had stays used.
     *  Called with the bien and its movimientos already gone.
     *  @return the ones that were freed */
    private static List<String> liberarNumeros(Connection conn, String id) throws SQLException {
        List<String> libres = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("""
                DELETE FROM codigos_usados u
                 WHERE u.producto_id = ?
                   AND NOT EXISTS (SELECT 1 FROM products p WHERE UPPER(TRIM(p.codigo)) = u.codigo)
                   AND NOT EXISTS (SELECT 1 FROM movements m
                                    WHERE u.codigo IN (UPPER(TRIM(m.codigo_anterior)), UPPER(TRIM(m.codigo_nuevo))))
                RETURNING u.codigo""")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) libres.add(rs.getString(1));
            }
        }
        return List.copyOf(libres);
    }

    private static int borrarDe(Connection conn, String sql, String id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, id);
            return ps.executeUpdate();
        }
    }

    /** Only counts active bienes — a bien dado de baja keeps its historical
     *  codigo on record, but that value is free for a new/reactivated bien
     *  to reuse (see V14, idx_products_codigo_activo). */
    /** Whether another bien had {@code codigo} at some point (V34: números are not
     *  reused). The bien's own former códigos (its transfers) don't count. */
    /** A bien that has a clave SIACOR, said so it is recognized: número, name, serie, área. */
    public record ConClaveSiacor(String id, String codigo, String nombre, String serie, String area) {
        public String describir() {
            String n = nombre == null ? "" : nombre.length() > 40 ? nombre.substring(0, 40).trim() + "…" : nombre;
            return (codigo == null || codigo.isBlank() ? "otro bien" : codigo) + (n.isEmpty() ? "" : " · " + n)
                + (serie == null || serie.isBlank() ? "" : " · serie " + serie.trim())
                + (area == null || area.isBlank() ? "" : " (" + area + ")");
        }
    }

    /** The bien in use, other than {@code exceptoId}, that has {@code clave} (one clave), alone or
     *  among its claves; empty if none. */
    public Optional<ConClaveSiacor> quienTieneClaveSiacor(String clave, String exceptoId) throws SQLException {
        String buscada = ProductoFiltro.claveSiacor(clave);
        if (buscada == null) return Optional.empty();
        return quienTieneAlgunaClaveSiacor(List.of(buscada), exceptoId).map(ClaveDeOtro::bien);
    }

    /** A clave of {@code claves} and the bien in use, other than {@code exceptoId}, that already has it. */
    public record ClaveDeOtro(String clave, ConClaveSiacor bien) {}

    /** The first of {@code claves} (each as {@link com.sibim.util.ClavesSiacor#lista} gives it) that a bien
     *  in use other than {@code exceptoId} has, alone or among its claves; empty if none. One query for
     *  the 40 claves of a lote. */
    public Optional<ClaveDeOtro> quienTieneAlgunaClaveSiacor(java.util.Collection<String> claves, String exceptoId) throws SQLException {
        if (claves.isEmpty()) return Optional.empty();
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            for (Producto p : local.findAllProductos(null)) {
                if (p.isDadoDeBaja() || p.getId().equals(exceptoId)) continue;
                List<String> suyas = com.sibim.util.ClavesSiacor.lista(p.getClaveSiacor());
                for (String c : claves)
                    if (suyas.contains(c))
                        return Optional.of(new ClaveDeOtro(c, new ConClaveSiacor(p.getId(), p.getCodigo(), p.getNombre(), p.getNumeroSerie(), p.getArea())));
            }
            return Optional.empty();
        }
        String sql = "SELECT c.clave, x.id, x.codigo, x.nombre, x.numero_serie, x.area FROM products x"
            + " CROSS JOIN LATERAL unnest(" + CLAVES_SQL + ") AS c(clave)"
            + " WHERE x.fecha_baja IS NULL AND x.id IS DISTINCT FROM ? AND c.clave = ANY(?) ORDER BY x.codigo, c.clave LIMIT 1";
        try (Connection c = DatabaseConfig.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, exceptoId);
            ps.setArray(2, c.createArrayOf("text", claves.toArray()));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new ClaveDeOtro(rs.getString(1),
                        new ConClaveSiacor(rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6))))
                    : Optional.empty();
            }
        }
    }

    /** The claves SIACOR that more than one bien in use has, each one alone (a bien of several pieces
     *  has several, {@link com.sibim.util.ClavesSiacor#lista}). */
    public static java.util.Set<String> siacorRepetidas(java.util.Collection<Producto> bienes) {
        java.util.Map<String, Long> cuantos = bienes.stream().filter(p -> !p.isDadoDeBaja())
            .flatMap(p -> com.sibim.util.ClavesSiacor.lista(p.getClaveSiacor()).stream())
            .collect(java.util.stream.Collectors.groupingBy(c -> c, java.util.stream.Collectors.counting()));
        return cuantos.entrySet().stream().filter(e -> e.getValue() > 1).map(java.util.Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet());
    }

    public boolean codigoUsadoPorOtro(String codigo, String id) throws SQLException {
        if (codigo == null || codigo.isBlank()) return false;
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null)
            return local.findAllProductos(null).stream().anyMatch(p -> !p.getId().equals(id)
                && p.getCodigo() != null && p.getCodigo().trim().equalsIgnoreCase(codigo.trim()));
        String sql = """
            SELECT 1 FROM codigos_usados u
             WHERE u.codigo = UPPER(TRIM(?)) AND u.producto_id IS DISTINCT FROM ?
               AND NOT EXISTS (SELECT 1 FROM movements m WHERE m.producto_id = ?
                                 AND UPPER(TRIM(?)) IN (UPPER(TRIM(m.codigo_anterior)), UPPER(TRIM(m.codigo_nuevo))))
            UNION ALL
            SELECT 1 FROM products p WHERE UPPER(TRIM(p.codigo)) = UPPER(TRIM(?)) AND p.id IS DISTINCT FROM ?
            LIMIT 1
            """;
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            ps.setString(2, id);
            ps.setString(3, id);
            ps.setString(4, codigo);
            ps.setString(5, codigo);
            ps.setString(6, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    public boolean existsByCodigo(String codigo, String excludeId) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) return local.existsByCodigo(codigo, excludeId);
        String sql = excludeId != null
            ? "SELECT 1 FROM products WHERE LOWER(codigo) = LOWER(?) AND id != ? AND fecha_baja IS NULL"
            : "SELECT 1 FROM products WHERE LOWER(codigo) = LOWER(?) AND fecha_baja IS NULL";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, codigo);
            if (excludeId != null) ps.setString(2, excludeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Aggregate stats for the dashboard — one round-trip, no full table load. */
    public record ProductoStats(long total, long activos, long bajoStock,
                                long agotados, long vencidos,
                                BigDecimal valorTotal, long categorias) {}

    /** Category name + total inventory value — used by the dashboard pie chart. */
    public record CategoriaValor(String nombre, BigDecimal valor) {}

    /** Returns aggregate product stats for the current user's visible areas. */
    public ProductoStats getStats() throws SQLException {
        if (DatabaseConfig.getLocalDataStore() != null) {
            List<Producto> all = findAll();
            LocalDate hoy = LocalDate.now();
            // Same numbers as the SQL below: a patrimonial inventory has no
            // "agotado" or "bajo stock", only garantías vencidas.
            long venc = 0;
            BigDecimal valor = BigDecimal.ZERO;
            Set<String> catSet = new HashSet<>();
            for (Producto p : all) {
                if (p.getFechaVencimiento() != null && p.getFechaVencimiento().isBefore(hoy)) venc++;
                valor = valor.add(p.getValorTotal());
                if (p.getCategoriaId() != null) catSet.add(p.getCategoriaId());
            }
            return new ProductoStats(all.size(), all.size() - venc, 0, 0, venc, valor, catSet.size());
        }
        StringBuilder sb = new StringBuilder("""
            SELECT
              COUNT(*) AS total,
              COUNT(*) FILTER (WHERE fecha_vencimiento IS NULL OR fecha_vencimiento >= CURRENT_DATE) AS activos,
              0 AS bajo_stock,
              0 AS agotados,
              COUNT(*) FILTER (WHERE fecha_vencimiento IS NOT NULL AND fecha_vencimiento < CURRENT_DATE) AS vencidos,
              COALESCE(SUM(precio_compra * stock_actual), 0) AS valor_total,
              COUNT(DISTINCT categoria_id) AS categorias
            FROM products p
            WHERE p.fecha_baja IS NULL
            """);
        List<Object> params = new ArrayList<>();
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sb.toString(), params);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return new ProductoStats(
                    rs.getLong("total"), rs.getLong("activos"),
                    rs.getLong("bajo_stock"), rs.getLong("agotados"),
                    rs.getLong("vencidos"),
                    rs.getBigDecimal("valor_total"), rs.getLong("categorias"));
            }
        }
        return new ProductoStats(0, 0, 0, 0, 0, BigDecimal.ZERO, 0);
    }

    /** Returns inventory value grouped by category, descending — for the pie chart. */
    public List<CategoriaValor> getValorPorCategoria() throws SQLException {
        if (DatabaseConfig.getLocalDataStore() != null) {
            List<Producto> all = findAll();
            Map<String, BigDecimal> map = new LinkedHashMap<>();
            for (Producto p : all) {
                String cat = p.getCategoriaNombre() != null ? p.getCategoriaNombre() : "Sin categoría";
                map.merge(cat, p.getValorTotal(), BigDecimal::add);
            }
            return map.entrySet().stream()
                .filter(e -> e.getValue().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .map(e -> new CategoriaValor(e.getKey(), e.getValue()))
                .toList();
        }
        StringBuilder sb = new StringBuilder("""
            SELECT c.nombre, COALESCE(SUM(p.precio_compra * p.stock_actual), 0) AS valor
            FROM products p
            LEFT JOIN categories c ON c.id = p.categoria_id
            WHERE p.fecha_baja IS NULL
            """);
        List<Object> params = new ArrayList<>();
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        sb.append(" GROUP BY c.nombre HAVING SUM(p.precio_compra * p.stock_actual) > 0 ORDER BY valor DESC");
        List<CategoriaValor> result = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sb.toString(), params);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next())
                result.add(new CategoriaValor(rs.getString("nombre"), rs.getBigDecimal("valor")));
        }
        return result;
    }

    /** Same as {@link #getValorPorCategoria()} but restricted to bienes
     *  registered within [{@code desde}, {@code hasta}] and capped at
     *  {@code limit} entries — feeds the period-filterable chart in
     *  Reportes, mirroring {@link #countByArea(int, LocalDate, LocalDate)}. */
    public List<CategoriaValor> getValorPorCategoria(int limit, LocalDate desde, LocalDate hasta) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            var all = local.findAllProductos(SessionManager.getAccessibleAreas()).stream()
                .filter(p -> !p.isDadoDeBaja())
                .filter(p -> desde == null || (p.getCreadoEn() != null && !p.getCreadoEn().toLocalDate().isBefore(desde)))
                .filter(p -> hasta == null || (p.getCreadoEn() != null && !p.getCreadoEn().toLocalDate().isAfter(hasta)))
                .toList();
            Map<String, BigDecimal> map = new LinkedHashMap<>();
            for (Producto p : all) {
                String cat = p.getCategoriaNombre() != null ? p.getCategoriaNombre() : "Sin categoría";
                map.merge(cat, p.getValorTotal(), BigDecimal::add);
            }
            return map.entrySet().stream()
                .filter(e -> e.getValue().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .limit(limit)
                .map(e -> new CategoriaValor(e.getKey(), e.getValue()))
                .toList();
        }
        StringBuilder sb = new StringBuilder("""
            SELECT c.nombre, COALESCE(SUM(p.precio_compra * p.stock_actual), 0) AS valor
            FROM products p
            LEFT JOIN categories c ON c.id = p.categoria_id
            WHERE p.fecha_baja IS NULL
            """);
        List<Object> params = new ArrayList<>();
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        if (desde != null) { sb.append(" AND p.created_at >= ?"); params.add(Timestamp.valueOf(desde.atStartOfDay())); }
        if (hasta != null) { sb.append(" AND p.created_at <= ?"); params.add(Timestamp.valueOf(hasta.atTime(23, 59, 59))); }
        sb.append(" GROUP BY c.nombre HAVING SUM(p.precio_compra * p.stock_actual) > 0 ORDER BY valor DESC LIMIT ").append(limit);
        List<CategoriaValor> result = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sb.toString(), params)) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next())
                    result.add(new CategoriaValor(rs.getString("nombre"), rs.getBigDecimal("valor")));
            }
        }
        return result;
    }

    /** COUNT(*) of active bienes visible to the current user — no full load. */
    public long countAll() throws SQLException {
        if (DatabaseConfig.getLocalDataStore() != null) return findAll(false).size();
        StringBuilder sb = new StringBuilder(
            "SELECT COUNT(*) FROM products p WHERE p.fecha_baja IS NULL");
        List<Object> params = new ArrayList<>();
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sb.toString(), params);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }

    /** Active bienes grouped by area — used for the Reportes area distribution chart.
     *  Returns a LinkedHashMap ordered descending by count (up to {@code limit} entries). */
    public LinkedHashMap<String, Long> countByArea(int limit) throws SQLException {
        return countByArea(limit, null, null);
    }

    /** Same as {@link #countByArea(int)}, but restricted to bienes registered within
     *  [{@code desde}, {@code hasta}] (either bound optional) — lets the Reportes
     *  chart honor the same "Período del reporte" filter as the export cards below it,
     *  instead of always showing the all-time distribution regardless of what period
     *  is selected. */
    public LinkedHashMap<String, Long> countByArea(int limit, LocalDate desde, LocalDate hasta) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            var all = local.findAllProductos(SessionManager.getAccessibleAreas()).stream()
                .filter(p -> !p.isDadoDeBaja())
                .filter(p -> desde == null || (p.getCreadoEn() != null && !p.getCreadoEn().toLocalDate().isBefore(desde)))
                .filter(p -> hasta == null || (p.getCreadoEn() != null && !p.getCreadoEn().toLocalDate().isAfter(hasta)))
                .toList();
            LinkedHashMap<String, Long> result = new LinkedHashMap<>();
            all.stream()
                .collect(Collectors.groupingBy(
                    p -> p.getArea() != null && !p.getArea().isBlank() ? p.getArea() : "Sin área",
                    Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(limit)
                .forEach(e -> result.put(e.getKey(), e.getValue()));
            return result;
        }
        StringBuilder sb = new StringBuilder(
            "SELECT COALESCE(NULLIF(area,''), 'Sin área') AS area_label, COUNT(*) AS cnt " +
            "FROM products p WHERE p.fecha_baja IS NULL");
        List<Object> params = new ArrayList<>();
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        if (desde != null) { sb.append(" AND p.created_at >= ?"); params.add(Timestamp.valueOf(desde.atStartOfDay())); }
        if (hasta != null) { sb.append(" AND p.created_at <= ?"); params.add(Timestamp.valueOf(hasta.atTime(23, 59, 59))); }
        sb.append(" GROUP BY area_label ORDER BY cnt DESC LIMIT ").append(limit);
        LinkedHashMap<String, Long> result = new LinkedHashMap<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = buildStatement(conn, sb.toString(), params);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) result.put(rs.getString("area_label"), rs.getLong("cnt"));
        }
        return result;
    }

    public long countNuevosEnAnio(int anio) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            return local.findAllProductos(SessionManager.getAccessibleAreas()).stream()
                .filter(p -> !p.isDadoDeBaja() && p.getCreadoEn() != null
                    && p.getCreadoEn().getYear() == anio)
                .count();
        }
        StringBuilder sql = new StringBuilder(
            "SELECT COUNT(*) FROM products p WHERE EXTRACT(YEAR FROM p.created_at) = ?"
            + " AND p.fecha_baja IS NULL");
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) sql.append(" AND p.area = ANY(?)");
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setInt(1, anio);
            if (accessible != null)
                ps.setArray(2, conn.createArrayOf("text", accessible.toArray(new String[0])));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }



    /** Bienes expiring within the next {@code dias} days (inclusive of already-expired). */
    public List<Producto> findVencidosProximos(int dias) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            LocalDate limite = LocalDate.now().plusDays(dias);
            return local.findAllProductos(SessionManager.getAccessibleAreas()).stream()
                .filter(p -> !p.isDadoDeBaja()
                    && p.getFechaVencimiento() != null
                    && !p.getFechaVencimiento().isAfter(limite))
                .sorted(Comparator.comparing(Producto::getFechaVencimiento))
                .toList();
        }
        StringBuilder sb = new StringBuilder(BASE_SELECT
            + " WHERE p.fecha_baja IS NULL"
            + " AND p.fecha_vencimiento IS NOT NULL"
            + " AND p.fecha_vencimiento <= ?");
        List<Object> params = new ArrayList<>();
        params.add(java.sql.Date.valueOf(LocalDate.now().plusDays(dias)));
        Set<String> accessible = SessionManager.getAccessibleAreas();
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        sb.append(" ORDER BY p.fecha_vencimiento ASC");
        return queryDynamic(sb.toString(), params);
    }

    // --- Internal helpers ---

    private List<Producto> query(String sql, String param) throws SQLException {
        List<Producto> list = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (param != null) ps.setString(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    private List<Producto> queryDynamic(String sql, List<Object> params) throws SQLException {
        List<Producto> list = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                Object p = params.get(i);
                if (p instanceof String[] arr) {
                    ps.setArray(i + 1, conn.createArrayOf("text", arr));
                } else {
                    ps.setObject(i + 1, p);
                }
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    private Producto mapRow(ResultSet rs) throws SQLException {
        Producto p = new Producto();
        p.setId(rs.getString("id"));
        p.setNombre(rs.getString("nombre"));
        p.setCodigo(rs.getString("codigo"));
        p.setDescripcion(rs.getString("descripcion"));
        p.setCategoriaId(rs.getString("categoria_id"));
        p.setCategoriaNombre(rs.getString("categoria_nombre"));
        p.setCategoriaColor(rs.getString("categoria_color"));
        p.setPrecioCompra(rs.getBigDecimal("precio_compra"));
        p.setPrecioVenta(rs.getBigDecimal("precio_venta"));
        p.setStockActual(rs.getInt("stock_actual"));
        p.setStockMinimo(rs.getInt("stock_minimo"));
        p.setStockMaximo(rs.getInt("stock_maximo"));
        p.setUnidad(UnidadMedida.fromCodigo(rs.getString("unidad")));
        p.setProveedor(rs.getString("proveedor"));
        java.sql.Date fv = rs.getDate("fecha_vencimiento");
        if (fv != null) p.setFechaVencimiento(fv.toLocalDate());
        p.setFotoUrl(rs.getString("foto_url"));
        p.setFacturaUrl(rs.getString("factura_url"));
        p.setNumeroSerie(rs.getString("numero_serie"));
        p.setMarca(rs.getString("marca"));
        p.setModelo(rs.getString("modelo"));
        p.setUbicacion(rs.getString("ubicacion"));
        p.setArea(rs.getString("area"));
        p.setResguardante(rs.getString("resguardante"));
        p.setFechaAdquisicion(rs.getDate("fecha_adquisicion") != null ? rs.getDate("fecha_adquisicion").toLocalDate() : null);
        p.setVidaUtilAnios(rs.getObject("vida_util_anios", Integer.class));
        p.setValorResidual(rs.getBigDecimal("valor_residual") != null ? rs.getBigDecimal("valor_residual") : BigDecimal.ZERO);
        Timestamp ca = rs.getTimestamp("created_at");
        if (ca != null) p.setCreadoEn(ca.toLocalDateTime());
        Timestamp ua = rs.getTimestamp("updated_at");
        if (ua != null) p.setActualizadoEn(ua.toLocalDateTime());
        java.sql.Date fb = rs.getDate("fecha_baja");
        if (fb != null) p.setFechaBaja(fb.toLocalDate());
        p.setMotivoBaja(rs.getString("motivo_baja"));
        p.setEtiquetado(rs.getBoolean("etiquetado"));
        try {
            java.sql.Date pr = rs.getDate("proxima_revision");
            if (pr != null) p.setProximaRevision(pr.toLocalDate());
            p.setNotasMantenimiento(rs.getString("notas_mantenimiento"));
        } catch (SQLException ignored) {
            // Column may not exist yet (migration not run) — ignore gracefully
        }
        try {
            p.setTipoDestinoBaja(rs.getString("tipo_destino_baja"));
            p.setDictamenBaja(rs.getString("dictamen_baja"));
            p.setNumeroActaBaja(rs.getString("numero_acta_baja"));
            java.sql.Date fd = rs.getDate("fecha_dictamen");
            if (fd != null) p.setFechaDictamen(fd.toLocalDate());
        } catch (SQLException ignored) {
            // Columns may not exist yet (migration not run) — ignore gracefully
        }
        try {
            p.setEstadoFisico(rs.getString("estado_fisico"));
            p.setNumeroFactura(rs.getString("numero_factura"));
        } catch (SQLException ignored) {
            // Columns may not exist yet (migration not run) — ignore gracefully
        }
        try {
            p.setClaveArmonizada(rs.getString("clave_armonizada"));
            p.setColor(rs.getString("color"));
            p.setNoMotor(rs.getString("no_motor"));
            p.setTipoBien(rs.getString("tipo_bien"));
            p.setNoTarjetaCirculacion(rs.getString("no_tarjeta_circulacion"));
            p.setNoPolizaSeguro(rs.getString("no_poliza_seguro"));
        } catch (SQLException ignored) {
            // Columns added in V19 — ignore gracefully on older schemas
        }
        try {
            p.setCilindraje(rs.getString("cilindraje"));
        } catch (SQLException ignored) {
            // Column added in V37 — ignore gracefully on older schemas
        }
        try {
            p.setClaveSiacor(rs.getString("clave_siacor"));
        } catch (SQLException ignored) {
            // Column added in V40 — ignore gracefully on older schemas
        }
        try {
            p.setFolioFiscal(rs.getString("folio_fiscal"));
        } catch (SQLException ignored) {
            // Column added in V33 — ignore gracefully on older schemas
        }
        try {
            java.sql.Date bd = rs.getDate("baja_definitiva_fecha");
            if (bd != null) p.setBajaDefinitivaFecha(bd.toLocalDate());
            p.setBajaDefinitivaDocumento(rs.getString("baja_definitiva_documento"));
            Timestamp rv = rs.getTimestamp("revisado_area_en");
            if (rv != null) p.setRevisadoAreaEn(rv.toLocalDateTime());
            p.setRevisadoAreaPor(rs.getString("revisado_area_por"));
            p.setRevisionAreaNota(rs.getString("revision_area_nota"));
        } catch (SQLException ignored) {
            // Columns added in V34 — ignore gracefully on older schemas
        }
        return p;
    }

    /** Returns the ordered list of photo URLs for a given product. */
    public List<String> findFotos(String productoId) throws SQLException {
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            // Demo/offline keep the list on the bien itself (Producto.fotosUrls,
            // saved with it); older rows only have the main photo.
            return local.findProductoById(productoId).map(p -> {
                if (!p.getFotosUrls().isEmpty()) return new ArrayList<>(p.getFotosUrls());
                List<String> una = new ArrayList<>();
                if (p.getFotoUrl() != null && !p.getFotoUrl().isBlank()) una.add(p.getFotoUrl());
                return una;
            }).orElseGet(ArrayList::new);
        }
        List<String> fotos = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT foto_url FROM product_fotos WHERE producto_id = ? ORDER BY orden")) {
            ps.setString(1, productoId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) fotos.add(rs.getString(1));
            }
        }
        return fotos;
    }

    /** Every photo of every bien, by bien: one query instead of one per bien (Fotos repetidas). */
    public Map<String, List<String>> todasLasFotos() throws SQLException {
        Map<String, List<String>> out = new LinkedHashMap<>();
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            for (Producto p : findAll()) {
                List<String> f = new ArrayList<>(p.getFotosUrls());
                if (f.isEmpty() && p.getFotoUrl() != null && !p.getFotoUrl().isBlank()) f.add(p.getFotoUrl());
                if (!f.isEmpty()) out.put(p.getId(), f);
            }
            return out;
        }
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT producto_id, foto_url FROM product_fotos ORDER BY producto_id, orden");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) out.computeIfAbsent(rs.getString(1), k -> new ArrayList<>()).add(rs.getString(2));
        }
        return out;
    }

    /** Replaces all photos for a product (deletes then re-inserts in order). */
    public void saveFotos(String productoId, List<String> fotos) throws SQLException {
        if (DatabaseConfig.getLocalDataStore() != null) return;
        try (Connection conn = DatabaseConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                saveFotosInTx(conn, productoId, fotos);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private static void saveFotosInTx(Connection conn, String productoId, List<String> fotos) throws SQLException {
        try (PreparedStatement del = conn.prepareStatement("DELETE FROM product_fotos WHERE producto_id = ?")) {
            del.setString(1, productoId);
            del.executeUpdate();
        }
        if (fotos == null || fotos.isEmpty()) return;
        try (PreparedStatement ins = conn.prepareStatement(
                "INSERT INTO product_fotos (id, producto_id, foto_url, orden) VALUES (?,?,?,?)")) {
            for (int i = 0; i < fotos.size(); i++) {
                ins.setString(1, UUID.randomUUID().toString());
                ins.setString(2, productoId);
                ins.setString(3, fotos.get(i));
                ins.setInt(4, i);
                ins.addBatch();
            }
            ins.executeBatch();
        }
    }

    /** Bienes of the caller's áreas whose proxima_revision is already past or
     *  falls within the next {@code diasAnticipacion} days — an overdue
     *  revision stays listed until it is done, like an expired garantía. */
    public List<Producto> findProximasRevisiones(int diasAnticipacion) throws SQLException {
        Set<String> accessible = SessionManager.getAccessibleAreas();
        LocalDate limite = LocalDate.now().plusDays(diasAnticipacion);
        LocalDataStore local = DatabaseConfig.getLocalDataStore();
        if (local != null) {
            return local.findAllProductos(accessible).stream()
                .filter(p -> !p.isDadoDeBaja() && p.getProximaRevision() != null
                    && !p.getProximaRevision().isAfter(limite))
                .sorted(Comparator.comparing(Producto::getProximaRevision))
                .toList();
        }
        StringBuilder sb = new StringBuilder(BASE_SELECT
            + " WHERE p.fecha_baja IS NULL"
            + "   AND p.proxima_revision IS NOT NULL"
            + "   AND p.proxima_revision <= ?");
        List<Object> params = new ArrayList<>();
        params.add(java.sql.Date.valueOf(limite));
        if (accessible != null) {
            sb.append(" AND p.area = ANY(?)");
            params.add(accessible.toArray(new String[0]));
        }
        sb.append(" ORDER BY p.proxima_revision");
        return queryDynamic(sb.toString(), params);
    }
}
