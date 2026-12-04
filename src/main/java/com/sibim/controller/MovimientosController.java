package com.sibim.controller;

import com.sibim.controller.dialogs.MovimientoDetailDialog;
import com.sibim.controller.dialogs.MovimientoDialogFactory;
import org.kordamp.ikonli.javafx.FontIcon;
import com.sibim.model.Movimiento;
import com.sibim.model.enums.TipoMovimiento;
import com.sibim.repository.MovimientoRepository;
import com.sibim.service.MovimientoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.PaginationUtils;
import com.sibim.util.FormatUtils;
import com.sibim.util.SearchUtils;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.util.Duration;
import javafx.geometry.Insets;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.prefs.Preferences;
import javafx.collections.ListChangeListener;

public class MovimientosController {

    private static final Logger log = LoggerFactory.getLogger(MovimientosController.class);
    private static final Preferences STICKY =
        Preferences.userRoot().node("sibim/filters/movimientos");
    /** The table's widths, sort and reset: by column position, and the columns moved on 19-nov-2026
     *  (the old widths would land on other columns). -3 since 27-nov-2026: «Bien» got 40 px from
     *  «Quién», and the widths every PC had saved by just using the screen would have kept it at 179.
     *  -4 since 3-dic-2026: «Quién» went under the hour, so every column after it moved one place. */
    private static final Preferences STICKY_TABLA =
        Preferences.userRoot().node("sibim/filters/movimientos-tabla-4");

    @FXML private VBox rootPane;
    @FXML private HBox filterBar;
    @FXML private VBox resumenBox;
    @FXML private Button btnToggleResumen;
    @FXML private TextField searchField;
    @FXML private ComboBox<String> tipoFilter;
    @FXML private ComboBox<String> periodoFilter;
    @FXML private HBox fechasBox;
    @FXML private Button btnClearFilters;
    @FXML private DatePicker desdeFilter;
    @FXML private DatePicker hastaFilter;
    @FXML private TableView<Movimiento> table;
    @FXML private TableColumn<Movimiento, String>  colProducto;
    @FXML private TableColumn<Movimiento, String>  colTipo;
    @FXML private TableColumn<Movimiento, Integer> colCantidad;
    @FXML private TableColumn<Movimiento, String>  colStock;
    @FXML private TableColumn<Movimiento, String>  colMotivo;
    @FXML private TableColumn<Movimiento, java.time.LocalDateTime> colFecha;
    @FXML private TableColumn<Movimiento, String>  colEstado;
    @FXML private Label lblTotal;
    @FXML private ProgressIndicator spinner;
    @FXML private ComboBox<Integer> pageSizeBox;
    @FXML private Label lblPage;
    @FXML private Button btnPrev;
    @FXML private Button btnNext;
    @FXML private Label lblStatTotalMov;
    @FXML private Label lblStatEntradas;
    @FXML private Label lblStatSalidas;
    @FXML private Label lblStatAjustes;
    @FXML private VBox  statCardTotal;
    @FXML private VBox  statCardEntrada;
    @FXML private VBox  statCardSalida;
    @FXML private VBox  statCardAjuste;
    @FXML private Button btnDelete;
    /** "Solo los seleccionados" submenu of the Exportar menu. */
    @FXML private MenuItem btnExportarSeleccion;
    @FXML private Label  lblSeleccionados;
    @FXML private Button btnClearSearch;
    @FXML private Button btnPendientes;
    @FXML private Button btnPorRecibir;
    private Label pendientesBadge;
    @FXML private Label helpAjustes;
    @FXML private Label helpTotalMov;
    @FXML private Label helpEntradas;
    @FXML private Label helpSalidas;
    @FXML private ComboBox<String> categoriaFilter;
    @FXML private ComboBox<String> areaFilter;
    /** Todos · Por recibir · Recibidos, with how many each has (4-dic-2026). */
    @FXML private HBox pestanas;
    private com.sibim.util.Pestanas<MovimientoRepository.Recepcion> tabs;
    private MovimientoRepository.Recepcion recepcion;
    private static final String TODAS_LAS_AREAS = "Todas las áreas";
    /** The tipo filter keeps the stored label («Entrada»…) and shows it in plural. */
    private static final String TODOS = "Todos";
    private static final java.util.Map<String, String> TIPOS = new java.util.LinkedHashMap<>();
    static {
        TIPOS.put(TODOS, "Todos los tipos");
        TIPOS.put("Entrada", "Entradas");
        TIPOS.put("Salida", "Salidas");
        TIPOS.put("Ajuste", "Ajustes");
        TIPOS.put("Transferencia", "Transferencias");
    }
    static final String TODO_EL_HISTORIAL = "Todo el historial";
    static final String HOY = "Hoy";
    static final String SIETE_DIAS = "Últimos 7 días";
    static final String ESTE_MES = "Este mes";
    static final String ENTRE_FECHAS = "Entre fechas…";
    /** While the periodo list sets both dates (each one reloads by itself otherwise). */
    private boolean poniendoFechas = false;
    /** While the saved filters are put back: initialize() loads once afterwards. */
    private boolean restaurando = false;

    private final MovimientoService movimientoService = new MovimientoService();
    private final ProductoService   productoService   = new ProductoService();
    private final ReporteService    reporteService    = new ReporteService();
    private final PendientesDialog  pendientesDialog  =
        new PendientesDialog(movimientoService, () -> { loadData(); loadPendientesCount(); });

    private MovimientosDataLoader dataLoader;

    private ObservableList<Movimiento> filteredData = FXCollections.observableArrayList();
    private int currentPage = 0;
    private int pageSize    = 25;
    private int totalFiltered = 0;
    private String  pendingHighlightId;
    private Label   emptyStateMsg;
    private Label   emptyStateHint;
    private Button  btnEmptyLimpiar;
    private boolean refreshing = false;
    private final AtomicBoolean loading = new AtomicBoolean(false);
    private VBox     emptyStatePlaceholder;
    private Timeline skeletonPulse;

