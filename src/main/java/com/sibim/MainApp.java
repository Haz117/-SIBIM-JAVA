package com.sibim;

import atlantafx.base.theme.PrimerLight;
import com.sibim.service.SchedulerService;
import com.sibim.util.AppColors;
import com.sibim.util.AppExecutor;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.util.List;
import java.util.Objects;
import java.util.prefs.Preferences;

public class MainApp extends Application {

    /** Remembers the main window's size/position/maximized state between
     *  sessions — it used to always reopen centered at the fixed default
     *  size even if the user had maximized it last time. Only ever read/
     *  written for the main screen (see the resizable+minWidth guard in
     *  saveMainWindowState) — splash and login stay fixed-size by design. */
    private static final Preferences WINDOW_PREFS = Preferences.userNodeForPackage(MainApp.class);

    private static Stage primaryStage;

    /** Multiple resolutions so Windows can pick the sharpest one for each
     *  context (taskbar, alt-tab, title bar) instead of one blurry upscale.
     *  Set once on the Stage — it persists across scene switches (splash →
     *  login → main), unlike getIcons() being unset if never called at all,
     *  which is why the window/taskbar showed the generic Java coffee-cup
     *  icon before. */
    private static void applyAppIcon(Stage stage) {
        for (int size : new int[]{16, 32, 48, 64, 128, 256}) {
            stage.getIcons().add(new Image(
                Objects.requireNonNull(MainApp.class.getResourceAsStream("/img/icon-" + size + ".png"))));
        }
    }

    @Override
    public void start(Stage stage) throws Exception {
        Application.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
        // Opened again while it runs: the running one comes to the front, this one closes
        // (two of them fought over the computer's offline copy).
        com.sibim.util.InstanciaUnica.Resultado instancia =
            com.sibim.util.InstanciaUnica.adquirir(() -> Platform.runLater(MainApp::traerAlFrente));
        if (instancia != com.sibim.util.InstanciaUnica.Resultado.UNICA) {
            if (instancia == com.sibim.util.InstanciaUnica.Resultado.LA_OTRA_NO_CONTESTO) {
                javafx.scene.control.Dialog<javafx.scene.control.ButtonType> d = com.sibim.util.DialogUtil.styledMessage(
                    "mdi2a-alert-circle-outline", "SIBIM ya está abierto", "Ya hay un SIBIM abierto en esta computadora",
                    "#DC2626", "#991B1B",
                    "Búscalo en la barra de tareas. Si no aparece, reinicia la computadora y vuelve a abrirlo.");
                d.getDialogPane().getButtonTypes().setAll(javafx.scene.control.ButtonType.OK);
                d.showAndWait();
            }
            Platform.exit();
            return;
        }
        primaryStage = stage;
        applyAppIcon(primaryStage);
        com.sibim.util.VentanaWindows.instalar();
        // Before the first window: a slow computer starts without shadows or animations.
        com.sibim.util.ModoLigero.instalar();
        com.sibim.service.TrayService.install(primaryStage);
        showSplash();
    }

    /** Another launch asked for this window: out of the taskbar and in front. */
    static void traerAlFrente() {
        Stage s = primaryStage;
        if (s == null) return;
        if (s.isIconified()) s.setIconified(false);
        if (!s.isShowing()) s.show();
        s.toFront();
        s.requestFocus();
        // Windows doesn't let a window take the focus from another app with toFront() alone.
        boolean arriba = s.isAlwaysOnTop();
        s.setAlwaysOnTop(true);
        s.setAlwaysOnTop(arriba);
    }

    public static void showSplash() throws Exception {
        Parent root = FXMLLoader.load(
            Objects.requireNonNull(MainApp.class.getResource("/fxml/splash.fxml")));
        Scene scene = new Scene(root, 960, 620);
        scene.getStylesheets().addAll(com.sibim.util.EscalaTexto.hojas());
        scene.setFill(Color.web(AppColors.SCENE_BG));
        primaryStage.setTitle("SIBIM — Sistema Integral de Bienes Municipales");
        primaryStage.setScene(scene);
        // The size of the sign-in, which comes out of it: between one and the other the window jumped.
        primaryStage.setWidth(960);
        primaryStage.setHeight(620);
        primaryStage.setResizable(false);
        primaryStage.centerOnScreen();
        primaryStage.show();
    }

