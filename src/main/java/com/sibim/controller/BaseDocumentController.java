package com.sibim.controller;

import com.sibim.util.AnimationUtils;
import com.sibim.util.AppExecutor;
import com.sibim.util.DialogUtil;
import com.sibim.util.EmptyStateUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.SearchUtils;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javafx.beans.binding.Bindings;
import javafx.collections.ListChangeListener;

/**
 * Abstract base for document controllers (Resguardos, Préstamos, Comodatos, Actas).
 *
 * Template:  initialize() → setupTableBase() → setupColumns() → onInitialize()
 *                         → setupButtonState() → loadData()
 *
 * Subclasses supply: type parameter T, column factories, async fetch, stats
 * update, PDF delegate, and error message.  Everything else is inherited.
 */
public abstract class BaseDocumentController<T> {

    @FunctionalInterface
    public interface ListExporter { File export() throws Exception; }

    protected final Logger log = LoggerFactory.getLogger(getClass());

    @FXML protected VBox          rootPane;
    @FXML protected TableView<T>  table;
    /** The screen's single "Exportar" menu (kept under its old fx:id). */
    @FXML protected javafx.scene.control.ButtonBase btnExportarPdf;
    @FXML protected ProgressIndicator spinner;
    @FXML protected VBox          resumenBox;
    @FXML protected Button        btnToggleResumen;
    @FXML protected Label         helpResumen;
    @FXML protected TextField     searchField;
    @FXML protected HBox          filterBar;

    /** «Entre fechas…» opens the two dates here, in a second row of the filters. */
    @FXML protected HBox          fechasBox;
    /** The count in words («5 prestados · 1 vencido»); without it, «7 registros» above the table. */
    @FXML protected Label         lblCuenta;
    /** Where the tabs go, over the table (4-dic-2026); a screen without them has none. */
    @FXML protected HBox          pestanas;

    protected DatePicker dpDesde, dpHasta;
    protected Label lblCount;
    /** «Todo el historial», hoy, 7 días, este mes or «Entre fechas…» (see setupFiltros). */
    protected ComboBox<String> periodoFilter;
    private boolean poniendoFechas, restaurando;

    private int lastFiltered = 0;
    private int lastTotal    = 0;

    protected final ObservableList<T> data = FXCollections.observableArrayList();

    // ── Template entry point ─────────────────────────────────────────────────

    @FXML
    public void initialize() {
        if (btnToggleResumen != null && resumenBox != null)
            DialogUtil.makeCollapsible(getClass().getSimpleName() + ".resumen.colapsado",
                btnToggleResumen, resumenBox, "Mostrar resumen", "Ocultar resumen");
        if (helpResumen != null) DialogUtil.enableClickToShowTooltip(helpResumen);
        setupTableBase();
        setupColumns();
        setupSortPersistence();
        onInitialize();
        setupColumnVisibilityButton();
        setupButtonState();
        loadData();
    }

    // ── Abstract hooks ───────────────────────────────────────────────────────

    protected abstract String emptyStateIcon();
    protected abstract String emptyStateTitle();
    protected String emptyStateSubtitle() { return ""; }
    protected abstract void setupColumns();
    protected abstract void onInitialize();
    protected abstract List<T> fetchAll() throws Exception;
    protected abstract void onDataLoaded(List<T> list);
    protected abstract File doExportPdf(T item) throws Exception;
    protected abstract String getLoadErrorMessage();

    // ── Overridable hooks ────────────────────────────────────────────────────

    protected void onTableDoubleClick(T item) { onExportarPdf(); }

    protected void addContextMenuItems(ContextMenu cm) {}

    protected ContextMenu buildContextMenu() {
        ContextMenu cm = new ContextMenu();
        MenuItem miPdf = new MenuItem("Exportar PDF");
        miPdf.setGraphic(new FontIcon("mdi2f-file-pdf-box"));
        miPdf.setOnAction(e -> onExportarPdf());
        cm.getItems().add(miPdf);
        addContextMenuItems(cm);
        return cm;
    }

