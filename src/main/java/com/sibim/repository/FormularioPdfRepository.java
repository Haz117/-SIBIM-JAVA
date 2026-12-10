package com.sibim.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sibim.db.DatabaseConfig;
import com.sibim.model.FormularioPdf;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

/**
 * The forms to fill from SIBIM (formularios_pdf, V41). They live only on the server: every PC
 * fills them the same way. Without a connection there are none, and saving says so. Demo mode
 * keeps them in memory, so they can be shown and tried.
 */
public class FormularioPdfRepository {

    /** Largest PDF accepted: a form is a few hundred KB; a scanned one, a few MB. */
    public static final int MAX_BYTES = 10 * 1024 * 1024;

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, FormularioPdf> DEMO = Collections.synchronizedMap(new LinkedHashMap<>());

    /** Every form, by name, without its PDF (read it with {@link #archivo}). */
    public List<FormularioPdf> findAll() throws SQLException {
        if (DatabaseConfig.isDemoMode()) {
            synchronized (DEMO) {
                return DEMO.values().stream().map(FormularioPdfRepository::sinArchivo)
                    .sorted(Comparator.comparing(f -> f.getNombre().toLowerCase())).toList();
            }
        }
        if (DatabaseConfig.isOfflineMode()) return List.of();
        String sql = "SELECT id, nombre, archivo_nombre, campos, creado_por, updated_at FROM formularios_pdf ORDER BY LOWER(nombre)";
        List<FormularioPdf> out = new ArrayList<>();
        try (Connection c = DatabaseConfig.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                FormularioPdf f = new FormularioPdf();
                f.setId(rs.getString("id"));
                f.setNombre(rs.getString("nombre"));
                f.setArchivoNombre(rs.getString("archivo_nombre"));
                f.setCampos(leerCampos(rs.getString("campos")));
                f.setCreadoPor(rs.getString("creado_por"));
                Timestamp t = rs.getTimestamp("updated_at");
                f.setActualizado(t != null ? t.toLocalDateTime() : null);
                out.add(f);
            }
        }
        return out;
    }

    /** The PDF of form {@code id} as it was uploaded. */
    public byte[] archivo(String id) throws SQLException {
        if (DatabaseConfig.isDemoMode()) {
            FormularioPdf f = DEMO.get(id);
            if (f == null) throw new SQLException("Ese formulario ya no está");
            return f.getArchivo();
        }
        DatabaseConfig.exigirServidor("Llenar un formulario PDF");
        try (Connection c = DatabaseConfig.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT archivo FROM formularios_pdf WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Ese formulario ya no está: otra computadora lo quitó");
                return rs.getBytes(1);
            }
        }
    }

    /** A new one (with its PDF) or the name and campos of one already there. */
    public FormularioPdf save(FormularioPdf f) throws SQLException {
        boolean nuevo = f.getId() == null;
        if (nuevo) {
            if (f.getArchivo() == null || f.getArchivo().length == 0) throw new SQLException("Falta el PDF del formulario");
            f.setId(UUID.randomUUID().toString());
        }
        f.setActualizado(LocalDateTime.now());
        if (DatabaseConfig.isDemoMode()) {
            FormularioPdf antes = DEMO.get(f.getId());
            FormularioPdf copia = sinArchivo(f);
            copia.setArchivo(f.getArchivo() != null ? f.getArchivo() : antes != null ? antes.getArchivo() : null);
            DEMO.put(f.getId(), copia);
            return f;
        }
        DatabaseConfig.exigirServidor("Guardar un formulario PDF");
        String campos = escribirCampos(f.getCampos());
        try (Connection c = DatabaseConfig.getConnection()) {
            if (nuevo) {
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO formularios_pdf (id, nombre, archivo_nombre, archivo, campos, creado_por) VALUES (?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, f.getId());
                    ps.setString(2, f.getNombre());
                    ps.setString(3, f.getArchivoNombre());
                    ps.setBytes(4, f.getArchivo());
                    ps.setString(5, campos);
                    ps.setString(6, f.getCreadoPor());
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE formularios_pdf SET nombre = ?, campos = ?, updated_at = NOW() WHERE id = ?")) {
                    ps.setString(1, f.getNombre());
                    ps.setString(2, campos);
                    ps.setString(3, f.getId());
                    if (ps.executeUpdate() == 0) throw new SQLException("Ese formulario ya no está: otra computadora lo quitó");
                }
            }
        }
        return f;
    }

    public void delete(String id) throws SQLException {
        if (DatabaseConfig.isDemoMode()) { DEMO.remove(id); return; }
        DatabaseConfig.exigirServidor("Quitar un formulario PDF");
        try (Connection c = DatabaseConfig.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM formularios_pdf WHERE id = ?")) {
            ps.setString(1, id);
            ps.executeUpdate();
        }
    }

    /** Whether another form is called {@code nombre} (case and spaces aside). */
    public boolean existeNombre(String nombre, String salvoId) throws SQLException {
        String n = nombre.trim().replaceAll("\\s+", " ").toLowerCase();
        return findAll().stream().anyMatch(f -> !Objects.equals(f.getId(), salvoId)
            && f.getNombre().trim().replaceAll("\\s+", " ").toLowerCase().equals(n));
    }

    /** Demo mode starts over with none. */
    public static void reiniciarDemo() { DEMO.clear(); }

    private static FormularioPdf sinArchivo(FormularioPdf f) {
        FormularioPdf c = new FormularioPdf();
        c.setId(f.getId()); c.setNombre(f.getNombre()); c.setArchivoNombre(f.getArchivoNombre());
        c.setCampos(f.getCampos()); c.setCreadoPor(f.getCreadoPor()); c.setActualizado(f.getActualizado());
        return c;
    }

    static Map<String, String> leerCampos(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return JSON.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    static String escribirCampos(Map<String, String> campos) throws SQLException {
        try {
            return JSON.writeValueAsString(campos != null ? campos : Map.of());
        } catch (Exception e) {
            throw new SQLException("No se pudo guardar qué lleva cada campo: " + e.getMessage(), e);
        }
    }
}