    @FXML
    public void initialize() {
        dataLoader = new MovimientosDataLoader(movimientoService);

        if (btnToggleResumen != null && resumenBox != null)
            DialogUtil.makeCollapsible("movimientos.resumen.colapsado", btnToggleResumen, resumenBox,
                "Mostrar resumen", "Ocultar resumen");

        setupTable();
        setupTipoYPeriodo();
        setupFilters();
        setupIconos();
        setupPestanas();
        setupPagination();
        setupHelpBadges();
        setupPermissions();
        setupKeyboardShortcuts();
        setupSelectionListener();
        restoreStickyFilters();

        switch (NavigationContext.consumePendingAccionMovimientos()) {
            case "por-recibir" -> Platform.runLater(this::onVerPorRecibir);
            case "pendientes"  -> Platform.runLater(this::onVerPendientes);
            default -> { }
        }
        if (NavigationContext.consumePendingTransferir())
            Platform.runLater(this::onTransferirArrastrando);

        loadData();
        AnimationUtils.staggeredFadeInUp(
            List.of(statCardTotal, statCardEntrada, statCardSalida, statCardAjuste), 300, 55);
        if (lblPage != null) {
            lblPage.getStyleClass().add("page-label-jump");
            lblPage.setOnMouseClicked(e -> { if (e.getClickCount() == 2) promptJumpToPage(); });
        }
        Platform.runLater(() -> { if (searchField != null) searchField.requestFocus(); });
    }

    // ── Setup helpers ──────────────────────────────────────────────────────────

    /** A drawing in each filter and before each title, as in Bienes (4-dic-2026). */
    private void setupIconos() {
        com.sibim.util.ConIconos.campo(searchField, "mdi2m-magnify");
        com.sibim.util.ConIconos.campo(tipoFilter, "mdi2s-swap-horizontal");
        com.sibim.util.ConIconos.campo(areaFilter, "mdi2o-office-building-outline");
        com.sibim.util.ConIconos.campo(categoriaFilter, "mdi2s-shape-outline");
        com.sibim.util.ConIconos.campo(periodoFilter, "mdi2c-calendar-range");
        com.sibim.util.ConIconos.titulo(colProducto, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colTipo, "mdi2s-swap-horizontal");
        com.sibim.util.ConIconos.titulo(colCantidad, "mdi2p-pound");
        com.sibim.util.ConIconos.titulo(colStock, "mdi2s-swap-vertical");
        com.sibim.util.ConIconos.titulo(colFecha, "mdi2c-calendar-outline");
        com.sibim.util.ConIconos.titulo(colEstado, "mdi2c-clipboard-check-outline");
        com.sibim.util.ConIconos.titulo(colMotivo, "mdi2f-file-document-edit-outline");
    }

    /** Todos · Por recibir · Recibidos over the table: the 133 por recibir were found by
     *  reading the Estado of each row. */
    private void setupPestanas() {
        if (pestanas == null) return;
        tabs = new com.sibim.util.Pestanas<>(pestanas);
        tabs.agregar(null, "mdi2f-format-list-bulleted", "Todos",
                "Todos los movimientos con los filtros de arriba", com.sibim.util.Pestanas.Tono.NORMAL)
            .agregar(MovimientoRepository.Recepcion.POR_RECIBIR, "mdi2c-clock-outline", "Por recibir",
                "Transferencias que el área que recibe el bien todavía no confirma que lo tiene",
                com.sibim.util.Pestanas.Tono.AVISO)
            .agregar(MovimientoRepository.Recepcion.RECIBIDOS, "mdi2c-check-circle-outline", "Recibidos",
                "Transferencias que el área que recibe ya confirmó", com.sibim.util.Pestanas.Tono.NORMAL);
        tabs.alCambiar(que -> {
            if (que == recepcion) return;
            recepcion = que;
            currentPage = 0;
            loadPage();
        });
    }

    private void ponerPestanas(int[] n) {
        if (tabs == null || n == null || n.length < 3) return;
        tabs.numero(null, n[0]);
        tabs.numero(MovimientoRepository.Recepcion.POR_RECIBIR, n[1]);
        tabs.numero(MovimientoRepository.Recepcion.RECIBIDOS, n[2]);
    }

    private void setupHelpBadges() {
        for (Label badge : new Label[]{ helpAjustes, helpTotalMov, helpEntradas, helpSalidas }) {
            if (badge != null) DialogUtil.enableClickToShowTooltip(badge);
        }
    }

    private void setupPermissions() {
        // Patrimonio registers every movement; the áreas only read the history and
        // confirm what they receive. "Pendientes" is Patrimonio's inbox of transfers
        // requested before the áreas stopped requesting them.
        boolean admin = SessionManager.isAdmin();
        if (btnArrastrar != null) { btnArrastrar.setVisible(admin); btnArrastrar.setManaged(admin); }
        if (btnPendientes != null) {
            // Shown only while an old request is waiting (loadPendientesCount):
            // a transfer Patrimonio registers is applied at once, and an empty
            // "pendientes de aprobación" made it look like the área approved it.
            btnPendientes.setVisible(false); btnPendientes.setManaged(false);
            if (admin) installPendientesBadge();
        }
        loadPendientesCount();
        if (btnPorRecibir != null) { btnPorRecibir.setVisible(true); btnPorRecibir.setManaged(true); }
        loadPorRecibirCount();
    }

