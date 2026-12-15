package com.sibim.controller;

import com.sibim.controller.dialogs.PanelEjecutivoDialog;
import com.sibim.model.Movimiento;
import com.sibim.model.Producto;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.service.DashboardService;
import com.sibim.service.MovimientoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.AppExecutor;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.beans.value.ChangeListener;
import javafx.concurrent.Task;
import javafx.util.Duration;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

public class DashboardController implements Refreshable {

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);

    private final ProductoService productoService = new ProductoService();
    private final MovimientoService movimientoService = new MovimientoService();

    // ── Stats cards ──────────────────────────────────────────────────
    @FXML private Label lblTotalBienes;
    @FXML private Label lblValorTotal;
    @FXML private Label lblMovimientosHoy;
    @FXML private Label lblCategorias;
    @FXML private VBox  cardValorTotal;
    @FXML private VBox  cardMovimientosHoy;
    @FXML private VBox  cardCategorias;
    @FXML private Label hintMovimientosHoy;
    @FXML private Label hintCategorias;
    @FXML private Label tituloMovimientosHoy;
    @FXML private Label tituloCategorias;
    @FXML private FontIcon icoMovimientosHoy;
    @FXML private FontIcon icoCategorias;

    // ── Banner ───────────────────────────────────────────────────────
    @FXML private Label lblBienvenida;
    @FXML private Label lblUsuario;
    @FXML private Label lblOrgBanner;
    @FXML private Label lblFechaDia;
    @FXML private Label lblFechaMes;
    @FXML private HBox  alertBanner;
    @FXML private Label lblAlertBannerText;
    @FXML private Label  lblStatsActualizacion;
    @FXML private Button btnRefreshDash;
    @FXML private Button btnPanelEjecutivo;

    // ── Help badges ("?") ────────────────────────────────────────────
    @FXML private Label helpStats;
    @FXML private Label helpTotalBienes;
    @FXML private Label helpValorTotal;
    @FXML private Label helpMovimientosHoy;
    @FXML private Label helpCategorias;
    @FXML private Label helpAnalisis;

    // ── Charts ───────────────────────────────────────────────────────
    @FXML private LineChart<String, Number>           chartMovimientos;
    @FXML private VBox                                categoriaValorBox;
    @FXML private VBox                                cardValorCategoria;
    @FXML private VBox                                pieEmptyState;
    @FXML private Button         btnToggleAnalisis;
    @FXML private FontIcon       iconToggleAnalisis;

    // ── Layout ───────────────────────────────────────────────────────
    @FXML private ScrollPane rootScrollPane;
    @FXML private GridPane statsGrid;
    @FXML private TableView<Movimiento> tablaReciente;
    @FXML private Label lblCountReciente;
    @FXML private VBox  dashBanner;
    @FXML private HBox  chartsRow;
    @FXML private VBox  activityCard;
    @FXML private HBox  tituloActividad;
    @FXML private HBox  tituloAnalisis;
    @FXML private Button btnVerTodos;
    @FXML private Label lblUltimos7;
    @FXML private VBox  cardMovSemana;
    @FXML private VBox  cardPersonas;
    @FXML private HBox  quickActionsRow;
    @FXML private VBox  cardNuevoBien;
    @FXML private VBox  cardNuevaEntrada;
    @FXML private VBox  miAreaSection;

    private boolean chartsVisible = true;
    /** An área's Inicio is about its bienes and its people; the movimientos are Patrimonio's. */
    private final boolean deArea = !SessionManager.isAdmin();
    /** "Pendientes de tu área": only for an área account (null for Patrimonio). */
    private MiAreaPanel miArea;
    @FXML private VBox porHacerSection;
    @FXML private VBox anillosCard;
    @FXML private javafx.scene.layout.HBox anillosBox;
    @FXML private Label helpAnillos;

    private final DashboardService dashboardService = new DashboardService();
    private final ConfiguracionRepository configRepo = new ConfiguracionRepository();
    private final ReporteService reporteService = ReporteService.getInstance();

    private DashboardService.Resumen lastResumen;
    private Timeline autoRefresh;
    private ChangeListener<Scene> sceneReadyListener;
    private boolean chartsFirstLoad = true;
    private DashboardChartBuilder chartBuilder;

    @FXML
    public void initialize() {
        var user = SessionManager.getCurrentUser();
        if (user != null) lblUsuario.setText(user.getNombre());
        lblBienvenida.setText(getBienvenida());
        loadOrgNameAsync();
        setupDateBanner();

        new DashboardTablaRecienteSetup(tablaReciente, productoService, movimientoService, log).setup();
        chartBuilder = new DashboardChartBuilder(
            chartMovimientos, categoriaValorBox, pieEmptyState, this::navigarA);

        setupHelpBadges();
        setupPermissions();
        if (!SessionManager.isAdmin() && miAreaSection != null)
            miArea = new MiAreaPanel(miAreaSection, productoService, movimientoService, log, this::cifrasDelArea);
        if (com.sibim.session.Permisos.editaFichaCompleta() && porHacerSection != null)
            new PorHacerPanel(porHacerSection);
        setupSceneReadyListener();
        if (btnToggleAnalisis != null) btnToggleAnalisis.setText("Ocultar");
    }

    @FXML
    private void onToggleAnalisis() {
        chartsVisible = !chartsVisible;
        if (chartsRow != null) {
            chartsRow.setVisible(chartsVisible);
            chartsRow.setManaged(chartsVisible);
        }
        if (iconToggleAnalisis != null)
            iconToggleAnalisis.setIconLiteral(chartsVisible ? "mdi2c-chevron-up" : "mdi2c-chevron-down");
        if (btnToggleAnalisis != null)
            btnToggleAnalisis.setText(chartsVisible ? "Ocultar" : "Mostrar");
    }

    private void loadOrgNameAsync() {
        if (lblOrgBanner == null) return;
        DialogUtil.runAsync(
            () -> {
                ConfiguracionRepository cr = new ConfiguracionRepository();
                return cr.get("nombre_ayuntamiento", "H. Ayuntamiento de Ixmiquilpan")
                     + "  ·  Bienes Municipales";
            },
            txt -> { if (lblOrgBanner != null) lblOrgBanner.setText(txt); },
            e -> {}
        );
    }

    private void setupDateBanner() {
        LocalDate hoy = LocalDate.now();
        String[] meses = {"Enero","Febrero","Marzo","Abril","Mayo","Junio",
                          "Julio","Agosto","Septiembre","Octubre","Noviembre","Diciembre"};
        if (lblFechaDia != null) lblFechaDia.setText(String.valueOf(hoy.getDayOfMonth()));
        if (lblFechaMes != null) lblFechaMes.setText(meses[hoy.getMonthValue()-1] + " " + hoy.getYear());
    }

    private void setupHelpBadges() {
        for (Label badge : new Label[]{ helpStats, helpTotalBienes, helpValorTotal,
                helpMovimientosHoy, helpCategorias, helpAnalisis, helpAnillos }) {
            if (badge != null) DialogUtil.enableClickToShowTooltip(badge);
        }
    }

    private void setupPermissions() {
        // "Nueva entrada": movimientos are Patrimonio's (admin). "Nuevo bien": also a
        // secretaría's, in its own áreas (8-dic-2026); not a dirección's.
        boolean canEdit = SessionManager.isAdmin();
        if (!com.sibim.session.Permisos.daDeAltaBienes() && cardNuevoBien != null) {
            cardNuevoBien.setVisible(false); cardNuevoBien.setManaged(false);
        }
        if (!canEdit) {
            if (cardNuevaEntrada != null) { cardNuevaEntrada.setVisible(false); cardNuevaEntrada.setManaged(false); }
            setupInicioDelArea();
        }
        // A dirección doesn't see amounts: no "Valor patrimonial" card showing "—";
        // the other three share the row instead of leaving a gap.
        if (!com.sibim.session.Permisos.veValores() && cardValorTotal != null && statsGrid != null) {
            statsGrid.getChildren().remove(cardValorTotal);
            for (javafx.scene.Node n : statsGrid.getChildren()) {
                Integer col = GridPane.getColumnIndex(n);
                if (col != null && col > 1) GridPane.setColumnIndex(n, col - 1);
            }
            statsGrid.getColumnConstraints().remove(statsGrid.getColumnConstraints().size() - 1);
            statsGrid.getColumnConstraints().forEach(c -> c.setPercentWidth(100.0 / 3));
        }
        // For Patrimonio, the total and its value, and beside them how far along the inventory is:
        // «0 movimientos» and «18 categorías» were half of the row (1-dic-2026). Both are in the menu.
        if (anillosCard != null && com.sibim.session.Permisos.editaFichaCompleta() && !com.sibim.db.DatabaseConfig.isDemoMode()) {
            statsGrid.getChildren().removeAll(cardMovimientosHoy, cardCategorias);
            statsGrid.getColumnConstraints().remove(2, statsGrid.getColumnConstraints().size());
            statsGrid.getColumnConstraints().forEach(c -> c.setPercentWidth(50));
            javafx.scene.layout.HBox.setHgrow(statsGrid, javafx.scene.layout.Priority.SOMETIMES);
            javafx.scene.layout.HBox.setHgrow(anillosCard, javafx.scene.layout.Priority.ALWAYS);
            statsGrid.setMinWidth(330);
            statsGrid.prefWidthProperty().bind(((javafx.scene.layout.HBox) statsGrid.getParent()).widthProperty().multiply(0.36));
            statsGrid.maxWidthProperty().bind(statsGrid.prefWidthProperty());
            anillosCard.setVisible(true);
            anillosCard.setManaged(true);
        }
        if (btnPanelEjecutivo != null) {
            boolean isAdmin = SessionManager.isAdmin();
            btnPanelEjecutivo.setVisible(isAdmin);
            btnPanelEjecutivo.setManaged(isAdmin);
        }
    }

    /** The Inicio of an área (12-dic-2026). «Movimientos hoy 0» and «Categorías activas 2» were half
     *  of its figures, the lower half of the screen was a flat chart of movimientos, and «Ver todos →»
     *  did nothing: Movimientos is a screen of Patrimonio. In their place, how many people have its
     *  bienes, who they are, and which bienes are in bad shape. */
    private void setupInicioDelArea() {
        convertir(cardMovimientosHoy, tituloMovimientosHoy, "PERSONAS CON BIENES", icoMovimientosHoy,
            "mdi2a-account-group-outline", helpMovimientosHoy,
            "Las personas que tienen bienes de tu área a su nombre, en su resguardo.");
        convertir(cardCategorias, tituloCategorias, "EN MAL ESTADO", icoCategorias,
            "mdi2a-alert-circle-outline", helpCategorias,
            "Los que dicen Malo o Deficiente en su estado físico: para repararlos o pedir su baja.");
        soloCifra(cardMovimientosHoy, hintMovimientosHoy, "");
        soloCifra(cardCategorias, hintCategorias, "");
        for (javafx.scene.Node n : new javafx.scene.Node[]{ cardMovSemana, btnVerTodos, lblUltimos7, tituloActividad, activityCard })
            mostrar(n, false);
        if (helpAnalisis != null && helpAnalisis.getTooltip() != null)
            helpAnalisis.getTooltip().setText(com.sibim.session.Permisos.veValores()
                ? "Quién tiene los bienes: cuántos están a nombre de cada persona. Valor por Categoría: cómo se reparte lo que costaron."
                : "Quién tiene los bienes: cuántos están a nombre de cada persona. Un clic en su nombre los abre en Bienes.");
    }

    private static void convertir(VBox card, Label titulo, String texto, FontIcon icono, String dibujo, Label ayuda, String explicacion) {
        if (card == null) return;
        titulo.setText(texto);
        icono.setIconLiteral(dibujo);
        if (ayuda != null && ayuda.getTooltip() != null) ayuda.getTooltip().setText(explicacion);
    }

    private static void mostrar(javafx.scene.Node n, boolean si) {
        if (n != null) { n.setVisible(si); n.setManaged(si); }
    }

    /** With the bienes MiAreaPanel already loaded for its pendientes. */
    private void cifrasDelArea(List<Producto> bienes) {
        List<PersonasDelArea.Persona> personas = PersonasDelArea.de(bienes);
        int cuantas = PersonasDelArea.cuantas(personas);
        int malos = (int) bienes.stream().filter(p -> p.getFechaBaja() == null
            && com.sibim.repository.ProductoRepository.malEstado(p.getEstadoFisico())).count();
        AnimationUtils.animateCount(lblMovimientosHoy, cuantas, 580);
        AnimationUtils.animateCount(lblCategorias, malos, 580);
        if (cuantas > 0) abre(cardMovimientosHoy, hintMovimientosHoy, "Ver quiénes →", FormatUtils.plural(cuantas, "persona", "personas") + " con bienes",
            () -> { if (!chartsVisible) onToggleAnalisis(); if (rootScrollPane != null) rootScrollPane.setVvalue(1); });
        else soloCifra(cardMovimientosHoy, hintMovimientosHoy, "");
        if (malos > 0) abre(cardCategorias, hintCategorias, "Ver cuáles →", FormatUtils.plural(malos, "bien", "bienes") + " en mal estado",
            () -> { NavigationContext.setPendingPestanaBienes(com.sibim.repository.ProductoFiltro.Pendiente.MAL_ESTADO.name()); navigarA("Productos"); });
        else soloCifra(cardCategorias, hintCategorias, bienes.isEmpty() ? "" : "Ninguno");
        if (cardPersonas != null) {
            mostrar(cardPersonas, cuantas > 0);
            mostrar(tituloAnalisis, cuantas > 0 || com.sibim.session.Permisos.veValores());   // nothing left under it
            if (cuantas > 0)
                PersonasDelArea.pintar(cardPersonas, personas, quien -> { NavigationContext.setPendingBusqueda(quien); navigarA("Productos"); },
                    quien -> FichaPersona.imprimirResguardo(quien, cardPersonas.getScene()));
        }
    }

    private static void abre(VBox card, Label hint, String texto, String accesible, Runnable accion) {
        if (card == null) return;
        hint.setText(texto);
        mostrar(hint, true);
        if (!card.getStyleClass().contains("rich-stat-card-clickable")) card.getStyleClass().add("rich-stat-card-clickable");
        card.setOnMouseClicked(e -> accion.run());
        card.setFocusTraversable(true);
        com.sibim.util.AccessibilityUtils.asButton(card, accesible + " — " + texto.replace(" →", "").toLowerCase());
    }

    /** A plain figure: nothing to open. */
    private static void soloCifra(VBox card, Label hint, String texto) {
        if (hint != null) { hint.setText(texto); mostrar(hint, !texto.isEmpty()); }
        if (card == null) return;
        card.setOnMouseClicked(null);
        card.setFocusTraversable(false);
        card.getStyleClass().remove("rich-stat-card-clickable");
        card.setAccessibleRole(javafx.scene.AccessibleRole.NODE);
        card.setAccessibleText(null);
    }

    private void setupSceneReadyListener() {
        sceneReadyListener = (obs, old, newScene) -> {
            if (newScene == null) return;
            statsGrid.sceneProperty().removeListener(sceneReadyListener);
            sceneReadyListener = null;
            javafx.application.Platform.runLater(() -> {
                if (rootScrollPane != null) rootScrollPane.setVvalue(0);
            });
            if (com.sibim.util.Entrada.enCurso()) {
                // Just signed in: the wine of the greeting becomes the band (MainApp) and the cards rise under it.
                if (dashBanner != null) {
                    dashBanner.setOpacity(0);
                    javafx.animation.PauseTransition aMasTardar = new javafx.animation.PauseTransition(Duration.millis(2600));
                    aMasTardar.setOnFinished(e -> dashBanner.setOpacity(1));
                    aMasTardar.play();
                }
                if (quickActionsRow != null) com.sibim.util.Entrada.suben(quickActionsRow.getChildren(), 430, 70);
                com.sibim.util.Entrada.suben(statsGrid.getChildren(), 570, 70);
                com.sibim.util.Entrada.llega(anillosCard, 0, 26, 420, 710);
            } else {
                if (dashBanner != null && !dashBanner.getChildren().isEmpty())
                    AnimationUtils.staggeredFadeInUp(dashBanner.getChildren(), 300, 70);
                AnimationUtils.staggeredFadeInUp(statsGrid.getChildren(), 280, 45);
                if (quickActionsRow != null) AnimationUtils.staggeredFadeInUp(quickActionsRow.getChildren(), 260, 40);
            }
            if (chartsRow      != null) chartsRow.setOpacity(0);
            if (activityCard   != null) activityCard.setOpacity(0);
            loadDataAsync();
            autoRefresh = new Timeline(
                new KeyFrame(Duration.minutes(10), e -> loadDataAsync()));
            autoRefresh.setCycleCount(Timeline.INDEFINITE);
            autoRefresh.play();
        };
        statsGrid.sceneProperty().addListener(sceneReadyListener);
    }

    private void loadDataAsync() {
        if (miArea != null) miArea.cargar();
        if (anillosCard != null && anillosCard.isManaged()) AvanceInventario.cargar(anillosBox);
        javafx.scene.Node vacio = tablaReciente == null ? null : tablaReciente.getPlaceholder();
        com.sibim.util.Esqueleto esqueleto = tablaReciente == null || !tablaReciente.getItems().isEmpty() ? null
            : com.sibim.util.Esqueleto.tabla(tablaReciente);
        if (esqueleto != null) tablaReciente.setPlaceholder(esqueleto);
        Task<DashboardService.Resumen> task = new Task<>() {
            @Override protected DashboardService.Resumen call() throws Exception {
                return dashboardService.getCachedOrFetch();
            }
            @Override protected void succeeded() {
                if (esqueleto != null) tablaReciente.setPlaceholder(vacio);
                updateUI(getValue());
            }
            @Override protected void failed() {
                if (esqueleto != null) tablaReciente.setPlaceholder(vacio);
                lblTotalBienes.setText("—");
                lblValorTotal.setText("Sin datos");
                if (statsGrid != null && statsGrid.getScene() != null)
                    NotificacionUtil.errorConAccion(statsGrid.getScene(),
                        "No se pudo cargar el resumen. Verifica la conexión.", "Reintentar", DashboardController.this::loadDataAsync);
            }
        };
        AppExecutor.submit(task);
    }

    private void updateUI(DashboardService.Resumen data) {
        lastResumen   = data;

        updateStatCards(data);
        updateAlertBanner(data);
        if (!deArea) chartBuilder.buildMovimientosChart(data.movSemana());
        // What the bienes are worth, category by category, is not shown to a dirección.
        boolean veValores = com.sibim.session.Permisos.veValores();
        if (cardValorCategoria != null) {
            cardValorCategoria.setVisible(veValores);
            cardValorCategoria.setManaged(veValores);
        }
        if (veValores) chartBuilder.buildCategoriaChart(data.catValores());
        updateTrendIndicator(data);
        updateNewBienesHint(data.stats().total());
        updateTableReciente(data);

        if (chartsFirstLoad) {
            chartsFirstLoad = false;
            if (chartsRow    != null) AnimationUtils.fadeInUp(chartsRow,    350, 0);
            if (activityCard != null) AnimationUtils.fadeInUp(activityCard, 350, 80);
        }
    }

    private void updateStatCards(DashboardService.Resumen data) {
        var stats = data.stats();
        AnimationUtils.animateCount(lblTotalBienes,    stats.total(),              750);
        if (!deArea) {   // an área's come with its bienes (cifrasDelArea)
            AnimationUtils.animateCount(lblMovimientosHoy, data.movHoy().size(),       580);
            AnimationUtils.animateCount(lblCategorias,     stats.categorias(),         580);
        }
        AnimationUtils.animateCount(lblValorTotal,
            // In centavos: it ended in «.00» next to the Organigrama's «.75» (1-dic-2026).
            AnimationUtils.centavos(stats.valorTotal()), 850,
            v -> com.sibim.session.Permisos.pesos(BigDecimal.valueOf(v, 2)));
        PauseTransition popDelay =
            new PauseTransition(Duration.millis(820));
        popDelay.setOnFinished(ev -> statsGrid.getChildren().forEach(AnimationUtils::statCardPop));
        popDelay.play();
        if (lblStatsActualizacion != null) {
            lblStatsActualizacion.setText("Actualizado " +
                FormatUtils.formatTime(LocalTime.now()));
            AnimationUtils.pulse(lblStatsActualizacion, 2);
        }
    }

    private void updateAlertBanner(DashboardService.Resumen data) {
        // Same numbers as the sidebar badge and the bell; the Alertas screen also
        // lists the garantías that expired long ago (ProductoService.porAvisar).
        java.util.List<Producto> porAvisar = ProductoService.porAvisar(data.garantias(), java.time.LocalDate.now());
        int garantias = porAvisar.size();
        int proximasRevisiones = data.proximasRevisiones().size();
        boolean showAlert = garantias > 0 || proximasRevisiones > 0;
        if (showAlert && lblAlertBannerText != null) {
            java.util.List<String> parts = new java.util.ArrayList<>();
            if (garantias > 0)
                parts.add(textoGarantias(porAvisar, java.time.LocalDate.now()));
            if (proximasRevisiones > 0)
                parts.add(proximasRevisiones + " con revisión próxima");
            String requieren = garantias + proximasRevisiones == 1 ? "requiere" : "requieren";
            lblAlertBannerText.setText(String.join("  ·  ", parts) + " — " + requieren + " atención");
            alertBanner.setAccessibleText(String.join(", ", parts) + " — " + requieren + " atención. Ver alertas");
        }
        alertBanner.setVisible(showAlert);
        alertBanner.setManaged(showAlert);
        if (showAlert) AnimationUtils.springIn(alertBanner);
    }

    /** «1 garantía vencida», «2 garantías por vencer», «1 garantía vencida · 2 por vencer» (11-dic-2026:
     *  it said «1 garantía por vencer» of one that had expired 93 days before; Alertas said «vencida»). */
    static String textoGarantias(java.util.List<Producto> garantias, java.time.LocalDate hoy) {
        long vencidas = garantias.stream()
            .filter(p -> p.getFechaVencimiento() != null && p.getFechaVencimiento().isBefore(hoy)).count();
        long porVencer = garantias.size() - vencidas;
        if (vencidas == 0) return porVencer + (porVencer != 1 ? " garantías por vencer" : " garantía por vencer");
        String v = vencidas + (vencidas != 1 ? " garantías vencidas" : " garantía vencida");
        return porVencer == 0 ? v : v + " · " + porVencer + " por vencer";
    }

    private void updateTrendIndicator(DashboardService.Resumen data) {
        if (deArea || lblMovimientosHoy == null || !(lblMovimientosHoy.getParent() instanceof VBox inner)) return;
        inner.getChildren().removeIf(n -> n instanceof Label l && l.getStyleClass().contains("trend-lbl"));
        long todayCount     = data.movHoy().size();
        LocalDate yesterday = LocalDate.now().minusDays(1);
        long yesterdayCount = data.movSemana().stream()
            .filter(m -> m.getCreadoEn().toLocalDate().equals(yesterday)).count();
        String arrow; String cls;
        if      (todayCount > yesterdayCount) { arrow = "▲"; cls = "trend-up"; }
        else if (todayCount < yesterdayCount) { arrow = "▼"; cls = "trend-eq"; }   // fewer isn't bad: not in red
        else                                  { arrow = "—"; cls = "trend-eq"; }
        long diff = Math.abs(todayCount - yesterdayCount);
        String diffStr = diff == 0 ? "igual que ayer"
            : (todayCount > yesterdayCount ? "+" : "-") + diff + " vs ayer";
        Label trendLbl = new Label(arrow + " " + diffStr);
        trendLbl.getStyleClass().addAll("trend-lbl", cls);
        int afterValue = inner.getChildren().indexOf(lblMovimientosHoy) + 1;
        inner.getChildren().add(Math.min(afterValue, inner.getChildren().size()), trendLbl);

        inner.getChildren().removeIf(n -> n instanceof Label l && l.getStyleClass().contains("muted-sm")
            && l.getText() != null && l.getText().contains("año pasado"));
        long movsActual   = data.movsAnioActual();
        long movsAnterior = data.movsAnioAnterior();
        if (movsAnterior > 0) {
            long yoyDiff = movsActual - movsAnterior;
            Label yoyLbl = new Label((yoyDiff >= 0 ? "+" : "") + yoyDiff + " vs año pasado");
            yoyLbl.getStyleClass().add("muted-sm");
            inner.getChildren().add(yoyLbl);
        }
    }

    /** «+N registrados este año» under the total; not when N is the total itself (27-nov-2026: the
     *  whole inventory was loaded in October and it said «+2,968» under «2,968»). */
    private void updateNewBienesHint(long total) {
        if (lblTotalBienes == null || !(lblTotalBienes.getParent() instanceof VBox bienesInner)) return;
        bienesInner.getChildren().removeIf(n -> n instanceof Label l
            && l.getText() != null && l.getText().contains("este año"));
        int anioActual = LocalDate.now().getYear();
        DialogUtil.runAsync(
            () -> productoService.countNuevosEnAnio(anioActual),
            nuevos -> {
                if (nuevos > 0 && nuevos < total) {
                    Label nuevosLbl = new Label("+" + com.sibim.util.FormatUtils.miles(nuevos) + " registrados este año");
                    nuevosLbl.getStyleClass().add("muted-sm");
                    bienesInner.getChildren().add(nuevosLbl);
                }
            },
            ex -> {}
        );
    }

    private void updateTableReciente(DashboardService.Resumen data) {
        if (tablaReciente == null) return;
        List<Movimiento> ultimos = data.movSemana().stream()
            .sorted((a, b) -> b.getCreadoEn().compareTo(a.getCreadoEn()))
            .limit(8).toList();
        tablaReciente.getItems().setAll(ultimos);
        if (deArea) {   // only when Patrimonio moved one of its bienes this week
            mostrar(tituloActividad, !ultimos.isEmpty());
            mostrar(activityCard, !ultimos.isEmpty());
        }
        AnimationUtils.staggerTableRows(tablaReciente);
        if (lblCountReciente != null) {
            int n = ultimos.size();
            lblCountReciente.setVisible(n > 0);
            lblCountReciente.setManaged(n > 0);
            if (n > 0) AnimationUtils.animateCount(lblCountReciente, n, 380);
            else       lblCountReciente.setText("");
        }
    }


    // ── Navigation ───────────────────────────────────────────────────

    @FXML
    private void onAccionNuevoBien() {
        NavigationContext.setPendingNuevoBien();
        navigarA("Productos");
    }

    @FXML
    private void onAccionNuevaEntrada() {
        NavigationContext.setPendingTransferir();
        navigarA("Movimientos");
    }

    @FXML
    private void onBusquedaGlobal() {
        Scene scene = statsGrid != null ? statsGrid.getScene() : null;
        if (scene == null) return;
        scene.getRoot().fireEvent(new KeyEvent(
            KeyEvent.KEY_PRESSED, "k", "k",
            KeyCode.K, false, true, false, false));
    }

    private void navigarA(String vista) {
        javafx.scene.Scene scene = null;
        if (statsGrid != null && statsGrid.getScene() != null) scene = statsGrid.getScene();
        else if (alertBanner != null && alertBanner.getScene() != null) scene = alertBanner.getScene();
        if (scene == null) return;
        String btnId = "#btn" + vista.substring(0, 1).toUpperCase() + vista.substring(1);
        javafx.scene.Node btn = scene.lookup(btnId);
        if (btn instanceof Button b) {
            PauseTransition delay =
                new PauseTransition(Duration.millis(80));
            delay.setOnFinished(ev -> b.fire());
            delay.play();
        }
    }

    @FXML private void onRefreshDash() { dashboardService.invalidateCache(); loadDataAsync(); }

    @FXML private void onVerProductos()    { navigarA("Productos"); }
    @FXML private void onVerMovimientos()  { navigarA("Movimientos"); }
    @FXML private void onVerReportes()     { navigarA("Reportes"); }
    @FXML private void onVerCategorias()   { navigarA("Categorias"); }
    @FXML private void onVerAlertas()      { navigarA("Alertas"); }



    // ── Helpers ──────────────────────────────────────────────────────

    public static String getBienvenida() {
        int hour = LocalTime.now().getHour();
        if (hour < 12) return "Buenos días,";
        if (hour < 19) return "Buenas tardes,";
        return "Buenas noches,";
    }

    @FXML
    private void onExportarDashboardPdf() {
        if (lastResumen == null) {
            NotificacionUtil.advertencia(statsGrid.getScene(),
                "Los datos del dashboard aún se están cargando, intenta en un momento");
            return;
        }
        final DashboardService.Resumen resumen = lastResumen;
        DialogUtil.runAsyncWithProgress(
            statsGrid.getScene(),
            "Generando PDF del dashboard…",
            () -> reporteService.exportDashboardPdf(resumen, null),
            file -> {
                if (file != null) DialogUtil.showExportResultDialog(statsGrid.getScene(), file);
            },
            ex -> {
                log.error("Error al exportar dashboard PDF", ex);
                NotificacionUtil.error(statsGrid.getScene(),
                    "No se pudo generar el PDF del dashboard");
            }
        );
    }

    @FXML
    private void onPanelEjecutivo() {
        PanelEjecutivoDialog.show(statsGrid.getScene(), dashboardService);
    }

    public void stopAutoRefresh() {
        if (autoRefresh != null) autoRefresh.stop();
        if (sceneReadyListener != null) {
            statsGrid.sceneProperty().removeListener(sceneReadyListener);
            sceneReadyListener = null;
        }
    }

}
