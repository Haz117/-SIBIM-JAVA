package com.sibim.db;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Which database user this PC connects with, and changing it from inside SIBIM.
 *
 * 11-dic-2026: «haz el 1». The installer carries a connection file (sibim.env) that anybody at an
 * área's PC can open; with sibim_app's password in it, they could make themselves administrator or
 * erase bienes outside SIBIM. The installer now carries the áreas' user (sibim_areas, see
 * scripts/sql/rol_areas.sql), and each Patrimonio PC gets sibim_app from a file carried on a USB
 * (packaging/conexion-patrimonio.env) — here, without PowerShell: Configuración › Conexión de esta PC.
 * The PC's own file (%APPDATA%\SIBIM\.env) wins over the installer's (DatabaseConfig#loadDotenv).
 */
public final class ConexionDelEquipo {

    private ConexionDelEquipo() {}

    public enum Tipo {
        AREAS("areas", "Conexión de las áreas"),
        PATRIMONIO("patrimonio", "Conexión de Patrimonio"),
        ADMINISTRACION("administracion", "Conexión de administración");

        private final String clave;
        private final String texto;

        Tipo(String clave, String texto) { this.clave = clave; this.texto = texto; }

        /** As kept in accesos_equipo.conexion (V42). */
        public String clave() { return clave; }
        public String texto() { return texto; }

        /** The type a value of accesos_equipo.conexion names, or null (a PC before 1.0.54). */
        public static Tipo deClave(String clave) {
            if (clave == null) return null;
            for (Tipo t : values()) if (t.clave.equalsIgnoreCase(clave.trim())) return t;
            return null;
        }
    }

    /** From DB_USER: «sibim_areas.<proyecto>», «sibim_app.<proyecto>»; anything else (postgres) is
     *  the administration PC's, the one that applies the database's changes. */
    public static Tipo tipo(String dbUser) {
        String u = dbUser == null ? "" : dbUser.trim().toLowerCase(Locale.ROOT);
        if (u.startsWith("sibim_areas")) return Tipo.AREAS;
        if (u.startsWith("sibim_app")) return Tipo.PATRIMONIO;
        return Tipo.ADMINISTRACION;
    }

    /** The connection this PC uses now. */
    public static Tipo actual() {
        return tipo(DatabaseConfig.setting("DB_USER", ""));
    }

    /** True when {@code propio} names a server, so it is the one this PC uses (same rule as
     *  DatabaseConfig#loadDotenv). */
    public static boolean tieneArchivoPropio(Path propio) {
        if (propio == null || !Files.isRegularFile(propio)) return false;
        try {
            Map<String, String> v = leer(propio);
            return !vacio(v.get("DB_URL")) || !vacio(v.get("DB_PASSWORD"));
        } catch (IOException e) {
            return false;
        }
    }

    /** KEY=VALUE lines of a connection file; comments and blank lines are skipped. */
    public static Map<String, String> leer(Path archivo) throws IOException {
        return leer(Files.readString(archivo, StandardCharsets.UTF_8));
    }

    /** The lines of a connection file that are the connection, as they were written: without
     *  comments nor settings of that PC alone (DB_POOL_MAX…), which other PCs don't want. */
    public static String soloLaConexion(Path archivo) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String linea : Files.readString(archivo, StandardCharsets.UTF_8).lines().toList()) {
            String l = linea.strip();
            if (!l.isEmpty() && l.charAt(0) == '\uFEFF') l = l.substring(1).strip();
            int igual = l.indexOf('=');
            if (igual > 0 && DE_LA_CONEXION.contains(l.substring(0, igual).strip())) sb.append(l).append('\n');
        }
        return sb.toString();
    }

    private static final java.util.Set<String> DE_LA_CONEXION = java.util.Set.of("DB_URL", "DB_USER", "DB_PASSWORD",
        "DB_SSL_MODE", "DB_MIGRATE", "SUPABASE_URL", "SUPABASE_ANON_KEY");

    public static Map<String, String> leer(String texto) {
        Map<String, String> valores = new LinkedHashMap<>();
        for (String linea : texto.lines().toList()) {
            String l = linea.strip();
            if (!l.isEmpty() && l.charAt(0) == '﻿') l = l.substring(1).strip();
            if (l.isEmpty() || l.startsWith("#")) continue;
            int igual = l.indexOf('=');
            if (igual <= 0) continue;
            String clave = l.substring(0, igual).strip();
            String valor = l.substring(igual + 1).strip();
            if (valor.length() >= 2 && (valor.startsWith("\"") && valor.endsWith("\"")
                    || valor.startsWith("'") && valor.endsWith("'")))
                valor = valor.substring(1, valor.length() - 1);
            valores.put(clave, valor);
        }
        return valores;
    }

    /** Null when {@code v} is Patrimonio's connection; otherwise what is wrong with it, to follow
     *  «Ese archivo …». */
    public static String porQueNoEsDePatrimonio(Map<String, String> v) {
        String url = v.get("DB_URL");
        if (vacio(url) || !url.startsWith("jdbc:postgresql://"))
            return "no es una conexión de SIBIM (no trae DB_URL con el servidor)";
        return switch (tipo(v.get("DB_USER"))) {
            case AREAS -> "es la conexión de las áreas, la misma que ya trae el instalador";
            case ADMINISTRACION -> "es la conexión de administración: esa solo va en la PC que aplica "
                + "los cambios de la base";
            case PATRIMONIO -> vacio(v.get("DB_PASSWORD")) ? "no trae la contraseña (DB_PASSWORD)" : null;
        };
    }

    /** Null when the connection in {@code v} gets in; otherwise why not, in words. */
    public static String probar(Map<String, String> v) {
        Properties p = new Properties();
        p.setProperty("user", v.getOrDefault("DB_USER", ""));
        p.setProperty("password", v.getOrDefault("DB_PASSWORD", ""));
        String ssl = v.get("DB_SSL_MODE");
        p.setProperty("sslmode", vacio(ssl) ? "require" : ssl);
        p.setProperty("connectTimeout", "10");
        p.setProperty("socketTimeout", "20");
        p.setProperty("loginTimeout", "20");
        p.setProperty("ApplicationName", "SIBIM (comprobar conexion)");
        try (Connection c = DriverManager.getConnection(v.get("DB_URL"), p);
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT current_user")) {
            return rs.next() ? null : "el servidor no contestó";
        } catch (SQLException e) {
            for (Throwable t = e; t != null; t = t.getCause()) {
                String m = String.valueOf(t.getMessage()).toLowerCase(Locale.ROOT);
                if (m.contains("password authentication failed") || m.contains("tenant or user not found"))
                    return "el servidor no aceptó la contraseña de ese archivo (¿es el más reciente?)";
            }
            return DatabaseConfig.describirFalla(e);
        }
    }

    /** Makes this PC use Patrimonio's connection, copied from {@code origen} to {@code propio}.
     *  Refused for a file that isn't Patrimonio's and on the administration PC. */
    public static void usarDePatrimonio(Path origen, Path propio) throws IOException {
        String no = porQueNoEsDePatrimonio(leer(origen));
        if (no != null) throw new IllegalArgumentException("Ese archivo " + no + ".");
        if (tieneArchivoPropio(propio) && tipo(leer(propio).get("DB_USER")) == Tipo.ADMINISTRACION)
            throw new IllegalStateException("Esta es la PC de administración: su conexión no se cambia aquí.");
        Files.createDirectories(propio.getParent());
        Path temporal = Files.createTempFile(propio.getParent(), ".env", ".nuevo");
        try {
            Files.copy(origen, temporal, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(temporal, propio, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temporal, propio, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporal);
        }
    }

    /** Back to the installer's connection: removes this PC's own file, only when it is
     *  Patrimonio's (an área's PC that was given it by mistake). */
    public static void volverAlDelInstalador(Path propio, Path delInstalador) throws IOException {
        if (delInstalador == null || !Files.isRegularFile(delInstalador))
            throw new IllegalStateException("Esta copia de SIBIM no trae la conexión del instalador.");
        if (!tieneArchivoPropio(propio))
            throw new IllegalStateException("Esta PC ya usa la conexión del instalador.");
        if (tipo(leer(propio).get("DB_USER")) != Tipo.PATRIMONIO)
            throw new IllegalStateException("Solo se quita la conexión de Patrimonio.");
        Files.delete(propio);
    }

    private static boolean vacio(String s) { return s == null || s.isBlank(); }
}