    /** No-op default — subclasses override to re-filter their data list. */
    protected void applyFilter() {}

    // ── Implemented common methods ───────────────────────────────────────────

    /** Offline the list is this PC's copy (OfflineDocs): empty there can mean
     *  this PC never opened the section with a connection, not that there are
     *  none — "Sin … registrados" made it look like data was lost. */
    private javafx.scene.Node emptyState() {
        if (com.sibim.db.DatabaseConfig.isOfflineMode())
            return EmptyStateUtil.build("mdi2c-cloud-off-outline", "Sin documentos guardados en esta PC",
                "Sin conexión se muestran los que esta PC consultó conectada. Lo que registres ahora "
                + "se guarda aquí y se sube solo al volver la conexión.");
        // The button of the header, offered where one is looking.
        if (rootPane != null && rootPane.lookup("#btnNuevo") instanceof javafx.scene.control.Button nuevo
                && nuevo.isVisible() && nuevo.isManaged() && nuevo.getOnAction() != null)
            return EmptyStateUtil.build(emptyStateIcon(), emptyStateTitle(), emptyStateSubtitle(), nuevo.getText(), nuevo::fire);
        return EmptyStateUtil.build(emptyStateIcon(), emptyStateTitle(), emptyStateSubtitle());
    }

    protected void setupTableBase() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setItems(data);
        table.setPlaceholder(emptyState());
        com.sibim.util.Esqueleto.conCirculo(table, spinner);
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        table.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && table.getSelectionModel().getSelectedItem() != null)
                onTableDoubleClick(table.getSelectionModel().getSelectedItem());
        });
        table.setContextMenu(buildContextMenu());
        table.getSelectionModel().getSelectedItems()
            .addListener((ListChangeListener<T>) c -> updateCountDisplay());

        lblCount = new Label();
        lblCount.getStyleClass().add("table-count-label");
        lblCount.setVisible(false);
        lblCount.managedProperty().bind(lblCount.visibleProperty());   // hidden = no empty gap above the table
        if (rootPane != null && lblCuenta == null) {
            VBox.setMargin(lblCount, new Insets(0, 0, 2, 4));
            int idx = rootPane.getChildren().indexOf(table);
            if (idx >= 0) rootPane.getChildren().add(idx, lblCount);
            else rootPane.getChildren().add(lblCount);
        }

        if (rootPane != null) {
            rootPane.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
                if (ev.isControlDown() && ev.getCode() == KeyCode.F && searchField != null) {
                    searchField.requestFocus();
                    searchField.selectAll();
                    ev.consume();
                }
            });
        }
    }

    protected void updateCount(int filtered, int total) {
        lastFiltered = filtered;
        lastTotal    = total;
        updateCountDisplay();
        if (filtered == 0 && total > 0 && isFilterActive()) {
            String q = searchField != null ? searchField.getText() : "";
            table.setPlaceholder(EmptyStateUtil.buildNoResults(q, this::clearFilters));
        } else {
            table.setPlaceholder(
                emptyState());
        }
    }

    protected boolean isFilterActive() {
        if (searchField != null && searchField.getText() != null
                && !searchField.getText().isBlank()) return true;
        if (dpDesde != null && dpDesde.getValue() != null) return true;
        if (dpHasta != null && dpHasta.getValue() != null) return true;
        if (tabs != null && !java.util.Objects.equals(tabs.elegida(), primeraPestana)) return true;
        return areaElegida() != null;
    }

    protected void clearFilters() {
        if (searchField != null) searchField.clear();
        if (dpDesde != null) dpDesde.setValue(null);
        if (dpHasta != null) dpHasta.setValue(null);
        if (cbArea != null) cbArea.setValue(null);
        if (periodoFilter != null) periodoFilter.setValue(MovimientosController.TODO_EL_HISTORIAL);
        if (tabs != null && !java.util.Objects.equals(tabs.elegida(), primeraPestana)) {
            tabs.elegir(primeraPestana);
            alCambiarPestana(primeraPestana);
        }
    }

    // ── Pestañas (4-dic-2026, as in Bienes) ───────────────────────────────

    private com.sibim.util.Pestanas<String> tabs;
    private String primeraPestana;
    private final java.util.Map<String, java.util.function.Predicate<T>> cumplePestana = new java.util.LinkedHashMap<>();

    /** One tab over the table: its drawing, its name, what it means on hover and which rows
     *  it has. The first one added is chosen at the start. */
    protected void pestana(String clave, String icono, String nombre, String ayuda,
                           com.sibim.util.Pestanas.Tono tono, java.util.function.Predicate<T> cumple) {
        if (pestanas == null) return;
        if (tabs == null) {
            tabs = new com.sibim.util.Pestanas<>(pestanas);
            tabs.alCambiar(this::alCambiarPestana);
            primeraPestana = clave;
        }
        tabs.agregar(clave, icono, nombre, ayuda, tono);
        cumplePestana.put(clave, cumple);
    }

    protected String pestanaElegida() { return tabs == null ? null : tabs.elegida(); }

    /** Puts a tab without reloading (the estado list of Préstamos chose it). */
    protected void elegirPestana(String clave) { if (tabs != null) tabs.elegir(clave); }

    /** Another tab was clicked: it is remembered and the list filtered again. A screen whose
     *  tabs are its estado list (Préstamos, Comodatos) sets the list instead. */
    protected void alCambiarPestana(String clave) {
        if (!restaurando) getFilterPrefsNode().put("pestana", clave == null ? "" : clave);
        applyFilter();
    }

    /** For applyFilter: the rows already filtered by everything else give each tab its number;
     *  the ones of the chosen tab are returned. */
    protected List<T> enLaPestana(List<T> sinPestana) {
        if (tabs == null) return sinPestana;
        for (var e : cumplePestana.entrySet())
            tabs.numero(e.getKey(), (int) sinPestana.stream().filter(e.getValue()).count());
        java.util.function.Predicate<T> cumple = cumplePestana.get(tabs.elegida());
        return cumple == null ? sinPestana : sinPestana.stream().filter(cumple).toList();
    }

    /** For a test: the number each tab shows. */
    String numeroDePestana(String clave) {
        if (tabs == null || tabs.pestana(clave) == null) return null;
        return ((Label) tabs.pestana(clave).getGraphic().lookup(".pestana-numero")).getText();
    }

    // ── Filtro por área ────────────────────────────────────────────────────

    static final String TODAS_LAS_AREAS = "Todas las áreas";
    private ComboBox<String> cbArea;

    /** The áreas a row belongs to (a préstamo has two). A screen that returns any
     *  gets an área filter in its row (see setupFiltros). */
    protected List<String> areasDe(T item) { return List.of(); }

    /** Whether this screen offers the área filter. */
    protected boolean filtraPorArea() { return false; }

    /** The área picked in the filter, or null for all of them. */
    protected String areaElegida() {
        String v = cbArea != null ? cbArea.getValue() : null;
        return v == null || v.isBlank() || TODAS_LAS_AREAS.equals(v) ? null : v;
    }

    /** For applyFilter: true when no área is picked or the row is of that área. */
    protected boolean coincideArea(T item) {
        String area = areaElegida();
        return area == null || areasDe(item).contains(area);
    }

    /** The área filter, made once; for a screen that lays out its filters itself (Resguardos). */
    protected ComboBox<String> filtroDeArea() {
        if (cbArea == null) cbArea = crearFiltroArea();
        return cbArea;
    }

    private ComboBox<String> crearFiltroArea() {
        ComboBox<String> cb = new ComboBox<>();
        FiltroArea.configurar(cb);
        cb.setPrefWidth(200);
        cb.setTooltip(new Tooltip("Mostrar solo los de un área"));
        cb.valueProperty().addListener((obs, o, n) -> applyFilter());
        return cb;
    }

    /** Everything there is, in words, for the count below: «5 prestados · 1 vencido · 1 devuelto». */
    protected String totalesEnPalabras() {
        return FormatUtils.plural(lastTotal, "registro", "registros");
    }

    /** «320 vigentes · 36 cancelados»; with a filter, how many are seen first; with several
     *  marked, how many. */
    static String cuenta(String totales, int seVen, boolean filtrado, int marcados) {
        if (marcados > 1) return FormatUtils.plural(marcados, "marcado", "marcados") + " de " + FormatUtils.miles(seVen);
        return filtrado ? "Se ven " + FormatUtils.miles(seVen) + " · " + totales : totales;
    }

    private void updateCountDisplay() {
        if (lblCuenta != null) {
            lblCuenta.setText(cuenta(totalesEnPalabras(), lastFiltered, isFilterActive(),
                table.getSelectionModel().getSelectedItems().size()));
            return;
        }
        if (lblCount == null) return;
        int sel = table.getSelectionModel().getSelectedItems().size();
        if (lastTotal == 0 && sel == 0) { lblCount.setVisible(false); return; }
        if (sel > 1) {
            lblCount.setText(sel + " seleccionados de " + lastFiltered);
        } else {
            lblCount.setText(lastFiltered == lastTotal
                ? lastTotal + " registro" + (lastTotal != 1 ? "s" : "")
                : "Mostrando " + lastFiltered + " de " + lastTotal);
        }
        lblCount.setVisible(true);
    }

    /** Returns the rows to export: the current multi-selection if >1 row is selected,
     *  otherwise the full filtered list visible in the table. */
    protected List<T> exportTarget() {
        var sel = table.getSelectionModel().getSelectedItems();
        return sel.size() > 1 ? new ArrayList<>(sel) : new ArrayList<>(data);
    }

    protected void setupButtonState() {
        if (btnExportarPdf != null)
            btnExportarPdf.disableProperty().bind(
                table.getSelectionModel().selectedItemProperty().isNull());
    }

    protected void loadData() {
        if (spinner != null) { spinner.setVisible(true); spinner.setManaged(true); }
        AppExecutor.submit(() -> {
            try {
                List<T> list = fetchAll();
                Platform.runLater(() -> {
                    onDataLoaded(list);
                    AnimationUtils.staggerTableRows(table);
                    if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
                    abrirElPedido();
                });
            } catch (Exception e) {
                log.error("Error al cargar datos en {}", getClass().getSimpleName(), e);
                Platform.runLater(() -> {
                    if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
                    Scene scene = rootPane != null ? rootPane.getScene() : null;
                    if (scene != null) NotificacionUtil.error(scene, getLoadErrorMessage());
                });
            }
        });
    }

    @FXML protected void onRefresh() { loadData(); }

    /** The folio chosen in Ctrl+K: the screen opens on it, and its detail once the data is in
     *  (14-dic-2026: choosing a resguardo there only brought the whole list). */
    private String pedido;
    private boolean porAbrir;

    private void abrirElPedido() {
        if (!porAbrir) return;
        porAbrir = false;
        // A cancelled one is in its own tab, not in the one the screen opens on.
        if (tabs != null && table.getItems().isEmpty()) {
            restaurando = true;   // the tab it opens on isn't one the user chose
            try {
                for (String clave : cumplePestana.keySet()) {
                    tabs.elegir(clave);
                    alCambiarPestana(clave);
                    if (!table.getItems().isEmpty()) break;
                }
            } finally {
                restaurando = false;
            }
        }
        if (table.getItems().size() != 1) return;
        T suyo = table.getItems().get(0);
        table.getSelectionModel().select(suyo);
        Platform.runLater(() -> abrirDetalle(suyo));
    }

    /** The detail of one, for the screens that Ctrl+K opens on it. */
    protected void abrirDetalle(T item) { }

    @FXML
    protected void onExportarPdf() {
        T sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) return;
        exportarPdfAsync(sel, rootPane.getScene());
    }

    protected void exportarPdfAsync(T item, Scene scene) {
        DialogUtil.runAsync(
            () -> doExportPdf(item),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.error(scene, "No se pudo generar el PDF")
        );
    }

    @FXML
    protected void onExportarPdfLote() {
        List<T> sel = new ArrayList<>(table.getSelectionModel().getSelectedItems());
        if (sel.size() < 2) { onExportarPdf(); return; }
        Scene scene = rootPane != null ? rootPane.getScene() : null;
        if (scene == null) return;
        DialogUtil.runAsync(
            () -> exportarLoteZip(sel),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e  -> NotificacionUtil.error(scene, "No se pudo exportar el lote")
        );
    }

    private File exportarLoteZip(List<T> items) throws Exception {
        File zip = File.createTempFile("sibim_lote_", ".zip");
        try (ZipOutputStream zos =
                new ZipOutputStream(new FileOutputStream(zip))) {
            int n = 0;
            for (T item : items) {
                try {
                    File pdf = doExportPdf(item);
                    if (pdf == null) continue;
                    String entryName = pdf.getName().isEmpty()
                        ? "documento_" + (++n) + ".pdf" : pdf.getName();
                    zos.putNextEntry(new ZipEntry(entryName));
                    Files.copy(pdf.toPath(), zos);
                    zos.closeEntry();
                } catch (Exception ignored) { /* skip failed item */ }
            }
        }
        return zip;
    }

    protected void addLoteExportItem(ContextMenu cm) {
        MenuItem mi = new MenuItem("Exportar selección como ZIP");
        mi.setGraphic(new FontIcon("mdi2a-archive-arrow-down-outline"));
        mi.setOnAction(e -> onExportarPdfLote());
        mi.disableProperty().bind(
            Bindings.size(
                table.getSelectionModel().getSelectedItems()).lessThan(2));
        if (!cm.getItems().isEmpty()) cm.getItems().add(new SeparatorMenuItem());
        cm.getItems().add(mi);
    }

    // ── Sort persistence ──────────────────────────────────────────────────────

    protected void setupSortPersistence() {
        Preferences p = getFilterPrefsNode();
        String savedText = p.get("sortCol", "");
        String savedDir  = p.get("sortDir", "");
        if (!savedText.isBlank()) {
            table.getColumns().stream()
                .filter(c -> savedText.equals(c.getText()))
                .findFirst()
                .ifPresent(col -> {
                    col.setSortType(TableColumn.SortType.DESCENDING.name().equals(savedDir)
                        ? TableColumn.SortType.DESCENDING : TableColumn.SortType.ASCENDING);
                    table.getSortOrder().setAll(col);
                });
        }
        table.getSortOrder().addListener(
            (ListChangeListener<TableColumn<T, ?>>) change -> {
                if (table.getSortOrder().isEmpty()) {
                    p.remove("sortCol"); p.remove("sortDir");
                } else {
                    TableColumn<T, ?> col = table.getSortOrder().get(0);
                    p.put("sortCol", col.getText() != null ? col.getText() : "");
                    p.put("sortDir", col.getSortType().name());
                }
            });
    }

    // ── The table's ⋮ ──────────────────────────────────────────────────────

    /** The columns to show and «Restaurar columnas» in the table's ⋮ (3-dic-2026, «A», as
     *  Movimientos and Resguardos): they were a «Columnas» button at the end of the filter
     *  row. Every column but the first may be hidden. Needs {@code tableMenuButtonVisible}. */
    protected void setupColumnVisibilityButton() {
        List<TableColumn<T, ?>> opcionales = table.getColumns().stream()
            .filter(c -> c.getText() != null && !c.getText().isBlank())
            .skip(1)
            .toList();
        Runnable restaurar = DialogUtil.captureColumnReset(table, null);
        com.sibim.util.MenuDeLaTabla.instalar(table, List.of(), opcionales, restaurar,
            "Columnas que se ven y Restaurar columnas");
    }

    // ── Filter infrastructure ─────────────────────────────────────────────────

    protected Preferences getFilterPrefsNode() {
        String name = getClass().getSimpleName().toLowerCase().replace("controller", "");
        return Preferences.userRoot().node("sibim/filters/" + name);
    }

    /** The filters in one row after the search (3-dic-2026, «A», as Movimientos): the área
     *  when the screen has it, the periodo, then {@code despues} («Vista Kanban», «Ver
     *  cancelados»). «Entre fechas…» opens «Entre … y …» in {@link #fechasBox}. Before:
     *  «Desde / Hasta», a lone ⊗, «Exportar» and «Columnas» in the same row cut the search.
     *  @param porLaFecha the periodo's tooltip («Por la fecha del préstamo») */
    protected void setupFiltros(String porLaFecha, javafx.scene.Node... despues) {
        dpDesde = new DatePicker(); dpDesde.setPromptText("Desde"); dpDesde.setPrefWidth(150);
        dpDesde.setConverter(FormatUtils.datePickerConverter());
        dpHasta = new DatePicker(); dpHasta.setPromptText("Hasta"); dpHasta.setPrefWidth(150);
        dpHasta.setConverter(FormatUtils.datePickerConverter());
        dpDesde.valueProperty().addListener((o, a, b) -> { if (!poniendoFechas) applyFilter(); });
        dpHasta.valueProperty().addListener((o, a, b) -> { if (!poniendoFechas) applyFilter(); });
        if (fechasBox != null) fechasBox.getChildren().setAll(new Label("Entre"), dpDesde, new Label("y"), dpHasta);

        periodoFilter = new ComboBox<>();
        periodoFilter.getItems().setAll(MovimientosController.TODO_EL_HISTORIAL, MovimientosController.HOY,
            MovimientosController.SIETE_DIAS, MovimientosController.ESTE_MES, MovimientosController.ENTRE_FECHAS);
        periodoFilter.setValue(MovimientosController.TODO_EL_HISTORIAL);
        periodoFilter.setPrefWidth(170);
        periodoFilter.setMinWidth(Region.USE_PREF_SIZE);
        periodoFilter.setTooltip(new Tooltip(porLaFecha));
        periodoFilter.valueProperty().addListener((o, a, b) -> elegirPeriodo(b));

        if (filterBar == null) return;
        if (filtraPorArea()) {
            ComboBox<String> area = filtroDeArea();
            area.setPrefWidth(200);
            area.setMinWidth(Region.USE_PREF_SIZE);
            filterBar.getChildren().add(area);
            com.sibim.util.ConIconos.campo(area, "mdi2o-office-building-outline");
        }
        filterBar.getChildren().add(periodoFilter);
        com.sibim.util.ConIconos.campo(periodoFilter, "mdi2c-calendar-range");
        com.sibim.util.ConIconos.campo(searchField, "mdi2m-magnify");
        for (javafx.scene.Node n : despues) {
            if (n == null) continue;
            if (n.getParent() instanceof javafx.scene.layout.Pane p) p.getChildren().remove(n);
            filterBar.getChildren().add(n);
        }
    }

    /** «Hoy», «Últimos 7 días» and «Este mes» put their dates; «Entre fechas…» shows the two
     *  to write in a second row. */
    private void elegirPeriodo(String periodo) {
        boolean entre = MovimientosController.ENTRE_FECHAS.equals(periodo);
        if (fechasBox != null) { fechasBox.setVisible(entre); fechasBox.setManaged(entre); }
        LocalDate[] f = MovimientosController.fechasDe(periodo, LocalDate.now());
        if (f != null) {
            poniendoFechas = true;
            try {
                dpDesde.setValue(f[0]);
                dpHasta.setValue(f[1]);
            } finally {
                poniendoFechas = false;
            }
        }
        if (restaurando) return;
        getFilterPrefsNode().put("periodo", periodo == null ? "" : periodo);
        applyFilter();
        if (entre) Platform.runLater(dpDesde::requestFocus);
    }

    /** While the saved filters are put back: applyFilter shouldn't save them half done. */
    protected boolean restaurandoFiltros() { return restaurando; }

    protected void doListExport(ListExporter fn, String errMsg) {
        Scene scene = filterBar != null ? filterBar.getScene()
            : rootPane != null ? rootPane.getScene() : null;
        DialogUtil.runAsync(fn::export,
            file -> DialogUtil.showExportResultDialog(scene, file),
            ex   -> NotificacionUtil.error(scene, errMsg));
    }

    protected void setupSearchListener() {
        if (searchField == null) return;
        String key = "sibim/search-history/"
            + getClass().getSimpleName().toLowerCase().replace("controller", "");
        SearchUtils.setupSearchHistory(key, searchField, this::applyFilter);
        SearchUtils.debounce(searchField, 260, q -> {
            if (pedido == null || !pedido.equals(q)) getFilterPrefsNode().put("search", q != null ? q : "");
            applyFilter();
        });
        searchField.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                if (searchField.getText() != null && !searchField.getText().isBlank()) {
                    searchField.clear();
                } else {
                    table.requestFocus();
                    table.getSelectionModel().clearSelection();
                }
                ev.consume();
            }
        });
    }

    protected void restoreFilterPrefs() {
        pedido = com.sibim.session.NavigationContext.consumePendingBusqueda();
        if (pedido != null && searchField != null) {
            // Only that one: the filters left from last time would hide it, and stay for next time.
            searchField.setText(pedido);
            porAbrir = true;
            applyFilter();
            return;
        }
        restaurando = true;
        poniendoFechas = true;
        Preferences p = getFilterPrefsNode();
        try {
            String savedSearch = p.get("search", "");
            if (!savedSearch.isBlank() && searchField != null) searchField.setText(savedSearch);
            String savedDesde = p.get("desde", "");
            if (!savedDesde.isBlank() && dpDesde != null) {
                try { dpDesde.setValue(LocalDate.parse(savedDesde)); } catch (Exception ignored) {}
            }
            String savedHasta = p.get("hasta", "");
            if (!savedHasta.isBlank() && dpHasta != null) {
                try { dpHasta.setValue(LocalDate.parse(savedHasta)); } catch (Exception ignored) {}
            }
            ComboBox<String> estado = filtroDeEstado();
            if (estado != null && estado.getItems().contains(p.get("estado", ""))) estado.setValue(p.get("estado", ""));
            String guardada = p.get("pestana", null);
            if (tabs != null && estado == null && guardada != null && cumplePestana.containsKey(guardada))
                tabs.elegir(guardada);
        } finally {
            poniendoFechas = false;
        }
        try {
            if (periodoFilter != null) {
                // Only «Entre fechas…» keeps the dates it had; the others count again from today.
                String periodo = p.get("periodo", "");
                if (periodo.isBlank() && (dpDesde.getValue() != null || dpHasta.getValue() != null))
                    periodo = MovimientosController.ENTRE_FECHAS;
                if (!periodoFilter.getItems().contains(periodo)) periodo = MovimientosController.TODO_EL_HISTORIAL;
                periodoFilter.setValue(periodo);
                elegirPeriodo(periodo);
            }
        } finally {
            restaurando = false;
        }
        applyFilter();
    }

    /** The screen's estado list, if it has one (Préstamos, Comodatos): restoreFilterPrefs puts
     *  back what was picked, together with the rest, before anything is saved over it. */
    protected ComboBox<String> filtroDeEstado() { return null; }

    static final String TODOS_LOS_ESTADOS = "Todos los estados";

    protected void saveFilterPrefs(String q, LocalDate desde, LocalDate hasta) {
        if (pedido != null && pedido.equals(q)) return;   // not a search of the user's to come back to
        if (restaurando) return;   // half put back: the search would be saved empty
        Preferences p = getFilterPrefsNode();
        p.put("search", q     != null ? q               : "");
        p.put("desde",  desde != null ? desde.toString() : "");
        p.put("hasta",  hasta != null ? hasta.toString() : "");
    }

    protected void saveFilterPrefs(String q, String estado,
                                    LocalDate desde, LocalDate hasta) {
        if (pedido != null && pedido.equals(q)) return;
        if (restaurando) return;
        Preferences p = getFilterPrefsNode();
        p.put("search", q      != null ? q               : "");
        p.put("estado", estado != null ? estado           : TODOS_LOS_ESTADOS);
        p.put("desde",  desde  != null ? desde.toString() : "");
        p.put("hasta",  hasta  != null ? hasta.toString() : "");
    }

}
