package com.sibim.controller;

import com.sibim.MainApp;
import com.sibim.controller.dialogs.ConteoFisicoDialog;
import com.sibim.db.DatabaseConfig;
import com.sibim.db.offline.SyncService;
import com.sibim.model.Prestamo;
import com.sibim.model.Usuario;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.enums.EstadoProducto;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.service.MovimientoService;
import com.sibim.service.PrestamoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.AppExecutor;
import com.sibim.util.BarcodeScanner;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.TutorialOverlay;
import com.sibim.util.UpdateChecker;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import org.kordamp.ikonli.javafx.FontIcon;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.prefs.Preferences;
import com.sibim.util.FormatUtils;

public class MainController {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    @FXML private StackPane contentArea;
    @FXML private Label userNameLabel;
    @FXML private Label userRolLabel;
    @FXML private Label userAvatarLabel;
    @FXML private Button btnDashboard;
    @FXML private Button btnOrganigrama;
    @FXML private Button btnProductos;
    @FXML private Button btnCategorias;
    @FXML private Button btnMovimientos;
    @FXML private Button btnAlertas;
    @FXML private Button btnReportes;
    @FXML private Button btnDepreciacion;
    @FXML private Button btnConteoFisico;
    @FXML private Button btnResguardos;
    @FXML private Button btnPrestamos;
    @FXML private Button btnComodatos;
    @FXML private Button btnActas;
    @FXML private Button btnBajas;
    @FXML private Button btnConfiguracion;
    @FXML private Button btnAuditoria;
    @FXML private Button btnGlobalSearch;
    @FXML private VBox secNavegacion;
    @FXML private VBox secOperaciones;
    @FXML private VBox secReportes;
    @FXML private VBox secControl;
    @FXML private VBox secSistema;
    @FXML private Label alertBadge;
    @FXML private Label loanBadge;
    @FXML private Button btnNotificaciones;
    @FXML private Label notifBadge;
    @FXML private HBox offlineBanner;
    @FXML private Label offlineBannerLabel;
    @FXML private Button offlineBannerSyncBtn;
    @FXML private HBox updateBanner;
    @FXML private Label updateBannerLabel;
    @FXML private Button updateBannerBtn;
    private FranjaActualizacion franjaActualizacion;
    @FXML private Label statusDbLabel;
    @FXML private Tooltip statusDbTooltip;
    @FXML private Label statusDbHelpBadge;
    @FXML private Label statusUserLabel;
    @FXML private Label statusVersionLabel;
    @FXML private Label statusTimeLabel;
    @FXML private StackPane outerStack;
    
    @FXML private VBox     sidebar;
    @FXML private Region   sidebarBackdrop;
    @FXML private VBox     logoTextBox;
    @FXML private VBox     userInfoVBox;
    @FXML private Button   btnToggleSidebar;
    @FXML private FontIcon statusDotIcon;

    private SidebarManager      sidebarManager;
    private SidebarSections     sidebarSections;
    private NavRegistry         navRegistry;
    private MainStatusBarManager statusBarManager;
    private Object   currentController;
    private Timeline badgeRefresh;
    private final Map<Button, Timeline> navHoverAnims = new HashMap<>();
    private Timeline clock;
    private Timeline sessionGuard;
    private final ProductoService alertProductoService = new ProductoService();
    private final PrestamoService prestamoService = new PrestamoService();
    private final AuditLogRepository auditRepo = new AuditLogRepository();

    private static final long INACTIVITY_WARN_WINDOW_MS = 5 * 60_000L; // 5-min countdown before logout
    private long    lastActivityMs    = System.currentTimeMillis();
    private boolean inactivityWarned  = false;
    private Dialog<javafx.scene.control.ButtonType> activeInactivityDialog;
    private boolean startupTasksScheduled = false;
    private MainBadgeManager badgeManager;
    private MainStartupChecks startupChecks;

    // Only one MainController is ever active at a time — this lets child
    // views loaded into contentArea (e.g. Organigrama) trigger navigation
    // without needing an injected reference threaded through every FXML load.
    private static MainController instance;

    public static MainController getInstance() { return instance; }

    /** The controller for whatever view is currently loaded into contentArea. */
    public Object getCurrentController() { return currentController; }

    /** The screen showing now ("productos", "dashboard"…), or null before the first one. */
    private String vistaActual;

    public String getVistaActual() { return vistaActual; }

    /** Used by SyncService to route toasts to the right Scene from a
     *  background poll, where it has no Node of its own to hang one off of. */
    public javafx.scene.Scene getContentAreaScene() { return contentArea.getScene(); }

    /** Called by SyncService once every queued offline change has been
     *  synced, so whatever screen the user is looking at reflects the
     *  server's state instead of the stale offline snapshot it loaded with. */
    public void refreshCurrentViewAfterSync() {
        refreshCurrentView();
        statusBarManager.update();
    }

