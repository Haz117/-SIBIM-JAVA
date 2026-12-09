package com.sibim.controller;

import com.sibim.MainApp;
import com.sibim.db.DatabaseConfig;
import com.sibim.db.MigrationRunner;
import com.sibim.db.offline.OfflineStore;
import com.sibim.db.offline.SyncService;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.util.AnimationUtils;
import java.io.File;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.UpdateChecker;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

public class SplashController {

    private static final Logger log = LoggerFactory.getLogger(SplashController.class);

    @FXML private StackPane splashRoot;
    @FXML private VBox splashContent;
    @FXML private StackPane markWrap;
    @FXML private Region logoPulse;
    @FXML private Region logoPulse2;
    @FXML private Region splashSep;
    @FXML private StackPane logoBadge;
    @FXML private HBox titulo;
    @FXML private Label lblSubtitle;
    @FXML private Label lblOrg;
    @FXML private Label lblVersion;
    @FXML private VBox progressBox;
    @FXML private HBox pasos;
    @FXML private Label lblStatus;

    private static final double LOGO_SIZE = 68;

    private Timeline dotAnim;
    private final List<Animation> pulseAnims = new ArrayList<>();
    private boolean finishing     = false;
    private boolean animReady     = false;
    private boolean dbReady       = false;
    private boolean firstRunAdmin = false;
    /** Why startup fell back to offline when it wasn't just a missing connection. */
    private volatile String motivoOffline;

    /** Set once initDatabase() has fully finished (success or offline fallback),
     *  so the smoke test can wait for the db-init thread to settle before it
     *  resets the shared DatabaseConfig state. */
    private static volatile boolean dbInitFinished = false;
    static boolean isDbInitFinished() { return dbInitFinished; }

    // ── Los pasos: lo que de verdad va pasando ────────────────────────────────

    /** One of the three steps of the start: a circle that turns while it happens and is ticked when it did. */
    private static final class Paso {
        final HBox caja = new HBox(8);
        final Label texto;
        private final Circle aro = new Circle(8.5), lleno = new Circle(8.5);
        private final Arc gira = new Arc(0, 0, 8.5, 8.5, 90, 100);
        private final Group marca;
        private final Polyline palomita = new Polyline(-3.6, 0.4, -1, 3, 4, -2.6);
        private RotateTransition vuelta;

        Paso(String nombre) {
            texto = new Label(nombre);
            texto.getStyleClass().add("splash-paso");
            aro.setFill(Color.TRANSPARENT);
            aro.setStroke(Color.web("#E28FA6", 0.35));
            aro.setStrokeWidth(1.5);
            gira.setFill(Color.TRANSPARENT);
            gira.setStroke(Color.web("#E28FA6"));
            gira.setStrokeWidth(1.8);
            gira.setStrokeLineCap(StrokeLineCap.ROUND);
            gira.setVisible(false);
            lleno.setFill(Color.web("#B5304F"));
            palomita.setStroke(Color.WHITE);
            palomita.setStrokeWidth(1.8);
            palomita.setStrokeLineCap(StrokeLineCap.ROUND);
            palomita.setStrokeLineJoin(StrokeLineJoin.ROUND);
            palomita.setFill(Color.TRANSPARENT);
            marca = new Group(lleno, palomita);
            marca.setScaleX(0);
            marca.setScaleY(0);
            StackPane bola = new StackPane(aro, new Group(gira), marca);
            bola.setMinSize(19, 19);
            caja.getChildren().addAll(bola, texto);
            caja.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        }

        void empieza() {
            texto.getStyleClass().add("splash-paso-vivo");
            gira.setVisible(true);
            if (!AnimationUtils.isEnabled()) return;
            vuelta = new RotateTransition(Duration.millis(800), gira);
            vuelta.setByAngle(360);
            vuelta.setInterpolator(Interpolator.LINEAR);
            vuelta.setCycleCount(Animation.INDEFINITE);
            vuelta.play();
        }