    public static void showLogin() throws Exception {
        Parent antes = primaryStage == null || primaryStage.getScene() == null ? null : primaryStage.getScene().getRoot();
        boolean delInicio = antes != null && antes.lookup("#grupo") != null && com.sibim.util.AnimationUtils.isEnabled();
        boolean delSistema = antes != null && antes.lookup("#outerStack") instanceof StackPane && com.sibim.util.AnimationUtils.isEnabled();
        com.sibim.util.Entrada.delInicio(delInicio || delSistema);
        Parent root = FXMLLoader.load(
            Objects.requireNonNull(MainApp.class.getResource("/fxml/login.fxml")));
        com.sibim.util.AccessibilityUtils.applyAccessibleTextFromTooltips(root);
        com.sibim.util.Entrada.delInicio(false);
        if (delInicio) {
            acomodarAcceso(antes, root);
            return;
        }
        if (delSistema) {
            salirAlAcceso(antes, root);
            return;
        }
        transitionTo(root, 960, 620, () -> {
            primaryStage.setResizable(false);
            primaryStage.centerOnScreen();
        });
    }

    /** The splash becomes the sign-in, in the same window: its dark shrinks into the panel, the mark goes to
     *  its place in it and the form comes in from the right. */
    private static void acomodarAcceso(Parent inicio, Parent acceso) {
        Scene antes = inicio.getScene();
        double w = antes.getWidth(), h = antes.getHeight();
        javafx.scene.Node grupo = inicio.lookup("#grupo"), marca = inicio.lookup("#logoBadge");
        javafx.geometry.Bounds de = marca.localToScene(marca.getLayoutBounds()), caja = grupo.localToScene(grupo.getBoundsInLocal());
        SnapshotParameters claro = new SnapshotParameters();
        claro.setFill(Color.TRANSPARENT);
        claro.setTransform(javafx.scene.transform.Transform.scale(2, 2));   // sharp on a scaled screen
        ImageView viajero = new ImageView(grupo.snapshot(claro, null));
        viajero.setFitWidth(caja.getWidth());
        viajero.setFitHeight(caja.getHeight());
        grupo.setVisible(false);
        ImageView resto = new ImageView(inicio.snapshot(new SnapshotParameters(), null));

        javafx.scene.layout.Region fondo = new javafx.scene.layout.Region();
        viajero.setLayoutX(caja.getMinX());
        viajero.setLayoutY(caja.getMinY());
        StackPane capa = capaDeAcceso(acceso, fondo, w, h);
        for (ImageView n : List.of(resto, viajero)) { n.setManaged(false); n.setMouseTransparent(true); }
        capa.getChildren().addAll(resto, viajero);
        primaryStage.setScene(capa.getScene());
        abrirPanel(capa, fondo, acceso, w, h, resto, viajero, de);
    }

    /** The sign-in over the dark that is going to be its panel: it shows through until it is. */
    private static StackPane capaDeAcceso(Parent acceso, javafx.scene.layout.Region fondo, double w, double h) {
        fondo.getStyleClass().add("login-brand");
        fondo.setManaged(false);
        fondo.setMouseTransparent(true);
        fondo.resizeRelocate(0, 0, w, h);
        StackPane capa = new StackPane(fondo, acceso);
        acceso.setStyle("-fx-background-color: transparent;");
        acceso.lookup("#brandPanel").setStyle("-fx-background-color: transparent;");
        Scene nueva = new Scene(capa, w, h);
        nueva.getStylesheets().addAll(com.sibim.util.EscalaTexto.hojas());
        nueva.setFill(Color.web("#2E0A0E"));
        primaryStage.setTitle("SIBIM — Sistema Integral de Bienes Municipales");
        return capa;
    }

