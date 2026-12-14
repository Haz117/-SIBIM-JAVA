package com.sibim.service;

import com.sibim.db.ConexionDelEquipo;
import com.sibim.db.ConexionDelEquipo.Tipo;
import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ConexionCompartidaRepository;
import com.sibim.repository.ConexionCompartidaRepository.Cifrada;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Patrimonio's connection, kept in the database for Patrimonio's other PCs.
 *
 * 14-dic-2026: «¿no sería más fácil hacer el instalador con la mejora para que todas funcionen?».
 * The installer can't carry it (every área's PC gets the same one, and with it anybody could erase
 * bienes or make themselves administrator), so it is kept encrypted with the password of each
 * administrator account (V44): when one signs in at a PC that has the áreas' connection, SIBIM
 * opens it with the password just typed and offers to put it on that PC. Nobody carries a USB, not
 * even after sibim_app's password is changed (DatabaseConfig falls back to the installer's).
 *
 * It asks first instead of doing it alone: an administrator also signs in now and then at an área's
 * PC, and leaving Patrimonio's connection there is what 1.0.54 took away.
 */
public final class ConexionCompartida {

    private static final Logger log = LoggerFactory.getLogger(ConexionCompartida.class);

    private static final int ITERACIONES = 600_000;   // OWASP, PBKDF2-HMAC-SHA256
    static final int LARGO_MINIMO = 10;

    private ConexionCompartida() {}

    // ── What this PC can share ───────────────────────────────────────────────

    /** Where the administration PC (which signs in as the owner) keeps Patrimonio's connection, next
     *  to its own .env, to renew it alone when an administrator's password changes. */
    public static Path copiaDeAdministracion() {
        return DatabaseConfig.archivoPropio().resolveSibling("conexion-patrimonio.env");
    }

    /** Patrimonio's connection as this PC has it, or null when it doesn't. */
    static String laDeEstaPc() {
        try {
            Path archivo = switch (ConexionDelEquipo.actual()) {
                case AREAS -> null;
                case PATRIMONIO -> DatabaseConfig.archivoPropio();
                case ADMINISTRACION -> copiaDeAdministracion();
            };
            if (archivo == null || !Files.isRegularFile(archivo)) return null;
            String texto = ConexionDelEquipo.soloLaConexion(archivo);
            return ConexionDelEquipo.porQueNoEsDePatrimonio(ConexionDelEquipo.leer(texto)) == null ? texto : null;
        } catch (IOException e) {
            log.warn("No se pudo leer la conexión de Patrimonio de esta PC: {}", e.getMessage());
            return null;
        }
    }

    /** Null when {@code contrasena} can protect the connection; otherwise why not, to follow «la
     *  contraseña de … ». Who reads the table can try passwords without anybody noticing. */
    public static String porQueNoSirve(String contrasena, String username) {
        if (contrasena == null || contrasena.length() < LARGO_MINIMO)
            return "es muy corta: necesita al menos " + LARGO_MINIMO + " caracteres";
        if (!contrasena.matches(".*\\p{L}.*") || !contrasena.matches(".*\\d.*"))
            return "necesita letras y números";
        String c = contrasena.toLowerCase(Locale.ROOT);
        for (String facil : List.of(username == null ? "" : username.toLowerCase(Locale.ROOT), "admin", "sibim",
                "123456", "password", "contrase", "ixmiquilpan", "patrimonio"))
            if (!facil.isBlank() && c.contains(facil)) return "es fácil de adivinar (lleva «" + facil + "»)";
        return null;
    }

    // ── Keeping it ───────────────────────────────────────────────────────────

    /** Encrypts {@code conexion} with {@code contrasena} for that account and keeps it. */
    public static void guardar(Usuario cuenta, String contrasena, String conexion) throws SQLException {
        new ConexionCompartidaRepository().guardar(cuenta.getId(), cifrar(contrasena, cuenta.getId(), conexion));
        new AuditLogRepository().log("configuracion", "conexion", "Conexión de Patrimonio", "actualizar",
            "Guardada (cifrada) para las PCs donde entre la cuenta " + cuenta.getUsername());
    }

    /** After signing in or changing a password: if this PC has Patrimonio's connection, the account's
     *  copy is made or renewed. Says what it did only in the log. True if it wrote. */
    static boolean ponerAlDia(Usuario cuenta, String contrasena) {
        try {
            if (cuenta == null || cuenta.getRol() != Rol.ADMIN || DatabaseConfig.isDemoMode() || DatabaseConfig.isOfflineMode())
                return false;
            String aqui = laDeEstaPc();
            if (aqui == null) return false;
            String no = porQueNoSirve(contrasena, cuenta.getUsername());
            if (no != null) {
                log.info("La conexión de Patrimonio no se guarda para la cuenta '{}': su contraseña {}", cuenta.getUsername(),
                    no.startsWith("es fácil") ? "es fácil de adivinar" : no);
                return false;
            }
            if (aqui.equals(abrir(cuenta.getId(), contrasena).orElse(null))) return false;
            guardar(cuenta, contrasena, aqui);
            return true;
        } catch (SQLException | RuntimeException e) {
            log.warn("No se pudo guardar la conexión de Patrimonio para las demás PCs: {}", e.getMessage());
            return false;
        }
    }

