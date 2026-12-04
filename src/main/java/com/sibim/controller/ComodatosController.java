package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Comodato;
import com.sibim.model.Producto;
import com.sibim.service.ComodatoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.session.NavigationContext;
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
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import java.io.File;
import java.time.LocalDate;
import java.util.List;

public class ComodatosController extends BaseDocumentController<Comodato> {

    @FXML private Label   lblStatVigentes;
    @FXML private Label   lblStatVencidos;
    @FXML private Label   lblStatConcluidos;
    @FXML private Label   lblStatTotal;
    @FXML private VBox    statCardVigentes;
    @FXML private VBox    statCardVencidos;
    @FXML private VBox    statCardConcluidos;
    @FXML private VBox    statCardTotal;
    @FXML private TableColumn<Comodato, String> colNumero;
    @FXML private TableColumn<Comodato, String> colBien;
    @FXML private TableColumn<Comodato, String> colEntidad;
    @FXML private TableColumn<Comodato, LocalDate> colPeriodo;
    @FXML private TableColumn<Comodato, String> colEstado;
    @FXML private Button         btnNuevo;
    @FXML private Button         btnConcluir;
    @FXML private Button         btnAmpliar;
    @FXML private Button         btnRescindir;
    @FXML private ComboBox<String> estadoFilter;

    private final ComodatoService  service         = new ComodatoService();
    private final ProductoService  productoService = new ProductoService();
    private List<Comodato> allData = List.of();

    // ── BaseDocumentController hooks ─────────────────────────────────────────

