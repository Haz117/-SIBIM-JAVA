package com.sibim.controller;

import com.sibim.controller.dialogs.ProductoDetailDialog;
import com.sibim.model.Producto;
import com.sibim.service.MovimientoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppExecutor;
import com.sibim.util.BarraAvance;
import com.sibim.util.CeldaDosLineas;
import com.sibim.util.DialogUtil;
import com.sibim.util.EmptyStateUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.SearchUtils;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.util.Duration;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.prefs.Preferences;

/** Fleet-wide view of asset depreciation — complements the per-asset panel
 *  in {@link ProductosController}'s detail dialog with a summary of the
 *  whole active inventory: totals, a trend chart of projected book value,
 *  and a sortable table. Read-only — editing depreciation data still
 *  happens on the Productos screen. */
public class DepreciacionController {

    private static final Logger log = LoggerFactory.getLogger(DepreciacionController.class);
    private static final Preferences STICKY =
        Preferences.userRoot().node("sibim/filters/depreciacion");

    /** Horizon (years) for the projected value trend chart. */
    private static final int HORIZONTE_ANIOS = 10;

    private final ProductoService productoService = new ProductoService();
    private final ReporteService reporteService = new ReporteService();
    private final MovimientoService movimientoService = new MovimientoService();

    /** Bienes con datos de depreciación completos (sin filtro de búsqueda/área).
     *  Se usa para el chart y los stat cards. Los exports usan table.getItems()
     *  para respetar el filtro activo. */
    private List<Producto> conDepreciacion = List.of();
    private Timeline skeletonPulse;

    @FXML private ProgressIndicator spinner;
    @FXML private VBox statCardCompra;
    @FXML private VBox statCardActual;
    @FXML private VBox statCardPct;
    @FXML private VBox statCardTotalmente;
    @FXML private Label lblStatCompra;
    @FXML private Label lblStatActual;
    @FXML private Label lblCompraHint;
    @FXML private Label lblStatPct;
    @FXML private Label lblStatSinDatos;
    @FXML private Label lblStatTotalmente;
    @FXML private Label helpConcepto;
    @FXML private Label helpValorCompra;
    @FXML private Label helpValorActual;
    @FXML private Label helpPct;
    @FXML private Label helpTotalmente;
    @FXML private VBox resumenBox;
    @FXML private Button btnToggleResumen;
    @FXML private Label helpResumen;
    @FXML private LineChart<String, Number> chartTendencia;
    @FXML private Label lblTotalFiltrado;
    @FXML private TextField searchField;
    @FXML private Button btnClearSearch;
    @FXML private ComboBox<String> areaFilter;
    @FXML private Button btnClearFilters;
    @FXML private HBox chipRow;
    @FXML private Label lblPlaceholderMsg;
    @FXML private Label lblPlaceholderHint;
    @FXML private TableView<Producto> table;
    @FXML private HBox seccionTabla;
    @FXML private HBox barraFiltros;
    @FXML private TableColumn<Producto, String> colNombre;
    @FXML private TableColumn<Producto, LocalDate> colVidaUtil;
    @FXML private TableColumn<Producto, BigDecimal> colValorCompra;
    @FXML private TableColumn<Producto, BigDecimal> colValorActual;
    @FXML private TableColumn<Producto, Integer> colDepBar;
    @FXML private TableColumn<Producto, LocalDate> colFechaTotal;

    @FXML private VBox  rangoBox;
    @FXML private Label lblRangoTotal;
    @FXML private javafx.scene.control.MenuButton btnExportar;
    @FXML private Button btnExportFichas;

    /** true mientras la tarjeta "Totalmente depreciados" está activa como filtro. */
    private boolean filtroSoloTotalmente = false;

    @FXML
    private void initialize() {
        setupTable();
        setupFiltros();
        if (btnToggleResumen != null && resumenBox != null)
            DialogUtil.makeCollapsible("depreciacion.resumen.colapsado", btnToggleResumen, resumenBox,
                "Mostrar resumen", "Ocultar resumen");
        loadData();
        AnimationUtils.staggeredFadeInUp(
            List.of(statCardCompra, statCardActual, statCardPct, statCardTotalmente), 300, 55);
        javafx.application.Platform.runLater(() -> { if (searchField != null) searchField.requestFocus(); });
        if (helpConcepto     != null) DialogUtil.enableClickToShowTooltip(helpConcepto);
        if (helpValorCompra  != null) DialogUtil.enableClickToShowTooltip(helpValorCompra);
        if (helpValorActual  != null) DialogUtil.enableClickToShowTooltip(helpValorActual);
        if (helpPct          != null) DialogUtil.enableClickToShowTooltip(helpPct);
        if (helpTotalmente   != null) DialogUtil.enableClickToShowTooltip(helpTotalmente);
        if (helpResumen      != null) DialogUtil.enableClickToShowTooltip(helpResumen);
    }

