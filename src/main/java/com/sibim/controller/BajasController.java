package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.service.MovimientoService;
import com.sibim.service.ProductoService;
import com.sibim.service.ReporteService;
import com.sibim.session.SessionManager;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.ConfirmacionUtil;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;

/**
 * "Bajas patrimoniales": every bien given de baja in the user's áreas, with the
 * solicitud folio, dictamen, destino and acta; the acta can be regenerated and
 * (admin only) a bien reactivated. A baja itself is registered from Bienes, by
 * the administrator, against the área's signed solicitud de baja.
 *
 * <p>"Definitivas" (5-nov-2026): once the destino final is carried out with its
 * document, the administrator registers the baja definitiva here; it can no
 * longer be reactivated. "En proceso" are the ones still waiting for it.
 *
 * <p>Solicitudes de baja (5-nov-2026): an área asks for a baja from Bienes;
 * the administrator sees here how many are waiting and reviews them (also from
 * the bell and Inicio › Por hacer); an área sees its own with the answer.
 */
public class BajasController {

    private static final Logger log = LoggerFactory.getLogger(BajasController.class);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** How ProductoBajasDialog appends the solicitud's folio to the motivo. */
    static final String SEPARADOR_SOLICITUD = " · Solicitud de baja: ";

    @FXML private VBox rootPane;
    @FXML private ProgressIndicator spinner;
    @FXML private Label lblProceso, lblTotal, lblAnio, lblValor, lblSinSolicitud, lblResultados;
    @FXML private TextField searchField;
    @FXML private ComboBox<String> areaFilter;
    @FXML private ComboBox<Integer> anioFilter;
    @FXML private TableView<Producto> table;
    @FXML private TableColumn<Producto, LocalDate> colFecha;
    @FXML private TableColumn<Producto, String> colBien, colCodigo, colArea, colMotivo, colPapeles, colSolicitud,
        colDestino, colDictamen, colActa, colValor, colDefinitiva, colEstado;
    @FXML private Button btnActa, btnFicha, btnReactivar, btnDefinitiva;
    @FXML private javafx.scene.layout.HBox avisoSolicitudes;
    @FXML private Label lblSolicitudes;
    @FXML private Button btnSolicitudes;
    /** Todas · En proceso · Definitivas with how many each has (4-dic-2026; they were three
     *  small chips with the number in their text). */
    @FXML private javafx.scene.layout.HBox pestanas;
    private com.sibim.util.Pestanas<String> tabs;
    static final String TODAS = "TODAS", EN_PROCESO = "EN_PROCESO", DEFINITIVAS = "DEFINITIVAS";

    private final ProductoService productoService = new ProductoService();
    private final MovimientoService movimientoService = new MovimientoService();
    private final ReporteService reporteService = ReporteService.getInstance();
    private final com.sibim.service.SolicitudService solicitudes = new com.sibim.service.SolicitudService();

    private final ObservableList<Producto> bajas = FXCollections.observableArrayList();
    private final FilteredList<Producto> filtradas = new FilteredList<>(bajas, p -> true);

    /** The motivo without the appended folio. */
    static String motivo(Producto p) {
        String m = p.getMotivoBaja();
        if (m == null) return "";
        int i = m.indexOf(SEPARADOR_SOLICITUD);
        return i >= 0 ? m.substring(0, i) : m;
    }

    /** Folio of the signed solicitud de baja, or null for bajas registered before it was required. */
    static String folioSolicitud(Producto p) {
        String m = p.getMotivoBaja();
        if (m == null) return null;
        int i = m.indexOf(SEPARADOR_SOLICITUD);
        return i >= 0 ? m.substring(i + SEPARADOR_SOLICITUD.length()).trim() : null;
    }

    static String destino(String codigo) {
        if (codigo == null) return "";
        return switch (codigo) {
            case "DESTRUCCION" -> "Destrucción";
            case "DONACION" -> "Donación";
            case "SUBASTA" -> "Subasta";
            case "TRANSFERENCIA_ENTE" -> "Transferencia a otro ente";
            case "OTRO" -> "Otro";
            default -> codigo;
        };
    }