    @FXML
    public void initialize() {
        instance = this;
        navRegistry = buildNavRegistry();
        sidebarSections = new SidebarSections(Map.of(
            NavSection.NAVEGACION,  secNavegacion,
            NavSection.OPERACIONES, secOperaciones,
            NavSection.REPORTES,    secReportes,
            NavSection.CONTROL,     secControl,
            NavSection.SISTEMA,     secSistema),
            SidebarSections.defaultPrefs(), true);
        // A folded section shows the sum of its items' badges (alerts / overdue loans) on its header.
        sidebarSections.bindBadge(NavSection.OPERACIONES, alertBadge);
        sidebarSections.bindBadge(NavSection.CONTROL, loanBadge);
        List<Button> navButtons = new ArrayList<>(navRegistry.buttons());
        navButtons.add(btnGlobalSearch);
        sidebarManager = new SidebarManager(
            sidebar, sidebarBackdrop, outerStack,
            logoTextBox, userInfoVBox, btnToggleSidebar, navButtons);
        sidebarManager.setSections(sidebarSections);
        statusBarManager = new MainStatusBarManager(
            offlineBanner, offlineBannerLabel, offlineBannerSyncBtn,
            statusDbLabel, statusDbTooltip, statusUserLabel, statusTimeLabel, statusDotIcon);
        if (statusVersionLabel != null) statusVersionLabel.setText("SIBIM v" + UpdateChecker.currentVersion());
        // The connection "?" opened only on hover: also on click and with Tab + Enter.
        if (statusDbHelpBadge != null) DialogUtil.enableClickToShowTooltip(statusDbHelpBadge);
        badgeManager   = new MainBadgeManager(alertBadge, loanBadge, alertProductoService, prestamoService);
        startupChecks  = new MainStartupChecks(alertProductoService, prestamoService);
        startupChecks.cleanupStaleTempFiles();
        franjaActualizacion = new FranjaActualizacion(updateBanner, updateBannerLabel, updateBannerBtn);
        mostrarUsuario();
        setupUserCardMenu();
        NotificationCenter.setup(btnNotificaciones, notifBadge, alertProductoService, prestamoService, this::navigateTo);
        if (!regresarDondeEstaba()) navigateTo("dashboard", btnDashboard);
        densityIndex = DENSITY_PREFS.getInt("index", 1);
        applyDensityClass();
        applyTextScaleClass();
        navRegistry.tuneTooltips(Duration.millis(700), Duration.millis(200));
        setupNavHover(navRegistry.buttons().toArray(new Button[0]));

        // The áreas get a short menu: what only Patrimonio works with (catalogue,
        // movements, depreciation, physical count, resguardos, préstamos, comodatos, actas, bajas, audit)
        // is not shown to them.
        boolean admin = SessionManager.isAdmin();
        for (NavItem it : navRegistry.items()) {
            if (!it.adminOnly() || it.button() == null) continue;
            it.button().setVisible(admin);
            it.button().setManaged(admin);
        }
        // A group left with nothing to open (Control patrimonial, for an área)
        // showed its header over an empty list.
        for (VBox sec : List.of(secNavegacion, secOperaciones, secReportes, secControl, secSistema)) {
            if (sec == null || sec.getChildren().size() < 2 || !(sec.getChildren().get(1) instanceof javafx.scene.layout.Pane items)) continue;
            boolean vacia = items.getChildren().stream().noneMatch(MainController::muestraUnBoton);
            sec.setVisible(!vacia);
            sec.setManaged(!vacia);
        }

        // Single scene listener — consolidates what were three separate listeners.
        // Non-critical startup tasks (badge, vencidos, update check) are staggered
        // so they don't compete with the dashboard's 6 parallel DB queries at boot.
        contentArea.sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null) {
                setupKeyboardShortcuts(scene);
                scene.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> anotarActividad());
                scene.addEventFilter(KeyEvent.KEY_PRESSED,     e -> anotarActividad());
                vigilarActividadEnOtrasVentanas();
                BarcodeScanner.attach(scene, this::handleBarcodeScan);
                javafx.application.Platform.runLater(sidebarManager::setup);
                if (!startupTasksScheduled) {
                    startupTasksScheduled = true;
                    // Load the bienes list (and open the offline store) now, in the
                    // background, so the first dialog/screen that needs it doesn't wait
                    // ~3–8 s for it (see ProductosEnMemoria).
                    AppExecutor.submit(() -> {
                        try { alertProductoService.getAll(); }
                        catch (Exception ex) { log.debug("Precarga de bienes omitida: {}", ex.getMessage()); }
                    });
                    // After the parts have come in: over them it covered the entrance.
                    javafx.animation.PauseTransition yaEntro = new javafx.animation.PauseTransition(
                        Duration.millis(com.sibim.util.Entrada.enCurso() ? 2100 : 1));
                    yaEntro.setOnFinished(ev -> TutorialOverlay.showIfFirstTime(outerStack));
                    yaEntro.play();

                    if (DatabaseConfig.isDemoMode())
                        NotificacionUtil.advertencia(scene,
                            "Modo demostración activo — los datos no son reales. "
                            + "Para conectar a PostgreSQL, crea %APPDATA%\\SIBIM\\.env con DB_URL, DB_USER y DB_PASSWORD.");
                    // An administrator at an área's PC: its connection can't make Patrimonio's changes.
                    if (SessionManager.isAdmin() && DatabaseConfig.esConexionDeAreas())
                        javafx.application.Platform.runLater(() -> com.sibim.controller.dialogs.ConexionEquipoDialog.alEntrar(scene));

                    // Delay badge 800 ms so dashboard queries finish first
                    javafx.animation.PauseTransition badgeDelay =
                        new javafx.animation.PauseTransition(Duration.millis(800));
                    badgeDelay.setOnFinished(e -> { badgeManager.loadAlertBadge(); badgeManager.loadLoanBadge(); refreshNotifBadge(); });
                    badgeDelay.play();
                    // Vencidos check: 1.5 s (informational toast, not blocking)
                    javafx.animation.PauseTransition vencidosDelay =
                        new javafx.animation.PauseTransition(Duration.millis(1500));
                    vencidosDelay.setOnFinished(e -> startupChecks.checkVencidosOnStart(scene));
                    vencidosDelay.play();
                    // Préstamos check: 2 s (vencidos + próximos a vencer)
                    javafx.animation.PauseTransition prestamosDelay =
                        new javafx.animation.PauseTransition(Duration.millis(2000));
                    prestamosDelay.setOnFinished(e -> startupChecks.checkPrestamosOnStart(scene));
                    prestamosDelay.play();
                    // A newer version: 3 s (network request, lowest priority), then every hour, in a band that stays.
                    franjaActualizacion.empezar(Duration.millis(3000));
                }
            }
        });

        // Stop any timelines left over from a previous session (re-login path)
        if (badgeRefresh  != null) badgeRefresh.stop();
        if (clock         != null) clock.stop();
        if (sessionGuard  != null) sessionGuard.stop();

        // Refresh badge every 3 minutes; also nudges the status bar so the
        // offline-mode pending-sync count doesn't go stale between syncs.
        badgeRefresh = new Timeline(new KeyFrame(Duration.minutes(3),
            e -> { badgeManager.loadAlertBadge(); badgeManager.loadLoanBadge(); refreshNotifBadge(); statusBarManager.update(); }));
        badgeRefresh.setCycleCount(Timeline.INDEFINITE);
        badgeRefresh.play();

        statusBarManager.update();
        clock = new Timeline(new KeyFrame(Duration.seconds(1), e -> statusBarManager.updateTime()));
        clock.setCycleCount(Timeline.INDEFINITE);
        clock.play();

        sessionGuard = new Timeline(new KeyFrame(Duration.minutes(1), e -> tickSessionGuard()));
        sessionGuard.setCycleCount(Timeline.INDEFINITE);
        sessionGuard.play();
    }


    /** One handler for every sidebar item — the registry knows what each button does. */
    @FXML
    private void onNavItem(javafx.event.ActionEvent e) {
        if (e.getSource() instanceof Button b) navRegistry.byButton(b).ifPresent(NavItem::run);
    }

    /** Action item (opens a dialog instead of navigating) — registered in buildNavRegistry(). */
    private void onConteoFisico() {
        javafx.scene.Scene scene = contentArea.getScene();
        if (scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes para el conteo…",
            () -> new ProductoService().getAllFiltrado(null, null, null, null, EstadoProducto.ACTIVO),
            productos -> {
                if (productos.isEmpty()) {
                    NotificacionUtil.advertencia(scene, "No hay bienes activos registrados en el inventario");
                    return;
                }
                ConteoFisicoDialog.show(productos, new MovimientoService(), () -> refreshCurrentView());
            },
            e -> NotificacionUtil.error(scene, "No se pudo cargar los bienes para el conteo")
        );
    }

    @FXML
    private void onAcercaDe() {
        MainAcercaDe.show();
    }

    @FXML
    private void onShowTutorial() {
        TutorialOverlay.show(outerStack);
    }

    private void setupUserCardMenu() {
        MainUserMenu.setup(userInfoVBox, contentArea, this::onLogout, this::onShowTutorial, this::onAcercaDe,
            this::mostrarUsuario, this::ponerTamanoTexto);
    }

    /** The name, role and initial of whoever is signed in, in the side menu
     *  (again after a shared account says who is using it now). */
    private void mostrarUsuario() {
        if (SessionManager.getCurrentUser() == null) return;
        String nombre = SessionManager.getCurrentUser().getNombre();
        userNameLabel.setText(nombre);
        userRolLabel.setText(SessionManager.getCurrentUser().getRol().getEtiqueta());
        // the name label ellipsizes long names (área accounts): keep the full text one hover away
        userNameLabel.setTooltip(new javafx.scene.control.Tooltip(nombre + " — " + userRolLabel.getText()));
        if (userAvatarLabel != null && nombre != null && !nombre.isBlank())
            userAvatarLabel.setText(String.valueOf(nombre.charAt(0)).toUpperCase());
    }

    @FXML
    private void onLogout() {
        if (!ConfirmacionUtil.confirmar("Cerrar sesión", "¿Deseas cerrar tu sesión?", "Cerrar sesión")) return;
        stopTimers();
        instance = null;
        auditRepo.logEnFondo("sesion", SessionManager.getCurrentUser() != null ? SessionManager.getCurrentUser().getId() : null,
            SessionManager.getCurrentUser() != null ? SessionManager.getCurrentUser().getNombre() : null,
            "logout", "Cierre de sesión manual");
        SessionManager.logout();
        try { MainApp.showLogin(); } catch (Exception e) { log.error("No se pudo volver a la pantalla de login", e); }
    }

    private void anotarActividad() {
        lastActivityMs = System.currentTimeMillis();
        inactivityWarned = false;
    }

    /** Dialogs are windows of their own: clicks and keys inside one never
     *  reach the main scene's filters, so someone working in a long dialog
     *  (conteo físico, importación) counted as idle and was logged out in the
     *  middle of it. Every window opened during the session reports activity. */
    private final javafx.collections.ListChangeListener<javafx.stage.Window> ventanasNuevas = cambio -> {
        while (cambio.next())
            for (javafx.stage.Window w : cambio.getAddedSubList()) contarActividadEn(w);
    };
    private boolean vigilandoVentanas;

    private void vigilarActividadEnOtrasVentanas() {
        if (vigilandoVentanas) return;
        vigilandoVentanas = true;
        for (javafx.stage.Window w : List.copyOf(javafx.stage.Window.getWindows())) contarActividadEn(w);
        javafx.stage.Window.getWindows().addListener(ventanasNuevas);
    }

    private void contarActividadEn(javafx.stage.Window w) {
        // The main window outlives the session and already counts through its scene.
        if (w == MainApp.getPrimaryStage()) return;
        w.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> anotarActividad());
        w.addEventFilter(KeyEvent.KEY_PRESSED,     e -> anotarActividad());
    }

    /** When the session ends by itself, whatever dialog was open goes with it:
     *  left over the login screen it could still be used with nobody signed in. */
    private static void cerrarVentanasAbiertas() {
        for (javafx.stage.Window w : List.copyOf(javafx.stage.Window.getWindows()))
            if (w != MainApp.getPrimaryStage() && w.isShowing()) w.hide();
    }

    void stopTimers() {
        if (vigilandoVentanas) {
            javafx.stage.Window.getWindows().removeListener(ventanasNuevas);
            vigilandoVentanas = false;
        }
        if (badgeRefresh != null) badgeRefresh.stop();
        if (clock != null) clock.stop();
        if (sessionGuard != null) sessionGuard.stop();
        if (franjaActualizacion != null) franjaActualizacion.detener();
        if (badgeManager != null) badgeManager.stopBadgePulse();
        if (currentController instanceof AlertasController ac) ac.stopAutoRefresh();
        if (currentController instanceof DashboardController dc) dc.stopAutoRefresh();
    }

    /** Every sidebar destination, described once: view, section, shortcut, palette entry, admin-only. */
    private NavRegistry buildNavRegistry() {
        KeyCombination.Modifier[] ctrlAlt = { KeyCombination.CONTROL_DOWN, KeyCombination.ALT_DOWN };
        return new NavRegistry(List.of(
            page("dashboard",     NavSection.NAVEGACION,  btnDashboard,     KeyCode.DIGIT1),
            page("organigrama",   NavSection.NAVEGACION,  btnOrganigrama,   KeyCode.DIGIT2),
            page("productos",     NavSection.NAVEGACION,  btnProductos,     KeyCode.DIGIT3).withPaletteLabel("Bienes / Inventario"),
            page("categorias",    NavSection.NAVEGACION,  btnCategorias,    KeyCode.DIGIT4).restrictedToAdmin(),
            page("movimientos",   NavSection.OPERACIONES, btnMovimientos,   KeyCode.DIGIT5).restrictedToAdmin(),
            page("alertas",       NavSection.OPERACIONES, btnAlertas,       KeyCode.DIGIT6),
            page("reportes",      NavSection.REPORTES,    btnReportes,      KeyCode.DIGIT7),
            page("depreciacion",  NavSection.REPORTES,    btnDepreciacion,  KeyCode.DIGIT8).restrictedToAdmin(),
            action("conteo",      NavSection.OPERACIONES, btnConteoFisico,  this::onConteoFisico, KeyCode.C, ctrlAlt).hiddenFromPalette().restrictedToAdmin(),
            page("resguardos",    NavSection.CONTROL,     btnResguardos,    KeyCode.G, ctrlAlt).restrictedToAdmin(),
            page("prestamos",     NavSection.CONTROL,     btnPrestamos,     KeyCode.P, ctrlAlt).restrictedToAdmin(),
            page("comodatos",     NavSection.CONTROL,     btnComodatos,     KeyCode.O, ctrlAlt).restrictedToAdmin(),
            page("actas",         NavSection.CONTROL,     btnActas,         KeyCode.A, ctrlAlt).restrictedToAdmin(),
            page("bajas",         NavSection.CONTROL,     btnBajas,         KeyCode.B, ctrlAlt).withPaletteLabel("Bajas patrimoniales").restrictedToAdmin(),
            page("configuracion", NavSection.SISTEMA,     btnConfiguracion, KeyCode.DIGIT9),
            page("auditoria",     NavSection.SISTEMA,     btnAuditoria,     KeyCode.DIGIT0).restrictedToAdmin()));
    }

    /** A destination that loads {@code /fxml/<view>.fxml}. Ctrl+key unless other modifiers are given. */
    private NavItem page(String view, NavSection section, Button button, KeyCode key, KeyCombination.Modifier... mods) {
        return NavItem.of(view, section, button, () -> navigateTo(view, button), accelerator(key, mods));
    }

    /** A destination that runs something else (e.g. opens a dialog) instead of loading a view. */
    private NavItem action(String view, NavSection section, Button button, Runnable action,
                           KeyCode key, KeyCombination.Modifier... mods) {
        return NavItem.of(view, section, button, action, accelerator(key, mods));
    }

    private static KeyCombination accelerator(KeyCode key, KeyCombination.Modifier... mods) {
        return new KeyCodeCombination(key,
            mods.length == 0 ? new KeyCombination.Modifier[] { KeyCombination.CONTROL_DOWN } : mods);
    }

    /** Navigate programmatically by view name — used by TutorialOverlay and shortcuts. */
    public void navigateToView(String view) {
        // A page hidden from the áreas stays closed to them however it is asked for
        // (a dashboard card, the bell, the tutorial), not only from the menu.
        if (!SessionManager.isAdmin() && navRegistry.byView(view).map(NavItem::adminOnly).orElse(false)) return;
        navRegistry.byView(view).ifPresentOrElse(NavItem::run, () -> navigateTo(view, btnDashboard));
    }

    /** The page's item in sight in the sidebar: in a laptop, opening «Auditoría» or «Configuración» from
     *  the keyboard, the bell or a card left its item below the fold (1-dic-2026). Once its section
     *  has unfolded; it only moves when the item isn't seen. */
    private void aLaVistaEnElMenu(Button button) {
        javafx.animation.PauseTransition espera = new javafx.animation.PauseTransition(Duration.millis(260));
        espera.setOnFinished(e -> {
            for (javafx.scene.Parent p = button.getParent(); p != null; p = p.getParent()) {
                if (!(p instanceof javafx.scene.control.ScrollPane scroll) || scroll.getContent() == null) continue;
                Node contenido = scroll.getContent();
                double alto = contenido.getBoundsInLocal().getHeight(), visible = scroll.getViewportBounds().getHeight();
                if (alto <= visible) return;
                var b = contenido.sceneToLocal(button.localToScene(button.getBoundsInLocal()));
                double arriba = scroll.getVvalue() * (alto - visible);
                if (b.getMinY() >= arriba && b.getMaxY() <= arriba + visible) return;
                double v = b.getMinY() < arriba ? b.getMinY() - 52 : b.getMaxY() + 8 - visible;
                scroll.setVvalue(Math.max(0, Math.min(1, v / (alto - visible))));
                return;
            }
        });
        espera.play();
    }

    /** Return the sidebar Button for a given view — used by TutorialOverlay for ring positioning. */
    public Button getNavButton(String view) {
        return navRegistry.byView(view).map(NavItem::button).orElse(null);
    }

    private void navigateTo(String view, Button button) {
        try {
            if (button == null) {
                log.warn("Intento de navegación con botón nulo para vista: {}", view);
                return;
            }
            // Update nav state + reset hover transforms immediately
            Timeline pendingHover = navHoverAnims.remove(button);
            if (pendingHover != null) pendingHover.stop();
            button.setTranslateX(0);
            sidebarSections.reveal(button);      // unfold its section first so the active-tab marker lands right
            sidebarManager.setActive(button);
            sidebarSections.markActive(button);
            aLaVistaEnElMenu(button);

            FXMLLoader loader = new FXMLLoader(Objects.requireNonNull(
                getClass().getResource("/fxml/" + view + ".fxml")));
            Node node = loader.load();
            if (!com.sibim.session.Permisos.exportaHojasDeCalculo()) DialogUtil.quitarHojasDeCalculo(node);
            AccessibilityUtils.applyAccessibleTextFromTooltips(node);
            com.sibim.util.ResponsiveHeader.installAll(node);
            com.sibim.util.TablaRedondeada.instalarTodas(node);
            com.sibim.util.ColumnasLegibles.instalarTodas(node);
            com.sibim.util.SeparadoresDeFiltros.instalarTodas(node);
            if (node instanceof javafx.scene.Parent pantalla) com.sibim.util.Esqueleto.cifras(pantalla);
            // What a screen is for, in two lines when it doesn't fit in one (with «Texto:
            // Grande» Movimientos, Resguardos and Comodatos cut it, 18-nov-2026).
            for (Node sub : node.lookupAll(".page-subtitle"))
                if (sub instanceof javafx.scene.control.Label l) {
                    l.setWrapText(true);
                    l.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                }
            // A text cut with «…» says itself whole on hover, on every screen (18-nov-2026).
            if (contentArea != null && contentArea.getScene() != null)
                com.sibim.util.TextoCompleto.instalar(contentArea.getScene().getRoot());

            if (currentController instanceof Refreshable r) r.stopAutoRefresh();
            currentController = loader.getController();
            vistaActual = view;
            // The window says where one is: the taskbar, Alt+Tab and a screen reader read
            // the title, and it said «SIBIM — Sistema Integral…» on every screen (18-nov-2026).
            if (com.sibim.MainApp.getPrimaryStage() != null && button.getText() != null && !button.getText().isBlank())
                com.sibim.MainApp.getPrimaryStage().setTitle(button.getText().trim() + " — SIBIM");

            if (!contentArea.getChildren().isEmpty()) {
                Node current = contentArea.getChildren().get(0);
                FadeTransition out = new FadeTransition(com.sibim.util.AnimationUtils.duracion(110), current);
                out.setFromValue(current.getOpacity());
                out.setToValue(0);
                out.setOnFinished(ev -> {
                    contentArea.getChildren().setAll(node);
                    AnimationUtils.pageIn(node);
                    com.sibim.util.ModoLigero.medirCambio(contentArea.getScene());
                });
                out.play();
            } else {
                contentArea.getChildren().setAll(node);
                AnimationUtils.pageIn(node);
                com.sibim.util.ModoLigero.medirCambio(contentArea.getScene());
            }
        } catch (Exception e) {
            log.error("No se pudo cargar la vista: {}", view, e);
            // contentArea may not be in a scene yet during initial load — fall back to stage scene
            javafx.scene.Scene errScene = contentArea.getScene() != null
                ? contentArea.getScene()
                : MainApp.getPrimaryStage() != null ? MainApp.getPrimaryStage().getScene() : null;
            NotificacionUtil.error(errScene, "No se pudo cargar la vista: " + view);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────

    @FXML
    private void onSyncNow() {
        if (offlineBannerSyncBtn != null) {
            offlineBannerSyncBtn.setDisable(true);
            offlineBannerSyncBtn.setText("Sincronizando…");
        }
        if (offlineBannerLabel != null) {
            int pending = SyncService.pendingCount();
            offlineBannerLabel.setText(pending > 0
                ? "Sincronizando " + FormatUtils.plural(pending, "cambio pendiente", "cambios pendientes") + "…"
                : "Conectando con el servidor…");
        }
        statusBarManager.setConnecting(true);
        AppExecutor.submit(() -> {
            SyncService.syncNow();
            javafx.application.Platform.runLater(() -> {
                statusBarManager.setConnecting(false);
                if (offlineBannerSyncBtn != null) {
                    offlineBannerSyncBtn.setDisable(false);
                    offlineBannerSyncBtn.setText("Sincronizar ahora");
                }
            });
        });
    }

    // ── Table density ─────────────────────────────────────────────────────────
    private static final Preferences DENSITY_PREFS =
        Preferences.userRoot().node("sibim/ui/density");
    private static final String[] DENSITY_CLASSES = { "density-compact", "", "density-comfortable" };
    private static final String[] DENSITY_LABELS  = { "Comp.", "Normal", "Cómod." };
    private static final String[] DENSITY_ICONS   = { "mdi2v-view-headline", "mdi2v-view-list", "mdi2v-view-module" };
    @FXML private Button btnDensity;
    private int densityIndex = 1;

    @FXML
    private void onToggleDensity() {
        densityIndex = (densityIndex + 1) % 3;
        DENSITY_PREFS.putInt("index", densityIndex);
        applyDensityClass();
    }

    private void applyDensityClass() {
        contentArea.getStyleClass().removeAll("density-compact", "density-comfortable");
        if (!DENSITY_CLASSES[densityIndex].isEmpty())
            contentArea.getStyleClass().add(DENSITY_CLASSES[densityIndex]);
        if (btnDensity != null) {
            btnDensity.setText("Filas: " + DENSITY_LABELS[densityIndex]);
            if (btnDensity.getGraphic() instanceof FontIcon fi)
                fi.setIconLiteral(DENSITY_ICONS[densityIndex]);
        }
    }

    // ── Text size (accessibility) ───────────────────────────────────────────
    @FXML private Button btnTextSize;

    @FXML
    private void onToggleTextSize() {
        AccessibilityUtils.cycleTextScaleIndex();
        applyTextScaleClass();
    }

    /** From the account menu and Ctrl + «+» / «−»: the same three sizes as the button of the
     *  status bar, which is at the bottom and easy to miss. */
    void ponerTamanoTexto(int indice) {
        int antes = AccessibilityUtils.getTextScaleIndex();
        int ahora = AccessibilityUtils.setTextScaleIndex(indice);
        applyTextScaleClass();
        if (ahora != antes && contentArea != null && contentArea.getScene() != null)
            com.sibim.util.NotificacionUtil.info(contentArea.getScene(),
                "Texto: " + AccessibilityUtils.TEXT_SCALE_LABELS[ahora]);
    }

    private void applyTextScaleClass() {
        // On the window's root, not only the content: the sidebar and the
        // status bar grow too (see EscalaTexto).
        javafx.scene.Parent raiz = outerStack != null && outerStack.getParent() != null
            ? outerStack.getParent() : contentArea;
        AccessibilityUtils.applyCurrentTextScaleClass(raiz);
        if (btnTextSize != null) {
            int idx = AccessibilityUtils.getTextScaleIndex();
            btnTextSize.setText("Texto: " + AccessibilityUtils.TEXT_SCALE_LABELS[idx]);
        }
    }

    @FXML
    private void onToggleSidebar() {
        sidebarManager.toggle();
    }

    /** Last value read from Configuración; reused while offline, where reading
     *  it would only mean another failed connection attempt every minute. */
    private volatile long ultimoTimeoutMs = 30 * 60_000L;

    private long inactivityTimeoutMs() {
        if (DatabaseConfig.isOfflineMode()) return ultimoTimeoutMs;
        try {
            int minutes = Integer.parseInt(
                new ConfiguracionRepository()
                    .get("inactividad_timeout_minutos", "30"));
            ultimoTimeoutMs = Math.max(6, minutes) * 60_000L;
        } catch (Exception e) {
            log.debug("No se pudo leer el tiempo de inactividad; se usa el último conocido", e);
        }
        return ultimoTimeoutMs;
    }

    /** Every minute: reads the configured timeout and re-checks the signed-in
     *  account off the FX thread (both are database reads — a slow connection
     *  must not freeze the window), then acts on the FX thread. */
    private void tickSessionGuard() {
        Usuario me = SessionManager.getCurrentUser();
        AppExecutor.submit(() -> {
            long timeoutMs = inactivityTimeoutMs();
            String motivo = motivoCierreCuenta(me);
            javafx.application.Platform.runLater(() -> {
                if (SessionManager.getCurrentUser() != me) return; // already logged out
                if (motivo != null) cerrarSesionPorCambioDeCuenta(me, motivo);
                else checkInactivity(timeoutMs);
            });
        });
    }

    /** Only online: offline there is no authoritative copy of the account,
     *  and a failed read (connection trouble) is not a reason to log out. */
    private static String motivoCierreCuenta(Usuario me) {
        if (me == null || me.getId() == null || DatabaseConfig.isOfflineMode() || DatabaseConfig.isDemoMode())
            return null;
        try {
            return SessionManager.motivoCierre(me, new com.sibim.repository.UsuarioRepository().findById(me.getId()));
        } catch (Exception e) {
            log.debug("No se pudo verificar la cuenta en sesión; se reintenta en el próximo ciclo", e);
            return null;
        }
    }

    private void cerrarSesionPorCambioDeCuenta(Usuario me, String motivo) {
        log.info("Sesión de {} cerrada: {}", me.getUsername(), motivo);
        if (activeInactivityDialog != null) { activeInactivityDialog.close(); activeInactivityDialog = null; }
        stopTimers();
        instance = null;
        auditRepo.logEnFondo("sesion", me.getId(), me.getNombre(), "logout", "Cierre automático: " + motivo);
        SessionManager.logout();
        cerrarVentanasAbiertas();
        try { MainApp.showLogin(); }
        catch (Exception e) { log.error("No se pudo volver a la pantalla de login", e); }
        javafx.scene.control.Alert aviso = new javafx.scene.control.Alert(
            javafx.scene.control.Alert.AlertType.INFORMATION, motivo);
        aviso.setTitle("Sesión cerrada");
        aviso.setHeaderText("Tu sesión se cerró");
        DialogUtil.applyOwner(aviso);
        DialogUtil.applyStylesheet(aviso.getDialogPane());
        aviso.show();
    }

    private void checkInactivity(long timeoutMs) {
        long idle = System.currentTimeMillis() - lastActivityMs;
        if (idle > timeoutMs) {
            log.info("Sesión cerrada por inactividad");
            inactivityWarned = false;
            // If the warning dialog is still open when this 1-min tick catches
            // the same timeout independently, dismiss it WITHOUT a result so
            // its own showAndWait().ifPresent(...) below is skipped — otherwise
            // its countdown reaches zero moments later and redundantly repeats
            // the whole logout+showLogin sequence on top of the one this branch
            // is about to run, which can reload the login screen out from under
            // someone who already started typing on the first one.
            // close() with no result picks the CANCEL_CLOSE button («Cerrar sesión»): the
            // mark makes the warning ignore it (13-nov-2026: every timeout with the warning
            // open was logged twice and reloaded the sign-in screen twice).
            if (activeInactivityDialog != null) {
                activeInactivityDialog.getDialogPane().getProperties().put(CERRADO_POR_TIEMPO, Boolean.TRUE);
                activeInactivityDialog.close();
                activeInactivityDialog = null;
            }
            stopTimers();
            Usuario me = SessionManager.getCurrentUser();
            if (me != null) {
                auditRepo.logEnFondo("sesion", me.getId(), me.getNombre(),
                    "logout", "Cierre automático por inactividad");
                recordarDondeEstaba(me);
            }
            SessionManager.logout();
            cerrarVentanasAbiertas();
            try { MainApp.showLogin(); }
            catch (Exception e) { log.error("Error al cerrar sesión por inactividad", e); }
        } else if (!inactivityWarned && idle > timeoutMs - INACTIVITY_WARN_WINDOW_MS) {
            inactivityWarned = true;
            javafx.application.Platform.runLater(this::showInactivityWarning);
        }
    }

    private void showInactivityWarning() {
        var btnContinuar = new javafx.scene.control.ButtonType("Continuar sesión", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        var btnLogout    = new javafx.scene.control.ButtonType("Cerrar sesión",    javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<javafx.scene.control.ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.setTitle("Sesión por expirar");
        dlg.getDialogPane().getButtonTypes().addAll(btnContinuar, btnLogout);
        dlg.getDialogPane().setPrefWidth(400);
        DialogUtil.applyStylesheet(dlg.getDialogPane());
        dlg.setOnCloseRequest(javafx.event.Event::consume);

        HBox header = DialogUtil.gradientHeader("mdi2t-timer-outline", "Sesión inactiva",
            "Tu sesión cerrará automáticamente por inactividad.", AppColors.WARNING_D, AppColors.WARNING_DD);
        Label lblCountdown = new Label("5:00");
        lblCountdown.getStyleClass().add("inactivity-countdown");
        VBox body = buildInactivityBody(lblCountdown);
        // From 28-oct to 13-nov-2026, 23 of 90 sessions closed this way, several with
        // Patrimonio back 39–48 minutes later: the time is Configuración's, one click away.
        boolean[] irAlAjuste = { false };
        if (SessionManager.isAdmin()) {
            javafx.scene.control.Hyperlink masTiempo = new javafx.scene.control.Hyperlink(
                "¿Se cierra muy seguido? Dale más tiempo (ahora " + (ultimoTimeoutMs / 60_000) + " min)");
            masTiempo.getStyleClass().add("field-hint");
            masTiempo.setOnAction(e -> { irAlAjuste[0] = true; dlg.setResult(btnContinuar); dlg.close(); });
            body.getChildren().add(masTiempo);
        }

        AnimationUtils.staggeredFadeInUp(List.of(header, body), 260, 70);
        dlg.getDialogPane().setContent(new VBox(header, body));

        long[] msLeft = { INACTIVITY_WARN_WINDOW_MS };
        Timeline countdown = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            msLeft[0] = Math.max(0, msLeft[0] - 1000);
            long mins = msLeft[0] / 60_000;
            long secs = (msLeft[0] % 60_000) / 1000;
            lblCountdown.setText(String.format("%d:%02d", mins, secs));
            // Force logout result so countdown reaching zero actually logs out
            // instead of leaving the session dangling (showAndWait returning empty).
            if (msLeft[0] == 0) { dlg.setResult(btnLogout); dlg.close(); }
        }));
        countdown.setCycleCount(Timeline.INDEFINITE);
        countdown.play();
        activeInactivityDialog = dlg;

        dlg.showAndWait().ifPresent(r -> {
            if (!dlg.getDialogPane().getProperties().containsKey(CERRADO_POR_TIEMPO)) handleInactivityResult(r, btnContinuar, countdown);
        });
        countdown.stop();
        if (activeInactivityDialog == dlg) activeInactivityDialog = null;
        if (irAlAjuste[0] && SessionManager.getCurrentUser() != null) {
            navigateToView("configuracion");
            // Once the screen has loaded: the field, focused and in sight.
            javafx.animation.PauseTransition espera = new javafx.animation.PauseTransition(Duration.millis(700));
            espera.setOnFinished(e -> {
                if (contentArea.lookup("#spInactividadTimeout") instanceof javafx.scene.control.Spinner<?> sp) {
                    com.sibim.util.Desplazamiento.mostrar(sp);
                    sp.requestFocus();
                    for (javafx.scene.Parent p = sp.getParent(); p != null; p = p.getParent()) {
                        if (!(p instanceof javafx.scene.control.ScrollPane scroll) || scroll.getContent() == null) continue;
                        Node contenido = scroll.getContent();
                        double alto = contenido.getBoundsInLocal().getHeight(), visible = scroll.getViewportBounds().getHeight();
                        if (alto > visible) {
                            var b = contenido.sceneToLocal(sp.localToScene(sp.getBoundsInLocal()));
                            scroll.setVvalue(Math.min(1, Math.max(0, (b.getMinY() - visible / 3) / (alto - visible))));
                        }
                        break;
                    }
                }
            });
            espera.play();
        }
    }

    /** Marks the warning the 1-minute check already closed (see {@link #checkInactivity}). */
    private static final String CERRADO_POR_TIEMPO = "sibim.cerradoPorTiempo";

    /** The screen and its search, to come back to them on signing in again (DondeEstabas). */
    private void recordarDondeEstaba(Usuario me) {
        String busqueda = null;
        if (contentArea != null && contentArea.lookup("#searchField") instanceof TextField tf) busqueda = tf.getText();
        com.sibim.session.DondeEstabas.recordar(me.getId(), vistaActual, busqueda);
    }

    /** After a session closed for inactivity: back to that screen and its search, not to Inicio.
     *  @return whether it went there */
    private boolean regresarDondeEstaba() {
        Usuario yo = SessionManager.getCurrentUser();
        var lugar = com.sibim.session.DondeEstabas.tomar(yo != null ? yo.getId() : null).orElse(null);
        if (lugar == null || "dashboard".equals(lugar.vista()) || navRegistry.byView(lugar.vista()).isEmpty()) return false;
        if (!SessionManager.isAdmin() && navRegistry.byView(lugar.vista()).map(NavItem::adminOnly).orElse(false)) return false;
        if (lugar.busqueda() != null && "productos".equals(lugar.vista()))
            com.sibim.session.NavigationContext.setPendingBusqueda(lugar.busqueda());
        navigateToView(lugar.vista());
        String nombre = navRegistry.byView(lugar.vista()).map(NavItem::button).map(Button::getText).orElse(lugar.vista());
        Runnable avisar = () -> NotificacionUtil.info(contentArea.getScene(),
            "Regresaste a " + nombre + ", donde estabas antes de que se cerrara la sesión");
        if (contentArea.getScene() != null) javafx.application.Platform.runLater(avisar);
        else contentArea.sceneProperty().addListener(new javafx.beans.value.ChangeListener<>() {
            @Override public void changed(javafx.beans.value.ObservableValue<? extends javafx.scene.Scene> o,
                                          javafx.scene.Scene a, javafx.scene.Scene s) {
                if (s == null) return;
                contentArea.sceneProperty().removeListener(this);
                javafx.application.Platform.runLater(avisar);
            }
        });
        return true;
    }

    private VBox buildInactivityBody(Label lblCountdown) {
        Label lblHint = new Label("Presiona \"Continuar sesión\" para seguir trabajando.");
        lblHint.getStyleClass().add("muted-sm");
        lblHint.setWrapText(true);
        VBox body = new VBox(14, lblCountdown, lblHint);
        body.setPadding(new Insets(24, 24, 20, 24));
        body.setAlignment(javafx.geometry.Pos.CENTER);
        return body;
    }

    private void handleInactivityResult(javafx.scene.control.ButtonType r,
                                        javafx.scene.control.ButtonType btnContinuar,
                                        Timeline countdown) {
        countdown.stop();
        if (r == btnContinuar) {
            lastActivityMs = System.currentTimeMillis();
            inactivityWarned = false;
            NotificacionUtil.info(contentArea.getScene(), "Sesión extendida — bienvenido de vuelta");
        } else {
            log.info("Usuario cerró sesión desde el aviso de inactividad");
            auditRepo.logEnFondo("sesion",
                SessionManager.getCurrentUser() != null ? SessionManager.getCurrentUser().getId() : null,
                SessionManager.getCurrentUser() != null ? SessionManager.getCurrentUser().getNombre() : null,
                "logout", "Cierre de sesión desde aviso de inactividad");
            // Also when the countdown reached zero by itself: nobody was there to choose.
            if (SessionManager.getCurrentUser() != null) recordarDondeEstaba(SessionManager.getCurrentUser());
            // Stop timers + clear instance before showLogin() so the old sessionGuard
            // timeline doesn't keep firing after the user is on the login screen.
            stopTimers();
            instance = null;
            SessionManager.logout();
            cerrarVentanasAbiertas();
            try { MainApp.showLogin(); } catch (Exception ex) { log.error("Error al cerrar sesión", ex); }
        }
    }

    private void setupKeyboardShortcuts(javafx.scene.Scene scene) {
        var a = scene.getAccelerators();
        navRegistry.installAccelerators(scene, SessionManager::isAdmin);
        a.put(new KeyCodeCombination(KeyCode.F5),                                   () -> refreshCurrentView());
        a.put(new KeyCodeCombination(KeyCode.R, KeyCombination.CONTROL_DOWN),      () -> refreshCurrentView());
        a.put(new KeyCodeCombination(KeyCode.F, KeyCombination.CONTROL_DOWN),      () -> focusCurrentSearch(scene));
        a.put(new KeyCodeCombination(KeyCode.K, KeyCombination.CONTROL_DOWN),      this::onCommandPalette);
        a.put(new KeyCodeCombination(KeyCode.N, KeyCombination.CONTROL_DOWN), () -> {
            NavigationContext.setPendingNuevoBien();
            navigateToView("productos");
        });
        a.put(new KeyCodeCombination(KeyCode.F1), () -> MainShortcutHelpDialog.show());
        a.put(new KeyCodeCombination(KeyCode.F2), () -> onShowTutorial());
        // Text size as in any browser: the «+» key of the row or of the number pad.
        // (Ctrl+0 is Auditoría, so «Normal» is in the account menu.)
        Runnable mas = () -> ponerTamanoTexto(AccessibilityUtils.getTextScaleIndex() + 1);
        Runnable menos = () -> ponerTamanoTexto(AccessibilityUtils.getTextScaleIndex() - 1);
        for (KeyCode k : new KeyCode[]{KeyCode.PLUS, KeyCode.ADD, KeyCode.EQUALS})
            a.put(new KeyCodeCombination(k, KeyCombination.SHORTCUT_DOWN), mas);
        for (KeyCode k : new KeyCode[]{KeyCode.MINUS, KeyCode.SUBTRACT})
            a.put(new KeyCodeCombination(k, KeyCombination.SHORTCUT_DOWN), menos);
    }

    private void focusCurrentSearch(javafx.scene.Scene scene) {
        if (scene == null) return;
        javafx.scene.Node found = scene.lookup("#searchField");
        if (found instanceof TextField tf) {
            tf.requestFocus();
            tf.selectAll();
        }
    }

    @FXML
    private void onGlobalSearch() { onCommandPalette(); }

    private void onCommandPalette() {
        javafx.stage.Stage stage = (javafx.stage.Stage) contentArea.getScene().getWindow();
        List<SearchPaletteDialog.NavEntry> navEntries = navRegistry.paletteEntries(SessionManager.isAdmin());

        // Lists that start empty, so the window opens at once with the screens to go to; the data
        // arrives while it is open and what was already typed is searched again.
        javafx.collections.ObservableList<Producto>  mProductos  = javafx.collections.FXCollections.observableArrayList();
        javafx.collections.ObservableList<Resguardo> mResguardos = javafx.collections.FXCollections.observableArrayList();
        javafx.collections.ObservableList<Prestamo>  mPrestamos  = javafx.collections.FXCollections.observableArrayList();
        var cargando = new javafx.beans.property.SimpleBooleanProperty(true);
        java.util.Map<String, java.util.Set<String>> antes = new java.util.HashMap<>();

        AppExecutor.submit(() -> {
            try { var d = alertProductoService.getAll();
                  javafx.application.Platform.runLater(() -> mProductos.addAll(d)); }
            catch (Exception e) { log.warn("Palette: no se pudieron cargar bienes", e); }
            try { var d = alertProductoService.numerosAnteriores();
                  javafx.application.Platform.runLater(() -> antes.putAll(d)); }
            catch (Exception e) { log.warn("Palette: no se pudieron cargar los números de antes", e); }
            javafx.application.Platform.runLater(() -> cargando.set(false));
            if (!SessionManager.isAdmin()) return;   // resguardos and préstamos are Patrimonio's screens
            try { var d = new ResguardoService().getAll();
                  javafx.application.Platform.runLater(() -> mResguardos.addAll(d)); }
            catch (Exception e) { log.warn("Palette: no se pudieron cargar resguardos", e); }
            try { var d = prestamoService.getAll();
                  javafx.application.Platform.runLater(() -> mPrestamos.addAll(d)); }
            catch (Exception e) { log.warn("Palette: no se pudieron cargar préstamos", e); }
        });

        new SearchPaletteDialog(mProductos, mResguardos, mPrestamos, navEntries, cargando, antes,
            new SearchPaletteDialog.Destinos(
                producto -> {
                    NavigationContext.setPendingProductId(producto.getId());
                    navigateTo("productos", btnProductos);
                },
                busqueda -> {
                    NavigationContext.setPendingBusqueda(busqueda);
                    navigateTo("productos", btnProductos);
                },
                area -> {
                    NavigationContext.setPendingAreaFilter(area);
                    navigateTo("productos", btnProductos);
                },
                rsg -> {
                    NavigationContext.setPendingBusqueda(rsg.getNumero());
                    navigateToView("resguardos");
                },
                prs -> {
                    NavigationContext.setPendingBusqueda(prs.getNumero());
                    navigateToView("prestamos");
                })).show(stage);
    }

    /** A nav entry still on screen: a visible button, or the StackPane that pairs one with its badge. */
    private static boolean muestraUnBoton(javafx.scene.Node n) {
        if (!n.isVisible()) return false;
        if (n instanceof Button) return true;
        return n instanceof javafx.scene.Parent p
            && p.getChildrenUnmodifiable().stream().anyMatch(MainController::muestraUnBoton);
    }

    private void setupNavHover(Button... buttons) {
        for (Button btn : buttons) {
            if (btn == null) continue;
            btn.setOnMouseEntered(e -> {
                if (btn == sidebarManager.getActive()) return;
                Timeline prev = navHoverAnims.get(btn);
                if (prev != null) prev.stop();
                Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO,
                        new KeyValue(btn.translateXProperty(), btn.getTranslateX())),
                    new KeyFrame(Duration.millis(170),
                        new KeyValue(btn.translateXProperty(), 6.0, Interpolator.EASE_OUT))
                );
                navHoverAnims.put(btn, t);
                com.sibim.util.AnimationUtils.reproducir(t);
            });
            btn.setOnMouseExited(e -> {
                if (btn == sidebarManager.getActive()) return;
                Timeline prev = navHoverAnims.get(btn);
                if (prev != null) prev.stop();
                Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO,
                        new KeyValue(btn.translateXProperty(), btn.getTranslateX())),
                    new KeyFrame(Duration.millis(210),
                        new KeyValue(btn.translateXProperty(), 0.0, Interpolator.EASE_OUT))
                );
                navHoverAnims.put(btn, t);
                com.sibim.util.AnimationUtils.reproducir(t);
            });
        }
    }

    private void refreshCurrentView() {
        ProductoService.invalidarListaEnMemoria();   // F5 = really ask the database again
        // Re-navigate to the current active view to trigger a refresh
        if (sidebarManager.getActive() != null) sidebarManager.getActive().fire();
    }

    @FXML
    private void onShowShortcuts() { MainShortcutHelpDialog.show(); }

    private void refreshNotifBadge() {
        NotificationCenter.refreshBadge(notifBadge, alertProductoService, prestamoService);
    }

    /** Called from child controllers (e.g. Alertas → Movimientos). */
    public void navigateTo(String view) { navigateToView(view); }

    /**
     * Called by the {@link com.sibim.util.BarcodeScanner} when a USB HID scanner
     * reads a barcode or QR code (etiqueta, ficha, any printed document that
     * carries the bien's código), from any screen. A código that matches a bien
     * opens its ficha straight away — details, photo, resguardante, history and
     * "Imprimir ficha". Anything else falls back to searching it in Bienes.
     */
    /** A scanned bien opens its ficha técnica (PDF, same as "Ficha técnica" in
     *  Bienes), by its código or by its old inventory number; anything else, or an
     *  old number several bienes had, is searched in Bienes. */
    private void handleBarcodeScan(String codigo) {
        javafx.scene.Scene scene = contentArea.getScene();
        String leido = com.sibim.util.QrUtils.codigoLeido(codigo);
        DialogUtil.runAsync(
            // Not a SIBIM código: the old number on the labels still stuck on the bienes.
            () -> {
                java.util.Optional<Producto> porCodigo = alertProductoService.findByCodigo(leido);
                return porCodigo.isPresent() ? List.of(porCodigo.get())
                    : alertProductoService.findByInventarioAnterior(leido);
            },
            hallados -> {
                if (hallados.size() > 1) {
                    NotificacionUtil.info(scene, "Escaneado: " + leido + " — es el número anterior de "
                        + hallados.size() + " bienes; se muestran en Bienes");
                    buscarEnBienes(leido);
                } else if (hallados.size() == 1) {
                    Producto bien = hallados.get(0);
                    avisarSiEraDeOtro(scene, leido, bien);
                    if (!leido.equalsIgnoreCase(bien.getCodigo()))
                        NotificacionUtil.info(scene, "Escaneado: " + leido + " — número anterior de " + bien.getCodigo());
                    MovimientoService movimientos = new MovimientoService();
                    DialogUtil.runAsyncWithProgress(scene, "Abriendo ficha técnica de " + bien.getCodigo() + "…",
                        () -> com.sibim.service.ReporteService.getInstance()
                            .exportFichaTecnica(bien, movimientos.getByProducto(bien.getId())),
                        ficha -> com.sibim.util.ArchivoUtil.abrir(ficha, scene),
                        e -> {   // no PDF (e.g. no viewer): the on-screen ficha
                            log.warn("No se pudo abrir la ficha técnica de {}", bien.getCodigo(), e);
                            com.sibim.controller.dialogs.ProductoDetailDialog.show(bien, scene, movimientos, log);
                        });
                } else {
                    NotificacionUtil.info(scene, "Escaneado: " + leido + " — no es el código ni el número anterior de un bien, se busca en Bienes");
                    buscarEnBienes(leido);
                }
            },
            e -> buscarEnBienes(leido));
    }

    /** A paper or label printed before the números changed (9-dic-2026, or a transfer) says the
     *  número of another bien: the ficha that opens is of who has it now. */
    private void avisarSiEraDeOtro(javafx.scene.Scene scene, String leido, Producto bien) {
        DialogUtil.runAsync(() -> alertProductoService.tuvieronElNumero(leido),
            otros -> otros.stream().filter(o -> !o.getId().equals(bien.getId())).findFirst().ifPresent(o ->
                NotificacionUtil.advertencia(scene, "Si la etiqueta es de antes, el " + leido.toUpperCase() + " de entonces es ahora el "
                    + o.getCodigo() + ": " + (o.getNombre().length() > 60 ? o.getNombre().substring(0, 59).strip() + "…" : o.getNombre()))),
            e -> log.debug("No se pudo ver quién tenía antes el {}", leido, e));
    }

    private void buscarEnBienes(String texto) {
        navigateToView("productos");
        javafx.application.Platform.runLater(() -> {
            if (currentController instanceof ProductosController productosCtrl) {
                productosCtrl.buscarPorCodigo(texto);
            }
        });
    }
}