    /** The password of {@code cuenta} is now {@code nueva} (V44 already forgot the old copy). */
    public static void alCambiarContrasena(Usuario cuenta, String nueva) {
        if (cuenta == null || cuenta.getRol() != Rol.ADMIN) return;
        com.sibim.util.AppExecutor.submit(() -> { ponerAlDia(cuenta, nueva); });
    }

    // ── Giving it to a PC that has the áreas' ────────────────────────────────

    private record Pendiente(String userId, String conexion) {}
    private static volatile Pendiente pendiente;

    /** When an administrator signs in with the server in reach. Never stops them from entering. */
    static void alEntrar(Usuario cuenta, String contrasena) {
        pendiente = null;
        if (cuenta == null || cuenta.getRol() != Rol.ADMIN || DatabaseConfig.isDemoMode()) return;
        if (!DatabaseConfig.esConexionDeAreas()) {
            if (laDeEstaPc() != null) com.sibim.util.AppExecutor.submit(() -> { ponerAlDia(cuenta, contrasena); });
            return;
        }
        try {
            abrir(cuenta.getId(), contrasena).ifPresent(c -> pendiente = new Pendiente(cuenta.getId(), c));
        } catch (SQLException | RuntimeException e) {
            log.warn("No se pudo leer la conexión de Patrimonio guardada: {}", e.getMessage());
        }
    }

    /** True when {@link #ponerEnEstaPc} can give this PC Patrimonio's connection now. */
    public static boolean hayParaEstaPc(String userId) {
        Pendiente p = pendiente;
        return p != null && p.userId().equals(userId);
    }

    public static void olvidar() { pendiente = null; }

    /** Puts the connection opened on signing in on this PC and starts using it, without closing SIBIM. */
    public static void ponerEnEstaPc() throws IOException {
        Pendiente p = pendiente;
        if (p == null) throw new IllegalStateException("Vuelve a iniciar sesión e inténtalo otra vez.");
        ponerEnEstaPc(p.conexion());
        pendiente = null;
        new AuditLogRepository().log("configuracion", "conexion", AccesosEquipoService.esteEquipo(), "actualizar",
            "Esta PC pasó de la conexión de las áreas a la de Patrimonio");
        try {
            new AccesosEquipoService().registrar(p.userId());   // «Equipos por cuenta» says it right away
        } catch (SQLException e) {
            log.warn("No se pudo anotar la conexión nueva de este equipo: {}", e.getMessage());
        }
    }

    private static void ponerEnEstaPc(String conexion) throws IOException {
        var valores = ConexionDelEquipo.leer(conexion);
        String falla = ConexionDelEquipo.probar(valores);
        if (falla != null) throw new IllegalStateException("No entra con la conexión guardada: " + falla + ".");
        Path propio = DatabaseConfig.archivoPropio();
        Files.createDirectories(propio.getParent());
        Path temporal = Files.createTempFile(propio.getParent(), "conexion", ".nuevo");
        try {
            Files.writeString(temporal, conexion, StandardCharsets.UTF_8);
            ConexionDelEquipo.usarDePatrimonio(temporal, propio);
        } finally {
            Files.deleteIfExists(temporal);
        }
        DatabaseConfig.reabrir();
        log.info("Esta PC ya usa la conexión de Patrimonio");
    }

    /** The connection kept for that account, if there is one and {@code contrasena} opens it. */
    static Optional<String> abrir(String userId, String contrasena) throws SQLException {
        Optional<Cifrada> x;
        try {
            x = new ConexionCompartidaRepository().de(userId);
        } catch (SQLException e) {
            if ("42P01".equals(e.getSQLState())) return Optional.empty();   // a database still without V44
            throw e;
        }
        return x.map(c -> descifrar(contrasena, userId, c));
    }

    // ── AES-GCM with a key from the password ─────────────────────────────────

    static Cifrada cifrar(String contrasena, String userId, String texto) {
        try {
            SecureRandom azar = new SecureRandom();
            byte[] sal = new byte[16], nonce = new byte[12];
            azar.nextBytes(sal);
            azar.nextBytes(nonce);
            Cipher c = cipher(Cipher.ENCRYPT_MODE, contrasena, userId, sal, nonce, ITERACIONES);
            Base64.Encoder b = Base64.getEncoder();
            return new Cifrada(b.encodeToString(sal), b.encodeToString(nonce), ITERACIONES,
                b.encodeToString(c.doFinal(texto.getBytes(StandardCharsets.UTF_8))));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar la conexión en esta PC.", e);
        }
    }

    /** Null when the password isn't the one it was encrypted with, or the row was altered. */
    static String descifrar(String contrasena, String userId, Cifrada x) {
        try {
            Base64.Decoder b = Base64.getDecoder();
            Cipher c = cipher(Cipher.DECRYPT_MODE, contrasena, userId, b.decode(x.sal()), b.decode(x.nonce()), x.iteraciones());
            return new String(c.doFinal(b.decode(x.datos())), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            log.info("La conexión de Patrimonio guardada no se abre con la contraseña de esta cuenta");
            return null;
        }
    }

    private static Cipher cipher(int modo, String contrasena, String userId, byte[] sal, byte[] nonce, int iteraciones)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(contrasena.toCharArray(), sal, iteraciones, 256);
        byte[] llave;
        try { llave = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        finally { spec.clearPassword(); }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(modo, new SecretKeySpec(llave, "AES"), new GCMParameterSpec(128, nonce));
        c.updateAAD(("sibim-conexion-patrimonio|" + userId).getBytes(StandardCharsets.UTF_8));
        return c;
    }
}