    /** The dark shrinks into the panel and the form comes in beside it; the mark ({@code viajero}, if it comes
     *  from the splash) goes to its place. */
    private static void abrirPanel(StackPane capa, javafx.scene.layout.Region fondo, Parent acceso, double w, double h,
                                   ImageView resto, ImageView viajero, javafx.geometry.Bounds de) {
        capa.applyCss();
        capa.layout();
        javafx.scene.Node panel = acceso.lookup("#brandPanel"), forma = acceso.lookup("#formPanel"),
            aqui = acceso.lookup("#brandLogoBadge"), suGrupo = acceso.lookup("#brandGrupo");
        double x = 0, y = 0, ancho = panel.getLayoutBounds().getWidth();
        for (javafx.scene.Node n = aqui; n != null && n != capa; n = n.getParent()) { x += n.getLayoutX(); y += n.getLayoutY(); }
        suGrupo.setOpacity(0);
        forma.setTranslateX(w - ancho);
        javafx.beans.property.DoubleProperty p = new javafx.beans.property.SimpleDoubleProperty(0);
        p.addListener((o, a, v) -> fondo.resize(w + (ancho - w) * v.doubleValue(), h));
        Interpolator curva = com.sibim.util.Entrada.CURVA;
        javafx.animation.Timeline t = new javafx.animation.Timeline(
            new javafx.animation.KeyFrame(Duration.millis(90), new javafx.animation.KeyValue(p, 0),
                new javafx.animation.KeyValue(forma.translateXProperty(), w - ancho)),
            new javafx.animation.KeyFrame(Duration.millis(960), new javafx.animation.KeyValue(p, 1, curva),
                new javafx.animation.KeyValue(forma.translateXProperty(), 0, curva)));
        if (viajero != null) t.getKeyFrames().addAll(
            new javafx.animation.KeyFrame(Duration.millis(240), new javafx.animation.KeyValue(resto.opacityProperty(), 0, Interpolator.EASE_OUT)),
            new javafx.animation.KeyFrame(Duration.millis(90), new javafx.animation.KeyValue(viajero.translateXProperty(), 0),
                new javafx.animation.KeyValue(viajero.translateYProperty(), 0)),
            new javafx.animation.KeyFrame(Duration.millis(960), new javafx.animation.KeyValue(viajero.translateXProperty(), Math.round(x - de.getMinX()), curva),
                new javafx.animation.KeyValue(viajero.translateYProperty(), Math.round(y - de.getMinY()), curva)));
        else t.getKeyFrames().addAll(
            new javafx.animation.KeyFrame(Duration.millis(420), new javafx.animation.KeyValue(suGrupo.opacityProperty(), 0)),
            new javafx.animation.KeyFrame(Duration.millis(900), new javafx.animation.KeyValue(suGrupo.opacityProperty(), 1, Interpolator.EASE_OUT)));
        t.setOnFinished(e -> {
            suGrupo.setOpacity(1);
            panel.setStyle("");
            acceso.setStyle("");
            capa.getChildren().remove(fondo);
            if (viajero != null) capa.getChildren().removeAll(resto, viajero);
        });
        t.play();
    }

    /** Signing out is the way in, backwards: from the menu, the dark covers the system; behind it the window
     *  takes the size of the sign-in, and it shrinks into its panel. */
    private static void salirAlAcceso(Parent sistema, Parent acceso) {
        Scene antes = sistema.getScene();
        StackPane centro = (StackPane) sistema.lookup("#outerStack");
        javafx.scene.Node menu = sistema.lookup("#sidebar"), barra = sistema.lookup(".status-bar");
        javafx.scene.layout.Region oscuro = new javafx.scene.layout.Region();
        oscuro.getStyleClass().add("login-brand");
        oscuro.setManaged(false);
        oscuro.resizeRelocate(0, -centro.localToScene(0, 0).getY(), antes.getWidth(), antes.getHeight());
        javafx.scene.shape.Rectangle recorte = new javafx.scene.shape.Rectangle(menu == null ? 0 : menu.getLayoutBounds().getWidth(), antes.getHeight());
        oscuro.setClip(recorte);
        oscuro.setOpacity(0);
        centro.getChildren().add(oscuro);
        antes.setFill(Color.web("#2E0A0E"));
        javafx.animation.Timeline t = new javafx.animation.Timeline(
            new javafx.animation.KeyFrame(Duration.millis(180), new javafx.animation.KeyValue(oscuro.opacityProperty(), 1, Interpolator.EASE_OUT)),
            new javafx.animation.KeyFrame(Duration.millis(520), new javafx.animation.KeyValue(recorte.widthProperty(), antes.getWidth(), com.sibim.util.Entrada.CURVA)));
        if (barra != null) t.getKeyFrames().add(new javafx.animation.KeyFrame(Duration.millis(400), new javafx.animation.KeyValue(barra.opacityProperty(), 0)));
        t.setOnFinished(e -> {
            saveMainWindowState();   // to come back with it
            primaryStage.setMaximized(false);
            primaryStage.setMinWidth(0);
            primaryStage.setMinHeight(0);
            javafx.scene.layout.Region fondo = new javafx.scene.layout.Region();
            StackPane capa = capaDeAcceso(acceso, fondo, 960, 620);
            acceso.lookup("#formPanel").setTranslateX(960);
            acceso.lookup("#brandGrupo").setOpacity(0);
            primaryStage.setScene(capa.getScene());
            primaryStage.setWidth(960);
            primaryStage.setHeight(620);
            primaryStage.setResizable(false);
            primaryStage.centerOnScreen();
            PauseTransition ya = new PauseTransition(Duration.millis(160));   // the window takes its size
            ya.setOnFinished(x -> {
                double w = capa.getScene().getWidth(), h = capa.getScene().getHeight();
                fondo.resizeRelocate(0, 0, w, h);
                abrirPanel(capa, fondo, acceso, w, h, null, null, null);
            });
            fondo.resizeRelocate(0, 0, 2000, 1400);
            ya.play();
        });
        t.play();
    }

