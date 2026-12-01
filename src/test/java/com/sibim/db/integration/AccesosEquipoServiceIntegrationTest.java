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
}
