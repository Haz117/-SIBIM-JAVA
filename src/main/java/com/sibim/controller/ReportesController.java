package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppExecutor;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.VBox;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import static com.sibim.controller.ReporteFila.csv;
import static com.sibim.controller.ReporteFila.excel;
import static com.sibim.controller.ReporteFila.pdf;

public class ReportesController {

    @FXML private VBox       periodCard;
    @FXML private VBox       listaListados;
    @FXML private VBox       listaFormatos;
    @FXML private TextField  buscarReporte;
    @FXML private Label      lblSinReportes;
    @FXML private javafx.scene.layout.HBox encListados, encFormatos;
    @FXML private DatePicker desdeField;
    @FXML private DatePicker hastaField;
    @FXML private ProgressIndicator spinner;
    @FXML private Button btnPresetHoy;
    @FXML private Button btnPresetSemana;
    @FXML private Button btnPresetMes;
    @FXML private Button btnPresetAnio;
    @FXML private Button btnPresetTodo;
    @FXML private Label helpTiposReporte;
    @FXML private Label helpPeriodo;
    @FXML private Label lblSubtitulo;
    @FXML private Label lblAlcancePeriodo;
    // Horizontal bars: long área names read on one line instead of slanted.
    @FXML private BarChart<Number, String> areaChart;
    @FXML private ProgressIndicator chartSpinner;
    @FXML private VBox chartEmptyState;
    @FXML private VBox categoriaCard;
    @FXML private BarChart<Number, String> categoriaChart;
    @FXML private ProgressIndicator categoriaChartSpinner;
    @FXML private VBox categoriaChartEmptyState;

    private final ReporteService   reporteService  = ReporteService.getInstance();
    private final ProductoService  productoService = new ProductoService();
    private final StringProperty   periodoTexto    = new SimpleStringProperty("Todo el historial");
    private final Map<KeyCombination, Runnable> atajos = new LinkedHashMap<>();
    private GraficaBarras graficaAreas;
    private GraficaBarras graficaCategorias;
    private boolean updatingFromPreset = false;

    @FXML
    public void initialize() {
        spinner.setVisible(false);
        spinner.setManaged(false);
        graficaAreas      = new GraficaBarras(areaChart, chartSpinner, chartEmptyState);
        graficaCategorias = new GraficaBarras(categoriaChart, categoriaChartSpinner, categoriaChartEmptyState);
        // What the bienes are worth, category by category, is not shown to a dirección.
        boolean veValores = com.sibim.session.Permisos.veValores();
        categoriaCard.setVisible(veValores);
        categoriaCard.setManaged(veValores);
        construirReportes();

        desdeField.setConverter(FormatUtils.datePickerConverter());
        hastaField.setConverter(FormatUtils.datePickerConverter());
        desdeField.valueProperty().addListener((o, a, b) -> alCambiarFecha());
        hastaField.valueProperty().addListener((o, a, b) -> alCambiarFecha());
        // Always open on the whole history: a remembered "Hoy" left the charts empty.
        onReportTodo();
        DialogUtil.enableClickToShowTooltip(helpTiposReporte);
        DialogUtil.enableClickToShowTooltip(helpPeriodo);

        // Alt+1-5 for date presets — Ctrl+1-5 is already claimed by
        // MainController for sidebar navigation (Ctrl+7 = Reportes).
        atajos.put(new KeyCodeCombination(KeyCode.DIGIT1, KeyCombination.ALT_DOWN), this::onReportHoy);
        atajos.put(new KeyCodeCombination(KeyCode.DIGIT2, KeyCombination.ALT_DOWN), this::onReportSemana);
        atajos.put(new KeyCodeCombination(KeyCode.DIGIT3, KeyCombination.ALT_DOWN), this::onReportMes);
        atajos.put(new KeyCodeCombination(KeyCode.DIGIT4, KeyCombination.ALT_DOWN), this::onReportAnio);
        atajos.put(new KeyCodeCombination(KeyCode.DIGIT5, KeyCombination.ALT_DOWN), this::onReportTodo);
        periodCard.sceneProperty().addListener((obs, antes, ahora) -> {
            // Taken back when the page is left, or Alt+1-5 would keep firing on other screens.
            if (antes != null) atajos.keySet().forEach(antes.getAccelerators()::remove);
            if (ahora != null) ahora.getAccelerators().putAll(atajos);
        });

        AnimationUtils.staggeredFadeInUp(List.of(periodCard, listaListados, listaFormatos), 300, 70);
        String abrir = com.sibim.session.NavigationContext.consumePendingAbrir();
        if ("resguardante".equals(abrir)) Platform.runLater(this::resguardoDePersona);
        // Inicio › Por hacer › «Ver su situación»: the report, ready.
        if ("vehiculos".equals(abrir)) Platform.runLater(() -> completo(() -> new com.sibim.service.ReporteSituacionVehiculosService()
            .exportPdf(productoService.getAll())).run());
    }