    public static void showMain() throws Exception {
        FXMLLoader loader = new FXMLLoader(
            Objects.requireNonNull(MainApp.class.getResource("/fxml/main.fxml")));
        Parent root = loader.load();
        com.sibim.util.AccessibilityUtils.applyAccessibleTextFromTooltips(root);
        Runnable ventana = () -> {
            primaryStage.setResizable(true);
            primaryStage.setMinWidth(1024);
            primaryStage.setMinHeight(680);
            restoreMainWindowState();
        };
        if (primaryStage.getScene() == null || !com.sibim.util.AnimationUtils.isEnabled()) transitionTo(root, 1280, 800, ventana);
        else entrarSaludando(root, ventana);
        SchedulerService.getInstance().start();
    }

    /** The wine of the sign-in covers it and greets; behind it the window takes its size — before, it came
     *  out small and jumped at the end — and it shrinks into the welcome band ({@link com.sibim.util.Entrada}). */
    private static void entrarSaludando(Parent root, Runnable ventana) {
        var user = com.sibim.session.SessionManager.getCurrentUser();
        String s = com.sibim.controller.DashboardController.getBienvenida();
        String n = user == null || user.getNombre() == null ? "" : user.getNombre();

        Scene antes = primaryStage.getScene();
        Color guinda = Color.web("#55172A");
        antes.setFill(guinda);
        Parent acceso = antes.getRoot();
        javafx.scene.Node panel = acceso.lookup("#brandPanel");
        double desde = panel == null ? 0 : panel.getLayoutBounds().getWidth();
        StackPane capa = new StackPane();
        antes.setRoot(capa);
        capa.getChildren().add(acceso);
        var manto = new com.sibim.util.Entrada.Manto(s, n);
        capa.getChildren().add(manto);
        manto.cubre(0, antes.getWidth(), antes.getHeight());
        manto.entra(desde, () -> sistemaBajoElManto(root, ventana, guinda, s, n));
    }