    private void setupKeyboardShortcuts() {
        boolean canCreate = SessionManager.isAdmin();   // movimientos: Patrimonio only
        if (rootPane != null && canCreate) {
            rootPane.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == javafx.scene.input.KeyCode.N && ev.isControlDown()) {
                    onNuevoMovimiento(); ev.consume();
                }
            });
        }
        if (rootPane != null) {
            rootPane.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == javafx.scene.input.KeyCode.F && ev.isControlDown()) {
                    if (searchField != null) { searchField.requestFocus(); searchField.selectAll(); }
                    ev.consume();
                } else if (ev.getCode() == javafx.scene.input.KeyCode.E && ev.isControlDown()
                        && table.getSelectionModel().getSelectedItem() != null) {
                    MovimientoDetailDialog.show(table.getSelectionModel().getSelectedItem(),
                        table.getScene(), movimientoService, this::loadData);
                    ev.consume();
                }
            });
        }
        table.setOnKeyPressed(ev -> {
            Movimiento sel = table.getSelectionModel().getSelectedItem();
            if (ev.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                table.getSelectionModel().clearSelection(); ev.consume();
            } else if (ev.getCode() == javafx.scene.input.KeyCode.ENTER && sel != null) {
                MovimientoDetailDialog.show(sel, table.getScene(), movimientoService, this::loadData); ev.consume();
            } else if (ev.getCode() == javafx.scene.input.KeyCode.DELETE && sel != null
                    && SessionManager.isAdmin()) {
                onDelete(); ev.consume();
            }
        });
        table.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && table.getSelectionModel().getSelectedItem() != null)
                MovimientoDetailDialog.show(table.getSelectionModel().getSelectedItem(),
                    table.getScene(), movimientoService, this::loadData);
        });
        // Only the admin deletes; everyone else reverts (MovimientoService#eliminar).
        boolean canDelete = SessionManager.isAdmin();
        table.setContextMenu(MovimientosContextMenu.build(
            table, canDelete, movimientoService, this::onDelete, this::loadData));
        if (btnClearSearch != null) {
            searchField.textProperty().addListener((obs, o, n) -> btnClearSearch.setVisible(!n.isBlank()));
            btnClearSearch.setOnAction(e -> { searchField.clear(); searchField.requestFocus(); });
        }
        if (searchField != null) SearchUtils.setupSearchHistory(
            "sibim/search-history/movimientos", searchField, () -> { currentPage = 0; loadData(); });
    }

    private void setupSelectionListener() {
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        table.getSelectionModel().getSelectedItems().addListener(
            (ListChangeListener<Movimiento>) change -> {
                int n = table.getSelectionModel().getSelectedItems().size();
                boolean hasSelection = n > 0;
                if (btnDelete            != null) btnDelete.setDisable(!hasSelection);
                if (btnExportarSeleccion != null) btnExportarSeleccion.setDisable(!hasSelection);
                if (lblSeleccionados     != null) {
                    lblSeleccionados.setText(hasSelection ? FormatUtils.plural(n, "seleccionado", "seleccionados") : "");
                    lblSeleccionados.setVisible(hasSelection);
                    lblSeleccionados.setManaged(hasSelection);
                }
            });
        if (btnDelete != null) {
            btnDelete.setDisable(true);
            Tooltip.install(btnDelete, new Tooltip("Selecciona un movimiento para eliminarlo"));
        }
        if (btnExportarSeleccion != null) btnExportarSeleccion.setDisable(true);
    }

    private void restoreStickyFilters() {
        restaurando = true;
        try {
            restaurarFiltros();
        } finally {
            restaurando = false;
        }
    }

    private void restaurarFiltros() {
        String savedSearch = STICKY.get("search", "");
        if (!savedSearch.isBlank() && searchField != null) searchField.setText(savedSearch);
        // «Hoy», «Últimos 7 días» and «Este mes» are counted again from today; only
        // «Entre fechas…» keeps the two dates it had.
        String savedPeriodo = STICKY.get("periodo", "");
        String savedDesde = STICKY.get("desde", "");
        String savedHasta = STICKY.get("hasta", "");
        if (savedPeriodo.isBlank() && (!savedDesde.isBlank() || !savedHasta.isBlank())) savedPeriodo = ENTRE_FECHAS;
        if (ENTRE_FECHAS.equals(savedPeriodo)) {
            poniendoFechas = true;
            try {
                if (!savedDesde.isBlank()) desdeFilter.setValue(LocalDate.parse(savedDesde));
                if (!savedHasta.isBlank()) hastaFilter.setValue(LocalDate.parse(savedHasta));
            } catch (Exception ignored) {
                log.debug("Could not restore sticky date filter values '{}' / '{}'", savedDesde, savedHasta, ignored);
            } finally {
                poniendoFechas = false;
            }
        }
        if (periodoFilter != null && periodoFilter.getItems().contains(savedPeriodo)) periodoFilter.setValue(savedPeriodo);
        String savedCategoria = STICKY.get("categoria", "");
        if (!savedCategoria.isBlank() && categoriaFilter != null) categoriaFilter.setValue(savedCategoria);
        String savedTipo = STICKY.get("tipo", TODOS);
        if (tipoFilter != null && TIPOS.containsKey(savedTipo)) tipoFilter.setValue(savedTipo);
        try {
            String r = STICKY.get("recepcion", "");
            recepcion = r.isBlank() ? null : MovimientoRepository.Recepcion.valueOf(r);
        } catch (IllegalArgumentException e) {
            recepcion = null;
        }
        if (tabs != null) tabs.elegir(recepcion);
    }

    private void setupTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        MovimientosColumnSetup.configureProducto(colProducto, () -> searchField != null ? searchField.getText() : "");
        MovimientosColumnSetup.configureTipo(colTipo);
        MovimientosColumnSetup.configureCantidad(colCantidad);
        MovimientosColumnSetup.configureStock(colStock);
        MovimientosColumnSetup.configureMotivo(colMotivo);
        MovimientosColumnSetup.configureFecha(colFecha);
        MovimientosColumnSetup.configureEstado(colEstado);
        // «Qué cambió» too (27-nov-2026): with «Texto: Extra» it shrank to its title and the
        // transfer's números read «SGM/54 → SOP/2…».
        com.sibim.util.ColumnasLegibles.fijas(colTipo, colCantidad, colFecha, colEstado, colStock);
        com.sibim.util.ColumnasLegibles.crecen(colProducto, colStock, colMotivo);
        MovimientosColumnSetup.configureRowFactory(table, () -> pendingHighlightId);

        table.getSortOrder().clear();
        colFecha.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().add(colFecha);

        FontIcon emptyIcon = new FontIcon("mdi2s-swap-vertical");
        emptyIcon.setIconSize(52);
        emptyIcon.getStyleClass().add("empty-icon-lg");
        emptyStateMsg = new Label("No hay movimientos en el sistema");
        emptyStateMsg.getStyleClass().add("empty-state-msg");
        btnEmptyLimpiar = new Button("Limpiar filtros");
        btnEmptyLimpiar.getStyleClass().add("btn-secondary");
        btnEmptyLimpiar.setOnAction(e -> onClearFilters());
        btnEmptyLimpiar.setVisible(false); btnEmptyLimpiar.setManaged(false);
        boolean canAddMov = SessionManager.isAdmin();
        emptyStateHint = new Label(canAddMov ? "Presiona Ctrl+N para registrar el primer movimiento" : "");
        emptyStateHint.getStyleClass().add("empty-state-hint");
        VBox emptyState = new VBox(12, emptyIcon, emptyStateMsg, btnEmptyLimpiar, emptyStateHint);
        emptyState.setAlignment(javafx.geometry.Pos.CENTER);
        emptyState.getStyleClass().add("empty-state-pane");
        emptyState.setMaxWidth(380);
        emptyState.setPadding(new Insets(32, 24, 32, 24));
        emptyState.visibleProperty().addListener((obs, wasVisible, isVisible) -> {
            if (isVisible && !wasVisible) AnimationUtils.springIn(emptyState);
            else if (!isVisible) { emptyState.setOpacity(1); emptyState.setScaleX(1); emptyState.setScaleY(1); }
        });
        emptyStatePlaceholder = emptyState;
        table.setPlaceholder(emptyState);
        DialogUtil.setupColumnVisibilityMenu("movimientos.cols", table,
            List.of(colProducto, colTipo, colFecha));
        Runnable restaurarColumnas = DialogUtil.captureColumnReset(table, STICKY_TABLA);
        DialogUtil.persistTableSort(table, STICKY_TABLA, "sort");
        DialogUtil.persistColumnWidths(table, STICKY_TABLA, "colW");
        instalarMenuDeLaTabla(restaurarColumnas);
    }

    /** The table's «⋮» (its top-right corner): «Agregar o quitar piezas», which columns to show
     *  and «Restaurar columnas». They were two buttons in a row of their own above the table,
     *  and that row is three movements at 1366×768 (3-dic-2026). Right-click on the titles
     *  still gives the columns too. */
    private void instalarMenuDeLaTabla(Runnable restaurarColumnas) {
        List<MenuItem> primero = new ArrayList<>();
        if (SessionManager.isAdmin()) {
            MenuItem piezas = new MenuItem("Agregar o quitar piezas…  (Ctrl+N)", new FontIcon("mdi2p-plus-minus"));
            piezas.setOnAction(e -> onNuevoMovimiento());
            primero.add(piezas);
        }
        com.sibim.util.MenuDeLaTabla.instalar(table, primero,
            List.of(colCantidad, colStock, colEstado, colMotivo), restaurarColumnas,
            "Agregar o quitar piezas, columnas que se ven y Restaurar columnas");
    }

    /** Tipo and periodo as lists in the one filter row (3-dic-2026): they were five chips and
     *  «Desde / Hasta / Hoy / Semana / Mes» in a second row. */
    private void setupTipoYPeriodo() {
        tipoFilter.getItems().setAll(TIPOS.keySet());
        tipoFilter.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String t) { return t == null ? TIPOS.get(TODOS) : TIPOS.getOrDefault(t, t); }
            @Override public String fromString(String s) {
                return TIPOS.entrySet().stream().filter(e -> e.getValue().equals(s)).map(java.util.Map.Entry::getKey)
                    .findFirst().orElse(TODOS);
            }
        });
        tipoFilter.setValue(TODOS);
        tipoFilter.valueProperty().addListener((o, a, b) -> { if (!restaurando) { currentPage = 0; applyFilters(); } });

        periodoFilter.getItems().setAll(TODO_EL_HISTORIAL, HOY, SIETE_DIAS, ESTE_MES, ENTRE_FECHAS);
        periodoFilter.setValue(TODO_EL_HISTORIAL);
        periodoFilter.valueProperty().addListener((o, a, b) -> elegirPeriodo(b));
    }

    /** The dates of a periodo, counted from {@code hoy}; null for «Todo el historial» and for
     *  «Entre fechas…», which keeps the ones written. */
    static LocalDate[] fechasDe(String periodo, LocalDate hoy) {
        if (periodo == null) return null;
        return switch (periodo) {
            case HOY        -> new LocalDate[]{ hoy, hoy };
            case SIETE_DIAS -> new LocalDate[]{ hoy.minusDays(6), hoy };
            case ESTE_MES   -> new LocalDate[]{ hoy.withDayOfMonth(1), hoy };
            case TODO_EL_HISTORIAL -> new LocalDate[]{ null, null };
            default -> null;
        };
    }

    private void elegirPeriodo(String periodo) {
        boolean entre = ENTRE_FECHAS.equals(periodo);
        if (fechasBox != null) { fechasBox.setVisible(entre); fechasBox.setManaged(entre); }
        LocalDate[] f = fechasDe(periodo, LocalDate.now());
        if (f != null) {
            poniendoFechas = true;
            try {
                desdeFilter.setValue(f[0]);
                hastaFilter.setValue(f[1]);
            } finally {
                poniendoFechas = false;
            }
            if (!restaurando) { currentPage = 0; loadData(); }
        } else if (entre && !restaurando) {
            Platform.runLater(() -> desdeFilter.requestFocus());
        }
    }

    private void setupFilters() {
        SearchUtils.debounce(searchField, 280, q -> { currentPage = 0; applyFilters(); });
        desdeFilter.setConverter(FormatUtils.datePickerConverter());
        hastaFilter.setConverter(FormatUtils.datePickerConverter());
        desdeFilter.valueProperty().addListener((o, a, b) -> { if (!poniendoFechas) { currentPage = 0; loadData(); } });
        hastaFilter.valueProperty().addListener((o, a, b) -> { if (!poniendoFechas) { currentPage = 0; loadData(); } });
        if (categoriaFilter != null)
            categoriaFilter.valueProperty().addListener((o, a, b) -> { currentPage = 0; applyFilters(); });
        if (areaFilter != null) {
            FiltroArea.configurar(areaFilter);
            areaFilter.valueProperty().addListener((o, a, b) -> { currentPage = 0; applyFilters(); });
        }
    }

    private void setupPagination() {
        pageSizeBox.setItems(FXCollections.observableArrayList(25, 50, 100, 250, 500, Integer.MAX_VALUE));
        pageSizeBox.setConverter(new javafx.util.StringConverter<>() {
            public String toString(Integer n)   { return n == null ? "" : n == Integer.MAX_VALUE ? "Todos" : String.valueOf(n); }
            public Integer fromString(String s) { return "Todos".equals(s) ? Integer.MAX_VALUE : Integer.parseInt(s); }
        });
        pageSizeBox.setValue(25);
        pageSizeBox.setOnAction(e -> { pageSize = pageSizeBox.getValue(); currentPage = 0; loadPage(); });
    }

    // ── Data loading ───────────────────────────────────────────────────────────

    private void loadData() {
        if (!loading.compareAndSet(false, true)) {
            refreshing = true;
            return;
        }
        skeletonPulse = AnimationUtils.buildSkeletonPlaceholder(table);
        if (spinner != null) { spinner.setVisible(true); spinner.setManaged(true); }

        LocalDate desde   = desdeFilter    != null ? desdeFilter.getValue()    : null;
        LocalDate hasta   = hastaFilter    != null ? hastaFilter.getValue()    : null;
        String query      = searchField    != null ? searchField.getText()     : "";
        String tipo       = getSelectedTipoLabel();
        String categoria  = categoriaFilter != null ? categoriaFilter.getValue() : null;
        int limit  = pageSize == Integer.MAX_VALUE ? Integer.MAX_VALUE : pageSize;
        int offset = currentPage * (pageSize == Integer.MAX_VALUE ? 0 : pageSize);

        dataLoader.loadData(desde, hasta, query, tipo, categoria, areaElegida(), recepcion, limit, offset,
            r -> {
                loading.set(false);
                if (skeletonPulse != null) { skeletonPulse.stop(); skeletonPulse = null; }
                table.setPlaceholder(emptyStatePlaceholder);

                if (categoriaFilter != null) {
                    // Type to find one (FiltroEscribible); the chosen one stays if it is still there.
                    categoriaFilter.getItems().setAll(r.categorias());
                    com.sibim.util.FiltroEscribible.instalar(categoriaFilter, "Categoría…");
                }

                totalFiltered = r.count();
                filteredData.setAll(r.page());
                AnimationUtils.staggerTableRows(table);
                updateTablePage();
                updateMovStats(r.stats());
                ponerPestanas(r.pestanas());

                boolean hasFilters = hasActiveFilters();
                updateEmptyState(hasFilters);
                if (btnEmptyLimpiar != null) { btnEmptyLimpiar.setVisible(hasFilters); btnEmptyLimpiar.setManaged(hasFilters); }
                if (btnClearFilters != null) { btnClearFilters.setVisible(hasFilters); btnClearFilters.setManaged(hasFilters); }
                if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
                if (refreshing) { NotificacionUtil.info(table.getScene(), "Lista actualizada"); refreshing = false; }
            },
            err -> {
                loading.set(false);
                if (skeletonPulse != null) { skeletonPulse.stop(); skeletonPulse = null; }
                table.setPlaceholder(emptyStatePlaceholder);
                if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
                NotificacionUtil.error(table.getScene(), "No se pudo cargar los movimientos");
            }
        );
    }

    private void loadPage() {
        LocalDate desde   = desdeFilter    != null ? desdeFilter.getValue()    : null;
        LocalDate hasta   = hastaFilter    != null ? hastaFilter.getValue()    : null;
        String query      = searchField    != null ? searchField.getText()     : "";
        String tipo       = getSelectedTipoLabel();
        String categoria  = categoriaFilter != null ? categoriaFilter.getValue() : null;
        int limit  = pageSize == Integer.MAX_VALUE ? Integer.MAX_VALUE : pageSize;
        int offset = currentPage * (pageSize == Integer.MAX_VALUE ? 0 : pageSize);

        STICKY.put("search",    searchField    != null && searchField.getText() != null ? searchField.getText() : "");
        STICKY.put("desde",     desde          != null ? desde.toString()    : "");
        STICKY.put("hasta",     hasta          != null ? hasta.toString()    : "");
        STICKY.put("categoria", categoria      != null ? categoria           : "");
        STICKY.put("tipo",      tipo           != null ? tipo                : TODOS);
        STICKY.put("periodo",   periodoFilter  != null && periodoFilter.getValue() != null ? periodoFilter.getValue() : "");
        STICKY.put("recepcion", recepcion      != null ? recepcion.name()    : "");

        dataLoader.loadPage(desde, hasta, query, tipo, categoria, areaElegida(), recepcion, limit, offset,
            r -> {
                totalFiltered = r.count();
                ponerPestanas(r.pestanas());
                filteredData.setAll(r.page());
                AnimationUtils.staggerTableRows(table);
                updateTablePage();
                boolean hasFilters = hasActiveFilters();
                updateEmptyState(hasFilters);
                if (btnEmptyLimpiar != null) { btnEmptyLimpiar.setVisible(hasFilters); btnEmptyLimpiar.setManaged(hasFilters); }
                if (btnClearFilters != null) { btnClearFilters.setVisible(hasFilters); btnClearFilters.setManaged(hasFilters); }
            },
            err -> NotificacionUtil.error(table.getScene(), "No se pudo cargar la página")
        );
    }

    private String getSelectedTipoLabel() {
        String t = tipoFilter != null ? tipoFilter.getValue() : null;
        return t == null ? TODOS : t;
    }

    private boolean hasActiveFilters() {
        String query    = searchField    != null ? searchField.getText()      : "";
        String tipo     = getSelectedTipoLabel();
        LocalDate desde = desdeFilter    != null ? desdeFilter.getValue()     : null;
        LocalDate hasta = hastaFilter    != null ? hastaFilter.getValue()     : null;
        String cat      = categoriaFilter != null ? categoriaFilter.getValue() : null;
        return !query.isBlank() || !tipo.equals(TODOS) || desde != null || hasta != null || cat != null
            || areaElegida() != null || recepcion != null;
    }

    /** The área picked in the filter, or null for all of them. */
    private String areaElegida() {
        String v = areaFilter != null ? areaFilter.getValue() : null;
        return v == null || v.isBlank() || TODAS_LAS_AREAS.equals(v) ? null : v;
    }

    private void updateEmptyState(boolean hasFilters) {
        if (emptyStateMsg != null)
            emptyStateMsg.setText(hasFilters
                ? "No se encontraron movimientos con esos filtros"
                : "No hay movimientos registrados en el sistema");
        if (emptyStateHint != null) {
            boolean canAddMov = SessionManager.isAdmin();
            emptyStateHint.setVisible(!hasFilters && canAddMov);
            emptyStateHint.setManaged(!hasFilters && canAddMov);
        }
    }

    private void applyFilters() {
        if (table == null) return;
        if (desdeFilter != null && hastaFilter != null
                && desdeFilter.getValue() != null && hastaFilter.getValue() != null
                && desdeFilter.getValue().isAfter(hastaFilter.getValue())) {
            NotificacionUtil.advertencia(table.getScene(), "La fecha inicial debe ser anterior a la fecha final");
            return;
        }
        currentPage = 0;
        loadPage();
    }

    private void updateMovStats(MovimientoRepository.MovimientoStats stats) {
        if (lblStatTotalMov != null) AnimationUtils.animateCount(lblStatTotalMov, stats.total(),    600);
        if (lblStatEntradas != null) AnimationUtils.animateCount(lblStatEntradas, stats.entradas(), 540);
        if (lblStatSalidas  != null) AnimationUtils.animateCount(lblStatSalidas,  stats.salidas(),  540);
        if (lblStatAjustes  != null) AnimationUtils.animateCount(lblStatAjustes,  stats.ajustes(),  540);
        javafx.animation.PauseTransition pop =
            new javafx.animation.PauseTransition(javafx.util.Duration.millis(620));
        pop.setOnFinished(e -> {
            if (statCardTotal   != null) AnimationUtils.statCardPop(statCardTotal);
            if (statCardEntrada != null) AnimationUtils.statCardPop(statCardEntrada);
            if (statCardSalida  != null) AnimationUtils.statCardPop(statCardSalida);
            if (statCardAjuste  != null) AnimationUtils.statCardPop(statCardAjuste);
        });
        pop.play();
    }

    private void updateTablePage() {
        PaginationUtils.updatePageServer(table, filteredData, currentPage, pageSize, totalFiltered,
            lblTotal, lblPage, btnPrev, btnNext, "movimiento", "movimientos");
    }

    // ── FXML handlers ──────────────────────────────────────────────────────────

    @FXML private void onPrev()    { if (currentPage > 0) { currentPage--; loadPage(); } }
    @FXML private void onNext()    { currentPage++; loadPage(); }
    @FXML private void onRefresh() { loadData(); if (SessionManager.isAdmin()) loadPendientesCount(); }

    private void promptJumpToPage() {
        int totalPages = (int) Math.ceil((double) totalFiltered / Math.max(1, pageSize));
        if (totalPages <= 1) return;

        Dialog<ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.setTitle("Ir a página");
        ButtonType okType = new ButtonType("Ir", ButtonBar.ButtonData.OK_DONE);
        dlg.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);

        HBox header = DialogUtil.gradientHeader("mdi2b-book-open-page-variant-outline",
            "Ir a página", "1 – " + totalPages, AppColors.INFO, AppColors.INFO_D);

        TextField tf = new TextField(String.valueOf(currentPage + 1));
        tf.setPrefWidth(80);
        tf.selectAll();
        VBox form = new VBox(6, new Label("Página (1 – " + totalPages + "):"), tf);
        form.setPadding(new Insets(14));

        dlg.getDialogPane().setContent(new VBox(0, header, form));
        dlg.getDialogPane().setPrefWidth(300);
        DialogUtil.applyStylesheet(dlg.getDialogPane());

        Button okBtn = (Button) dlg.getDialogPane().lookupButton(okType);
        okBtn.getStyleClass().add("btn-primary");
        Platform.runLater(() -> { tf.requestFocus(); tf.selectAll(); });
        tf.setOnAction(e -> okBtn.fire());

        dlg.showAndWait().filter(bt -> bt == okType).ifPresent(bt -> {
            try {
                int page = Integer.parseInt(tf.getText().trim()) - 1;
                if (page >= 0 && page < totalPages) { currentPage = page; loadPage(); }
            } catch (NumberFormatException ignored) {
                log.debug("Non-numeric page input '{}' in jump-to-page dialog", tf.getText(), ignored);
            }
        });
    }

    @FXML
    private void onVerPendientes() {
        DialogUtil.runAsync(
            () -> movimientoService.getPendientesTransferencias(),
            this::showPendientesDialog,
            e -> NotificacionUtil.error(table.getScene(), "No se pudieron cargar las transferencias pendientes")
        );
    }

    private void loadPendientesCount() {
        DialogUtil.runAsync(
            () -> movimientoService.getPendientesTransferencias().size(),
            count -> {
                if (btnPendientes == null) return;
                boolean mostrar = SessionManager.isAdmin() && count > 0;
                btnPendientes.setVisible(mostrar); btnPendientes.setManaged(mostrar);
                String base = "Pendientes";
                btnPendientes.setText(count > 0 ? base + " (" + count + ")" : base);
                btnPendientes.getStyleClass().removeAll("btn-secondary", "btn-warning-outline");
                btnPendientes.getStyleClass().add(count > 0 ? "btn-warning-outline" : "btn-secondary");
                if (pendientesBadge != null) pendientesBadge.setText(String.valueOf(count));
                updatePendientesBadge();
            },
            e -> { /* silent */ }
        );
    }

    /** ResponsiveHeader drops this button to icon-only on narrow windows, which
     *  hid the count carried in its text — so the icon gets a small badge that
     *  shows the same count whenever the label is not visible. */
    private void installPendientesBadge() {
        if (pendientesBadge != null || btnPendientes.getGraphic() == null) return;
        pendientesBadge = new Label("0");
        pendientesBadge.getStyleClass().add("btn-count-badge");
        pendientesBadge.setMouseTransparent(true);
        pendientesBadge.setManaged(false);
        pendientesBadge.setVisible(false);
        javafx.scene.layout.StackPane graphic =
            new javafx.scene.layout.StackPane(btnPendientes.getGraphic(), pendientesBadge);
        pendientesBadge.layoutXProperty().bind(graphic.widthProperty().subtract(4));
        pendientesBadge.setLayoutY(-9);
        pendientesBadge.autosize();
        pendientesBadge.textProperty().addListener(o -> pendientesBadge.autosize());
        btnPendientes.setGraphic(graphic);
        btnPendientes.contentDisplayProperty().addListener(o -> updatePendientesBadge());
    }

    private void updatePendientesBadge() {
        if (pendientesBadge == null) return;
        boolean iconOnly = btnPendientes.getContentDisplay() == ContentDisplay.GRAPHIC_ONLY;
        pendientesBadge.setVisible(iconOnly && !"0".equals(pendientesBadge.getText()));
    }

    private void showPendientesDialog(List<Movimiento> pendientes) {
        pendientesDialog.show(pendientes);
    }

    @FXML
    private void onVerPorRecibir() {
        DialogUtil.runAsync(
            () -> movimientoService.getPorRecibir(),
            lista -> new PorRecibirDialog(movimientoService, () -> { loadData(); loadPorRecibirCount(); }).show(lista),
            e -> NotificacionUtil.error(table.getScene(), "No se pudieron cargar los bienes por recibir")
        );
    }

    private void loadPorRecibirCount() {
        if (btnPorRecibir == null) return;
        DialogUtil.runAsync(
            () -> movimientoService.getPorRecibir().size(),
            count -> {
                btnPorRecibir.setText(count > 0 ? "Por recibir (" + count + ")" : "Por recibir");
                btnPorRecibir.getStyleClass().removeAll("btn-secondary", "btn-warning-outline");
                btnPorRecibir.getStyleClass().add(count > 0 ? "btn-warning-outline" : "btn-secondary");
            },
            e -> { /* silent */ }
        );
    }

    @FXML private void onNuevoMovimiento() {
        if (!SessionManager.isAdmin()) return;   // movements are Patrimonio's alone
        showMovimientoDialog(null, null, null);
    }

    @FXML private Button btnArrastrar;

    /** Board to drag bienes from one área onto another, with the new resguardante. */
    @FXML private void onTransferirArrastrando() {
        if (!SessionManager.isAdmin()) return;
        javafx.scene.Scene scene = rootPane.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> productoService.getAll(),
            productos -> com.sibim.controller.dialogs.TransferenciaArrastreDialog.show(productos, this::loadData),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    @FXML
    private void onDelete() {
        Movimiento sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            NotificacionUtil.advertencia(table.getScene(), "Selecciona un movimiento para eliminar");
            return;
        }
        if (!ConfirmacionUtil.confirmarEliminar("este movimiento")) return;
        Runnable doDelete = () -> DialogUtil.runAsync(
            () -> movimientoService.eliminar(sel.getId()),
            () -> {
                loadData();
                NotificacionUtil.exito(table.getScene(), "Movimiento eliminado");
            },
            e -> NotificacionUtil.error(table.getScene(),
                e instanceof MovimientoService.ValidationException ? e.getMessage() : "No se pudo eliminar el movimiento")
        );
        Node rowNode = table.lookup(".table-row-cell:selected");
        if (rowNode != null) {
            AnimationUtils.flashClass(rowNode, "row-danger", 200);
            AnimationUtils.fadeOut(rowNode, 260, doDelete);
        } else {
            doDelete.run();
        }
    }

    @FXML
    private void onClearFilters() {
        poniendoFechas = true;
        try {
            if (searchField    != null) searchField.clear();
            if (periodoFilter  != null) periodoFilter.setValue(TODO_EL_HISTORIAL);
            if (desdeFilter    != null) desdeFilter.setValue(null);
            if (hastaFilter    != null) hastaFilter.setValue(null);
            if (categoriaFilter != null) categoriaFilter.setValue(null);
            if (areaFilter != null) areaFilter.setValue(null);
            if (tipoFilter != null) tipoFilter.setValue(TODOS);
            recepcion = null;
            if (tabs != null) tabs.elegir(null);
        } finally {
            poniendoFechas = false;
        }
        STICKY.put("search", ""); STICKY.put("desde", ""); STICKY.put("hasta", "");
        STICKY.put("categoria", ""); STICKY.put("tipo", TODOS); STICKY.put("periodo", "");
        currentPage = 0;
        loadData();
    }

    @FXML
    private void onExportCsv() {
        DialogUtil.runAsync(
            () -> reporteService.exportMovimientosCsv(
                desdeFilter != null ? desdeFilter.getValue() : null,
                hastaFilter != null ? hastaFilter.getValue() : null),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            e -> NotificacionUtil.error(table.getScene(), "No se pudo exportar el CSV")
        );
    }

    @FXML
    private void onExportExcel() {
        DialogUtil.runAsync(
            () -> reporteService.exportMovimientosExcel(
                desdeFilter != null ? desdeFilter.getValue() : null,
                hastaFilter != null ? hastaFilter.getValue() : null),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            e -> NotificacionUtil.error(table.getScene(), "No se pudo exportar el Excel")
        );
    }

    @FXML
    private void onExportSeleccionCsv() {
        List<Movimiento> sel = new ArrayList<>(table.getSelectionModel().getSelectedItems());
        if (sel.isEmpty()) { onExportCsv(); return; }
        DialogUtil.runAsync(
            () -> reporteService.exportMovimientosCsv(sel),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            e -> NotificacionUtil.error(table.getScene(), "No se pudo exportar el CSV")
        );
    }

    @FXML
    private void onExportSeleccionExcel() {
        List<Movimiento> sel = new ArrayList<>(table.getSelectionModel().getSelectedItems());
        if (sel.isEmpty()) { onExportExcel(); return; }
        DialogUtil.runAsync(
            () -> reporteService.exportMovimientosExcel(sel),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            e -> NotificacionUtil.error(table.getScene(), "No se pudo exportar el Excel")
        );
    }

    /** "Agregar o quitar": pieces added to or taken from a bien. Transfers are
     *  "Transferir arrastrando" (it also takes the bien out of its resguardo). */
    private void showMovimientoDialog(String preProductoId, TipoMovimiento preTipo,
                                       MovimientoDialogFactory.Result retryFrom) {
        DialogUtil.runAsync(
            () -> productoService.getAll(),
            productos -> MovimientoDialogFactory.show(productos, preProductoId, preTipo, retryFrom).ifPresent(r -> {
                // A bien of one piece has its own número and label: another one like it
                // is a Nuevo bien, not a piece added to this one (that makes it a lote).
                if (r.tipo() == TipoMovimiento.ENTRADA && r.producto().getStockActual() == 1
                        && !ConfirmacionUtil.elegir("Es un bien de una sola pieza",
                            "«" + r.producto().getCodigo() + " " + r.producto().getNombre()
                                + "» tiene su propio número de inventario.\n\n"
                                + "Si llegó otro igual, dalo de alta con «Nuevo bien» en Bienes para que tenga "
                                + "su número y su etiqueta.\n\n¿Agregarle piezas de todos modos? Quedará como un lote de "
                                + (1 + r.cantidad()) + " piezas con un solo número.", "Agregar piezas", "No agregar"))
                    return;
                registrar(r, preProductoId, preTipo);
            }),
            e -> {
                log.error("Error al abrir el formulario de movimiento", e);
                if (table != null && table.getScene() != null)
                    NotificacionUtil.error(table.getScene(),
                        "Error al abrir el formulario. Verifica la conexión a la base de datos.");
            }
        );
    }

    /** A resguardo was signed for the pieces the bien had then: after adding or
     *  taking some, say which one still has the old number. */
    private void avisarSiEstaEnResguardo(Movimiento m) {
        javafx.scene.Scene scene = table.getScene();
        DialogUtil.runAsync(
            () -> new com.sibim.service.ResguardoService().getByProductoId(m.getProductoId()).stream()
                .filter(com.sibim.model.Resguardo::isActivo).findFirst().orElse(null),
            r -> {
                if (r != null && scene != null)
                    NotificacionUtil.advertencia(scene, "«" + m.getProductoNombre() + "» está en el resguardo "
                        + r.getNumero() + " de " + r.getResguardanteNombre() + ", que sigue diciendo "
                        + FormatUtils.plural(m.getStockAnterior(), "pieza", "piezas") + "; ahora son " + m.getStockNuevo());
            },
            e -> log.debug("No se pudo revisar el resguardo de '{}'", m.getProductoId(), e));
    }

    /** Registers what the "Agregar o quitar" dialog returned. */
    private void registrar(MovimientoDialogFactory.Result r, String preProductoId, TipoMovimiento preTipo) {
                DialogUtil.runAsync(
                    () -> movimientoService.registrar(
                        r.producto().getId(), r.tipo(), r.cantidad(), r.motivo(), r.referencia(), r.areaDestino()),
                    m -> {
                        if (table != null) {
                            currentPage = 0;
                            pendingHighlightId = m.getId();
                            loadData();
                            table.scrollTo(0);
                            new Timeline(new KeyFrame(Duration.seconds(1.8), e2 -> {
                                pendingHighlightId = null;
                                table.refresh();
                            })).play();
                            if (table.getScene() != null)
                                NotificacionUtil.exito(table.getScene(), m.getTipo() == TipoMovimiento.SALIDA
                                    ? "Piezas quitadas del bien" : "Piezas agregadas al bien");
                            avisarSiEstaEnResguardo(m);
                            if (statCardTotal   != null) AnimationUtils.statCardPop(statCardTotal);
                            VBox targetCard = switch (m.getTipo()) {
                                case ENTRADA -> statCardEntrada;
                                case SALIDA  -> statCardSalida;
                                default      -> statCardAjuste;
                            };
                            if (targetCard != null) AnimationUtils.statCardPop(targetCard);
                        }
                    },
                    e -> {
                        if (table != null && table.getScene() != null)
                            NotificacionUtil.error(table.getScene(),
                                (e instanceof MovimientoService.ValidationException || e instanceof IllegalStateException || e instanceof IllegalArgumentException
                                    ? e.getMessage() : "No se pudo registrar el movimiento")
                                    + " — revisa los datos e inténtalo de nuevo");
                        Platform.runLater(() -> showMovimientoDialog(preProductoId, preTipo, r));
                    }
                );
    }

}
