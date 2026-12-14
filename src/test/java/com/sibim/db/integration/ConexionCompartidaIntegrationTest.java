package com.sibim.db.integration;

import at.favre.lib.crypto.bcrypt.BCrypt;
import com.sibim.db.ConexionDelEquipo;
import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ConexionCompartidaRepository;
import com.sibim.repository.ProductoRepository;
import com.sibim.repository.UsuarioRepository;
import com.sibim.service.AuthService;
import com.sibim.service.ConexionCompartida;
import com.sibim.service.ProductoService;
import com.sibim.session.SessionManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

/** 14-dic-2026: a Patrimonio PC left with the áreas' connection by the installer gets Patrimonio's
 *  when an administrator signs in. The whole way, with the real files (the test's own %APPDATA%),
 *  the real sign-in and a PostgreSQL that does check passwords. */
class ConexionCompartidaIntegrationTest extends IntegrationTestBase {

    private static final String ADMIN = "u-super", CUENTA = "superusuario", CLAVE = "Jacaranda-47-azul";
    private static final String BIEN = "bien-conexion";

    @TempDir static Path instalador;
    private String servidor;
    private Usuario deLaSesion;

    @BeforeAll
    void permisosYContrasenas() throws Exception {
        assertTrue(DatabaseConfig.archivoPropio().toString().contains("test-appdata"), "nunca el .env de verdad");
        Path base = Path.of(System.getProperty("basedir", ".."));
        String cambia = "clave TEXT := 'CAMBIA-ESTA-CONTRASENA';";
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            servidor = c.getMetaData().getURL().replaceAll("\\?.*", "");
            st.execute(Files.readString(base.resolve("scripts/sql/rol_app_minimo.sql"), StandardCharsets.UTF_8)
                .replace(cambia, "clave TEXT := 'app-1';"));
            st.execute(Files.readString(base.resolve("scripts/sql/rol_areas.sql"), StandardCharsets.UTF_8)
                .replace(cambia, "clave TEXT := 'areas-1';"));
            // The embedded server lets anybody in: here both users need their password, as in Supabase.
            Path hba;
            try (ResultSet rs = st.executeQuery("SHOW hba_file")) { rs.next(); hba = Path.of(rs.getString(1)); }
            Files.writeString(hba, "host all sibim_app all scram-sha-256\nhost all sibim_areas all scram-sha-256\n"
                + Files.readString(hba));
            st.execute("SELECT pg_reload_conf()");
        }
        Files.writeString(instalador.resolve("sibim.env"), conexion("sibim_areas", "areas-1"));
        System.setProperty("sibim.config.dir", instalador.toString());
    }

    @AfterAll
    void quitarArchivos() throws Exception {
        System.clearProperty("sibim.config.dir");
        Files.deleteIfExists(DatabaseConfig.archivoPropio());
    }

    @BeforeEach
    void datos() throws Exception {
        deLaSesion = SessionManager.getCurrentUser();
        DatabaseConfig.setDataSourceForTest(dataSource);
        Files.deleteIfExists(DatabaseConfig.archivoPropio());
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("ALTER ROLE sibim_app PASSWORD 'app-1'");
            st.execute("INSERT INTO categories (id, nombre, color) VALUES ('cat-con', 'Mobiliario', '#3B82F6')");
            st.execute("INSERT INTO users (id, username, password, nombre, role, area) VALUES "
                + "('" + ADMIN + "', '" + CUENTA + "', '" + hash(CLAVE) + "', 'Administración', 'admin', NULL), "
                + "('u-dir', 'catastro', '" + hash("catastro-1") + "', 'Catastro', 'direccion', 'Dirección de Catastro')");
        }
        Producto p = new Producto();
        p.setId(BIEN);
        p.setNombre("Silla");
        p.setCodigo("DCAT/01");
        p.setCategoriaId("cat-con");
        p.setPrecioCompra(BigDecimal.valueOf(1000));
        p.setPrecioVenta(BigDecimal.valueOf(1000));
        p.setStockActual(1);
        p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.fromCodigo("pieza"));
        p.setArea("Dirección de Catastro");
        new ProductoRepository().saveOnline(p);
    }

    @AfterEach
    void volver() {
        ConexionCompartida.olvidar();
        SessionManager.setCurrentUser(deLaSesion);
        DatabaseConfig.setDataSourceForTest(dataSource);
    }

    private String conexion(String usuario, String clave) {
        return "DB_URL=" + servidor + "\nDB_USER=" + usuario + "\nDB_PASSWORD=" + clave + "\nDB_SSL_MODE=disable\nDB_MIGRATE=false\n";
    }

    private static String hash(String clave) { return BCrypt.withDefaults().hashToString(4, clave.toCharArray()); }

    private Usuario admin() throws SQLException { return new UsuarioRepository().findById(ADMIN).orElseThrow(); }

    /** SIBIM opens on a PC: from here on it connects with what the PC's files say. */
    private static void abrirSibim() { DatabaseConfig.setDataSourceForTest(null); }

    private static void ponerColor(String color) throws Exception {
        Producto p = new ProductoRepository().findById(BIEN).orElseThrow();
        p.setColor(color);
        new ProductoService().save(p);
    }

    private long contar(String sql) throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void alEntrarElAdministrador_laPcPasaALaConexionDePatrimonio_yYaGuarda() throws Exception {
        ConexionCompartida.guardar(admin(), CLAVE, conexion("sibim_app", "app-1"));

        abrirSibim();
        new AuthService().login(CUENTA, CLAVE);
        assertTrue(DatabaseConfig.esConexionDeAreas());
        assertEquals("42501", assertThrows(SQLException.class, () -> ponerColor("ROJO")).getSQLState());
        assertTrue(ConexionCompartida.hayParaEstaPc(ADMIN));
        assertFalse(Files.exists(DatabaseConfig.archivoPropio()), "no se pone sola: primero pregunta");

        ConexionCompartida.ponerEnEstaPc();
        assertFalse(DatabaseConfig.esConexionDeAreas());
        assertEquals(ConexionDelEquipo.Tipo.PATRIMONIO, ConexionDelEquipo.actual());
        ponerColor("ROJO");                                      // without closing SIBIM
        assertEquals(1, contar("SELECT count(*) FROM products WHERE id = '" + BIEN + "' AND color = 'ROJO'"));
        assertEquals(1, contar("SELECT count(*) FROM accesos_equipo WHERE user_id = '" + ADMIN + "' AND conexion = 'patrimonio'"));
        assertFalse(ConexionCompartida.hayParaEstaPc(ADMIN));

        DatabaseConfig.close();                                  // and the next time it opens
        ponerColor("AZUL");
        assertEquals(1, contar("SELECT count(*) FROM products WHERE id = '" + BIEN + "' AND color = 'AZUL'"));
        DatabaseConfig.close();
    }

    @Test
    void unaCuentaDeArea_noLaRecibe_yNadieLaPlantaDesdeUnaPcDeArea() throws Exception {
        ConexionCompartida.guardar(admin(), CLAVE, conexion("sibim_app", "app-1"));
        abrirSibim();
        new AuthService().login("catastro", "catastro-1");
        assertFalse(ConexionCompartida.hayParaEstaPc("u-dir"));
        assertThrows(IllegalStateException.class, ConexionCompartida::ponerEnEstaPc);
        try (Connection c = DatabaseConfig.getConnection(); Statement st = c.createStatement()) {
            for (String sql : java.util.List.of("UPDATE conexion_patrimonio SET datos = 'x'", "DELETE FROM conexion_patrimonio",
                    "INSERT INTO conexion_patrimonio VALUES ('u-dir', 'x', 'x', 1, 'x', NOW())")) {
                assertEquals("42501", assertThrows(SQLException.class, () -> st.execute(sql), sql).getSQLState(), sql);
            }
        }
        // V44's trigger must not get in the way of an área's password, changed with the áreas' user.
        new UsuarioRepository().completarCambioPassword("u-dir", hash("otra-clave-2"));
        DatabaseConfig.close();
        assertEquals(1, contar("SELECT count(*) FROM conexion_patrimonio"));
    }

    /** preparar-conexion.ps1 -RenovarPatrimonio: the PC's file is refused and it still gets in. */
    @Test
    void siCambiaLaContrasenaDeLaBase_laPcSigueEntrando_yRecibeLaNueva() throws Exception {
        Files.createDirectories(DatabaseConfig.archivoPropio().getParent());
        Files.writeString(DatabaseConfig.archivoPropio(), conexion("sibim_app", "app-1"));
        ConexionCompartida.guardar(admin(), CLAVE, conexion("sibim_app", "app-2"));
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("ALTER ROLE sibim_app PASSWORD 'app-2'");
        }
        abrirSibim();
        new AuthService().login(CUENTA, CLAVE);
        assertTrue(DatabaseConfig.esConexionDeAreas(), "la del instalador, mientras tanto");
        ConexionCompartida.ponerEnEstaPc();
        ponerColor("VERDE");
        assertEquals("app-2", ConexionDelEquipo.leer(DatabaseConfig.archivoPropio()).get("DB_PASSWORD"));
        DatabaseConfig.close();
    }

    /** A password changed at a PC of Patrimonio: the old one opens nothing, the new one does. */
    @Test
    void alCambiarLaContrasenaDelAdministrador_seVuelveAGuardarConLaNueva() throws Exception {
        Files.createDirectories(DatabaseConfig.archivoPropio().getParent());
        Files.writeString(DatabaseConfig.archivoPropio(), conexion("sibim_app", "app-1"));
        ConexionCompartida.guardar(admin(), CLAVE, conexion("sibim_app", "app-1"));
        abrirSibim();
        Usuario yo = new AuthService().login(CUENTA, CLAVE).user();
        String nueva = "Bugambilia-82-rosa";
        new UsuarioRepository().completarCambioPassword(ADMIN, hash(nueva));
        assertEquals(0, contar("SELECT count(*) FROM conexion_patrimonio"), "la contraseña de antes ya no abre nada");
        ConexionCompartida.alCambiarContrasena(yo, nueva);
        for (int i = 0; i < 100 && contar("SELECT count(*) FROM conexion_patrimonio") == 0; i++) Thread.sleep(100);
        DatabaseConfig.close();

        Files.delete(DatabaseConfig.archivoPropio());            // another PC, with the installer's
        abrirSibim();
        new AuthService().login(CUENTA, nueva);
        assertTrue(ConexionCompartida.hayParaEstaPc(ADMIN));
        DatabaseConfig.close();
    }

    @Test
    void quienDejaDeSerAdministrador_yaNoLaTiene() throws Exception {
        for (String cambio : java.util.List.of("role = 'secretario', area = 'Tesorería Municipal'", "activo = FALSE")) {
            ConexionCompartida.guardar(admin(), CLAVE, conexion("sibim_app", "app-1"));
            assertEquals(1, new ConexionCompartidaRepository().guardadas().size());
            try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
                st.execute("UPDATE users SET nombre = 'Otro nombre' WHERE id = '" + ADMIN + "'");
                assertEquals(1, contar("SELECT count(*) FROM conexion_patrimonio"));
                st.execute("UPDATE users SET " + cambio + " WHERE id = '" + ADMIN + "'");
                assertEquals(0, contar("SELECT count(*) FROM conexion_patrimonio"), cambio);
                st.execute("UPDATE users SET role = 'admin', area = NULL, activo = TRUE WHERE id = '" + ADMIN + "'");
            }
        }
        assertEquals(Rol.ADMIN, admin().getRol());
    }
}
