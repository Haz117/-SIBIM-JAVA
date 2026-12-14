package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.service.PrestamoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.CeldaDosLineas;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class PrestamosController extends BaseDocumentController<Prestamo> {

    @FXML private Label   lblStatActivos;
    @FXML private Label   lblStatVencidos;
    @FXML private Label   lblStatDevueltos;
    @FXML private Label   lblStatTotal;
    @FXML private VBox    statCardActivos;
    @FXML private VBox    statCardVencidos;
    @FXML private VBox    statCardDevueltos;
    @FXML private VBox    statCardTotal;
    @FXML private TableColumn<Prestamo, String> colNumero;
    @FXML private TableColumn<Prestamo, String> colBien;
    @FXML private TableColumn<Prestamo, String> colAreaDestino;
    @FXML private TableColumn<Prestamo, String> colResponsable;
    @FXML private TableColumn<Prestamo, LocalDate> colFechaPrevista;
    @FXML private TableColumn<Prestamo, String> colEstado;
    @FXML private Button      btnNuevo;
    @FXML private Button      btnDevolver;
    @FXML private Button      btnAmpliar;
    @FXML private ComboBox<String>  estadoFilter;
    @FXML private ToggleButton      btnKanban;
    @FXML private HBox              kanbanBoard;

    private final PrestamoService  service         = new PrestamoService();
    private final ProductoService  productoService = new ProductoService();
    private List<Prestamo> allData   = List.of();
    /** The bien of each préstamo, for the search by número anterior and serie. */
    private volatile java.util.Map<String, Producto> bienPorId = java.util.Map.of();
    private boolean        kanbanMode = false;

    // ── BaseDocumentController hooks ─────────────────────────────────────────

    @Override
    protected void setupColumns() {
        // 3-dic-2026 («A», as Resguardos): two lines a row. The bien with its número and what it
        // was lent for; the área that has it with the one that lent it; the person with the
        // cargo; how long until it comes back. One line cut all of them at 1366 px.
        // 4-dic-2026, as in Bienes: the icon of the bien's categoría in its color, the building of
        // the área, the calendar of the date and a drawing in each title and each estado.
        colBien.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProductoNombre()));
        CeldaDosLineas.instalar(colBien, p -> {
            Producto b = bienPorId.get(p.getProductoId());
            return CeldaDosLineas.Lineas.conCodigo(p.getProductoNombre(), p.getProductoCodigo(), p.getMotivo())
                .conCategoria(b != null ? b.getCategoriaNombre() : null, b != null ? b.getCategoriaColor() : null)
                .conIconoAbajo("mdi2b-barcode");
        }, true);
        colAreaDestino.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAreaDestino()));
        CeldaDosLineas.instalar(colAreaDestino, p -> CeldaDosLineas.Lineas.de(p.getAreaDestino(),
            p.getAreaOrigen() == null || p.getAreaOrigen().isBlank() ? null : "de " + p.getAreaOrigen())
            .conIconoArriba("mdi2o-office-building-outline"), false);
        colResponsable.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getResponsableNombre()));
        FichaPersona.columnaDeNombre(colResponsable, Prestamo::getResponsableCargo);
        colFechaPrevista.setCellValueFactory(c -> new javafx.beans.property.SimpleObjectProperty<>(
            c.getValue().getFechaDevolucionPrevista()));
        CeldaDosLineas.instalar(colFechaPrevista, p -> seDevuelve(p, LocalDate.now()).conIconoAbajo(
            !Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()) && estaVencido(p) ? "mdi2c-calendar-alert" : "mdi2c-calendar-outline"), false);
        colNumero.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNumero()));
        CeldaDosLineas.instalar(colNumero, p -> CeldaDosLineas.Lineas.de(p.getNumero(),
            p.getFechaPrestamo() == null ? null : "prestado el " + diaYMes(p.getFechaPrestamo())), false);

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
                Prestamo p = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (p == null) { setGraphic(null); setTooltip(null); return; }
                Estado e = estadoDe(p);
                pastilla.setText(e.palabra());
                pastilla.getStyleClass().setAll("label", "cell-badge", e.clase());
                com.sibim.util.ConIconos.pastilla(pastilla, e.icono());
                pastilla.setAccessibleText(e.palabra() + ". " + e.explicacion());
                tip.setText(e.explicacion());
                setTooltip(tip);
                setGraphic(pastilla);
            }
        });
        table.setRowFactory(tv -> new TableRow<>() {
            @Override protected void updateItem(Prestamo p, boolean empty) {
                super.updateItem(p, empty);
                getStyleClass().removeAll("row-warning");
                if (!empty && p != null && p.isVencidoCalc()) getStyleClass().add("row-warning");
            }
        });
        com.sibim.util.ConIconos.titulo(colBien, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colAreaDestino, "mdi2o-office-building-outline");
        com.sibim.util.ConIconos.titulo(colResponsable, "mdi2a-account-outline");
        com.sibim.util.ConIconos.titulo(colFechaPrevista, "mdi2c-calendar-outline");
        com.sibim.util.ConIconos.titulo(colNumero, "mdi2f-file-document-outline");
        com.sibim.util.ConIconos.titulo(colEstado, "mdi2c-clipboard-check-outline");
    }

    /** Estado in a word, its pill and what it means on hover. «Prestado» was «Activo». */
    record Estado(String palabra, String clase, String explicacion) {
        /** Its drawing before the word (4-dic-2026), the same as its tab's. */
        String icono() {
            return switch (palabra) {
                case "Devuelto" -> "mdi2u-undo-variant";
                case "Vencido" -> "mdi2c-calendar-alert";
                // Comodatos says its estado with this one too.
                case "Vigente" -> "mdi2h-handshake-outline";
                case "Concluido" -> "mdi2c-check-circle-outline";
                case "Rescindido" -> "mdi2c-cancel";
                default -> "mdi2c-cube-send";
            };
        }
    }

    static final String PRESTADOS = "Prestados", VENCIDOS = "Vencidos", DEVUELTOS = "Devueltos";

    static Estado estadoDe(Prestamo p) {
        if (Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()))
            return new Estado("Devuelto", "cell-badge-muted", "Devuelto: ya regresó al área que lo prestó");
        if (estaVencido(p))
            return new Estado("Vencido", "cell-badge-warning", "Vencido: ya pasó el día en que debía regresar");
        return new Estado("Prestado", "cell-badge-indigo", "Prestado: está en el área que lo pidió y aún no vence");
    }

    static boolean estaVencido(Prestamo p) {
        return p.isVencidoCalc() || Prestamo.ESTADO_VENCIDO.equals(p.getEstado());
    }

    /** «15 dic 2026» and below «faltan 12 días», «venció ayer» (in amber) or «devuelto el 14 nov». */
    static CeldaDosLineas.Lineas seDevuelve(Prestamo p, LocalDate hoy) {
        LocalDate f = p.getFechaDevolucionPrevista();
        String arriba = f == null ? "Sin fecha" : ResguardosController.fechaCorta(f);
        if (Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()))
            return CeldaDosLineas.Lineas.de(arriba, p.getFechaDevolucionReal() == null ? "devuelto"
                : "devuelto el " + diaYMes(p.getFechaDevolucionReal()));
        if (f == null) return CeldaDosLineas.Lineas.de(arriba, null);
        return cuantoFalta(f, hoy, "se devuelve hoy");
    }

    /** «faltan 12 días», «falta 1 día», {@code hoyDice}, «venció ayer», «venció hace 3 días». */
    static CeldaDosLineas.Lineas cuantoFalta(LocalDate f, LocalDate hoy, String hoyDice) {
        String arriba = ResguardosController.fechaCorta(f);
        long dias = java.time.temporal.ChronoUnit.DAYS.between(hoy, f);
        if (dias < 0)
            return CeldaDosLineas.Lineas.de(arriba, dias == -1 ? "venció ayer"
                : "venció hace " + FormatUtils.plural(-dias, "día", "días")).marcada(CeldaDosLineas.TARDE);
        if (dias == 0) return CeldaDosLineas.Lineas.de(arriba, hoyDice);
        return CeldaDosLineas.Lineas.de(arriba, dias == 1 ? "falta 1 día" : "faltan " + FormatUtils.miles(dias) + " días");
    }

    private static final DateTimeFormatter DIA_Y_MES =
        DateTimeFormatter.ofPattern("d MMM", java.util.Locale.forLanguageTag("es-MX"));

    /** «1 dic». */
    static String diaYMes(LocalDate d) {
        return d == null ? "" : d.format(DIA_Y_MES).replace(".", "");
    }

    /** «5 prestados · 1 vencido · 1 devuelto», without the ones there are none of. */
    static String totales(List<Prestamo> todos) {
        long devueltos = todos.stream().filter(p -> Prestamo.ESTADO_DEVUELTO.equals(p.getEstado())).count();
        long vencidos = todos.stream().filter(p -> !Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()) && estaVencido(p)).count();
        long prestados = todos.size() - devueltos - vencidos;
        List<String> partes = new java.util.ArrayList<>();
        if (prestados > 0) partes.add(FormatUtils.plural(prestados, "prestado", "prestados"));
        if (vencidos > 0) partes.add(FormatUtils.plural(vencidos, "vencido", "vencidos"));
        if (devueltos > 0) partes.add(FormatUtils.plural(devueltos, "devuelto", "devueltos"));
        return partes.isEmpty() ? "Sin préstamos" : String.join(" · ", partes);
    }

    @Override protected String totalesEnPalabras() { return totales(allData); }

    @Override protected ComboBox<String> filtroDeEstado() { return estadoFilter; }

    @Override
    protected void onInitialize() {
        if (estadoFilter != null) {
            estadoFilter.getItems().addAll(TODOS_LOS_ESTADOS, PRESTADOS, VENCIDOS, DEVUELTOS);
            estadoFilter.setValue(TODOS_LOS_ESTADOS);
            estadoFilter.valueProperty().addListener((obs, o, n) -> applyFilter());
            estadoFilter.valueProperty().addListener((obs, o, n) -> updateStatHighlight(n));
            setupStatCardFilters();
            // The tabs are the estado list (4-dic-2026): it is no longer shown; the cards, the
            // saved filter and «Limpiar» still set it, and it sets the tab.
            pestana(TODOS_LOS_ESTADOS, "mdi2f-format-list-bulleted", "Todos", "Todos los préstamos",
                com.sibim.util.Pestanas.Tono.NORMAL, p -> true);
            pestana(PRESTADOS, "mdi2c-cube-send", "Prestados", "En el área que lo pidió y aún no vencen",
                com.sibim.util.Pestanas.Tono.NORMAL, p -> enEstado(p, PRESTADOS));
            pestana(VENCIDOS, "mdi2c-calendar-alert", "Vencidos", "Ya pasó el día en que debían regresar",
                com.sibim.util.Pestanas.Tono.AVISO, p -> enEstado(p, VENCIDOS));
            pestana(DEVUELTOS, "mdi2u-undo-variant", "Devueltos", "Ya regresaron al área que los prestó",
                com.sibim.util.Pestanas.Tono.GRIS, p -> enEstado(p, DEVUELTOS));
            estadoFilter.valueProperty().addListener((obs, o, n) -> elegirPestana(n));
            estadoFilter.setVisible(false);
            estadoFilter.setManaged(false);
        }
        // Offline they work from this PC's copy (OfflineDocs); only demo mode has none.
        boolean offline = DatabaseConfig.isDemoMode();
        // Patrimonio, and a secretario inside his own secretaría.
        boolean canCreate = com.sibim.session.Permisos.prestaBienes() && !offline;
        if (btnNuevo != null) { btnNuevo.setVisible(canCreate); btnNuevo.setManaged(canCreate); }
        if (btnDevolver != null) { btnDevolver.setVisible(canCreate); btnDevolver.setManaged(canCreate); }
        if (btnAmpliar != null) { btnAmpliar.setVisible(canCreate); btnAmpliar.setManaged(canCreate); }
        actualizarSolicitudes();
        if (offline) {
            Platform.runLater(() -> {
                if (rootPane.getScene() != null)
                    NotificacionUtil.advertencia(rootPane.getScene(),
                        "Préstamos no está disponible en modo demo");
            });
        }
        setupFiltros("Por la fecha del préstamo", btnKanban);
        setupSearchListener();

        table.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                table.getSelectionModel().clearSelection(); ev.consume(); return;
            }
            Prestamo sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) return;
            switch (ev.getCode()) {
                case ENTER  -> { mostrarDetalle(sel); ev.consume(); }
                case DELETE -> { onDevolver(); ev.consume(); }
                default     -> {}
            }
        });

        if (rootPane != null && canCreate) {
            rootPane.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == KeyCode.N && ev.isControlDown()) {
                    onNuevoPrestamo(); ev.consume();
                }
            });
        }

        if (btnKanban != null) {
            btnKanban.selectedProperty().addListener((obs, ov, nv) -> {
                kanbanMode = nv;
                if (table != null)       { table.setVisible(!nv); table.setManaged(!nv); }
                if (kanbanBoard != null) { kanbanBoard.setVisible(nv); kanbanBoard.setManaged(nv); }
                // Icon-only before made this ambiguous — same glyph stayed on
                // screen whether you were about to switch TO kanban or back
                // to the table, with no label to disambiguate. Swap both the
                // icon and the text so "how do I get back to the table" has
                // an obvious answer.
                btnKanban.setText(nv ? "Ver como tabla" : "Vista Kanban");
                // With its class, like the FXML one: the bare icon came out without size, and
                // white on the pressed button (19-kanban.css), so «Ver como tabla» had none.
                FontIcon icono = new FontIcon(nv ? "mdi2t-table" : "mdi2v-view-column-outline");
                icono.getStyleClass().add("btn-icon");
                btnKanban.setGraphic(icono);
                btnKanban.setTooltip(new Tooltip(nv
                    ? "Volver a la vista de tabla"
                    : "Ver préstamos por columnas de estado (Prestados / Vencidos / Devueltos)"));
                if (nv) buildKanbanBoard(data);
            });
        }
        if (kanbanBoard != null) { kanbanBoard.setVisible(false); kanbanBoard.setManaged(false); }

        restoreFilterPrefs();
        Platform.runLater(() -> { if (searchField != null) searchField.requestFocus(); });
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
    protected void setupButtonState() {
        super.setupButtonState();
        // With several selected, they act on the open ones among them.
        javafx.beans.binding.BooleanBinding sinAbiertos = javafx.beans.binding.Bindings.createBooleanBinding(
            () -> abiertos(table.getSelectionModel().getSelectedItems()).isEmpty(),
            table.getSelectionModel().getSelectedItems());
        if (btnDevolver != null) btnDevolver.disableProperty().bind(sinAbiertos);
        if (btnAmpliar != null) btnAmpliar.disableProperty().bind(sinAbiertos);
    }

    static List<Prestamo> abiertos(java.util.Collection<Prestamo> sel) {
        return sel.stream().filter(p -> p != null && !Prestamo.ESTADO_DEVUELTO.equals(p.getEstado())).toList();
    }

    /** For the PDF, the Excel and the dialogs: «TES/58 · LIBRERO». */
    static String bienConCodigo(String codigo, String nombre) {
        if (codigo == null || codigo.isBlank()) return nombre;
        return codigo + " · " + (nombre != null ? nombre : "");
    }

    /** Everything the search looks in: folio, bien, código, número anterior, serie,
     *  who received it, cargo, both áreas and the motivo. */
    static String textoDeBusqueda(Prestamo p, Producto bien) {
        StringBuilder sb = new StringBuilder();
        for (String t : new String[]{p.getNumero(), p.getProductoCodigo(), p.getProductoNombre(), p.getResponsableNombre(),
                p.getResponsableCargo(), p.getAreaOrigen(), p.getAreaDestino(), p.getMotivo()})
            if (t != null) sb.append(t).append(' ');
        if (bien != null) {
            String anterior = com.sibim.util.ProductoUtils.inventarioAnterior(bien);
            if (anterior != null) sb.append(anterior).append(' ');
            if (bien.getNumeroSerie() != null) sb.append(bien.getNumeroSerie());
        }
        return sb.toString();
    }

    @Override
    protected List<Prestamo> fetchAll() throws Exception {
        service.actualizarVencidos();
        bienPorId = productoService.getAll().stream()
            .collect(java.util.stream.Collectors.toMap(Producto::getId, p -> p, (a, b) -> a));
        return service.getAll();
    }

    @Override
    protected void onDataLoaded(List<Prestamo> list) {
        allData = list;
        applyFilter();
        long activos   = list.stream().filter(p -> Prestamo.ESTADO_ACTIVO.equals(p.getEstado()) && !estaVencido(p)).count();
        long vencidos  = list.stream().filter(p -> Prestamo.ESTADO_VENCIDO.equals(p.getEstado()) || p.isVencidoCalc()).count();
        long devueltos = list.stream().filter(p -> Prestamo.ESTADO_DEVUELTO.equals(p.getEstado())).count();
        AnimationUtils.animateCount(lblStatActivos,   activos,            700);
        AnimationUtils.animateCount(lblStatVencidos,  vencidos,           700);
        AnimationUtils.animateCount(lblStatDevueltos, devueltos,          700);
        AnimationUtils.animateCount(lblStatTotal,     (long) list.size(), 700);
        AnimationUtils.staggeredFadeInUp(
            List.of(statCardActivos, statCardVencidos, statCardDevueltos, statCardTotal), 280, 55);
    }

    @Override
    protected File doExportPdf(Prestamo item) throws Exception { return service.exportarPdf(item); }

    @Override
    protected String getLoadErrorMessage() { return "No se pudieron cargar los préstamos"; }
    @Override protected String emptyStateIcon()     { return "mdi2c-cube-send"; }
    @Override protected String emptyStateTitle()    { return "Sin préstamos activos"; }
    @Override protected String emptyStateSubtitle() { return SessionManager.isAdmin()
        ? "Registra préstamos temporales de bienes entre áreas"
        : com.sibim.session.Permisos.prestaBienes()
            ? "Registra préstamos temporales entre las áreas de tu secretaría"
            : "Los préstamos los registran Patrimonio y los secretarios; aquí ves los de tu área"; }

    @Override
    protected void onTableDoubleClick(Prestamo item) { mostrarDetalle(item); }

    @Override
    protected ContextMenu buildContextMenu() {
        ContextMenu cm = new ContextMenu();
        MenuItem miDev = new MenuItem("Registrar devolución");
        miDev.setGraphic(new FontIcon("mdi2c-check-circle-outline"));
        miDev.setOnAction(e -> onDevolver());
        MenuItem miAmpliar = new MenuItem("Ampliar plazo…");
        miAmpliar.setGraphic(new FontIcon("mdi2c-calendar-clock"));
        miAmpliar.setOnAction(e -> onAmpliar());
        MenuItem miPdf = new MenuItem("Exportar comprobante PDF");
        miPdf.setGraphic(new FontIcon("mdi2f-file-pdf-box"));
        miPdf.setOnAction(e -> onExportarPdf());
        if (com.sibim.session.Permisos.prestaBienes()) cm.getItems().addAll(miDev, miAmpliar, new SeparatorMenuItem());
        cm.getItems().add(miPdf);
        addLoteExportItem(cm);
        return cm;
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private void setupStatCardFilters() {
        makeStatFilter(statCardActivos,   PRESTADOS);
        makeStatFilter(statCardVencidos,  VENCIDOS);
        makeStatFilter(statCardDevueltos, DEVUELTOS);
        makeStatFilter(statCardTotal,     TODOS_LOS_ESTADOS);
    }

    private void makeStatFilter(VBox card, String filterVal) {
        if (card == null || estadoFilter == null) return;
        card.getStyleClass().add("rich-stat-card-clickable");
        card.setOnMouseClicked(e -> {
            String cur = estadoFilter.getValue();
            estadoFilter.setValue(filterVal.equals(cur) ? TODOS_LOS_ESTADOS : filterVal);
        });
        AccessibilityUtils.asButton(card, "Filtro rápido: " + filterVal);
    }

    private void updateStatHighlight(String estado) {
        for (VBox c : List.of(statCardActivos, statCardVencidos, statCardDevueltos, statCardTotal)) {
            if (c != null) c.getStyleClass().remove("rich-stat-card-filter-active");
        }
        VBox active = estado == null ? null : switch (estado) {
            case PRESTADOS -> statCardActivos;
            case VENCIDOS  -> statCardVencidos;
            case DEVUELTOS -> statCardDevueltos;
            default        -> null;
        };
        if (active != null) active.getStyleClass().add("rich-stat-card-filter-active");
    }

    @Override protected boolean isFilterActive() {
        return super.isFilterActive() || (estadoFilter != null && !TODOS_LOS_ESTADOS.equals(estadoFilter.getValue()));
    }

    /** A tab was clicked: it is the estado list that filters. */
    @Override protected void alCambiarPestana(String clave) {
        if (estadoFilter != null) estadoFilter.setValue(clave);
    }

    static boolean enEstado(Prestamo p, String estado) {
        return estado == null ? true : switch (estado) {
            case PRESTADOS -> Prestamo.ESTADO_ACTIVO.equals(p.getEstado()) && !estaVencido(p);
            case VENCIDOS  -> !Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()) && estaVencido(p);
            case DEVUELTOS -> Prestamo.ESTADO_DEVUELTO.equals(p.getEstado());
            default        -> true;
        };
    }

    @Override protected void clearFilters() {
        super.clearFilters();
        if (estadoFilter != null) estadoFilter.setValue(TODOS_LOS_ESTADOS);
    }

    @Override protected boolean filtraPorArea() { return true; }

    /** Lent from one área to another: it shows under either. */
    @Override protected List<String> areasDe(Prestamo p) {
        List<String> areas = new java.util.ArrayList<>();
        if (p.getAreaOrigen() != null) areas.add(p.getAreaOrigen());
        if (p.getAreaDestino() != null) areas.add(p.getAreaDestino());
        return areas;
    }

    @Override
    protected void applyFilter() {
        String q      = searchField != null ? searchField.getText() : "";
        String estado = estadoFilter != null ? estadoFilter.getValue() : TODOS_LOS_ESTADOS;
        LocalDate desde = dpDesde != null ? dpDesde.getValue() : null;
        LocalDate hasta = dpHasta != null ? dpHasta.getValue() : null;
        List<Prestamo> filtered = allData.stream()
            .filter(p -> {
                LocalDate f = p.getFechaPrestamo();
                if (desde != null && (f == null || f.isBefore(desde))) return false;
                if (hasta != null && (f == null || f.isAfter(hasta))) return false;
                return true;
            })
            .filter(this::coincideArea)
            .toList();
        // Without accents, every word, the ones that start with it first (as in Resguardos).
        java.util.Map<String, Producto> bienes = bienPorId;
        filtered = DialogUtil.coincidencias(filtered, p -> textoDeBusqueda(p, bienes.get(p.getProductoId())), q);
        // Each tab with how many it has with the other filters; then the chosen estado (its
        // tab first: the cards and «Limpiar» set the list, which may be heard before the tab).
        elegirPestana(estado);
        filtered = enLaPestana(filtered);
        if (estadoFilter == null || pestanaElegida() == null)
            filtered = filtered.stream().filter(p -> enEstado(p, estado)).toList();
        data.setAll(filtered);
        updateCount(filtered.size(), allData.size());
        saveFilterPrefs(q, estado, desde, hasta);
        if (kanbanMode) buildKanbanBoard(data);
    }

    private void buildKanbanBoard(java.util.Collection<Prestamo> items) {
        if (kanbanBoard == null) return;
        kanbanBoard.getChildren().clear();
        kanbanBoard.setSpacing(10);
        kanbanBoard.setFillHeight(true);

        String[][] cols = {
            { "ACTIVO",   "Prestados", "kanban-col-teal",   "mdi2s-swap-horizontal" },
            { "VENCIDO",  "Vencidos",  "kanban-col-amber",  "mdi2a-alert-circle-outline" },
            { "DEVUELTO", "Devueltos", "kanban-col-indigo", "mdi2c-check-all" }
        };

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yy");
        for (String[] col : cols) {
            String estado = col[0], label = col[1], styleClass = col[2], icon = col[3];
            List<Prestamo> colItems = items.stream()
                // A late one only under «Vencidos» (it was under both).
                .filter(p -> "VENCIDO".equals(estado) ? !Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()) && estaVencido(p)
                    : "ACTIVO".equals(estado) ? Prestamo.ESTADO_ACTIVO.equals(p.getEstado()) && !estaVencido(p)
                    : estado.equals(p.getEstado()))
                .toList();

            VBox column = new VBox(8);
            column.getStyleClass().addAll("kanban-column", styleClass);
            column.setPadding(new Insets(12));
            HBox.setHgrow(column, Priority.ALWAYS);

            HBox colHeader = new HBox(8);
            colHeader.setAlignment(Pos.CENTER_LEFT);
            FontIcon colIcon = new FontIcon(icon);
            colIcon.setIconSize(14); colIcon.getStyleClass().add("kanban-col-icon");
            Label colLabel = new Label(label); colLabel.getStyleClass().add("kanban-col-title");
            Region sp = new Region(); HBox.setHgrow(sp, Priority.ALWAYS);
            Label colCount = new Label(String.valueOf(colItems.size()));
            colCount.getStyleClass().add("kanban-col-count");
            // Sample B (4-dic-2026): without the stripe, the column's color goes in a small circle
            // behind its icon and in the pill of its count (19-kanban.css).
            StackPane chip = new StackPane(colIcon);
            chip.getStyleClass().add("kanban-col-chip");
            colHeader.getChildren().addAll(chip, colLabel, sp, colCount);
            column.getChildren().add(colHeader);

            ScrollPane colScroll = new ScrollPane();
            colScroll.setFitToWidth(true);
            colScroll.setFitToHeight(true);
            colScroll.getStyleClass().add("kanban-col-scroll");
            VBox.setVgrow(colScroll, Priority.ALWAYS);
            VBox cards = new VBox(6);
            cards.setPadding(new Insets(4, 0, 4, 0));
            VBox.setVgrow(cards, Priority.ALWAYS);

            if (colItems.isEmpty()) {
                // A single small, pale label at the top of an otherwise empty
                // column reads as unfinished/broken rather than "no data" —
                // center an icon + message in the available space instead,
                // matching the empty-state treatment used on every other
                // list screen in the app.
                FontIcon emptyIcon = new FontIcon(icon);
                emptyIcon.setIconSize(28);
                emptyIcon.getStyleClass().add("kanban-empty-icon");
                Label empty = new Label("Sin préstamos");
                empty.getStyleClass().add("kanban-empty");
                VBox emptyBox = new VBox(8, emptyIcon, empty);
                emptyBox.setAlignment(Pos.CENTER);
                emptyBox.setFillWidth(true);
                VBox.setVgrow(emptyBox, Priority.ALWAYS);
                cards.setAlignment(Pos.CENTER);
                cards.getChildren().add(emptyBox);
            } else {
                for (Prestamo p : colItems) {
                    VBox card = new VBox(4);
                    card.getStyleClass().add("kanban-card");
                    card.setPadding(new Insets(10, 12, 10, 12));
                    card.setCursor(javafx.scene.Cursor.HAND);

                    Label lblBien  = new Label(p.getProductoNombre() != null ? p.getProductoNombre() : "—");
                    lblBien.getStyleClass().add("kanban-card-title"); lblBien.setWrapText(true);
                    Label lblFolio = new Label(p.getNumero() != null ? p.getNumero() : "—");
                    lblFolio.getStyleClass().add("kanban-card-folio");
                    Label lblResp  = new Label(p.getResponsableNombre() != null ? p.getResponsableNombre() : "—");
                    lblResp.getStyleClass().add("kanban-card-meta");
                    String fechaStr = p.getFechaDevolucionPrevista() != null
                        ? "Dev. " + p.getFechaDevolucionPrevista().format(fmt) : "";
                    Label lblFecha = new Label(fechaStr);
                    lblFecha.getStyleClass().add("kanban-card-meta");
                    if (p.isVencidoCalc() && !fechaStr.isEmpty())
                        lblFecha.getStyleClass().add("kanban-card-overdue");

                    card.getChildren().addAll(lblBien, lblFolio, lblResp);
                    if (!fechaStr.isEmpty()) card.getChildren().add(lblFecha);
                    card.setOnMouseClicked(e -> { if (e.getClickCount() >= 1) mostrarDetalle(p); });
                    AccessibilityUtils.asButton(card, "Préstamo " + lblFolio.getText() + ", " + lblBien.getText() + " — ver detalle");
                    cards.getChildren().add(card);
                }
            }
            colScroll.setContent(cards);
            column.getChildren().add(colScroll);
            kanbanBoard.getChildren().add(column);
        }
    }

    // ── FXML actions ─────────────────────────────────────────────────────────

    @FXML
    private void onNuevoPrestamo() {
        javafx.scene.Scene scene = rootPane.getScene();
        com.sibim.controller.dialogs.PrestarDialog.abrir(scene, List.of(), hechos -> {
            loadData();
            com.sibim.controller.dialogs.PrestarDialog.avisar(scene, hechos, this::loadData);
        });
    }

    private static String renglon(Prestamo p) {
        return p.getNumero() + " · " + bienConCodigo(p.getProductoCodigo(), p.getProductoNombre());
    }

    /** One or several (the open ones among the selected): the day they came back, with Deshacer. */
    @FXML
    private void onDevolver() {
        if (!com.sibim.session.Permisos.prestaBienes()) return;
        List<Prestamo> cuales = abiertos(table.getSelectionModel().getSelectedItems());
        if (cuales.isEmpty()) return;
        javafx.scene.Scene scene = rootPane.getScene();
        com.sibim.controller.dialogs.PedirFecha.pedir("mdi2c-check-circle-outline",
                cuales.size() == 1 ? "Registrar devolución" : "Registrar devolución de " + cuales.size(),
                "El bien regresó a su área", cuales.stream().map(PrestamosController::renglon).toList(),
                "Fecha en que lo devolvieron", LocalDate.now(), LocalDate.now(), List.of(),
                f -> cuales.stream().map(p -> PrestamoService.fechaDeDevolucionInvalida(p, f))
                    .filter(java.util.Objects::nonNull).findFirst().orElse(null),
                cuales.size() == 1 ? "Confirmar devolución" : "Devolver los " + cuales.size())
            .ifPresent(fecha -> DialogUtil.runAsync(
                () -> { for (Prestamo p : cuales) service.devolver(p.getId(), fecha); return true; },
                v -> {
                    loadData();
                    NotificacionUtil.exitoConAccion(scene,
                        cuales.size() == 1 ? "Devolución de " + cuales.get(0).getNumero() + " registrada"
                            : cuales.size() + " devoluciones registradas", "Deshacer",
                        () -> DialogUtil.runAsync(() -> { for (Prestamo p : cuales) service.deshacerDevolucion(p); return true; },
                            x -> { loadData(); NotificacionUtil.info(scene, "Se deshizo la devolución"); },
                            e -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(e))));
                },
                e -> { loadData(); NotificacionUtil.error(scene, "No se pudo registrar la devolución: " + com.sibim.util.MensajeError.de(e)); }));
    }

    /** The bien stays a little longer: a new date for the open ones selected, with Deshacer. */
    @FXML
    private void onAmpliar() {
        if (!com.sibim.session.Permisos.prestaBienes()) return;
        List<Prestamo> cuales = abiertos(table.getSelectionModel().getSelectedItems());
        if (cuales.isEmpty()) return;
        javafx.scene.Scene scene = rootPane.getScene();
        LocalDate base = cuales.stream().map(Prestamo::getFechaDevolucionPrevista).filter(java.util.Objects::nonNull)
            .max(LocalDate::compareTo).filter(f -> f.isAfter(LocalDate.now())).orElse(LocalDate.now());
        com.sibim.controller.dialogs.PedirFecha.pedir("mdi2c-calendar-clock",
                "Ampliar plazo", "Se queda más tiempo en el área que lo recibió",
                cuales.stream().map(p -> renglon(p) + " · hasta " + FormatUtils.formatDate(p.getFechaDevolucionPrevista())).toList(),
                "Nueva fecha de devolución", base.plusWeeks(1), base,
                List.of(new Object[]{"1 semana más", 7}, new Object[]{"2 semanas más", 14}, new Object[]{"1 mes más", 30}),
                f -> f == null || !f.isAfter(LocalDate.now()) ? "La nueva fecha debe ser posterior a hoy" : null,
                "Ampliar plazo")
            .ifPresent(fecha -> DialogUtil.runAsync(
                () -> { for (Prestamo p : cuales) service.ampliar(p, fecha); return true; },
                v -> {
                    loadData();
                    NotificacionUtil.exitoConAccion(scene,
                        (cuales.size() == 1 ? cuales.get(0).getNumero() : cuales.size() + " préstamos") + ": se devuelve el "
                            + FormatUtils.formatDate(fecha), "Deshacer",
                        () -> DialogUtil.runAsync(() -> { for (Prestamo p : cuales) service.deshacerAmpliacion(p); return true; },
                            x -> { loadData(); NotificacionUtil.info(scene, "Se deshizo: vuelve a su fecha anterior"); },
                            e -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(e))));
                },
                e -> { loadData(); NotificacionUtil.error(scene, "No se pudo ampliar el plazo: " + com.sibim.util.MensajeError.de(e)); }));
    }

    @FXML
    private void onExportarExcel() {
        doListExport(() -> ReporteService.getInstance().exportPrestamosExcel(exportTarget()), "No se pudo exportar el Excel");
    }

    @FXML
    private void onExportarCsv() {
        doListExport(() -> ReporteService.getInstance().exportPrestamosCsv(exportTarget()), "No se pudo exportar el CSV");
    }

    /** «Prestado · se devuelve en 3 días», «Vencido hace 2 días», «Devuelto el 02/12/2026». */
    static String estadoLegible(Prestamo p, LocalDate hoy) {
        if (Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()))
            return "Devuelto" + (p.getFechaDevolucionReal() != null ? " el " + FormatUtils.formatDate(p.getFechaDevolucionReal()) : "");
        LocalDate f = p.getFechaDevolucionPrevista();
        if (f == null) return "Prestado";
        long dias = java.time.temporal.ChronoUnit.DAYS.between(hoy, f);
        if (dias < 0) return "Vencido hace " + FormatUtils.plural(-dias, "día", "días");
        if (dias == 0) return "Prestado · se devuelve hoy";
        return "Prestado · se devuelve en " + FormatUtils.plural(dias, "día", "días");
    }

    @Override protected void abrirDetalle(Prestamo p) { mostrarDetalle(p); }

    private void mostrarDetalle(Prestamo p) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        ButtonType btnVerBien = new ButtonType("Ver en inventario", ButtonBar.ButtonData.LEFT);
        dialog.getDialogPane().getButtonTypes().addAll(btnVerBien, ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(500);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        javafx.scene.Node verBienNode = dialog.getDialogPane().lookupButton(btnVerBien);
        if (verBienNode instanceof Button verBtn) {
            verBtn.setGraphic(new FontIcon("mdi2c-cube-outline"));
            verBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
                ev.consume();
                dialog.close();
                NavigationContext.setPendingProductId(p.getProductoId());
                if (MainController.getInstance() != null) MainController.getInstance().navigateTo("productos");
            });
        }

        HBox header = DialogUtil.gradientHeader("mdi2s-swap-horizontal",
            "Préstamo " + p.getNumero(), p.getProductoNombre(), AppColors.PRIMARY, AppColors.PRIMARY_D);
        DialogUtil.addCopyButton(header, p.getNumero());

        GridPane g = DialogUtil.formGrid(160);
        String[][] rows = {
            {"Estado:",              estadoLegible(p, LocalDate.now())},
            {"Bien:",                bienConCodigo(p.getProductoCodigo(), p.getProductoNombre())},
            {"De:",                  p.getAreaOrigen()},
            {"Prestado a:",          p.getAreaDestino()},
            {"Quién lo recibió:",    p.getResponsableNombre()
                + (p.getResponsableCargo() != null && !p.getResponsableCargo().isBlank() ? " · " + p.getResponsableCargo() : "")},
            {"Fecha del préstamo:",  p.getFechaPrestamo() != null ? FormatUtils.formatDate(p.getFechaPrestamo()) : "—"},
            {Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()) ? "Se acordó para el:" : "Se devuelve el:",
                                     p.getFechaDevolucionPrevista() != null ? FormatUtils.formatDate(p.getFechaDevolucionPrevista()) : "—"},
            {"Motivo:",              p.getMotivo() != null && !p.getMotivo().isBlank() ? p.getMotivo() : "—"},
            {"Lo registró:",         p.getCreadoPorNombre() != null ? p.getCreadoPorNombre() : "—"},
        };
        int i = 0;
        for (String[] r : rows) {
            Label k = new Label(r[0]); k.getStyleClass().add("dlg-detail-label"); k.setMinWidth(155);
            Label v = new Label(r[1]); v.getStyleClass().add("dlg-detail-value"); v.setWrapText(true);
            g.add(k, 0, i); g.add(v, 1, i++);
        }

        VBox content = new VBox(0, header, g);
        g.setPadding(new Insets(16, 22, 16, 22));
        dialog.getDialogPane().setContent(content);
        AnimationUtils.staggeredFadeInUp(List.of(header, g), 260, 70);
        dialog.showAndWait();
    }
}