    @FXML
    public void initialize() {
        boolean admin = SessionManager.isAdmin();
        lblProceso.setText(admin
            ? "Para dar de baja: en Bienes selecciona el bien, pulsa \"Dar de baja\" y anota el folio de la solicitud "
              + "firmada del área. Lo que las áreas piden por SIBIM te llega aquí y en la campana."
            : "Las bajas las registra Patrimonio (administrador). Para pedir una: en Bienes selecciona el bien y "
              + "pulsa \"Solicitar baja\": a Patrimonio le llega el aviso. Imprime el formato, fírmalo y entrégalo.");
        btnReactivar.setVisible(admin);
        btnReactivar.setManaged(admin);
        btnDefinitiva.setVisible(admin);
        btnDefinitiva.setManaged(admin);
        tabs = new com.sibim.util.Pestanas<>(pestanas);
        tabs.agregar(TODAS, "mdi2f-format-list-bulleted", "Todas", "Todos los bienes dados de baja",
                com.sibim.util.Pestanas.Tono.NORMAL)
            .agregar(EN_PROCESO, "mdi2c-clock-outline", "En proceso",
                "Dados de baja cuyo destino final (destrucción, donación, subasta…) todavía no se ejecuta",
                com.sibim.util.Pestanas.Tono.AVISO)
            .agregar(DEFINITIVAS, "mdi2l-lock-outline", "Definitivas",
                "El destino final ya se ejecutó con su documento; ya no se pueden reactivar",
                com.sibim.util.Pestanas.Tono.GRIS);
        tabs.alCambiar(k -> aplicarFiltros());
        setupColumnas();

        colFecha.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getFechaBaja()));
        colFecha.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                setText(empty || d == null ? null : d.format(FMT));
            }
        });
        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCodigo()));
        colArea.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getArea()));
        colMotivo.setCellValueFactory(c -> new SimpleStringProperty(motivo(c.getValue())));
        colSolicitud.setCellValueFactory(c -> new SimpleStringProperty(
            Objects.requireNonNullElse(folioSolicitud(c.getValue()), "—")));
        colDestino.setCellValueFactory(c -> new SimpleStringProperty(destino(c.getValue().getTipoDestinoBaja())));
        colDictamen.setCellValueFactory(c -> new SimpleStringProperty(
            Objects.requireNonNullElse(c.getValue().getDictamenBaja(), "")));
        colActa.setCellValueFactory(c -> new SimpleStringProperty(
            Objects.requireNonNullElse(c.getValue().getNumeroActaBaja(), "")));
        colValor.setCellValueFactory(c -> new SimpleStringProperty(FormatUtils.formatCurrency(c.getValue().getValorTotal())));
        colDefinitiva.setCellValueFactory(c -> new SimpleStringProperty(definitiva(c.getValue())));

        // Eleven columns on a laptop screen: the long texts take two lines (the row has room
        // for them) and are cut after that, so the whole text is one hover away.
        List<TableColumn<Producto, String>> dosLineas = List.of(colArea);
        for (TableColumn<Producto, String> col : List.of(colArea, colDictamen, colDefinitiva))
            col.setCellFactory(c -> new TableCell<>() {
                { if (dosLineas.contains(col)) setWrapText(true); }
                /** Two lines at most: a long motivo doesn't make its row taller than the rest. */
                @Override protected double computePrefHeight(double ancho) {
                    double alto = super.computePrefHeight(ancho);
                    if (!isWrapText()) return alto;
                    double dos = Math.ceil(getFont().getSize() * 1.4 * 2) + snappedTopInset() + snappedBottomInset();
                    return Math.min(alto, dos);
                }
                @Override protected void updateItem(String texto, boolean empty) {
                    super.updateItem(texto, empty);
                    boolean hay = !empty && texto != null && !texto.isBlank();
                    setText(hay ? texto : null);
                    setTooltip(hay ? new Tooltip(texto) : null);
                }
            });

        var sorted = new javafx.collections.transformation.SortedList<>(filtradas);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        // Como Préstamos, Comodatos y Entrega-recepción: aquí era un renglón suelto.
        table.setPlaceholder(com.sibim.util.EmptyStateUtil.build("mdi2a-archive-arrow-down-outline",
            "No hay bienes dados de baja", "Saldrán aquí, con su acta"));
        com.sibim.util.Esqueleto.conCirculo(table, spinner);
        // The newest first (cargar sorts them): a hidden column can't be the table's order.
        com.sibim.util.MenuDeLaTabla.instalar(table, List.of(),
            List.of(colMotivo, colPapeles, colValor, colEstado, colFecha, colCodigo, colArea, colSolicitud,
                colDestino, colDictamen, colActa, colDefinitiva),
            DialogUtil.captureColumnReset(table, null), "Columnas que se ven y Restaurar columnas");

        // Several at once for the baja definitiva: one acta de destrucción covers a lot.
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        var sinSeleccion = table.getSelectionModel().selectedItemProperty().isNull();
        btnActa.disableProperty().bind(sinSeleccion);
        btnFicha.disableProperty().bind(sinSeleccion);
        table.getSelectionModel().getSelectedItems().addListener(
            (javafx.collections.ListChangeListener<Producto>) c -> actualizarBotones());
        actualizarBotones();
        table.setRowFactory(tv -> {
            TableRow<Producto> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) onFicha();
            });
            return row;
        });

        searchField.textProperty().addListener((o, a, b) -> aplicarFiltros());
        com.sibim.util.ConIconos.campo(searchField, "mdi2m-magnify");
        com.sibim.util.ConIconos.campo(areaFilter, "mdi2o-office-building-outline");
        com.sibim.util.ConIconos.campo(anioFilter, "mdi2c-calendar-range");
        FiltroArea.conIconos(areaFilter);
        com.sibim.util.FiltroEscribible.instalar(areaFilter, "Todas las áreas");
        areaFilter.valueProperty().addListener((o, a, b) -> aplicarFiltros());
        anioFilter.valueProperty().addListener((o, a, b) -> aplicarFiltros());
        rootPane.setOnKeyPressed(e -> { if (e.getCode() == KeyCode.F5) onRefresh(); });

        cargar();
        cargarSolicitudes();
        // The bell and Inicio › Por hacer open the inbox on arriving.
        if ("solicitudes".equals(com.sibim.session.NavigationContext.consumePendingAbrir())) {
            // Once the screen is shown: the inbox needs its window.
            if (rootPane.getScene() != null) javafx.application.Platform.runLater(this::onSolicitudes);
            else rootPane.sceneProperty().addListener(new javafx.beans.value.ChangeListener<>() {
                @Override public void changed(javafx.beans.value.ObservableValue<? extends javafx.scene.Scene> o,
                                              javafx.scene.Scene antes, javafx.scene.Scene ahora) {
                    if (ahora == null) return;
                    rootPane.sceneProperty().removeListener(this);
                    javafx.application.Platform.runLater(BajasController.this::onSolicitudes);
                }
            });
        }
    }

    /** The banner: how many solicitudes de baja wait for Patrimonio, or how the área's are going. */
    private void cargarSolicitudes() {
        if (!com.sibim.service.SolicitudService.disponible()) return;
        boolean admin = SessionManager.isAdmin();
        DialogUtil.runAsync(
            () -> admin ? textoPendientes(solicitudes.countPendientes(com.sibim.model.Solicitud.TIPO_BAJA))
                        : textoMias(solicitudes.deMisAreas()),
            texto -> {
                boolean hay = texto != null;
                avisoSolicitudes.setVisible(hay);
                avisoSolicitudes.setManaged(hay);
                if (!hay) return;
                lblSolicitudes.setText(texto);
                btnSolicitudes.setText(admin ? "Revisar" : "Ver");
            },
            e -> log.warn("No se pudieron contar las solicitudes de baja", e));
    }

    /** "2 solicitudes de baja por revisar: …", or null when there are none. */
    static String textoPendientes(int n) {
        if (n <= 0) return null;
        return (n == 1 ? "1 solicitud de baja por revisar" : n + " solicitudes de baja por revisar")
            + ": las áreas piden dar de baja estos bienes. Revisa cada uno y decide si procede.";
    }

    /** "Tus solicitudes de baja: 2 en espera · 1 dado de baja · 1 no procede", or null without any. */
    static String textoMias(List<com.sibim.model.Solicitud> todas) {
        List<com.sibim.model.Solicitud> bajas = todas.stream().filter(com.sibim.model.Solicitud::esBaja).toList();
        return bajas.isEmpty() ? null : "Tus solicitudes de baja: " + resumenMias(bajas);
    }

    /** "2 en espera · 1 dado de baja · 1 no procede" (also on an área's Inicio). */
    static String resumenMias(List<com.sibim.model.Solicitud> todas) {
        List<com.sibim.model.Solicitud> bajas = todas.stream().filter(com.sibim.model.Solicitud::esBaja).toList();
        long sinFormato = bajas.stream().filter(com.sibim.model.Solicitud::faltaFormato).count();
        long espera = bajas.stream().filter(com.sibim.model.Solicitud::isPendiente).count() - sinFormato;
        long dadas = bajas.stream().filter(s -> com.sibim.model.Solicitud.ESTADO_APROBADA.equals(s.estado())).count();
        long no = bajas.size() - sinFormato - espera - dadas;
        List<String> partes = new java.util.ArrayList<>();
        if (sinFormato > 0) partes.add(sinFormato + (sinFormato == 1 ? " formato por entregar" : " formatos por entregar"));
        if (espera > 0) partes.add(espera + " en espera");
        if (dadas > 0) partes.add(dadas + (dadas == 1 ? " dado de baja" : " dados de baja"));
        if (no > 0) partes.add(no + " no procede" + (no == 1 ? "" : "n"));
        return String.join(" · ", partes);
    }

    @FXML private void onSolicitudes() {
        com.sibim.controller.dialogs.SolicitudesDialog.show(rootPane.getScene(),
            com.sibim.controller.dialogs.SolicitudesDialog.BAJAS, () -> { cargar(); cargarSolicitudes(); });
    }

    private void cargar() {
        DialogUtil.loadAsync(spinner, rootPane.getScene(),
            () -> productoService.getAllIncludingBaja().stream().filter(Producto::isDadoDeBaja)
                .sorted(java.util.Comparator.comparing(Producto::getFechaBaja,
                    java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))).toList(),
            lista -> {
                bajas.setAll(lista);
                Integer anio = anioFilter.getValue();
                com.sibim.util.FiltroEscribible.opciones(areaFilter, lista.stream().map(Producto::getArea)
                    .filter(Objects::nonNull).distinct().sorted().toList());
                anioFilter.getItems().setAll(lista.stream().map(Producto::getFechaBaja).filter(Objects::nonNull)
                    .map(LocalDate::getYear).distinct().sorted(java.util.Comparator.reverseOrder()).toList());
                if (anio != null && anioFilter.getItems().contains(anio)) anioFilter.setValue(anio);
                actualizarTarjetas();
                aplicarFiltros();
            },
            "No se pudieron cargar las bajas", log);
    }

    /** "05/11/2026 · Acta de destrucción 12", or "En proceso". */
    static String definitiva(Producto p) {
        if (p.getBajaDefinitivaFecha() == null) return "En proceso";
        String doc = p.getBajaDefinitivaDocumento();
        return p.getBajaDefinitivaFecha().format(FMT) + (doc != null && !doc.isBlank() ? " · " + doc : "");
    }

    private void actualizarBotones() {
        List<Producto> sel = table.getSelectionModel().getSelectedItems();
        // From the list itself: inside this listener the table has not set its selected item
        // yet, so with one baja picked «Reactivar» stayed off (2-dic-2026).
        Producto uno = sel.size() == 1 ? sel.get(0) : null;
        btnReactivar.setDisable(uno == null || sel.size() > 1 || uno.isBajaDefinitiva());
        long pendientes = sel.stream().filter(p -> p != null && !p.isBajaDefinitiva()).count();
        btnDefinitiva.setDisable(pendientes == 0);
        btnDefinitiva.setText(pendientes > 1 ? "Baja definitiva (" + pendientes + ")" : "Baja definitiva");
    }

    private void actualizarTarjetas() {
        int anioActual = LocalDate.now().getYear();
        lblTotal.setText(String.valueOf(bajas.size()));
        lblAnio.setText(String.valueOf(bajas.stream()
            .filter(p -> p.getFechaBaja() != null && p.getFechaBaja().getYear() == anioActual).count()));
        lblValor.setText(FormatUtils.formatCurrency(bajas.stream().map(Producto::getValorTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add)));
        lblSinSolicitud.setText(String.valueOf(bajas.stream().filter(p -> folioSolicitud(p) == null).count()));
    }

    private void aplicarFiltros() {
        String q = searchField.getText() == null ? "" : searchField.getText().strip().toLowerCase();
        String area = areaFilter.getValue();
        Integer anio = anioFilter.getValue();
        java.util.function.Predicate<Producto> sinPestana = p -> {
            if (area != null && !area.equals(p.getArea())) return false;
            if (anio != null && (p.getFechaBaja() == null || p.getFechaBaja().getYear() != anio)) return false;
            if (q.isEmpty()) return true;
            // Every word, without accents (2-dic-2026: «tesoreria» found nothing), and also
            // by número anterior, serie and resguardante, as in Bienes.
            return DialogUtil.coincide(textoDeBusqueda(p), q);
        };
        // Each tab with how many it has with the other filters.
        List<Producto> base = bajas.stream().filter(sinPestana).toList();
        long definitivas = base.stream().filter(Producto::isBajaDefinitiva).count();
        tabs.numero(TODAS, base.size());
        tabs.numero(EN_PROCESO, (int) (base.size() - definitivas));
        tabs.numero(DEFINITIVAS, (int) definitivas);
        String pestana = tabs.elegida();
        filtradas.setPredicate(p -> sinPestana.test(p) && enPestana(p, pestana));
        lblResultados.setText(FormatUtils.plural(filtradas.size(), "resultado", "resultados"));
    }

    static boolean enPestana(Producto p, String pestana) {
        if (EN_PROCESO.equals(pestana)) return !p.isBajaDefinitiva();
        if (DEFINITIVAS.equals(pestana)) return p.isBajaDefinitiva();
        return true;
    }

    // ── Columnas (4-dic-2026, as in Bienes) ──────────────────────────────

    /** The drawing of each motivo of the solicitud de baja. */
    static String iconoDeMotivo(String motivo) {
        String m = motivo == null ? "" : java.text.Normalizer.normalize(motivo, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        if (m.contains("inservible") || m.contains("descompuest")) return "mdi2h-hammer-wrench";
        if (m.contains("obsolet")) return "mdi2t-timer-sand";
        if (m.contains("desgaste")) return "mdi2r-reload";
        if (m.contains("robo")) return "mdi2a-alert-octagon-outline";
        if (m.contains("extravi")) return "mdi2m-map-marker-question-outline";
        if (m.contains("siniestro")) return "mdi2f-fire";
        return "mdi2f-file-document-edit-outline";
    }

    private void setupColumnas() {
        colBien.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        com.sibim.util.CeldaDosLineas.instalar(colBien, p -> com.sibim.util.CeldaDosLineas.Lineas
            .conCodigo(p.getNombre(), p.getCodigo(), p.getArea())
            .conCategoria(p.getCategoriaNombre(), p.getCategoriaColor())
            .conIconoAbajo("mdi2b-barcode"), true);
        colMotivo.setCellValueFactory(c -> new SimpleStringProperty(motivo(c.getValue())));
        com.sibim.util.CeldaDosLineas.instalar(colMotivo, p -> com.sibim.util.CeldaDosLineas.Lineas
            .de(motivo(p).isBlank() ? "Sin motivo" : motivo(p), p.getFechaBaja() == null ? null
                : ResguardosController.fechaCorta(p.getFechaBaja()))
            .conIconoArriba(iconoDeMotivo(motivo(p))).conIconoAbajo("mdi2c-calendar-outline"), false);
        colPapeles.setCellFactory(col -> new TableCell<>() {
            private final javafx.scene.layout.VBox solicitud = papel("Solicitud");
            private final javafx.scene.layout.VBox dictamen = papel("Dictamen");
            private final javafx.scene.layout.VBox acta = papel("Acta");
            private final javafx.scene.layout.HBox caja = new javafx.scene.layout.HBox(12, solicitud, dictamen, acta);
            private final Tooltip tip = new Tooltip();
            { caja.setAlignment(javafx.geometry.Pos.CENTER_LEFT); }
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                setText(null);
                Producto p = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (p == null) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                String[] que = { folioSolicitud(p), p.getDictamenBaja(), p.getNumeroActaBaja() };
                javafx.scene.layout.VBox[] cajas = { solicitud, dictamen, acta };
                String[] nombres = { "Solicitud", "Dictamen", "Acta" };
                StringBuilder dice = new StringBuilder();
                for (int i = 0; i < 3; i++) {
                    boolean hay = que[i] != null && !que[i].isBlank();
                    cajas[i].getStyleClass().setAll("baja-papel", hay ? "baja-papel-si" : "baja-papel-no");
                    ((org.kordamp.ikonli.javafx.FontIcon) cajas[i].getChildren().get(0))
                        .setIconLiteral(hay ? "mdi2f-file-check-outline" : "mdi2f-file-question-outline");
                    if (i > 0) dice.append('\n');
                    dice.append(nombres[i]).append(": ").append(hay ? que[i].trim() : "falta");
                }
                tip.setText(dice.toString());
                setTooltip(tip);
                setAccessibleText(dice.toString().replace('\n', ','));
                setGraphic(caja);
            }
        });
        if (!colValor.getStyleClass().contains("col-derecha")) colValor.getStyleClass().add("col-derecha");
        colEstado.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isBajaDefinitiva() ? "Definitiva" : "En proceso"));
        colEstado.setCellFactory(col -> new TableCell<>() {
            private final Label pastilla = new Label();
            private final Tooltip tip = new Tooltip();
            { pastilla.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); tip.setWrapText(true); tip.setMaxWidth(300); }
            @Override protected void updateItem(String palabra, boolean empty) {
                super.updateItem(palabra, empty);
                setText(null);
                Producto p = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (p == null || palabra == null) { setGraphic(null); setTooltip(null); return; }
                boolean def = p.isBajaDefinitiva();
                pastilla.setText(palabra);
                pastilla.getStyleClass().setAll("label", "cell-badge", def ? "cell-badge-muted" : "cell-badge-warning");
                com.sibim.util.ConIconos.pastilla(pastilla, def ? "mdi2l-lock-outline" : "mdi2c-clock-outline");
                tip.setText(def ? "Definitiva: " + definitiva(p)
                    : "En proceso: falta ejecutar su destino final (destrucción, donación, subasta…)");
                setTooltip(tip);
                setGraphic(pastilla);
            }
        });
        com.sibim.util.ConIconos.titulo(colBien, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colMotivo, "mdi2f-file-document-edit-outline");
        com.sibim.util.ConIconos.titulo(colPapeles, "mdi2f-file-document-multiple-outline");
        com.sibim.util.ConIconos.titulo(colValor, "mdi2c-currency-usd");
        com.sibim.util.ConIconos.titulo(colEstado, "mdi2c-clipboard-check-outline");
    }

    private static javafx.scene.layout.VBox papel(String nombre) {
        org.kordamp.ikonli.javafx.FontIcon f = com.sibim.util.ConIconos.icono("mdi2f-file-question-outline", "baja-papel-icono");
        Label t = new Label(nombre);
        t.getStyleClass().add("baja-papel-texto");
        javafx.scene.layout.VBox v = new javafx.scene.layout.VBox(1, f, t);
        v.setAlignment(javafx.geometry.Pos.CENTER);
        v.getStyleClass().add("baja-papel");
        return v;
    }

    static String textoDeBusqueda(Producto p) {
        StringBuilder sb = new StringBuilder();
        for (String t : new String[]{p.getCodigo(), p.getNombre(), p.getMotivoBaja(), p.getBajaDefinitivaDocumento(),
                p.getDictamenBaja(), p.getNumeroActaBaja(), p.getArea(), p.getNumeroSerie(), p.getResguardante(),
                com.sibim.util.ProductoUtils.inventarioAnterior(p)})
            if (t != null) sb.append(t).append(' ');
        return sb.toString();
    }

    @FXML private void onRefresh() { cargar(); cargarSolicitudes(); }

    @FXML private void onLimpiar() {
        searchField.clear();
        areaFilter.setValue(null);
        anioFilter.setValue(null);
        tabs.elegir(TODAS);
        aplicarFiltros();
    }

    @FXML private void onDefinitiva() {
        if (!SessionManager.isAdmin()) return;
        List<Producto> elegidos = table.getSelectionModel().getSelectedItems().stream()
            .filter(p -> p != null && !p.isBajaDefinitiva()).toList();
        if (elegidos.isEmpty()) return;
        BajaDefinitivaDialog.pedir(elegidos).ifPresent(datos -> DialogUtil.runAsync(
            () -> productoService.bajaDefinitiva(elegidos, datos.fecha(), datos.documento(), datos.destino()),
            n -> {
                cargar();
                NotificacionUtil.exitoConAccion(table.getScene(),
                    FormatUtils.plural(n, "baja definitiva registrada", "bajas definitivas registradas"),
                    "Deshacer", () -> DialogUtil.runAsync(() -> productoService.quitarBajaDefinitiva(elegidos),
                        this::cargar,
                        e -> NotificacionUtil.error(table.getScene(), "No se pudo deshacer: " + com.sibim.util.MensajeError.de(e))));
            },
            e -> NotificacionUtil.error(table.getScene(),
                e instanceof ProductoService.ValidationException ? e.getMessage() : "No se pudo registrar la baja definitiva")));
    }

    @FXML private void onActa() {
        Producto p = table.getSelectionModel().getSelectedItem();
        if (p != null) generar("Generando acta de baja…", () -> reporteService.exportActaBaja(p));
    }

    @FXML private void onFicha() {
        Producto p = table.getSelectionModel().getSelectedItem();
        if (p != null) generar("Generando ficha técnica…",
            () -> reporteService.exportFichaTecnica(p, movimientoService.getByProducto(p.getId())));
    }

    @FXML private void onReactivar() {
        Producto p = table.getSelectionModel().getSelectedItem();
        if (p == null || !SessionManager.isAdmin()) return;
        if (!ConfirmacionUtil.confirmar("Reactivar bien",
                "¿Regresar \"" + p.getNombre() + "\" al inventario activo? Vuelve con su mismo código ("
                    + p.getCodigo() + "): los números no se le dan a otro bien.", "Reactivar"))
            return;
        DialogUtil.runAsync(() -> productoService.reactivar(p.getId()),
            () -> { NotificacionUtil.exito(table.getScene(), "\"" + p.getNombre() + "\" reactivado"); cargar(); },
            e -> NotificacionUtil.error(table.getScene(),
                e instanceof ProductoService.ValidationException ? e.getMessage() : "No se pudo reactivar el bien"));
    }

    @FXML private void onExportPdf()   { exportar(() -> reporteService.exportBajasPdf(List.copyOf(filtradas))); }
    @FXML private void onExportExcel() { exportar(() -> reporteService.exportBajasExcel(List.copyOf(filtradas))); }
    @FXML private void onExportCsv()   { exportar(() -> reporteService.exportBajasCsv(List.copyOf(filtradas))); }

    private void exportar(Callable<File> tarea) {
        if (filtradas.isEmpty()) {
            NotificacionUtil.advertencia(table.getScene(), "No hay bajas que exportar con los filtros actuales");
            return;
        }
        generar("Generando reporte de bajas…", tarea);
    }

    private void generar(String mensaje, Callable<File> tarea) {
        DialogUtil.runAsyncWithProgress(table.getScene(), mensaje, tarea,
            file -> DialogUtil.showExportResultDialog(table.getScene(), file),
            ex -> { log.error(mensaje, ex); NotificacionUtil.error(table.getScene(), "No se pudo generar el documento"); });
    }
}