    @Override
    protected void setupColumns() {
        // 3-dic-2026 («A», as Préstamos): two lines a row. The bien with its número and what
        // for; the entity with its contact below; one «Periodo» with how long is left.
        // 4-dic-2026, as in Bienes: the icon of the bien's categoría in its color, the entity
        // with a handshake and its contact after a person, the calendar of the periodo.
        colBien.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProductoNombre()));
        CeldaDosLineas.instalar(colBien, c -> {
            Producto b = c.getProductoId() != null ? bienPorId.get(c.getProductoId()) : null;
            return CeldaDosLineas.Lineas.conCodigo(c.getProductoNombre(), c.getProductoCodigo(), c.getMotivo())
                .conCategoria(b != null ? b.getCategoriaNombre() : null, b != null ? b.getCategoriaColor() : null)
                .conIconoAbajo("mdi2b-barcode");
        }, true);
        colEntidad.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEntidadReceptora()));
        CeldaDosLineas.instalar(colEntidad, c -> CeldaDosLineas.Lineas.de(c.getEntidadReceptora(), contacto(c))
            .conIcono("mdi2h-handshake-outline").conIconoAbajo("mdi2a-account-outline"), true);
        colPeriodo.setCellValueFactory(c -> new javafx.beans.property.SimpleObjectProperty<>(c.getValue().getFechaFin()));
        CeldaDosLineas.instalar(colPeriodo, c -> {
            CeldaDosLineas.Lineas l = periodo(c, LocalDate.now());
            return l.conIconoAbajo(CeldaDosLineas.TARDE.equals(l.marca()) ? "mdi2c-calendar-alert" : "mdi2c-calendar-outline");
        }, false);
        colNumero.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNumero()));
        CeldaDosLineas.instalar(colNumero, c -> CeldaDosLineas.Lineas.de(c.getNumero(), null), false);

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
                Comodato c = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (c == null) { setGraphic(null); setTooltip(null); return; }
                PrestamosController.Estado e = estadoDe(c);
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
            @Override protected void updateItem(Comodato c, boolean empty) {
                super.updateItem(c, empty);
                getStyleClass().removeAll("row-warning");
                if (!empty && c != null && c.isVencido()) getStyleClass().add("row-warning");
            }
        });
        com.sibim.util.ConIconos.titulo(colBien, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colEntidad, "mdi2h-handshake-outline");
        com.sibim.util.ConIconos.titulo(colPeriodo, "mdi2c-calendar-range");
        com.sibim.util.ConIconos.titulo(colNumero, "mdi2f-file-document-outline");
        com.sibim.util.ConIconos.titulo(colEstado, "mdi2c-clipboard-check-outline");
    }

    static final String VIGENTES = "Vigentes", VENCIDOS = "Vencidos", CONCLUIDOS = "Concluidos", RESCINDIDOS = "Rescindidos";

    /** Estado in a word; the closed ones in gray (Concluido was blue and Rescindido red). */
    static PrestamosController.Estado estadoDe(Comodato c) {
        return switch (c.getEstadoEfectivo()) {
            case Comodato.ESTADO_VENCIDO -> new PrestamosController.Estado("Vencido", "cell-badge-warning",
                "Vencido: ya pasó su fecha de término y la entidad no lo ha devuelto");
            case Comodato.ESTADO_CONCLUIDO -> new PrestamosController.Estado("Concluido", "cell-badge-muted",
                "Concluido: la entidad devolvió el bien");
            case Comodato.ESTADO_RESCINDIDO -> new PrestamosController.Estado("Rescindido", "cell-badge-muted",
                "Rescindido: terminó antes de tiempo");
            default -> new PrestamosController.Estado("Vigente", "cell-badge-indigo",
                "Vigente: la entidad lo tiene y aún no vence");
        };
    }

    /** «ROSA DEMO · PRESIDENTA DEL COMISARIADO». */
    static String contacto(Comodato c) {
        String n = c.getContactoNombre() == null ? "" : c.getContactoNombre().trim();
        String cargo = c.getContactoCargo() == null ? "" : c.getContactoCargo().trim();
        return cargo.isEmpty() ? n : n.isEmpty() ? cargo : n + " · " + cargo;
    }

    /** «1 sep 2026 – 28 feb 2027» and below «faltan 87 días», «venció hace 3 días» (in amber),
     *  «devuelto el 31 oct» or «rescindido». */
    static CeldaDosLineas.Lineas periodo(Comodato c, LocalDate hoy) {
        String del = c.getFechaInicio() == null ? "—" : ResguardosController.fechaCorta(c.getFechaInicio());
        String arriba = c.getFechaFin() == null ? "Desde el " + del : del + " – " + ResguardosController.fechaCorta(c.getFechaFin());
        if (c.isConcluido())
            return CeldaDosLineas.Lineas.de(arriba, c.getFechaDevolucionReal() == null ? "concluido"
                : "devuelto el " + PrestamosController.diaYMes(c.getFechaDevolucionReal()));
        if (c.isRescindido()) return CeldaDosLineas.Lineas.de(arriba, "rescindido");
        if (c.getFechaFin() == null) return CeldaDosLineas.Lineas.de(arriba, "sin fecha de término");
        CeldaDosLineas.Lineas falta = PrestamosController.cuantoFalta(c.getFechaFin(), hoy, "termina hoy");
        return new CeldaDosLineas.Lineas(arriba, null, falta.abajo(), falta.marca(), null);
    }

    /** «1 vigente · 1 vencido · 2 concluidos», without the ones there are none of. */
    static String totales(List<Comodato> todos) {
        java.util.Map<String, Long> por = todos.stream().collect(
            java.util.stream.Collectors.groupingBy(c -> estadoDe(c).palabra(), java.util.stream.Collectors.counting()));
        List<String> partes = new java.util.ArrayList<>();
        for (String[] e : new String[][]{{"Vigente", "vigente", "vigentes"}, {"Vencido", "vencido", "vencidos"},
                {"Concluido", "concluido", "concluidos"}, {"Rescindido", "rescindido", "rescindidos"}}) {
            long n = por.getOrDefault(e[0], 0L);
            if (n > 0) partes.add(FormatUtils.plural(n, e[1], e[2]));
        }
        return partes.isEmpty() ? "Sin comodatos" : String.join(" · ", partes);
    }

    @Override protected String totalesEnPalabras() { return totales(allData); }

    @Override protected ComboBox<String> filtroDeEstado() { return estadoFilter; }

    @Override
    protected void onInitialize() {
        if (estadoFilter != null) {
            estadoFilter.getItems().addAll(TODOS_LOS_ESTADOS, VIGENTES, VENCIDOS, CONCLUIDOS, RESCINDIDOS);
            estadoFilter.setValue(TODOS_LOS_ESTADOS);
            estadoFilter.valueProperty().addListener((obs, o, n) -> applyFilter());
            estadoFilter.valueProperty().addListener((obs, o, n) -> updateStatHighlight(n));
            setupStatCardFilters();
            // The tabs are the estado list (4-dic-2026), as in Préstamos.
            pestana(TODOS_LOS_ESTADOS, "mdi2f-format-list-bulleted", "Todos", "Todos los comodatos",
                com.sibim.util.Pestanas.Tono.NORMAL, c -> true);
            pestana(VIGENTES, "mdi2h-handshake-outline", "Vigentes", "La entidad lo tiene y aún no vence",
                com.sibim.util.Pestanas.Tono.NORMAL, c -> enEstado(c, VIGENTES));
            pestana(VENCIDOS, "mdi2c-calendar-alert", "Vencidos", "Ya pasó su fecha de término y no lo han devuelto",
                com.sibim.util.Pestanas.Tono.AVISO, c -> enEstado(c, VENCIDOS));
            pestana(CONCLUIDOS, "mdi2c-check-circle-outline", "Concluidos", "La entidad ya lo devolvió",
                com.sibim.util.Pestanas.Tono.GRIS, c -> enEstado(c, CONCLUIDOS));
            pestana(RESCINDIDOS, "mdi2c-cancel", "Rescindidos", "Terminaron antes de tiempo",
                com.sibim.util.Pestanas.Tono.GRIS, c -> enEstado(c, RESCINDIDOS));
            estadoFilter.valueProperty().addListener((obs, o, n) -> elegirPestana(n));
            estadoFilter.setVisible(false);
            estadoFilter.setManaged(false);
        }
        // Offline they work from this PC's copy (OfflineDocs); only demo mode has none.
        boolean offline = DatabaseConfig.isDemoMode();
        boolean canCreate = com.sibim.session.Permisos.gestionaDocumentos() && !offline;
        if (btnNuevo != null) { btnNuevo.setVisible(canCreate); btnNuevo.setManaged(canCreate); }
        // What is done with the selected ones, below as in Préstamos: before, concluding or
        // rescinding was only in the right-click menu (2-dic-2026).
        boolean gestiona = com.sibim.session.Permisos.gestionaDocumentos();
        for (Button b : new Button[]{btnConcluir, btnAmpliar, btnRescindir})
            if (b != null) { b.setVisible(gestiona); b.setManaged(gestiona); }
        setupFiltros("Por la fecha en que empezó el comodato");
        setupSearchListener();

        table.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                table.getSelectionModel().clearSelection(); ev.consume(); return;
            }
            Comodato sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) return;
            if (ev.getCode() == KeyCode.ENTER) { mostrarDetalle(sel); ev.consume(); }
        });

        if (rootPane != null && canCreate) {
            rootPane.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == KeyCode.N && ev.isControlDown()) {
                    onNuevoComodato(); ev.consume();
                }
            });
        }

        restoreFilterPrefs();
        Platform.runLater(() -> {
            if (searchField != null) searchField.requestFocus();
            if (offline && rootPane.getScene() != null)
                NotificacionUtil.advertencia(rootPane.getScene(),
                    "Comodatos no está disponible en modo demo");
        });
    }

    @Override
    protected List<Comodato> fetchAll() throws Exception {
        service.actualizarVencidos();
        // A comodato names the bien, not its área: the área filter looks it up here.
        bienPorId = productoService.getAll().stream()
            .collect(java.util.stream.Collectors.toMap(Producto::getId, p -> p, (a, b) -> a));
        return service.getAll();
    }

    /** A comodato names the bien, not its área: the área filter and the search look it up here. */
    private volatile java.util.Map<String, Producto> bienPorId = java.util.Map.of();

    @Override
    protected void setupButtonState() {
        super.setupButtonState();
        javafx.beans.binding.BooleanBinding sinAbiertos = javafx.beans.binding.Bindings.createBooleanBinding(
            () -> abiertos(table.getSelectionModel().getSelectedItems()).isEmpty(),
            table.getSelectionModel().getSelectedItems());
        for (Button b : new Button[]{btnConcluir, btnAmpliar, btnRescindir})
            if (b != null) b.disableProperty().bind(sinAbiertos);
    }

    @Override protected boolean filtraPorArea() { return true; }

    @Override protected List<String> areasDe(Comodato c) {
        Producto bien = c.getProductoId() != null ? bienPorId.get(c.getProductoId()) : null;
        String area = bien != null ? bien.getArea() : null;
        return area != null ? List.of(area) : List.of();
    }

    @Override
    protected void onDataLoaded(List<Comodato> list) {
        allData = list;
        applyFilter();
        long vigentes   = list.stream().filter(c -> Comodato.ESTADO_VIGENTE.equals(c.getEstado()) && !c.isVencido()).count();
        long vencidos   = list.stream().filter(c -> Comodato.ESTADO_VENCIDO.equals(c.getEstado()) || c.isVencido()).count();
        long concluidos = list.stream().filter(c -> Comodato.ESTADO_CONCLUIDO.equals(c.getEstado())).count();
        AnimationUtils.animateCount(lblStatVigentes,   vigentes,           700);
        AnimationUtils.animateCount(lblStatVencidos,   vencidos,           700);
        AnimationUtils.animateCount(lblStatConcluidos, concluidos,         700);
        AnimationUtils.animateCount(lblStatTotal,      (long) list.size(), 700);
        AnimationUtils.staggeredFadeInUp(
            List.of(statCardVigentes, statCardVencidos, statCardConcluidos, statCardTotal), 280, 55);
    }

    @Override
    protected File doExportPdf(Comodato item) throws Exception { return service.exportarPdf(item); }

    @Override
    protected String getLoadErrorMessage() { return "No se pudieron cargar los comodatos"; }
    @Override protected String emptyStateIcon()     { return "mdi2c-clipboard-list-outline"; }
    @Override protected String emptyStateTitle()    { return "Sin comodatos registrados"; }
    @Override protected String emptyStateSubtitle() { return com.sibim.session.Permisos.gestionaDocumentos()
        ? "Registra préstamos formales a entidades externas"
        : "Los comodatos de tus bienes aparecerán aquí; los registra Patrimonio"; }

    @Override
    protected void onTableDoubleClick(Comodato item) { mostrarDetalle(item); }

    @Override
    protected ContextMenu buildContextMenu() {
        ContextMenu cm = new ContextMenu();
        MenuItem miConcluir = new MenuItem("Concluir (lo devolvieron)…");
        miConcluir.setGraphic(new FontIcon("mdi2c-check-circle-outline"));
        miConcluir.setOnAction(e -> onConcluir());
        MenuItem miRescindir = new MenuItem("Rescindir…");
        miRescindir.setGraphic(new FontIcon("mdi2c-cancel"));
        miRescindir.setOnAction(e -> onRescindir());
        MenuItem miAmpliar = new MenuItem("Ampliar plazo…");
        miAmpliar.setGraphic(new FontIcon("mdi2c-calendar-clock"));
        miAmpliar.setOnAction(e -> onAmpliar());
        MenuItem miPdf = new MenuItem("Exportar PDF");
        miPdf.setGraphic(new FontIcon("mdi2f-file-pdf-box"));
        miPdf.setOnAction(e -> onExportarPdf());
        if (com.sibim.session.Permisos.gestionaDocumentos()) cm.getItems().addAll(miConcluir, miAmpliar, miRescindir, new SeparatorMenuItem());
        cm.getItems().add(miPdf);
        addLoteExportItem(cm);
        return cm;
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private void setupStatCardFilters() {
        makeStatFilter(statCardVigentes,   VIGENTES);
        makeStatFilter(statCardVencidos,   VENCIDOS);
        makeStatFilter(statCardConcluidos, CONCLUIDOS);
        makeStatFilter(statCardTotal,      TODOS_LOS_ESTADOS);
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
        for (VBox c : List.of(statCardVigentes, statCardVencidos, statCardConcluidos, statCardTotal)) {
            if (c != null) c.getStyleClass().remove("rich-stat-card-filter-active");
        }
        VBox active = estado == null ? null : switch (estado) {
            case VIGENTES   -> statCardVigentes;
            case VENCIDOS   -> statCardVencidos;
            case CONCLUIDOS -> statCardConcluidos;
            default         -> null;
        };
        if (active != null) active.getStyleClass().add("rich-stat-card-filter-active");
    }

    @Override protected boolean isFilterActive() {
        return super.isFilterActive() || (estadoFilter != null && !TODOS_LOS_ESTADOS.equals(estadoFilter.getValue()));
    }

    @Override protected void clearFilters() {
        super.clearFilters();
        if (estadoFilter != null) estadoFilter.setValue(TODOS_LOS_ESTADOS);
    }

    /** A tab was clicked: it is the estado list that filters. */
    @Override protected void alCambiarPestana(String clave) {
        if (estadoFilter != null) estadoFilter.setValue(clave);
    }

    static boolean enEstado(Comodato c, String estado) {
        return estado == null ? true : switch (estado) {
            case VIGENTES    -> Comodato.ESTADO_VIGENTE.equals(c.getEstado()) && !c.isVencido();
            case VENCIDOS    -> Comodato.ESTADO_VENCIDO.equals(c.getEstado()) || c.isVencido();
            case CONCLUIDOS  -> Comodato.ESTADO_CONCLUIDO.equals(c.getEstado());
            case RESCINDIDOS -> Comodato.ESTADO_RESCINDIDO.equals(c.getEstado());
            default          -> true;
        };
    }

    @Override
    protected void applyFilter() {
        String q      = searchField != null ? searchField.getText() : "";
        String estado = estadoFilter != null ? estadoFilter.getValue() : TODOS_LOS_ESTADOS;
        LocalDate desde = dpDesde != null ? dpDesde.getValue() : null;
        LocalDate hasta = dpHasta != null ? dpHasta.getValue() : null;
        List<Comodato> filtered = allData.stream()
            .filter(c -> {
                LocalDate f = c.getFechaInicio();
                if (desde != null && (f == null || f.isBefore(desde))) return false;
                if (hasta != null && (f == null || f.isAfter(hasta))) return false;
                return true;
            })
            .filter(this::coincideArea)
            .toList();
        // Without accents, every word, the ones that start with it first (as in Resguardos).
        java.util.Map<String, Producto> bienes = bienPorId;
        filtered = DialogUtil.coincidencias(filtered, c -> textoDeBusqueda(c, bienes.get(c.getProductoId())), q);
        // Each tab with how many it has with the other filters; then the chosen estado.
        elegirPestana(estado);
        filtered = enLaPestana(filtered);
        if (estadoFilter == null || pestanaElegida() == null)
            filtered = filtered.stream().filter(c -> enEstado(c, estado)).toList();
        data.setAll(filtered);
        updateCount(filtered.size(), allData.size());
        saveFilterPrefs(q, estado, desde, hasta);
    }

    // ── FXML actions ─────────────────────────────────────────────────────────

    @FXML
    private void onExportarExcel() {
        doListExport(() -> ReporteService.getInstance().exportComodatosExcel(exportTarget()), "No se pudo exportar el Excel");
    }

    @FXML
    private void onExportarCsv() {
        doListExport(() -> ReporteService.getInstance().exportComodatosCsv(exportTarget()), "No se pudo exportar el CSV");
    }

    @FXML
    private void onNuevoComodato() {
        javafx.scene.Scene scene = rootPane.getScene();
        com.sibim.controller.dialogs.ComodatoDialog.abrir(scene, List.of(), hechos -> {
            loadData();
            com.sibim.controller.dialogs.ComodatoDialog.avisar(scene, hechos, this::loadData);
        });
    }

    static List<Comodato> abiertos(java.util.Collection<Comodato> sel) {
        return sel.stream().filter(c -> c != null && !c.isConcluido() && !c.isRescindido()).toList();
    }

    static String bienConCodigo(String codigo, String nombre) {
        return PrestamosController.bienConCodigo(codigo, nombre);
    }

    private static String renglon(Comodato c) {
        return c.getNumero() + " · " + bienConCodigo(c.getProductoCodigo(), c.getProductoNombre());
    }

    /** Everything the search looks in: folio, bien, código, número anterior, serie, the
     *  entity, its contact, cargo and domicilio, and the área of the bien. */
    static String textoDeBusqueda(Comodato c, Producto bien) {
        StringBuilder sb = new StringBuilder();
        for (String t : new String[]{c.getNumero(), c.getProductoCodigo(), c.getProductoNombre(), c.getEntidadReceptora(),
                c.getContactoNombre(), c.getContactoCargo(), c.getDomicilio(), c.getMotivo()})
            if (t != null) sb.append(t).append(' ');
        if (bien != null) {
            String anterior = com.sibim.util.ProductoUtils.inventarioAnterior(bien);
            if (anterior != null) sb.append(anterior).append(' ');
            if (bien.getNumeroSerie() != null) sb.append(bien.getNumeroSerie()).append(' ');
            if (bien.getArea() != null) sb.append(bien.getArea());
        }
        return sb.toString();
    }

    /** It came back: the day, for the selected ones in force, with Deshacer. */
    @FXML
    private void onConcluir() {
        if (!com.sibim.session.Permisos.gestionaDocumentos()) return;
        List<Comodato> cuales = abiertos(table.getSelectionModel().getSelectedItems());
        if (cuales.isEmpty()) { NotificacionUtil.advertencia(rootPane.getScene(), "Este comodato ya está cerrado"); return; }
        javafx.scene.Scene scene = rootPane.getScene();
        com.sibim.controller.dialogs.PedirFecha.pedir("mdi2c-check-circle-outline",
                cuales.size() == 1 ? "Concluir comodato" : "Concluir " + cuales.size() + " comodatos",
                "La entidad devolvió el bien: el comodato termina",
                cuales.stream().map(c -> renglon(c) + " · " + c.getEntidadReceptora()).toList(),
                "Fecha en que lo devolvieron", LocalDate.now(), LocalDate.now(), List.of(),
                f -> cuales.stream().map(c -> ComodatoService.fechaDeDevolucionInvalida(c, f))
                    .filter(java.util.Objects::nonNull).findFirst().orElse(null),
                "Concluir")
            .ifPresent(fecha -> DialogUtil.runAsync(
                () -> { for (Comodato c : cuales) service.concluir(c.getId(), fecha); return true; },
                v -> {
                    loadData();
                    NotificacionUtil.exitoConAccion(scene,
                        cuales.size() == 1 ? "Comodato " + cuales.get(0).getNumero() + " concluido" : cuales.size() + " comodatos concluidos",
                        "Deshacer", () -> deshacerCierre(cuales, scene));
                },
                e -> { loadData(); NotificacionUtil.error(scene, "No se pudo concluir: " + com.sibim.util.MensajeError.de(e)); }));
    }

    private void deshacerCierre(List<Comodato> cuales, javafx.scene.Scene scene) {
        DialogUtil.runAsync(() -> { for (Comodato c : cuales) service.deshacerCierre(c); return true; },
            x -> { loadData(); NotificacionUtil.info(scene, "Se deshizo: sigue vigente"); },
            e -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(e)));
    }

    /** It ends before its time (the entity broke the conditions, the bien is needed back). */
    @FXML
    private void onRescindir() {
        if (!com.sibim.session.Permisos.gestionaDocumentos()) return;
        List<Comodato> cuales = abiertos(table.getSelectionModel().getSelectedItems());
        if (cuales.isEmpty()) { NotificacionUtil.advertencia(rootPane.getScene(), "Este comodato ya está cerrado"); return; }
        javafx.scene.Scene scene = rootPane.getScene();

        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Rescindir comodato");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(520);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2c-cancel",
            cuales.size() == 1 ? "Rescindir comodato" : "Rescindir " + cuales.size() + " comodatos",
            "Termina antes de tiempo: la entidad debe regresar el bien", AppColors.PRIMARY, AppColors.PRIMARY_D);
        VBox lista = new VBox(3);
        cuales.stream().limit(6).forEach(c -> {
            Label l = new Label(renglon(c) + " · " + c.getEntidadReceptora());
            l.getStyleClass().add("dlg-detail-value");
            lista.getChildren().add(l);
        });
        TextField fMotivo = new TextField();
        fMotivo.setPromptText("Por qué se rescinde (queda en el historial)");
        fMotivo.getStyleClass().add("form-input");
        VBox cuerpo = new VBox(10, lista, DialogUtil.fieldLabel("Motivo"), fMotivo);
        cuerpo.setPadding(new Insets(4, 22, 16, 22));
        dialog.getDialogPane().setContent(new VBox(10, header, cuerpo));
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.setText("Rescindir");
        okBtn.getStyleClass().add("btn-danger");
        Platform.runLater(fMotivo::requestFocus);

        dialog.showAndWait().filter(bt -> bt == ButtonType.OK).ifPresent(bt ->
            DialogUtil.runAsync(
                () -> { for (Comodato c : cuales) service.rescindir(c.getId(), fMotivo.getText()); return true; },
                v -> {
                    loadData();
                    NotificacionUtil.exitoConAccion(scene,
                        cuales.size() == 1 ? "Comodato " + cuales.get(0).getNumero() + " rescindido" : cuales.size() + " comodatos rescindidos",
                        "Deshacer", () -> deshacerCierre(cuales, scene));
                },
                e -> { loadData(); NotificacionUtil.error(scene, "No se pudo rescindir: " + com.sibim.util.MensajeError.de(e)); }));
    }

    /** It goes on longer: a new end for the selected ones in force, with Deshacer. */
    @FXML
    private void onAmpliar() {
        if (!com.sibim.session.Permisos.gestionaDocumentos()) return;
        List<Comodato> cuales = abiertos(table.getSelectionModel().getSelectedItems());
        if (cuales.isEmpty()) return;
        javafx.scene.Scene scene = rootPane.getScene();
        LocalDate base = cuales.stream().map(Comodato::getFechaFin).filter(java.util.Objects::nonNull)
            .max(LocalDate::compareTo).filter(f -> f.isAfter(LocalDate.now())).orElse(LocalDate.now());
        com.sibim.controller.dialogs.PedirFecha.pedir("mdi2c-calendar-clock",
                "Ampliar plazo", "El comodato sigue hasta una nueva fecha",
                cuales.stream().map(c -> renglon(c) + " · hasta "
                    + (c.getFechaFin() != null ? FormatUtils.formatDate(c.getFechaFin()) : "sin fecha")).toList(),
                "Nueva fecha de fin", base.plusMonths(6), base,
                List.of(new Object[]{"3 meses más", 91}, new Object[]{"6 meses más", 182}, new Object[]{"1 año más", 365}),
                f -> f == null || !f.isAfter(LocalDate.now()) ? "La nueva fecha debe ser posterior a hoy" : null,
                "Ampliar plazo")
            .ifPresent(fecha -> DialogUtil.runAsync(
                () -> { for (Comodato c : cuales) service.ampliar(c, fecha); return true; },
                v -> {
                    loadData();
                    NotificacionUtil.exitoConAccion(scene,
                        (cuales.size() == 1 ? cuales.get(0).getNumero() : cuales.size() + " comodatos") + ": hasta el "
                            + FormatUtils.formatDate(fecha), "Deshacer",
                        () -> DialogUtil.runAsync(() -> { for (Comodato c : cuales) service.deshacerAmpliacion(c); return true; },
                            x -> { loadData(); NotificacionUtil.info(scene, "Se deshizo: vuelve a su fecha anterior"); },
                            e -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(e))));
                },
                e -> { loadData(); NotificacionUtil.error(scene, "No se pudo ampliar el plazo: " + com.sibim.util.MensajeError.de(e)); }));
    }

    /** «Vigente · termina en 20 días», «Vencido hace 3 días», «Concluido el …», «Rescindido». */
    static String estadoLegible(Comodato c, LocalDate hoy) {
        if (c.isConcluido())
            return "Concluido" + (c.getFechaDevolucionReal() != null ? " el " + FormatUtils.formatDate(c.getFechaDevolucionReal()) : "");
        if (c.isRescindido()) return "Rescindido";
        if (c.getFechaFin() == null) return "Vigente · sin fecha de término";
        long dias = java.time.temporal.ChronoUnit.DAYS.between(hoy, c.getFechaFin());
        if (dias < 0) return "Vencido hace " + FormatUtils.plural(-dias, "día", "días");
        if (dias == 0) return "Vigente · termina hoy";
        return "Vigente · termina en " + FormatUtils.plural(dias, "día", "días");
    }

    private void mostrarDetalle(Comodato c) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        ButtonType btnVerBien = new ButtonType("Ver en inventario", ButtonBar.ButtonData.LEFT);
        dialog.getDialogPane().getButtonTypes().addAll(btnVerBien, ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(520);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        javafx.scene.Node verBienNode = dialog.getDialogPane().lookupButton(btnVerBien);
        if (verBienNode instanceof Button verBtn) {
            verBtn.setGraphic(new FontIcon("mdi2c-cube-outline"));
            verBtn.addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
                ev.consume();
                dialog.close();
                NavigationContext.setPendingProductId(c.getProductoId());
                if (MainController.getInstance() != null) MainController.getInstance().navigateTo("productos");
            });
        }

        HBox header = DialogUtil.gradientHeader("mdi2c-clipboard-list-outline",
            "Comodato " + c.getNumero(), c.getProductoNombre(), AppColors.PRIMARY, AppColors.PRIMARY_D);
        DialogUtil.addCopyButton(header, c.getNumero());

        GridPane g = DialogUtil.formGrid(170);
        String[][] rows = {
            {"Estado:",            estadoLegible(c, LocalDate.now())},
            {"Bien:",              bienConCodigo(c.getProductoCodigo(), c.getProductoNombre())},
            {"Entidad:",           c.getEntidadReceptora()},
            {"Contacto:",          c.getContactoNombre()
                + (c.getContactoCargo() != null && !c.getContactoCargo().isBlank() ? " · " + c.getContactoCargo() : "")},
            {"Domicilio:",         c.getDomicilio() != null && !c.getDomicilio().isBlank() ? c.getDomicilio() : "—"},
            {"Del:",               c.getFechaInicio() != null ? FormatUtils.formatDate(c.getFechaInicio()) : "—"},
            {"Al:",                c.getFechaFin() != null ? FormatUtils.formatDate(c.getFechaFin()) : "Sin fecha de término"},
            {"Motivo:",            c.getMotivo() != null && !c.getMotivo().isBlank() ? c.getMotivo() : "—"},
            {"Condiciones:",       c.getCondiciones() != null && !c.getCondiciones().isBlank() ? c.getCondiciones() : "—"},
            {"Lo registró:",       c.getCreadoPorNombre() != null ? c.getCreadoPorNombre() : "—"},
        };
        int i = 0;
        for (String[] r : rows) {
            Label k = new Label(r[0]); k.getStyleClass().add("dlg-detail-label"); k.setMinWidth(165);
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