        /** @param aviso it went on without it (no connection): amber, and it says so */
        void listo(String como, boolean aviso) {
            parar();
            gira.setVisible(false);
            if (como != null) texto.setText(como);
            if (!texto.getStyleClass().contains("splash-paso-vivo")) texto.getStyleClass().add("splash-paso-vivo");
            if (aviso) {
                lleno.setFill(Color.web("#B45309"));
                palomita.getPoints().setAll(0.0, -3.6, 0.0, 0.8, 0.0, 3.4, 0.0, 3.5);
            }
            ScaleTransition pop = new ScaleTransition(Duration.millis(260), marca);
            pop.setToX(1);
            pop.setToY(1);
            pop.setInterpolator(Interpolator.SPLINE(0.3, 0.9, 0.4, 1));
            AnimationUtils.reproducir(pop);
        }

        void parar() { if (vuelta != null) { vuelta.stop(); vuelta = null; } }
    }

    private final Paso conexion = new Paso("Conexión"), datos = new Paso("Datos"), listo = new Paso("Listo");
    private long inicio;

    /** Not before {@code ms} since it opened, so each thing is seen when its turn comes. */
    private void desde(int ms, Runnable que) {
        long falta = AnimationUtils.isEnabled() ? ms - (System.nanoTime() - inicio) / 1_000_000 : 0;
        if (falta <= 0) { que.run(); return; }
        PauseTransition p = new PauseTransition(Duration.millis(falta));
        p.setOnFinished(e -> que.run());
        p.play();
    }

    /**
     * Entrance (1-dic-2026: «el que se dibuja me encantó»): the box is drawn with a white line, it fills, a
     * light goes across it and «SIBIM» comes out letter by letter. Under it, the steps of the start, ticked
     * when each one really happened (they used to be four texts by the clock). It lasts what the drawing
     * does, 2 seconds, and goes on as soon as the database answers (it was 3.4 whatever happened).
     * With animations disabled everything simply shows at once.
     */
    @FXML
    public void initialize() {
        inicio = System.nanoTime();
        lblVersion.setText("v" + UpdateChecker.currentVersion());
        dbInitFinished = false;
        pasos.getChildren().setAll(conexion.caja, datos.caja, listo.caja);
        conexion.empieza();
        Thread.ofVirtual().name("db-init").start(this::initDatabase);

        FadeTransition rootFade = new FadeTransition(AnimationUtils.duracion(300), splashRoot);
        rootFade.setFromValue(0); rootFade.setToValue(1);
        rootFade.setInterpolator(Interpolator.EASE_OUT);
        rootFade.play();

        revealSpring(markWrap, 60);
        dibujarMarca();
        escribirTitulo();
        reveal(lblSubtitle,    1250, 8, 1);
        reveal(splashSep,      1150, 0, 1);
        reveal(progressBox,     350, 8, 1);
        reveal(lblOrg,          640, 0, 1);
        reveal(lblVersion,      640, 0, 1);

        desde(1500, this::startPulse);
        desde(2000, () -> {
            animReady = true;
            maybeTransition();
        });
        // Still waiting: the network is slow, and it says what for.
        desde(3500, () -> { if (!dbReady && !finishing) startDotAnimation(); });
    }

    /** 30 px, as the icon was. */
    private static final double ESCALA = 30 / 24.0;