    private void setupFiltros() {
        // Restore sticky search
        if (searchField != null) {
            String saved = STICKY.get("search", "");
            if (!saved.isBlank()) searchField.setText(saved);
        }

        if (btnClearSearch != null) {
            searchField.textProperty().addListener((obs, o, n) -> btnClearSearch.setVisible(!n.isBlank()));
            btnClearSearch.setOnAction(e -> { searchField.clear(); searchField.requestFocus(); });
        }
        SearchUtils.setupSearchHistory("sibim/search-history/depreciacion", searchField, () -> aplicarFiltro());
        SearchUtils.debounce(searchField, 250, q -> {
            STICKY.put("search", q != null ? q : "");
            aplicarFiltro();
        });

        com.sibim.util.ConIconos.campo(searchField, "mdi2m-magnify");
        com.sibim.util.ConIconos.campo(areaFilter, "mdi2o-office-building-outline");
        FiltroArea.conIconos(areaFilter);
        com.sibim.util.FiltroEscribible.instalar(areaFilter, "Todas las áreas");
        areaFilter.valueProperty().addListener((obs, o, n) -> {
            STICKY.put("area", n != null ? n : "");
            aplicarFiltro();
        });
    }

    private void setupTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(EmptyStateUtil.build(
            "mdi2c-chart-line",
            "No hay bienes depreciables registrados",
            "Registra bienes con valor y vida útil en la sección Bienes"));

        // 3-dic-2026 («A»): ten columns of one line cut the name, the category and the área at
        // 1366 px («ADAPTADOR MONTURA…», «Comunicación S…») with room to spare in the amounts.
        // Now five of two lines, as Movimientos and Resguardos: the bien with «category · área»
        // below, the vida útil with what is left of it, the costo with the day it was bought.
        // 4-dic-2026, as in Bienes: the icon of its categoría in its color (its name on hover)
        // and its área after a building; the vida útil after an hourglass; the day it was bought
        // after a calendar; a drawing in each title.
        colNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        CeldaDosLineas.instalar(colNombre, DepreciacionController::bien, true);

