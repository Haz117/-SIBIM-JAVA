package com.sibim.controller;

import com.sibim.model.ActaEntregaRecepcion;
import com.sibim.service.ActaService;
import com.sibim.session.SessionManager;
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
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ActasController extends BaseDocumentController<ActaEntregaRecepcion> {

    @FXML private Label   lblStatTotal;
    @FXML private Label   lblStatValor;
    @FXML private VBox    statCardTotal;
    @FXML private VBox    statCardValor;
    @FXML private TableColumn<ActaEntregaRecepcion, String> colNumero;
    @FXML private TableColumn<ActaEntregaRecepcion, String> colDe;
    @FXML private TableColumn<ActaEntregaRecepcion, String> colSaliente;
    @FXML private TableColumn<ActaEntregaRecepcion, String> colEntrante;
    @FXML private TableColumn<ActaEntregaRecepcion, Number> colBienes;
    @FXML private Button btnNueva;
    @FXML private Region espacioCuenta;

    private final ActaService service = new ActaService();
    private List<ActaEntregaRecepcion> allData = List.of();

    // ── BaseDocumentController hooks ─────────────────────────────────────────

    @Override
    protected void setupColumns() {
        // 3-dic-2026 («A», as Resguardos): two lines a row. What is handed over, in words and
        // with a drawing, with the motivo below; who hands over and who receives, each with
        // the cargo; how many bienes with their value; the folio with its date.
        colDe.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().deQue()));
        CeldaDosLineas.instalar(colDe, ActasController::queSeEntrega, true);
        colSaliente.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAdminSaliente()));
        FichaPersona.columnaDeNombre(colSaliente, ActaEntregaRecepcion::getCargoSaliente);
        colEntrante.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getAdminEntrante()));
        FichaPersona.columnaDeNombre(colEntrante, ActaEntregaRecepcion::getCargoEntrante);
        // 4-dic-2026, as in Bienes: the bienes with their package and their value with its cash,
        // the folio's date with its calendar, and a drawing in each title.
        colBienes.setCellValueFactory(c -> new javafx.beans.property.SimpleIntegerProperty(c.getValue().getTotalBienes()));
        CeldaDosLineas.instalar(colBienes, a -> CeldaDosLineas.Lineas.de(
            FormatUtils.plural(a.getTotalBienes(), "bien", "bienes"), FormatUtils.formatCurrency(a.getValorTotal()))
            .conIconoArriba("mdi2p-package-variant").conIconoAbajo("mdi2c-cash"), false);
        colNumero.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNumero()));
        CeldaDosLineas.instalar(colNumero, a -> CeldaDosLineas.Lineas.de(a.getNumero(),
            a.getFechaEntrega() == null ? null : ResguardosController.fechaCorta(a.getFechaEntrega()))
            .conIconoAbajo("mdi2c-calendar-outline"), false);
        com.sibim.util.ConIconos.titulo(colDe, "mdi2f-file-swap-outline");
        com.sibim.util.ConIconos.titulo(colSaliente, "mdi2a-account-arrow-right-outline");
        com.sibim.util.ConIconos.titulo(colEntrante, "mdi2a-account-arrow-left-outline");
        com.sibim.util.ConIconos.titulo(colBienes, "mdi2p-package-variant");
        com.sibim.util.ConIconos.titulo(colNumero, "mdi2f-file-document-outline");
    }

    static final String TODAS = "Todas";

    /** «Los bienes de ANA EJEMPLO» / «Despacho de Presidencia · Renuncia»; «Rastro Municipal» /
     *  «El área completa · Cambio de titular»; «Todo el municipio» / «Cambio de administración».
     *  It was «De ANA EJEMPLO», «Rastro Municipal» and «Todo el municipio» in one column, without
     *  saying which kind of acta nor why. */
    static CeldaDosLineas.Lineas queSeEntrega(ActaEntregaRecepcion a) {
        String motivo = a.getMotivo() == null || a.getMotivo().isBlank() ? null : a.getMotivo().trim();
        return switch (a.getAlcance()) {
            case ActaEntregaRecepcion.PERSONA -> CeldaDosLineas.Lineas.de("Los bienes de " + a.getAdminSaliente(),
                juntos(a.getArea(), motivo)).conIcono("mdi2a-account-arrow-right-outline");
            case ActaEntregaRecepcion.AREA -> CeldaDosLineas.Lineas.de(a.getArea() != null ? a.getArea() : "Un área",
                juntos("El área completa", motivo)).conIcono("mdi2o-office-building-outline");
            default -> CeldaDosLineas.Lineas.de("Todo el municipio",
                motivo != null ? motivo : "Todo el inventario").conIcono("mdi2b-bank-outline");
        };
    }

    private static String juntos(String a, String b) {
        boolean hayA = a != null && !a.isBlank(), hayB = b != null && !b.isBlank();
        return hayA && hayB ? a.trim() + " · " + b : hayA ? a.trim() : hayB ? b : null;
    }

    @Override protected String totalesEnPalabras() {
        return allData.isEmpty() ? "Sin actas" : FormatUtils.plural(allData.size(), "acta", "actas");
    }

    @Override
    protected void onInitialize() {
        boolean isAdmin = SessionManager.isAdmin();
        if (!isAdmin && btnNueva != null) {
            btnNueva.setVisible(false); btnNueva.setManaged(false);
        }

        setupFiltros("Por la fecha de entrega", espacioCuenta, lblCuenta);
        setupSearchListener();
        // Which kind of acta, each with the drawing of its column «Qué se entrega» (4-dic-2026).
        pestana(TODAS, "mdi2f-format-list-bulleted", "Todas", "Todas las actas",
            com.sibim.util.Pestanas.Tono.NORMAL, a -> true);
        pestana(ActaEntregaRecepcion.PERSONA, "mdi2a-account-arrow-right-outline", "De una persona",
            "Los bienes de alguien que deja su puesto", com.sibim.util.Pestanas.Tono.NORMAL,
            a -> ActaEntregaRecepcion.PERSONA.equals(a.getAlcance()));
        pestana(ActaEntregaRecepcion.AREA, "mdi2o-office-building-outline", "De un área",
            "Un área completa que cambia de titular", com.sibim.util.Pestanas.Tono.NORMAL,
            a -> ActaEntregaRecepcion.AREA.equals(a.getAlcance()));
        pestana(ActaEntregaRecepcion.MUNICIPIO, "mdi2b-bank-outline", "Del municipio",
            "Todo el inventario, al cambiar la administración", com.sibim.util.Pestanas.Tono.NORMAL,
            a -> ActaEntregaRecepcion.MUNICIPIO.equals(a.getAlcance()));

        table.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                table.getSelectionModel().clearSelection(); ev.consume(); return;
            }
            ActaEntregaRecepcion sel = table.getSelectionModel().getSelectedItem();
            if (sel == null) return;
            if (ev.getCode() == KeyCode.ENTER) { mostrarDetalle(sel); ev.consume(); }
        });

        if (rootPane != null && isAdmin) {
            rootPane.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == KeyCode.N && ev.isControlDown()) {
                    onNuevaActa(); ev.consume();
                }
            });
        }

        restoreFilterPrefs();
        Platform.runLater(() -> { if (searchField != null) searchField.requestFocus(); });
    }

    @Override
    protected List<ActaEntregaRecepcion> fetchAll() throws Exception { return service.getAll(); }

    @Override
    protected void onDataLoaded(List<ActaEntregaRecepcion> list) {
        allData = list;
        applyFilter();

        BigDecimal valorTotal = list.stream()
            .map(ActaEntregaRecepcion::getValorTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (lblStatTotal != null) AnimationUtils.animateCount(lblStatTotal, (long) list.size(), 700);
        if (lblStatValor != null) lblStatValor.setText(FormatUtils.formatCurrency(valorTotal));

        List<VBox> cards = new ArrayList<>();
        if (statCardTotal != null) cards.add(statCardTotal);
        if (statCardValor != null) cards.add(statCardValor);
        if (!cards.isEmpty()) AnimationUtils.staggeredFadeInUp(cards, 280, 60);
    }

    @Override
    protected File doExportPdf(ActaEntregaRecepcion item) throws Exception { return service.exportarPdf(item); }

    @Override
    protected String getLoadErrorMessage() { return "No se pudieron cargar las actas"; }
    @Override protected String emptyStateIcon()     { return "mdi2f-file-swap-outline"; }
    @Override protected String emptyStateTitle()    { return "Sin actas de entrega-recepción"; }
    @Override protected String emptyStateSubtitle() { return "Genera actas al iniciar o concluir una administración"; }

    @Override
    protected void onTableDoubleClick(ActaEntregaRecepcion item) { mostrarDetalle(item); }

    @Override
    protected ContextMenu buildContextMenu() {
        ContextMenu cm = new ContextMenu();
        MenuItem miDetalle = new MenuItem("Ver detalle");
        miDetalle.setGraphic(new FontIcon("mdi2e-eye-outline"));
        miDetalle.setOnAction(e -> {
            ActaEntregaRecepcion sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) mostrarDetalle(sel);
        });
        MenuItem miPdf = new MenuItem("Exportar PDF");
        miPdf.setGraphic(new FontIcon("mdi2f-file-pdf-box"));
        miPdf.setOnAction(e -> onExportarPdf());
        cm.getItems().addAll(miDetalle, miPdf);
        addLoteExportItem(cm);
        return cm;
    }

    @Override
    protected void exportarPdfAsync(ActaEntregaRecepcion item, Scene scene) {
        DialogUtil.runAsyncWithProgress(scene, "Generando PDF del acta…",
            () -> service.exportarPdf(item),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.error(scene, "No se pudo generar el PDF")
        );
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    @Override
    protected void applyFilter() {
        String q = searchField != null ? searchField.getText() : "";
        LocalDate desde = dpDesde != null ? dpDesde.getValue() : null;
        LocalDate hasta = dpHasta != null ? dpHasta.getValue() : null;
        List<ActaEntregaRecepcion> filtered = allData.stream()
            // Every word, without accents, also by cargo and observaciones (2-dic-2026).
            .filter(a -> DialogUtil.coincide(String.join(" ", java.util.Objects.requireNonNullElse(a.getNumero(), ""),
                java.util.Objects.requireNonNullElse(a.getAdminSaliente(), ""), java.util.Objects.requireNonNullElse(a.getCargoSaliente(), ""),
                java.util.Objects.requireNonNullElse(a.getAdminEntrante(), ""), java.util.Objects.requireNonNullElse(a.getCargoEntrante(), ""),
                java.util.Objects.requireNonNullElse(a.getObservaciones(), ""), a.deQue(),
                java.util.Objects.requireNonNullElse(a.getMotivo(), "")), q))
            .filter(a -> {
                LocalDate f = a.getFechaEntrega();
                if (desde != null && (f == null || f.isBefore(desde))) return false;
                if (hasta != null && (f == null || f.isAfter(hasta))) return false;
                return true;
            })
            .toList();
        filtered = enLaPestana(filtered);
        data.setAll(filtered);
        updateCount(filtered.size(), allData.size());
        saveFilterPrefs(q, desde, hasta);
    }

    private void mostrarDetalle(ActaEntregaRecepcion a) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Acta " + a.getNumero());
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(500);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        HBox header = DialogUtil.gradientHeader("mdi2f-file-swap-outline",
            "Acta " + a.getNumero(),
            "Entrega-Recepción · " + (a.getFechaEntrega() != null
                ? FormatUtils.formatDate(a.getFechaEntrega()) : "—"),
            AppColors.INFO, AppColors.INFO_D);
        DialogUtil.addCopyButton(header, a.getNumero());

        GridPane g = DialogUtil.formGrid(160);
        String[][] rows = {
            {"De:",                   a.deQue()},
            {"Motivo:",               a.getMotivo() != null && !a.getMotivo().isBlank() ? a.getMotivo() : "—"},
            {"Funcionario saliente:", a.getAdminSaliente()},
            {"Cargo saliente:",       a.getCargoSaliente()  != null && !a.getCargoSaliente().isBlank()  ? a.getCargoSaliente()  : "—"},
            {"Funcionario entrante:", a.getAdminEntrante()},
            {"Cargo entrante:",       a.getCargoEntrante()  != null && !a.getCargoEntrante().isBlank()  ? a.getCargoEntrante()  : "—"},
            {"Fecha de entrega:",     a.getFechaEntrega()   != null ? FormatUtils.formatDate(a.getFechaEntrega())              : "—"},
            {"Total de bienes:",      String.valueOf(a.getTotalBienes())},
            {"Valor total:",          FormatUtils.formatCurrency(a.getValorTotal())},
            {"Generado por:",         a.getCreadoPorNombre() != null ? a.getCreadoPorNombre()                                  : "—"},
            {"Observaciones:",        a.getObservaciones()  != null && !a.getObservaciones().isBlank()  ? a.getObservaciones() : "—"},
        };
        int i = 0;
        for (String[] row : rows) {
            Label k = new Label(row[0]); k.getStyleClass().add("dlg-detail-label"); k.setMinWidth(155);
            Label v = new Label(row[1]); v.getStyleClass().add("dlg-detail-value"); v.setWrapText(true);
            g.add(k, 0, i); g.add(v, 1, i++);
        }

        VBox content = new VBox(0, header, g);
        g.setPadding(new Insets(16, 22, 16, 22));
        dialog.getDialogPane().setContent(content);
        AnimationUtils.staggeredFadeInUp(List.of(header, g), 260, 70);
        dialog.showAndWait();
    }

    // ── FXML actions ─────────────────────────────────────────────────────────

    @FXML
    private void onNuevaActa() {
        if (!SessionManager.isAdmin()) {
            NotificacionUtil.advertencia(rootPane.getScene(),
                "Solo el administrador puede generar actas de entrega-recepción");
            return;
        }
        Scene scene = rootPane.getScene();
        // De una persona, de un área o de todo el municipio (2-dic-2026).
        com.sibim.controller.dialogs.NuevaActaDialog.abrir(scene, null, acta -> {
            NotificacionUtil.exito(scene, "Acta " + acta.getNumero() + " generada — " + acta.deQue() + " · "
                + FormatUtils.plural(acta.getTotalBienes(), "bien", "bienes"));
            loadData();
            exportarPdfAsync(acta, scene);
        });
    }
}
