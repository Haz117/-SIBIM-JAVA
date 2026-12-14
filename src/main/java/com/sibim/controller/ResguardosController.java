package com.sibim.controller;

import com.sibim.config.Areas;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.model.Producto;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.EmptyStateUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ResguardosController extends BaseDocumentController<Resguardo> {

    @FXML private Label   lblStatTotal;
    @FXML private Label   lblStatActivos;
    @FXML private Label   lblStatCancelados;
    @FXML private Label   lblStatBienes;
    @FXML private VBox    statCardTotal;
    @FXML private VBox    statCardActivos;
    @FXML private VBox    statCardCancelados;
    @FXML private VBox    statCardBienes;
    @FXML private TableColumn<Resguardo, String> colNumero;
    @FXML private TableColumn<Resguardo, String> colResguardante;
    @FXML private TableColumn<Resguardo, String> colArea;
    @FXML private TableColumn<Resguardo, Number> colBienes;
    @FXML private TableColumn<Resguardo, String> colEstado;
    @FXML private Button     btnNuevo;
    @FXML private MenuItem   btnLote;
    @FXML private MenuItem   btnJuntar;
    @FXML private MenuItem   btnPasar;
    @FXML private MenuItem   btnReacomodo;
    @FXML private Button     btnCancelar;
    @FXML private Button     btnDetalle;
    @FXML private Button     btnPersona;

    private final ResguardoService service         = new ResguardoService();
    private final ProductoService  productoService = new ProductoService();
    private List<Resguardo> allData = new ArrayList<>();
    /** The tabs (4-dic-2026). */
    static final String VIGENTES = "VIGENTES", CON_TEMPORALES = "CON_TEMPORALES", CANCELADOS = "CANCELADOS";

    // ── BaseDocumentController hooks ─────────────────────────────────────────

    @Override
    protected void setupColumns() {
        // 3-dic-2026 («A»): two lines a row. The person and their cargo; how many bienes and
        // which (the first one, «y N más»); the folio and its date; Estado in a word.
        colResguardante.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getResguardanteNombre()));
        FichaPersona.columnaDeNombre(colResguardante, Resguardo::getResguardanteCargo);
        colArea.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getResguardanteArea() != null ? c.getValue().getResguardanteArea() : "—"));
        com.sibim.util.CeldaArea.instalar(colArea, "mdi2o-office-building-outline");

        colBienes.setCellValueFactory(c -> new javafx.beans.property.SimpleIntegerProperty(
            c.getValue().getItems() == null ? 0 : c.getValue().getItems().size()));
        colBienes.setCellFactory(col -> new TableCell<>() {
            private final Label cuantos = new Label();
            private final Label primero = new Label();
            private final Label yMas = new Label();
            private final HBox abajo = new HBox(4, primero, yMas);
            // 4-dic-2026: «11 bienes» after its package.
            private final HBox arriba = new HBox(5, com.sibim.util.ConIconos.icono("mdi2p-package-variant", "dl-icono-arriba"), cuantos);
            private final VBox caja = new VBox(1, arriba, abajo);
            private final Tooltip tip = new Tooltip();
            {
                cuantos.getStyleClass().add("resg-cuantos");
                primero.getStyleClass().add("resg-sub");
                yMas.getStyleClass().addAll("resg-sub", "resg-y-mas");
                primero.setTextOverrun(OverrunStyle.ELLIPSIS);
                primero.setMinWidth(0);
                yMas.setMinWidth(Region.USE_PREF_SIZE);   // «y 10 más» is never what gets cut
                abajo.setAlignment(Pos.CENTER_LEFT);
                abajo.setMinWidth(0);
                arriba.setAlignment(Pos.CENTER_LEFT);
                caja.setMinWidth(0);
                caja.setAlignment(Pos.CENTER_LEFT);
                tip.setWrapText(true);
                tip.setMaxWidth(420);
            }
            @Override protected void updateItem(Number n, boolean empty) {
                super.updateItem(n, empty);
                setText(null);
                Resguardo r = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (r == null) { setGraphic(null); setTooltip(null); return; }
                List<ResguardoItem> items = r.getItems() == null ? List.of() : r.getItems();
                cuantos.setText(items.isEmpty() ? "Sin bienes" : FormatUtils.plural(items.size(), "bien", "bienes"));
                primero.setText(items.isEmpty() ? "\u00A0" : bienEnUnaLinea(items.get(0)));
                yMas.setText(items.size() > 1 ? "y " + FormatUtils.miles(items.size() - 1) + " más" : "");
                yMas.setVisible(items.size() > 1);
                yMas.setManaged(items.size() > 1);
                tip.setText(listaDeBienes(items, 12));
                setTooltip(items.isEmpty() ? null : tip);
                setGraphic(caja);
            }
        });

        colNumero.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNumero()));
        colNumero.setCellFactory(col -> new TableCell<>() {
            private final Label folio = new Label();
            private final Label fecha = new Label();
            // 4-dic-2026: its date after a calendar.
            private final HBox abajo = new HBox(4, com.sibim.util.ConIconos.icono("mdi2c-calendar-outline", "dl-icono-abajo"), fecha);
            private final VBox caja = new VBox(1, folio, abajo);
            {
                folio.getStyleClass().add("resg-folio");
                fecha.getStyleClass().add("resg-sub");
                abajo.setAlignment(Pos.CENTER_LEFT);
                caja.setMinWidth(0);
                caja.setAlignment(Pos.CENTER_LEFT);
            }
            @Override protected void updateItem(String numero, boolean empty) {
                super.updateItem(numero, empty);
                setText(null);
                Resguardo r = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (r == null) { setGraphic(null); return; }
                folio.setText(numero == null ? "—" : numero);
                fecha.setText(r.getCreadoEn() == null ? "\u00A0" : fechaCorta(r.getCreadoEn().toLocalDate()));
                abajo.getChildren().get(0).setVisible(r.getCreadoEn() != null);
                setGraphic(caja);
            }
        });

        colEstado.setCellValueFactory(c -> new SimpleStringProperty(estadoDe(c.getValue()).palabra()));
        colEstado.setCellFactory(col -> new TableCell<>() {
            private final Label pastilla = new Label();
            private final Tooltip tip = new Tooltip();
            {
                pastilla.setMinWidth(Region.USE_PREF_SIZE);
                tip.setWrapText(true);
                tip.setMaxWidth(300);
            }
            @Override protected void updateItem(String palabra, boolean empty) {
                super.updateItem(palabra, empty);
                setText(null);
                Resguardo r = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (r == null) { setGraphic(null); setTooltip(null); return; }
                EstadoResguardo e = estadoDe(r);
                pastilla.setText(e.palabra());
                pastilla.getStyleClass().setAll("label", "cell-badge", e.clase());
                com.sibim.util.ConIconos.pastilla(pastilla, e.icono());
                pastilla.setAccessibleText(e.palabra() + ". " + e.explicacion());
                tip.setText(e.explicacion());
                setTooltip(tip);
                setGraphic(pastilla);
            }
        });
        com.sibim.util.ConIconos.titulo(colResguardante, "mdi2a-account-outline");
        com.sibim.util.ConIconos.titulo(colArea, "mdi2o-office-building-outline");
        com.sibim.util.ConIconos.titulo(colBienes, "mdi2p-package-variant");
        com.sibim.util.ConIconos.titulo(colNumero, "mdi2f-file-document-outline");
        com.sibim.util.ConIconos.titulo(colEstado, "mdi2c-clipboard-check-outline");
    }

    /** Estado in a word, its pill color and what it means on hover. */
    record EstadoResguardo(String palabra, String clase, String explicacion) {
        /** Its drawing before the word (4-dic-2026), the same as its tab's. */
        String icono() {
            return switch (clase) {
                case "cell-badge-muted" -> "mdi2c-cancel";
                case "cell-badge-warning" -> "mdi2a-account-clock-outline";
                default -> "mdi2c-check-circle-outline";
            };
        }
    }

    static long temporales(Resguardo r) {
        return r.getItems() == null ? 0 : r.getItems().stream().filter(ResguardoItem::isTemporal).count();
    }

    static EstadoResguardo estadoDe(Resguardo r) {
        if (!r.isActivo())
            return new EstadoResguardo("Cancelado", "cell-badge-muted",
                "Cancelado: por un cambio de resguardante o al juntar varios en uno");
        long temporales = temporales(r);
        if (temporales == 0)
            return new EstadoResguardo("Vigente", "cell-badge-success", "Vigente: los bienes están a su cargo");
        // Some of its bienes are held only until somebody arrives (2-dic-2026).
        String palabra = temporales == r.getItems().size() ? "Encargado"
            : FormatUtils.plural(temporales, "temporal", "temporales");
        return new EstadoResguardo(palabra, "cell-badge-warning",
            "Vigente. Los tiene en lo que llega quien ocupe el puesto (Más › Bienes temporales)");
    }

    /** «PRES/47 ESCRITORIO CON BASE DE CRISTAL»: its number and its name. */
    static String bienEnUnaLinea(ResguardoItem i) {
        String codigo = i.getProductoCodigo() == null ? "" : i.getProductoCodigo().trim();
        String nombre = i.getProductoNombre() == null ? "" : i.getProductoNombre().trim();
        return (codigo + " " + nombre).trim();
    }

    /** The first {@code cuantos}, one per line, and «y N más». */
    static String listaDeBienes(List<ResguardoItem> items, int cuantos) {
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < Math.min(cuantos, items.size()); i++) {
            if (i > 0) t.append('\n');
            t.append(bienEnUnaLinea(items.get(i)));
        }
        if (items.size() > cuantos) t.append("\ny ").append(FormatUtils.miles(items.size() - cuantos)).append(" más");
        return t.toString();
    }

    private static final java.time.format.DateTimeFormatter FECHA_CORTA =
        java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.forLanguageTag("es-MX"));

    /** «1 dic 2026». */
    static String fechaCorta(LocalDate d) {
        return d == null ? "" : d.format(FECHA_CORTA).replace(".", "");
    }

    /** «320 vigentes · 36 cancelados»; with a filter, how many are seen first; with several
     *  marked, how many. */
    static String cuenta(int seVen, long vigentes, long cancelados, boolean filtrado, int marcados) {
        return cuenta(totales(vigentes, cancelados), seVen, filtrado, marcados);
    }

    private static String totales(long vigentes, long cancelados) {
        return FormatUtils.plural(vigentes, "vigente", "vigentes") + " · "
            + FormatUtils.plural(cancelados, "cancelado", "cancelados");
    }

    @Override
    protected String totalesEnPalabras() {
        long vigentes = allData.stream().filter(Resguardo::isActivo).count();
        return totales(vigentes, allData.size() - vigentes);
    }

    @Override
    protected void onInitialize() {
        // Patrimonio and every área (secretaría or dirección), for its own bienes.
        boolean canCreate = com.sibim.session.Permisos.creaResguardos();
        if (btnNuevo != null) { btnNuevo.setVisible(canCreate); btnNuevo.setManaged(canCreate); }
        if (btnLote != null) btnLote.setVisible(canCreate);
        if (btnJuntar != null) btnJuntar.setVisible(com.sibim.session.Permisos.gestionaDocumentos());
        if (btnPasar != null) btnPasar.setVisible(com.sibim.session.Permisos.gestionaDocumentos());
        if (btnReacomodo != null) btnReacomodo.setVisible(com.sibim.session.Permisos.gestionaDocumentos());
        actualizarSolicitudes();
        setupFiltros();
        setupSearchListener();

        if (btnCancelar != null) { btnCancelar.setVisible(canCreate); btnCancelar.setManaged(canCreate); }
        if (btnCancelar != null)
            btnCancelar.disableProperty().bind(
                table.getSelectionModel().selectedItemProperty()
                    .map(r -> r == null || !r.isActivo()).orElse(true));

        // One resguardo at a time; the PDF also takes several (a ZIP).
        var noUno = javafx.beans.binding.Bindings.size(table.getSelectionModel().getSelectedItems()).isNotEqualTo(1);
        if (btnDetalle != null) btnDetalle.disableProperty().bind(noUno);
        if (btnPersona != null) btnPersona.disableProperty().bind(noUno);

        table.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                table.getSelectionModel().clearSelection(); ev.consume(); return;
            }
            Resguardo sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) return;
            switch (ev.getCode()) {
                case ENTER  -> { mostrarDetalle(sel); ev.consume(); }
                case DELETE -> { onCancelar(); ev.consume(); }
                default     -> {}
            }
        });

        if (rootPane != null && canCreate) {
            rootPane.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == KeyCode.N && ev.isControlDown()) {
                    onNuevoResguardo(); ev.consume();
                }
            });
        }

        restoreFilterPrefs();
        Platform.runLater(() -> { if (searchField != null) searchField.requestFocus(); });
        switch (NavigationContext.consumePendingAbrir()) {
            case "nuevo" -> Platform.runLater(this::onNuevoResguardo);
            case "lote"  -> Platform.runLater(this::onResguardosEnLote);
            case "juntar" -> Platform.runLater(this::onJuntarResguardos);
            case "reacomodo" -> Platform.runLater(this::onReacomodo);
            case "temporales" -> Platform.runLater(this::onTemporales);
            default -> { }
        }
    }

    /** Área and periodo in the row of the search (3-dic-2026; «Ver cancelados» became a tab on
     *  4-dic-2026): before, the
     *  search took half the bar and «Desde / Hasta», a lone ⊗, «Exportar» and «Columnas»
     *  shared it. */
    private void setupFiltros() {
        setupFiltros("Por la fecha del resguardo");
        // The cancelled ones (a change of resguardante, several joined in one: 33 of 354 on
        // 17-nov-2026, four in a row of the same person) out of the way in a tab of their own,
        // with how many there are (4-dic-2026; it was the box «Ver cancelados»).
        pestana(VIGENTES, "mdi2c-check-circle-outline", "Vigentes", "Los resguardos en vigor",
            com.sibim.util.Pestanas.Tono.NORMAL, Resguardo::isActivo);
        pestana(CON_TEMPORALES, "mdi2a-account-clock-outline", "Con temporales",
            "Vigentes con bienes que alguien guarda en lo que llega quien ocupe el puesto",
            com.sibim.util.Pestanas.Tono.AVISO, r -> r.isActivo() && temporales(r) > 0);
        pestana(CANCELADOS, "mdi2c-cancel", "Cancelados",
            "Cancelados por un cambio de resguardante o al juntar varios en uno",
            com.sibim.util.Pestanas.Tono.GRIS, r -> !r.isActivo());
    }

    @FXML
    private void onExportarExcel() {
        doListExport(() -> com.sibim.service.ReporteService.getInstance().exportResguardosExcel(exportTarget()),
            "No se pudo exportar el Excel");
    }

    @FXML
    private void onExportarCsv() {
        doListExport(() -> com.sibim.service.ReporteService.getInstance().exportResguardosCsv(exportTarget()),
            "No se pudo exportar el CSV");
    }

    @FXML private Button btnSolicitudes;

    /** Patrimonio's inbox of requests, or what this área asked for. */
    @FXML
    private void onSolicitudes() {
        com.sibim.controller.dialogs.SolicitudesDialog.show(rootPane.getScene(), () -> {
            loadData();
            actualizarSolicitudes();
        });
    }

    private void actualizarSolicitudes() {
        if (btnSolicitudes == null) return;
        // The áreas no longer send requests; the button only shows while Patrimonio
        // still has some to answer from before.
        btnSolicitudes.setVisible(false); btnSolicitudes.setManaged(false);
        if (!com.sibim.service.SolicitudService.disponible() || !com.sibim.session.Permisos.atiendeSolicitudes()) return;
        DialogUtil.runAsync(
            () -> new com.sibim.service.SolicitudService().countPendientes(),
            n -> {
                btnSolicitudes.setVisible(n > 0); btnSolicitudes.setManaged(n > 0);
                btnSolicitudes.setText(n > 0 ? "Solicitudes (" + n + ")" : "Solicitudes");
                btnSolicitudes.getStyleClass().removeAll("btn-secondary", "btn-warning-outline");
                btnSolicitudes.getStyleClass().add(n > 0 ? "btn-warning-outline" : "btn-secondary");
            },
            e -> { });
    }

    @Override
    protected List<Resguardo> fetchAll() throws Exception { return service.getAll(); }

    @Override
    protected void onDataLoaded(List<Resguardo> list) {
        allData = list;
        applyFilter();
        long activos    = list.stream().filter(Resguardo::isActivo).count();
        long cancelados = list.stream().filter(r -> !r.isActivo()).count();
        long bienes     = list.stream().filter(Resguardo::isActivo)
                              .mapToLong(r -> r.getItems().size()).sum();
        AnimationUtils.animateCount(lblStatTotal,      (long) list.size(), 700);
        AnimationUtils.animateCount(lblStatActivos,    activos,            700);
        AnimationUtils.animateCount(lblStatCancelados, cancelados,         700);
        AnimationUtils.animateCount(lblStatBienes,     bienes,             700);
        AnimationUtils.staggeredFadeInUp(
            List.of(statCardTotal, statCardActivos, statCardCancelados, statCardBienes), 280, 55);
        setupStatCardFilters();
    }

    @Override
    protected File doExportPdf(Resguardo item) throws Exception { return service.exportarPdf(item); }

    @Override
    protected String getLoadErrorMessage() { return "No se pudieron cargar los resguardos"; }
    @Override protected String emptyStateIcon()     { return "mdi2b-badge-account-outline"; }
    @Override protected String emptyStateTitle()    { return "Sin resguardos registrados"; }
    @Override protected String emptyStateSubtitle() { return SessionManager.isAdmin()
        ? "Asigna bienes a servidores públicos con \"Nuevo Resguardo\""
        : "Asigna los bienes de tu área a quien los tiene a su cargo con \"Nuevo Resguardo\""; }


    @FXML
    private void onVerDetalle() {
        Resguardo sel = table.getSelectionModel().getSelectedItem();
        if (sel != null) mostrarDetalle(sel);
    }

    @FXML
    private void onVerPersona() {
        Resguardo sel = table.getSelectionModel().getSelectedItem();
        if (sel != null) FichaPersona.abrir(sel.getResguardanteNombre(), table.getScene());
    }

    /** The cards of Activos and Cancelados open their tab (4-dic-2026: the tabs show which
     *  one is chosen, so the cards are no longer lit). */
    private void setupStatCardFilters() {
        makeStatFilter(statCardActivos,    VIGENTES);
        makeStatFilter(statCardCancelados, CANCELADOS);
    }

    private void makeStatFilter(VBox card, String pestana) {
        if (card == null || card.getStyleClass().contains("rich-stat-card-clickable")) return;
        card.getStyleClass().add("rich-stat-card-clickable");
        card.setOnMouseClicked(e -> {
            if (java.util.Objects.equals(pestana, pestanaElegida())) return;
            elegirPestana(pestana);
            alCambiarPestana(pestana);
        });
        AccessibilityUtils.asButton(card, "Ver los " + (CANCELADOS.equals(pestana) ? "cancelados" : "vigentes"));
    }

    @Override
    protected void onTableDoubleClick(Resguardo item) { mostrarDetalle(item); }

    @Override
    protected ContextMenu buildContextMenu() {
        ContextMenu cm = new ContextMenu();
        MenuItem miDetalle = new MenuItem("Ver detalle");
        miDetalle.setGraphic(new FontIcon("mdi2e-eye-outline"));
        miDetalle.setOnAction(e -> {
            Resguardo sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) mostrarDetalle(sel);
        });
        MenuItem miPdf = new MenuItem("Exportar PDF");
        miPdf.setGraphic(new FontIcon("mdi2f-file-pdf-box"));
        miPdf.setOnAction(e -> onExportarPdf());
        MenuItem miCancelar = new MenuItem("Cancelar resguardo");
        miCancelar.setGraphic(new FontIcon("mdi2d-delete-circle-outline"));
        miCancelar.setOnAction(e -> onCancelar());
        MenuItem miPersona = new MenuItem("Ver a esta persona");
        miPersona.setGraphic(new FontIcon("mdi2a-account-outline"));
        miPersona.setOnAction(e -> {
            Resguardo sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) FichaPersona.abrir(sel.getResguardanteNombre(), table.getScene());
        });
        MenuItem miPasar = new MenuItem("Pasar a otra persona…");
        miPasar.setGraphic(new FontIcon("mdi2a-account-switch-outline"));
        miPasar.setOnAction(e -> onPasarAOtraPersona());
        cm.getItems().addAll(miDetalle, miPersona, miPdf);
        if (com.sibim.session.Permisos.gestionaDocumentos()) cm.getItems().addAll(new SeparatorMenuItem(), miPasar, miCancelar);
        addLoteExportItem(cm);
        return cm;
    }


    // ── Private helpers ──────────────────────────────────────────────────────

    @Override
    protected void applyFilter() {
        String q = searchField != null ? searchField.getText() : "";
        LocalDate desde = dpDesde != null ? dpDesde.getValue() : null;
        LocalDate hasta = dpHasta != null ? dpHasta.getValue() : null;
        List<Resguardo> filtered = DialogUtil.coincidencias(allData, ResguardosController::textoDeBusqueda, q).stream()
            .filter(r -> {
                LocalDate f = r.getCreadoEn() != null ? r.getCreadoEn().toLocalDate() : null;
                if (desde != null && (f == null || f.isBefore(desde))) return false;
                if (hasta != null && (f == null || f.isAfter(hasta))) return false;
                return true;
            })
            .filter(this::coincideArea)
            .toList();
        // Each tab with how many it has with the other filters; the cancelled ones only in theirs.
        filtered = enLaPestana(filtered);
        if (pestanaElegida() == null) filtered = filtered.stream().filter(Resguardo::isActivo).toList();
        data.setAll(filtered);
        updateCount(filtered.size(), allData.size());
        saveFilterPrefs(q, desde, hasta);
    }

    /** What the search looks in: "¿en qué resguardo está IMM/20?" is answered here too. */
    static String textoDeBusqueda(Resguardo r) {
        StringBuilder t = new StringBuilder(String.valueOf(r.getResguardanteNombre())).append(' ').append(r.getNumero())
            .append(' ').append(java.util.Objects.requireNonNullElse(r.getResguardanteArea(), ""));
        for (var item : r.getItems()) {
            if (item.isTemporal()) t.append(" temporal ").append(item.getTemporalDe());
            t.append(' ').append(java.util.Objects.requireNonNullElse(item.getProductoCodigo(), ""))
                .append(' ').append(java.util.Objects.requireNonNullElse(item.getProductoNombre(), ""));
        }
        return t.toString();
    }

    @Override protected boolean filtraPorArea() { return true; }

    @Override protected List<String> areasDe(Resguardo r) {
        return r.getResguardanteArea() != null ? List.of(r.getResguardanteArea()) : List.of();
    }

    // ── FXML actions ─────────────────────────────────────────────────────────

    @FXML
    private void onNuevoResguardo() {
        javafx.scene.Scene scene = rootPane.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes activos…",
            () -> productoService.getAll(),
            productos -> com.sibim.controller.dialogs.NuevoResguardoDialog.show(productos, allData, null, scene, resguardo -> {
                loadData();
                if (ConfirmacionUtil.elegir("Exportar PDF", "¿Deseas abrir el PDF del resguardo ahora?", "Abrir el PDF", "Ahora no"))
                    exportarPdfAsync(resguardo, scene);
            }),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    @FXML
    private void onResguardosEnLote() {
        javafx.scene.Scene scene = rootPane.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> java.util.Map.entry(productoService.getAll(), service.getAll()),
            datos -> com.sibim.controller.dialogs.ResguardosEnLoteDialog.show(datos.getKey(), datos.getValue(), scene, n -> loadData()),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    /** The bienes held only until whoever takes the post arrives (2-dic-2026). */
    @FXML
    private void onTemporales() {
        com.sibim.controller.dialogs.TemporalesDialog.abrir(rootPane.getScene(), this::loadData);
    }

    /** The bienes of one área, and who keeps each: what changed hands when the office was moved around. */
    @FXML
    private void onReacomodo() {
        Resguardo sel = table.getSelectionModel().getSelectedItem();
        com.sibim.controller.dialogs.ReacomodoDialog.abrir(rootPane.getScene(), sel == null ? null : sel.getResguardanteArea(), this::loadData);
    }

    /** Somebody left and their bienes stay in the área with somebody else: all their
     *  resguardos in force there pass, in one new resguardo, to whoever is chosen. */
    @FXML
    private void onPasarAOtraPersona() {
        javafx.scene.Scene scene = rootPane.getScene();
        Resguardo sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            NotificacionUtil.advertencia(scene, "Selecciona el resguardo de la persona que entrega los bienes");
            return;
        }
        if (!sel.isActivo()) {
            NotificacionUtil.advertencia(scene, "El resguardo " + sel.getNumero() + " ya no está vigente");
            return;
        }
        record Carga(List<com.sibim.model.Producto> inventario, List<Resguardo> resguardos) {}
        DialogUtil.runAsyncWithProgress(scene, "Cargando personas…",
            () -> new Carga(productoService.getAll(), service.getAll()),
            c -> {
                // All of theirs in this área, however their name was written on each.
                List<Resguardo> suyos = c.resguardos().stream()
                    .filter(r -> r.isActivo() && java.util.Objects.equals(r.getResguardanteArea(), sel.getResguardanteArea())
                        && ResguardoService.mismaPersona(r.getResguardanteNombre(), sel.getResguardanteNombre()))
                    .toList();
                int bienes = suyos.stream().mapToInt(r -> r.getItems() == null ? 0 : r.getItems().size()).sum();
                PasarBienes.elegir(sel.getResguardanteNombre(), c.inventario(), bienes, scene).ifPresent(aQuien ->
                    PasarBienes.deUnArea(suyos, aQuien, c.resguardos(), scene, nuevo -> loadData()));
            },
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    @FXML
    private void onJuntarResguardos() {
        javafx.scene.Scene scene = rootPane.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Cargando resguardos…",
            () -> service.getAll(),
            todos -> com.sibim.controller.dialogs.JuntarResguardosDialog.show(todos, scene, nuevo -> loadData()),
            e -> NotificacionUtil.error(scene, "No se pudieron cargar los resguardos"));
    }

    /** Resguardo general del área: every bien of one área under its titular, with the
     *  person each one is individually assigned to. Printed from the inventory as it
     *  is, never saved, so no bien is counted twice. Patrimonio prints it for any
     *  área; an área for its own (productoService only returns those). */
    @FXML
    private void onResguardoGeneral() {
        javafx.scene.Scene scene = rootPane.getScene();
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> java.util.Map.entry(productoService.getAll().stream().filter(p -> p.getFechaBaja() == null).toList(),
                com.sibim.service.TitularesArea.todos(new com.sibim.repository.ConfiguracionRepository())),
            datos -> mostrarDialogoGeneral(datos.getKey(), datos.getValue(), scene),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    private void mostrarDialogoGeneral(List<Producto> productos, java.util.Map<String, String> titulares, javafx.scene.Scene scene) {
        java.util.Map<String, List<Producto>> porArea = productos.stream().filter(p -> p.getArea() != null)
            .collect(java.util.stream.Collectors.groupingBy(Producto::getArea));
        List<String> areas = Areas.getAllAreaNames().stream().filter(porArea::containsKey).toList();
        if (areas.isEmpty()) { NotificacionUtil.advertencia(scene, "No hay bienes activos en tus áreas"); return; }

        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Resguardo general del área");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(560);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2f-file-document-multiple-outline",
            "Resguardo general del área", "Todos los bienes del área, con el resguardante de cada uno, para firma del titular",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        GridPane form = DialogUtil.formGrid(130);
        ComboBox<String> areaCombo = new ComboBox<>();
        areaCombo.setPromptText("Buscar área…");
        FiltroArea.conIconos(areaCombo);
        DialogUtil.makeFilterable(areaCombo, new ArrayList<>(areas));
        areaCombo.setMaxWidth(Double.MAX_VALUE);
        areaCombo.getStyleClass().add("form-input");
        TextField fTitular = new TextField(); fTitular.setPromptText("Nombre del titular del área");
        fTitular.getStyleClass().add("form-input");
        TextField fCargo = new TextField("Titular del área"); fCargo.getStyleClass().add("form-input");
        Label lblCuantos = new Label(); lblCuantos.getStyleClass().add("table-count-label");
        Label lblOrigenTitular = new Label(); lblOrigenTitular.getStyleClass().add("muted-sm");
        lblOrigenTitular.setWrapText(true);
        areaCombo.valueProperty().addListener((o, a, area) -> {
            List<Producto> bienes = area != null ? porArea.get(area) : null;
            if (bienes == null) { lblCuantos.setText(""); lblOrigenTitular.setText(""); return; }
            lblCuantos.setText(FormatUtils.plural(bienes.size(), "bien activo", "bienes activos") + " en el área");
            fTitular.setText(titularDe(area, titulares, bienes));
            // Say where it came from: a guess has to be checked before it gets signed.
            lblOrigenTitular.setText(titulares.containsKey(area) ? "Capturado en Configuración › Áreas"
                : "Sugerido: quien tiene más bienes del área. Revísalo, o captúralo en Configuración › Áreas");
        });
        if (areas.size() == 1) areaCombo.setValue(areas.get(0));
        int row = 0;
        form.add(DialogUtil.fieldLabel("Área *"), 0, row);    form.add(new VBox(2, areaCombo, lblCuantos), 1, row++);
        form.add(DialogUtil.fieldLabel("Titular *"), 0, row); form.add(new VBox(2, fTitular, lblOrigenTitular), 1, row++);
        form.add(DialogUtil.fieldLabel("Cargo"), 0, row);     form.add(fCargo, 1, row++);

        Label nota = new Label("Cada bien sigue en el resguardo individual de su resguardante; "
            + "este documento no cambia el inventario.");
        nota.setWrapText(true);
        nota.getStyleClass().add("table-count-label");
        // The form brings its own margin (22); the rest gets the same one here: in a
        // dialog the content's own padding is 0, and setPadding on it did nothing.
        VBox.setMargin(nota, new Insets(0, 22, 16, 22));
        VBox content = new VBox(12, header, form, nota);
        dialog.getDialogPane().setContent(content);
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.setText("Generar PDF");
        okBtn.getStyleClass().add("dialog-ok-btn");
        okBtn.disableProperty().bind(areaCombo.valueProperty().isNull().or(fTitular.textProperty().isEmpty()));

        dialog.showAndWait().filter(bt -> bt == ButtonType.OK).ifPresent(bt -> {
            String area = areaCombo.getValue();
            List<Producto> bienes = porArea.get(area).stream()
                .sorted(java.util.Comparator.comparingInt(ResguardosController::numeroDeCodigo)
                    .thenComparing(p -> p.getCodigo() != null ? p.getCodigo() : ""))
                .toList();
            DialogUtil.runAsyncWithProgress(scene, "Generando resguardo general…",
                () -> com.sibim.service.ReporteService.getInstance().exportarResguardoGeneralArea(
                    area, fTitular.getText().trim(), fCargo.getText().trim(), bienes),
                file -> DialogUtil.showExportResultDialog(scene, file),
                e -> NotificacionUtil.error(scene, "No se pudo generar el resguardo general"));
        });
    }

    /** Whoever holds the most bienes of the área is, in practice, its titular. */
    static String titularDe(String area, java.util.Map<String, String> titulares, List<Producto> bienes) {
        String capturado = titulares.get(area);
        return capturado != null ? capturado : titularProbable(bienes);
    }

    static String titularProbable(List<Producto> bienes) {
        return bienes.stream().map(Producto::getResguardante).filter(r -> r != null && !r.isBlank())
            .collect(java.util.stream.Collectors.groupingBy(r -> r, java.util.stream.Collectors.counting()))
            .entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey)
            .orElse("");
    }

    /** "SGM/07" → 7, so the list follows the área's numbering; anything else goes last. */
    static int numeroDeCodigo(Producto p) {
        String c = p.getCodigo();
        int barra = c != null ? c.lastIndexOf('/') : -1;
        try { return barra >= 0 ? Integer.parseInt(c.substring(barra + 1)) : Integer.MAX_VALUE; }
        catch (NumberFormatException e) { return Integer.MAX_VALUE; }
    }

    /** The bienes of a resguardo. The name takes what the fixed columns leave: with a
     *  constrained table it took everything and left Código and Valor without width.
     *  Amounts only for whoever may see them; the área only if one is another's. */
    static TableView<ResguardoItem> tablaDeBienes(ObservableList<ResguardoItem> items, String areaDelResguardo) {
        TableView<ResguardoItem> tabla = new TableView<>(items);
        tabla.setPrefHeight(180);
        tabla.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        tabla.getStyleClass().add("data-table");

        TableColumn<ResguardoItem, String> cCodigo = new TableColumn<>("Código");
        cCodigo.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getProductoCodigo() != null ? c.getValue().getProductoCodigo() : "—"));
        cCodigo.setPrefWidth(110);
        TableColumn<ResguardoItem, String> cNombre = new TableColumn<>("Bien");
        cNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProductoNombre()));
        cNombre.setCellFactory(col -> new TableCell<>() {
            private final Tooltip completo = new Tooltip();
            {
                completo.setWrapText(true);
                completo.setMaxWidth(420);
            }
            @Override protected void updateItem(String nombre, boolean empty) {
                super.updateItem(nombre, empty);
                setText(empty ? null : nombre);
                ResguardoItem it = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (it != null && it.isTemporal()) {
                    // Held only until whoever takes the post arrives (2-dic-2026).
                    Label temp = new Label("Temporal");
                    temp.getStyleClass().addAll("cell-badge", "cell-badge-warning");
                    setGraphic(temp);
                    completo.setText(nombre + "\n\nTemporal" + (it.getTemporalDesde() != null
                        ? " desde el " + FormatUtils.formatDate(it.getTemporalDesde()) : "")
                        + ": en lo que llega quien ocupe el puesto de " + it.getTemporalDe());
                } else {
                    setGraphic(null);
                    completo.setText(nombre);
                }
                setTooltip(empty || nombre == null ? null : completo);
            }
        });
        tabla.getColumns().add(cCodigo);
        tabla.getColumns().add(cNombre);
        double fijas = cCodigo.getPrefWidth();

        boolean deOtraArea = items.stream().anyMatch(it -> it.getArea() != null && !it.getArea().equals(areaDelResguardo));
        if (deOtraArea) {
            TableColumn<ResguardoItem, String> cArea = new TableColumn<>("Área");
            cArea.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getArea() != null ? c.getValue().getArea() : "—"));
            cArea.setPrefWidth(170);
            tabla.getColumns().add(cArea);
            fijas += cArea.getPrefWidth();
        }
        if (com.sibim.session.Permisos.veValores()) {
            TableColumn<ResguardoItem, String> cValor = new TableColumn<>("Valor");
            // Without a price it says «—», as in Bienes: «$0.00» read as a bien that is worth nothing.
            cValor.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getValorUnitario() != null
                && c.getValue().getValorUnitario().signum() > 0
                ? FormatUtils.formatCurrency(c.getValue().getValorUnitario()) : "—"));
            cValor.setPrefWidth(120);
            tabla.getColumns().add(cValor);
            fijas += cValor.getPrefWidth();
        }
        // 20: the scroll bar, so no horizontal one comes out.
        cNombre.prefWidthProperty().bind(tabla.widthProperty().subtract(fijas + 20));
        return tabla;
    }

    @Override protected void abrirDetalle(Resguardo r) { mostrarDetalle(r); }

    private void mostrarDetalle(Resguardo r) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Resguardo " + r.getNumero());
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(760);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        HBox header = DialogUtil.gradientHeader("mdi2b-badge-account-outline",
            "Resguardo " + r.getNumero(),
            r.getResguardanteNombre() + (r.getResguardanteCargo() != null && !r.getResguardanteCargo().isBlank()
                ? " · " + r.getResguardanteCargo() : ""),
            AppColors.PRIMARY, AppColors.PRIMARY_D);
        DialogUtil.addCopyButton(header, r.getNumero());

        // Two data per row and the observaciones in two lines (whole on hover): the bienes, what
        // the detail is opened for, get the room (17-nov-2026: at 768 px three of them showed).
        GridPane meta = DialogUtil.formGrid(120);
        String[][] infoRows = {
            {"Área:",          r.getResguardanteArea()  != null ? r.getResguardanteArea()  : "—",
             "Fecha:",         r.getCreadoEn()          != null ? FormatUtils.formatDate(r.getCreadoEn().toLocalDate()) : "—"},
            {"Registrado por:",r.getCreadoPorNombre()   != null ? r.getCreadoPorNombre()   : "—",
             "Estado:",        r.getEstado()},
        };
        int i = 0;
        for (String[] row : infoRows) {
            for (int c = 0; c < 2; c++) {
                Label k = new Label(row[2 * c]); k.getStyleClass().add("dlg-detail-label"); k.setMinWidth(Region.USE_PREF_SIZE);
                Label v = new Label(row[2 * c + 1]); v.getStyleClass().add("dlg-detail-value"); v.setWrapText(true);
                if ("Estado:".equals(row[2 * c]))   // as in the table
                    v.getStyleClass().setAll("label", "cell-badge", r.isActivo() ? "cell-badge-success" : "cell-badge-danger");
                meta.add(k, 2 * c, i); meta.add(v, 2 * c + 1, i);
            }
            i++;
        }
        String obs = r.getObservaciones() != null && !r.getObservaciones().isBlank() ? r.getObservaciones().trim() : "—";
        Label kObs = new Label("Observaciones:"); kObs.getStyleClass().add("dlg-detail-label"); kObs.setMinWidth(Region.USE_PREF_SIZE);
        Label vObs = new Label(obs); vObs.getStyleClass().add("dlg-detail-value"); vObs.setWrapText(true);
        vObs.setMaxHeight(38);   // two lines
        if (obs.length() > 85) vObs.setMinHeight(34);   // both: the table asked for the room and left one, cut
        if (obs.length() > 120) vObs.setTooltip(new Tooltip(obs));
        meta.add(kObs, 0, i); meta.add(vObs, 1, i, 3, 1);

        Label lblBienes = new Label("BIENES EN RESGUARDO");
        lblBienes.getStyleClass().add("dash-section-label");

        ObservableList<ResguardoItem> items = FXCollections.observableArrayList(r.getItems());
        TableView<ResguardoItem> itemsTable = tablaDeBienes(items, r.getResguardanteArea());
        // As tall as the screen allows for its bienes (a resguardo of 35 showed three at a time).
        double alto = javafx.stage.Screen.getPrimary().getVisualBounds().getHeight();
        itemsTable.setPrefHeight(Math.max(200, Math.min(alto - 380, 48 + 44.0 * Math.max(3, items.size()))));

        itemsTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        itemsTable.setPlaceholder(EmptyStateUtil.build(
            "mdi2b-badge-account-outline",
            "Sin bienes en este resguardo",
            "Agrega bienes desde la sección Inventario"));

        Label hintVer = new Label("Doble clic en un bien para verlo en el inventario");
        hintVer.getStyleClass().add("table-count-label");

        itemsTable.setOnMouseClicked(ev -> {
            if (ev.getClickCount() == 2) {
                ResguardoItem sel = itemsTable.getSelectionModel().getSelectedItem();
                if (sel != null && sel.getProductoId() != null) {
                    dialog.close();
                    NavigationContext.setPendingProductId(sel.getProductoId());
                    if (MainController.getInstance() != null) MainController.getInstance().navigateTo("productos");
                }
            }
        });

        // One bien out (to give it de baja or transfer it) without cancelling
        // the resguardo for everything else it covers.
        // The hint goes beside the title of the list: with four buttons below it came out cut.
        HBox pie = new HBox(8);
        pie.setAlignment(Pos.CENTER_LEFT);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        // From here, read again: after taking a bien out it is what gets signed anew. With the
        // photograph of each bien too (2-dic-2026: «el resguardo digital con fotografías»).
        MenuItem miPdf = new MenuItem("Resguardo");
        miPdf.setOnAction(e -> DialogUtil.runAsync(
            () -> service.exportarPdf(service.findById(r.getId())),
            file -> DialogUtil.showExportResultDialog(rootPane.getScene(), file),
            ex -> NotificacionUtil.error(rootPane.getScene(), "No se pudo generar el PDF")));
        MenuItem miFotos = new MenuItem("Resguardo con fotografías");
        miFotos.setOnAction(e -> DialogUtil.runAsyncWithProgress(rootPane.getScene(), "Reuniendo las fotografías…",
            () -> service.exportarPdfConFotos(service.findById(r.getId())),
            file -> DialogUtil.showExportResultDialog(rootPane.getScene(), file),
            ex -> NotificacionUtil.error(rootPane.getScene(), "No se pudo generar el PDF: " + com.sibim.util.MensajeError.de(ex))));
        MenuButton btnPdf = new MenuButton("PDF", new FontIcon("mdi2f-file-pdf-box"), miPdf, miFotos);
        btnPdf.setId("pdfResguardo");
        btnPdf.getStyleClass().add("btn-secondary");
        btnPdf.setMinWidth(Region.USE_PREF_SIZE);
        pie.getChildren().addAll(espacio, btnPdf);
        boolean[] cambio = {false};
        if (r.isActivo() && com.sibim.session.Permisos.gestionaDocumentos()) {
            Button btnQuitar = new Button("Quitar del resguardo");
            btnQuitar.setGraphic(new FontIcon("mdi2a-account-minus-outline"));
            btnQuitar.getStyleClass().add("btn-secondary");
            btnQuitar.disableProperty().bind(itemsTable.getSelectionModel().selectedItemProperty().isNull());
            btnQuitar.setOnAction(e -> {
                ResguardoItem sel = itemsTable.getSelectionModel().getSelectedItem();
                if (sel == null) return;
                String bien = (sel.getProductoCodigo() != null ? sel.getProductoCodigo() + " " : "")
                    + (sel.getProductoNombre() != null ? sel.getProductoNombre() : "");
                ConfirmacionUtil.confirmarConMotivo("mdi2a-account-minus-outline", "Quitar del resguardo",
                        "«" + bien.trim() + "» sale del resguardo " + r.getNumero() + " y queda sin resguardante. "
                            + "El resguardo anota qué se quitó y por qué; reimprímelo para que se firme de nuevo.",
                        "Quitar", true, "Motivo (ej. se dará de baja, pasa a otra área)")
                    .ifPresent(motivo -> DialogUtil.runAsync(
                        () -> service.quitarBien(r, sel, motivo),
                        cancelado -> {
                            cambio[0] = true;
                            items.remove(sel);
                            if (cancelado) {
                                NotificacionUtil.exito(rootPane.getScene(), "Era el último bien: el resguardo "
                                    + r.getNumero() + " quedó cancelado");
                                dialog.close();
                            } else {
                                NotificacionUtil.exito(rootPane.getScene(), "Bien quitado del resguardo " + r.getNumero());
                            }
                        },
                        ex -> NotificacionUtil.error(rootPane.getScene(), "No se pudo quitar el bien: "
                            + (ex.getMessage() != null ? ex.getMessage() : "error desconocido"))));
            });
            btnQuitar.setMinWidth(Region.USE_PREF_SIZE);
            // One of them to somebody else of the área, without leaving it with nobody on the way.
            Button btnPersona = new Button("Cambiar de persona");
            btnPersona.setGraphic(new FontIcon("mdi2a-account-switch-outline"));
            btnPersona.getStyleClass().add("btn-secondary");
            btnPersona.setMinWidth(Region.USE_PREF_SIZE);
            btnPersona.disableProperty().bind(itemsTable.getSelectionModel().selectedItemProperty().isNull());
            btnPersona.setOnAction(e -> {
                ResguardoItem it = itemsTable.getSelectionModel().getSelectedItem();
                if (it == null || it.getProductoId() == null) return;
                com.sibim.model.Producto b = new com.sibim.model.Producto();
                b.setId(it.getProductoId());
                dialog.close();
                Platform.runLater(() -> com.sibim.controller.dialogs.CambiarPersonaDialog.abrir(rootPane.getScene(), List.of(b), this::loadData));
            });
            // 2-dic-2026: «they hold them until the new person arrives» had no way to be said.
            Button btnTemporal = new Button("Temporal…");
            btnTemporal.setGraphic(new FontIcon("mdi2c-clock-outline"));
            btnTemporal.getStyleClass().add("btn-secondary");
            btnTemporal.setMinWidth(Region.USE_PREF_SIZE);
            btnTemporal.setTooltip(new Tooltip("Los seleccionados los tiene en lo que llega quien ocupe el puesto (o ya no)"));
            btnTemporal.disableProperty().bind(itemsTable.getSelectionModel().selectedItemProperty().isNull());
            btnTemporal.setOnAction(e -> marcarTemporal(r, new ArrayList<>(itemsTable.getSelectionModel().getSelectedItems()),
                () -> { cambio[0] = true; itemsTable.refresh(); },
                movidos -> { cambio[0] = true; items.removeAll(movidos); itemsTable.refresh(); }));
            hintVer.setText("Doble clic para verlo en Bienes · Ctrl + clic para elegir varios");
            pie.getChildren().addAll(btnTemporal, btnPersona, btnQuitar);
        }

        // The form brings its own margin (22); the rest gets the same one here: in a
        // dialog the content's own padding is 0, and setPadding on it did nothing.
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox tituloBienes = new HBox(8, lblBienes, hueco, hintVer);
        tituloBienes.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(tituloBienes, new Insets(0, 22, 0, 22));
        VBox.setMargin(itemsTable, new Insets(0, 22, 0, 22));
        VBox.setMargin(pie, new Insets(0, 22, 16, 22));
        VBox content = new VBox(12, header, meta, tituloBienes, itemsTable, pie);
        dialog.getDialogPane().setContent(content);
        AnimationUtils.staggeredFadeInUp(List.of(header, meta, itemsTable), 260, 65);
        dialog.showAndWait();
        if (cambio[0]) loadData();
    }

    /** «Temporal…» in the detail: marks the selected bienes as held until whoever takes the post of
     *  whose they were arrives (proposed from their previous resguardo), or takes the mark off. */
    private void marcarTemporal(Resguardo r, List<ResguardoItem> sel, Runnable alCambiar,
                                java.util.function.Consumer<List<ResguardoItem>> alSalir) {
        if (sel.isEmpty()) return;
        javafx.scene.Scene scene = rootPane.getScene();
        if (sel.stream().allMatch(ResguardoItem::isTemporal)) {
            if (!ConfirmacionUtil.elegir("Ya no son temporales",
                    (sel.size() == 1 ? "El bien se queda" : "Los " + sel.size() + " bienes se quedan") + " de fijo con "
                        + r.getResguardanteNombre() + ".", "Quitar la marca", "Cancelar")) return;
            DialogUtil.runAsync(() -> service.marcarTemporal(r, sel, null),
                n -> {
                    sel.forEach(it -> { it.setTemporalDe(null); it.setTemporalDesde(null); });
                    alCambiar.run();
                    NotificacionUtil.exito(scene, FormatUtils.plural(sel.size(), "bien ya no es temporal", "bienes ya no son temporales"));
                },
                ex -> NotificacionUtil.error(scene, "No se pudo: " + com.sibim.util.MensajeError.de(ex)));
            return;
        }
        List<Resguardo> todos = allData;
        boolean todos2 = r.getItems() != null && sel.size() == r.getItems().size();
        DialogUtil.runAsync(() -> service.deQuienEran(r, sel, todos),
            propuesta -> pedirDeQuien(r, sel, propuesta, todos2).ifPresent(quien -> DialogUtil.runAsync(
                () -> service.separarComoEncargado(r, sel, quien),
                queda -> {
                    if (queda.getId().equals(r.getId())) {
                        sel.forEach(it -> { it.setTemporalDe(quien); it.setTemporalDesde(java.time.LocalDate.now()); });
                        alCambiar.run();
                        NotificacionUtil.exito(scene, FormatUtils.plural(sel.size(), "bien queda temporal", "bienes quedan temporales")
                            + ": aparecen en Inicio › Por hacer hasta que se pasen a quien llegue");
                    } else {
                        alSalir.accept(sel);
                        NotificacionUtil.exito(scene, FormatUtils.plural(sel.size(), "bien pasó", "bienes pasaron") + " al resguardo "
                            + queda.getNumero() + " de " + queda.getResguardanteNombre() + " como encargado; " + r.getNumero()
                            + " se queda con lo suyo. Reimprime los dos para firma");
                    }
                },
                ex -> NotificacionUtil.error(scene, "No se pudo: " + com.sibim.util.MensajeError.de(ex)))),
            ex -> NotificacionUtil.error(scene, "No se pudo: " + com.sibim.util.MensajeError.de(ex)));
    }

    private static java.util.Optional<String> pedirDeQuien(Resguardo r, List<ResguardoItem> sel, String propuesta, boolean todos) {
        Dialog<ButtonType> d = new Dialog<>();
        DialogUtil.applyOwner(d);
        d.setTitle("Temporal");
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.getDialogPane().setPrefWidth(520);
        DialogUtil.applyStylesheet(d.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2c-clock-outline", "Temporal",
            r.getResguardanteNombre() + " " + (sel.size() == 1 ? "lo tiene" : "los tiene") + " en lo que llega quien ocupe el puesto",
            AppColors.PRIMARY, AppColors.PRIMARY_D);
        Label cuales = new Label(sel.stream().map(it -> java.util.Objects.requireNonNullElse(it.getProductoCodigo(), "—"))
            .collect(java.util.stream.Collectors.joining(", ")));
        cuales.setWrapText(true);
        cuales.getStyleClass().add("dlg-detail-value");
        TextField deQuien = new TextField(propuesta);
        deQuien.setId("deQuien");
        deQuien.setPromptText("Nombre · cargo de quien los tenía");
        deQuien.getStyleClass().add("form-input");
        Label nota = new Label((propuesta.isBlank()
            ? "Escribe de quién eran (su nombre y su cargo): es el puesto que esperan."
            : "Así decía su resguardo anterior; corrígelo si hace falta.")
            + (todos ? "" : "\n\nVan a un resguardo aparte de " + r.getResguardanteNombre() + " como ENCARGADO; lo suyo se queda en "
                + r.getNumero() + ". Después reimprime los dos para firma."));
        nota.getStyleClass().add("muted-sm");
        nota.setWrapText(true);
        VBox cuerpo = new VBox(8, cuales, DialogUtil.fieldLabel("Esperan a quien ocupe el puesto de *"), deQuien, nota);
        cuerpo.setPadding(new Insets(4, 22, 14, 22));
        d.getDialogPane().setContent(new VBox(10, header, cuerpo));
        Button ok = (Button) d.getDialogPane().lookupButton(ButtonType.OK);
        ok.setText(sel.size() == 1 ? "Marcar temporal" : "Marcar los " + sel.size());
        ok.getStyleClass().add("dialog-ok-btn");
        ok.disableProperty().bind(deQuien.textProperty().isEmpty());
        Platform.runLater(deQuien::requestFocus);
        return d.showAndWait().filter(b -> b == ButtonType.OK).map(b -> deQuien.getText().trim()).filter(t -> !t.isEmpty());
    }

    @FXML
    private void onCancelar() {
        if (!com.sibim.session.Permisos.gestionaDocumentos()) return;
        Resguardo sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) return;
        if (!sel.isActivo()) { NotificacionUtil.advertencia(rootPane.getScene(), "El resguardo ya está cancelado"); return; }
        if (!ConfirmacionUtil.elegirPeligro("Cancelar resguardo",
                "¿Cancelar el resguardo " + sel.getNumero() + "?\nEsta acción no se puede deshacer.", "Cancelar el resguardo", "No, volver"))
            return;
        DialogUtil.runAsync(
            () -> { service.cancelar(sel.getId()); return null; },
            v -> { NotificacionUtil.exito(rootPane.getScene(), "Resguardo cancelado"); loadData(); },
            e -> NotificacionUtil.error(rootPane.getScene(), "No se pudo cancelar el resguardo")
        );
    }
}