        // Sorted by when it is used up: the ones about to end first.
        colVidaUtil.setCellValueFactory(c -> new SimpleObjectProperty<>(fechaDepreciacionTotal(c.getValue())));
        colVidaUtil.setComparator(java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()));
        CeldaDosLineas.instalar(colVidaUtil, p -> vidaUtil(p, LocalDate.now()).conIconoAbajo("mdi2t-timer-sand"), false);

        colValorCompra.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getValorTotal()));
        colValorCompra.setComparator(java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()));
        CeldaDosLineas.instalar(colValorCompra, p -> CeldaDosLineas.Lineas.de(
            FormatUtils.formatCurrency(p.getValorTotal()),
            p.getFechaAdquisicion() == null ? null : ResguardosController.fechaCorta(p.getFechaAdquisicion()))
            .conIconoAbajo("mdi2c-calendar-outline"),
            false, true);

        colValorActual.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getValorDepreciadoTotal()));
        colValorActual.setComparator(java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()));
        CeldaDosLineas.instalar(colValorActual, p -> CeldaDosLineas.Lineas.de(
            FormatUtils.formatCurrency(p.getValorDepreciadoTotal()), null), false, true);

        colDepBar.setCellValueFactory(c ->
            new SimpleIntegerProperty(
                c.getValue().getPorcentajeDepreciado() != null
                    ? c.getValue().getPorcentajeDepreciado() : 0).asObject());
        // One guinda bar, as Categorías; the color of the semáforo was in three places at once.
        colDepBar.setCellFactory(col -> new TableCell<>() {
            private final BarraAvance barra = new BarraAvance(0);
            private final Label cuanto = new Label();
            private final HBox caja = new HBox(8, barra, cuanto);
            {
                barra.getStyleClass().add("cat-barra");
                barra.setMinWidth(30);
                barra.setPrefWidth(120);
                barra.setMaxWidth(120);
                HBox.setHgrow(barra, javafx.scene.layout.Priority.ALWAYS);
                cuanto.getStyleClass().add("depr-bar-texto");
                cuanto.setMinWidth(42);
                cuanto.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
                caja.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                caja.setMinWidth(0);
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            }
            @Override protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); setAccessibleText(null); return; }
                int pct = item;
                barra.setAvance(pct <= 0 ? 0 : Math.max(0.03, Math.min(pct / 100.0, 1.0)));
                cuanto.setText(pct + " %");
                setAccessibleText(pct + " % depreciado");
                setGraphic(caja);
            }
        });

        colFechaTotal.setCellValueFactory(c -> new SimpleObjectProperty<>(fechaDepreciacionTotal(c.getValue())));
        colFechaTotal.setComparator(java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()));
        colFechaTotal.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(LocalDate f, boolean empty) {
                super.updateItem(f, empty);
                setText(empty ? null : f == null ? "—" : ResguardosController.fechaCorta(f));
            }
        });
        com.sibim.util.ConIconos.titulo(colNombre, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colVidaUtil, "mdi2t-timer-sand");
        com.sibim.util.ConIconos.titulo(colValorCompra, "mdi2c-currency-usd");
        com.sibim.util.ConIconos.titulo(colValorActual, "mdi2c-cash");
        com.sibim.util.ConIconos.titulo(colDepBar, "mdi2c-chart-line");
        com.sibim.util.ConIconos.titulo(colFechaTotal, "mdi2c-calendar-check-outline");
        com.sibim.util.ColumnasLegibles.fijas(colVidaUtil, colValorCompra, colValorActual, colDepBar, colFechaTotal);
        com.sibim.util.ColumnasLegibles.crecen(colNombre);
        com.sibim.util.MenuDeLaTabla.instalar(table, List.of(),
            List.of(colVidaUtil, colValorCompra, colValorActual, colDepBar, colFechaTotal),
            DialogUtil.captureColumnReset(table, null), "Columnas que se ven y Restaurar columnas");
        llenarLaVentana();

        colDepBar.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().setAll(List.<TableColumn<Producto, ?>>of(colDepBar));

        skeletonPulse = AnimationUtils.buildSkeletonPlaceholder(table);

        table.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 && table.getSelectionModel().getSelectedItem() != null)
                showDetalle(table.getSelectionModel().getSelectedItem());
        });
        table.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                table.getSelectionModel().clearSelection(); ev.consume();
            } else if (ev.getCode() == KeyCode.ENTER) {
                Producto sel = table.getSelectionModel().getSelectedItem();
                if (sel != null) { showDetalle(sel); ev.consume(); }
            } else if (ev.getCode() == KeyCode.F && ev.isControlDown()) {
                if (searchField != null) { searchField.requestFocus(); searchField.selectAll(); }
                ev.consume();
            }
        });

        ContextMenu cm = new ContextMenu();
        MenuItem cmDetalle = new MenuItem("Ver detalle");
        cmDetalle.setGraphic(new FontIcon("mdi2e-eye-outline"));
        cmDetalle.setOnAction(e -> {
            Producto sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) showDetalle(sel);
        });
        MenuItem cmFicha = new MenuItem("Imprimir ficha técnica");
        cmFicha.setGraphic(new FontIcon("mdi2f-file-document-outline"));
        cmFicha.setOnAction(e -> {
            Producto sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) return;
            DialogUtil.runAsyncWithProgress(table.getScene(), "Generando ficha técnica…",
                () -> {
                    var movs = movimientoService.getByProducto(sel.getId());
                    return reporteService.exportFichaTecnica(sel, movs);
                },
                file -> DialogUtil.showExportResultDialog(table.getScene(), file),
                ex -> NotificacionUtil.error(table.getScene(), "No se pudo generar la ficha técnica")
            );
        });
        cm.getItems().addAll(cmDetalle, new SeparatorMenuItem(), cmFicha);
        table.setContextMenu(cm);
    }

    private void showDetalle(Producto p) {
        ProductoDetailDialog.show(p, table.getScene(), movimientoService, log);
    }

    /** The bien: the icon of its categoría in its color (its name on hover), its name, and below
     *  its área after a building (4-dic-2026; it was «Cómputo · Dirección de Cultura»). */
    static CeldaDosLineas.Lineas bien(Producto p) {
        return CeldaDosLineas.Lineas.de(p.getNombre(), p.getArea() == null || p.getArea().isBlank() ? null : p.getArea().trim())
            .conCategoria(p.getCategoriaNombre(), p.getCategoriaColor())
            .conIconoAbajo("mdi2o-office-building-outline");
    }

    /** «3 años» and below what is left: «le quedan 2 años», «le queda 1 mes», «la cumple este
     *  mes», or «cumplida en feb 2024» in a lighter gray (3-dic-2026: «Le quedan» was a column
     *  of its own in three colors). */
    static CeldaDosLineas.Lineas vidaUtil(Producto p, LocalDate hoy) {
        String vida = anios(p.getVidaUtilAnios());
        LocalDate fin = fechaDepreciacionTotal(p);
        if (fin == null) return CeldaDosLineas.Lineas.de(vida, null);
        if (!fin.isAfter(hoy))
            return CeldaDosLineas.Lineas.de(vida, "cumplida en " + mesYAnio(fin)).marcada(CeldaDosLineas.GRIS);
        long meses = ChronoUnit.MONTHS.between(hoy, fin);
        String queda = meses == 0 ? "la cumple este mes"
            : meses < 12 ? (meses == 1 ? "le queda 1 mes" : "le quedan " + meses + " meses")
            : (meses < 24 ? "le queda 1 año" : "le quedan " + (meses / 12) + " años");
        return CeldaDosLineas.Lineas.de(vida, queda);
    }

    /** «feb 2024». */
    static String mesYAnio(LocalDate f) {
        String dia = ResguardosController.fechaCorta(f);
        return dia.substring(dia.indexOf(' ') + 1);
    }

    /** As tall as what is left of the window under «Detalle por bien» and the filters: scrolled
     *  down, the table fills it instead of seven rows, and the wheel moves the page first and then
     *  the rows (3-dic-2026: one had to scroll the page and then the table). */
    private void llenarLaVentana() {
        table.sceneProperty().addListener((o, antes, escena) -> {
            if (escena == null) return;
            javafx.scene.Node n = table.getParent();
            while (n != null && !(n instanceof ScrollPane)) n = n.getParent();
            if (!(n instanceof ScrollPane pagina)) return;
            Runnable medir = () -> {
                double arriba = 0;
                for (javafx.scene.Node x : new javafx.scene.Node[]{seccionTabla, barraFiltros, chipRow})
                    if (x != null && x.isManaged()) arriba += x.getLayoutBounds().getHeight() + 20;
                // 20 of the page's bottom padding and 12 of air above «Detalle por bien».
                double alto = Math.max(300, pagina.getViewportBounds().getHeight() - arriba - 20 - 12);
                if (Math.abs(table.getPrefHeight() - alto) > 0.5) table.setPrefHeight(alto);
            };
            pagina.viewportBoundsProperty().addListener((oo, a, b) -> medir.run());
            for (javafx.scene.Node x : new javafx.scene.Node[]{seccionTabla, barraFiltros, chipRow})
                if (x != null) {
                    x.layoutBoundsProperty().addListener((oo, a, b) -> medir.run());
                    x.managedProperty().addListener((oo, a, b) -> medir.run());
                }
            medir.run();
            table.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
                double dy = e.getDeltaY();
                double sobra = pagina.getContent().getLayoutBounds().getHeight() - pagina.getViewportBounds().getHeight();
                if (dy == 0 || sobra <= 0) return;
                boolean bajando = dy < 0;
                boolean filasArriba = !(table.lookup(".virtual-flow") instanceof javafx.scene.control.skin.VirtualFlow<?> flujo)
                    || flujo.getPosition() <= 0;
                boolean paginaAbajo = pagina.getVvalue() >= pagina.getVmax() - 1e-6;
                boolean paginaArriba = pagina.getVvalue() <= pagina.getVmin() + 1e-6;
                if ((bajando && !paginaAbajo) || (!bajando && filasArriba && !paginaArriba)) {
                    double rango = pagina.getVmax() - pagina.getVmin();
                    pagina.setVvalue(Math.max(pagina.getVmin(), Math.min(pagina.getVmax(),
                        pagina.getVvalue() - dy / sobra * rango)));
                    e.consume();
                }
            });
        });
    }

    /** «1 año», «3 años» (19-nov-2026: it said «1 años»). */
    static String anios(Integer n) {
        if (n == null) return "—";
        return FormatUtils.plural(n, "año", "años");
    }

    /** Fecha en la que el bien llega a su valor residual (fin de su vida útil). */
    private static LocalDate fechaDepreciacionTotal(Producto p) {
        if (p.getFechaAdquisicion() == null || p.getVidaUtilAnios() == null || p.getVidaUtilAnios() <= 0)
            return null;
        return p.getFechaAdquisicion().plusYears(p.getVidaUtilAnios());
    }

    @FXML
    private void onRefresh() {
        loadData();
    }

    @FXML
    private void onFiltrarTotalmenteDepreciados() {
        filtroSoloTotalmente = !filtroSoloTotalmente;
        if (statCardTotalmente != null)
            statCardTotalmente.pseudoClassStateChanged(
                javafx.css.PseudoClass.getPseudoClass("selected"), filtroSoloTotalmente);
        aplicarFiltro();
    }

    @FXML
    private void onClearFiltros() {
        searchField.clear();
        areaFilter.setValue(null);
        STICKY.put("search", ""); STICKY.put("area", "");
        if (filtroSoloTotalmente) onFiltrarTotalmenteDepreciados();
        else aplicarFiltro();
    }

    private void aplicarFiltro() {
        String q = searchField.getText() == null ? "" : searchField.getText().toLowerCase();
        String area = areaFilter.getValue();
        List<Producto> mostrar = conDepreciacion.stream()
            .filter(p -> !filtroSoloTotalmente
                || (p.getPorcentajeDepreciado() != null && p.getPorcentajeDepreciado() >= 100))
            .filter(p -> area == null || area.equals(p.getArea()))
            .filter(p -> q.isBlank()
                || p.getNombre().toLowerCase().contains(q)
                || (p.getCategoriaNombre() != null && p.getCategoriaNombre().toLowerCase().contains(q))
                || (p.getArea() != null && p.getArea().toLowerCase().contains(q)))
            .toList();
        table.setItems(FXCollections.observableArrayList(mostrar));
        AnimationUtils.staggerTableRows(table);
        if (lblTotalFiltrado != null)
            lblTotalFiltrado.setText(FormatUtils.plural(mostrar.size(), "bien", "bienes"));
        // The table's placeholder is generic "no data at all" text — without
        // this, filtering (search/área/tarjeta) down to zero results looks
        // identical to a genuinely empty inventory, which is misleading:
        // the chart above still shows real data while the table implies
        // there's none whatsoever.
        if (lblPlaceholderMsg != null && lblPlaceholderHint != null) {
            boolean filtroActivo = filtroSoloTotalmente || area != null || !q.isBlank();
            if (mostrar.isEmpty() && filtroActivo && !conDepreciacion.isEmpty()) {
                lblPlaceholderMsg.setText("Ningún bien coincide con el filtro actual");
                lblPlaceholderHint.setText("Prueba con \"Limpiar filtros\" arriba de la tabla");
            } else {
                lblPlaceholderMsg.setText("No hay bienes con datos de depreciación");
                lblPlaceholderHint.setText("Captura fecha de adquisición y vida útil al editar un bien");
            }
        }
        updateChips(q, area);
        boolean noData = mostrar.isEmpty();
        if (btnExportar != null) btnExportar.setDisable(noData);
        if (btnExportFichas != null) btnExportFichas.setDisable(noData);
    }

    private void updateChips(String q, String area) {
        if (chipRow == null) return;
        chipRow.getChildren().clear();
        boolean any = false;

        if (!q.isBlank()) {
            chipRow.getChildren().add(makeChip("Búsqueda: \"" + q + "\"", () -> {
                searchField.clear(); searchField.requestFocus();
            }));
            any = true;
        }
        if (area != null) {
            chipRow.getChildren().add(makeChip("Área: " + area, () -> areaFilter.setValue(null)));
            any = true;
        }
        if (filtroSoloTotalmente) {
            chipRow.getChildren().add(makeChip("Solo totalmente depreciados", this::onFiltrarTotalmenteDepreciados));
            any = true;
        }
        chipRow.setVisible(any);
        chipRow.setManaged(any);
    }

    private javafx.scene.layout.HBox makeChip(String texto, Runnable onClose) {
        Label lbl = new Label(texto);
        lbl.getStyleClass().add("filter-chip-label");
        Button btn = new Button("×");
        btn.getStyleClass().add("filter-chip-close");
        btn.setOnAction(e -> onClose.run());
        javafx.scene.layout.HBox chip = new javafx.scene.layout.HBox(5, lbl, btn);
        chip.getStyleClass().add("filter-chip-active");
        chip.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return chip;
    }

    @FXML
    private void onExportarPdf() {
        List<Producto> vista = new ArrayList<>(table.getItems());
        if (vista.isEmpty()) { NotificacionUtil.advertencia(table.getScene(), "No hay bienes visibles para exportar"); return; }
        exportar(() -> reporteService.exportDepreciacionPdf(vista));
    }

    @FXML
    private void onExportarExcel() {
        List<Producto> vista = new ArrayList<>(table.getItems());
        if (vista.isEmpty()) { NotificacionUtil.advertencia(table.getScene(), "No hay bienes visibles para exportar"); return; }
        exportar(() -> reporteService.exportDepreciacionExcel(vista));
    }

    @FXML
    private void onExportarCsv() {
        List<Producto> vista = new ArrayList<>(table.getItems());
        if (vista.isEmpty()) { NotificacionUtil.advertencia(table.getScene(), "No hay bienes visibles para exportar"); return; }
        exportar(() -> reporteService.exportDepreciacionCsv(vista));
    }

    @FXML
    private void onExportarFichas() {
        List<Producto> lista = new ArrayList<>(table.getItems());
        if (lista.isEmpty()) {
            NotificacionUtil.advertencia(table.getScene(), "No hay bienes visibles para generar fichas");
            return;
        }
        if (lista.size() > 100) {
            NotificacionUtil.advertencia(table.getScene(),
                "Hay " + lista.size() + " bienes — filtra primero para reducir el lote (máx. 100 por exportación)");
            return;
        }
        DialogUtil.runAsyncWithProgress(table.getScene(),
            "Generando " + FormatUtils.plural(lista.size(), "ficha", "fichas") + "…",
            () -> reporteService.exportFichasTecnicasMasivas(lista, movimientoService),
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            ex -> {
                log.error("Error al exportar fichas masivas", ex);
                NotificacionUtil.error(table.getScene(), "No se pudieron generar las fichas técnicas");
            });
    }

    private void exportar(Callable<File> task) {
        DialogUtil.runAsyncWithProgress(table.getScene(), "Generando reporte…",
            task,
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            e -> {
                log.error("No se pudo exportar la depreciación", e);
                if (table.getScene() != null)
                    NotificacionUtil.errorConAccion(table.getScene(),
                        "Error al generar el reporte", "Reintentar", () -> exportar(task));
            });
    }

    private void stopSkeleton() {
        if (skeletonPulse != null) { skeletonPulse.stop(); skeletonPulse = null; }
        FontIcon icon = new FontIcon("mdi2c-chart-line");
        icon.setIconSize(44);
        icon.getStyleClass().add("empty-icon-lg");
        javafx.scene.layout.VBox emptyState = new javafx.scene.layout.VBox(12,
            icon, lblPlaceholderMsg, lblPlaceholderHint);
        emptyState.setAlignment(javafx.geometry.Pos.CENTER);
        emptyState.getStyleClass().add("empty-state-pane");
        table.setPlaceholder(emptyState);
    }

    private void loadData() {
        if (spinner != null) { spinner.setVisible(true); spinner.setManaged(true); }
        Task<List<Producto>> task = new Task<>() {
            @Override protected List<Producto> call() throws Exception {
                return productoService.getAll();
            }
            @Override protected void succeeded() {
                stopSkeleton();
                conDepreciacion = getValue().stream()
                    .filter(p -> p.getValorDepreciado() != null)
                    .toList();
                int sinDatos = getValue().size() - conDepreciacion.size();
                sinDatosLista = getValue().stream().filter(p -> p.getValorDepreciado() == null && p.getFechaBaja() == null).toList();
                updateStats(conDepreciacion, sinDatos);
                updateChart(conDepreciacion);
                String areaPrevia = areaFilter.getValue() != null
                    ? areaFilter.getValue()
                    : STICKY.get("area", "");
                var areas = new TreeSet<String>();
                for (Producto p : conDepreciacion) if (p.getArea() != null) areas.add(p.getArea());
                com.sibim.util.FiltroEscribible.opciones(areaFilter, new ArrayList<>(areas));
                areaFilter.setValue(!areaPrevia.isBlank() && areas.contains(areaPrevia) ? areaPrevia : null);
                aplicarFiltro();
                if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
            }
            @Override protected void failed() {
                stopSkeleton();
                if (spinner != null) { spinner.setVisible(false); spinner.setManaged(false); }
                log.error("No se pudo cargar la depreciación", getException());
                if (table.getScene() != null)
                    NotificacionUtil.errorConAccion(table.getScene(), "No se pudo cargar la depreciación", "Reintentar", DepreciacionController.this::loadData);
            }
        };
        AppExecutor.submit(task);
    }

    private void updateStats(List<Producto> bienes, int sinDatos) {
        BigDecimal totalCompra = bienes.stream()
            .map(Producto::getValorTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalActual = bienes.stream()
            .map(Producto::getValorDepreciadoTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        int pctPromedio = bienes.isEmpty() ? 0 : bienes.stream()
            .mapToInt(Producto::getPorcentajeDepreciado)
            .sum() / bienes.size();
        long totalmenteDepreciados = bienes.stream()
            .filter(p -> { Integer pct = p.getPorcentajeDepreciado(); return pct != null && pct >= 100; })
            .count();

        if (lblStatCompra != null) AnimationUtils.animateCount(lblStatCompra, AnimationUtils.centavos(totalCompra), 700,
            v -> FormatUtils.formatCurrency(BigDecimal.valueOf(v, 2)));
        // $53M next to an inventory of $98M looks like an error unless it says of what.
        if (lblCompraHint != null) lblCompraHint.setText(sinDatos == 0 ? "suma de precio de compra"
            : "solo los " + FormatUtils.plural(bienes.size(), "bien con vida útil", "bienes con vida útil"));
        if (lblStatActual != null) AnimationUtils.animateCount(lblStatActual, AnimationUtils.centavos(totalActual), 880,
            v -> FormatUtils.formatCurrency(BigDecimal.valueOf(v, 2)));
        if (lblStatPct != null) AnimationUtils.animateCount(lblStatPct, pctPromedio, 580, v -> v + "%");
        if (lblStatSinDatos != null) lblStatSinDatos.setText(sinDatos == 0
            ? "todos los bienes con datos completos"
            : FormatUtils.plural(sinDatos, "bien", "bienes") + " sin datos");
        if (lblStatTotalmente != null) AnimationUtils.animateCount(lblStatTotalmente, totalmenteDepreciados, 700);
        updateRangos(bienes);

        PauseTransition pop = new PauseTransition(Duration.millis(900));
        pop.setOnFinished(e -> {
            if (statCardCompra     != null) AnimationUtils.statCardPop(statCardCompra);
            if (statCardActual     != null) AnimationUtils.statCardPop(statCardActual);
            if (statCardPct        != null) AnimationUtils.statCardPop(statCardPct);
            if (statCardTotalmente != null) AnimationUtils.statCardPop(statCardTotalmente);
        });
        pop.play();
    }

    /** The bienes in force without costo, fecha or vida útil: not in this screen. */
    private List<Producto> sinDatosLista = List.of();
    private javafx.scene.control.Hyperlink ligaSinDatos;

    /** Beside «714 bienes con datos», how many have none and a way to complete them
     *  (18-nov-2026: 2,247 of 2,961 had no depreciation, and only the folded summary said so). */
    private void ponerLigaSinDatos() {
        if (!(lblRangoTotal.getParent() instanceof javafx.scene.layout.HBox fila) || !com.sibim.session.SessionManager.isAdmin()) return;
        if (ligaSinDatos == null) {
            ligaSinDatos = new javafx.scene.control.Hyperlink();
            ligaSinDatos.setPadding(javafx.geometry.Insets.EMPTY);
            ligaSinDatos.setOnAction(e -> {
                List<Producto> faltan = sinDatosLista;
                if (faltan.isEmpty()) return;
                com.sibim.service.CalidadDatosService.Dato dato =
                    faltan.stream().anyMatch(x -> x.getPrecioCompra() == null || x.getPrecioCompra().signum() == 0) ? com.sibim.service.CalidadDatosService.Dato.PRECIO
                    : faltan.stream().anyMatch(x -> x.getFechaAdquisicion() == null) ? com.sibim.service.CalidadDatosService.Dato.FECHA
                    : com.sibim.service.CalidadDatosService.Dato.VIDA_UTIL;
                com.sibim.controller.dialogs.CompletarDatosDialog.show(faltan, dato, this::loadData);
            });
            ligaSinDatos.setTooltip(new Tooltip("Sin costo, fecha de adquisición o vida útil no se puede calcular su depreciación"));
            fila.getChildren().add(ligaSinDatos);
        }
        int n = sinDatosLista.size();
        ligaSinDatos.setText(String.format("%,d", n) + (n == 1 ? " sin datos: completarlo" : " sin datos: completarlos"));
        if (n > 0 && !lblRangoTotal.getText().endsWith(" ·")) lblRangoTotal.setText(lblRangoTotal.getText() + " ·");
        ligaSinDatos.setVisible(n > 0);
        ligaSinDatos.setManaged(n > 0);
    }

    private void updateRangos(List<Producto> bienes) {
        if (rangoBox == null) return;
        rangoBox.getChildren().clear();
        int total = bienes.size();
        if (lblRangoTotal != null) {
            lblRangoTotal.setText(FormatUtils.plural(total, "bien con datos", "bienes con datos"));
            ponerLigaSinDatos();
        }
        if (total == 0) return;

        int r1 = 0, r2 = 0, r3 = 0, r4 = 0;
        for (Producto p : bienes) {
            int pct = p.getPorcentajeDepreciado() != null ? p.getPorcentajeDepreciado() : 0;
            if      (pct <  25) r1++;
            else if (pct <  50) r2++;
            else if (pct < 100) r3++;
            else                r4++;
        }

        record Rango(String label, String pbClass, int count) {}
        List<Rango> rangos = List.of(
            new Rango("0 – 24%",    "status-pb-green", r1),
            new Rango("25 – 49%",   "status-pb-amber",  r2),
            new Rango("50 – 99%",   "status-pb-amber",  r3),
            new Rango("100%+",      "status-pb-red",   r4));

        int idx = 0;
        for (Rango r : rangos) {
            Label nameLbl = new Label(r.label());
            nameLbl.getStyleClass().add("depr-range-label");

            javafx.scene.control.ProgressBar pb = new javafx.scene.control.ProgressBar(0);
            pb.getStyleClass().addAll("status-pb", r.pbClass());
            pb.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(pb, javafx.scene.layout.Priority.ALWAYS);

            Label countLbl = new Label("0 bienes");
            countLbl.getStyleClass().add("depr-range-count");

            HBox row = new HBox(10, nameLbl, pb, countLbl);
            row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            // The four share the height of the card, as tall as the chart beside it: they were
            // packed at the top over an empty half.
            javafx.scene.layout.VBox.setVgrow(row, javafx.scene.layout.Priority.ALWAYS);
            row.setMaxHeight(Double.MAX_VALUE);
            rangoBox.getChildren().add(row);

            double target = (double) r.count() / total;
            long rCount = r.count();
            int delay = 150 + idx * 80;
            PauseTransition wait =
                new PauseTransition(Duration.millis(delay));
            wait.setOnFinished(ev -> {
                Timeline tl = new Timeline(
                    new KeyFrame(Duration.ZERO,
                        new KeyValue(pb.progressProperty(), 0)),
                    new KeyFrame(Duration.millis(800),
                        new KeyValue(pb.progressProperty(), target,
                            Interpolator.EASE_BOTH)));
                com.sibim.util.AnimationUtils.reproducir(tl);
                AnimationUtils.animateCount(countLbl, rCount, 750, v -> FormatUtils.plural(v, "bien", "bienes"));
            });
            wait.play();
            idx++;
        }
    }

    private static final class MontoCorto extends javafx.util.StringConverter<Number> {
        @Override public String toString(Number n) { return n == null ? "" : montoCorto(n.doubleValue()); }
        @Override public Number fromString(String s) { return null; }
    }

    /** «$30 M», «$850 mil», «$900»: the axis of a chart half as wide as before (19-nov-2026). */
    static String montoCorto(double v) {
        double a = Math.abs(v);
        java.text.DecimalFormat uno = new java.text.DecimalFormat("#,##0.#");
        if (a >= 1_000_000) return "$" + uno.format(v / 1_000_000) + " M";
        if (a >= 1_000) return "$" + uno.format(v / 1_000) + " mil";
        return "$" + uno.format(v);
    }

    private void updateChart(List<Producto> bienes) {
        if (chartTendencia.getYAxis() instanceof javafx.scene.chart.NumberAxis eje && !(eje.getTickLabelFormatter() instanceof MontoCorto))
            eje.setTickLabelFormatter(new MontoCorto());
        chartTendencia.getData().clear();
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.setName("Valor proyectado del activo fijo");
        LocalDate hoy = LocalDate.now();
        for (int y = 0; y <= HORIZONTE_ANIOS; y++) {
            LocalDate fecha = hoy.plusYears(y);
            BigDecimal total = bienes.stream()
                .map(p -> p.getValorDepreciadoTotalEn(fecha))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
            serie.getData().add(new XYChart.Data<>(y == 0 ? "Hoy" : "+" + y + "a", total));
        }
        chartTendencia.getData().add(serie);
        // Install tooltips on each data point after the chart renders them
        javafx.application.Platform.runLater(() -> installChartTooltips(serie));
    }

    private void installChartTooltips(XYChart.Series<String, Number> serie) {
        for (XYChart.Data<String, Number> d : serie.getData()) {
            javafx.scene.Node node = d.getNode();
            if (node == null) continue;
            String label = FormatUtils.formatCurrency(
                new BigDecimal(d.getYValue().doubleValue()).setScale(2, RoundingMode.HALF_UP));
            Tooltip tip = new Tooltip(d.getXValue() + "  →  " + label);
            Tooltip.install(node, tip);
            node.setOnMouseEntered(e -> node.getStyleClass().add("chart-point-hover"));
            node.setOnMouseExited(e -> node.getStyleClass().remove("chart-point-hover"));
        }
    }
}