    private static void sistemaBajoElManto(Parent root, Runnable ventana, Color guinda, String saludo, String nombre) {
        com.sibim.util.Entrada.empieza();
        com.sibim.util.Entrada.llega(root.lookup("#sidebar"), -250, 0, 560, 200);
        com.sibim.util.Entrada.llega(root.lookup(".status-bar"), 0, 30, 420, 640);
        Scene sistema = new Scene(root, 1280, 800);
        sistema.setFill(guinda);
        sistema.getStylesheets().addAll(com.sibim.util.EscalaTexto.hojas());
        var manto = new com.sibim.util.Entrada.Manto(saludo, nombre);
        StackPane centro = root.lookup("#outerStack") instanceof StackPane sp ? sp : null;
        Runnable tapar = () -> {
            if (centro != null) manto.cubre(-centro.localToScene(0, 0).getY(), sistema.getWidth(), sistema.getHeight());
        };
        javafx.beans.value.ChangeListener<Number> alCambiar = (o, a, b) -> tapar.run();
        sistema.widthProperty().addListener(alCambiar);
        sistema.heightProperty().addListener(alCambiar);
        if (centro != null) centro.getChildren().add(manto);
        primaryStage.setTitle("SIBIM — Sistema Integral de Bienes Municipales");
        primaryStage.setScene(sistema);
        primaryStage.setWidth(1280);
        primaryStage.setHeight(800);
        ventana.run();
        primaryStage.show();
        if (centro == null) return;
        tapar.run();

        PauseTransition ya = new PauseTransition(Duration.millis(com.sibim.util.Entrada.CUBIERTO));
        ya.setOnFinished(e -> {
            sistema.widthProperty().removeListener(alCambiar);
            sistema.heightProperty().removeListener(alCambiar);
            javafx.scene.Node banda = root.lookup("#dashBanner");
            Runnable quitar = () -> {
                if (banda != null) banda.setOpacity(1);
                FadeTransition f = new FadeTransition(Duration.millis(banda == null ? 360 : 180), manto);
                f.setToValue(0);
                f.setOnFinished(x -> centro.getChildren().remove(manto));
                f.play();
            };
            // Back where one was before the session closed: there is no band to shrink into.
            if (banda == null) quitar.run();
            else manto.encoge(centro.sceneToLocal(banda.localToScene(banda.getLayoutBounds())), quitar);
        });
        ya.play();
    }

    /** Applies the size/position/maximized state saved by
     *  {@link #saveMainWindowState()} on the previous exit, if any and if
     *  it still fits a currently connected screen (a saved position from a
     *  second monitor that's since been unplugged would otherwise put the
     *  window off-screen with no way to reach it). Falls back to the
     *  centered default (already set as this Scene's width/height by
     *  transitionTo) when there's nothing usable saved. */
    private static void restoreMainWindowState() {
        double w = WINDOW_PREFS.getDouble("main.width", -1);
        double h = WINDOW_PREFS.getDouble("main.height", -1);
        double x = WINDOW_PREFS.getDouble("main.x", Double.NaN);
        double y = WINDOW_PREFS.getDouble("main.y", Double.NaN);
        boolean maximized = WINDOW_PREFS.getBoolean("main.maximized", false);

        boolean hasValidSize = w >= primaryStage.getMinWidth() && h >= primaryStage.getMinHeight();
        boolean hasValidPos = !Double.isNaN(x) && !Double.isNaN(y)
            && !Screen.getScreensForRectangle(x, y, hasValidSize ? w : 1, hasValidSize ? h : 1).isEmpty();

        if (hasValidSize) {
            primaryStage.setWidth(w);
            primaryStage.setHeight(h);
        }
        if (hasValidSize && hasValidPos) {
            primaryStage.setX(x);
            primaryStage.setY(y);
        } else {
            primaryStage.centerOnScreen();
        }
        if (maximized) primaryStage.setMaximized(true);
    }

    /** Called on exit — see {@link #stop()}. No-ops unless the main screen
     *  is actually what's showing (resizable + at least its own min size),
     *  so an exit from the splash or login screen never overwrites a
     *  previously saved main-window state with their own fixed dimensions. */
    private static void saveMainWindowState() {
        if (primaryStage == null || !primaryStage.isResizable()
                || primaryStage.getWidth() < primaryStage.getMinWidth()) return;
        boolean maximized = primaryStage.isMaximized();
        WINDOW_PREFS.putBoolean("main.maximized", maximized);
        // While maximized, width/height/x/y reflect the maximized bounds, not
        // the restored size the user would expect back if they un-maximize —
        // only persist real geometry when not maximized, so restoreMain-
        // WindowState() has a sane un-maximized size/position to fall back to.
        if (!maximized) {
            WINDOW_PREFS.putDouble("main.width", primaryStage.getWidth());
            WINDOW_PREFS.putDouble("main.height", primaryStage.getHeight());
            WINDOW_PREFS.putDouble("main.x", primaryStage.getX());
            WINDOW_PREFS.putDouble("main.y", primaryStage.getY());
        }
    }

