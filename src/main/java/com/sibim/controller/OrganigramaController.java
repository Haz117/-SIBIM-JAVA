package com.sibim.controller;

import com.sibim.config.Areas;
import com.sibim.model.Comodato;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.service.ComodatoService;
import com.sibim.service.MovimientoService;
import com.sibim.service.PrestamoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteEntregaRecepcionService;
import com.sibim.service.ReporteOrganigramaService;
import com.sibim.service.ResguardoService;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.SearchUtils;
import com.sibim.session.SessionManager;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.*;

public class OrganigramaController {

    private static final Logger log = LoggerFactory.getLogger(OrganigramaController.class);

    @FXML private TextField    searchField;
    @FXML private Button       btnClearSearch;
    @FXML private ToggleButton btnSoloAlertas;
    @FXML private ToggleButton btnVistaArbol;
    @FXML private ToggleButton btnVistaCards;
    @FXML private ToggleButton btnVistaTabla;
    @FXML private ToggleButton btnAcomodar;
    @FXML private Label lblVistaHint;
    @FXML private VBox         orgTree;
    @FXML private ProgressIndicator spinner;
    @FXML private Label lblStatAreas;
    @FXML private Label lblStatBienes;
    @FXML private Label lblStatTopArea;
    @FXML private VBox  statCardAreas;
    @FXML private VBox  statCardBienes;
    @FXML private VBox  statCardTop;
    @FXML private Label helpAreas;
    @FXML private Label helpBienes;
    @FXML private Label helpTopArea;
    @FXML private VBox  statCardValor;
    @FXML private Label lblStatValor;
    @FXML private Label helpValor;
    @FXML private Label helpResumen;
    @FXML private VBox  areaDistribCard;
    @FXML private VBox  areaDistribBox;
    @FXML private VBox  resumenBox;
    @FXML private Button btnToggleResumen;

    private static final java.util.prefs.Preferences STICKY =
        java.util.prefs.Preferences.userRoot().node("sibim/filters/organigrama");

    private final ProductoService                productoService    = new ProductoService();
    private final ReporteOrganigramaService      reporteService     = new ReporteOrganigramaService();
    private final MovimientoService              movimientoService  = new MovimientoService();
    private final ResguardoService               resguardoService   = new ResguardoService();
    private final PrestamoService                prestamoService    = new PrestamoService();
    private final ComodatoService                comodatoService    = new ComodatoService();
    private final com.sibim.service.AreaService  areaService        = new com.sibim.service.AreaService();
    private final ReporteEntregaRecepcionService entregaService     = new ReporteEntregaRecepcionService();

    private OrganigramaDataLoader dataLoader;
    private OrganigramaDialogs    dialogs;

    private Map<String, List<Producto>>                  productosPorArea  = new HashMap<>();
    private Map<String, List<com.sibim.model.Resguardo>> resguardosPorArea = new HashMap<>();
    private Map<String, List<Prestamo>>                  prestamosPorArea  = new HashMap<>();
    private Map<String, List<Comodato>>                  comodatosPorArea  = new HashMap<>();
    private Map<String, com.sibim.service.AvanceAreasService.Avance> avancePorArea = new HashMap<>();
    /** The bienes in a resguardo in force (null until loaded: then nothing is «sin resguardo»). */
    private java.util.Set<String> enResguardo;
    private boolean abrirAvanceAlCargar;
    @FXML private VBox avanceCard;
    private boolean soloAlertas = false;

    private enum ViewMode { ARBOL, CARDS, TABLA, ACOMODO }
    private ViewMode viewMode = ViewMode.ARBOL;

    @FXML private void onRefresh() { loadData(true); }

    @FXML private void onToggleSoloAlertas() {
        soloAlertas = btnSoloAlertas != null && btnSoloAlertas.isSelected();
        STICKY.putBoolean("soloAlertas", soloAlertas);
        rebuildCurrentView();
    }

    @FXML private void onVistaArbol()  { setViewMode(ViewMode.ARBOL);  rebuildCurrentView(); }
    @FXML private void onVistaCards()  { setViewMode(ViewMode.CARDS);  rebuildCurrentView(); }
    @FXML private void onVistaTabla()  { setViewMode(ViewMode.TABLA);  rebuildCurrentView(); }

    /** Toggle: on = the drag-and-drop board, off = back to the tree. */
    @FXML private void onAcomodar() {
        setViewMode(btnAcomodar.isSelected() ? ViewMode.ACOMODO : ViewMode.ARBOL);
        rebuildCurrentView();
    }

    private void setViewMode(ViewMode m) {
        viewMode = m;
        if (btnVistaArbol  != null) btnVistaArbol.setSelected(m == ViewMode.ARBOL);
        if (btnVistaCards  != null) btnVistaCards.setSelected(m == ViewMode.CARDS);
        if (btnVistaTabla  != null) btnVistaTabla.setSelected(m == ViewMode.TABLA);
        if (btnAcomodar    != null) btnAcomodar.setSelected(m == ViewMode.ACOMODO);
        if (lblVistaHint   != null) lblVistaHint.setText(switch (m) {
            case ARBOL   -> "Abre cada sección para ver sus bienes";
            case CARDS   -> "Clic en un área para ver sus bienes";
            case TABLA   -> "Doble clic en un área para ver sus bienes";
            case ACOMODO -> "Arrastra una dirección a otra área";
        });
    }

    private void rebuildCurrentView() {
        String filter = searchField.getText() != null ? searchField.getText() : "";
        switch (viewMode) {
            case CARDS -> buildCardView(filter);
            case TABLA -> buildTableView(filter);
            case ACOMODO -> new OrganigramaAcomodoBuilder(productosPorArea, this::moverDireccion).build(orgTree, filter);
            default    -> buildTree(filter);
        }
    }

