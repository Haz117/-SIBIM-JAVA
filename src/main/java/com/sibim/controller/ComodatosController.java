package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Comodato;
import com.sibim.model.Producto;
import com.sibim.service.ComodatoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.session.NavigationContext;
import com.sibim.session.SessionManager;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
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
    @FXML private TableColumn<Comodato, String> colContacto;
    @FXML private TableColumn<Comodato, String> colFechaInicio;
    @FXML private TableColumn<Comodato, String> colFechaFin;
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
        colNumero.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNumero()));
        colBien.setCellValueFactory(c -> new SimpleStringProperty(bienConCodigo(c.getValue().getProductoCodigo(), c.getValue().getProductoNombre())));
        colEntidad.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEntidadReceptora()));
        colContacto.setCellValueFactory(c -> {
            String n    = c.getValue().getContactoNombre();
            String cargo = c.getValue().getContactoCargo();
            return new SimpleStringProperty(cargo != null && !cargo.isBlank() ? n + " · " + cargo : n);
        });
        colFechaInicio.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getFechaInicio() != null
                ? FormatUtils.formatDate(c.getValue().getFechaInicio()) : "—"));
        colFechaFin.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getFechaFin() != null
                ? FormatUtils.formatDate(c.getValue().getFechaFin()) : "Indefinida"));

        colEstado.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null); return;
                }
                Comodato c = getTableRow().getItem();
                String efective = c.getEstadoEfectivo();
                String txt = switch (efective) {
                    case Comodato.ESTADO_VIGENTE    -> "Vigente";
                    case Comodato.ESTADO_VENCIDO    -> "Vencido";
                    case Comodato.ESTADO_CONCLUIDO  -> "Concluido";
                    case Comodato.ESTADO_RESCINDIDO -> "Rescindido";
                    default -> efective;
                };
                String cls = switch (efective) {
                    case Comodato.ESTADO_VIGENTE    -> "cell-badge-success";
                    case Comodato.ESTADO_VENCIDO    -> "cell-badge-warning";
                    case Comodato.ESTADO_CONCLUIDO  -> "cell-badge-blue";
                    case Comodato.ESTADO_RESCINDIDO -> "cell-badge-danger";
                    default -> "cell-badge-blue";
                };
                Label badge = new Label(txt);
                badge.getStyleClass().addAll("cell-badge", cls);
                setGraphic(badge);
            }
        });
        colEstado.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEstadoEfectivo()));

        table.setRowFactory(tv -> new TableRow<>() {
            @Override protected void updateItem(Comodato c, boolean empty) {
                super.updateItem(c, empty);
                getStyleClass().removeAll("row-warning");
                if (!empty && c != null && c.isVencido()) getStyleClass().add("row-warning");
            }
        });
    }

    @Override
    protected void onInitialize() {
        if (estadoFilter != null) {
            estadoFilter.getItems().addAll("Todos", "Vigentes", "Vencidos", "Concluidos", "Rescindidos");
            estadoFilter.setValue("Todos");
            estadoFilter.valueProperty().addListener((obs, o, n) -> applyFilter());
            estadoFilter.valueProperty().addListener((obs, o, n) -> updateStatHighlight(n));
            setupStatCardFilters();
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
        setupDateFilterBar(
            () -> ReporteService.getInstance().exportComodatosExcel(exportTarget()),
            () -> ReporteService.getInstance().exportComodatosCsv(exportTarget())
        );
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
        restoreEstadoFilter(estadoFilter);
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
        makeStatFilter(statCardVigentes,   "Vigentes");
        makeStatFilter(statCardVencidos,   "Vencidos");
        makeStatFilter(statCardConcluidos, "Concluidos");
        makeStatFilter(statCardTotal,      "Todos");
    }

    private void makeStatFilter(VBox card, String filterVal) {
        if (card == null || estadoFilter == null) return;
        card.getStyleClass().add("rich-stat-card-clickable");
        card.setOnMouseClicked(e -> {
            String cur = estadoFilter.getValue();
            estadoFilter.setValue(filterVal.equals(cur) ? "Todos" : filterVal);
        });
        AccessibilityUtils.asButton(card, "Filtro rápido: " + filterVal);
    }

    private void updateStatHighlight(String estado) {
        for (VBox c : List.of(statCardVigentes, statCardVencidos, statCardConcluidos, statCardTotal)) {
            if (c != null) c.getStyleClass().remove("rich-stat-card-filter-active");
        }
        VBox active = switch (estado == null ? "Todos" : estado) {
            case "Vigentes"   -> statCardVigentes;
            case "Vencidos"   -> statCardVencidos;
            case "Concluidos" -> statCardConcluidos;
            default           -> null;
        };
        if (active != null) active.getStyleClass().add("rich-stat-card-filter-active");
    }

    @Override protected boolean isFilterActive() {
        return super.isFilterActive() || (estadoFilter != null && !"Todos".equals(estadoFilter.getValue()));
    }

    @Override protected void clearFilters() {
        super.clearFilters();
        if (estadoFilter != null) estadoFilter.setValue("Todos");
    }

    @Override
    protected void applyFilter() {
        String q      = searchField != null ? searchField.getText() : "";
        String estado = estadoFilter != null ? estadoFilter.getValue() : "Todos";
        LocalDate desde = dpDesde != null ? dpDesde.getValue() : null;
        LocalDate hasta = dpHasta != null ? dpHasta.getValue() : null;
        List<Comodato> filtered = allData.stream()
            .filter(c -> switch (estado == null ? "Todos" : estado) {
                case "Vigentes"    -> Comodato.ESTADO_VIGENTE.equals(c.getEstado()) && !c.isVencido();
                case "Vencidos"    -> Comodato.ESTADO_VENCIDO.equals(c.getEstado()) || c.isVencido();
                case "Concluidos"  -> Comodato.ESTADO_CONCLUIDO.equals(c.getEstado());
                case "Rescindidos" -> Comodato.ESTADO_RESCINDIDO.equals(c.getEstado());
                default            -> true;
            })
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
        data.setAll(filtered);
        updateCount(filtered.size(), allData.size());
        saveFilterPrefs(q, estado, desde, hasta);
    }

    // ── FXML actions ─────────────────────────────────────────────────────────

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
