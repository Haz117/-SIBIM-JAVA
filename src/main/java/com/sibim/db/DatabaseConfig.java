package com.sibim.db;

import com.sibim.db.offline.OfflineLocalDataStore;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.File;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class DatabaseConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConfig.class);
    // Read from the UI thread, the sync watcher and the background pool.
    private static volatile HikariDataSource dataSource;
    private static volatile boolean demoMode = false;
    private static volatile boolean offlineMode = false;

    private static final Set<String> STRONG_SSL = Set.of("require", "verify-ca", "verify-full");

    private DatabaseConfig() {}

    /** True demo mode: in-memory fictional data (DemoDataStore), reset on
     *  every restart. Only entered deliberately (DEMO_MODE=true in .env),
     *  for local development without a Postgres instance at all. */
    public static boolean isDemoMode() { return demoMode; }

    /** This PC connects with the áreas' database user (scripts/sql/rol_areas.sql),
     *  which can't make Patrimonio's changes: altas, movimientos, bajas, usuarios. */
    public static boolean esConexionDeAreas() {
        return !demoMode && setting("DB_USER", "").startsWith("sibim_areas");
    }

    public static void setDemoMode(boolean dm) {
        demoMode = dm;
        offlineMode = false;
    }

    /** Offline mode: the real Postgres was reachable at some point (or is
     *  expected to be) but isn't reachable right now — writes go to a local
     *  SQLite store (see com.sibim.db.offline) and queue for automatic sync
     *  once the connection comes back. This is what Main.java falls back to
     *  when DatabaseConfig.init() fails at startup, unless DEMO_MODE is set. */
    public static boolean isOfflineMode() { return offlineMode; }

    public static void setOfflineMode(boolean om) {
        offlineMode = om;
        demoMode = false;
    }

    /** Returns the active local data store, or null when running against live Postgres. */
    public static LocalDataStore getLocalDataStore() {
        if (isOfflineMode()) return new OfflineLocalDataStore();
        if (isDemoMode()) return new DemoLocalDataStore();
        return null;
    }

    public static synchronized void init() {
        if (dataSource != null) return;

        // Search for .env in the standard production location first
        // (%APPDATA%\SIBIM\ on Windows, ~/.sibim/ on other OS), then fall
        // back to the working directory for development.
        Dotenv dotenv = loadDotenv();

        CredencialesUrl url0 = separarCredenciales(getEnv(dotenv, "DB_URL", "jdbc:postgresql://localhost:5432/sibim"));
        String url      = url0.url();
        String user     = getEnv(dotenv, "DB_USER", url0.user() != null ? url0.user() : "postgres");
        String password = getEnv(dotenv, "DB_PASSWORD", url0.password() != null ? url0.password() : "");
        if (url0.user() != null || url0.password() != null) {
            log.warn("DB_URL trae user= o password= como parámetros; se ignoran y se usan DB_USER/DB_PASSWORD. "
                + "Quítalos del DB_URL del .env (el driver los prefería a DB_USER, así que cambiar DB_USER no "
                + "cambiaba el usuario con el que se conecta la app).");
        }
        servidor = direccionDe(url);
        boolean isRemote = isRemoteUrl(url);
        // Last line of defence behind the surefire sandbox (pom.xml): a test run
        // must never reach a remote database — one already restored a test
        // backup over production. sibim.test is only ever set by surefire.
        if (isRemote && Boolean.getBoolean("sibim.test")) {
            throw new IllegalStateException(
                "Los tests no pueden conectarse a una base de datos remota: " + url.replaceAll("password=[^&]*", "password=***"));
        }
        boolean bypass   = "true".equalsIgnoreCase(getEnv(dotenv, "DB_SSL_BYPASS", "false"));

        enforcePasswordPolicy(url, isRemote, password.isBlank(), bypass);

        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(user);
        config.setPassword(password);
        // Every PC of the municipality shares the Supabase pooler's connection
        // limit (they all connect as the same database user), so a PC nobody is
        // using holds none: connections close after 3 idle minutes and reopen
        // on the next click. At most 6 while working. DB_POOL_MAX and
        // DB_POOL_MIN_IDLE in the .env override both.
        int poolMax = Math.max(1, enteroEnv(dotenv, "DB_POOL_MAX", 6));
        config.setMaximumPoolSize(poolMax);
        config.setMinimumIdle(Math.max(0, Math.min(poolMax, enteroEnv(dotenv, "DB_POOL_MIN_IDLE", 0))));
        config.setConnectionTimeout(8_000);
        // 8 s gives enough time for VPN / remote DB connections to establish.
        config.setInitializationFailTimeout(8_000);
        config.setIdleTimeout(180_000);
        // The pooler drops connections left idle, which surfaced as "Failed to
        // validate connection … closed" and, on a bad moment, a false switch to
        // offline mode. Ping idle ones and renew them before that happens.
        config.setKeepaliveTime(120_000);
        config.setMaxLifetime(600_000);
        // PostgreSQL JDBC driver properties (pgjdbc)
        // The pooler's transaction mode (port 6543) hands every transaction a
        // different server connection, where a server-side prepared statement
        // from the previous one does not exist: never prepare there.
        config.addDataSourceProperty("prepareThreshold", url.contains(":6543/") ? "0" : "3");
        config.addDataSourceProperty("preparedStatementCacheQueries", "25");
        // connectTimeout: TCP connect itself (seconds). Without this, a dropped-packet
        // scenario (Supabase unreachable) blocks for the OS default (~2 min) regardless
        // of HikariCP's own initializationFailTimeout.
        config.addDataSourceProperty("connectTimeout", "8");
        config.addDataSourceProperty("socketTimeout", "30");
        config.addDataSourceProperty("tcpKeepAlive", "true");

        // Remote connections default to "require"; local connections to "prefer".
        String sslMode = resolveSslMode(getEnv(dotenv, "DB_SSL_MODE", null), isRemote);
        enforceSslPolicy(url, sslMode, isRemote, bypass);
        config.addDataSourceProperty("sslmode", sslMode);

        try {
            dataSource = new HikariDataSource(config);
            motivoSinConexion = null;
        } catch (RuntimeException e) {
            if (dejarElArchivoPropio(user, e)) {
                init();
                return;
            }
            anotarFalla(e);
            throw e;
        }
    }

    /** 14-dic-2026: this PC's own file is Patrimonio's and the server no longer takes its password
     *  (it was changed): SIBIM goes on with the installer's, the áreas', so an administrator can sign
     *  in and be given the new one (ConexionCompartida). Until then that file isn't read. */
    private static volatile boolean archivoPropioRechazado;

    private static boolean dejarElArchivoPropio(String user, Throwable e) {
        java.nio.file.Path instalada = archivoDelInstalador();
        if (archivoPropioRechazado || !claveRechazada(e)
                || ConexionDelEquipo.tipo(user) != ConexionDelEquipo.Tipo.PATRIMONIO
                || !ConexionDelEquipo.tieneArchivoPropio(archivoPropio())
                || instalada == null || !java.nio.file.Files.isRegularFile(instalada)) return false;
        log.warn("El servidor ya no acepta la conexión de Patrimonio de esta PC; se usa la del instalador");
        archivoPropioRechazado = true;
        return true;
    }

    private static boolean claveRechazada(Throwable e) {
        int i = 0;
        for (Throwable t = e; t != null && i < 20; t = t.getCause(), i++)
            if ((t instanceof SQLException s && "28P01".equals(s.getSQLState()))
                    || String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT).contains("password authentication failed"))
                return true;
        return false;
    }

    /** Starts using the connection this PC's file has now, without closing SIBIM. What was running
     *  on the previous one finishes there. If the new one doesn't open, the previous one stays. */
    public static synchronized void reabrir() {
        HikariDataSource antes = dataSource;
        boolean rechazado = archivoPropioRechazado;
        dataSource = null;
        archivoPropioRechazado = false;
        try {
            init();
        } catch (RuntimeException e) {
            dataSource = antes;
            archivoPropioRechazado = rechazado;
            throw e;
        }
        if (antes != null)
            java.util.concurrent.CompletableFuture
                .delayedExecutor(45, java.util.concurrent.TimeUnit.SECONDS).execute(antes::close);
    }

    /** Host and port of the server the .env names, for a bare knock on its door while offline
     *  (SyncService); null before init() or when the URL can't be read. */
    private static volatile java.net.InetSocketAddress servidor;

    public static java.net.InetSocketAddress direccionServidor() { return servidor; }

    static java.net.InetSocketAddress direccionDe(String jdbcUrl) {
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile("^jdbc:postgresql://(\\[[^\\]]+\\]|[^:/,?\\[]+)(?::(\\d+))?")
            .matcher(jdbcUrl == null ? "" : jdbcUrl);
        if (!m.find()) return null;
        String host = m.group(1).replace("[", "").replace("]", "");
        int port = m.group(2) != null ? Integer.parseInt(m.group(2)) : 5432;
        return java.net.InetSocketAddress.createUnresolved(host, port);
    }

    /** Why the last attempt to reach the server failed, in words for whoever is at the PC, or null.
     *  9-dic-2026: «a muchos les sale "No hay conexión" y no deja meter al sistema», and nothing on the
     *  screen nor in the log said whether it was the internet, a firewall or a full server. */
    private static volatile String motivoSinConexion;

    public static String motivoSinConexion() { return motivoSinConexion; }

    /** Notes why the server could not be reached and returns it in words. */
    public static String anotarFalla(Throwable e) {
        String m = describirFalla(e);
        motivoSinConexion = m;
        return m;
    }

    /** What failed, from the most telling exception of the chain (HikariCP wraps pgjdbc, which wraps
     *  the socket's), in the words of whoever is at the PC. */
    static String describirFalla(Throwable e) {
        java.util.List<Throwable> cadena = new java.util.ArrayList<>();
        for (Throwable t = e; t != null && !cadena.contains(t); t = t.getCause()) cadena.add(t);
        for (Throwable t : cadena) {
            String m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
            if (m.contains("max client") || m.contains("emaxconn") || m.contains("too many clients")
                    || m.contains("remaining connection slots") || m.contains("too many connections"))
                return "el servidor tiene ocupadas todas sus conexiones (las están usando otras computadoras)";
            if (m.contains("password authentication failed") || m.contains("tenant or user not found"))
                // 11-dic-2026: a Patrimonio PC after its password was changed gets the new file, not a reinstall.
                return "el servidor no aceptó la clave de conexión de esta computadora"
                    + (ConexionDelEquipo.tipo(setting("DB_USER", "")) == ConexionDelEquipo.Tipo.PATRIMONIO
                        ? " (si cambiaron la de Patrimonio: entra como administrador, Configuración › "
                          + "Conexión de esta PC, y elige el archivo nuevo)"
                        : " (hay que reinstalar SIBIM)");
        }
        for (Throwable t : cadena) {
            if (t instanceof java.net.UnknownHostException)
                return "no se encuentra el servidor: revisa que esta computadora tenga internet";
            if (t instanceof java.net.SocketTimeoutException
                    || (t instanceof java.net.ConnectException && String.valueOf(t.getMessage()).contains("timed out")))
                return "el servidor no respondió a tiempo: el internet está lento o algo en la red detiene la conexión";
            if (t instanceof java.net.ConnectException || t instanceof java.net.NoRouteToHostException)
                return "la red no dejó conectarse al servidor (puede ser el firewall o el antivirus)";
            if (t instanceof javax.net.ssl.SSLException)
                return "falló la conexión segura con el servidor: revisa la fecha y la hora de la computadora y el antivirus";
            if (t instanceof java.io.EOFException || (t instanceof java.net.SocketException
                    && String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT).contains("reset")))
                return "el servidor cortó la conexión al empezar (si les pasa a varias computadoras a la vez, puede estar lleno)";
        }
        String ultimo = null;
        for (Throwable t : cadena) if (t.getMessage() != null && !t.getMessage().isBlank()) ultimo = t.getMessage().trim();
        if (ultimo == null) return "error " + e.getClass().getSimpleName();
        return ultimo.length() > 160 ? ultimo.substring(0, 157) + "…" : ultimo;
    }

    /** The server didn't answer (or the network dropped it): not a mistake in the query or the
     *  data, so the same read may work a moment later or from this PC's copy. Seen on the PCs:
     *  «Connection is not available, request timed out» (2-dic, 8-dic) and «Read timed out» (9-dic). */
    public static boolean esFallaDeRed(Throwable e) {
        java.util.List<Throwable> cadena = new java.util.ArrayList<>();
        for (Throwable t = e; t != null && !cadena.contains(t); t = t.getCause()) cadena.add(t);
        for (Throwable t : cadena) {
            if (t instanceof java.sql.SQLTransientConnectionException
                    || t instanceof java.sql.SQLRecoverableException
                    || t instanceof java.net.SocketTimeoutException
                    || t instanceof java.net.ConnectException
                    || t instanceof java.net.NoRouteToHostException
                    || t instanceof java.net.UnknownHostException
                    || t instanceof java.io.EOFException
                    || t instanceof java.net.SocketException)
                return true;
            if (t instanceof SQLException s && s.getSQLState() != null && s.getSQLState().startsWith("08"))
                return true;
        }
        return false;
    }

    /** Set on the sync thread while it probes the server and replays queued
     *  changes: the only code that may try PostgreSQL while in offline mode. */
    private static final ThreadLocal<Boolean> SINCRONIZANDO = ThreadLocal.withInitial(() -> false);

    /** True on a thread that is replaying queued changes against the server. */
    public static boolean sincronizando() { return SINCRONIZANDO.get(); }

    public static final String SIN_CONEXION =
        "Sin conexión con el servidor: esta información no está disponible en modo offline.";

    /** Runs {@code tarea} with PostgreSQL reachable from this thread even in
     *  offline mode — for SyncService's reconnection probe and replay. */
    public static void comoSincronizacion(Runnable tarea) {
        boolean antes = SINCRONIZANDO.get();
        SINCRONIZANDO.set(true);
        try { tarea.run(); } finally { SINCRONIZANDO.set(antes); }
    }

    /** For features whose data exists only on the server (no demo or offline
     *  copy): refuses with a clear message instead of silently doing nothing.
     *  @param funcion what the user tried, e.g. "Guardar un resguardo de área" */
    public static void exigirServidor(String funcion) {
        if (demoMode) throw new IllegalStateException(funcion + " no está disponible en modo demo.");
        if (offlineMode) throw new IllegalStateException(funcion + " requiere conexión con el servidor.");
    }

    /** In offline mode this fails at once instead of making every screen wait
     *  for the pool's connection timeout (~8 s) on a server known to be down. */
    public static Connection getConnection() throws SQLException {
        if (offlineMode && !SINCRONIZANDO.get()) throw new SQLException(SIN_CONEXION, "08001");
        try {
            Connection c = getDataSource().getConnection();
            if (motivoSinConexion != null) motivoSinConexion = null;
            return c;
        } catch (SQLException e) {
            anotarFalla(e);
            throw e;
        }
    }

    public static DataSource getDataSource() {
        HikariDataSource ds = dataSource;
        if (ds == null) {
            init();
            ds = dataSource;
        }
        return ds;
    }

    /**
     * Replaces the active DataSource with the given one — used exclusively by
     * integration tests (IntegrationTestBase) to point the application at an
     * EmbeddedPostgres instance instead of the real DB configured in .env.
     * Never call this from production code.
     */
    public static void setDataSourceForTest(HikariDataSource ds) {
        dataSource = ds;
        demoMode = false;
        offlineMode = false;
    }

    /** Clears a test-owned datasource only if it is still the active one. */
    public static void clearDataSourceForTest(HikariDataSource ds) {
        if (dataSource != ds) return;
        if (dataSource != null && !dataSource.isClosed()) dataSource.close();
        dataSource = null;
    }

    public static void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
        dataSource = null;
    }

    record CredencialesUrl(String url, String user, String password) {}

    /** pgjdbc gives user=/password= query parameters in the URL precedence
     *  over the user and password the pool passes, so a DB_URL carrying the
     *  owner's credentials (as configurar-sibim.ps1 used to write it) kept
     *  the app connecting as the owner no matter what DB_USER said — and the
     *  password ended up in any log line that printed the URL. They're taken
     *  out of the URL; the caller only uses them when DB_USER/DB_PASSWORD
     *  are missing. */
    static CredencialesUrl separarCredenciales(String url) {
        int q = url.indexOf('?');
        if (q < 0) return new CredencialesUrl(url, null, null);
        String user = null, password = null;
        List<String> resto = new ArrayList<>();
        for (String par : url.substring(q + 1).split("&")) {
            if (par.isEmpty()) continue;
            String clave = par.contains("=") ? par.substring(0, par.indexOf('=')) : par;
            String valor = par.contains("=") ? par.substring(par.indexOf('=') + 1) : "";
            if (clave.equalsIgnoreCase("user")) user = URLDecoder.decode(valor, StandardCharsets.UTF_8);
            else if (clave.equalsIgnoreCase("password")) password = URLDecoder.decode(valor, StandardCharsets.UTF_8);
            else resto.add(par);
        }
        String base = url.substring(0, q);
        return new CredencialesUrl(resto.isEmpty() ? base : base + "?" + String.join("&", resto), user, password);
    }

    /** Decided by the host alone: "localhost" as a database name or in a
     *  parameter must not switch off the SSL and password rules. */
    static boolean isRemoteUrl(String url) {
        String resto = url.substring(url.indexOf("//") >= 0 ? url.indexOf("//") + 2 : 0);
        String autoridad = resto.split("[/?]", 2)[0];
        if (autoridad.contains("@")) autoridad = autoridad.substring(autoridad.lastIndexOf('@') + 1);
        String host = autoridad.startsWith("[")
            ? autoridad.substring(1, Math.max(1, autoridad.indexOf(']')))
            : autoridad.split(":", 2)[0];
        return !host.equalsIgnoreCase("localhost") && !host.equals("127.0.0.1") && !host.equals("::1");
    }

    /** Returns the explicit sslMode if set, or a safe default based on whether the host is remote. */
    static String resolveSslMode(String explicitMode, boolean isRemote) {
        if (explicitMode != null && !explicitMode.isBlank()) return explicitMode;
        return isRemote ? "require" : "prefer";
    }

    /**
     * Enforces a non-blank DB_PASSWORD for remote connections.
     * Remote + blank password + no bypass → throws (blocks startup): anyone who
     * reaches the host connects with no credential at all.
     * Remote + blank password + DB_SSL_BYPASS=true → warns and continues (dev escape hatch,
     * shared with enforceSslPolicy since both guard the same class of mistake).
     * Local connections only warn — a blank password there just means pg_hba.conf trusts
     * the client outright, which is a normal local-dev setup.
     */
    static void enforcePasswordPolicy(String url, boolean isRemote, boolean passwordBlank, boolean bypass) {
        if (!passwordBlank) return;
        if (!isRemote) {
            log.warn("DB_PASSWORD no está configurada (.env o variable de entorno) — "
                + "conectando sin contraseña. Solo seguro si pg_hba.conf usa 'trust'. "
                + "No dejes esto así en producción.");
            return;
        }
        String msg = "BLOQUEADO: conexión remota (" + url + ") sin DB_PASSWORD — "
            + "cualquiera que alcance el host se conecta sin credencial. Configura "
            + "DB_PASSWORD en el .env. Para desarrollo sin contraseña usa DB_SSL_BYPASS=true.";
        if (bypass) log.warn(msg);
        else throw new IllegalStateException(msg);
    }

    /**
     * Enforces SSL policy for remote connections.
     * Remote + weak SSL + no bypass → throws (blocks startup).
     * Remote + weak SSL + DB_SSL_BYPASS=true → warns and continues (dev escape hatch).
     * Local connections are not checked.
     */
    static void enforceSslPolicy(String url, String sslMode, boolean isRemote, boolean bypass) {
        if (!isRemote || STRONG_SSL.contains(sslMode.toLowerCase())) return;
        String msg = String.format(
            "BLOQUEADO: conexión remota (%s) con DB_SSL_MODE='%s' — las credenciales viajarían "
            + "sin cifrar. Agrega DB_SSL_MODE=require al .env. "
            + "Para desarrollo sin SSL usa DB_SSL_BYPASS=true.", url, sslMode);
        if (bypass) {
            log.warn(msg);
        } else {
            throw new IllegalStateException(msg);
        }
    }

    /** A setting from the same .env the connection uses (%APPDATA%\SIBIM\
     *  first, then the working directory), else the environment. Startup
     *  flags (DEMO_MODE, DB_MIGRATE, FLYWAY_AUTO_REPAIR) must come from here:
     *  reading only the working directory ignored them on installed PCs,
     *  whose .env lives in %APPDATA%\SIBIM\. */
    public static String setting(String key, String fallback) {
        return getEnv(loadDotenv(), key, fallback);
    }

    /** The .env this PC uses — see {@link #loadDotenv()} for the order. */
    public static Dotenv dotenv() {
        return loadDotenv();
    }

    /** File the installer ships next to the app (packaging/build-installer.ps1
     *  stages it; the launcher passes its folder as -Dsibim.config.dir), so a
     *  fresh install connects without anyone configuring anything. */
    static final String CONFIG_INSTALADA = "sibim.env";

    /** This PC's own connection file, %APPDATA%\SIBIM\.env (Windows) or ~/.sibim/.env: when it
     *  names a server it wins over the installer's (the admin PC's, a Patrimonio PC's). */
    public static java.nio.file.Path archivoPropio() {
        String appData = System.getenv("APPDATA");
        String prodDir = (appData != null && !appData.isBlank())
            ? appData + File.separator + "SIBIM"
            : System.getProperty("user.home") + File.separator + ".sibim";
        return java.nio.file.Path.of(prodDir, ".env");
    }

    /** The connection the installer ships next to the app, or null when SIBIM wasn't installed
     *  (development). */
    public static java.nio.file.Path archivoDelInstalador() {
        String instalada = System.getProperty("sibim.config.dir");
        return (instalada == null || instalada.isBlank()) ? null : java.nio.file.Path.of(instalada, CONFIG_INSTALADA);
    }

    private static Dotenv loadDotenv() {
        // 1. Production: %APPDATA%\SIBIM\.env  (Windows) or ~/.sibim/.env
        Dotenv candidate = Dotenv.configure().directory(archivoPropio().getParent().toString())
            .ignoreIfMissing().load();
        if (!archivoPropioRechazado && (candidate.get("DB_URL") != null || candidate.get("DB_PASSWORD") != null))
            return candidate;

        // 2. The configuration bundled with the installed app. A PC's own
        //    %APPDATA% file (above) still wins, e.g. the admin PC's.
        java.nio.file.Path instalada = archivoDelInstalador();
        if (instalada != null) {
            Dotenv bundled = Dotenv.configure().directory(instalada.getParent().toString()).filename(CONFIG_INSTALADA)
                .ignoreIfMissing().load();
            if (bundled.get("DB_URL") != null) return bundled;
        }

        // 3. Dev fallback: working directory / project root
        return Dotenv.configure().ignoreIfMissing().load();
    }

    private static int enteroEnv(Dotenv dotenv, String key, int fallback) {
        try {
            return Integer.parseInt(getEnv(dotenv, key, String.valueOf(fallback)).trim());
        } catch (NumberFormatException e) {
            log.warn("{} no es un número; se usa {}", key, fallback);
            return fallback;
        }
    }

    private static String getEnv(Dotenv dotenv, String key, String fallback) {
        String value = dotenv.get(key);
        if (value == null || value.isBlank()) value = System.getenv(key);
        return (value != null && !value.isBlank()) ? value : fallback;
    }
}
