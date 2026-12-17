package com.sibim.controller;

import com.sibim.controller.dialogs.AreaResguardosDialog;
import com.sibim.controller.dialogs.ConteoFisicoDialog;
import com.sibim.controller.dialogs.ImportacionBienesDialog;
import com.sibim.controller.dialogs.MovimientoTimelineDialog;
import com.sibim.controller.dialogs.ProductoBajasDialog;
import com.sibim.controller.dialogs.ProductoDetailDialog;
import com.sibim.controller.dialogs.ComparacionBienesDialog;
import com.sibim.controller.dialogs.ProductoDialogFactory;
import com.sibim.model.Categoria;
import com.sibim.model.Producto;
import com.sibim.model.enums.EstadoProducto;
import com.sibim.service.CategoriaService;
import com.sibim.service.MovimientoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;
import com.sibim.repository.ProductoFiltro;
import com.sibim.repository.ProductoRepository;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.AppExecutor;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.SearchUtils;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

public class ProductosController {

    private static final Logger log = LoggerFactory.getLogger(ProductosController.class);

    /** Bounded LRU (max 200 thumbnails) so long-running sessions browsing many
     *  different photos don't grow this cache unbounded — evicts the least
     *  recently used entry once the cap is hit. */
    private static final int THUMBNAIL_CACHE_MAX = 200;
    static final Map<String, Image> THUMBNAIL_CACHE = Collections.synchronizedMap(
        new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
                return size() > THUMBNAIL_CACHE_MAX;
            }
        });

    @FXML private VBox rootPane;
    @FXML private TextField searchField;
    @FXML private ComboBox<Categoria> categoriaFilter;
    @FXML private ComboBox<String> areaFilter;
    @FXML private MenuItem btnImportar;
    @FXML private ComboBox<String> resguardanteFilter;
    @FXML private HBox statusChipsBar;
    @FXML private Button btnClearFilters;
    @FXML private TableView<Producto> table;
    @FXML private TableColumn<Producto, String> colNombre;
    @FXML private TableColumn<Producto, String> colCodigo;
    @FXML private TableColumn<Producto, String> colCategoria;
    @FXML private TableColumn<Producto, String> colArea;
    @FXML private TableColumn<Producto, String> colResguardante;
    @FXML private TableColumn<Producto, Integer> colStock;
    @FXML private TableColumn<Producto, BigDecimal> colValor;
    @FXML private TableColumn<Producto, String> colEstadoFisico;
    @FXML private TableColumn<Producto, String> colEstado;
    @FXML private Label lblTotal;
    @FXML private Label lblTotalAll;
    @FXML private ComboBox<Integer> pageSizeBox;
    @FXML private Label lblPage;
    @FXML private Button btnPrev;
    @FXML private Button btnNext;
    @FXML private FlowPane filterBar;
    @FXML private FlowPane activeChipsBar;
    @FXML private FlowPane presetsBar;
    @FXML private HBox presetsHeader;
    @FXML private Button btnGuardarPreset;
    @FXML private Button btnToggleFiltros;
    @FXML private VBox resumenBox;
    @FXML private Button btnToggleResumen;
    @FXML private HBox bulkBar;
    @FXML private Label lblBulkCount;
    @FXML private Button btnBulkArea;
    @FXML private Button btnBulkResguardante;
    @FXML private MenuItem btnBulkMarcarEtiquetado;
    @FXML private Button btnComparar;
    @FXML private Button btnBulkDatos;
    @FXML private Button btnMovimiento;
    @FXML private Button btnCambiarPersona;
    @FXML private Button btnQr;
    @FXML private MenuItem miVerQr;
    @FXML private MenuButton btnFicha;
    @FXML private MenuButton btnEtiqueta;
    @FXML private Button btnEditar;
    @FXML private Button btnEliminar;
    /** "Solo los seleccionados" submenu of the Exportar menu. */
    @FXML private MenuItem btnExportarSeleccion;
    @FXML private Button btnNuevoBien;
    @FXML private MenuItem btnConteoFisico;
    @FXML private Button btnClearSearch;
    @FXML private ProgressIndicator spinner;
    @FXML private Label lblStatTotal;
    @FXML private Label lblStatValor;
    @FXML private Label lblStatAlertas;
    @FXML private Label lblStatSinEtiquetar;
    @FXML private VBox statCardTotal;
    @FXML private VBox statCardValor;
    @FXML private VBox cardAlertas;
    @FXML private VBox cardSinEtiquetar;
    @FXML private Label helpAlertas;
    @FXML private Label helpTotal;
    @FXML private Label helpValor;
    @FXML private Label helpChips;
    @FXML private Label helpPresets;
    @FXML private Label helpFechaReg;
    @FXML private Label helpResumen;
    @FXML private DatePicker desdeRegFilter;
    @FXML private DatePicker hastaRegFilter;
    /** «Sin etiquetar» inside «Más filtros», the same filter as the card of the summary. */
    @FXML private CheckBox chkSinEtiquetar;
    /** The tabs over the table: Todos, Sin resguardo, Sin foto, Sin costo, En mal estado. */
    @FXML private HBox pestanas;
    /** «Revisar mis bienes · faltan 34», only for the áreas; null for Patrimonio. */
    private Button btnRevisarMisBienes;
    /** «Con clave SIACOR / Sin clave SIACOR», at the end of the tabs (14-dic-2026); only for
     *  Patrimonio, who puts the clave: null for the áreas. */
    private ComboBox<String> siacorFilter;
    static final String SIACOR_TODOS = "SIACOR: todos", SIACOR_CON = "Con clave SIACOR", SIACOR_SIN = "Sin clave SIACOR",
        SIACOR_REPETIDA = "Clave SIACOR repetida";
    /** Bottom bar: which bien the buttons act on. */
    @FXML private Label lblPista;

    private final ProductoService productoService = new ProductoService();
    private final CategoriaService categoriaService = new CategoriaService();
    private final ReporteService reporteService = new ReporteService();
    private final MovimientoService movimientoService = new MovimientoService();

    private int totalFiltered = 0;
    private ObservableList<Producto> filteredData = FXCollections.observableArrayList();
    private int currentPage = 0;
    /** A series that reached the end of the page goes on with the next page's first bien. */
    private boolean abrirPrimeroDeLaPagina = false;
    /** The section of the form to open the next bien of a series on. */
    private int seccionDeLaSerie = 0;
    private int pageSize = 25;
    private boolean refreshing = false;
    /** A load was asked for while another was in flight (a restored filter racing
     *  the first load, a filter changed mid-load): it runs when that one ends,
     *  instead of being dropped and leaving the summary cards blank. */
    private boolean recargaPendiente = false;
    /** False while initialize() is still wiring the screen: a filter restored
     *  then (pending área, remembered search) must not start a load of its own —
     *  half the screen doesn't exist yet and the first load picks it up anyway. */
    private boolean listo = false;
    private boolean filterSinEtiquetar = false;
    private final AtomicBoolean loading = new AtomicBoolean(false);
    /** Every role may update the data of the bienes it can see. */
    private boolean canEdit = false;
    /** Alta, import, movimientos, conteo físico and bajas: Patrimonio (admin) only. */
    private boolean canManage = false;
    /** Registers new bienes: Patrimonio, or a secretaría in its own áreas (8-dic-2026). */
    private boolean puedeDarDeAlta = false;
    private FilterPresetPanel presetPanel;
    private ProductosChipsManager chipsManager;
    private ProductosBulkBar bulkBarManager;
    private String pendingHighlightId;
    private final java.util.Set<String> iluminados = new java.util.HashSet<>();
    private ToggleGroup estadoChipGroup;
    private Label emptyStateMsg;
    private Label emptyStateHint;
    private Button btnEmptyLimpiar;
    private VBox emptyStatePlaceholder;
    private ProductosDataLoader dataLoader;
    private ProductosTableManager tableManager;

    // ── The tabs (4-dic-2026, «A») ──
    /** The tab chosen; null is «Todos». */
    private ProductoFiltro.Pendiente pendiente;
    /** The numbers of the tabs for the filters on screen (the tab left aside); null until counted. */
    private ProductoRepository.Pendientes pendientes;
    /** The bienes of the page in a resguardo in force; null when it can't be known (the demo). */
    private java.util.Set<String> enResguardo;
    /** The tabs, by what each looks for («Todos» under null). */
    private com.sibim.util.Pestanas<ProductoFiltro.Pendiente> tabs;
    /** A filter changed while a load was in flight: the one after it counts the tabs again. */
    private boolean contarPendiente = false;
    /** Setting «Sin etiquetar» from the card or a filtro guardado, not from its box. */
    private boolean poniendoSinEtiquetar = false;
    private static final String MAS_FILTROS_ABIERTO = "bienes.masFiltros.abierto";

    @FXML
    public void initialize() {
        canEdit = SessionManager.isAdmin() || SessionManager.isSecretario() || SessionManager.isDireccion();
        canManage = SessionManager.isAdmin();
        puedeDarDeAlta = com.sibim.session.Permisos.daDeAltaBienes();
        setupMasFiltros();
        if (btnToggleResumen != null && resumenBox != null)
            DialogUtil.makeCollapsible("bienes.resumen.colapsado", btnToggleResumen, resumenBox,
                "Mostrar resumen", "Ocultar resumen");
        bulkBarManager = new ProductosBulkBar(bulkBar, lblBulkCount, btnBulkArea,
            btnBulkResguardante, btnBulkMarcarEtiquetado, btnComparar, btnBulkDatos, () -> canEdit);
        setupTable();
        setupPestanas();
        setupFilters();
        setupStatusChips();
        chipsManager = new ProductosChipsManager(
            activeChipsBar, btnClearFilters, btnGuardarPreset, lblTotalAll,
            emptyStateMsg, btnEmptyLimpiar, emptyStateHint,
            () -> puedeDarDeAlta, () -> filterSinEtiquetar, () -> totalFiltered,
            estadoChipGroup, desdeRegFilter, hastaRegFilter,
            searchField, categoriaFilter, areaFilter, resguardanteFilter,
            this::applyFilters, this::onCardSinEtiquetar
        );
        chipsManager.conSiacor(this::siacorElegido, () -> ponerSiacor(null));
        presetPanel = new FilterPresetPanel(presetsBar, presetsHeader, categoriaFilter,
            searchField, areaFilter, resguardanteFilter, estadoChipGroup, desdeRegFilter, hastaRegFilter,
            () -> filterSinEtiquetar, this::ponerSinEtiquetar, () -> { currentPage = 0; applyFilters(); });
        presetPanel.conSiacor(this::siacorElegido, this::ponerSiacor);
        presetPanel.load();
        // What the bienes are worth is not shown to a dirección.
        if (!com.sibim.session.Permisos.veValores()) {
            if (statCardValor != null) { statCardValor.setVisible(false); statCardValor.setManaged(false); }
        }
        // Movements are Patrimonio's alone; the áreas no longer request transfers here.
        if (btnMovimiento != null) {
            // With several selected the bar above has it: not twice on screen.
            if (canManage) btnMovimiento.visibleProperty().bind(
                javafx.beans.binding.Bindings.size(table.getSelectionModel().getSelectedItems()).lessThan(2));
            else btnMovimiento.setVisible(false);
            btnMovimiento.managedProperty().bind(btnMovimiento.visibleProperty());
        }
        if (btnCambiarPersona != null) {
            var seleccion = javafx.beans.binding.Bindings.size(table.getSelectionModel().getSelectedItems());
            if (com.sibim.session.Permisos.gestionaDocumentos()) btnCambiarPersona.visibleProperty().bind(seleccion.lessThan(2));
            else btnCambiarPersona.setVisible(false);
            btnCambiarPersona.managedProperty().bind(btnCambiarPersona.visibleProperty());
            btnCambiarPersona.disableProperty().bind(seleccion.isEqualTo(0));
        }
        if (btnEditar   != null) { btnEditar.setVisible(canEdit);   btnEditar.setManaged(canEdit); }
        if (btnEditar != null && canEdit && !com.sibim.session.Permisos.editaFichaCompleta()) {
            btnEditar.setText("Actualizar datos");
            btnEditar.setTooltip(new Tooltip("Ubicación, estado físico, descripción y fotos del bien seleccionado  (Ctrl+E)"));
        }
        if (btnEliminar != null) {
            btnEliminar.setVisible(canEdit); btnEliminar.setManaged(canEdit);
            // Only Patrimonio (admin) registers a baja; everyone else prints the
            // solicitud for their área to sign and hand in (see onDelete).
            if (!SessionManager.isAdmin()) {
                btnEliminar.setText("Solicitar baja");
                btnEliminar.getStyleClass().setAll("button", "btn-secondary");
                btnEliminar.setTooltip(new Tooltip("Pide a Patrimonio la baja de los bienes seleccionados: le llega "
                    + "el aviso y sale el formato para firmar y entregar"));
            }
        }
        // "Nuevo Bien" and "Conteo físico" both write real inventory data
        // (the latter registers AJUSTE movements for every discrepancy).
        // Unlike Editar/Eliminar, these previously had no fx:id at all, so
        // nothing ever hid them: any logged-in user could create products or
        // run a physical count that silently adjusts stock. A new bien:
        // Patrimonio and the secretarías (8-dic-2026); the count, Patrimonio.
        if (btnNuevoBien    != null) { btnNuevoBien.setVisible(puedeDarDeAlta); btnNuevoBien.setManaged(puedeDarDeAlta); }
        if (btnConteoFisico != null) btnConteoFisico.setVisible(canManage);
        if (lblPista != null)
            table.getSelectionModel().getSelectedItems().addListener(
                (javafx.collections.ListChangeListener<Producto>) c -> actualizarPista());
        if (chkSinEtiquetar != null)
            chkSinEtiquetar.selectedProperty().addListener((o, antes, si) -> {
                if (poniendoSinEtiquetar || si == filterSinEtiquetar) return;
                ponerSinEtiquetar(si);
                currentPage = 0;
                applyFilters();
            });
        // Patrimonio's: they change the accounting values and whose name a bien is in.
        boolean revisa = com.sibim.session.Permisos.editaFichaCompleta();
        for (MenuItem m : new MenuItem[]{btnLoSeguro, btnCompletarDatos, btnCompletarFactura, btnCompletarGrupos, btnFotosCarpeta, btnUnirPersonas, btnQuitarTitulos, btnCostoLotes, btnSeriesRepetidas, btnMismaFactura, btnFolioFiscal, btnFacturasCarpeta, btnSiacorExcel, btnCostosDistintos, btnVidaIguales, btnResidual, btnUnirProveedores, btnJuntarBienes, btnFotosRepetidas, sepRevisarDatos,
                secFactura, sepEscrito, secEscrito, sepRepetidos, secRepetidos})
            if (m != null) m.setVisible(revisa);
        // 15-dic-2026: the direcciones and secretarías print the labels of their own bienes too.
        if (btnEtiquetasArea != null) {
            btnEtiquetasArea.setVisible(canEdit);
            if (!revisa) btnEtiquetasArea.setText("Imprimir etiquetas");
        }
        if (btnImportar     != null) btnImportar.setVisible(canManage);
        if (rootPane != null && canEdit) {
            rootPane.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == javafx.scene.input.KeyCode.N && ev.isControlDown() && puedeDarDeAlta) {
                    onNuevoBien(); ev.consume();
                } else if (ev.getCode() == javafx.scene.input.KeyCode.I && ev.isControlDown() && canManage) {
                    onImportarCsv(); ev.consume();
                } else if (ev.getCode() == javafx.scene.input.KeyCode.E && ev.isControlDown()
                        && table.getSelectionModel().getSelectedItem() != null) {
                    onEdit(); ev.consume();
                } else if (ev.getCode() == javafx.scene.input.KeyCode.G && ev.isControlDown()
                        && btnGuardarPreset != null && btnGuardarPreset.isVisible()) {
                    onGuardarPreset(); ev.consume();
                }
            });
        }
        if (rootPane != null) {
            rootPane.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == javafx.scene.input.KeyCode.F && ev.isControlDown()) {
                    searchField.requestFocus(); searchField.selectAll();
                    ev.consume();
                }
            });
        }
        // Ctrl+C on the selected rows copies their códigos (also in the context menu).
        table.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() != javafx.scene.input.KeyCode.C || !ev.isShortcutDown()) return;
            if (ProductosContextMenu.copiarCodigos(table)) ev.consume();
        });
        searchField.textProperty().addListener((obs, o, n) -> btnClearSearch.setVisible(!n.isBlank()));
        btnClearSearch.setOnAction(e -> { searchField.clear(); searchField.requestFocus(); });
        SearchUtils.setupSearchHistory("sibim/search-history/productos", searchField, this::applyFilters);
        // Opens on the whole inventory: a search or an área remembered from last time, with
        // the filters folded away, read as bienes missing. "Guardar filtro" is for keeping one.
        String busquedaPedida = NavigationContext.consumePendingBusqueda();
        if (busquedaPedida != null) searchField.setText(busquedaPedida);
        listo = true;
        // «Ver el código QR» is of one bien: grayed out unless exactly one is selected.
        if (miVerQr != null) {
            miVerQr.setDisable(true);
            table.getSelectionModel().getSelectedItems().addListener((javafx.collections.ListChangeListener<Producto>) c ->
                miVerQr.setDisable(table.getSelectionModel().getSelectedItems().size() != 1));
        }
        loadData();
        AnimationUtils.staggeredFadeInUp(
            java.util.List.of(statCardTotal, statCardValor, cardAlertas, cardSinEtiquetar), 300, 55);
        if (cardSinEtiquetar != null) {
            cardSinEtiquetar.getStyleClass().add("stat-card-clickable");
            cardSinEtiquetar.setOnMouseClicked(e -> onCardSinEtiquetar());
            AccessibilityUtils.asButton(cardSinEtiquetar, "Filtrar bienes sin etiqueta física");
            Tooltip.install(cardSinEtiquetar, new Tooltip("Clic para filtrar bienes sin etiqueta física"));
        }
        Platform.runLater(() -> searchField.requestFocus());
        if (helpAlertas      != null) DialogUtil.enableClickToShowTooltip(helpAlertas);
        if (helpTotal        != null) DialogUtil.enableClickToShowTooltip(helpTotal);
        if (helpValor        != null) DialogUtil.enableClickToShowTooltip(helpValor);
        if (helpChips    != null) DialogUtil.enableClickToShowTooltip(helpChips);
        if (helpPresets  != null) DialogUtil.enableClickToShowTooltip(helpPresets);
        if (helpFechaReg != null) DialogUtil.enableClickToShowTooltip(helpFechaReg);
        if (helpResumen  != null) DialogUtil.enableClickToShowTooltip(helpResumen);
    }

    // ── Table setup ──────────────────────────────────────────────────────────

    private void setupTable() {
        // What the bienes are worth is not shown to a dirección: out before «Restaurar columnas»
        // takes the table's columns, or it would bring it back.
        if (!com.sibim.session.Permisos.veValores()) table.getColumns().remove(colValor);
        tableManager = new ProductosTableManager(
            table, colNombre, colCodigo, colCategoria, colArea, colResguardante,
            colStock, colValor, colEstadoFisico, colEstado, () -> enResguardo,
            pageSizeBox, lblTotal, lblPage, btnPrev, btnNext,
            btnMovimiento, btnQr, btnEditar, btnEliminar, btnExportarSeleccion,
            THUMBNAIL_CACHE, log, canEdit, () -> canEdit,
            this::onEdit, this::onDelete,
            this::showProductDetail, this::showMovimientoTimeline,
            this::exportarEtiquetasQr, this::exportarEtiquetaFisica,
            id -> id.equals(pendingHighlightId) || iluminados.contains(id), bulkBarManager,
            () -> { pageSize = pageSizeBox.getValue(); currentPage = 0; loadPage(false); },
            reporteService, movimientoService);
        tableManager.setOnClearFilters(this::onClearFilters);
        tableManager.setVerSiacor(() -> diceSuClave(siacorElegido()));
        var sinSeleccion = javafx.beans.binding.Bindings.isEmpty(table.getSelectionModel().getSelectedItems());
        if (btnFicha != null) btnFicha.disableProperty().bind(sinSeleccion);
        if (btnEtiqueta != null) btnEtiqueta.disableProperty().bind(sinSeleccion);
        // Captured now, before the saved column preferences are applied, so it restores the FXML defaults.
        Runnable restaurarColumnas = DialogUtil.captureColumnReset(table, null);
        tableManager.setup();
        agregarCambiarDatosAlMenu();
        com.sibim.util.ColumnasLegibles.crecen(colNombre, colArea, colResguardante);
        // The table's ⋮: which columns show and «Restaurar columnas» (it was an icon without a name), as Movimientos.
        List<TableColumn<Producto, ?>> opcionales = new java.util.ArrayList<>(List.of(colCodigo, colCategoria,
            colResguardante, colArea, colStock, colValor, colEstadoFisico, colEstado));
        if (!com.sibim.session.Permisos.veValores()) opcionales.remove(colValor);
        com.sibim.util.MenuDeLaTabla.instalar(table, List.of(), opcionales, restaurarColumnas,
            "Columnas que se ven y Restaurar columnas");
        // expose empty-state refs set up inside TableManager
        emptyStateMsg         = tableManager.emptyStateMsg;
        emptyStateHint        = tableManager.emptyStateHint;
        btnEmptyLimpiar       = tableManager.btnEmptyLimpiar;
        emptyStatePlaceholder = tableManager.emptyStatePlaceholder;
    }

    // ── Filters & chips ──────────────────────────────────────────────────────

    private void setupStatusChips() {
        estadoChipGroup = new ToggleGroup();
        // What these filter is the garantía: "Activo / Vencido" read as the bien's own state.
        // The filter (and the saved filters) still say Activo / Vencido underneath.
        Label titulo = new Label("Garantía:");
        titulo.getStyleClass().add("form-label");
        statusChipsBar.getChildren().add(titulo);
        String[][] chips = {
            {"Todos",      "Todos",   null},
            {"Sin vencer", "Activo",  "filter-chip-green"},
            {"Vencida",    "Vencido", "filter-chip-purple"}
        };
        for (String[] entry : chips) {
            ToggleButton chip = new ToggleButton(entry[0]);
            chip.setUserData(entry[1]);
            chip.setToggleGroup(estadoChipGroup);
            chip.getStyleClass().add("filter-chip");
            if (entry[2] != null) chip.getStyleClass().add(entry[2]);
            if ("Todos".equals(entry[0])) chip.setSelected(true);
            chip.setOnAction(e -> { currentPage = 0; applyFilters(); });
            statusChipsBar.getChildren().add(chip);
        }
    }

    private void setupFilters() {
        DialogUtil.runAsync(
            () -> categoriaService.findAll(),
            cats -> {
                categoriaFilter.getItems().setAll(cats);
                categoriaFilter.setCellFactory(lv -> ProductosListCells.categoriaListCell());
                com.sibim.util.FiltroEscribible.instalar(categoriaFilter, Categoria::getNombre, "Categoría…");
                // Consume category pre-filter set by Dashboard pie chart click
                String pendingCat = NavigationContext.consumePendingCategoryFilter();
                if (pendingCat != null) {
                    cats.stream()
                        .filter(c -> pendingCat.equalsIgnoreCase(c.getNombre()))
                        .findFirst()
                        .ifPresent(categoriaFilter::setValue);
                }
            },
            e -> log.error("No se pudieron cargar las categorías para el filtro", e)
        );

        SearchUtils.debounce(searchField, 280, q -> { currentPage = 0; applyFilters(); });
        categoriaFilter.valueProperty().addListener((obs, o, n) -> { currentPage = 0; applyFilters(); });

        // Type to find the área or the person (5-nov-2026); empty is "all".
        FiltroArea.configurar(areaFilter);
        areaFilter.valueProperty().addListener((obs, o, n) -> { currentPage = 0; applyFilters(); });

        resguardanteFilter.getItems().clear();
        com.sibim.util.FiltroEscribible.instalar(resguardanteFilter, "Resguardante…");
        resguardanteFilter.valueProperty().addListener((obs, o, n) -> { currentPage = 0; applyFilters(); });

        String pendingArea = NavigationContext.consumePendingAreaFilter();
        if (pendingArea != null && com.sibim.util.FiltroEscribible.opciones(areaFilter).contains(pendingArea)) {
            areaFilter.setValue(pendingArea);
        }
        // Ctrl+N from any screen; a dirección doesn't register bienes (8-dic-2026).
        if (NavigationContext.consumePendingNuevoBien() && puedeDarDeAlta) {
            Platform.runLater(this::onNuevoBien);
        }
        String abrir = NavigationContext.consumePendingAbrir();
        switch (abrir) {
            case "completar" -> Platform.runLater(this::onCompletarDatos);
            // The bienes the secretarías gave de alta, from the bell or «Por hacer» (8-dic-2026).
            case "altas"     -> Platform.runLater(() -> com.sibim.controller.dialogs.SolicitudesDialog.show(table.getScene(),
                com.sibim.controller.dialogs.SolicitudesDialog.ALTAS, () -> { refreshing = true; loadData(); }));
            // The marca, modelo, serie or color the áreas wrote, from the bell or «Por hacer» (17-dic-2026).
            case "datosareas" -> Platform.runLater(() -> com.sibim.controller.dialogs.DatosDeAreasDialog.show(
                table.getScene(), () -> { refreshing = true; loadData(); }));
            // What an área wrote and what Patrimonio said, from its bell (17-dic-2026).
            case "misdatos"  -> Platform.runLater(() -> com.sibim.controller.dialogs.SolicitudesDialog.show(table.getScene(),
                com.sibim.controller.dialogs.SolicitudesDialog.DATOS, null));
            case "grupos"    -> Platform.runLater(this::onCompletarGrupos);
            case "porfactura" -> Platform.runLater(this::onCompletarFactura);
            case "seguro"    -> Platform.runLater(this::onLoSeguro);
            case "fotoscarpeta" -> Platform.runLater(this::onFotosCarpeta);
            case "facturascarpeta" -> Platform.runLater(this::onFacturasCarpeta);
            case "siacorexcel" -> Platform.runLater(this::onSiacorExcel);
            // 24-nov-2026: 691 bienes without color said it in their name; straight to the review.
            case "colores"   -> Platform.runLater(() -> conInventario(bienes -> com.sibim.controller.dialogs.CompletarDatosDialog.showTomarColores(bienes, this::alCorregirDatos)));
            case "unir"      -> Platform.runLater(this::onUnirPersonas);
            case "titulos"   -> Platform.runLater(this::onQuitarTitulos);
            case "lotes"     -> Platform.runLater(this::onCostoLotes);
            case "observados" -> Platform.runLater(() -> com.sibim.controller.dialogs.RevisarBienesDialog.show(null,
                com.sibim.controller.dialogs.RevisarBienesDialog.Vista.OBSERVADOS, this::alCorregirDatos));
            case "series"    -> Platform.runLater(this::onSeriesRepetidas);
            case "factura"   -> Platform.runLater(this::onMismaFactura);
            case "juntar"    -> Platform.runLater(this::onJuntarBienes);
            case "fotos"     -> Platform.runLater(this::onFotosRepetidas);
            case "folio"     -> Platform.runLater(this::onFolioFiscal);
            case "proveedores" -> Platform.runLater(this::onUnirProveedores);
            case "tipo"      -> Platform.runLater(this::onPonerMueble);
            case "residual"  -> Platform.runLater(this::onPonerResidual);
            case "costos"    -> Platform.runLater(this::onCostosDistintos);
            case "vidaiguales" -> Platform.runLater(this::onVidaUtilDeIguales);
            // 15-dic-2026: a clave SIACOR that two bienes have, from «Por hacer».
            case "siacorrepetidas" -> Platform.runLater(() -> ponerSiacor(ProductoFiltro.Siacor.REPETIDA));
            // Completar datos on the dato the most bienes can take from their name's twins.
            case "mismonombre" -> Platform.runLater(() -> conInventario(bienes -> com.sibim.controller.dialogs.CompletarDatosDialog.show(bienes,
                java.util.Objects.requireNonNullElse(com.sibim.service.DelMismoNombre.conMas(bienes),
                    com.sibim.service.CalidadDatosService.Dato.PRECIO), this::alCorregirDatos)));
            case "etiquetas" -> Platform.runLater(this::onEtiquetasArea);
            default -> {
                // Inicio › Por hacer: "completar:PRECIO" opens on that dato.
                if (abrir.startsWith("completar:")) {
                    var dato = com.sibim.service.CalidadDatosService.Dato.valueOf(abrir.substring("completar:".length()));
                    Platform.runLater(() -> conInventario(bienes -> com.sibim.controller.dialogs.CompletarDatosDialog.show(bienes, dato, this::alCorregirDatos)));
                }
            }
        }
    }

    // ── Data loading ─────────────────────────────────────────────────────────

    private void loadData() {
        if (!loading.compareAndSet(false, true)) { recargaPendiente = true; return; }
        if (dataLoader == null) dataLoader = new ProductosDataLoader(productoService);
        tableManager.showSkeletonPlaceholder();
        spinner.setVisible(true); spinner.setManaged(true);

        ProductosFilterState snap = snapshotFilters();
        contarPendiente = false;
        dataLoader.loadData(snap.toFiltro(), snap.pageSize(), snap.offset(),
            result -> {
                loading.set(false);
                if (tableManager.skeletonPulse != null) { tableManager.skeletonPulse.stop(); tableManager.skeletonPulse = null; }
                table.setPlaceholder(emptyStatePlaceholder);
                refreshResguardanteOptions(result.resguardantes());
                totalFiltered = result.count();
                enResguardo = result.enResguardo();
                ponerPendientes(result.pendientes());
                filteredData.setAll(result.pageData());
                updateTablePage();
                despuesDeCargar(snap);
                updateStats(result.stats());
                contarPorRevisar();
                spinner.setVisible(false); spinner.setManaged(false);
                if (recargaPendiente) { recargaPendiente = false; loadData(); return; }
                if (refreshing) { NotificacionUtil.info(table.getScene(), "Lista actualizada"); refreshing = false; }
                if (abrirPrimeroDeLaPagina) {
                    abrirPrimeroDeLaPagina = false;
                    if (!filteredData.isEmpty()) Platform.runLater(() -> {
                        table.getSelectionModel().clearAndSelect(0);
                        showProductDialog(filteredData.get(0));
                    });
                }
                String pendingId = NavigationContext.consumePendingProductId();
                if (pendingId != null) {
                    final String id = pendingId;
                    Platform.runLater(() -> {
                        for (int i = 0; i < filteredData.size(); i++) {
                            if (id.equals(filteredData.get(i).getId())) {
                                table.getSelectionModel().clearAndSelect(i);
                                table.scrollTo(i);
                                table.requestFocus();
                                break;
                            }
                        }
                    });
                }
            },
            ex -> {
                loading.set(false);
                recargaPendiente = false;
                if (tableManager.skeletonPulse != null) { tableManager.skeletonPulse.stop(); tableManager.skeletonPulse = null; }
                table.setPlaceholder(emptyStatePlaceholder);
                spinner.setVisible(false); spinner.setManaged(false);
                NotificacionUtil.errorConAccion(table.getScene(),
                    "No se pudo cargar los bienes. Verifica la conexión.", "Reintentar", () -> loadData());
            });
    }

    /** Loads a single page in the background using current filter state.
     *  @param contar whether a filter changed, so the numbers of the tabs are counted again
     *                (not when only the page or the tab changes: they stay the same) */
    private void loadPage(boolean contar) {
        if (!listo) return;
        if (!loading.compareAndSet(false, true)) { recargaPendiente = true; contarPendiente |= contar; return; }
        if (dataLoader == null) dataLoader = new ProductosDataLoader(productoService);
        spinner.setVisible(true); spinner.setManaged(true);

        ProductosFilterState snap = snapshotFilters();
        boolean cuenta = contar || contarPendiente || pendientes == null;
        contarPendiente = false;

        dataLoader.loadPage(snap.toFiltro(), snap.pageSize(), snap.offset(), cuenta,
            result -> {
                loading.set(false);
                totalFiltered = result.count();
                enResguardo = result.enResguardo();
                if (result.pendientes() != null) ponerPendientes(result.pendientes());
                filteredData.setAll(result.page());
                updateTablePage();
                despuesDeCargar(snap);
                spinner.setVisible(false); spinner.setManaged(false);
                if (recargaPendiente) { recargaPendiente = false; loadData(); return; }
                if (refreshing) { NotificacionUtil.info(table.getScene(), "Lista actualizada"); refreshing = false; }
            },
            ex -> {
                loading.set(false);
                recargaPendiente = false;
                spinner.setVisible(false); spinner.setManaged(false);
                NotificacionUtil.errorConAccion(table.getScene(),
                    "No se pudo cargar los bienes. Verifica la conexión.", "Reintentar", () -> loadPage(true));
            });
    }

    /** What every load leaves on screen besides the rows: the chips, «Limpiar», the empty table's
     *  words, the count of «Más filtros» and the hint of the bottom bar. */
    private void despuesDeCargar(ProductosFilterState snap) {
        chipsManager.refresh(snap.busqueda(), snap.catId(), snap.area(), snap.resguardante(),
            snap.estado(), snap.desdeReg(), snap.hastaReg());
        // A bien that was already on screen keeps its row as it was drawn: without its clave.
        boolean conClave = diceSuClave(snap.siacor());
        if (conClave != diciendoSiacor) { diciendoSiacor = conClave; table.refresh(); }
        vacioDeLaPestana(snap);
        textoMasFiltros();
        actualizarPista();
        avisarNumeroDeAntes(snap.busqueda());
    }

    @FXML private HBox avisoNumero;
    @FXML private Label avisoNumeroTexto;
    @FXML private Button avisoNumeroVer;

    /** Someone looks for a número read on a paper of before they changed (9-dic-2026: of 1,403, 942
     *  are another bien's now and 461 nobody's): over the list, which bien it was. */
    private void avisarNumeroDeAntes(String escrito) {
        if (avisoNumero == null) return;
        if (com.sibim.util.ProductoUtils.claveCodigo(escrito) == null) { verAvisoNumero(false); return; }
        DialogUtil.runAsync(() -> productoService.tuvieronElNumero(escrito), antes -> {
            if (!escrito.equals(snapshotFilters().busqueda())) return;   // another search since
            verAvisoNumero(!antes.isEmpty());
            if (antes.isEmpty()) return;
            Producto p = antes.get(0);
            avisoNumeroTexto.setText(textoNumeroDeAntes(escrito, antes));
            avisoNumeroVer.setText("Ver el " + p.getCodigo());
            avisoNumeroVer.setOnAction(e -> showProductDialog(p));
        }, e -> log.debug("No se pudo ver quién tenía antes el {}", escrito, e));
    }

    static String textoNumeroDeAntes(String escrito, List<Producto> antes) {
        Producto p = antes.get(0);
        return "¿Lo lees en un papel de antes? El " + com.sibim.util.ProductoUtils.claveCodigo(escrito) + " de entonces es ahora el " + p.getCodigo() + ": " + p.getNombre()
            + (antes.size() == 1 ? "" : " (y " + antes.stream().skip(1).map(Producto::getCodigo).limit(3)
                .collect(java.util.stream.Collectors.joining(", ")) + ")");
    }

    private void verAvisoNumero(boolean ver) {
        avisoNumero.setVisible(ver);
        avisoNumero.setManaged(ver);
    }

    // ── The tabs: what needs attending to (4-dic-2026, «A») ───────────────────────────────

    private void setupPestanas() {
        if (pestanas == null) return;
        tabs = new com.sibim.util.Pestanas<>(pestanas);
        com.sibim.util.Pestanas.Tono aviso = com.sibim.util.Pestanas.Tono.AVISO;
        tabs.agregar(null, "mdi2p-package-variant-closed", "Todos",
            "Todos los bienes de la búsqueda y los filtros", null);
        tabs.agregar(ProductoFiltro.Pendiente.SIN_RESGUARDO, "mdi2f-file-alert-outline", "Sin resguardo",
            "Los que no están en un resguardo vigente: nadie ha firmado por ellos", aviso);
        tabs.agregar(ProductoFiltro.Pendiente.SIN_FOTO, "mdi2c-camera-off", "Sin foto",
            "Los que todavía no tienen foto", aviso);
        // What the bienes are worth is not shown to a dirección.
        if (com.sibim.session.Permisos.veValores())
            tabs.agregar(ProductoFiltro.Pendiente.SIN_COSTO, "mdi2c-cash-remove", "Sin costo",
                "Los que no tienen su costo de adquisición, o tienen $1.00 (se escribió para no dejarlo vacío)", aviso);
        tabs.agregar(ProductoFiltro.Pendiente.MAL_ESTADO, "mdi2a-alert-circle-outline", "En mal estado",
            "Estado físico Malo o Deficiente: para revisarlos o pedir su baja", aviso);
        // «En mal estado › Ver cuáles» of an área's Inicio: before the first load, which brings it.
        String cual = NavigationContext.consumePendingPestanaBienes();
        if (cual != null) {
            pendiente = ProductoFiltro.Pendiente.valueOf(cual);
            tabs.elegir(pendiente);
        }
        tabs.alCambiar(que -> {
            if (que == pendiente) return;
            pendiente = que;
            currentPage = 0;
            loadPage(false);
        });
        setupSiacor();
        setupRevisarMisBienes();
    }

    /** At the end of the tabs, so it goes together with any of them: «Sin costo» of those with clave. */
    private void setupSiacor() {
        if (!canManage) return;
        javafx.scene.layout.Region espacio = new javafx.scene.layout.Region();
        HBox.setHgrow(espacio, javafx.scene.layout.Priority.ALWAYS);
        siacorFilter = new ComboBox<>(FXCollections.observableArrayList(SIACOR_TODOS, SIACOR_CON, SIACOR_SIN, SIACOR_REPETIDA));
        siacorFilter.setId("siacorFilter");
        siacorFilter.setValue(SIACOR_TODOS);
        siacorFilter.setPrefWidth(222);   // «Clave SIACOR repetida» whole
        siacorFilter.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        siacorFilter.setAccessibleText("Clave SIACOR");
        Tooltip ayuda = new Tooltip("Los bienes que ya tienen su clave de SIACOR (contabilidad) o los que todavía no. "
            + "Con clave, se lee junto al número de cada bien. «Repetida»: una clave que tienen dos bienes; "
            + "clic derecho › «Cambiar la clave SIACOR…» para dejársela al que es");
        ayuda.setWrapText(true);
        ayuda.setMaxWidth(280);
        siacorFilter.setTooltip(ayuda);
        siacorFilter.valueProperty().addListener((o, antes, ahora) -> { currentPage = 0; applyFilters(); });
        pestanas.getChildren().addAll(espacio, siacorFilter);
        com.sibim.util.ConIconos.campo(siacorFilter, "mdi2p-pound");
    }

    /** Whether the rows on screen were drawn with their clave SIACOR. */
    private boolean diciendoSiacor = false;

    private ProductoFiltro.Siacor siacorElegido() {
        String v = siacorFilter == null ? null : siacorFilter.getValue();
        return SIACOR_CON.equals(v) ? ProductoFiltro.Siacor.CON_CLAVE : SIACOR_SIN.equals(v) ? ProductoFiltro.Siacor.SIN_CLAVE
            : SIACOR_REPETIDA.equals(v) ? ProductoFiltro.Siacor.REPETIDA : null;
    }

    /** The rows say their clave: those with one, and the repeated ones (to see which two share it). */
    static boolean diceSuClave(ProductoFiltro.Siacor s) {
        return s == ProductoFiltro.Siacor.CON_CLAVE || s == ProductoFiltro.Siacor.REPETIDA;
    }

    private void ponerSiacor(ProductoFiltro.Siacor cual) {
        if (siacorFilter != null)
            siacorFilter.setValue(cual == null ? SIACOR_TODOS : switch (cual) {
                case CON_CLAVE -> SIACOR_CON;
                case SIN_CLAVE -> SIACOR_SIN;
                case REPETIDA -> SIACOR_REPETIDA;
            });
    }

    /** For the áreas, at the end of the tabs: how many of its bienes still wait for its answer,
     *  and the window where it gives it (12-dic-2026). Until then that was only in Inicio, and a
     *  dirección that came straight to Bienes went through them one by one without it counting. */
    private void setupRevisarMisBienes() {
        if (SessionManager.isAdmin()) return;
        javafx.scene.layout.Region espacio = new javafx.scene.layout.Region();
        HBox.setHgrow(espacio, javafx.scene.layout.Priority.ALWAYS);
        FontIcon icono = new FontIcon("mdi2c-clipboard-check-multiple-outline");
        icono.getStyleClass().add("btn-icon");
        btnRevisarMisBienes = new Button("Revisar mis bienes", icono);
        btnRevisarMisBienes.setId("btnRevisarMisBienes");
        btnRevisarMisBienes.getStyleClass().add("btn-primary");
        btnRevisarMisBienes.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        btnRevisarMisBienes.setTooltip(new Tooltip("Di de cada bien si sí es de tu área; también se contesta al «Actualizar datos»"));
        btnRevisarMisBienes.setOnAction(e -> revisarMisBienes());
        btnRevisarMisBienes.setVisible(false);
        btnRevisarMisBienes.managedProperty().bind(btnRevisarMisBienes.visibleProperty());
        pestanas.getChildren().addAll(espacio, btnRevisarMisBienes);
    }

    private void revisarMisBienes() {
        java.util.Set<String> mias = SessionManager.getAccessibleAreas();
        com.sibim.controller.dialogs.RevisarBienesDialog.show(mias != null && mias.size() == 1 ? mias.iterator().next() : null,
            com.sibim.controller.dialogs.RevisarBienesDialog.Vista.POR_REVISAR, this::loadData);
    }

    /** Of all its bienes, whatever the filters say; the button goes away when none is left. */
    private void contarPorRevisar() {
        if (btnRevisarMisBienes == null) return;
        DialogUtil.runAsync(productoService::contarPorRevisar,
            n -> {
                btnRevisarMisBienes.setText("Revisar mis bienes · " + (n == 1 ? "falta 1" : "faltan " + FormatUtils.miles(n.intValue())));
                btnRevisarMisBienes.setVisible(n > 0);
            },
            e -> log.warn("No se pudieron contar los bienes por revisar", e));
    }

    /** The numbers of the tabs; «Sin resguardo» goes away when it can't be known (the demo). */
    private void ponerPendientes(ProductoRepository.Pendientes p) {
        if (p == null) return;
        pendientes = p;
        if (tabs == null) return;
        tabs.numero(null, p.de(null));
        for (ProductoFiltro.Pendiente que : ProductoFiltro.Pendiente.values()) tabs.numero(que, p.de(que));
    }

    /** A tab with nothing in it is good news: «Todos tienen su foto». */
    private void vacioDeLaPestana(ProductosFilterState snap) {
        if (pendiente == null || totalFiltered > 0 || emptyStateMsg == null) return;
        String todos = switch (pendiente) {
            case SIN_RESGUARDO -> "todos están en un resguardo";
            case SIN_FOTO -> "todos tienen su foto";
            case SIN_COSTO -> "todos tienen su costo";
            case MAL_ESTADO -> "ninguno está en mal estado";
        };
        boolean filtrado = snap.conPendiente(null).hasActiveFilters();
        emptyStateMsg.setText(filtrado ? "De estos bienes, " + todos
            : Character.toUpperCase(todos.charAt(0)) + todos.substring(1));
        if (emptyStateHint != null) { emptyStateHint.setVisible(false); emptyStateHint.setManaged(false); }
    }

    /** Bottom bar: «Elige un bien», the número and name of the one selected (at 1366 px the
     *  número is what fits), or how many. */
    private void actualizarPista() {
        if (lblPista == null) return;
        List<Producto> sel = table.getSelectionModel().getSelectedItems();
        lblPista.getStyleClass().remove("bienes-pista-elegido");
        lblPista.setTooltip(null);
        if (sel.isEmpty()) {
            lblPista.setText("Elige un bien");
        } else if (sel.size() == 1 && sel.get(0) != null) {
            Producto p = sel.get(0);
            String nombre = p.getNombre() == null ? "" : p.getNombre().trim();
            String codigo = p.getCodigo() == null ? "" : p.getCodigo().trim();
            lblPista.setText(codigo.isEmpty() ? nombre : nombre.isEmpty() ? codigo : codigo + " · " + nombre);
            lblPista.setTooltip(new Tooltip(lblPista.getText()));
            lblPista.getStyleClass().add("bienes-pista-elegido");
        } else {
            lblPista.setText(FormatUtils.plural(sel.size(), "elegido", "elegidos"));
            lblPista.getStyleClass().add("bienes-pista-elegido");
        }
    }

    // ── «Más filtros»: fechas de registro, garantía, sin etiquetar, guardar el filtro ────────

    /** Folded unless opened: the one row of filters is what is used all day. The button says how
     *  many of its filters are on while folded. */
    private void setupMasFiltros() {
        if (btnToggleFiltros == null || filterBar == null) return;
        java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage(DialogUtil.class);
        boolean abierto = prefs.getBoolean(MAS_FILTROS_ABIERTO, false);
        filterBar.setVisible(abierto);
        filterBar.setManaged(abierto);
        FontIcon icono = new FontIcon("mdi2f-filter-variant");
        icono.getStyleClass().add("btn-icon");
        btnToggleFiltros.setGraphic(icono);
        btnToggleFiltros.setOnAction(e -> {
            boolean abrir = !filterBar.isVisible();
            filterBar.setVisible(abrir);
            filterBar.setManaged(abrir);
            prefs.putBoolean(MAS_FILTROS_ABIERTO, abrir);
            textoMasFiltros();
        });
        textoMasFiltros();
    }

    private void textoMasFiltros() {
        if (btnToggleFiltros == null || filterBar == null) return;
        if (filterBar.isVisible()) { btnToggleFiltros.setText("Menos filtros"); return; }
        int n = (desdeRegFilter != null && desdeRegFilter.getValue() != null) || (hastaRegFilter != null && hastaRegFilter.getValue() != null) ? 1 : 0;
        if (!"Todos".equals(getSelectedEstado())) n++;
        if (filterSinEtiquetar) n++;
        btnToggleFiltros.setText(n == 0 ? "Más filtros" : "Más filtros (" + n + ")");
    }

    private void refreshResguardanteOptions(List<String> options) {
        com.sibim.util.FiltroEscribible.opciones(resguardanteFilter, options);
    }

    private void updateStats(ProductoRepository.InventarioStats stats) {
        if (lblStatTotal   != null) AnimationUtils.animateCount(lblStatTotal,   stats.total(), 700);
        if (lblStatValor   != null) AnimationUtils.animateCount(lblStatValor,   AnimationUtils.centavos(stats.valorTotal()), 880,
            v -> FormatUtils.formatCurrency(BigDecimal.valueOf(v, 2)));
        if (lblStatAlertas != null) AnimationUtils.animateCount(lblStatAlertas, stats.alertas(), 580);
        if (lblStatSinEtiquetar != null) AnimationUtils.animateCount(lblStatSinEtiquetar, stats.sinEtiquetar(), 600);

        // Pop the stat cards once their numbers finish counting
        javafx.animation.PauseTransition pop = new javafx.animation.PauseTransition(javafx.util.Duration.millis(900));
        pop.setOnFinished(e -> {
            if (statCardTotal != null) AnimationUtils.statCardPop(statCardTotal);
            if (statCardValor != null) AnimationUtils.statCardPop(statCardValor);
        });
        pop.play();
    }

    private String getSelectedEstado() {
        if (estadoChipGroup == null) return "Todos";
        Toggle t = estadoChipGroup.getSelectedToggle();
        return t == null ? "Todos" : ProductosChipsManager.estadoDe(t);
    }

    /** Snapshots all filter form values on the FX thread — safe to pass to a background Task. */
    private ProductosFilterState snapshotFilters() {
        String busqueda = searchField.getText() != null ? searchField.getText().toLowerCase().strip() : "";
        String catId = categoriaFilter.getValue() != null ? categoriaFilter.getValue().getId() : null;
        String area  = areaFilter.getValue() != null ? areaFilter.getValue() : null;
        String resguardante = resguardanteFilter.getValue();
        EstadoProducto estado = ProductosChipsManager.parseEstado(getSelectedEstado());
        LocalDate desdeReg = desdeRegFilter != null ? desdeRegFilter.getValue() : null;
        LocalDate hastaReg = hastaRegFilter != null ? hastaRegFilter.getValue() : null;
        return new ProductosFilterState(busqueda, catId, area, resguardante, estado,
                filterSinEtiquetar, desdeReg, hastaReg, currentPage, pageSize, pendiente, siacorElegido());
    }

    private void applyFilters() {
        currentPage = 0;
        loadPage(true);
    }

    private void updateTablePage() {
        tableManager.updateTablePage(filteredData, currentPage, pageSize, totalFiltered);
    }

    // ── FXML action handlers ─────────────────────────────────────────────────

    @FXML private void onPrev() { if (currentPage > 0) { currentPage--; loadPage(false); } }
    @FXML private void onNext() { currentPage++; loadPage(false); }
    @FXML private void onRefresh() { refreshing = true; loadData(); }

    @FXML private MenuItem btnCompletarDatos;
    @FXML private MenuItem btnCompletarGrupos;
    @FXML private MenuItem btnCompletarFactura;
    @FXML private MenuItem btnLoSeguro;
    @FXML private MenuItem btnFotosCarpeta;
    @FXML private MenuItem btnUnirPersonas;
    @FXML private MenuItem btnQuitarTitulos;
    @FXML private MenuItem btnSeriesRepetidas;
    @FXML private MenuItem btnMismaFactura;
    @FXML private MenuItem btnJuntarBienes;
    @FXML private MenuItem btnFolioFiscal;
    @FXML private MenuItem btnResidual;
    @FXML private MenuItem btnCostosDistintos;
    @FXML private MenuItem btnVidaIguales;
    @FXML private MenuItem btnFacturasCarpeta;
    @FXML private MenuItem btnSiacorExcel;
    @FXML private MenuItem btnUnirProveedores;
    @FXML private MenuItem btnFotosRepetidas;
    @FXML private MenuItem btnCostoLotes;
    @FXML private MenuItem btnEtiquetasArea;
    @FXML private SeparatorMenuItem sepRevisarDatos;
    /** The section titles of «Más» and their separators (19-nov-2026), hidden with the rest for an área. */
    @FXML private MenuItem secFactura, secEscrito, secRepetidos;
    @FXML private SeparatorMenuItem sepEscrito, sepRepetidos;

    /** The inventory, off the FX thread, and then the screen that fixes something in it. */
    private void conInventario(java.util.function.Consumer<List<Producto>> abrir) {
        DialogUtil.runAsyncWithProgress(table.getScene(), "Cargando bienes…",
            () -> productoService.getAll(), abrir,
            e -> NotificacionUtil.error(table.getScene(), "No se pudo cargar el inventario"));
    }

    private void alCorregirDatos() {
        refreshing = true;
        loadData();
    }

    @FXML
    private void onCompletarDatos() {
        conInventario(bienes -> com.sibim.controller.dialogs.CompletarDatosDialog.show(bienes, this::alCorregirDatos));
    }

    @FXML
    private void onFotosCarpeta() {
        conInventario(bienes -> com.sibim.controller.dialogs.FotosDeCarpetaDialog.show(bienes, null, this::alCorregirDatos));
    }

    /** The four fixes SIBIM makes without a doubt, in one window (24-nov-2026). */
    @FXML
    private void onLoSeguro() {
        conInventario(bienes -> com.sibim.controller.dialogs.LoSeguroDialog.show(bienes, this::alCorregirDatos));
    }

    @FXML
    private void onCompletarFactura() {
        conInventario(bienes -> com.sibim.controller.dialogs.CompletarPorFacturaDialog.show(bienes, null,
            guardados -> { if (!guardados.isEmpty()) alCorregirDatos(); }));
    }

    @FXML
    private void onCompletarGrupos() {
        conInventario(bienes -> com.sibim.controller.dialogs.CompletarPorGruposDialog.show(bienes, null,
            guardados -> { if (!guardados.isEmpty()) alCorregirDatos(); }));
    }

    @FXML
    private void onUnirPersonas() {
        DialogUtil.runAsyncWithProgress(table.getScene(), "Buscando personas repetidas…",
            () -> java.util.Map.entry(productoService.getAll(), new com.sibim.service.ResguardoService().getAll()),
            datos -> com.sibim.controller.dialogs.UnirPersonasDialog.show(datos.getKey(), datos.getValue(), this::alCorregirDatos),
            e -> NotificacionUtil.error(table.getScene(), "No se pudieron cargar los datos"));
    }

    @FXML
    private void onQuitarTitulos() {
        DialogUtil.runAsyncWithProgress(table.getScene(), "Buscando nombres con título…",
            () -> com.sibim.service.CalidadDatosService.nombresConTitulo(productoService.getAll(),
                new com.sibim.service.ResguardoService().getAll(),
                com.sibim.service.TitularesArea.todos(new com.sibim.repository.ConfiguracionRepository())),
            nombres -> com.sibim.controller.dialogs.QuitarTitulosDialog.show(nombres, this::alCorregirDatos),
            e -> NotificacionUtil.error(table.getScene(), "No se pudieron cargar los datos"));
    }

    @FXML
    private void onCostoLotes() {
        conInventario(bienes -> com.sibim.controller.dialogs.CostoLotesDialog.show(bienes, this::alCorregirDatos));
    }

    @FXML
    private void onSeriesRepetidas() {
        conInventario(bienes -> com.sibim.controller.dialogs.SeriesRepetidasDialog.show(bienes, this::alCorregirDatos));
    }

    @FXML
    private void onFotosRepetidas() {
        com.sibim.controller.dialogs.FotosRepetidasDialog.show(table.getScene(), productoService, this::alCorregirDatos);
    }

    /** Two records of one bien: the one selected in the table is the first. */
    @FXML
    private void onJuntarBienes() {
        Producto elegido = table.getSelectionModel().getSelectedItem();
        conInventario(bienes -> com.sibim.controller.dialogs.JuntarBienesDialog.show(bienes, elegido, this::alCorregirDatos));
    }

    /** Bienes › Más › «Unir lo escrito de dos formas»: proveedor, marca, color and tipo. */
    @FXML
    private void onUnirProveedores() {
        conInventario(bienes -> {
            var repetidos = com.sibim.service.CalidadDatosService.escritosDeDosFormas(bienes);
            if (repetidos.isEmpty()) {
                NotificacionUtil.info(table.getScene(), "Cada proveedor, marca, color y tipo está escrito de una sola forma");
                return;
            }
            com.sibim.controller.dialogs.UnirEscritosDialog.show(repetidos, this::alCorregirDatos);
        });
    }

    /** Inicio › Por hacer › «Poner MUEBLE»: the tipo de bien their CONAC account gives, to every
     *  bien in force without one, after saying how many of what; undone from the notice. */
    private void onPonerMueble() {
        conInventario(bienes -> {
            List<Producto> estos = com.sibim.service.CalidadDatosService.sinTipoConSugerencia(bienes);
            if (estos.isEmpty()) {
                NotificacionUtil.info(table.getScene(), "Todos los bienes que no son vehículo ya tienen tipo de bien");
                return;
            }
            java.util.Map<String, Long> porArea = estos.stream().collect(java.util.stream.Collectors.groupingBy(
                p -> java.util.Objects.requireNonNullElse(p.getArea(), "Sin área"), java.util.stream.Collectors.counting()));
            String areas = porArea.entrySet().stream().sorted(java.util.Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(6).map(e -> "• " + e.getKey() + ": " + e.getValue())
                .collect(java.util.stream.Collectors.joining("\n")) + (porArea.size() > 6 ? "\n• y " + (porArea.size() - 6) + " áreas más" : "");
            if (!com.sibim.util.ConfirmacionUtil.confirmar("Tipo de bien: MUEBLE",
                    FormatUtils.plural(estos.size(), "bien no tiene", "bienes no tienen") + " tipo de bien y, por su clave CONAC, "
                        + "no son vehículo:\n\n" + areas
                        + "\n\nLlevan «MUEBLE», como los que ya lo tienen. Los vehículos no se tocan. ¿Ponerlo?", "Poner MUEBLE")) return;
            com.sibim.service.CalidadDatosService calidad = new com.sibim.service.CalidadDatosService();
            var dato = com.sibim.service.CalidadDatosService.Dato.TIPO;
            javafx.scene.Scene scene = table.getScene();
            DialogUtil.runAsyncWithProgress(scene, "Poniendo el tipo de bien…",
                () -> calidad.asignarTextoIds(dato, "MUEBLE", estos),
                ids -> {
                    alCorregirDatos();
                    NotificacionUtil.exitoConAccion(scene, "«MUEBLE» en " + FormatUtils.plural(ids.size(), "bien", "bienes"),
                        "Deshacer", () -> DialogUtil.runAsync(() -> calidad.quitarTexto(dato, "MUEBLE", ids),
                            m -> { alCorregirDatos(); NotificacionUtil.info(scene, FormatUtils.plural(m, "bien quedó", "bienes quedaron") + " sin tipo otra vez"); },
                            ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(ex))));
                },
                ex -> NotificacionUtil.error(scene, "No se puso el tipo de bien: " + com.sibim.util.MensajeError.de(ex)));
        });
    }

    /** Bienes › Más › «Leer las facturas de una carpeta…»: every PDF or XML of a folder, matched to
     *  its bienes by the folio fiscal, fills what they lack (proveedor, fecha, the whole folio);
     *  reviewed first, saved bien by bien and undone from the notice (19-nov-2026: the facturas are
     *  in PDF; 415 bienes with a UUID had no proveedor). */
    @FXML
    private void onFacturasCarpeta() {
        javafx.stage.DirectoryChooser dc = new javafx.stage.DirectoryChooser();
        dc.setTitle("Carpeta con las facturas (PDF o XML)");
        java.io.File carpetaFacturas = com.sibim.util.CarpetaRecordada.FACTURAS.ultima();
        if (carpetaFacturas != null) dc.setInitialDirectory(carpetaFacturas);
        java.io.File carpeta = dc.showDialog(table.getScene().getWindow());
        if (carpeta == null) return;
        com.sibim.util.CarpetaRecordada.FACTURAS.recordar(carpeta);
        javafx.scene.Scene scene = table.getScene();
        conInventario(bienes -> DialogUtil.runAsyncWithProgress(scene, "Leyendo las facturas de " + carpeta.getName() + "…",
            () -> {
                String[] receptor = com.sibim.service.FacturasDeCarpeta.receptor();
                var lectura = com.sibim.service.FacturasDeCarpeta.leer(carpeta.toPath(), receptor[0], receptor[1], x -> { });
                return java.util.Map.entry(lectura, com.sibim.service.FacturasDeCarpeta.proponer(lectura, bienes,
                    com.sibim.util.SupabaseStorage.isAvailable()));
            },
            leido -> {
                var lectura = leido.getKey();
                if (lectura.leidas().isEmpty()) {
                    NotificacionUtil.info(scene, "En " + carpeta.getName() + " no hay facturas que se puedan leer"
                        + (lectura.noLeidas().isEmpty() ? " (busca PDF y XML)" : ": " + FormatUtils.plural(lectura.noLeidas().size(),
                            "archivo es escaneado o no es factura", "archivos son escaneados o no son factura")));
                    return;
                }
                var eleccion = com.sibim.controller.dialogs.FacturasCarpetaDialog.show(carpeta.getName(), lectura, leido.getValue());
                if (eleccion.isEmpty()) return;
                var elegidas = eleccion.get().elegidas();
                DialogUtil.runAsyncWithProgress(scene, "Guardando las facturas…",
                    (DialogUtil.TareaConAvance<com.sibim.service.EditarVarios.Resultado>) avance -> {
                        // Each PDF once, for all the bienes of its factura; then the bienes one by one.
                        var subidas = !eleccion.get().guardarPdf() ? null : com.sibim.service.FacturasDeCarpeta.subir(elegidas,
                            (f, nombre) -> com.sibim.util.SupabaseStorage.subirNuevo(f, nombre, "application/pdf"), x -> avance.accept(0.6 * x));
                        double desde = subidas == null || subidas.archivos().isEmpty() ? 0 : 0.6;
                        var r = com.sibim.service.EditarVarios.aplicar(productoService, com.sibim.service.FacturasDeCarpeta.renglones(elegidas,
                            eleccion.get().proveedor(), subidas == null ? java.util.Map.of() : subidas.archivos()), x -> avance.accept(desde + (1 - desde) * x));
                        if (subidas != null) r.fallas().addAll(subidas.fallas());
                        return r;
                    },
                    r -> {
                        alCorregirDatos();
                        r.fallas().forEach(f -> log.warn("Facturas de carpeta: {}", f));
                        String fallas = r.fallas().isEmpty() ? "" : "; " + FormatUtils.plural(r.fallas().size(), "no se pudo", "no se pudieron")
                            + " (" + r.fallas().get(0) + (r.fallas().size() > 1 ? "…" : "") + ")";
                        if (r.guardados().isEmpty()) {
                            NotificacionUtil.error(scene, "No se llenó ningún bien" + fallas);
                            return;
                        }
                        NotificacionUtil.exitoConAccion(scene, "Datos de sus facturas en " + FormatUtils.plural(r.guardados().size(), "bien", "bienes") + fallas,
                            "Deshacer", () -> DialogUtil.runAsync(() -> com.sibim.service.EditarVarios.deshacer(productoService, r),
                                m -> { alCorregirDatos(); NotificacionUtil.info(scene, FormatUtils.plural(m, "bien quedó", "bienes quedaron") + " como estaba"); },
                                ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(ex))));
                    },
                    ex -> NotificacionUtil.error(scene, "No se llenaron: " + com.sibim.util.MensajeError.de(ex)));
            },
            ex -> NotificacionUtil.error(scene, "No se pudieron leer las facturas: " + com.sibim.util.MensajeError.de(ex))));
    }

    /** Bienes › Más and Inicio › Por hacer: bienes of one purchase with the same name and different
     *  costos, reviewed and equalled bien by bien (with their price history; a valor residual at the
     *  15 % follows); undone from the notice (19-nov-2026: 7 without the IVA their twins have). */
    @FXML
    private void onCostosDistintos() {
        conInventario(bienes -> {
            List<com.sibim.service.CostoDeSuCompra.Grupo> grupos = com.sibim.service.CostoDeSuCompra.grupos(bienes);
            if (grupos.isEmpty()) {
                NotificacionUtil.info(table.getScene(), "Los bienes iguales de cada compra tienen el mismo costo");
                return;
            }
            var elegidos = com.sibim.controller.dialogs.CostoDeSuCompraDialog.show(grupos);
            if (elegidos.isEmpty()) return;
            List<com.sibim.service.EditarVarios.Renglon> renglones = com.sibim.service.CostoDeSuCompra.renglones(elegidos.get());
            if (renglones.isEmpty()) return;
            javafx.scene.Scene scene = table.getScene();
            DialogUtil.runAsyncWithProgress(scene, "Igualando los costos…",
                () -> com.sibim.service.EditarVarios.aplicar(productoService, renglones),
                r -> {
                    alCorregirDatos();
                    r.fallas().forEach(f -> log.warn("Costo de su compra: {}", f));
                    String fallas = r.fallas().isEmpty() ? "" : "; " + FormatUtils.plural(r.fallas().size(), "no se pudo", "no se pudieron")
                        + " (" + r.fallas().get(0) + (r.fallas().size() > 1 ? "…" : "") + ")";
                    if (r.guardados().isEmpty()) {
                        NotificacionUtil.error(scene, "No se cambió ningún costo" + fallas);
                        return;
                    }
                    NotificacionUtil.exitoConAccion(scene, "El costo de su compra en " + FormatUtils.plural(r.guardados().size(), "bien", "bienes") + fallas,
                        "Deshacer", () -> DialogUtil.runAsync(() -> com.sibim.service.EditarVarios.deshacer(productoService, r),
                            m -> { alCorregirDatos(); NotificacionUtil.info(scene, FormatUtils.plural(m, "bien regresó", "bienes regresaron") + " a su costo de antes"); },
                            ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(ex))));
                },
                ex -> NotificacionUtil.error(scene, "No se igualaron los costos: " + com.sibim.util.MensajeError.de(ex)));
        });
    }

    /** 16-dic-2026: the claves of SIACOR's Excel that no bien has yet, put with one click each. */
    @FXML
    private void onSiacorExcel() {
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle("El inventario de SIACOR en Excel");
        fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Excel", "*.xlsx", "*.xls"));
        java.io.File antes = com.sibim.util.CarpetaRecordada.SIACOR.ultima();
        if (antes != null) fc.setInitialDirectory(antes);
        java.io.File excel = fc.showOpenDialog(table.getScene().getWindow());
        if (excel == null) return;
        com.sibim.util.CarpetaRecordada.SIACOR.recordar(excel);
        javafx.scene.Scene scene = table.getScene();
        conInventario(bienes -> DialogUtil.runAsyncWithProgress(scene, "Leyendo " + excel.getName() + "…",
            () -> {
                var lectura = com.sibim.service.SiacorExcel.leer(excel);
                return java.util.Map.entry(lectura, com.sibim.service.SiacorPorPoner.proponer(lectura, bienes));
            },
            leido -> {
                var propuesta = leido.getValue();
                if (propuesta.pendientes().isEmpty()) {
                    NotificacionUtil.info(scene, "Todas las claves de " + excel.getName() + " ya las tiene un bien ("
                        + propuesta.yaPuestas() + ")");
                    return;
                }
                List<String> puestas = com.sibim.controller.dialogs.ClavesSiacorExcelDialog.show(excel.getName(), leido.getKey(),
                    propuesta, productoService::cambiarClaveSiacor);
                if (puestas.isEmpty()) return;
                alCorregirDatos();
                NotificacionUtil.exitoConAccion(scene, "Clave SIACOR puesta en " + FormatUtils.plural(puestas.size(), "bien", "bienes"),
                    "Deshacer", () -> {
                        java.util.LinkedHashMap<String, String> sinClave = new java.util.LinkedHashMap<>();
                        for (int i = puestas.size() - 1; i >= 0; i--) sinClave.put(puestas.get(i), null);
                        DialogUtil.runAsync(() -> productoService.volverClavesSiacor(sinClave),
                            () -> {
                                alCorregirDatos();
                                NotificacionUtil.info(scene, "Se quitaron las " + FormatUtils.plural(puestas.size(), "clave puesta", "claves puestas"));
                            },
                            ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(ex)));
                    });
            },
            ex -> NotificacionUtil.error(scene, "No se pudo leer " + excel.getName() + ": " + com.sibim.util.MensajeError.de(ex))));
    }

    /** Bienes › Más and Inicio › Por hacer: bienes with the same name and different vida útil, equalled
     *  bien by bien or left as they are for good; undone from the notice (14-dic-2026: 27 names). */
    @FXML
    private void onVidaUtilDeIguales() {
        javafx.scene.Scene scene = table.getScene();
        conInventario(bienes -> DialogUtil.runAsync(
            () -> com.sibim.service.VidaUtilDeIguales.grupos(bienes, new com.sibim.repository.ConfiguracionRepository().findAll()),
            grupos -> {
                if (grupos.isEmpty()) {
                    NotificacionUtil.info(scene, "Los bienes que se llaman igual tienen la misma vida útil");
                    return;
                }
                var elegidos = com.sibim.controller.dialogs.VidaUtilDeIgualesDialog.show(grupos, g -> DialogUtil.runAsync(
                    () -> { new com.sibim.service.CalidadDatosService().dejarVidasUtiles(g); },
                    () -> NotificacionUtil.info(scene, "Se quedan así: " + (g.nombre().length() > 60 ? g.nombre().substring(0, 59).trim() + "…" : g.nombre())),
                    ex -> NotificacionUtil.error(scene, "No se pudo guardar: " + com.sibim.util.MensajeError.de(ex))));
                if (elegidos.isEmpty()) return;
                var renglones = com.sibim.service.VidaUtilDeIguales.renglones(elegidos.get());
                if (renglones.isEmpty()) return;
                DialogUtil.runAsyncWithProgress(scene, "Igualando la vida útil…",
                    () -> com.sibim.service.EditarVarios.aplicar(productoService, renglones),
                    r -> {
                        alCorregirDatos();
                        r.fallas().forEach(f -> log.warn("Vida útil de iguales: {}", f));
                        String fallas = r.fallas().isEmpty() ? "" : "; " + FormatUtils.plural(r.fallas().size(), "no se pudo", "no se pudieron")
                            + " (" + r.fallas().get(0) + (r.fallas().size() > 1 ? "…" : "") + ")";
                        if (r.guardados().isEmpty()) {
                            NotificacionUtil.error(scene, "No se cambió ninguna vida útil" + fallas);
                            return;
                        }
                        NotificacionUtil.exitoConAccion(scene, "Misma vida útil que sus iguales en " + FormatUtils.plural(r.guardados().size(), "bien", "bienes") + fallas,
                            "Deshacer", () -> DialogUtil.runAsync(() -> com.sibim.service.EditarVarios.deshacer(productoService, r),
                                m -> { alCorregirDatos(); NotificacionUtil.info(scene, FormatUtils.plural(m, "bien regresó", "bienes regresaron") + " a su vida útil de antes"); },
                                ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(ex))));
                    },
                    ex -> NotificacionUtil.error(scene, "No se igualó la vida útil: " + com.sibim.util.MensajeError.de(ex)));
            },
            ex -> NotificacionUtil.error(scene, "No se pudo revisar: " + com.sibim.util.MensajeError.de(ex))));
    }

    /** Bienes › Más and Inicio › Por hacer › «Poner el 15 %»: the valor residual of the bienes in
     *  force with a costo and $0, of the categorías ticked in {@link com.sibim.controller.dialogs.ValorResidualDialog};
     *  undone from the notice (19-nov-2026: 285 of 296 are the 15 %; 1,588 had $0). */
    @FXML
    private void onPonerResidual() {
        conInventario(bienes -> {
            if (com.sibim.service.CalidadDatosService.sinResidual(bienes).isEmpty()) {
                NotificacionUtil.info(table.getScene(), "Todos los bienes con costo ya tienen su valor residual");
                return;
            }
            var elegidos = com.sibim.controller.dialogs.ValorResidualDialog.show(bienes);
            if (elegidos.isEmpty()) return;
            List<Producto> estos = elegidos.get();
            com.sibim.service.CalidadDatosService calidad = new com.sibim.service.CalidadDatosService();
            javafx.scene.Scene scene = table.getScene();
            DialogUtil.runAsyncWithProgress(scene, "Poniendo el valor residual…",
                () -> calidad.ponerResidual(estos),
                ids -> {
                    alCorregirDatos();
                    NotificacionUtil.exitoConAccion(scene, "Valor residual en " + FormatUtils.plural(ids.size(), "bien", "bienes"),
                        "Deshacer", () -> DialogUtil.runAsync(() -> calidad.quitarResidual(ids),
                            m -> { alCorregirDatos(); NotificacionUtil.info(scene, FormatUtils.plural(m, "bien regresó", "bienes regresaron") + " a $0 de valor residual"); },
                            ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(ex))));
                },
                ex -> NotificacionUtil.error(scene, "No se puso el valor residual: " + com.sibim.util.MensajeError.de(ex)));
        });
    }

    /** The UUID typed in «Factura» goes to «Folio fiscal», after showing which bienes; undone
     *  from the notice. */
    @FXML
    private void onFolioFiscal() {
        conInventario(bienes -> {
            List<Producto> estos = com.sibim.service.CalidadDatosService.folioEnFactura(bienes);
            if (estos.isEmpty()) {
                NotificacionUtil.info(table.getScene(), "Ningún bien tiene el folio fiscal escrito en «Factura»");
                return;
            }
            java.util.Map<String, Long> porArea = estos.stream().collect(java.util.stream.Collectors.groupingBy(
                p -> java.util.Objects.requireNonNullElse(p.getArea(), "Sin área"), java.util.stream.Collectors.counting()));
            String areas = porArea.entrySet().stream().sorted(java.util.Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(6).map(e -> "• " + e.getKey() + ": " + e.getValue())
                .collect(java.util.stream.Collectors.joining("\n")) + (porArea.size() > 6 ? "\n…" : "");
            Producto ej = estos.get(0);
            if (!com.sibim.util.ConfirmacionUtil.confirmar("Folio fiscal a su lugar",
                    FormatUtils.plural(estos.size(), "bien tiene", "bienes tienen") + " el folio fiscal (UUID) escrito en «Factura» "
                        + "y «Folio fiscal» vacío:\n\n" + areas
                        + "\n\nPor ejemplo, " + ej.getCodigo() + ": «" + ej.getNumeroFactura().trim() + "».\n\n"
                        + "Pasa a «Folio fiscal» y «Factura» queda vacía para su número, si lo tienes. "
                        + "En los formatos se imprime igual. ¿Pasarlos?", "Pasarlos")) return;
            List<Producto> antes = estos.stream().map(Producto::copia).toList();
            com.sibim.service.CalidadDatosService calidad = new com.sibim.service.CalidadDatosService();
            javafx.scene.Scene scene = table.getScene();
            DialogUtil.runAsyncWithProgress(scene, "Pasando los folios fiscales…",
                () -> calidad.pasarFolioFiscal(estos),
                n -> {
                    alCorregirDatos();
                    NotificacionUtil.exitoConAccion(scene, FormatUtils.plural(n, "folio fiscal pasó", "folios fiscales pasaron") + " a su lugar",
                        "Deshacer", () -> DialogUtil.runAsync(() -> calidad.regresarFolioFiscal(antes),
                            m -> { alCorregirDatos(); NotificacionUtil.info(scene, FormatUtils.plural(m, "folio regresó", "folios regresaron") + " a «Factura»"); },
                            ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(ex))));
                },
                ex -> NotificacionUtil.error(scene, "No se pasaron: " + com.sibim.util.MensajeError.de(ex)));
        });
    }

    @FXML
    private void onMismaFactura() {
        conInventario(bienes -> com.sibim.controller.dialogs.MismaFacturaDialog.pendientes(table.getScene(), productoService,
            bienes, this::alCorregirDatos));
    }

    @FXML
    private void onEtiquetasArea() {
        conInventario(bienes -> com.sibim.controller.dialogs.EtiquetasAreaDialog.show(bienes, this::alCorregirDatos));
    }

    @FXML
    private void onConteoFisico() {
        // Scoped to whatever is currently filtered/visible in the table (búsqueda, categoría,
        // área, garantía, fechas, sin etiquetar and the tab); with one área it opens right on it.
        // Read filter values on the FX thread before spawning the background task
        ProductoFiltro filtro = snapshotFilters().toFiltro();

        Task<List<Producto>> task = new Task<>() {
            @Override protected List<Producto> call() throws Exception {
                return productoService.getAllFiltrado(filtro);
            }
            @Override protected void succeeded() {
                List<Producto> aContar = getValue();
                if (aContar.isEmpty()) {
                    NotificacionUtil.advertencia(table.getScene(),
                        "No hay bienes que coincidan con el filtro actual — ajusta la búsqueda/filtros antes de iniciar un conteo.");
                    return;
                }
                ConteoFisicoDialog.show(aContar, movimientoService, () -> { refreshing = true; loadData(); });
            }
            @Override protected void failed() {
                NotificacionUtil.error(table.getScene(), "No se pudo cargar los bienes para el conteo físico");
            }
        };
        AppExecutor.submit(task);
    }

    @FXML
    private void onResguardoArea() {
        String area = areaFilter.getValue();
        AreaResguardosDialog.show(area, table.getScene());
    }

    @FXML
    private void onVerBajas() {
        DialogUtil.runAsync(
            () -> productoService.getAllIncludingBaja().stream().filter(Producto::isDadoDeBaja).toList(),
            bajas -> ProductoBajasDialog.show(bajas, productoService, movimientoService, log, () -> { refreshing = true; loadData(); }),
            e -> NotificacionUtil.error(table.getScene(), "No se pudo cargar la lista de bienes dados de baja")
        );
    }

    @FXML
    private void onClearFilters() {
        searchField.clear();
        categoriaFilter.setValue(null);
        areaFilter.setValue(null);
        resguardanteFilter.setValue(null);
        if (desdeRegFilter != null) desdeRegFilter.setValue(null);
        if (hastaRegFilter != null) hastaRegFilter.setValue(null);
        if (estadoChipGroup != null)
            estadoChipGroup.getToggles().stream()
                .filter(t -> "Todos".equals(((ToggleButton) t).getText()))
                .findFirst().ifPresent(t -> t.setSelected(true));
        ponerSinEtiquetar(false);
        ponerSiacor(null);
        // Back to «Todos» without a load of its own: the one below brings it.
        pendiente = null;
        if (tabs != null) tabs.elegir(null);
        currentPage = 0;
        applyFilters();
    }

    @FXML
    private void onFiltroFechaReg() { currentPage = 0; loadPage(true); }

    @FXML
    private void onLimpiarFechaReg() {
        if (desdeRegFilter != null) desdeRegFilter.setValue(null);
        if (hastaRegFilter != null) hastaRegFilter.setValue(null);
        currentPage = 0; loadPage(true);
    }

    @FXML
    private void onNuevoBien() {
        if (!puedeDarDeAlta) return;
        // With the list filtered to one área, the new bien goes to that área.
        showProductDialog(null, areaFilter.getValue());
    }

    @FXML
    private void onImportarCsv() {
        if (!SessionManager.isAdmin()) {   // importing registers new bienes
            NotificacionUtil.advertencia(table.getScene(), "No tienes permiso para importar bienes");
            return;
        }
        javafx.scene.Scene scene = table.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Cargando categorías…",
            categoriaService::findAll,
            cats -> ImportacionBienesDialog.show(scene, cats, productoService, () -> { refreshing = true; loadData(); }),
            e -> NotificacionUtil.error(scene, "No se pudieron cargar las categorías"));
    }

    /** "Transferir arrastrando" with the selected bienes already chosen, so they
     *  don't have to be looked for again in their área's list. */
    @FXML
    private void onTransferir() {
        if (!canManage) return;   // movements are Patrimonio's alone
        List<String> ids = table.getSelectionModel().getSelectedItems().stream().map(Producto::getId).toList();
        if (ids.isEmpty()) {
            NotificacionUtil.advertencia(table.getScene(), "Selecciona los bienes que quieres transferir");
            return;
        }
        javafx.scene.Scene scene = table.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            productoService::getAll,
            productos -> com.sibim.controller.dialogs.TransferenciaArrastreDialog.show(productos, ids, this::loadData),
            e -> {
                log.error("Error al abrir la transferencia desde Bienes", e);
                NotificacionUtil.error(scene, "No se pudo cargar el inventario");
            });
    }

    @FXML
    private void onEdit() {
        Producto sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            NotificacionUtil.advertencia(table.getScene(), "Selecciona un bien para editar");
            return;
        }
        editar(sel);
    }

    private void editar(Producto sel) {
        // The áreas keep four things current: a short form instead of the full
        // one with everything else disabled.
        if (!com.sibim.session.Permisos.editaFichaCompleta()) {
            GuardarBien.actualizarDatos(table.getScene(), productoService, sel, log, saved -> {
                pendingHighlightId = saved.getId();
                loadData();
            }, this::revisarMisBienes);
            return;
        }
        showProductDialog(sel);
    }

    @FXML
    private void onDelete() {
        Producto seleccionado = table.getSelectionModel().getSelectedItem();
        if (seleccionado == null) {
            NotificacionUtil.advertencia(table.getScene(), "Selecciona un bien para dar de baja");
            return;
        }
        if (!SessionManager.isAdmin()) {
            // The request goes to Patrimonio's inbox and the formato to sign comes out with it.
            com.sibim.controller.dialogs.SolicitarBajaDialog.mostrar(table.getScene(), getSelectedProductos(), null);
            return;
        }
        // Baja patrimonial (soft-delete): record + audit trail stay in DB,
        // the bien just stops appearing in active inventory.
        ProductoBajasDialog.BajaResult resultado =
            ProductoBajasDialog.showBajaInputDialog(seleccionado, table.getScene()).orElse(null);
        if (resultado == null) return;

        String nombre = seleccionado.getNombre();
        String idBaja = seleccionado.getId();
        final ProductoBajasDialog.BajaResult r = resultado;
        final Producto sel = seleccionado;
        Runnable doDelete = () -> DialogUtil.runAsync(
            () -> {
                if (r.tipoDestino() != null)
                    productoService.darDeBaja(idBaja, r.motivo(), r.tipoDestino(), r.dictamen(), r.numeroActa(), r.fechaDictamen());
                else
                    productoService.darDeBaja(idBaja, r.motivo());
            },
            () -> {
                loadData();
                NotificacionUtil.exitoConAccionCountdown(table.getScene(),
                    "Bien \"" + nombre + "\" dado de baja", "Deshacer",
                    () -> undoBaja(idBaja, nombre));
                populateBajaFields(sel, r);
                exportActaBaja(sel);
            },
            e -> NotificacionUtil.error(table.getScene(),
                e instanceof ProductoService.ValidationException ? e.getMessage() : "No se pudo dar de baja el bien")
        );
        javafx.scene.Node rowNode = table.lookup(".table-row-cell:selected");
        if (rowNode != null) {
            AnimationUtils.flashClass(rowNode, "row-warning", 200);
            AnimationUtils.fadeOut(rowNode, 260, doDelete);
        } else {
            doDelete.run();
        }
    }

    private void undoBaja(String idBaja, String nombre) {
        DialogUtil.runAsync(
            () -> productoService.reactivar(idBaja),
            () -> { loadData(); NotificacionUtil.info(table.getScene(), "\"" + nombre + "\" reactivado al inventario"); },
            e  -> NotificacionUtil.error(table.getScene(), "No se pudo deshacer la baja")
        );
    }

    private void exportActaBaja(Producto sel) {
        DialogUtil.runAsync(
            () -> reporteService.exportActaBaja(sel),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            ex   -> log.warn("No se pudo generar el acta de baja", ex)
        );
    }

    private void populateBajaFields(Producto sel, ProductoBajasDialog.BajaResult r) {
        // Pre-fill baja fields from dialog result so the acta PDF is generated
        // immediately without a second DB round-trip.
        sel.setFechaBaja(LocalDate.now());
        sel.setMotivoBaja(r.motivo());
        sel.setTipoDestinoBaja(r.tipoDestino());
        sel.setDictamenBaja(r.dictamen());
        sel.setNumeroActaBaja(r.numeroActa());
        sel.setFechaDictamen(r.fechaDictamen());
    }


    @FXML
    private void onExportCsv() {
        ProductosExporter.exportCsv(table.getScene(), reporteService, this::onExportCsv);
    }

    @FXML
    private void onExportExcel() {
        ProductosExporter.exportExcel(table.getScene(), reporteService, this::onExportExcel);
    }

    @FXML
    private void onExportSeleccionCsv() {
        ProductosExporter.exportSeleccionCsv(table.getScene(),
            getSelectedProductos(), reporteService, this::onExportSeleccionCsv);
    }

    @FXML
    private void onExportSeleccionExcel() {
        ProductosExporter.exportSeleccionExcel(table.getScene(),
            getSelectedProductos(), reporteService, this::onExportSeleccionExcel);
    }

    /** One bien → its ficha técnica; several → all their fichas in one PDF. */
    @FXML
    private void onExportSeleccionFicha() {
        List<Producto> sel = getSelectedProductos();
        if (sel.isEmpty()) return;
        DialogUtil.runAsyncWithProgress(table.getScene(),
            sel.size() == 1 ? "Generando ficha técnica…" : "Generando " + sel.size() + " fichas técnicas…",
            () -> sel.size() == 1
                ? reporteService.exportFichaTecnica(sel.get(0), movimientoService.getByProducto(sel.get(0).getId()))
                : reporteService.exportFichasTecnicasMasivas(sel, movimientoService),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            ex -> { log.error("Error ficha técnica", ex); NotificacionUtil.error(table.getScene(), "No se pudo generar la ficha técnica"); });
    }

    /** Formato MLA: descripción, número de inventario y fotografía de los bienes seleccionados. */
    @FXML
    private void onExportInventarioFotografico() {
        int max = com.sibim.service.ReporteInventarioFotograficoService.maxBienesConFotos();
        conLosDelFiltro(getSelectedProductos(), "Inventario fotográfico", "mdi2i-image-multiple-outline",
            "en el inventario fotográfico", max, "Con fotos caben hasta " + max
                + " bienes por documento: filtra por área o categoría, o usa Reportes › Inventario por área",
            this::exportarInventarioFotografico);
    }

    /** The table shows one page: a whole page selected while the filter has more
     *  (an área of 120 at 25 per page) printed just those 25 without saying so.
     *  Then it asks whether it is all of the filter or just these and hands that
     *  to {@code accion}; any other selection goes as it is.
     *  @param max the most bienes "all of the filter" may be; {@code demasiados} says so */
    private void conLosDelFiltro(List<Producto> sel, String titulo, String icono, String enQue,
                                 int max, String demasiados, java.util.function.Consumer<List<Producto>> accion) {
        if (sel.isEmpty()) return;
        if (sel.size() == filteredData.size() && totalFiltered > sel.size()) {
            ButtonType todos = new ButtonType("Los " + totalFiltered + " del filtro", ButtonBar.ButtonData.OK_DONE);
            ButtonType pagina = new ButtonType("Solo estos " + sel.size(), ButtonBar.ButtonData.OTHER);
            Alert pregunta = new Alert(Alert.AlertType.NONE,
                "Seleccionaste los " + sel.size() + " bienes de esta página, pero el filtro tiene " + totalFiltered
                    + ". ¿Cuáles van " + enQue + "?", todos, pagina, ButtonType.CANCEL);
            pregunta.setTitle(titulo);
            DialogUtil.applyOwner(pregunta);
            DialogUtil.conEncabezado(pregunta, icono);
            Optional<ButtonType> r = pregunta.showAndWait();
            if (r.isEmpty() || r.get() == ButtonType.CANCEL) return;
            if (r.get() == todos) {
                if (totalFiltered > max) {
                    NotificacionUtil.advertencia(table.getScene(), demasiados);
                    return;
                }
                ProductosFilterState snap = snapshotFilters();
                if (dataLoader == null) dataLoader = new ProductosDataLoader(productoService);
                dataLoader.loadPage(snap.toFiltro(), totalFiltered, 0, false,
                    res -> accion.accept(res.page()),
                    ex -> NotificacionUtil.error(table.getScene(), "No se pudieron cargar los bienes del filtro"));
                return;
            }
        }
        accion.accept(sel);
    }

    private void exportarInventarioFotografico(List<Producto> sel) {
        DialogUtil.runAsyncWithProgress(table.getScene(),
            "Generando inventario fotográfico de " + sel.size() + (sel.size() == 1 ? " bien…" : " bienes…"),
            () -> reporteService.exportInventarioFotografico(sel),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            ex -> NotificacionUtil.error(table.getScene(), "No se pudo generar el inventario fotográfico"));
    }

    /** Formato con datos y foto de cada bien seleccionado para que el área pida su baja. */
    @FXML
    private void onExportSolicitudBaja() {
        List<Producto> sel = getSelectedProductos();
        if (sel.isEmpty()) return;
        DialogUtil.runAsyncWithProgress(table.getScene(),
            sel.size() == 1 ? "Generando solicitud de baja…" : "Generando " + sel.size() + " solicitudes de baja…",
            () -> reporteService.exportSolicitudBaja(sel),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            ex -> { log.error("Error solicitud de baja", ex); NotificacionUtil.error(table.getScene(), "No se pudo generar la solicitud de baja"); });
    }

    /** Dictamen técnico de baja de cada bien seleccionado, para que el área técnica lo llene y firme. */
    @FXML
    private void onExportDictamenBaja() {
        List<Producto> sel = getSelectedProductos();
        if (sel.isEmpty()) return;
        DialogUtil.runAsyncWithProgress(table.getScene(),
            sel.size() == 1 ? "Generando dictamen técnico de baja…" : "Generando " + sel.size() + " dictámenes de baja…",
            () -> reporteService.exportDictamenBaja(sel),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            ex -> { log.error("Error dictamen de baja", ex); NotificacionUtil.error(table.getScene(), "No se pudo generar el dictamen técnico de baja"); });
    }

    // ── Bulk actions ─────────────────────────────────────────────────────────

    private List<Producto> getSelectedProductos() {
        return List.copyOf(table.getSelectionModel().getSelectedItems());
    }

    private void runBulkIfValid(java.util.function.Consumer<List<Producto>> action) {
        List<Producto> sel = getSelectedProductos();
        if (sel.size() < 2 || !canEdit) return;
        action.accept(sel);
    }

    /** One bien or several to another person of their área, or exchanged with another one's. */
    @FXML
    private void onCambiarPersona() {
        if (!com.sibim.session.Permisos.gestionaDocumentos()) return;
        List<Producto> sel = getSelectedProductos();
        com.sibim.controller.dialogs.CambiarPersonaDialog.abrir(table.getScene(), sel, () -> {
            iluminar(sel);
            loadData();
        });
    }

    /** The rows of what was just done, lit for a moment after the list comes again. */
    private void iluminar(List<Producto> cuales) {
        iluminados.clear();
        cuales.forEach(p -> iluminados.add(p.getId()));
        javafx.animation.PauseTransition apagar = new javafx.animation.PauseTransition(javafx.util.Duration.seconds(2.6));
        apagar.setOnFinished(e -> { iluminados.clear(); table.refresh(); });
        apagar.play();
    }

    /** Right click with several selected: «Cambiar datos de los N seleccionados…», where it is
     *  looked for first (the bar with it shows at the bottom, under the table). */
    private void agregarCambiarDatosAlMenu() {
        javafx.scene.control.ContextMenu cm = table.getContextMenu();
        if (cm == null || !canEdit || !com.sibim.session.Permisos.editaFichaCompleta()) return;
        MenuItem mi = new MenuItem();
        mi.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2p-pencil-box-multiple-outline"));
        mi.setOnAction(e -> onBulkCambiarDatos());
        cm.getItems().add(0, mi);
        // After «Ver a su resguardante»: whose it is from now on.
        MenuItem persona = new MenuItem("Cambiar de persona…");
        persona.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2a-account-switch-outline"));
        persona.setOnAction(e -> onCambiarPersona());
        int despues = cm.getItems().stream().filter(i -> i.getText() != null && i.getText().startsWith("Ver a su resguardante"))
            .map(cm.getItems()::indexOf).findFirst().orElse(cm.getItems().size() - 1);
        cm.getItems().add(despues + 1, persona);
        // Lend them from here, already picked (2-dic-2026): before, only from Préstamos,
        // looking the bien up again in a list of 2,979 names.
        MenuItem prestar = new MenuItem("Prestar a otra área…");
        prestar.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2s-swap-horizontal"));
        prestar.setOnAction(e -> {
            javafx.scene.Scene scene = table.getScene();
            com.sibim.controller.dialogs.PrestarDialog.abrir(scene, new java.util.ArrayList<>(table.getSelectionModel().getSelectedItems()),
                hechos -> com.sibim.controller.dialogs.PrestarDialog.avisar(scene, hechos, null));
        });
        MenuItem comodato = new MenuItem("Dar en comodato…");
        comodato.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2c-clipboard-list-outline"));
        comodato.setOnAction(e -> {
            javafx.scene.Scene scene = table.getScene();
            com.sibim.controller.dialogs.ComodatoDialog.abrir(scene, new java.util.ArrayList<>(table.getSelectionModel().getSelectedItems()),
                hechos -> com.sibim.controller.dialogs.ComodatoDialog.avisar(scene, hechos, null));
        });
        cm.getItems().add(despues + 2, prestar);
        cm.getItems().add(despues + 3, comodato);
        // 10-dic-2026: «llenar los PDF desde el sistema» — a form of a trámite with these bienes.
        MenuItem formulario = new MenuItem("Llenar un formulario PDF…");
        formulario.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2f-form-select"));
        formulario.setOnAction(e -> com.sibim.controller.dialogs.FormulariosPdfDialog.abrir(table.getScene(),
            new java.util.ArrayList<>(table.getSelectionModel().getSelectedItems())));
        cm.getItems().add(despues + 4, formulario);
        // 12-dic-2026: «poder modificar el número de SIACOR», without opening the whole form.
        MenuItem siacor = new MenuItem("Clave SIACOR…");
        siacor.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2p-pound"));
        siacor.setOnAction(e -> {
            Producto p = table.getSelectionModel().getSelectedItem();
            if (p == null) return;
            com.sibim.controller.dialogs.ClaveSiacorDialog.abrir(table.getScene(), p, () -> {
                iluminar(List.of(p));
                refreshing = true;
                loadData();
            });
        });
        cm.getItems().add(despues + 5, siacor);
        // 2-dic-2026: «por si me equivoco, cómo quito un bien que agregué».
        MenuItem borrar = new MenuItem("Borrar (lo registré por error)…");
        borrar.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2d-delete-outline"));
        borrar.setOnAction(e -> onBorrarPorError());
        cm.getItems().add(borrar);
        cm.addEventHandler(javafx.stage.WindowEvent.WINDOW_SHOWING, e -> {
            int n = table.getSelectionModel().getSelectedItems().size();
            mi.setVisible(n >= 2);
            mi.setText("Cambiar datos de los " + n + " seleccionados…");
            persona.setVisible(n >= 1);
            persona.setText(n > 1 ? "Cambiar de persona los " + n + " seleccionados…" : "Cambiar de persona…");
            boolean enLinea = !com.sibim.db.DatabaseConfig.isDemoMode();
            prestar.setVisible(n >= 1 && enLinea && com.sibim.session.Permisos.prestaBienes());
            prestar.setText(n > 1 ? "Prestar los " + n + " a otra área…" : "Prestar a otra área…");
            comodato.setVisible(n >= 1 && enLinea && com.sibim.session.Permisos.gestionaDocumentos());
            comodato.setText(n > 1 ? "Dar los " + n + " en comodato…" : "Dar en comodato…");
            formulario.setVisible(n >= 1);
            formulario.setText(n > 1 ? "Llenar un formulario PDF con los " + n + "…" : "Llenar un formulario PDF…");
            Producto uno = n == 1 ? table.getSelectionModel().getSelectedItem() : null;
            siacor.setVisible(uno != null);
            siacor.setText(uno != null && uno.getClaveSiacor() != null && !uno.getClaveSiacor().isBlank()
                ? "Cambiar la clave SIACOR…" : "Poner la clave SIACOR…");
            borrar.setVisible(n == 1 && enLinea && com.sibim.session.SessionManager.isAdmin());
        });
    }

    /** A bien registered by mistake, gone — whenever it was registered (10-dic-2026), only by
     *  Recursos Materiales y Patrimonio, with a clear warning first. */
    private void onBorrarPorError() {
        Producto p = table.getSelectionModel().getSelectedItem();
        if (p == null || !com.sibim.session.SessionManager.isAdmin()) return;
        javafx.scene.Scene scene = table.getScene();
        String no = ProductoService.porQueNoSeBorra(p);
        if (no != null) {
            NotificacionUtil.advertencia(scene, p.getCodigo() + " no se puede borrar: " + no);
            return;
        }
        // 10-dic-2026: it can be a bien of years ago, so first what goes with it.
        DialogUtil.runAsync(() -> productoService.historialDe(p),
            historial -> confirmarYBorrar(p, historial),
            ex -> NotificacionUtil.error(scene, "No se pudo revisar su historial: " + com.sibim.util.MensajeError.de(ex)));
    }

    private void confirmarYBorrar(Producto p, com.sibim.repository.ProductoRepository.HistorialBorrado historial) {
        javafx.scene.Scene scene = table.getScene();
        String mensaje = ProductoService.avisoDeBorrar(p, historial);
        boolean si = historial.total() > 0
            ? com.sibim.util.ConfirmacionUtil.confirmarEscribiendo("Borrar " + p.getCodigo(), mensaje, "Borrar", p.getCodigo())
            : com.sibim.util.ConfirmacionUtil.confirmarPeligro("Borrar " + p.getCodigo(), mensaje, "Borrar");
        if (!si) return;
        DialogUtil.runAsync(() -> productoService.borrarPorError(p),
            fue -> {
                NotificacionUtil.exito(scene, p.getCodigo() + " se borró del inventario"
                    + ProductoService.historialBorrado(fue).replace(" · con su historial: ", ", con su historial: ")
                    + (fue.libres().isEmpty() ? "" : ". " + ProductoService.numerosLibres(fue)));
                refreshing = true;
                loadData();
            },
            ex -> NotificacionUtil.error(scene, "No se borró: " + com.sibim.util.MensajeError.de(ex)));
    }

    @FXML
    private void onBulkCambiarDatos() {
        if (!com.sibim.session.Permisos.editaFichaCompleta()) return;
        // Ctrl+A marks the page: with the filter longer than it, ask (as Etiquetas QR does).
        runBulkIfValid(sel -> conLosDelFiltro(sel, "Cambiar datos", "mdi2p-pencil-box-multiple-outline", "a cambiar",
            1000, "Son más de 1,000 bienes para cambiar de una vez: filtra un poco más (por área, por factura…)",
            cuales -> conInventario(todos -> com.sibim.controller.dialogs.EditarVariosDialog.show(
                table.getScene(), productoService, cuales, todos, this::alCorregirDatos))));
    }

    @FXML
    private void onBulkMarcarEtiquetado() {
        runBulkIfValid(sel -> ProductosBulkDialog.showMarcarEtiquetado(
            sel, table.getScene(), productoService, table,
            () -> { refreshing = true; loadData(); }, this::onBulkMarcarEtiquetado));
    }

    /** From a filtro guardado, the card or its box in «Más filtros»: the card and the box marked
     *  as it is, without filtering yet. */
    private void ponerSinEtiquetar(boolean si) {
        filterSinEtiquetar = si;
        if (cardSinEtiquetar != null) {
            cardSinEtiquetar.getStyleClass().remove("rich-stat-card-alert-active");
            if (si) cardSinEtiquetar.getStyleClass().add("rich-stat-card-alert-active");
        }
        if (chkSinEtiquetar != null && chkSinEtiquetar.isSelected() != si) {
            poniendoSinEtiquetar = true;
            try { chkSinEtiquetar.setSelected(si); }
            finally { poniendoSinEtiquetar = false; }
        }
    }

    private void onCardSinEtiquetar() {
        ponerSinEtiquetar(!filterSinEtiquetar);
        currentPage = 0;
        applyFilters();
    }

    @FXML
    private void onComparar() {
        List<Producto> sel = getSelectedProductos();
        if (sel.size() != 2) {
            NotificacionUtil.advertencia(table.getScene(), "Selecciona exactamente 2 bienes para comparar");
            return;
        }
        ComparacionBienesDialog.show(sel.get(0), sel.get(1), table.getScene());
    }

    @FXML
    private void onBulkResguardoPdf() {
        conLosDelFiltro(new java.util.ArrayList<>(table.getSelectionModel().getSelectedItems()),
            "Resguardo PDF", "mdi2f-file-pdf-box", "en el resguardo", Integer.MAX_VALUE, null,
            bienes -> ProductosExporter.exportResguardoPdf(table.getScene(), bienes, reporteService));
    }

    @FXML
    private void onImprimirQr() {
        if (table.getSelectionModel().getSelectedItems().size() != 1) {
            NotificacionUtil.info(table.getScene(), "Selecciona un solo bien para ver su código QR");
            return;
        }
        Producto sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) return;
        ProductosExporter.showQrDialog(table.getScene(), sel, log);
    }

    @FXML
    private void onDeseleccionar() {
        table.getSelectionModel().clearSelection();
    }

    @FXML
    private void onBulkEtiquetasQr() {
        conLosDelFiltro(getSelectedProductos(), "Etiquetas QR", "mdi2q-qrcode", "en las etiquetas",
            Integer.MAX_VALUE, null, this::exportarEtiquetasQr);
    }

    private void exportarEtiquetasQr(List<Producto> productos) {
        ProductosExporter.exportEtiquetasQr(table.getScene(), productos, reporteService,
            () -> ofrecerMarcarEtiquetados(productos));
    }

    @FXML
    private void onBulkEtiquetaFisica() {
        List<Producto> sel = getSelectedProductos();
        // Nothing selected = the page on screen, which is a whole page too.
        if (sel.isEmpty()) sel = List.copyOf(table.getItems());
        conLosDelFiltro(sel, "Etiquetas", "mdi2t-tag-outline", "en las etiquetas",
            Integer.MAX_VALUE, null, this::exportarEtiquetaFisica);
    }

    /** Etiqueta button in the bottom bar: labels for what is selected (or all of the filter). */
    @FXML
    private void onEtiquetaFisicaSeleccion() {
        conLosDelFiltro(getSelectedProductos(), "Etiquetas", "mdi2t-tag-outline", "en las etiquetas",
            Integer.MAX_VALUE, null, this::exportarEtiquetaFisica);
    }

    @FXML
    private void onEtiquetaQrSeleccion() {
        conLosDelFiltro(getSelectedProductos(), "Etiquetas QR", "mdi2q-qrcode", "en las etiquetas",
            Integer.MAX_VALUE, null, this::exportarEtiquetasQr);
    }

    private void exportarEtiquetaFisica(List<Producto> productos) {
        ProductosExporter.exportEtiquetaFisica(table.getScene(), productos, reporteService,
            () -> ofrecerMarcarEtiquetados(productos));
    }

    private void ofrecerMarcarEtiquetados(List<Producto> impresos) {
        ProductosBulkDialog.ofrecerMarcarEtiquetados(impresos, table.getScene(), productoService,
            () -> { refreshing = true; loadData(); });
    }

    // ── Filter presets ───────────────────────────────────────────────────────

    @FXML
    private void onGuardarPreset() {
        Dialog<ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.setTitle("Guardar filtro");
        ButtonType okType = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dlg.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);

        HBox header = DialogUtil.gradientHeader("mdi2b-bookmark-plus-outline",
            "Guardar filtro", "Acceso rápido a los filtros activos",
            AppColors.INDIGO, AppColors.PRIMARY);

        TextField tf = new TextField();
        tf.setPromptText("Nombre del acceso rápido…");
        Label lbl = new Label("Nombre");
        lbl.getStyleClass().add("dialog-field-label");
        tf.getStyleClass().add("form-input");
        VBox form = new VBox(6, lbl, tf);
        form.setPadding(new Insets(14, 22, 16, 22));

        dlg.getDialogPane().setContent(new VBox(0, header, form));
        dlg.getDialogPane().setPrefWidth(400);
        DialogUtil.applyStylesheet(dlg.getDialogPane());

        Button btnOk = (Button) dlg.getDialogPane().lookupButton(okType);
        btnOk.getStyleClass().add("btn-primary");
        btnOk.setDisable(true);
        tf.textProperty().addListener((obs, o, n) -> btnOk.setDisable(n.isBlank()));
        Platform.runLater(tf::requestFocus);

        dlg.showAndWait()
           .filter(bt -> bt == okType)
           .map(bt -> tf.getText().trim())
           .filter(n -> !n.isBlank())
           .ifPresent(name -> presetPanel.saveCurrentAs(name, table.getScene()));
    }

    // ── Internal helpers ─────────────────────────────────────────────────────

    private void showProductDetail(Producto p) {
        ProductoDetailDialog.show(p, table.getScene(), movimientoService, log, !canEdit ? null : () -> editar(p),
            () -> { refreshing = true; loadData(); });
    }

    private void showMovimientoTimeline(Producto p) {
        MovimientoTimelineDialog.show(p, table.getScene(), movimientoService);
    }

    private record DatosFormulario(List<Categoria> cats, List<String> fotos, ProductoDialogFactory.Extras extras) {}

    private void showProductDialog(Producto existing) {
        showProductDialog(existing, null);
    }

    private void showProductDialog(Producto existing, String areaInicial) {
        javafx.scene.Scene scene = table.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Abriendo el formulario…",
            () -> {
                List<Categoria> cats = categoriaService.findAll();
                List<String> existingFotos;
                if (existing != null) {
                    // Tried twice, and never opened empty: saving the form replaces the whole gallery
                    // with what it held, so a hiccup here used to erase the bien's photos (11-dic-2026).
                    existingFotos = com.sibim.db.LecturaConCopia.leer("las fotos del bien",
                        () -> productoService.getFotosByProductoId(existing.getId()), null);
                } else {
                    existingFotos = new java.util.ArrayList<>();
                }
                return new DatosFormulario(cats, existingFotos,
                    ProductoDialogFactory.cargarExtras(productoService, existing, log));
            },
            r -> openProductDialog(existing, r.cats(), r.fotos(), r.extras(), areaInicial),
            e -> {
                boolean red = com.sibim.db.DatabaseConfig.esFallaDeRed(e);
                if (red) log.warn("No se pudo abrir el formulario de bien: la base no contesta", e);
                else log.error("Error al abrir el formulario de bien", e);
                NotificacionUtil.error(scene, red
                    ? "No se pudo abrir el bien: la base no contesta (falla de internet). Inténtalo en un momento."
                    : "Error al abrir el formulario. Verifica la conexión a la base de datos.");
            });
    }

    private void openProductDialog(Producto existing, List<Categoria> cats, List<String> existingFotos,
                                   ProductoDialogFactory.Extras extras, String areaInicial) {
        try {
            boolean isNew = existing == null || existing.getId() == null;
            Producto siguiente = isNew ? null : siguienteDeLaLista(existing);
            boolean hayOtraPagina = !isNew && siguiente == null && esUltimoDeLaPagina(existing)
                && (currentPage + 1) * pageSize < totalFiltered;
            ProductoDialogFactory.Seguir seguir = isNew
                ? new ProductoDialogFactory.Seguir("Guardar y registrar otro",
                    "Guarda este bien y abre otro en la misma área, con la misma categoría, ubicación y resguardante", 0)
                : siguiente != null
                ? new ProductoDialogFactory.Seguir("Guardar y abrir " + siguiente.getCodigo(),
                    "Guarda y abre el siguiente de la lista, en esta misma sección: " + siguiente.getNombre(), seccionDeLaSerie)
                : hayOtraPagina
                ? new ProductoDialogFactory.Seguir("Guardar y abrir el siguiente",
                    "Guarda y sigue con el primero de la página siguiente, en esta misma sección", seccionDeLaSerie)
                : null;
            Optional<Producto> result = ProductoDialogFactory.show(existing, cats, THUMBNAIL_CACHE, log, existingFotos,
                extras, areaInicial, seguir);
            String facturaAnterior = existing != null ? existing.getFacturaUrl() : null;
            result.ifPresent(p -> revisarRepetido(isNew ? null : existing, p,
                () -> openProductDialog(p, cats, existingFotos, extras, null), () -> DialogUtil.runAsync(
                () -> GuardarBien.enFondo(productoService, p, facturaAnterior, log),
                saved -> {
                    if (isNew) {
                        // The número is picked when saving: it is what goes on the label.
                        NotificacionUtil.exito(table.getScene(), saved.getCodigo() != null && !saved.getCodigo().isBlank()
                            ? "Bien registrado con el número " + saved.getCodigo() : "Bien registrado exitosamente");
                    } else {
                        NotificacionUtil.exito(table.getScene(), "Bien actualizado correctamente");
                    }
                    GuardarBien.avisarSiFotoQuedoLocal(table.getScene(), p);
                    // The next form offers to copy its purchase data («Copiar de …», Ctrl+D).
                    com.sibim.controller.dialogs.BienAnterior.recordar(saved);
                    pendingHighlightId = saved.getId();
                    boolean aLaOtraPagina = hayOtraPagina && seguir != null && seguir.pedido();
                    if (aLaOtraPagina) {
                        currentPage++;
                        abrirPrimeroDeLaPagina = true;
                    }
                    loadData();
                    Platform.runLater(() -> {
                        table.getSelectionModel().select(saved);
                        int idx = table.getSelectionModel().getSelectedIndex();
                        if (idx >= 0) table.scrollTo(idx);
                        table.requestFocus();
                    });
                    seccionDeLaSerie = seguir != null && seguir.pedido() && !isNew ? seguir.pestana() : 0;
                    // Once this window is really gone: opening another while its event
                    // loop unwinds freezes the app.
                    Runnable seguirConOtro = () -> {
                        if (seguir != null && seguir.pedido() && !aLaOtraPagina) Platform.runLater(() -> {
                            if (isNew) {
                                showProductDialog(plantillaDe(saved));
                            } else {
                                table.getSelectionModel().clearSelection();
                                table.getSelectionModel().select(siguiente);
                                showProductDialog(siguiente);
                            }
                        });
                    };
                    // Its new name, to the bienes that had its old one (17-nov-2026: 8 of 8, 2 of
                    // 2, 2 of 2 renamed one by one); then what it got, to the other bienes of its
                    // factura (11-nov-2026: half of Patrimonio's edits repeated a sibling's
                    // proveedor, folio, cost…), with the names already changed; then into the resguardo
                    // its person already has there.
                    if (com.sibim.session.Permisos.editaFichaCompleta()) {
                        Producto antesDelForm = isNew ? null : existing;
                        com.sibim.controller.dialogs.NombreNuevoDialog.ofrecer(table.getScene(), productoService,
                            antesDelForm, saved, this::loadData,
                            () -> com.sibim.controller.dialogs.MismaFacturaDialog.ofrecer(table.getScene(), productoService,
                                antesDelForm, saved, this::loadData,
                                () -> com.sibim.controller.dialogs.ASuResguardo.ofrecer(table.getScene(),
                                    antesDelForm, saved, this::loadData, seguirConOtro)));
                    } else {
                        seguirConOtro.run();
                    }
                    new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                        javafx.util.Duration.seconds(1.8), e2 -> {
                            pendingHighlightId = null;
                            table.refresh();
                        })).play();
                },
                e -> {
                    if (e instanceof ProductoService.ModificadoPorOtroException) {
                        // Reopening with the same object would fail the same way.
                        NotificacionUtil.advertencia(table.getScene(), com.sibim.util.MensajeError.de(e));
                        loadData();
                        return;
                    }
                    // Reopen pre-filled with what the user typed — same cats already
                    // loaded, no extra DB round-trip on a failed save. «Revisa los datos» only
                    // when the data is what's wrong: 13-dic-2026, at a PC with the áreas'
                    // connection it sent the person to look for a mistake that wasn't there.
                    if (com.sibim.util.MensajeError.esPorLaConexionDeAreas(e))
                        NotificacionUtil.importanteYEspera("No se guardó: es la conexión de esta PC",
                            com.sibim.util.MensajeError.de(e));
                    else
                        NotificacionUtil.error(table.getScene(), e instanceof ProductoService.ValidationException
                            ? e.getMessage() + " — revisa los datos e inténtalo de nuevo"
                            : "No se pudo guardar el bien. " + com.sibim.util.MensajeError.de(e));
                    Platform.runLater(() -> openProductDialog(p, cats, existingFotos, extras, null));
                }
            )));

        } catch (Exception e) {
            log.error("Error al abrir el formulario de bien", e);
            NotificacionUtil.error(table.getScene(), "Error al abrir el formulario. Verifica la conexión a la base de datos.");
        }
    }

    /** Before saving: a serie another bien already has, or the same bien registered a moment
     *  ago (PosibleRepetido), and a costo that is not that of its factura (CostoDeSuCompra) are
     *  asked about; the person decides. Saves straight away when there is nothing to ask or the
     *  check can't be made. */
    private void revisarRepetido(Producto antes, Producto p, Runnable volver, Runnable guardar) {
        DialogUtil.runAsync(
            () -> {
                List<Producto> todos = productoService.getAll();
                // The costo of its compra: Patrimonio, and a secretaría giving de alta a bien (9-dic-2026).
                boolean preguntaCosto = com.sibim.session.Permisos.editaFichaCompleta()
                    || (antes == null && com.sibim.session.Permisos.daDeAltaBienes());
                return new AntesDeGuardar(com.sibim.service.PosibleRepetido.avisos(p, antes, todos, java.time.LocalDateTime.now()),
                    preguntaCosto ? com.sibim.service.CostoDeSuCompra.alGuardar(p, antes, todos) : Optional.empty());
            },
            r -> {
                if (!r.repetido().isEmpty() && !com.sibim.util.ConfirmacionUtil.confirmar("¿Ya está registrado?",
                        String.join("\n", r.repetido()) + "\n\nSi es otro bien, guárdalo; si es el mismo, regresa y revísalo.",
                        "Es otro: guardar")) {
                    Platform.runLater(volver);
                    return;
                }
                r.costo().ifPresent(a -> preguntarElCosto(p, a));
                guardar.run();
            },
            e -> {
                log.warn("No se pudo revisar si {} ya está registrado: {}", p.getCodigo(), e.getMessage());
                guardar.run();
            });
    }

    /** What is asked about before saving, each when there is something to ask. */
    private record AntesDeGuardar(List<String> repetido, Optional<com.sibim.service.CostoDeSuCompra.Aviso> costo) {}

    /** 30-nov-2026: 2 of 4 costos typed that night were without the IVA the others of their
     *  factura had. It only asks: closing the window leaves the costo as typed. */
    private static void preguntarElCosto(Producto p, com.sibim.service.CostoDeSuCompra.Aviso a) {
        String suyo = com.sibim.util.FormatUtils.formatCurrency(a.costo()), este = com.sibim.util.FormatUtils.formatCurrency(p.getPrecioCompra());
        String factura = com.sibim.service.MismaFactura.etiqueta(p);
        String compra = factura.startsWith("con folio") ? "compra " + factura : "factura " + factura;
        String otros = a.otros().size() == 1 ? a.otros().get(0).getCodigo() + ", de su misma " + compra + ", cuesta "
            : "Los otros " + a.otros().size() + " de su " + compra + " cuestan ";
        if (com.sibim.util.ConfirmacionUtil.elegir(a.faltaIva() ? "¿Le falta el IVA?" : "¿Es ese su costo?",
                otros + suyo + " y este " + este + (a.faltaIva() ? ": es lo mismo sin el IVA (16 %)." : ". Revísalo con la factura."),
                "Poner " + suyo, "Dejar " + este))
            com.sibim.service.CostoDeSuCompra.poner(p, a.costo());
    }

    /** The bien under this one on the page, to go on with after saving; null at the end. */
    private Producto siguienteDeLaLista(Producto p) {
        List<Producto> filas = table.getItems();
        for (int i = 0; i < filas.size() - 1; i++)
            if (java.util.Objects.equals(filas.get(i).getId(), p.getId())) return filas.get(i + 1);
        return null;
    }

    private boolean esUltimoDeLaPagina(Producto p) {
        List<Producto> filas = table.getItems();
        return !filas.isEmpty() && java.util.Objects.equals(filas.get(filas.size() - 1).getId(), p.getId());
    }

    /** What the next bien of a series usually shares with this one. Nothing that
     *  identifies the bien itself: no name, número, serie, factura or price. */
    private static Producto plantillaDe(Producto p) {
        Producto otro = new Producto();
        otro.setNombre("");
        otro.setCodigo("");
        otro.setArea(p.getArea());
        otro.setCategoriaId(p.getCategoriaId());
        otro.setCategoriaNombre(p.getCategoriaNombre());
        otro.setCategoriaColor(p.getCategoriaColor());
        otro.setClaveArmonizada(p.getClaveArmonizada());
        otro.setVidaUtilAnios(p.getVidaUtilAnios());
        otro.setUbicacion(p.getUbicacion());
        otro.setResguardante(p.getResguardante());
        otro.setUnidad(p.getUnidad());
        otro.setStockActual(1);
        otro.setStockMinimo(0);
        otro.setStockMaximo(1);
        return otro;
    }

    /**
     * Sets the search field to {@code codigo} and triggers a search.
     * Called by {@link MainController#handleBarcodeScan(String)} after the
     * barcode scanner fires and the Productos screen is already visible.
     */
    public void buscarPorCodigo(String codigo) {
        if (searchField == null || codigo == null) return;
        searchField.setText(codigo);
        currentPage = 0;
        applyFilters();
    }

}
