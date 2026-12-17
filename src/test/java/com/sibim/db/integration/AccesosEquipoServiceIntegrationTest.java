package com.sibim.db.integration;

import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.service.AccesosEquipoService;
import com.sibim.session.SessionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Each online sign-in is noted per PC; the administrator sees who is missing. */
@org.junit.jupiter.api.TestInstance(org.junit.jupiter.api.TestInstance.Lifecycle.PER_CLASS)
class AccesosEquipoServiceIntegrationTest extends IntegrationTestBase {

    @AfterEach
    void salir() { SessionManager.logout(); }

    /** 1-dic-2026: «14:55» for who entered at 08:55. The column has the hour of the server's session (UTC
     *  in production); it is read as an instant, whatever that session's zone. */
    @Test
    void laHoraEsLaDeEstaPc_aunqueLaSesionDelServidorTengaOtraZona() throws Exception {
        try (java.sql.Connection c = dataSource.getConnection(); java.sql.Statement st = c.createStatement()) {
            st.execute("SET TIME ZONE 'Pacific/Kiritimati'");   // UTC+14: nobody's PC
            try {
                st.execute("INSERT INTO accesos_equipo (user_id, equipo, version) VALUES ('test-admin', 'PC-LEJANA', '1.0.0')");
                try (java.sql.ResultSet rs = st.executeQuery("SELECT ultimo_acceso AS crudo, "
                        + com.sibim.db.HoraServidor.instante("ultimo_acceso") + " AS hora FROM accesos_equipo WHERE equipo = 'PC-LEJANA'")) {
                    assertTrue(rs.next());
                    java.time.LocalDateTime ahora = java.time.LocalDateTime.now();
                    assertTrue(java.time.Duration.between(rs.getTimestamp("hora").toLocalDateTime(), ahora).abs().toMinutes() < 2);
                    assertTrue(java.time.Duration.between(rs.getTimestamp("crudo").toLocalDateTime(), ahora).abs().toMinutes() > 59,
                        "sin eso, horas de diferencia");
                }
            } finally {
                st.execute("RESET TIME ZONE");
            }
        }
    }

    @Test
    void anotaElEquipoYSoloElAdministradorLoConsulta() throws Exception {
        var servicio = new AccesosEquipoService();
        SessionManager.logout();
        assertThrows(SecurityException.class, servicio::porCuenta);

        Usuario admin = new Usuario();
        admin.setId("test-admin");
        admin.setNombre("Admin Test");
        admin.setRol(Rol.ADMIN);
        SessionManager.setCurrentUser(admin);

        // Its own account only: a splash left running by an earlier class can seed its admin too.
        var antes = servicio.porCuenta().stream().filter(c -> "admin-test".equals(c.username())).toList();
        assertEquals(1, antes.size());
        assertTrue(antes.get(0).equipos().isEmpty(), "nadie ha entrado todavía");

        servicio.registrar("test-admin");
        servicio.registrar("test-admin");   // el mismo equipo no se duplica
        var despues = servicio.porCuenta().stream().filter(c -> "admin-test".equals(c.username())).toList();
        assertEquals(1, despues.get(0).equipos().size());
        assertEquals(AccesosEquipoService.esteEquipo(), despues.get(0).equipos().get(0).nombre());
        assertNotNull(despues.get(0).equipos().get(0).ultimoAcceso());
    }

    /** 11-dic-2026: before changing Patrimonio's password, which connection each PC uses (V42). */
    @Test
    void anotaConQueConexionEntraElEquipo() throws Exception {
        entrarComoAdmin();
        var servicio = new AccesosEquipoService();
        servicio.registrar("test-admin");
        var equipo = servicio.porCuenta().stream().filter(c -> "admin-test".equals(c.username()))
            .findFirst().orElseThrow().equipos().get(0);
        assertEquals(com.sibim.db.ConexionDelEquipo.actual(), equipo.conexion());
    }

    /** A PC with 1.0.54 against a database that doesn't have V42 yet still notes its sign-in, and the
     *  window of equipos opens: the PC is «sin dato», not an error. */
    @Test
    void sinLaColumnaNueva_seguianotandoYSeConsulta() throws Exception {
        entrarComoAdmin();
        try (java.sql.Connection c = dataSource.getConnection(); java.sql.Statement st = c.createStatement()) {
            st.execute("DELETE FROM accesos_equipo");
            st.execute("ALTER TABLE accesos_equipo DROP COLUMN conexion");
        }
        try {
            var servicio = new AccesosEquipoService();
            servicio.registrar("test-admin");
            var equipos = servicio.porCuenta().stream().filter(c -> "admin-test".equals(c.username()))
                .findFirst().orElseThrow().equipos();
            assertEquals(1, equipos.size());
            assertNull(equipos.get(0).conexion());
        } finally {
            try (java.sql.Connection c = dataSource.getConnection(); java.sql.Statement st = c.createStatement()) {
                st.execute("ALTER TABLE accesos_equipo ADD COLUMN IF NOT EXISTS conexion TEXT");
            }
        }
    }

    /** 17-dic-2026: Patrimonio's two PCs entered with one administrator account, and the Auditoría said
     *  «Administrador del Sistema» for every change: on how many PCs an account was used lately. */
    @Test
    void enCuantosEquiposSeUsoLaCuenta_ultimamente() throws Exception {
        var servicio = new AccesosEquipoService();
        assertEquals(1, servicio.equiposRecientes("test-admin", 30), "solo esta");
        servicio.registrar("test-admin");
        assertEquals(1, servicio.equiposRecientes("test-admin", 30), "esta PC no se cuenta dos veces");
        try (java.sql.Connection c = dataSource.getConnection(); java.sql.Statement st = c.createStatement()) {
            st.execute("INSERT INTO accesos_equipo (user_id, equipo, version) VALUES ('test-admin', 'PC-PATRIMONIO-2', '1.0.70')");
            st.execute("INSERT INTO accesos_equipo (user_id, equipo, version, ultimo_acceso) "
                + "VALUES ('test-admin', 'PC-DE-HACE-UN-ANO', '1.0.1', NOW() - INTERVAL '365 days')");
        }
        assertEquals(2, servicio.equiposRecientes("test-admin", 30), "la de hace un año no");
        assertEquals(1, servicio.equiposRecientes("cuenta-sin-accesos", 30), "lo de otra cuenta no cuenta");
        assertEquals(1, servicio.equiposRecientes(null, 30));
    }

    private static void entrarComoAdmin() {
        Usuario admin = new Usuario();
        admin.setId("test-admin");
        admin.setNombre("Admin Test");
        admin.setRol(Rol.ADMIN);
        SessionManager.setCurrentUser(admin);
    }
}