    @FXML
    public void initialize() {
        dataLoader = new OrganigramaDataLoader(productoService, resguardoService, prestamoService, comodatoService, log);
        dialogs    = new OrganigramaDialogs(movimientoService, reporteService, entregaService, log);

        for (Label badge : new Label[]{ helpAreas, helpBienes, helpTopArea, helpValor, helpResumen }) {
            if (badge != null) DialogUtil.enableClickToShowTooltip(badge);
        }
        if (btnToggleResumen != null && resumenBox != null)
            DialogUtil.makeCollapsible("organigrama.resumen.colapsado", btnToggleResumen, resumenBox,
                "Mostrar resumen", "Ocultar resumen");

        // On a narrow window (or with large text) the hint gives way first, so
        // the buttons keep their names instead of shrinking to "Expan…".
        if (lblVistaHint != null && lblVistaHint.getParent() instanceof HBox barra)
            barra.widthProperty().addListener((o, a, ancho) -> {
                double necesario = barra.getInsets().getLeft() + barra.getInsets().getRight()
                    + 220   // the search field, which shrinks down to this
                    + barra.getSpacing() * (barra.getChildren().size() - 1);
                for (javafx.scene.Node n : barra.getChildren())
                    if (!(n instanceof StackPane) && (n.isManaged() || n == lblVistaHint))
                        necesario += n.prefWidth(-1);
                boolean cabe = ancho.doubleValue() >= necesario;
                lblVistaHint.setVisible(cabe);
                lblVistaHint.setManaged(cabe);
            });

        // Re-parenting changes who sees which bienes: Patrimonio only.
        if (btnAcomodar != null) {
            btnAcomodar.setMinWidth(Region.USE_PREF_SIZE);   // the toolbar is tight: never squeeze it to a blank pill
            if (!SessionManager.isAdmin()) { btnAcomodar.setVisible(false); btnAcomodar.setManaged(false); }
        }

        String stickySearch = STICKY.get("search", "");
        if (!stickySearch.isBlank() && searchField != null) searchField.setText(stickySearch);
        soloAlertas = STICKY.getBoolean("soloAlertas", false);
        if (btnSoloAlertas != null) btnSoloAlertas.setSelected(soloAlertas);

        SearchUtils.debounce(searchField, 280, q -> { STICKY.put("search", q == null ? "" : q); rebuildCurrentView(); });
        if (btnClearSearch != null) {
            searchField.textProperty().addListener((obs, o, n) -> btnClearSearch.setVisible(!n.isBlank()));
            btnClearSearch.setOnAction(e -> { searchField.clear(); STICKY.put("search", ""); searchField.requestFocus(); });
        }
        // «Probarlo ahora» in Novedades: the avance window, once the data is in.
        abrirAvanceAlCargar = "avance".equals(com.sibim.session.NavigationContext.consumePendingAbrir());
        loadData(false);
        AnimationUtils.staggeredFadeInUp(
            List.of(statCardAreas, statCardBienes, statCardTop, statCardValor), 300, 55);
        Platform.runLater(() -> { if (searchField != null) searchField.requestFocus(); });

        searchField.sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) return;
            scene.getAccelerators().put(
                new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F,
                    javafx.scene.input.KeyCombination.CONTROL_DOWN),
                () -> { searchField.requestFocus(); searchField.selectAll(); });
            scene.getAccelerators().put(
                new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F5),
                () -> loadData(true));
        });
    }

    private void loadData(boolean showSuccessToast) {
        spinner.setVisible(true); spinner.setManaged(true);
        com.sibim.util.Esqueleto esqueleto = orgTree.getChildren().isEmpty() ? com.sibim.util.Esqueleto.renglones() : null;
        if (esqueleto != null) orgTree.getChildren().add(esqueleto);
        dataLoader.load(
            data -> {
                productosPorArea  = data.productosPorArea();
                resguardosPorArea = data.resguardosPorArea();
                prestamosPorArea  = data.prestamosPorArea();
                comodatosPorArea  = data.comodatosPorArea();
                avancePorArea     = data.avance();
                enResguardo       = data.enResguardo();
                if (avanceCard != null) AvanceAreaView.llenarTarjeta(avanceCard, avancePorArea, this::onAvanceAreas);
                spinner.setVisible(false); spinner.setManaged(false);
                rebuildCurrentView();
                updateStats();
                if (showSuccessToast)
                    NotificacionUtil.info(searchField.getScene(), "Organigrama actualizado");
                if (abrirAvanceAlCargar) {
                    abrirAvanceAlCargar = false;
                    Platform.runLater(this::onAvanceAreas);
                }
            },
            e -> {
                log.error("No se pudo cargar el organigrama", e);
                spinner.setVisible(false); spinner.setManaged(false);
                orgTree.getChildren().remove(esqueleto);
                NotificacionUtil.errorConAccion(searchField.getScene(), "No se pudo cargar el organigrama", "Reintentar", () -> loadData(false));
            }
        );
    }

    private void buildTree(String filter) {
        new OrganigramaTreeBuilder(
            productosPorArea, resguardosPorArea, soloAlertas,
            prestamosPorArea, comodatosPorArea,
            (name, prods, soloAlerts) -> dialogs.showAreaProductsDialog(name, prods, soloAlerts, searchField.getScene()),
            (name, rsgs)   -> dialogs.showResguardosAreaDialog(name, rsgs, searchField.getScene()),
            (name, prests) -> dialogs.showPrestamosAreaDialog(name, prests, searchField.getScene()),
            (name, comods) -> dialogs.showComodatosAreaDialog(name, comods, searchField.getScene())
        ).conAvance(avancePorArea, () -> loadData(false)).build(orgTree, filter);
    }

    /** Every área's three phases (1 sesión, 2 revisión, 3 etiquetas). */
    @FXML private void onAvanceAreas() {
        AvanceAreaView.mostrarTodas(avancePorArea, () -> loadData(false));
    }

    private void buildCardView(String filter) {
        orgTree.getChildren().clear();
        String q = filter == null ? "" : filter.toLowerCase();

        List<VBox> tarjetas = new ArrayList<>();
        for (Map.Entry<String, List<Producto>> entry : rollupByTopLevelArea().entrySet()) {
            String areaName = entry.getKey();
            List<Producto> areaProds = entry.getValue();

            if (!q.isBlank() && !areaName.toLowerCase().contains(q)
                    && areaProds.stream().noneMatch(p ->
                        p.getNombre().toLowerCase().contains(q)
                        || (p.getCodigo() != null && p.getCodigo().toLowerCase().contains(q))))
                continue;

            int alertas = (int) areaProds.stream()
                .filter(p -> p.getEstado() == com.sibim.model.enums.EstadoProducto.VENCIDO)
                .count();
            // «Solo alertas» is on the bar of every view; the cards didn't hear it.
            if (soloAlertas && alertas == 0) continue;
            tarjetas.add(tarjeta(areaName, areaProds, alertas));
        }

        if (tarjetas.isEmpty()) {
            FontIcon icon = new FontIcon("mdi2o-office-building-outline");
            icon.setIconSize(44);
            icon.getStyleClass().add("empty-icon-lg");
            Label msg = new Label(soloAlertas && q.isBlank() ? "Ninguna secretaría tiene alertas"
                : q.isBlank() ? "No hay áreas con bienes registrados"
                : "No se encontraron áreas para \"" + filter + "\"");
            msg.getStyleClass().add("empty-state-msg");
            Label hint = new Label(soloAlertas && q.isBlank() ? "Quita «Solo alertas» para verlas todas"
                : q.isBlank() ? "Registra bienes con área asignada en la sección Bienes"
                : "Intenta con otro término de búsqueda");
            hint.getStyleClass().add("empty-state-hint");
            VBox empty = new VBox(10, icon, msg, hint);
            empty.setAlignment(Pos.CENTER);
            empty.getStyleClass().add("empty-state-pane");
            empty.setPadding(new Insets(48, 24, 48, 24));
            orgTree.getChildren().add(empty);
            return;
        }

        // 3-dic-2026: a grid that fills the width, the cards of a row all as tall as the tallest
        // (the FlowPane left a gap on the right and cards of every height). Three across, fewer
        // when the window or the text size doesn't leave room.
        GridPane rejilla = new GridPane();
        rejilla.setHgap(14);
        rejilla.setVgap(14);
        rejilla.setPadding(new Insets(4, 0, 8, 0));
        int[] columnas = {0};
        Runnable acomodar = () -> {
            double ancho = rejilla.getWidth() > 0 ? rejilla.getWidth() : orgTree.getWidth();
            double minimo = 330 * com.sibim.util.EscalaTexto.factorActual();
            int n = ancho <= 0 ? 3 : Math.max(1, Math.min(3, (int) ((ancho + 14) / (minimo + 14))));
            if (n == columnas[0]) return;
            columnas[0] = n;
            rejilla.getChildren().clear();
            rejilla.getColumnConstraints().clear();
            for (int c = 0; c < n; c++) {
                ColumnConstraints cc = new ColumnConstraints();
                cc.setPercentWidth(100.0 / n);
                cc.setHgrow(Priority.ALWAYS);
                cc.setFillWidth(true);
                rejilla.getColumnConstraints().add(cc);
            }
            for (int i = 0; i < tarjetas.size(); i++) rejilla.add(tarjetas.get(i), i % n, i / n);
        };
        acomodar.run();
        rejilla.widthProperty().addListener((o, a, b) -> acomodar.run());
        orgTree.getChildren().add(rejilla);
        AnimationUtils.staggeredFadeInUp(tarjetas, 220, 40);
    }

    /** One secretaría (3-dic-2026, «Tarjetas → parejas y sin ligas sueltas»): its name whole, its
     *  bienes and value, how complete its data is, its counts as the Tabla's badges, its áreas as
     *  plain words, and «Ver sus bienes». The whole card opens its bienes; the badges open theirs. */
    private VBox tarjeta(String areaName, List<Producto> areaProds, int alertas) {
        ResumenSecretaria r = resumenDe(areaName, areaProds);
        boolean admin = SessionManager.isAdmin();

        VBox card = new VBox(9);
        card.getStyleClass().add("org-tarjeta");
        card.setMinWidth(0);
        card.setMaxHeight(Double.MAX_VALUE);
        card.setOnMouseClicked(e -> dialogs.showAreaProductsDialog(areaName, areaProds, false, searchField.getScene()));
        AccessibilityUtils.asButton(card, areaName + ": ver sus bienes");

        // Name, whole (it was cut to «Desarrollo Económico y Tu…»).
        FontIcon bld = new FontIcon("mdi2o-office-building-outline");
        bld.setIconSize(16);
        bld.getStyleClass().add("org-tarjeta-icono");
        Label nombre = new Label(areaName);
        nombre.getStyleClass().add("org-tarjeta-nombre");
        nombre.setWrapText(true);
        nombre.setMaxWidth(Double.MAX_VALUE);
        nombre.setMinHeight(Region.USE_PREF_SIZE);
        HBox.setHgrow(nombre, Priority.ALWAYS);
        HBox top = new HBox(8, bld, nombre);
        top.setAlignment(Pos.TOP_LEFT);
        boolean isMyArea = !admin
            && SessionManager.getCurrentUser().getArea() != null
            && (areaName.equals(SessionManager.getCurrentUser().getArea())
                || areaProds.stream().anyMatch(p -> SessionManager.getCurrentUser().getArea().equals(p.getArea())));
        if (isMyArea) {
            Label myBadge = new Label("Tu área");
            myBadge.getStyleClass().add("org-my-area-badge");
            myBadge.setMinWidth(Region.USE_PREF_SIZE);
            top.getChildren().add(myBadge);
        }

        // Its bienes and its value, each one saying what it is.
        Label cifra = new Label(FormatUtils.miles(areaProds.size()));
        cifra.getStyleClass().add("org-tarjeta-cifra");
        VBox izq = new VBox(1, cifra, leyenda(areaProds.size() == 1 ? "bien" : "bienes"));
        Label valor = new Label(com.sibim.session.Permisos.pesos(OrganigramaTreeBuilder.valorPatrimonial(areaProds)));
        valor.getStyleClass().add("org-tarjeta-valor");
        VBox der = new VBox(1, valor, leyenda("valor patrimonial"));
        der.setAlignment(Pos.BOTTOM_RIGHT);
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox cifras = new HBox(8, izq, hueco, der);
        cifras.setAlignment(Pos.BOTTOM_LEFT);
        card.getChildren().addAll(top, cifras);

        if (admin) {
            // Datos completos, with the same bar as the Tabla's column.
            Label pct = new Label(r.pctCompletos() + " %");
            pct.getStyleClass().add("org-tarjeta-pct");
            HBox cuanto = new HBox(pct);
            cuanto.setAlignment(Pos.BASELINE_RIGHT);
            if (!r.faltanDatos().isEmpty()) {
                List<Producto> faltan = r.faltanDatos();
                com.sibim.service.CalidadDatosService.Dato dato =
                    faltan.stream().anyMatch(p -> p.getPrecioCompra() == null || p.getPrecioCompra().signum() == 0) ? com.sibim.service.CalidadDatosService.Dato.PRECIO
                    : faltan.stream().anyMatch(p -> p.getFechaAdquisicion() == null) ? com.sibim.service.CalidadDatosService.Dato.FECHA
                    : com.sibim.service.CalidadDatosService.Dato.VIDA_UTIL;
                Label falta = accion(leyenda(" · faltan " + FormatUtils.miles(faltan.size())),
                    "Completar los datos de " + areaName,
                    () -> com.sibim.controller.dialogs.CompletarDatosDialog.show(faltan, dato, () -> loadData(false)));
                falta.setTooltip(new Tooltip("Abrir Completar datos con los bienes de " + areaName + " a los que les falta"));
                cuanto.getChildren().add(falta);
            }
            Region h2 = new Region();
            HBox.setHgrow(h2, Priority.ALWAYS);
            HBox filaDatos = new HBox(leyenda("Datos completos"), h2, cuanto);
            filaDatos.setAlignment(Pos.BASELINE_LEFT);
            Region fill = new Region();
            fill.getStyleClass().add("org-table-fill");
            StackPane track = new StackPane(fill);
            track.getStyleClass().add("org-table-track");
            StackPane.setAlignment(fill, Pos.CENTER_LEFT);
            fill.maxWidthProperty().bind(track.widthProperty().multiply(r.pctCompletos() / 100.0));
            Tooltip.install(track, new Tooltip("Con costo, fecha de adquisición y vida útil: lo que la depreciación necesita"));
            card.getChildren().add(new VBox(4, filaDatos, track));
        }

        // The Tabla's badges, each with its word; each one opens what it counts.
        FlowPane insignias = new FlowPane(6, 6);
        insignias.setAlignment(Pos.CENTER_LEFT);
        java.util.function.Supplier<javafx.scene.Scene> sc = () -> searchField.getScene();
        if (admin && enResguardo != null && !r.sinResguardo().isEmpty()) {
            List<Producto> sin = r.sinResguardo();
            insignias.getChildren().add(insignia(FormatUtils.miles(sin.size()) + " sin resguardo", "cell-badge-warning",
                "Ver los bienes de " + areaName + " sin resguardo",
                () -> dialogs.showAreaProductsDialog(areaName + " — sin resguardo", sin, false, sc.get())));
        }
        List<String> children = getChildrenForTopLevel(areaName);
        List<com.sibim.model.Resguardo> rsgCard = new ArrayList<>(resguardosPorArea.getOrDefault(areaName, List.of()));
        children.forEach(c -> rsgCard.addAll(resguardosPorArea.getOrDefault(c, List.of())));
        if (!rsgCard.isEmpty()) {
            List<com.sibim.model.Resguardo> rsgFinal = List.copyOf(rsgCard);
            insignias.getChildren().add(insignia(FormatUtils.plural(rsgFinal.size(), "resguardo", "resguardos"), "cell-badge-purple",
                "Ver los resguardos de " + areaName, () -> dialogs.showResguardosAreaDialog(areaName, rsgFinal, sc.get())));
        }
        if (alertas > 0)
            insignias.getChildren().add(insignia(FormatUtils.plural(alertas, "alerta", "alertas"), "cell-badge-danger",
                "Ver los bienes con alerta de " + areaName, () -> dialogs.showAreaProductsDialog(areaName, areaProds, true, sc.get())));
        List<Prestamo> prestCard = new ArrayList<>(prestamosPorArea.getOrDefault(areaName, List.of()));
        children.forEach(c -> prestCard.addAll(prestamosPorArea.getOrDefault(c, List.of())));
        if (!prestCard.isEmpty()) {
            List<Prestamo> prestFinal = List.copyOf(prestCard);
            insignias.getChildren().add(insignia(FormatUtils.plural(prestFinal.size(), "préstamo", "préstamos"), "cell-badge-blue",
                "Ver los préstamos de " + areaName, () -> dialogs.showPrestamosAreaDialog(areaName, prestFinal, sc.get())));
        }
        List<Comodato> comodCard = new ArrayList<>(comodatosPorArea.getOrDefault(areaName, List.of()));
        children.forEach(c -> comodCard.addAll(comodatosPorArea.getOrDefault(c, List.of())));
        if (!comodCard.isEmpty()) {
            List<Comodato> comodFinal = List.copyOf(comodCard);
            insignias.getChildren().add(insignia(FormatUtils.plural(comodFinal.size(), "comodato", "comodatos"), "cell-badge-teal",
                "Ver los comodatos de " + areaName, () -> dialogs.showComodatosAreaDialog(areaName, comodFinal, sc.get())));
        }
        if (admin && r.areas() > 0) {
            Label cuentas = accion(leyenda(r.avanceCorto()), "Ver el avance de las áreas", this::onAvanceAreas);
            cuentas.setTooltip(new Tooltip("Los tres pasos de cada área: entrar a SIBIM, revisar sus bienes y confirmar etiquetas"));
            insignias.getChildren().add(cuentas);
        }
        if (!insignias.getChildren().isEmpty()) card.getChildren().add(insignias);

        // Its áreas as words: «Sus áreas (4): Mujer 37 · Dirección Jurídica 36 · … · y 1 más».
        List<Map.Entry<String, Integer>> deps = r.dependencias();
        javafx.scene.text.TextFlow sus = new javafx.scene.text.TextFlow();
        if (deps.isEmpty()) {
            sus.getChildren().add(texto("Sin dependencias", "org-tarjeta-deps-titulo"));
        } else {
            StringBuilder lista = new StringBuilder();
            for (int i = 0; i < Math.min(3, deps.size()); i++) {
                if (i > 0) lista.append(" · ");
                lista.append(corto(deps.get(i).getKey())).append(' ').append(FormatUtils.miles(deps.get(i).getValue()));
            }
            if (deps.size() > 3) lista.append(" · y ").append(deps.size() - 3).append(" más");
            sus.getChildren().addAll(texto("Sus áreas (" + deps.size() + "): ", "org-tarjeta-deps-titulo"),
                texto(lista.toString(), "org-tarjeta-deps"));
        }
        VBox caja = new VBox(sus);
        caja.getStyleClass().add("org-tarjeta-deps-caja");
        VBox.setVgrow(caja, Priority.ALWAYS);
        card.getChildren().add(caja);

        Label ver = new Label("Ver sus bienes ›");
        ver.getStyleClass().add("org-tarjeta-ver");
        HBox pie = new HBox(ver);
        pie.setAlignment(Pos.CENTER_RIGHT);
        card.getChildren().add(pie);
        return card;
    }

    private static Label leyenda(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("org-tarjeta-leyenda");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static javafx.scene.text.Text texto(String s, String clase) {
        javafx.scene.text.Text t = new javafx.scene.text.Text(s);
        t.getStyleClass().add(clase);
        return t;
    }

    /** Words of a card that do something: they look like the rest until the mouse is on them; their
     *  click is their own, not the card's. */
    private static Label accion(Label l, String paraLector, Runnable hacer) {
        l.getStyleClass().add("org-tarjeta-accion");
        l.setOnMouseClicked(e -> { e.consume(); hacer.run(); });
        AccessibilityUtils.asButton(l, paraLector);
        return l;
    }

    /** One of the Tabla's badges (same colors), clickable. */
    private static Label insignia(String texto, String color, String paraLector, Runnable hacer) {
        Label l = new Label(texto);
        l.getStyleClass().addAll("cell-badge", color, "org-tarjeta-insignia");
        l.setMinWidth(Region.USE_PREF_SIZE);
        l.setOnMouseClicked(e -> { e.consume(); hacer.run(); });
        AccessibilityUtils.asButton(l, paraLector);
        return l;
    }

    /** An área was dropped on another column of the "Acomodar" board: a
     *  secretaría (or Presidencia) to depend on, or the organismos autónomos. */
    private void moverDireccion(String direccion, String destino) {
        javafx.scene.Scene scene = searchField.getScene();
        var actual = Areas.catalogo().buscar(direccion).orElse(null);
        if (actual == null) return;
        String autonomos = OrganigramaAcomodoBuilder.AUTONOMOS;
        boolean aAutonomos = autonomos.equals(destino);
        boolean eraAutonomo = actual.padre() == null;
        if (eraAutonomo ? aAutonomos : actual.padre().equals(destino)) return;
        int bienes = productosPorArea.getOrDefault(direccion, List.of()).size();
        String susBienes = "Sus " + FormatUtils.plural(bienes, "bien", "bienes");
        String cambio = aAutonomos
            ? "\"" + direccion + "\" dejará de depender de \"" + actual.padre() + "\" y quedará como organismo autónomo.\n\n"
                + (bienes == 0 ? "No tiene bienes registrados." : susBienes + " dejarán de contarse en \"" + actual.padre()
                    + "\" y la cuenta de esa área ya no los verá.")
            : (eraAutonomo
                    ? "\"" + direccion + "\" dejará de ser organismo autónomo y dependerá de \"" + destino + "\".\n\n"
                    : "\"" + direccion + "\" dejará de depender de \"" + actual.padre() + "\" y pasará a \"" + destino + "\".\n\n")
                + (bienes == 0 ? "No tiene bienes registrados." : susBienes + " se contarán en \"" + destino
                    + "\" y los verá la cuenta de esa área.");
        if (!com.sibim.util.ConfirmacionUtil.confirmar("¿Mover esta área?", cambio + " Los códigos y resguardos no cambian.", "Mover"))
            return;
        DialogUtil.runAsync(() -> areaService.moverDireccion(direccion, aAutonomos ? null : destino),
            () -> {
                rebuildCurrentView();
                updateStats();
                NotificacionUtil.exito(scene, aAutonomos
                    ? "\"" + direccion + "\" ahora es un organismo autónomo"
                    : "\"" + direccion + "\" ahora depende de \"" + destino + "\"");
            },
            ex -> NotificacionUtil.error(scene, "No se pudo mover el área: " + com.sibim.util.MensajeError.de(ex)));
    }

    private List<String> getChildrenForTopLevel(String areaName) {
        if (Areas.PRESIDENCIA.equals(areaName)) return Areas.direccionesPresidencia();
        for (Areas.SecretariaInfo sec : Areas.secretarias())
            if (sec.nombre().equals(areaName)) return sec.direcciones();
        if ("Organismos Autónomos".equals(areaName)) return Areas.autonomos();
        return List.of();
    }

    private void updateStats() {
        if (lblStatAreas == null) return;
        Map<String, List<Producto>> rollup = rollupByTopLevelArea();
        int totalBienes = productosPorArea.values().stream().mapToInt(List::size).sum();
        // The áreas themselves, not the secretarías they roll up to (it said 10 for 50).
        AnimationUtils.animateCount(lblStatAreas, productosPorArea.values().stream().filter(l -> !l.isEmpty()).count(), 650);
        AnimationUtils.animateCount(lblStatBienes, totalBienes,   800);

        java.math.BigDecimal totalValor = productosPorArea.values().stream()
            .flatMap(List::stream)
            .map(Producto::getValorTotal)
            .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);

        javafx.animation.PauseTransition pop = new javafx.animation.PauseTransition(javafx.util.Duration.millis(820));
        pop.setOnFinished(e -> {
            if (statCardAreas  != null) AnimationUtils.statCardPop(statCardAreas);
            if (statCardBienes != null) AnimationUtils.statCardPop(statCardBienes);
            if (statCardTop    != null) AnimationUtils.statCardPop(statCardTop);
            if (statCardValor  != null) AnimationUtils.statCardPop(statCardValor);
            if (lblStatValor   != null) lblStatValor.setText(com.sibim.session.Permisos.pesos(totalValor));
        });
        pop.play();

        rollup.entrySet().stream()
            .max(Comparator.comparingInt(e -> e.getValue().size()))
            .ifPresentOrElse(
                e -> {
                    String topArea = e.getKey();
                    javafx.animation.PauseTransition delay =
                        new javafx.animation.PauseTransition(javafx.util.Duration.millis(820));
                    delay.setOnFinished(ev -> lblStatTopArea.setText(topArea));
                    delay.play();
                },
                () -> lblStatTopArea.setText("—"));

        buildAreaDistrib(rollup);
    }

    private Map<String, List<Producto>> rollupByTopLevelArea() {
        Map<String, List<Producto>> rollup = new LinkedHashMap<>();

        List<Producto> presidencia = new ArrayList<>(productosPorArea.getOrDefault(Areas.PRESIDENCIA, List.of()));
        Areas.direccionesPresidencia().forEach(c -> presidencia.addAll(productosPorArea.getOrDefault(c, List.of())));
        if (!presidencia.isEmpty()) rollup.put(Areas.PRESIDENCIA, presidencia);

        for (Areas.SecretariaInfo sec : Areas.secretarias()) {
            List<Producto> combined = new ArrayList<>(productosPorArea.getOrDefault(sec.nombre(), List.of()));
            sec.direcciones().forEach(c -> combined.addAll(productosPorArea.getOrDefault(c, List.of())));
            if (!combined.isEmpty()) rollup.put(sec.nombre(), combined);
        }

        List<Producto> autonomos = new ArrayList<>();
        Areas.autonomos().forEach(c -> autonomos.addAll(productosPorArea.getOrDefault(c, List.of())));
        if (!autonomos.isEmpty()) rollup.put("Organismos Autónomos", autonomos);

        return rollup;
    }

    private static final String[] DISTRIB_COLORS = {
        "area-bar-pb-1", "area-bar-pb-2", "area-bar-pb-3", "area-bar-pb-4", "area-bar-pb-5"
    };

    private void buildAreaDistrib(Map<String, List<Producto>> rollup) {
        if (areaDistribBox == null || areaDistribCard == null) return;
        areaDistribBox.getChildren().clear();

        var sorted = rollup.entrySet().stream()
            .sorted((a, b) -> b.getValue().size() - a.getValue().size())
            .toList();
        int top = Math.min(5, sorted.size());
        if (top == 0) { areaDistribCard.setVisible(false); areaDistribCard.setManaged(false); return; }

        areaDistribCard.setVisible(true); areaDistribCard.setManaged(true);
        int maxCount = sorted.get(0).getValue().size();

        // One grid for the five: each row had its own width for the name, and the bars,
        // which are there to be compared, started each in its own place (30-nov-2026).
        GridPane barras = new GridPane();
        barras.setHgap(12);
        barras.setVgap(10);
        ColumnConstraints cNombre = new ColumnConstraints(120, Region.USE_COMPUTED_SIZE, 300 * com.sibim.util.EscalaTexto.factorActual());
        ColumnConstraints cBarra = new ColumnConstraints();
        cBarra.setHgrow(Priority.ALWAYS);
        ColumnConstraints cCuantos = new ColumnConstraints();
        cCuantos.setHalignment(javafx.geometry.HPos.RIGHT);
        barras.getColumnConstraints().setAll(cNombre, cBarra, cCuantos);
        areaDistribBox.getChildren().add(barras);

        for (int i = 0; i < top; i++) {
            var entry = sorted.get(i);
            int count = entry.getValue().size();

            Label nameLbl = new Label(entry.getKey());
            nameLbl.getStyleClass().add("area-bar-name");

            javafx.scene.control.ProgressBar pb = new javafx.scene.control.ProgressBar(0);
            pb.getStyleClass().addAll("area-bar-pb", DISTRIB_COLORS[i]);
            pb.setMaxWidth(Double.MAX_VALUE);

            Label countLbl = new Label("0 bienes");
            countLbl.getStyleClass().add("area-bar-count");
            countLbl.setMinWidth(70);
            countLbl.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);

            barras.addRow(i, nameLbl, pb, countLbl);

            double target = maxCount > 0 ? (double) count / maxCount : 0;
            long countL = count;
            int delay = 300 + i * 90;
            javafx.animation.PauseTransition wait =
                new javafx.animation.PauseTransition(javafx.util.Duration.millis(delay));
            wait.setOnFinished(ev -> {
                javafx.animation.Timeline anim = new javafx.animation.Timeline(
                    new javafx.animation.KeyFrame(javafx.util.Duration.ZERO,
                        new javafx.animation.KeyValue(pb.progressProperty(), 0)),
                    new javafx.animation.KeyFrame(javafx.util.Duration.millis(800),
                        new javafx.animation.KeyValue(pb.progressProperty(), target,
                            javafx.animation.Interpolator.EASE_OUT)));
                com.sibim.util.AnimationUtils.reproducir(anim);
                AnimationUtils.animateCount(countLbl, countL, 750, v -> FormatUtils.plural(v, "bien", "bienes"));
            });
            wait.play();
        }
    }

    @FXML
    private void onExportarPdf() {
        if (productosPorArea.isEmpty()) {
            NotificacionUtil.advertencia(searchField.getScene(), "No hay datos de organigrama para exportar");
            return;
        }
        DialogUtil.runAsyncWithProgress(searchField.getScene(), "Generando reporte de organigrama…",
            () -> reporteService.exportOrganigrama(productosPorArea),
            file -> DialogUtil.showExportResultDialog(searchField.getScene(), file),
            ex -> NotificacionUtil.error(searchField.getScene(), "No se pudo exportar el organigrama")
        );
    }

    @FXML
    private void onExportarCsv() {
        if (productosPorArea.isEmpty()) {
            NotificacionUtil.advertencia(searchField.getScene(), "No hay datos de organigrama para exportar");
            return;
        }
        DialogUtil.runAsyncWithProgress(searchField.getScene(), "Generando CSV de organigrama…",
            () -> reporteService.exportOrganigramaCsv(productosPorArea),
            file -> DialogUtil.showExportResultDialog(searchField.getScene(), file),
            ex -> NotificacionUtil.error(searchField.getScene(), "No se pudo exportar el CSV")
        );
    }

    @FXML private void onExpandAll() {
        for (javafx.scene.Node n : orgTree.getChildren())
            if (n instanceof TitledPane pane) pane.setExpanded(true);
    }

    @FXML private void onCollapseAll() {
        for (javafx.scene.Node n : orgTree.getChildren())
            if (n instanceof TitledPane pane) pane.setExpanded(false);
    }

    // ── Vista tabla ───────────────────────────────────────────────────────────

    private record AreaRow(String nombre, int bienes, java.math.BigDecimal valor,
                           int alertas, int resguardos, int prestamos, int comodatos,
                           List<Producto> prods,
                           List<com.sibim.model.Resguardo> rsgs,
                           List<Prestamo> prests,
                           List<Comodato> comods,
                           ResumenSecretaria resumen) {}

    private void buildTableView(String filter) {
        orgTree.getChildren().clear();
        String q = filter == null ? "" : filter.toLowerCase();

        Map<String, List<Producto>> rollup = rollupByTopLevelArea();
        List<AreaRow> rows = new ArrayList<>();

        for (var entry : rollup.entrySet()) {
            String areaName = entry.getKey();
            List<Producto> areaProds = entry.getValue();
            if (!q.isBlank() && !areaName.toLowerCase().contains(q)
                    && areaProds.stream().noneMatch(p ->
                        p.getNombre().toLowerCase().contains(q)
                        || (p.getCodigo() != null && p.getCodigo().toLowerCase().contains(q))))
                continue;

            java.math.BigDecimal valor = OrganigramaTreeBuilder.valorPatrimonial(areaProds);
            int alertas = (int) areaProds.stream()
                .filter(p -> p.getEstado() == com.sibim.model.enums.EstadoProducto.VENCIDO)
                .count();

            List<String> children = getChildrenForTopLevel(areaName);
            List<com.sibim.model.Resguardo> rsgList = new ArrayList<>(resguardosPorArea.getOrDefault(areaName, List.of()));
            children.forEach(c -> rsgList.addAll(resguardosPorArea.getOrDefault(c, List.of())));
            List<Prestamo> prestList = new ArrayList<>(prestamosPorArea.getOrDefault(areaName, List.of()));
            children.forEach(c -> prestList.addAll(prestamosPorArea.getOrDefault(c, List.of())));
            List<Comodato> comodList = new ArrayList<>(comodatosPorArea.getOrDefault(areaName, List.of()));
            children.forEach(c -> comodList.addAll(comodatosPorArea.getOrDefault(c, List.of())));

            rows.add(new AreaRow(areaName, areaProds.size(), valor, alertas,
                rsgList.size(), prestList.size(), comodList.size(),
                List.copyOf(areaProds), List.copyOf(rsgList),
                List.copyOf(prestList), List.copyOf(comodList), resumenDe(areaName, areaProds)));
        }

        if (rows.isEmpty()) {
            orgTree.getChildren().add(com.sibim.util.EmptyStateUtil.build(
                "mdi2o-office-building-outline",
                q.isBlank() ? "No hay áreas con bienes registrados" : "Sin resultados para «" + filter + "»",
                q.isBlank() ? "Registra bienes con área asignada en la sección Bienes" : "Prueba con otro término"));
            return;
        }

        int totalBienes = rows.stream().mapToInt(AreaRow::bienes).sum();
        java.math.BigDecimal totalValor = rows.stream().map(AreaRow::valor)
            .filter(Objects::nonNull).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        int maxBienes = rows.stream().mapToInt(AreaRow::bienes).max().orElse(0);

        TableView<AreaRow> table = new TableView<>();
        table.getStyleClass().addAll("data-table", "org-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        // The table is as tall as its rows, so the totals bar sits right under the last área.
        table.setFixedCellSize(ORG_TABLE_ROW);
        table.setPrefHeight(ORG_TABLE_HEADER + rows.size() * ORG_TABLE_ROW + 2);
        table.setMinHeight(Region.USE_PREF_SIZE);
        table.setMaxHeight(Region.USE_PREF_SIZE);

        TableColumn<AreaRow, AreaRow> colArea   = new TableColumn<>("Área");
        TableColumn<AreaRow, Integer> colBienes = new TableColumn<>("Bienes");
        TableColumn<AreaRow, java.math.BigDecimal> colValor = new TableColumn<>("Valor patrimonial");
        TableColumn<AreaRow, Integer> colAlerts = new TableColumn<>("Alertas");
        TableColumn<AreaRow, Integer> colRsg    = new TableColumn<>("Resguardos");
        TableColumn<AreaRow, Integer> colPrest  = new TableColumn<>("Préstamos");
        TableColumn<AreaRow, Integer> colComod  = new TableColumn<>("Comodatos");
        // 18-nov-2026: what Patrimonio works on with each secretaría (Préstamos and Comodatos
        // said «—» for all of them: hidden while there is none).
        TableColumn<AreaRow, Integer> colDatos  = new TableColumn<>("Datos completos");
        TableColumn<AreaRow, Integer> colSinRes = new TableColumn<>("Sin resguardo");
        TableColumn<AreaRow, String>  colAvance = new TableColumn<>("Sus áreas");
        colDatos.setCellValueFactory(r -> new javafx.beans.property.SimpleIntegerProperty(r.getValue().resumen().pctCompletos()).asObject());
        colSinRes.setCellValueFactory(r -> new javafx.beans.property.SimpleIntegerProperty(r.getValue().resumen().sinResguardo().size()).asObject());
        colAvance.setCellValueFactory(r -> new javafx.beans.property.SimpleStringProperty(r.getValue().resumen().avanceCorto()));
        colDatos.setPrefWidth(150);  colDatos.setMinWidth(120);
        colSinRes.setPrefWidth(120); colSinRes.setMinWidth(110);
        colAvance.setPrefWidth(160); colAvance.setMinWidth(140);
        colSinRes.getStyleClass().add("col-center");
        colDatos.setCellFactory(col -> new TableCell<>() {
            private final Label  num   = new Label();
            private final Region fill  = new Region();
            private final StackPane track = new StackPane(fill);
            private final HBox   box   = new HBox(10, track, num);
            {
                num.getStyleClass().add("org-table-num");
                num.setMinWidth(42);
                track.getStyleClass().add("org-table-track");
                fill.getStyleClass().add("org-table-fill");
                StackPane.setAlignment(fill, Pos.CENTER_LEFT);
                HBox.setHgrow(track, Priority.ALWAYS);
                box.setAlignment(Pos.CENTER_LEFT);
            }
            @Override protected void updateItem(Integer v, boolean empty) {
                super.updateItem(v, empty); setText(null);
                if (empty || v == null) { setGraphic(null); return; }
                num.setText(v + " %");
                fill.maxWidthProperty().bind(track.widthProperty().multiply(v / 100.0));
                setGraphic(box);
            }
        });
        colSinRes.setCellFactory(col -> countCell("cell-badge-warning"));
        colAvance.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty ? null : v);
                getStyleClass().remove("muted-text");
                if (!empty && v != null && v.startsWith("0 de")) getStyleClass().add("muted-text");
            }
        });

        colArea.setCellValueFactory(r -> new javafx.beans.property.SimpleObjectProperty<>(r.getValue()));
        colArea.setComparator(Comparator.comparing(AreaRow::nombre, String.CASE_INSENSITIVE_ORDER));
        colBienes.setCellValueFactory(r -> new javafx.beans.property.SimpleIntegerProperty(r.getValue().bienes()).asObject());
        colValor.setCellValueFactory(r -> new javafx.beans.property.SimpleObjectProperty<>(r.getValue().valor()));
        colAlerts.setCellValueFactory(r -> new javafx.beans.property.SimpleIntegerProperty(r.getValue().alertas()).asObject());
        colRsg.setCellValueFactory(r   -> new javafx.beans.property.SimpleIntegerProperty(r.getValue().resguardos()).asObject());
        colPrest.setCellValueFactory(r -> new javafx.beans.property.SimpleIntegerProperty(r.getValue().prestamos()).asObject());
        colComod.setCellValueFactory(r -> new javafx.beans.property.SimpleIntegerProperty(r.getValue().comodatos()).asObject());

        // Minimums keep every header whole ("Bienes" used to collapse to "Bie…" next to the sort arrow).
        colArea.setPrefWidth(300);   colArea.setMinWidth(200);
        colBienes.setPrefWidth(150); colBienes.setMinWidth(100);
        colValor.setPrefWidth(170);  colValor.setMinWidth(140);
        colAlerts.setPrefWidth(95);  colAlerts.setMinWidth(80);
        colRsg.setPrefWidth(115);    colRsg.setMinWidth(100);
        colPrest.setPrefWidth(115);  colPrest.setMinWidth(110);
        colComod.setPrefWidth(120);  colComod.setMinWidth(115);
        colValor.getStyleClass().add("col-num");
        for (var col : List.of(colAlerts, colRsg, colPrest, colComod)) col.getStyleClass().add("col-center");

        colArea.setCellFactory(col -> new TableCell<>() {
            private final Label name = new Label();
            private final Label sub  = new Label();
            private final VBox  box  = new VBox(1, name, sub);
            {
                name.getStyleClass().add("org-table-area");
                sub.getStyleClass().add("org-table-sub");
                box.setAlignment(Pos.CENTER_LEFT);
            }
            @Override protected void updateItem(AreaRow r, boolean empty) {
                super.updateItem(r, empty); setText(null);
                if (empty || r == null) { setGraphic(null); return; }
                name.setText(r.nombre());
                int deps = getChildrenForTopLevel(r.nombre()).size();
                sub.setText(deps == 0 ? "Sin dependencias" : deps == 1 ? "1 dependencia" : deps + " dependencias");
                setGraphic(box);
            }
        });

        colBienes.setCellFactory(col -> new TableCell<>() {
            private final Label  num   = new Label();
            private final Region fill  = new Region();
            private final StackPane track = new StackPane(fill);
            private final HBox   box   = new HBox(10, num, track);
            {
                num.getStyleClass().add("org-table-num");
                num.setMinWidth(30); num.setAlignment(Pos.CENTER_RIGHT);
                track.getStyleClass().add("org-table-track");
                fill.getStyleClass().add("org-table-fill");
                StackPane.setAlignment(fill, Pos.CENTER_LEFT);
                HBox.setHgrow(track, Priority.ALWAYS);
                box.setAlignment(Pos.CENTER_LEFT);
            }
            @Override protected void updateItem(Integer v, boolean empty) {
                super.updateItem(v, empty); setText(null);
                if (empty || v == null) { setGraphic(null); return; }
                num.setText(v.toString());
                double share = maxBienes == 0 ? 0 : (double) v / maxBienes;
                fill.maxWidthProperty().bind(track.widthProperty().multiply(share));
                setGraphic(box);
            }
        });

        colValor.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(java.math.BigDecimal v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty || v == null ? null : com.sibim.session.Permisos.pesos(v));
            }
        });

        colAlerts.setCellFactory(col -> countCell("cell-badge-danger"));
        colRsg.setCellFactory(col    -> countCell("cell-badge-purple"));
        colPrest.setCellFactory(col  -> countCell("cell-badge-blue"));
        colComod.setCellFactory(col  -> countCell("cell-badge-teal"));

        table.getColumns().addAll(List.of(colArea, colBienes, colValor, colAlerts, colRsg, colPrest, colComod));
        boolean admin = SessionManager.isAdmin();
        if (admin) table.getColumns().addAll(3, List.of(colDatos, colSinRes, colAvance));
        boolean hayPrestamos = rows.stream().anyMatch(r -> r.prestamos() > 0);
        boolean hayComodatos = rows.stream().anyMatch(r -> r.comodatos() > 0);
        colPrest.setVisible(hayPrestamos);
        colComod.setVisible(hayComodatos);
        table.getItems().addAll(rows);
        colBienes.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().add(colBienes);
        table.sort();

        table.setOnMouseClicked(e -> {
            AreaRow sel = table.getSelectionModel().getSelectedItem();
            if (sel == null || e.getClickCount() != 2) return;
            dialogs.showAreaProductsDialog(sel.nombre(), sel.prods(), false, searchField.getScene());
        });

        table.setRowFactory(tv -> {
            javafx.scene.control.TableRow<AreaRow> row = new javafx.scene.control.TableRow<>();
            javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
            javafx.scene.control.MenuItem miVer   = new javafx.scene.control.MenuItem("Ver bienes del área");
            javafx.scene.control.MenuItem miRsg   = new javafx.scene.control.MenuItem("Ver resguardos");
            javafx.scene.control.MenuItem miPrest = new javafx.scene.control.MenuItem("Ver préstamos");
            miVer.setGraphic(new FontIcon("mdi2p-package-variant"));
            miRsg.setGraphic(new FontIcon("mdi2c-clipboard-account-outline"));
            miPrest.setGraphic(new FontIcon("mdi2c-clipboard-arrow-right-outline"));
            miVer.setOnAction(e -> { AreaRow r = row.getItem(); if (r != null) dialogs.showAreaProductsDialog(r.nombre(), r.prods(), false, searchField.getScene()); });
            miRsg.setOnAction(e -> { AreaRow r = row.getItem(); if (r != null && !r.rsgs().isEmpty()) dialogs.showResguardosAreaDialog(r.nombre(), r.rsgs(), searchField.getScene()); });
            miPrest.setOnAction(e -> { AreaRow r = row.getItem(); if (r != null && !r.prests().isEmpty()) dialogs.showPrestamosAreaDialog(r.nombre(), r.prests(), searchField.getScene()); });
            javafx.scene.control.MenuItem miComod = new javafx.scene.control.MenuItem("Ver comodatos");
            miComod.setGraphic(new FontIcon("mdi2h-handshake-outline"));
            miComod.setOnAction(e -> { AreaRow r = row.getItem(); if (r != null && !r.comods().isEmpty()) dialogs.showComodatosAreaDialog(r.nombre(), r.comods(), searchField.getScene()); });
            javafx.scene.control.MenuItem miDatos = new javafx.scene.control.MenuItem("Completar sus datos");
            miDatos.setGraphic(new FontIcon("mdi2c-clipboard-edit-outline"));
            miDatos.setOnAction(e -> { AreaRow r = row.getItem();
                if (r != null && !r.resumen().faltanDatos().isEmpty())
                    com.sibim.controller.dialogs.CompletarDatosDialog.show(r.resumen().faltanDatos(), () -> loadData(false)); });
            javafx.scene.control.MenuItem miSinRes = new javafx.scene.control.MenuItem("Ver los que no tienen resguardo");
            miSinRes.setGraphic(new FontIcon("mdi2c-clipboard-alert-outline"));
            miSinRes.setOnAction(e -> { AreaRow r = row.getItem();
                if (r != null && !r.resumen().sinResguardo().isEmpty())
                    dialogs.showAreaProductsDialog(r.nombre() + " — sin resguardo", r.resumen().sinResguardo(), false, searchField.getScene()); });
            menu.getItems().addAll(miVer, miRsg, miPrest, miComod);
            if (SessionManager.isAdmin()) menu.getItems().addAll(new javafx.scene.control.SeparatorMenuItem(), miDatos, miSinRes);
            miPrest.setVisible(rows.stream().anyMatch(x -> x.prestamos() > 0));
            miComod.setVisible(rows.stream().anyMatch(x -> x.comodatos() > 0));
            row.setTooltip(new Tooltip("Doble clic para ver los bienes del área"));
            row.setOnContextMenuRequested(e -> { if (!row.isEmpty()) menu.show(row, e.getScreenX(), e.getScreenY()); });
            return row;
        });

        HBox totals = new HBox(22,
            totalCount(rows.size(), "área", "áreas"),
            totalCount(totalBienes, "bien", "bienes"),
            totalItem("valor patrimonial", com.sibim.session.Permisos.pesos(totalValor)),
            totalCount(rows.stream().mapToInt(AreaRow::alertas).sum(), "alerta", "alertas"),
            totalCount(rows.stream().mapToInt(AreaRow::resguardos).sum(), "resguardo", "resguardos"));
        if (admin) {
            int conDatos = rows.stream().mapToInt(r -> r.resumen().bienes() - r.resumen().faltanDatos().size()).sum();
            int vigentes = rows.stream().mapToInt(r -> r.resumen().bienes()).sum();
            totals.getChildren().add(totalItem("con datos completos", (vigentes == 0 ? 100 : Math.round(100.0 * conDatos / vigentes)) + " %"));
            totals.getChildren().add(totalCount(rows.stream().mapToInt(r -> r.resumen().sinResguardo().size()).sum(), "sin resguardo", "sin resguardo"));
        }
        if (hayPrestamos) totals.getChildren().add(totalCount(rows.stream().mapToInt(AreaRow::prestamos).sum(), "préstamo", "préstamos"));
        if (hayComodatos) totals.getChildren().add(totalCount(rows.stream().mapToInt(AreaRow::comodatos).sum(), "comodato", "comodatos"));
        totals.getStyleClass().add("org-table-totals");
        totals.setAlignment(Pos.CENTER_LEFT);
        Label lblTotal = new Label("TOTAL");
        lblTotal.getStyleClass().add("org-table-totals-title");
        totals.getChildren().add(0, lblTotal);

        // Built after the screen loaded: the titles-whole sharing of every other table is put
        // here by hand (with its new columns at 1366 px «Datos completos» read «Datos compl…»).
        com.sibim.util.ColumnasLegibles.instalar(table);
        VBox wrap = new VBox(table, totals);
        wrap.getStyleClass().add("org-table-wrap");
        orgTree.getChildren().add(wrap);
        AnimationUtils.staggeredFadeInUp(List.of(wrap), 280, 0);
    }

    private ResumenSecretaria resumenDe(String areaName, List<Producto> prods) {
        return ResumenSecretaria.de(areaName, prods, getChildrenForTopLevel(areaName), enResguardo, avancePorArea, productosPorArea);
    }

    /** «Dirección de Catastro» → «Catastro», «Tesorería — Ingresos» → «Ingresos»: the card is narrow. */
    static String corto(String area) {
        String s = area;
        int raya = s.indexOf(" — ");
        if (raya > 0) s = s.substring(raya + 3);
        for (String quita : List.of("Dirección de ", "Dirección del ", "Secretaría de ", "Coordinación de ", "Instancia Municipal de la ", "Instancia Municipal de "))
            if (s.startsWith(quita)) { s = s.substring(quita.length()); break; }
        return s;   // the cards' text wraps now: no need to cut it
    }

    private static final double ORG_TABLE_ROW = 54;
    private static final double ORG_TABLE_HEADER = 42;

    /** Count cell: a colored chip when there is something, a quiet dash when there is nothing. */
    private static TableCell<AreaRow, Integer> countCell(String badgeClass) {
        return new TableCell<>() {
            private final Label badge = new Label();
            { badge.getStyleClass().addAll("cell-badge", badgeClass); }
            @Override protected void updateItem(Integer v, boolean empty) {
                super.updateItem(v, empty); setText(null); setGraphic(null);
                getStyleClass().remove("muted-text");
                if (empty || v == null) return;
                if (v == 0) { setText("—"); getStyleClass().add("muted-text"); return; }
                badge.setText(v.toString());
                setGraphic(badge);
            }
        };
    }

    private static HBox totalCount(int n, String singular, String plural) {
        return totalItem(n == 1 ? singular : plural, String.valueOf(n));
    }

    private static HBox totalItem(String caption, String value) {
        Label v = new Label(value);
        v.getStyleClass().add("org-table-totals-value");
        Label c = new Label(caption);
        c.getStyleClass().add("org-table-totals-caption");
        HBox box = new HBox(5, v, c);
        box.setAlignment(Pos.BASELINE_LEFT);
        return box;
    }
}