    // ── Catálogo de reportes ───────────────────────────────────────────────────

    /** Every report of the screen, once: add a row here to offer a new one.
     *  The áreas get the listings of their own bienes and the formats to ask for
     *  a baja, in PDF; the reports that audit the whole inventory, and the
     *  Excel/CSV copies, are Patrimonio's (the services enforce both). */
    private void construirReportes() {
        boolean control = com.sibim.session.Permisos.veReportesDeControl();

        List<Node> listados = new ArrayList<>();
        // First on the page: asked for by name all day, it shouldn't take a scroll or Resguardos.
        listados.add(ReporteFila.crear("mdi2b-badge-account-outline", "teal", "Resguardos por resguardante",
            "Busca a la persona por su nombre y genera el PDF de sus resguardos (el mismo de Resguardos) o de los bienes que tiene a su nombre sin resguardo.",
            null, null, List.of(pdf(this::resguardoDePersona))));
        listados.add(ReporteFila.crear("mdi2p-package-variant", "indigo", "Inventario General",
            "Listado de los bienes patrimoniales con cantidad, valor unitario y estado actual.",
            periodoTexto, "Exportar", inventarioGeneral()));
        listados.add(ReporteFila.crear("mdi2i-image-multiple-outline", "purple", "Inventario por área",
            "Los bienes de una o varias áreas: con fotos, en el formato del inventario digital; sin fotos, como el Inventario General.",
            null, "Generar", List.of(
                new ReporteFila.Formato("Con fotos", "mdi2c-camera-outline", "report-export-icon-pdf",
                    () -> inventarioPorArea(true)),
                new ReporteFila.Formato("Sin fotos", "mdi2f-file-document-outline", "report-export-icon-pdf",
                    () -> inventarioPorArea(false)))));
        if (control) listados.add(ReporteFila.crear("mdi2s-swap-vertical", "teal", "Registro de Movimientos",
            "Historial de entradas, salidas, ajustes y transferencias.",
            periodoTexto, "Exportar", formatos(
                delPeriodo(reporteService::exportMovimientosPdf),
                delPeriodo(reporteService::exportMovimientosExcel),
                delPeriodo(reporteService::exportMovimientosCsv))));
        listados.add(ReporteFila.crear("mdi2s-sitemap", "green", "Distribución por Área",
            "Bienes agrupados por secretaría y dirección del Ayuntamiento.",
            null, "Exportar", formatos(
                completo(reporteService::exportDistribucionPdf),
                completo(reporteService::exportDistribucionExcel),
                completo(reporteService::exportDistribucionCsv))));
        listados.add(ReporteFila.crear("mdi2b-bell-alert", "amber", "Alertas y pendientes",
            "Bienes con garantía vencida o próxima a vencer y pendientes patrimoniales.",
            null, "Exportar", formatos(
                completo(reporteService::exportAlertasPdf),
                completo(reporteService::exportAlertasExcel),
                completo(reporteService::exportAlertasCsv))));
        if (control) {
            // 19-nov-2026: what the vehicle list said of each vehicle was only text in its descripción.
            com.sibim.service.ReporteSituacionVehiculosService vehiculos = new com.sibim.service.ReporteSituacionVehiculosService();
            listados.add(ReporteFila.crear("mdi2c-car-cog", "red", "Situación de los vehículos",
                "Cada vehículo con sus placas, su estatus y si tiene tarjeta de circulación, seguro, tenencia pagada y verificación; primero los que tienen algo pendiente.",
                null, "Exportar", pdfYExcel(
                    completo(() -> vehiculos.exportPdf(productoService.getAll())),
                    completo(() -> vehiculos.exportExcel(productoService.getAll())))));
            // 24-nov-2026: 312 bienes without a photo, taken bien by bien on visits.
            listados.add(ReporteFila.crear("mdi2c-camera-outline", "purple", "Bienes sin foto, para tomarlas",
                "Por área, en el orden de su ubicación, con su número anterior y una casilla, para llevarla al lugar; en ese orden salen en «Fotos de una carpeta».",
                null, null, List.of(pdf(this::sinFotoPorArea))));
            // 24-nov-2026: 83 bienes in estado MALO and 2 DEFICIENTE, to prepare their bajas with the áreas.
            com.sibim.service.ReporteCandidatosBajaService candidatos = new com.sibim.service.ReporteCandidatosBajaService();
            listados.add(ReporteFila.crear("mdi2d-delete-clock-outline", "slate", "Candidatos a baja",
                "Los bienes en estado MALO o DEFICIENTE, por área y los más viejos primero, con su resguardante, años de uso, costo y valor en libros.",
                null, "Exportar", pdfYExcel(
                    completo(() -> candidatos.exportPdf(productoService.getAll())),
                    completo(() -> candidatos.exportExcel(productoService.getAll())))));
        }
        if (control) listados.add(ReporteFila.crear("mdi2d-delete-circle-outline", "slate", "Bienes Dados de Baja",
            "Bienes fuera del inventario activo; su historial se conserva para auditoría.",
            null, "Exportar", formatos(
                completo(reporteService::exportBajasPdf),
                completo(reporteService::exportBajasExcel),
                completo(reporteService::exportBajasCsv))));

        List<Node> oficiales = new ArrayList<>();
        if (control) {
            oficiales.add(ReporteFila.crear("mdi2c-clipboard-text-outline", "red", "Entrega-Recepción (ANEXO V.4)",
                "Los bienes con resguardante, valor de adquisición, depreciación acumulada, valor en libros y condición: de todo el inventario o de las áreas que elijas. Para actos formales de entrega-recepción.",
                null, "Generar", List.of(
                    new ReporteFila.Formato("Todo el inventario", "mdi2f-file-pdf-box", "report-export-icon-pdf", completo(
                        () -> reporteService.exportEntregaRecepcionPdf(productoService.getAll()))),
                    new ReporteFila.Formato("De una o varias áreas…", "mdi2m-magnify", "report-export-icon-pdf",
                        this::entregaRecepcionPorArea))));
            oficiales.add(ReporteFila.crear("mdi2c-car-outline", "indigo", "Parque Vehicular",
                "El anexo V.6 de entrega-recepción (una ficha por vehículo con su lista de verificación) o el resguardo individual de cada vehículo, con fotos, responsiva y firmas. Incluye el equipo de transporte (clave 1.2.4.4) y la maquinaria.",
                null, "Generar", List.of(
                    new ReporteFila.Formato("Anexo V.6 de todos los vehículos", "mdi2f-file-pdf-box", "report-export-icon-pdf",
                        completo(this::exportarParqueVehicular)),
                    new ReporteFila.Formato("Anexo V.6 de uno o varios…", "mdi2m-magnify", "report-export-icon-pdf",
                        () -> elegirYGenerar("Parque vehicular · anexo V.6", "Elige de qué vehículos generar la ficha del anexo V.6",
                            "mdi2c-car-outline", "una ficha por vehículo", com.sibim.service.ReporteParqueVehicularService::esVehiculo,
                            reporteService::exportParqueVehicularPdf)),
                    new ReporteFila.Formato("Resguardo de todos los vehículos", "mdi2c-car-outline", "report-export-icon-pdf",
                        completo(this::exportarResguardosVehiculares)),
                    new ReporteFila.Formato("Resguardo de uno o varios…", "mdi2m-magnify", "report-export-icon-pdf",
                        () -> elegirYGenerar("Resguardo por vehículo", "Elige de qué vehículos generar su resguardo individual",
                            "mdi2c-car-outline", "una hoja por vehículo", com.sibim.service.ReporteParqueVehicularService::esVehiculo,
                            v -> new com.sibim.service.ReporteResguardoVehicularService().exportar(v))))));
            com.sibim.service.ReporteCuentasConacService conac = new com.sibim.service.ReporteCuentasConacService();
            oficiales.add(ReporteFila.crear("mdi2s-scale-balance", "teal", "Saldos por cuenta contable (CONAC)",
                "Costo, depreciación acumulada y valor en libros de los bienes muebles por cuenta del Plan de Cuentas (1.2.4…), para conciliar con la contabilidad de Tesorería. En Excel trae también los bienes de cada cuenta.",
                null, "Exportar", pdfYExcel(
                    completo(() -> conac.exportSaldosPdf(productoService.getAll())),
                    completo(() -> conac.exportSaldosExcel(productoService.getAll())))));
            oficiales.add(ReporteFila.crear("mdi2w-web", "green", "Relación de Bienes Muebles (para publicar)",
                "El formato CONAC con código, descripción y valor en libros de cada bien activo, sin datos personales: para publicar el inventario en Transparencia y actualizarlo cada seis meses.",
                null, "Exportar", pdfYExcel(
                    completo(() -> conac.exportRelacionBienesMueblesPdf(productoService.getAll())),
                    completo(() -> conac.exportRelacionBienesMueblesExcel(productoService.getAll())))));
            oficiales.add(ReporteFila.crear("mdi2s-shield-lock-outline", "purple", "Auditoría Consolidada",
                "Resguardos activos por área, préstamos abiertos (vencidos primero) y resumen de operaciones. Para auditorías y cambios de administración.",
                null, null, List.of(pdf(completo(reporteService::exportAuditoriaPdf)))));
        }
        // Every área has the two formats a baja needs; only Patrimonio registers the baja itself.
        oficiales.add(ReporteFila.crear("mdi2f-file-remove-outline", "amber", "Solicitud de Baja",
            "Lo llena y firma el área que tiene el bien para pedir su baja a Patrimonio. Una página por bien.",
            null, null, List.of(new ReporteFila.Formato("PDF", "mdi2f-file-pdf-box", "report-export-icon-pdf",
                () -> formatoDeBaja("Solicitud de baja", "la solicitud de baja", reporteService::exportSolicitudBaja)))));
        oficiales.add(ReporteFila.crear("mdi2f-file-certificate-outline", "slate", "Dictamen Técnico de Baja",
            "Lo llena el área técnica que revisó el bien: estado, diagnóstico, si procede la baja y destino final. Se anexa a la solicitud de baja firmada.",
            null, "Generar", List.of(
                new ReporteFila.Formato("De uno o varios bienes…", "mdi2m-magnify", "report-export-icon-pdf",
                    () -> formatoDeBaja("Dictamen técnico de baja", "el dictamen técnico de baja", reporteService::exportDictamenBaja)),
                new ReporteFila.Formato("Formato en blanco", "mdi2f-file-outline", "report-export-icon-pdf",
                    completo(reporteService::exportDictamenBajaEnBlanco)))));

        if (!com.sibim.session.Permisos.exportaHojasDeCalculo())
            lblSubtitulo.setText("Listados de tus bienes y formatos de baja, en PDF");
        if (!control)
            lblAlcancePeriodo.setText("Aplica al Inventario y a las gráficas · vacío = todo el historial");
        listaListados.getChildren().setAll(listados);
        listaFormatos.getChildren().setAll(oficiales);
        for (VBox lista : List.of(listaListados, listaFormatos)) {
            List<Node> filas = lista.getChildren();
            filas.get(filas.size() - 1).getStyleClass().add("report-row-last");
        }
        if (buscarReporte != null) buscarReporte.textProperty().addListener((o, antes, q) -> filtrarReportes(q));
    }