    private void dibujarMarca() {
        SVGPath llena = com.sibim.util.MarcaSibim.llena(Color.WHITE);
        Group dibujo = new Group(llena);
        dibujo.setScaleX(ESCALA);
        dibujo.setScaleY(ESCALA);
        logoBadge.getChildren().setAll(dibujo);
        if (!AnimationUtils.isEnabled()) return;

        llena.setOpacity(0);
        Timeline linea = new Timeline();
        Group trazos = com.sibim.util.MarcaSibim.trazos(Color.WHITE, 0.75);
        com.sibim.util.MarcaSibim.dibuja(linea, trazos, 280, 800);
        dibujo.getChildren().add(trazos);
        linea.getKeyFrames().addAll(
            new KeyFrame(Duration.millis(1380), new KeyValue(llena.opacityProperty(), 0), new KeyValue(trazos.opacityProperty(), 1)),
            new KeyFrame(Duration.millis(1640), new KeyValue(llena.opacityProperty(), 1, Interpolator.EASE_OUT), new KeyValue(trazos.opacityProperty(), 0, Interpolator.EASE_IN)));

        // The light that goes across it when it is done.
        Rectangle brillo = new Rectangle(26, 110, new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.TRANSPARENT), new Stop(0.5, Color.rgb(255, 255, 255, 0.38)), new Stop(1, Color.TRANSPARENT)));
        brillo.setRotate(18);
        brillo.setTranslateX(-70);
        StackPane capa = new StackPane(brillo);
        capa.setMouseTransparent(true);
        capa.setMinSize(LOGO_SIZE, LOGO_SIZE);
        capa.setMaxSize(LOGO_SIZE, LOGO_SIZE);
        Rectangle recorte = new Rectangle(LOGO_SIZE, LOGO_SIZE);
        recorte.setArcWidth(36);
        recorte.setArcHeight(36);
        capa.setClip(recorte);
        logoBadge.getChildren().add(capa);
        linea.getKeyFrames().addAll(
            new KeyFrame(Duration.millis(1500), new KeyValue(brillo.translateXProperty(), -70)),
            new KeyFrame(Duration.millis(2150), new KeyValue(brillo.translateXProperty(), 70, Interpolator.EASE_BOTH)));
        linea.play();
    }

    /** «SIBIM», letter by letter. */
    private void escribirTitulo() {
        String s = "SIBIM";
        for (int i = 0; i < s.length(); i++) {
            Label l = new Label(s.substring(i, i + 1));
            l.getStyleClass().add("splash-title");
            titulo.getChildren().add(l);
            reveal(l, 850 + i * 85, 8, 1);
        }
    }

    /** Fade a node in with an optional rise after {@code delayMs}. */
    private static void reveal(Node node, int delayMs, double riseFrom, double scaleFrom) {
        if (node == null) return;
        if (!AnimationUtils.isEnabled()) return;
        node.setOpacity(0);
        node.setTranslateY(riseFrom);
        node.setScaleX(scaleFrom); node.setScaleY(scaleFrom);
        FadeTransition fade = new FadeTransition(Duration.millis(420), node);
        fade.setFromValue(0); fade.setToValue(1);
        fade.setInterpolator(Interpolator.EASE_OUT);
        ParallelTransition in = new ParallelTransition(fade);
        if (riseFrom != 0) {
            TranslateTransition rise = new TranslateTransition(Duration.millis(420), node);
            rise.setFromY(riseFrom); rise.setToY(0);
            rise.setInterpolator(Interpolator.EASE_OUT);
            in.getChildren().add(rise);
        }
        in.setDelay(Duration.millis(delayMs));
        in.play();
    }

    /** Scale-spring entrance for the badge: grows slightly past 1.0 then settles, like a physical object dropping in. */
    private static void revealSpring(Node node, int delayMs) {
        if (node == null) return;
        if (!AnimationUtils.isEnabled()) return;
        node.setOpacity(0);
        node.setScaleX(0.78); node.setScaleY(0.78);
        FadeTransition fade = new FadeTransition(Duration.millis(380), node);
        fade.setFromValue(0); fade.setToValue(1);
        fade.setInterpolator(Interpolator.EASE_OUT);
        Timeline spring = new Timeline(
            new KeyFrame(Duration.ZERO,
                new KeyValue(node.scaleXProperty(), 0.78),
                new KeyValue(node.scaleYProperty(), 0.78)),
            new KeyFrame(Duration.millis(430),
                new KeyValue(node.scaleXProperty(), 1.07, Interpolator.EASE_OUT),
                new KeyValue(node.scaleYProperty(), 1.07, Interpolator.EASE_OUT)),
            new KeyFrame(Duration.millis(570),
                new KeyValue(node.scaleXProperty(), 1.0, Interpolator.EASE_IN),
                new KeyValue(node.scaleYProperty(), 1.0, Interpolator.EASE_IN))
        );
        ParallelTransition in = new ParallelTransition(fade, spring);
        in.setDelay(Duration.millis(delayMs));
        in.play();
    }

    /** Two sonar rings expand and fade from the badge; the second is offset 900 ms for a ripple feel. */
    private void startPulse() {
        if (!AnimationUtils.isEnabled()) return;
        if (logoPulse  != null) pulseAnims.add(buildRing(logoPulse,  800,    0));
        if (logoPulse2 != null) pulseAnims.add(buildRing(logoPulse2, 800, 900));
    }

    private static Animation buildRing(Region ring, int durationMs, int delayMs) {
        ScaleTransition grow = new ScaleTransition(Duration.millis(durationMs), ring);
        grow.setFromX(1); grow.setFromY(1); grow.setToX(2.2); grow.setToY(2.2);
        grow.setInterpolator(Interpolator.EASE_OUT);
        FadeTransition fade = new FadeTransition(Duration.millis(durationMs), ring);
        fade.setFromValue(0.50); fade.setToValue(0);
        fade.setInterpolator(Interpolator.EASE_OUT);
        ParallelTransition anim = new ParallelTransition(grow, fade);
        anim.setDelay(Duration.millis(delayMs));
        anim.setCycleCount(Animation.INDEFINITE);
        anim.play();
        return anim;
    }

    private void startDotAnimation() {
        String base = "Conectando";
        String[] frames = { base, base + ".", base + "..", base + "..." };
        int[] idx = {0};
        dotAnim = new Timeline(new KeyFrame(Duration.millis(520), e -> {
            idx[0] = (idx[0] + 1) % frames.length;
            lblStatus.setText(frames[idx[0]]);
        }));
        dotAnim.setCycleCount(Animation.INDEFINITE);
        lblStatus.setText(frames[0]);
        dotAnim.play();
    }

    private void stopLoops() {
        if (dotAnim != null) { dotAnim.stop(); dotAnim = null; }
        lblStatus.setText("");
        conexion.parar();
        datos.parar();
        for (Animation a : pulseAnims) a.stop();
        pulseAnims.clear();
        if (logoPulse  != null) logoPulse.setOpacity(0);
        if (logoPulse2 != null) logoPulse2.setOpacity(0);
    }

    /** Once both the drawing and the database are done: «Listo» is ticked, a beat, and on. */
    private void maybeTransition() {
        if (!(animReady && dbReady) || finishing) return;
        finishing = true;
        stopLoops();
        listo.listo(null, false);
        PauseTransition beat = new PauseTransition(Duration.millis(AnimationUtils.isEnabled() ? 420 : 120));
        beat.setOnFinished(x -> Platform.runLater(this::afterEntrance));
        beat.play();
    }

    private void initDatabase() {
        boolean demoRequested = false;
        try {
            demoRequested = "true".equalsIgnoreCase(DatabaseConfig.setting("DEMO_MODE", "false"));
            if (demoRequested) {
                log.info("DEMO_MODE=true — iniciando en modo demo (datos ficticios en memoria).");
                DatabaseConfig.setDemoMode(true);
                Platform.runLater(() -> pasoConexion("Demostración", false));
            } else {
                DatabaseConfig.init();
                Platform.runLater(() -> pasoConexion(null, false));
                MigrationRunner.asegurarEsquema();
                firstRunAdmin = seedAdminIfEmpty();
                try {
                    ConfiguracionRepository cr = new ConfiguracionRepository();
                    cr.findAll();   // also refreshes this PC's copy for offline use
                    String org      = cr.get("nombre_ayuntamiento", "H. Ayuntamiento de Ixmiquilpan");
                    String mun      = cr.get("municipio",           "Ixmiquilpan, Hidalgo");
                    // Only a logo set in Configuración; otherwise the splash keeps the app's own.
                    boolean configurado = !cr.get(com.sibim.service.LogoMunicipal.CLAVE_IMAGEN, "").isBlank()
                        || !cr.get(com.sibim.service.LogoMunicipal.CLAVE_RUTA, "").isBlank();
                    String logoPath = configurado ? com.sibim.service.LogoMunicipal.rutaLocal(cr) : null;
                    Platform.runLater(() -> {
                        lblOrg.setText(org + "  ·  " + mun);
                        if (logoPath != null) applyLogoIfExists(logoPath);
                    });
                } catch (Exception ignored) {
                    log.debug("Could not load org name/logo from ConfiguracionRepository during startup", ignored);
                }
            }
        } catch (Exception e) {
            // Only a schema problem (pending migrations this PC can't apply, or a
            // history that doesn't match this build) is worth explaining to the
            // user; Flyway wraps plain connection/IO errors in other exceptions.
            motivoOffline = MigrationRunner.motivoEsquema(e);
            if (motivoOffline != null) log.error(motivoOffline);
            else log.warn("No se pudo conectar a la base de datos ({})", DatabaseConfig.anotarFalla(e), e);
            DatabaseConfig.close();
            log.info("Iniciando en modo offline.");
            DatabaseConfig.setOfflineMode(true);
            demoRequested = false;
            boolean esquema = motivoOffline != null;
            Platform.runLater(() -> pasoConexion(esquema ? "Por actualizar" : "Sin conexión", true));
        } finally {
            // The organigrama/prefixes from the areas table (or this PC's last copy when offline).
            new com.sibim.service.AreaService().cargarCatalogo();
            if (!demoRequested) {
                try { SyncService.startWatching(); } catch (Exception se) {
                    log.error("Error al iniciar SyncService", se);
                }
            }
            dbInitFinished = true;
            Platform.runLater(() -> desde(1500, () -> {
                datos.listo(DatabaseConfig.isOfflineMode() ? "Datos de esta PC" : null, false);
                listo.empieza();
                dbReady = true;
                maybeTransition();
            }));
        }
    }

    private void pasoConexion(String como, boolean aviso) {
        desde(950, () -> {
            conexion.listo(como, aviso);
            datos.empieza();
        });
    }

    private void afterEntrance() {
        if (DatabaseConfig.isDemoMode() && !confirmDemoMode()) { Platform.exit(); return; }
        if (DatabaseConfig.isOfflineMode()) {
            if (!tryInitOfflineStore()) return; // blocks if another instance holds the DB
            notifyOfflineMode();
        }
        if (firstRunAdmin) notifyFirstRun();
        if (MainApp.getPrimaryStage() == null) {
            log.debug("Splash finalizado sin Stage principal; se omite la navegación en modo smoke-test");
            return;
        }
        try {
            MainApp.showLogin();
        } catch (Exception ex) {
            log.error("No se pudo cargar la pantalla de login tras el splash", ex);
        }
    }

    private boolean seedAdminIfEmpty() {
        try (java.sql.Connection conn = DatabaseConfig.getConnection()) {
            try (java.sql.PreparedStatement check =
                    conn.prepareStatement("SELECT COUNT(*) FROM users")) {
                java.sql.ResultSet rs = check.executeQuery();
                if (!rs.next() || rs.getLong(1) > 0) return false;
            }
            String hash = "$2a$12$LQv3c1yqBWVHxkd0LHAkCOYz6TtxMQJqhN8/LewdBPj1o.FxRzFNS";
            String id   = java.util.UUID.randomUUID().toString();
            try (java.sql.PreparedStatement ins = conn.prepareStatement(
                    "INSERT INTO users (id, username, password, nombre, cargo, role, debe_cambiar_password) "
                    + "VALUES (?, 'superusuario', ?, 'Administrador del Sistema', 'Superusuario', 'admin', TRUE) "
                    + "ON CONFLICT (username) DO NOTHING")) {
                ins.setString(1, id);
                ins.setString(2, hash);
                ins.executeUpdate();
            }
            log.info("Primera ejecución: usuario administrador inicial creado.");
            return true;
        } catch (Exception e) {
            log.warn("No se pudo verificar ni sembrar usuario inicial: {}", e.getMessage());
            return false;
        }
    }

    private void notifyFirstRun() {
        Dialog<ButtonType> dialog = DialogUtil.styledMessage(
            "mdi2c-check-decagram", "Credenciales iniciales", "Base de datos configurada correctamente",
            "#059669", "#047857",
            "El sistema creó un usuario administrador inicial.\n\n"
            + "Credenciales para el primer acceso:\n"
            + "  • Usuario:     superusuario\n"
            + "  • Contraseña:  admin123456\n\n"
            + "Al iniciar sesión el sistema te pedirá cambiar la contraseña. "
            + "Una vez adentro, crea los demás usuarios desde Configuración.");
        dialog.setTitle("Primera ejecución — Credenciales iniciales");
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
        DialogUtil.styleButton(dialog.getDialogPane(), ButtonType.OK, AppColors.SUCCESS);
        dialog.showAndWait();
    }

    private boolean confirmDemoMode() {
        Dialog<ButtonType> dialog = DialogUtil.styledMessage(
            "mdi2w-wifi-off", "Sin conexión a la base de datos", "No se pudo conectar a la base de datos real",
            AppColors.WARNING, AppColors.WARNING_D,
            "El sistema va a iniciar en modo demo, con datos de práctica que NO se guardan. "
            + "Cualquier bien, movimiento o cambio que captures se perderá al cerrar la aplicación.\n\n"
            + "Esto normalmente indica un problema de conexión (base de datos apagada, credenciales "
            + "incorrectas en el archivo .env, o red caída). Si esto es un equipo de producción, "
            + "verifica la configuración antes de continuar.");
        ButtonType btnSalir     = new ButtonType("Salir", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType btnContinuar = new ButtonType("Continuar en modo demo", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(btnSalir, btnContinuar);
        DialogUtil.styleButton(dialog.getDialogPane(), btnContinuar, AppColors.WARNING);
        Optional<ButtonType> result = dialog.showAndWait();
        return result.isPresent() && result.get() == btnContinuar;
    }

    private void applyLogoIfExists(String path) {
        try {
            File f = new File(path);
            if (!f.exists() || !f.isFile()) return;
            javafx.scene.image.Image img =
                new javafx.scene.image.Image(f.toURI().toString(), LOGO_SIZE, LOGO_SIZE, true, true, true);
            javafx.scene.image.ImageView iv = new javafx.scene.image.ImageView(img);
            iv.setFitWidth(LOGO_SIZE); iv.setFitHeight(LOGO_SIZE); iv.setPreserveRatio(true);
            javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(LOGO_SIZE, LOGO_SIZE);
            clip.setArcWidth(24); clip.setArcHeight(24);
            iv.setClip(clip);
            logoBadge.getChildren().setAll(iv);
        } catch (Exception e) {
            log.debug("No se pudo cargar logo del ayuntamiento: {}", e.getMessage());
        }
    }

    /** Probes the offline SQLite store. Returns true when accessible; if it is
     *  locked by another running instance, shows a clear error and exits. */
    private boolean tryInitOfflineStore() {
        try {
            OfflineStore.findCachedUserByUsername("__probe__");
            return true;
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : "";
            boolean otherInstance = msg.contains("OTRA_INSTANCIA");
            Dialog<ButtonType> dialog = otherInstance
                ? DialogUtil.styledMessage("mdi2a-alert-circle-outline",
                    "Sistema ya está ejecutándose", "Ya hay una instancia abierta",
                    "#DC2626", "#991B1B",
                    "El sistema SIBIM ya está abierto en esta computadora. "
                    + "Cierra esa ventana primero y vuelve a intentarlo.")
                : DialogUtil.styledMessage("mdi2a-alert-circle-outline",
                    "Error al abrir datos locales", "No se pudo acceder al almacén offline",
                    "#DC2626", "#991B1B",
                    "Ocurrió un error al abrir la base de datos local: " + msg
                    + "\n\nCierra todas las ventanas del sistema y vuelve a intentarlo.");
            dialog.setTitle(otherInstance ? "Sistema ya está ejecutándose" : "Error al abrir datos locales");
            dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
            DialogUtil.styleButton(dialog.getDialogPane(), ButtonType.OK, AppColors.DANGER);
            dialog.showAndWait();
            Platform.exit();
            return false;
        }
    }

    private void notifyOfflineMode() {
        String detalle = motivoOffline != null
            ? "La base de datos necesita una actualización que esta computadora no puede aplicar, así que el "
              + "sistema va a funcionar en modo offline: lo que captures se guarda aquí y se subirá cuando la "
              + "base esté al día. Avisa al administrador del sistema.\n\n" + motivoOffline
            : "No se pudo conectar a la base de datos ahora mismo. El sistema va a funcionar en modo offline: "
              + "todo lo que captures se guarda en esta computadora, y se subirá automáticamente al servidor "
              + "en cuanto vuelva la conexión — no necesitas hacer nada.";
        Dialog<ButtonType> dialog = DialogUtil.styledMessage(
            "mdi2c-cloud-off-outline", "Trabajando sin conexión", "Sin conexión a la base de datos",
            com.sibim.util.AppColors.PRIMARY_D, com.sibim.util.AppColors.INDIGO, detalle);
        dialog.setTitle("Sin conexión a la base de datos");
        dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
        DialogUtil.styleButton(dialog.getDialogPane(), ButtonType.OK, AppColors.INFO);
        dialog.showAndWait();
    }
}
