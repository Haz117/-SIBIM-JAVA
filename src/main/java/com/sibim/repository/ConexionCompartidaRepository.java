package com.sibim.repository;

import com.sibim.db.DatabaseConfig;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** conexion_patrimonio (V44): Patrimonio's connection, encrypted with each administrator's
 *  password. What is read and written here is already encrypted (ConexionCompartida). */
public class ConexionCompartidaRepository {

    /** All in Base64 but {@code iteraciones}. */
    public record Cifrada(String sal, String nonce, int iteraciones, String datos) {}

    public Optional<Cifrada> de(String userId) throws SQLException {
        try (Connection c = DatabaseConfig.getConnection();
             PreparedStatement ps = c.prepareStatement(
                 "SELECT sal, nonce, iteraciones, datos FROM conexion_patrimonio WHERE user_id = ?")) {
            ps.setString(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new Cifrada(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getString(4)))
                    : Optional.empty();
            }
        }
    }

    public void guardar(String userId, Cifrada x) throws SQLException {
        try (Connection c = DatabaseConfig.getConnection();
             PreparedStatement ps = c.prepareStatement(
                 "INSERT INTO conexion_patrimonio (user_id, sal, nonce, iteraciones, datos) VALUES (?, ?, ?, ?, ?) "
                 + "ON CONFLICT (user_id) DO UPDATE SET sal = EXCLUDED.sal, nonce = EXCLUDED.nonce, "
                 + "iteraciones = EXCLUDED.iteraciones, datos = EXCLUDED.datos, updated_at = NOW()")) {
            ps.setString(1, userId);
            ps.setString(2, x.sal());
            ps.setString(3, x.nonce());
            ps.setInt(4, x.iteraciones());
            ps.setString(5, x.datos());
            ps.executeUpdate();
        }
    }

    /** Which accounts have it, and since when. */
    public Map<String, LocalDateTime> guardadas() throws SQLException {
        Map<String, LocalDateTime> m = new HashMap<>();
        try (Connection c = DatabaseConfig.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT user_id, updated_at FROM conexion_patrimonio");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) m.put(rs.getString(1), rs.getTimestamp(2).toLocalDateTime());
        }
        return m;
    }
}
