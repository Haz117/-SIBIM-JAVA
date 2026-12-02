package com.sibim.repository;

import com.sibim.db.DatabaseConfig;
import com.sibim.db.offline.OfflineDocs;
import com.sibim.model.ActaEntregaRecepcion;
import com.sibim.session.SessionManager;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ActaRepository {

    private final FolioRepository folioRepo = new FolioRepository();

    public List<ActaEntregaRecepcion> findAll() throws SQLException {
        if (DatabaseConfig.isDemoMode()) return List.of();
        if (OfflineDocs.activo())
            return OfflineDocs.todos(OfflineDocs.ACTA, ActaEntregaRecepcion.class).stream()
                .sorted(java.util.Comparator.comparing(ActaEntregaRecepcion::getCreadoEn,
                    java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())))
                .toList();
        List<ActaEntregaRecepcion> list = new ArrayList<>();
        String sql = "SELECT * FROM actas_entrega_recepcion ORDER BY created_at DESC";
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        }
        OfflineDocs.guardarTodos(OfflineDocs.ACTA, list, ActaEntregaRecepcion::getId);
        return list;
    }

    public ActaEntregaRecepcion save(ActaEntregaRecepcion acta) throws SQLException {
        if (!SessionManager.isAdmin())
            throw new SecurityException("Solo el administrador puede generar actas de entrega-recepción");
        if (DatabaseConfig.isDemoMode())
            throw new IllegalStateException("Actas no disponibles en modo demo");
        if (acta.getId() == null) acta.setId(UUID.randomUUID().toString());
        com.sibim.model.Usuario u = SessionManager.getCurrentUser();
        if (u != null) {
            acta.setCreadoPorId(u.getId());
            acta.setCreadoPorNombre(u.getNombre());
        }
        if (OfflineDocs.activo()) {
            acta.setNumero(OfflineDocs.folioProvisional("AER", acta.getId()));
            acta.setCreadoEn(LocalDateTime.now());
            OfflineDocs.registrar(OfflineDocs.ACTA, "CREAR", acta.getId(), acta);
            return acta;
        }
        return saveOnline(acta);
    }

    /** Server write regardless of the offline flag (SyncService replays offline
     *  actas here); a provisional folio is replaced by the next real one. */
    public ActaEntregaRecepcion saveOnline(ActaEntregaRecepcion acta) throws SQLException {
        if (acta.getId() == null) acta.setId(UUID.randomUUID().toString());


        String sql = """
            INSERT INTO actas_entrega_recepcion
              (id, numero, admin_saliente, cargo_saliente, admin_entrante, cargo_entrante,
               fecha_entrega, observaciones, total_bienes, valor_total,
               creado_por_id, creado_por_nombre, alcance, area, motivo, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,NOW())
            """;
        String renglon = """
            INSERT INTO acta_items (id, acta_id, producto_id, orden, codigo, nombre, numero_serie, area,
                                    resguardante, resguardo, valor)
            VALUES (?,?,?,?,?,?,?,?,?,?,?)
            """;
        acta.setNumero(folioRepo.guardarConFolio("AER", acta.getNumero(), (conn, numero) -> {
          try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, acta.getId());
            ps.setString(2, numero);
            ps.setString(3, acta.getAdminSaliente());
            ps.setString(4, acta.getCargoSaliente());
            ps.setString(5, acta.getAdminEntrante());
            ps.setString(6, acta.getCargoEntrante());
            ps.setDate(7, Date.valueOf(acta.getFechaEntrega()));
            ps.setString(8, acta.getObservaciones());
            ps.setInt(9, acta.getTotalBienes());
            ps.setBigDecimal(10, acta.getValorTotal());
            ps.setString(11, acta.getCreadoPorId());
            ps.setString(12, acta.getCreadoPorNombre());
            ps.setString(13, acta.getAlcance());
            ps.setString(14, acta.getArea());
            ps.setString(15, acta.getMotivo());
            ps.executeUpdate();
          }
          // What was handed over, in the same transaction as the acta (V38).
          if (!acta.getItems().isEmpty()) {
            try (PreparedStatement ps = conn.prepareStatement(renglon)) {
              int orden = 0;
              for (com.sibim.model.ActaItem it : acta.getItems()) {
                if (it.getId() == null) it.setId(UUID.randomUUID().toString());
                it.setActaId(acta.getId());
                it.setOrden(++orden);
                ps.setString(1, it.getId());
                ps.setString(2, acta.getId());
                ps.setString(3, it.getProductoId());
                ps.setInt(4, orden);
                ps.setString(5, it.getCodigo());
                ps.setString(6, it.getNombre());
                ps.setString(7, it.getNumeroSerie());
                ps.setString(8, it.getArea());
                ps.setString(9, it.getResguardante());
                ps.setString(10, it.getResguardo());
                ps.setBigDecimal(11, it.getValor());
                ps.addBatch();
              }
              ps.executeBatch();
            }
          }
        }));
        acta.setCreadoEn(LocalDateTime.now());
        new AuditLogRepository().log("acta", acta.getId(), acta.getNumero(), "crear",
            "Acta de entrega-recepción " + acta.getNumero() + " · " + acta.deQue() + " · " + acta.getAdminSaliente()
                + " entrega a " + acta.getAdminEntrante() + " · " + acta.getTotalBienes() + " bienes"
                + (acta.getMotivo() != null && !acta.getMotivo().isBlank() ? " · " + acta.getMotivo() : ""));
        return acta;
    }

    /** What an acta handed over (V38); empty for one made before. */
    public List<com.sibim.model.ActaItem> findItems(String actaId) throws SQLException {
        if (DatabaseConfig.isDemoMode() || OfflineDocs.activo()) {
            return findAll().stream().filter(a -> a.getId().equals(actaId)).findFirst()
                .map(ActaEntregaRecepcion::getItems).orElse(List.of());
        }
        List<com.sibim.model.ActaItem> out = new ArrayList<>();
        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM acta_items WHERE acta_id = ? ORDER BY orden")) {
            ps.setString(1, actaId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    com.sibim.model.ActaItem it = new com.sibim.model.ActaItem();
                    it.setId(rs.getString("id"));
                    it.setActaId(actaId);
                    it.setProductoId(rs.getString("producto_id"));
                    it.setOrden(rs.getInt("orden"));
                    it.setCodigo(rs.getString("codigo"));
                    it.setNombre(rs.getString("nombre"));
                    it.setNumeroSerie(rs.getString("numero_serie"));
                    it.setArea(rs.getString("area"));
                    it.setResguardante(rs.getString("resguardante"));
                    it.setResguardo(rs.getString("resguardo"));
                    it.setValor(rs.getBigDecimal("valor"));
                    out.add(it);
                }
            }
        }
        return out;
    }

    public String nextNumero() throws SQLException {
        return folioRepo.next("AER");
    }

    private ActaEntregaRecepcion mapRow(ResultSet rs) throws SQLException {
        ActaEntregaRecepcion a = new ActaEntregaRecepcion();
        a.setId(rs.getString("id"));
        a.setNumero(rs.getString("numero"));
        a.setAdminSaliente(rs.getString("admin_saliente"));
        a.setCargoSaliente(rs.getString("cargo_saliente"));
        a.setAdminEntrante(rs.getString("admin_entrante"));
        a.setCargoEntrante(rs.getString("cargo_entrante"));
        Date fecha = rs.getDate("fecha_entrega");
        if (fecha != null) a.setFechaEntrega(fecha.toLocalDate());
        a.setObservaciones(rs.getString("observaciones"));
        a.setTotalBienes(rs.getInt("total_bienes"));
        BigDecimal vt = rs.getBigDecimal("valor_total");
        if (vt != null) a.setValorTotal(vt);
        a.setCreadoPorId(rs.getString("creado_por_id"));
        a.setCreadoPorNombre(rs.getString("creado_por_nombre"));
        Timestamp ts = rs.getTimestamp("created_at");
        if (ts != null) a.setCreadoEn(ts.toLocalDateTime());
        try {
            a.setAlcance(rs.getString("alcance"));
            a.setArea(rs.getString("area"));
            a.setMotivo(rs.getString("motivo"));
        } catch (SQLException antesDeV38) { /* the whole municipio */ }
        return a;
    }
}