    /**
     * Genuinely overlapping cross-fade between whole-window screens (splash →
     * login → main): a Stage can only show one Scene at a time, so a plain
     * fade-out-then-fade-in always has a beat where nothing/blank is on
     * screen. Instead this snapshots the OUTGOING scene into an image and
     * layers it directly on top of the new root in a temporary Scene, so
     * both are genuinely visible and blending at once — the old screen melts
     * away while the new one is already there underneath, settling into
     * place with a slight zoom. Once the animation finishes, the temporary
     * wrapper is discarded and the Stage gets the new content's own clean
     * Scene, so nothing extra lingers in the scene graph afterward.
     */
    private static void transitionTo(Parent newRoot, double targetWidth, double targetHeight, Runnable stageSetup) {
        if (primaryStage == null) {
            throw new IllegalStateException("La aplicación aún no ha inicializado su Stage principal");
        }
        Scene oldScene = primaryStage.getScene();
        primaryStage.setTitle("SIBIM — Sistema Integral de Bienes Municipales");

        // With animations off the new screen just replaces the old one: the
        // whole-window fade and zoom is the biggest movement in the app.
        if (oldScene == null || !com.sibim.util.AnimationUtils.isEnabled()) {
            Scene finalScene = new Scene(newRoot, targetWidth, targetHeight);
            finalScene.getStylesheets().addAll(com.sibim.util.EscalaTexto.hojas());
            primaryStage.setWidth(targetWidth);
            primaryStage.setHeight(targetHeight);
            primaryStage.setScene(finalScene);
            stageSetup.run();
            primaryStage.show();
            return;
        }

        WritableImage snapshot = oldScene.getRoot().snapshot(new SnapshotParameters(), null);
        ImageView outgoing = new ImageView(snapshot);
        outgoing.setMouseTransparent(true);

        StackPane transitionRoot = new StackPane(newRoot, outgoing);
        Scene transitionScene = new Scene(transitionRoot, targetWidth, targetHeight);
        transitionScene.getStylesheets().addAll(com.sibim.util.EscalaTexto.hojas());

        primaryStage.setWidth(targetWidth);
        primaryStage.setHeight(targetHeight);
        primaryStage.setScene(transitionScene);
        primaryStage.centerOnScreen();
        primaryStage.show();

        newRoot.setOpacity(0);
        newRoot.setScaleX(1.035); newRoot.setScaleY(1.035);

        int duration = 420;
        FadeTransition outgoingFade = new FadeTransition(Duration.millis(duration), outgoing);
        outgoingFade.setFromValue(1); outgoingFade.setToValue(0);
        outgoingFade.setInterpolator(Interpolator.EASE_BOTH);
        ScaleTransition outgoingShrink = new ScaleTransition(Duration.millis(duration), outgoing);
        outgoingShrink.setToX(0.97); outgoingShrink.setToY(0.97);
        outgoingShrink.setInterpolator(Interpolator.EASE_IN);

        FadeTransition newFade = new FadeTransition(Duration.millis(duration), newRoot);
        newFade.setFromValue(0); newFade.setToValue(1);
        ScaleTransition newSettle = new ScaleTransition(Duration.millis(duration), newRoot);
        newSettle.setFromX(1.035); newSettle.setFromY(1.035);
        newSettle.setToX(1); newSettle.setToY(1);
        newSettle.setInterpolator(Interpolator.EASE_OUT);

        ParallelTransition cross = new ParallelTransition(outgoingFade, outgoingShrink, newFade, newSettle);
        cross.setOnFinished(e -> {
            stageSetup.run();
            // newRoot must be detached from the transition wrapper before it
            // can become a Scene's root again — a Node can't simultaneously
            // be a child of another Parent and the root of a Scene.
            transitionRoot.getChildren().remove(newRoot);
            Scene finalScene = new Scene(newRoot, targetWidth, targetHeight);
            finalScene.getStylesheets().addAll(com.sibim.util.EscalaTexto.hojas());
            primaryStage.setScene(finalScene);
        });
        cross.play();
    }

    @Override
    public void stop() {
        saveMainWindowState();
        SchedulerService.getInstance().stop();
        com.sibim.service.TrayService.remove();
        AppExecutor.shutdown();
        try { com.sibim.db.offline.SyncService.stopWatching(); } catch (Exception e) { /* ignore on exit */ }
        try { com.sibim.db.DatabaseConfig.close(); } catch (Exception e) { /* ignore on exit */ }
    }

    public static Stage getPrimaryStage() { return primaryStage; }
}
