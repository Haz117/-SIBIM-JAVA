package com.sibim.service;

import at.favre.lib.crypto.bcrypt.BCrypt;
import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.LoginAttemptRepository;
import com.sibim.repository.UsuarioRepository;
import com.sibim.session.SessionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private MockedConstruction<AuditLogRepository> auditRepositoryConstruction;
    private MockedConstruction<LoginAttemptRepository> intentosConstruction;

    @BeforeEach
    void reset() {
        AuthAttemptStore.clearAll();
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
        auditRepositoryConstruction = mockConstruction(AuditLogRepository.class);
        // No database here: the shared (server-side) counter reports "not locked".
        intentosConstruction = mockConstruction(LoginAttemptRepository.class);
    }

    @AfterEach
    void cleanup() {
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
        auditRepositoryConstruction.close();
        intentosConstruction.close();
    }

    // ── Bloqueo compartido entre PCs ──────────────────────────────────────────

    @Test
    void login_bloqueadoEnElServidor_rechazaAunqueElContadorLocalEsteLimpio() throws Exception {
        intentosConstruction.close();
        String hash = BCrypt.withDefaults().hashToString(4, "buena".toCharArray());
        Usuario u = usuario(hash);
        try (MockedConstruction<LoginAttemptRepository> bloqueado = mockConstruction(LoginAttemptRepository.class,
                 (mock, ctx) -> when(mock.minutosBloqueo(anyString(), anyInt(), anyLong())).thenReturn(7L));
             MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                 (mock, ctx) -> when(mock.findByUsername("testuser")).thenReturn(Optional.of(u)))) {
            AuthService.AuthException ex = assertThrows(AuthService.AuthException.class,
                () -> new AuthService().login("testuser", "buena"));
            assertTrue(ex.getMessage().contains("7 minuto"), ex.getMessage());
        } finally {
            intentosConstruction = mockConstruction(LoginAttemptRepository.class);
        }
    }

    @Test
    void login_fallido_seRegistraTambienEnElServidor() throws Exception {
        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername(anyString())).thenReturn(Optional.empty()))) {
            assertThrows(AuthService.AuthException.class, () -> new AuthService().login("alguien", "x"));
            verify(intentosConstruction.constructed().get(0)).registrarFallo(eq("alguien"), anyLong());
        }
    }

    // ── Inputs nulos / vacíos ─────────────────────────────────────────────────

    @Test
    void login_usuarioNull_lanzaAuthException() {
        assertThrows(AuthService.AuthException.class,
            () -> new AuthService().login(null, "cualquier"));
    }

    @Test
    void login_usuarioBlank_lanzaAuthException() {
        assertThrows(AuthService.AuthException.class,
            () -> new AuthService().login("   ", "cualquier"));
    }

    @Test
    void login_passwordNull_lanzaAuthException() {
        assertThrows(AuthService.AuthException.class,
            () -> new AuthService().login("usuario", null));
    }

    @Test
    void login_passwordBlank_lanzaAuthException() {
        assertThrows(AuthService.AuthException.class,
            () -> new AuthService().login("usuario", ""));
    }

    // ── Usuario no existe ─────────────────────────────────────────────────────

    @Test
    void login_usuarioInexistente_lanzaAuthException() throws Exception {
        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername(anyString())).thenReturn(Optional.empty()))) {
            AuthService svc = new AuthService();
            AuthService.AuthException ex = assertThrows(AuthService.AuthException.class,
                () -> svc.login("nadie", "cualquier"));
            assertTrue(ex.getMessage().contains("incorrectos"));
        }
    }

    // ── Contraseña incorrecta ─────────────────────────────────────────────────

    @Test
    void login_contrasenhaIncorrecta_lanzaAuthException() throws Exception {
        // factor 4 para que el test sea rápido
        String hash = BCrypt.withDefaults().hashToString(4, "correcta".toCharArray());
        Usuario u = usuario(hash);

        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername("testuser")).thenReturn(Optional.of(u)))) {
            AuthService svc = new AuthService();
            AuthService.AuthException ex = assertThrows(AuthService.AuthException.class,
                () -> svc.login("testuser", "incorrecta"));
            assertTrue(ex.getMessage().contains("incorrectos"));
        }
    }

    // ── Login exitoso ─────────────────────────────────────────────────────────

    @Test
    void login_exitoso_devuelveUsuario() throws Exception {
        String hash = BCrypt.withDefaults().hashToString(4, "buena123".toCharArray());
        Usuario u = usuario(hash);

        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername("testuser")).thenReturn(Optional.of(u)))) {
            AuthService svc = new AuthService();
            AuthService.LoginResult result = svc.login("testuser", "buena123");
            assertEquals(u.getId(), result.user().getId());
            assertNotNull(SessionManager.getCurrentUser());
            assertEquals(u.getId(), SessionManager.getCurrentUser().getId());
        }
    }

    @Test
    void login_exitoso_setaSesion() throws Exception {
        String hash = BCrypt.withDefaults().hashToString(4, "pass".toCharArray());
        Usuario u = usuario(hash);

        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername("testuser")).thenReturn(Optional.of(u)))) {
            assertNull(SessionManager.getCurrentUser());
            new AuthService().login("testuser", "pass");
            assertNotNull(SessionManager.getCurrentUser());
        }
    }

    // ── Rate limiting ─────────────────────────────────────────────────────────

    @Test
    void login_5FallosSeguidos_el6toBloqueaConMensajeDeMinutos() throws Exception {
        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername(anyString())).thenReturn(Optional.empty()))) {
            AuthService svc = new AuthService();
            for (int i = 0; i < 5; i++) {
                assertThrows(AuthService.AuthException.class, () -> svc.login("victima", "mal"));
            }
            AuthService.AuthException lockout = assertThrows(AuthService.AuthException.class,
                () -> svc.login("victima", "cualquier"));
            assertTrue(lockout.getMessage().contains("minuto"),
                "El mensaje de bloqueo debe indicar cuántos minutos esperar");
        }
    }

    @Test
    void login_rateLimiting_noAfectaOtrosUsuarios() throws Exception {
        String hash = BCrypt.withDefaults().hashToString(4, "clave".toCharArray());
        Usuario otro = usuario(hash);
        otro.setUsername("otro");

        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> {
                    when(mock.findByUsername("victima")).thenReturn(Optional.empty());
                    when(mock.findByUsername("otro")).thenReturn(Optional.of(otro));
                })) {
            AuthService svc = new AuthService();
            // Bloquear "victima"
            for (int i = 0; i < 5; i++) {
                assertThrows(AuthService.AuthException.class, () -> svc.login("victima", "x"));
            }
            // "otro" usuario diferente — no debe estar bloqueado
            assertDoesNotThrow(() -> svc.login("otro", "clave"));
        }
    }

    @Test
    void login_exitoso_limpiContadorFallos() throws Exception {
        String hash = BCrypt.withDefaults().hashToString(4, "buena".toCharArray());
        Usuario u = usuario(hash);

        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername(anyString()))
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.empty())
                    .thenReturn(Optional.of(u)))) {  // 4to intento exitoso
            AuthService svc = new AuthService();
            for (int i = 0; i < 3; i++) {
                assertThrows(AuthService.AuthException.class, () -> svc.login("user", "x"));
            }
            // Login exitoso limpia el contador
            assertDoesNotThrow(() -> svc.login("user", "buena"));
        }
    }

    // ── Sin internet con la app en modo online ────────────────────────────────

    @Test
    void login_seCaeLaConexion_entraOfflineConLaCredencialGuardada() throws Exception {
        String hash = BCrypt.withDefaults().hashToString(4, "buena".toCharArray());
        Usuario u = usuario(hash);
        u.setId("u-sin-red");
        u.setUsername("sinred");
        com.sibim.db.offline.OfflineStore.cacheUser(u);
        java.sql.SQLException sinRed = new java.sql.SQLTransientConnectionException(
            "HikariPool-1 - Connection is not available", new java.net.UnknownHostException("pooler.supabase.com"));
        intentosConstruction.close();
        try (MockedConstruction<LoginAttemptRepository> caido = mockConstruction(LoginAttemptRepository.class,
                 (mock, ctx) -> when(mock.minutosBloqueo(anyString(), anyInt(), anyLong())).thenThrow(sinRed));
             MockedConstruction<UsuarioRepository> repo = mockConstruction(UsuarioRepository.class)) {
            AuthService.LoginResult r = new AuthService().login("SinRed", "buena");
            assertEquals("u-sin-red", r.user().getId());
            assertTrue(DatabaseConfig.isOfflineMode(), "debe quedar en modo offline");
            verifyNoInteractions(repo.constructed().get(0));
            assertThrows(AuthService.AuthException.class, () -> new AuthService().login("sinred", "mala"));
        } finally {
            DatabaseConfig.setOfflineMode(false);
            intentosConstruction = mockConstruction(LoginAttemptRepository.class);
        }
    }

    // ── SIBIM abrió sin conexión (9-dic-2026: «a muchos les sale y no deja meter al sistema») ──

    /** Whoever never signed in on this PC isn't turned away while the server is back: one try now. */
    @Test
    void sinConexion_yNuncaEntroAqui_reintentaYEntraEnLinea() throws Exception {
        String hash = BCrypt.withDefaults().hashToString(4, "buena".toCharArray());
        // Another one each run: a successful login is cached in target/test-home, and without a
        // «clean» the next run found it there and had no need to connect (14-dic-2026).
        String nuevo = "nuevoaqui" + System.nanoTime();
        Usuario u = usuario(hash);
        u.setId("u-nuevo-aqui");
        u.setUsername(nuevo);
        UsuarioRepository repo = mock(UsuarioRepository.class);
        when(repo.findByUsername(nuevo)).thenReturn(Optional.of(u));
        int[] intentos = {0};
        DatabaseConfig.setOfflineMode(true);
        try {
            AuthService svc = new AuthService(repo, mock(AuditLogRepository.class), mock(LoginAttemptRepository.class), () -> {
                intentos[0]++;
                DatabaseConfig.setOfflineMode(false);
                return true;
            });
            assertEquals("u-nuevo-aqui", svc.login(nuevo.toUpperCase(), "buena").user().getId());
            assertEquals(1, intentos[0], "intentó conectarse una vez");
            assertFalse(DatabaseConfig.isOfflineMode(), "entró en línea");
        } finally {
            DatabaseConfig.setOfflineMode(false);
        }
    }

    /** Still no server: it says why, and that trying again in a moment may work. */
    @Test
    void sinConexion_yNoSeLogra_diceElMotivo() {
        DatabaseConfig.anotarFalla(new java.sql.SQLException("El intento de conexión falló.", "08001",
            new java.net.SocketTimeoutException("connect timed out")));
        DatabaseConfig.setOfflineMode(true);
        try {
            AuthService svc = new AuthService(mock(UsuarioRepository.class), mock(AuditLogRepository.class),
                mock(LoginAttemptRepository.class), () -> false);
            AuthService.AuthException ex = assertThrows(AuthService.AuthException.class, () -> svc.login("nadieaqui", "x"));
            assertTrue(ex.getMessage().startsWith("No hay conexión con el servidor: el servidor no respondió a tiempo"), ex.getMessage());
            assertTrue(ex.getMessage().contains("Vuelve a intentar en un momento"), ex.getMessage());
        } finally {
            DatabaseConfig.setOfflineMode(false);
        }
    }

    /** Someone known on this PC signs in offline at once, without waiting for the server. */
    @Test
    void sinConexion_conCredencialGuardada_entraSinEsperar() throws Exception {
        String hash = BCrypt.withDefaults().hashToString(4, "buena".toCharArray());
        Usuario u = usuario(hash);
        u.setId("u-conocido");
        u.setUsername("conocido");
        com.sibim.db.offline.OfflineStore.cacheUser(u);
        DatabaseConfig.setOfflineMode(true);
        try {
            AuthService svc = new AuthService(mock(UsuarioRepository.class), mock(AuditLogRepository.class),
                mock(LoginAttemptRepository.class), () -> { throw new AssertionError("no debía esperar al servidor"); });
            assertEquals("u-conocido", svc.login("conocido", "buena").user().getId());
        } finally {
            DatabaseConfig.setOfflineMode(false);
        }
    }

    @Test
    void elMotivo_dicePorQueNoSeConecto() {
        assertEquals("no se encuentra el servidor: revisa que esta computadora tenga internet",
            DatabaseConfig.anotarFalla(new RuntimeException("Failed to initialize pool",
                new java.sql.SQLException("x", new java.net.UnknownHostException("aws-0-us-east-1.pooler.supabase.com")))));
        assertTrue(DatabaseConfig.anotarFalla(new java.net.ConnectException("Connection refused: connect")).contains("firewall"));
        assertTrue(DatabaseConfig.anotarFalla(new java.net.ConnectException("Connection timed out: connect")).contains("no respondió a tiempo"));
        assertTrue(DatabaseConfig.anotarFalla(new java.sql.SQLException(
            "FATAL: Max client connections reached")).contains("ocupadas todas sus conexiones"));
        assertTrue(DatabaseConfig.anotarFalla(new java.sql.SQLException("x",
            new javax.net.ssl.SSLHandshakeException("PKIX path building failed"))).contains("fecha y la hora"));
        assertEquals(DatabaseConfig.motivoSinConexion(), DatabaseConfig.anotarFalla(new java.sql.SQLException("x",
            new javax.net.ssl.SSLHandshakeException("PKIX path building failed"))));
    }

    @Test
    void esFallaDeConexion_distingueRedDeErrorDelServidor() {
        assertTrue(AuthService.esFallaDeConexion(new java.sql.SQLException("x", "08001")));
        assertTrue(AuthService.esFallaDeConexion(new java.sql.SQLTransientConnectionException("timeout")));
        assertFalse(AuthService.esFallaDeConexion(new java.sql.SQLException("permission denied", "42501")));
        assertTrue(AuthService.esFallaDeConexion(new com.zaxxer.hikari.pool.HikariPool.PoolInitializationException(
            new java.sql.SQLException("El intento de conexión falló.", "08001"))));
    }

    // ── Modo Demo ─────────────────────────────────────────────────────────────

    @Test
    void login_modoDemo_passwordCorrecto_autenticaExitosamente() throws Exception {
        DatabaseConfig.setDemoMode(true);
        // superusuario/admin123456 está en DemoDataStore.DEMO_PASSWORDS
        Usuario u = new Usuario();
        u.setId("u-admin");
        u.setUsername("superusuario");
        u.setNombre("Administrador");
        u.setRol(com.sibim.model.enums.Rol.ADMIN);

        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername("superusuario")).thenReturn(Optional.of(u)))) {
            AuthService.LoginResult result = new AuthService().login("superusuario", "admin123456");
            assertEquals("u-admin", result.user().getId());
            assertNotNull(SessionManager.getCurrentUser());
        }
    }

    @Test
    void login_modoDemo_passwordIncorrecto_lanzaAuthException() throws Exception {
        DatabaseConfig.setDemoMode(true);
        Usuario u = new Usuario();
        u.setId("u-admin");
        u.setUsername("superusuario");
        u.setRol(com.sibim.model.enums.Rol.ADMIN);

        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername("superusuario")).thenReturn(Optional.of(u)))) {
            AuthService.AuthException ex = assertThrows(AuthService.AuthException.class,
                () -> new AuthService().login("superusuario", "incorrecta"));
            assertTrue(ex.getMessage().contains("incorrectos"));
        }
    }

    @Test
    void login_modoDemo_usuarioInexistente_lanzaAuthException() throws Exception {
        DatabaseConfig.setDemoMode(true);
        try (MockedConstruction<UsuarioRepository> ignored = mockConstruction(UsuarioRepository.class,
                (mock, ctx) -> when(mock.findByUsername(anyString())).thenReturn(Optional.empty()))) {
            assertThrows(AuthService.AuthException.class,
                () -> new AuthService().login("fantasma", "x"));
        }
    }

    // ── hashPassword ──────────────────────────────────────────────────────────

    @Test
    void hashPassword_produceBcryptValido() {
        String hash = new AuthService().hashPassword("mi_clave_segura");
        assertTrue(hash.startsWith("$2a$"), "Debe ser formato BCrypt");
        assertTrue(BCrypt.verifyer().verify("mi_clave_segura".toCharArray(), hash).verified);
    }

    @Test
    void hashPassword_mismaClave_producesHashesDistintos() {
        AuthService svc = new AuthService();
        String h1 = svc.hashPassword("clave");
        String h2 = svc.hashPassword("clave");
        assertNotEquals(h1, h2, "BCrypt es salted — cada hash debe ser único");
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    private Usuario usuario(String hash) {
        Usuario u = new Usuario();
        u.setId("u-test");
        u.setUsername("testuser");
        u.setPasswordHash(hash);
        u.setNombre("Test User");
        u.setRol(Rol.ADMIN);
        return u;
    }
}