    /** Only the rows that have every word typed; a section with none left hides too. */
    private void filtrarReportes(String consulta) {
        int visibles = 0;
        for (VBox lista : List.of(listaListados, listaFormatos)) {
            int enLista = 0;
            Node ultima = null;
            for (Node fila : lista.getChildren()) {
                boolean si = ReporteFila.coincide(fila, consulta);
                fila.setVisible(si); fila.setManaged(si);
                fila.getStyleClass().remove("report-row-last");
                if (si) { enLista++; ultima = fila; }
            }
            if (ultima != null) ultima.getStyleClass().add("report-row-last");
            lista.setVisible(enLista > 0); lista.setManaged(enLista > 0);
            javafx.scene.layout.HBox enc = lista == listaListados ? encListados : encFormatos;
            if (enc != null) { enc.setVisible(enLista > 0); enc.setManaged(enLista > 0); }
            visibles += enLista;
        }
        if (lblSinReportes != null) { lblSinReportes.setVisible(visibles == 0); lblSinReportes.setManaged(visibles == 0); }
    }

    // ── Inventario por área ────────────────────────────────────────────────────

    /** The MLA inventory of the áreas picked in a list — one, two or more; an área
     *  only gets to pick its own (productoService returns only those). */
    private void inventarioPorArea(boolean conFotos) {
        Scene scene = spinner.getScene();
        if (scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> productoService.getAll(),
            bienes -> elegirAreas(bienes, conFotos ? "mdi2c-camera-outline" : "mdi2f-file-document-outline",
                conFotos ? "Inventario por área, con fotos" : "Inventario por área, sin fotos",
                conFotos ? com.sibim.service.ReporteInventarioFotograficoService.maxBienesConFotos() : 0, scene,
                elegidos -> exportar(() -> conFotos ? reporteService.exportInventarioFotografico(elegidos)
                                                    : reporteService.exportInventarioSinFotos(elegidos), false)),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    /** The list to take the missing photos, of the áreas picked (only the ones with bienes without one). */
    private void sinFotoPorArea() {
        Scene scene = spinner.getScene();
        if (scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> productoService.getAll().stream().filter(com.sibim.service.FotosDeCarpeta::sinFoto).toList(),
            bienes -> elegirAreas(bienes, "mdi2c-camera-outline", "Bienes sin foto, para tomarlas", 0, scene,
                elegidos -> exportar(() -> new com.sibim.service.ReporteFotosPorTomarService().exportPdf(elegidos), false)),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    /** The ANEXO V.4 of the áreas picked: what an entrega-recepción of one área signs. */
    private void entregaRecepcionPorArea() {
        Scene scene = spinner.getScene();
        if (scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> productoService.getAll(),
            bienes -> elegirAreas(bienes, "mdi2c-clipboard-text-outline", "Entrega-Recepción (anexo V.4)", 0, scene,
                elegidos -> exportar(() -> reporteService.exportEntregaRecepcionPdf(elegidos), false)),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    /** @param maxBienes most bienes one document can take (the photos'), 0 for no limit
     *  @param generar   called with the bienes of the áreas picked */
    private void elegirAreas(List<Producto> bienes, String icono, String titulo, int maxBienes, Scene scene,
                             Consumer<List<Producto>> generar) {
        Map<String, List<Producto>> porArea = bienes.stream()
            .filter(p -> p.getArea() != null && p.getFechaBaja() == null)
            .collect(java.util.stream.Collectors.groupingBy(Producto::getArea));
        List<String> areas = com.sibim.config.Areas.getAllAreaNames().stream().filter(porArea::containsKey).toList();
        if (areas.isEmpty()) { NotificacionUtil.advertencia(scene, "No hay bienes activos en tus áreas"); return; }

        Dialog<ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.setTitle(titulo);
        dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dlg.getDialogPane().setPrefWidth(560);
        DialogUtil.applyStylesheet(dlg.getDialogPane());
        javafx.scene.layout.HBox header = DialogUtil.gradientHeader(icono, titulo,
            "Elige una o varias áreas",
            com.sibim.util.AppColors.PRIMARY, com.sibim.util.AppColors.PRIMARY_D);

        TextField buscar = new TextField();
        buscar.setPromptText("Buscar área…");
        buscar.getStyleClass().add("form-input");
        VBox lista = new VBox(2);
        List<CheckBox> casillas = new ArrayList<>();
        for (String area : areas) {
            CheckBox cb = new CheckBox(area);
            cb.setGraphic(FiltroArea.icono(area));
            cb.setGraphicTextGap(8);
            cb.setUserData(area);
            cb.setMaxWidth(Double.MAX_VALUE);
            javafx.scene.layout.HBox.setHgrow(cb, javafx.scene.layout.Priority.ALWAYS);
            Label cuenta = new Label(FormatUtils.plural(porArea.get(area).size(), "bien", "bienes"));
            cuenta.getStyleClass().add("org-area-count");
            cuenta.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            javafx.scene.layout.HBox fila = new javafx.scene.layout.HBox(8, cb, cuenta);
            fila.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            fila.getStyleClass().add("area-elegir-fila");
            // The whole row toggles, not just the box and its text.
            fila.setOnMouseClicked(e -> { if (e.getTarget() == fila || e.getTarget() == cuenta) cb.setSelected(!cb.isSelected()); });
            cb.selectedProperty().addListener((o, a, si) -> {
                fila.getStyleClass().remove("area-elegir-fila-sel");
                if (si) fila.getStyleClass().add("area-elegir-fila-sel");
            });
            casillas.add(cb);
            lista.getChildren().add(fila);
        }
        buscar.textProperty().addListener((o, a, q) -> {
            String t = q == null ? "" : q.trim().toLowerCase();
            for (CheckBox cb : casillas) {
                boolean ve = t.isEmpty() || ((String) cb.getUserData()).toLowerCase().contains(t);
                cb.getParent().setVisible(ve); cb.getParent().setManaged(ve);
            }
        });
        Hyperlink todas = new Hyperlink("Todas");
        todas.setTooltip(new Tooltip("Marcar todas las áreas de la lista (las que quedan con la búsqueda)"));
        todas.setOnAction(e -> casillas.stream().filter(cb -> cb.getParent().isVisible()).forEach(cb -> cb.setSelected(true)));
        Hyperlink ninguna = new Hyperlink("Ninguna");
        ninguna.setOnAction(e -> casillas.forEach(cb -> cb.setSelected(false)));
        javafx.scene.layout.HBox.setHgrow(buscar, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox barra = new javafx.scene.layout.HBox(4, buscar, todas, new Label("·"), ninguna);
        barra.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(320);
        scroll.getStyleClass().add("area-elegir-lista");
        Label resumen = new Label("Ninguna área elegida");
        resumen.setWrapText(true);
        resumen.getStyleClass().add("table-count-label");

        Button ok = (Button) dlg.getDialogPane().lookupButton(ButtonType.OK);
        ok.setText("Generar PDF");
        ok.getStyleClass().add("dialog-ok-btn");
        ok.setDisable(true);
        Runnable actualizar = () -> {
            List<String> elegidas = casillas.stream().filter(CheckBox::isSelected).map(cb -> (String) cb.getUserData()).toList();
            int total = elegidas.stream().mapToInt(a -> porArea.get(a).size()).sum();
            boolean demasiados = maxBienes > 0 && total > maxBienes;
            resumen.setText(elegidas.isEmpty() ? "Ninguna área elegida"
                : FormatUtils.plural(elegidas.size(), "área", "áreas") + " · " + FormatUtils.plural(total, "bien", "bienes")
                    + (demasiados ? " — con fotos caben hasta " + maxBienes + " bienes por documento: elige menos áreas o hazlo sin fotos" : ""));
            ok.setDisable(elegidas.isEmpty() || demasiados);
        };
        casillas.forEach(cb -> cb.selectedProperty().addListener((o, a, b) -> actualizar.run()));

        VBox content = new VBox(10, header, barra, scroll, resumen);
        content.setPadding(new javafx.geometry.Insets(0, 16, 16, 16));
        dlg.getDialogPane().setContent(DialogUtil.conEncabezadoArriba(content));
        Platform.runLater(buscar::requestFocus);

        dlg.showAndWait().filter(bt -> bt == ButtonType.OK).ifPresent(bt -> generar.accept(
            casillas.stream().filter(CheckBox::isSelected)
                .flatMap(cb -> porArea.get((String) cb.getUserData()).stream()).toList()));
    }

    // ── Resguardos por resguardante ────────────────────────────────────────────

    /** The PDF Resguardos prints, found by the person instead of the folio, and the
     *  bienes in their name that no resguardo covers; an área only finds its own
     *  people (the repositories return only its resguardos and bienes). */
    private void resguardoDePersona() {
        FichaPersona.abrir(null, spinner.getScene());
    }

    void elegirPersona(List<com.sibim.model.Resguardo> resguardos, List<Producto> bienes, Scene scene) {
        FichaPersona.mostrar(resguardos, bienes, null, scene);
    }

    /** The Inventario General in PDF comes alphabetical or ordered by área; Excel
     *  and CSV (Patrimonio's) can be sorted in the spreadsheet itself. */
    private List<ReporteFila.Formato> inventarioGeneral() {
        List<ReporteFila.Formato> f = new ArrayList<>(List.of(
            new ReporteFila.Formato("PDF alfabético", "mdi2f-file-pdf-box", "report-export-icon-pdf",
                delPeriodo((d, h) -> reporteService.exportInventarioPdf(d, h, false))),
            new ReporteFila.Formato("PDF por áreas", "mdi2f-file-pdf-box", "report-export-icon-pdf",
                delPeriodo((d, h) -> reporteService.exportInventarioPdf(d, h, true)))));
        if (com.sibim.session.Permisos.exportaHojasDeCalculo()) {
            f.add(excel(delPeriodo(reporteService::exportInventarioExcel)));
            f.add(csv(delPeriodo(reporteService::exportInventarioCsv)));
        }
        return f;
    }

    /** PDF, Excel and CSV for Patrimonio; PDF alone for the áreas. */
    private static List<ReporteFila.Formato> formatos(Runnable enPdf, Runnable enExcel, Runnable enCsv) {
        return com.sibim.session.Permisos.exportaHojasDeCalculo()
            ? List.of(pdf(enPdf), excel(enExcel), csv(enCsv))
            : List.of(pdf(enPdf));
    }

    /** PDF, and Excel for whoever exports spreadsheets. */
    private static List<ReporteFila.Formato> pdfYExcel(Runnable enPdf, Runnable enExcel) {
        return com.sibim.session.Permisos.exportaHojasDeCalculo()
            ? List.of(pdf(enPdf), excel(enExcel))
            : List.of(pdf(enPdf));
    }

    /** A report limited to the chosen period. */
    private Runnable delPeriodo(ExportPeriodo task) {
        return () -> {
            if (validarFechas()) exportar(() -> task.run(getDesde(), getHasta()), true);
        };
    }

    /** A report that always covers the whole history. */
    private Runnable completo(ExportTask task) {
        return () -> exportar(task, false);
    }

    /** The resguardo individual of every vehicle, one sheet each, with the resguardo in force. */
    private File exportarResguardosVehiculares() throws Exception {
        var vehiculos = productoService.getAll().stream()
            .filter(com.sibim.service.ReporteParqueVehicularService::esVehiculo)
            .toList();
        return new com.sibim.service.ReporteResguardoVehicularService().exportar(vehiculos);
    }

    private File exportarParqueVehicular() throws Exception {
        var vehiculos = productoService.getAll().stream()
            .filter(com.sibim.service.ReporteParqueVehicularService::esVehiculo)
            .toList();
        return reporteService.exportParqueVehicularPdf(vehiculos);
    }

    // ── Período ────────────────────────────────────────────────────────────────

    private void setPresetActive(Button active) {
        for (Button b : new Button[]{btnPresetHoy, btnPresetSemana, btnPresetMes, btnPresetAnio, btnPresetTodo}) {
            b.getStyleClass().remove("btn-preset-active");
        }
        if (active != null) active.getStyleClass().add("btn-preset-active");
    }

    private void applyPreset(Button source, LocalDate desde, LocalDate hasta) {
        updatingFromPreset = true;
        desdeField.setValue(desde);
        hastaField.setValue(hasta);
        updatingFromPreset = false;
        setPresetActive(source);
        cargarGraficas();
    }

    private void alCambiarFecha() {
        applyDateRangeStyle();
        periodoTexto.set(describirPeriodo(getDesde(), getHasta()));
        if (updatingFromPreset) return;
        setPresetActive(null);
        cargarGraficas();
    }

    /** What the "período" chip of a report says. */
    static String describirPeriodo(LocalDate desde, LocalDate hasta) {
        if (desde == null && hasta == null) return "Todo el historial";
        if (desde == null) return "Hasta " + FormatUtils.formatDate(hasta);
        if (hasta == null) return "Desde " + FormatUtils.formatDate(desde);
        if (desde.equals(hasta)) return FormatUtils.formatDate(desde);
        return FormatUtils.formatDate(desde) + " – " + FormatUtils.formatDate(hasta);
    }

    @FXML private void onReportHoy() {
        LocalDate hoy = LocalDate.now();
        applyPreset(btnPresetHoy, hoy, hoy);
    }
    @FXML private void onReportSemana() {
        LocalDate hoy = LocalDate.now();
        applyPreset(btnPresetSemana, hoy.minusDays(6), hoy);
    }
    @FXML private void onReportMes() {
        LocalDate hoy = LocalDate.now();
        applyPreset(btnPresetMes, hoy.withDayOfMonth(1), hoy);
    }
    @FXML private void onReportAnio() {
        LocalDate hoy = LocalDate.now();
        applyPreset(btnPresetAnio, hoy.withDayOfYear(1), hoy);
    }
    @FXML private void onReportTodo() {
        applyPreset(btnPresetTodo, null, null);
    }

    private LocalDate getDesde() { return desdeField.getValue(); }
    private LocalDate getHasta() { return hastaField.getValue(); }

    private boolean rangoInvalido() {
        return getDesde() != null && getHasta() != null && getDesde().isAfter(getHasta());
    }

    private void applyDateRangeStyle() {
        for (DatePicker campo : List.of(desdeField, hastaField)) {
            campo.getStyleClass().remove("field-error");
            if (rangoInvalido()) campo.getStyleClass().add("field-error");
        }
    }

    private boolean validarFechas() {
        if (!rangoInvalido()) return true;
        NotificacionUtil.advertencia(spinner.getScene(),
            "La fecha inicial debe ser anterior a la fecha final");
        AnimationUtils.shake(hastaField);
        return false;
    }

    // ── Exportación ────────────────────────────────────────────────────────────

    private void exportar(ExportTask task, boolean delPeriodo) {
        Scene scene = spinner.getScene();
        if (scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Generando reporte…",
            task::run,
            file -> {
                if (file == null) {
                    NotificacionUtil.advertencia(scene, delPeriodo
                        ? "Sin datos para el período seleccionado. Prueba con un rango diferente o elige «Todo»."
                        : "No hay datos para este reporte.");
                    return;
                }
                DialogUtil.showExportResultDialog(scene, file);
            },
            e -> NotificacionUtil.errorConAccion(scene,
                "Error al generar el reporte", "Reintentar", () -> exportar(task, delPeriodo))
        );
    }

    @FunctionalInterface
    interface FormatoPorBienes {
        File generar(List<Producto> bienes) throws Exception;
    }

    /** Picks the bien(es) from a search and generates the format — one page per bien. */
    private void formatoDeBaja(String titulo, String elFormato, FormatoPorBienes formato) {
        elegirYGenerar(titulo, "Elige de qué bienes generar " + elFormato + "; sale una página por bien",
            "mdi2f-file-remove-outline", "una página por bien", p -> true, formato);
    }

    /** One, some or all of the bienes that {@code cuales} takes, picked from a search, and
     *  the document of just those (12-nov-2026: «dar la opción de escoger uno, no todos»). */
    private void elegirYGenerar(String titulo, String subtitulo, String icono, String cadaUno,
                                java.util.function.Predicate<Producto> cuales, FormatoPorBienes formato) {
        Scene scene = spinner.getScene();
        if (scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> productoService.getAll().stream().filter(cuales).toList(),
            bienes -> {
                if (bienes.isEmpty()) { NotificacionUtil.advertencia(scene, "No hay bienes para este documento"); return; }
                List<Producto> elegidos = com.sibim.controller.dialogs.ElegirBienesDialog.show(titulo, subtitulo, icono, cadaUno, bienes);
                if (elegidos.isEmpty()) return;
                DialogUtil.runAsyncWithProgress(scene, "Generando…",
                    () -> formato.generar(elegidos),
                    file -> {
                        if (file == null) NotificacionUtil.advertencia(scene, "No hay datos para este reporte.");
                        else DialogUtil.showExportResultDialog(scene, file);
                    },
                    e -> NotificacionUtil.error(scene, "No se pudo generar el documento: " + com.sibim.util.MensajeError.de(e)));
            },
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    // ── Gráficas ───────────────────────────────────────────────────────────────

    private void cargarGraficas() {
        LocalDate desde = getDesde(), hasta = getHasta();
        graficaAreas.cargar(() -> {
            List<XYChart.Data<Number, String>> barras = new ArrayList<>();
            productoService.countByArea(20, desde, hasta)
                .forEach((area, cnt) -> barras.add(new XYChart.Data<>(cnt, area)));
            return barras;
        }, this::installBarClickHandlers);
        if (!categoriaCard.isVisible()) return;
        graficaCategorias.cargar(() -> {
            List<XYChart.Data<Number, String>> barras = new ArrayList<>();
            productoService.getValorPorCategoria(20, desde, hasta)
                .forEach(cv -> barras.add(new XYChart.Data<>(cv.valor(), cv.nombre())));
            return barras;
        }, series -> {});
    }

    private void installBarClickHandlers(XYChart.Series<Number, String> series) {
        for (XYChart.Data<Number, String> data : series.getData()) {
            Node node = data.getNode();
            if (node == null) continue;
            String area = data.getYValue();
            Tooltip.install(node, new Tooltip(area + "\nClic para ver en Bienes"));
            node.setCursor(javafx.scene.Cursor.HAND);
            node.setOnMouseClicked(e -> {
                com.sibim.session.NavigationContext.setPendingAreaFilter(area);
                MainController mc = MainController.getInstance();
                if (mc != null) mc.navigateTo("productos");
            });
            // XYChart lets a bar take the focus only with a screen reader on: with the keyboard
            // alone (Tab, then Enter) it couldn't be opened (2-dic-2026).
            if (node.focusTraversableProperty().isBound()) node.focusTraversableProperty().unbind();
            node.setFocusTraversable(true);
            AccessibilityUtils.asButton(node, area + " — ver en Bienes");
        }
    }

    /** A horizontal bar chart with its spinner and its "nothing in this period" state. */
    private static final class GraficaBarras {
        private final BarChart<Number, String> chart;
        private final ProgressIndicator spinner;
        private final VBox vacio;
        private int carga;

        GraficaBarras(BarChart<Number, String> chart, ProgressIndicator spinner, VBox vacio) {
            this.chart = chart;
            this.spinner = spinner;
            this.vacio = vacio;
        }

        /** @param datos   largest first; read off the FX thread
         *  @param listas  called once the bars are on screen */
        void cargar(Callable<List<XYChart.Data<Number, String>>> datos,
                    Consumer<XYChart.Series<Number, String>> listas) {
            int esta = ++carga;
            ver(spinner, true);
            AppExecutor.submit(() -> {
                List<XYChart.Data<Number, String>> barras;
                try {
                    barras = datos.call();
                } catch (Exception ex) {
                    barras = List.of();
                }
                List<XYChart.Data<Number, String>> resultado = barras;
                Platform.runLater(() -> {
                    // The dates changed again meanwhile: a newer load owns the chart.
                    if (esta != carga) return;
                    XYChart.Series<Number, String> series = new XYChart.Series<>();
                    // A vertical category axis draws its first entry at the bottom: add in
                    // reverse so the largest bar ends up on top.
                    resultado.forEach(d -> series.getData().add(0, d));
                    boolean hay = !resultado.isEmpty();
                    chart.setPrefHeight(alturaBarras(resultado.size()));
                    chart.getData().setAll(List.of(series));
                    ver(spinner, false);
                    ver(vacio, !hay);
                    ver(chart, hay);
                    if (hay) {
                        AnimationUtils.fadeInUp(chart, 350, 0);
                        // One extra pulse so the chart scene graph creates the bar nodes
                        Platform.runLater(() -> listas.accept(series));
                    }
                });
            });
        }

        private static void ver(Node n, boolean visible) {
            n.setVisible(visible);
            n.setManaged(visible);
        }

        /** Tall enough for one readable bar per row, whatever the number of rows. */
        private static double alturaBarras(int filas) {
            return Math.max(180, 70 + filas * 34.0);
        }
    }

    @FunctionalInterface
    interface ExportTask {
        File run() throws Exception;
    }

    @FunctionalInterface
    interface ExportPeriodo {
        File run(LocalDate desde, LocalDate hasta) throws Exception;
    }
}
