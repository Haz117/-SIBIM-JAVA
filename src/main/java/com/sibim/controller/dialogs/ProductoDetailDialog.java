package com.sibim.controller.dialogs;

import com.sibim.model.Movimiento;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.repository.PriceHistoryRepository;
import com.sibim.service.MantenimientoService;
import com.sibim.service.MovimientoService;
import com.sibim.service.PrestamoService;
import com.sibim.service.ProductoService;
import com.sibim.controller.dialogs.MovimientoTimelineDialog;
import com.sibim.service.ReporteService;
import com.sibim.service.ResguardoService;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.QrUtils;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.stage.FileChooser;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Read-only detail dialog for a {@link Producto}.
 *  Extracted from ProductosController to keep it under 700 lines. */
public final class ProductoDetailDialog {

    private ProductoDetailDialog() {}

    /** Everything show() needs from the DB, loaded off the FX thread in one batch —
     *  see the comment on show() below for why this exists. */
    private record DetalleData(
        List<Movimiento> movimientos,
        List<String> fotos,
        List<Resguardo> resguardos,
        List<Prestamo> prestamos,
        List<MantenimientoService.Alerta> alertas,
        String qr,
        List<PriceHistoryRepository.PriceHistoryEntry> precios
    ) {}

    /** Opens the read-only bien detail dialog. Loads movimientos, fotos, resguardos,
     *  préstamos and alertas de mantenimiento — 5 sequential JDBC round-trips — on a
     *  background thread first; doing them inline on the FX thread (as this used to)
     *  freezes the whole app on every double-click of a row in Bienes/Depreciación/
     *  Organigrama for as long as those 5 queries take. */
    public static void show(Producto p, Scene scene, MovimientoService movimientoService, Logger log) {
        show(p, scene, movimientoService, log, null);
    }

    /** @param alEditar opens the form on this bien (an "Editar" button), or null for none */
    public static void show(Producto p, Scene scene, MovimientoService movimientoService, Logger log, Runnable alEditar) {
        show(p, scene, movimientoService, log, alEditar, null);
    }

    /** @param alCambiar run when its person was changed from here («Cambiar»), or null */
    public static void show(Producto p, Scene scene, MovimientoService movimientoService, Logger log, Runnable alEditar, Runnable alCambiar) {
        DialogUtil.runAsyncWithProgress(scene, "Cargando detalle del bien…",
            () -> {
                List<Movimiento> movimientos = List.of();
                try {
                    List<Movimiento> result = movimientoService.getByProducto(p.getId());
                    if (result != null) movimientos = result;
                } catch (Exception ex) { log.warn("No se pudo cargar historial de movimientos para '{}': {}", p.getCodigo(), ex.getMessage()); }

                List<String> fotosGaleria = List.of();
                try { fotosGaleria = new ProductoService().getFotosByProductoId(p.getId()); }
                catch (Exception ex) { log.warn("No se pudo cargar galería de fotos para '{}': {}", p.getCodigo(), ex.getMessage()); }

                List<Resguardo> resguardoHistory = List.of();
                try { resguardoHistory = new ResguardoService().getByProductoId(p.getId()); }
                catch (Exception ex) { log.warn("No se pudo cargar historial de resguardos para '{}': {}", p.getCodigo(), ex.getMessage()); }

                List<Prestamo> prestamoHistory = List.of();
                try { prestamoHistory = new PrestamoService().getByProductoId(p.getId()); }
                catch (Exception ex) { log.warn("No se pudo cargar historial de préstamos para '{}': {}", p.getCodigo(), ex.getMessage()); }

                List<MantenimientoService.Alerta> alertas = List.of();
                try { alertas = new MantenimientoService().getAlertas(p.getId()); }
                catch (Exception ex) { log.warn("No se pudo cargar alertas de mantenimiento para '{}': {}", p.getCodigo(), ex.getMessage()); }

                // The link to the published ficha if there is one, else the data as text.
                String qr;
                try { qr = com.sibim.service.FichaPublica.contenidoQr(p); }
                catch (RuntimeException ex) { qr = QrUtils.contenidoBien(p); }

                // Amounts: not for a dirección (Permisos.veValores), and read here,
                // off the FX thread, like everything else this dialog shows.
                List<PriceHistoryRepository.PriceHistoryEntry> precios = List.of();
                if (p.getId() != null && com.sibim.session.Permisos.veValores()) {
                    try { precios = new PriceHistoryRepository().findByProducto(p.getId()); }
                    catch (Exception ex) { log.warn("No se pudo cargar historial de precios: {}", ex.getMessage()); }
                }

                return new DetalleData(movimientos, fotosGaleria, resguardoHistory, prestamoHistory, alertas, qr, precios);
            },
            data -> buildAndShow(p, scene, log, data, alEditar, alCambiar),
            ex -> {
                log.error("No se pudo cargar el detalle del bien '{}'", p.getCodigo(), ex);
                NotificacionUtil.error(scene, "No se pudo cargar el detalle del bien");
            }
        );
    }

    // TableColumn<PriceHistoryRepository.PriceHistoryEntry,?>... varargs to addAll() triggers
    // Java's inherent generic-array-creation warning — inescapable with this API, not a real risk.
    @SuppressWarnings("unchecked")
    private static void buildAndShow(Producto p, Scene scene, Logger log, DetalleData loaded, Runnable alEditar, Runnable alCambiar) {
        final List<Movimiento> movs = loaded.movimientos();
        final List<String> _fotosGaleria = loaded.fotos();
        final List<Resguardo> _resguardos = loaded.resguardos();
        final List<Prestamo> _prestamos = loaded.prestamos();

        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Detalle del Bien");

        ButtonType fichaBtn    = new ButtonType("Imprimir ficha",        ButtonBar.ButtonData.LEFT);
        ButtonType timelineBtn = new ButtonType("Historial del bien",    ButtonBar.ButtonData.LEFT);
        dialog.getDialogPane().getButtonTypes().addAll(fichaBtn, timelineBtn, ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(560);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        Button btnFicha = (Button) dialog.getDialogPane().lookupButton(fichaBtn);
        btnFicha.getStyleClass().add("btn-secondary");
        btnFicha.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume();
            DialogUtil.runAsyncWithProgress(
                scene,
                "Generando ficha técnica…",
                () -> ReporteService.getInstance().exportFichaTecnica(p, movs),
                file -> DialogUtil.showExportResultDialog(scene, file),
                ex -> NotificacionUtil.error(scene, "No se pudo generar la ficha técnica")
            );
        });

        // What is seen here gets corrected from here, not closing and looking for a button.
        if (alEditar != null) {
            ButtonType editarBtn = new ButtonType(com.sibim.session.Permisos.editaFichaCompleta() ? "Editar" : "Actualizar datos",
                ButtonBar.ButtonData.OTHER);
            dialog.getDialogPane().getButtonTypes().add(0, editarBtn);
            Button btnEditar = (Button) dialog.getDialogPane().lookupButton(editarBtn);
            btnEditar.getStyleClass().add("btn-primary");
            btnEditar.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2p-pencil"));
            btnEditar.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
                event.consume();
                dialog.close();
                // After this window is really gone: one opened while its event loop unwinds freezes the app.
                javafx.application.Platform.runLater(alEditar);
            });
        }

        Button btnTimeline = (Button) dialog.getDialogPane().lookupButton(timelineBtn);
        btnTimeline.getStyleClass().add("btn-secondary");
        btnTimeline.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2h-history"));
        btnTimeline.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume();
            dialog.close();
            MovimientoTimelineDialog.show(p, scene, new MovimientoService());
        });

        VBox root = new VBox(14);
        root.setPadding(new Insets(14, 20, 14, 20));   // the header card stuck to the window's top edge

        // ── Header card ────────────────────────────────────────────────
        HBox headerCard = new HBox(14);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(14, 18, 14, 18));
        headerCard.getStyleClass().add("dlg-detail-header");

        // Thumbnail / category monogram
        StackPane thumbPane = new StackPane();
        thumbPane.setMinSize(52, 52); thumbPane.setMaxSize(52, 52);
        boolean photoLoaded = false;
        if (p.getFotoUrl() != null && !p.getFotoUrl().isBlank()) {
            try {
                ImageView iv = new ImageView(
                    new Image(com.sibim.util.ImageUtils.uri(p.getFotoUrl()), 52, 52, true, true, true));
                iv.setFitWidth(52); iv.setFitHeight(52); iv.setPreserveRatio(true);
                thumbPane.getChildren().add(iv);
                thumbPane.getStyleClass().addAll("dlg-thumb-photo", "foto-cell-box-clickable");
                thumbPane.setOnMouseClicked(e -> DialogUtil.showPhotoViewer(p.getFotoUrl(), p.getNombre()));
                AccessibilityUtils.asButton(thumbPane, "Ver foto de " + p.getNombre());
                photoLoaded = true;
            } catch (Exception ex) { log.warn("No se pudo cargar thumbnail de detalle: {}", p.getFotoUrl(), ex); }
        }
        if (!photoLoaded) {
            String monogramBg  = p.getCategoriaColor() != null ? p.getCategoriaColor() + "22" : "#EEF2FF";
            String monogramFg  = p.getCategoriaColor() != null ? p.getCategoriaColor() : "#9F2241";
            String monogramTxt = p.getCategoriaNombre() != null && !p.getCategoriaNombre().isBlank()
                ? String.valueOf(p.getCategoriaNombre().charAt(0)).toUpperCase() : "B";
            Label monogram = new Label(monogramTxt);
            monogram.getStyleClass().add("dlg-monogram");
            monogram.setStyle("-fx-text-fill: " + monogramFg + ";");
            thumbPane.getChildren().add(monogram);
            thumbPane.getStyleClass().add("dlg-thumb-monogram");
            thumbPane.setStyle("-fx-background-color: " + monogramBg + ";");
        }

        // Name + meta row
        VBox nameSection = new VBox(5);
        HBox.setHgrow(nameSection, Priority.ALWAYS);

        Label nameLbl = new Label(p.getNombre());
        nameLbl.getStyleClass().add("dlg-detail-name");
        // 27-nov-2026: at 280 px a long name took four lines beside an empty half of the card.
        nameLbl.setWrapText(true); nameLbl.setMaxWidth(Double.MAX_VALUE);
        nameLbl.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);

        Label statusBadge = new Label(p.getEstado().getEtiqueta());
        statusBadge.getStyleClass().add(switch (p.getEstado()) {
            case VENCIDO    -> "dlg-status-purple";
            default         -> "dlg-status-ok";
        });
        Label codeLbl = new Label("# " + p.getCodigo());
        codeLbl.getStyleClass().add("dlg-detail-code");

        HBox meta = new HBox(8, codeLbl, statusBadge);
        meta.setAlignment(Pos.CENTER_LEFT);
        nameSection.getChildren().addAll(nameLbl, meta);

        // QR thumbnail — small preview, click to expand
        javafx.scene.image.Image qrSmall = QrUtils.generateQr(loaded.qr(), 104);
        StackPane qrPane = new StackPane();
        qrPane.setMinSize(52, 52); qrPane.setMaxSize(52, 52);
        qrPane.getStyleClass().add("dlg-qr-thumb");
        if (qrSmall != null) {
            ImageView qrIv = new ImageView(qrSmall);
            qrIv.setFitWidth(44); qrIv.setFitHeight(44); qrIv.setPreserveRatio(true);
            qrPane.getChildren().add(qrIv);
            Tooltip qrTip = new Tooltip("Código QR — clic para ampliar");
            Tooltip.install(qrPane, qrTip);
            qrPane.setOnMouseClicked(e -> showQrPopup(p, loaded.qr(), scene));
            AccessibilityUtils.asButton(qrPane, "Ampliar código QR");
            qrPane.getStyleClass().add("dlg-qr-thumb-clickable");
        }

        headerCard.getChildren().addAll(thumbPane, nameSection, qrPane);

        // ── Detail grid ────────────────────────────────────────────────
        GridPane g = new GridPane();
        g.setHgap(16); g.setVgap(9);
        g.setPadding(new Insets(0, 0, 4, 0));
        g.getColumnConstraints().addAll(colConstraint(140, false), colConstraint(300, true));

        String stockClass = switch (p.getEstado()) {
            default         -> "dlg-detail-stock-ok";
        };

        // Build rows dynamically so new fields (marca/modelo/serie) are shown only when present
        record Row(String key, String val, String styleClass) {}
        ArrayList<Row> rowList = new ArrayList<>();
        rowList.add(new Row("Categoría",       p.getCategoriaNombre() != null ? p.getCategoriaNombre() : "—", null));
        rowList.add(new Row("Área",            p.getArea() != null ? p.getArea() : "—", null));
        rowList.add(new Row("Resguardante",    p.getResguardante() != null && !p.getResguardante().isBlank() ? p.getResguardante() : "—", null));
        String marca = p.getMarca();
        if (marca != null && !marca.isBlank()) rowList.add(new Row("Marca", marca, null));
        String modelo = p.getModelo();
        if (modelo != null && !modelo.isBlank()) rowList.add(new Row("Modelo", modelo, null));
        String serie = p.getNumeroSerie();
        if (serie != null && !serie.isBlank()) rowList.add(new Row("Número de serie", serie, null));
        String siacor = p.getClaveSiacor();
        if (siacor != null && !siacor.isBlank()) rowList.add(new Row("Clave SIACOR", siacor, null));
        String estadoFisico = p.getEstadoFisico();
        if (estadoFisico != null && !estadoFisico.isBlank()) rowList.add(new Row("Estado físico", estadoFisico, null));
        String numeroFactura = p.getNumeroFactura();
        if (numeroFactura != null && !numeroFactura.isBlank()) rowList.add(new Row("N° factura", numeroFactura, null));
        String folioFiscal = p.getFolioFiscal();
        if (folioFiscal != null && !folioFiscal.isBlank()) rowList.add(new Row("Folio fiscal", folioFiscal, null));
        rowList.add(new Row("Cantidad",        String.valueOf(p.getStockActual()), stockClass));
        rowList.add(new Row("Unidad",          p.getUnidad() != null ? p.getUnidad().getEtiqueta() : "—", null));
        // Without its costo captured it is not worth $0.00 (18-nov-2026: 1,080 bienes have 0
        // saved): said as such, as Bienes and the resguardo say «—».
        boolean sinCosto = p.getPrecioCompra() == null || p.getPrecioCompra().signum() == 0;
        String sinCapturar = com.sibim.session.Permisos.veValores() ? "Sin capturar" : "—";
        rowList.add(new Row("Costo de adquisición", sinCosto ? sinCapturar : com.sibim.session.Permisos.pesos(p.getPrecioCompra()), null));
        rowList.add(new Row("Valor patrimonial", sinCosto ? sinCapturar : com.sibim.session.Permisos.pesos(p.getValorTotal()), "dlg-detail-total"));
        rowList.add(new Row("Proveedor",       p.getProveedor() != null ? p.getProveedor() : "—", null));
        rowList.add(new Row("Ubicación",       p.getUbicacion() != null ? p.getUbicacion() : "—", null));
        rowList.add(new Row("Vencimiento",     p.getFechaVencimiento() != null ? FormatUtils.formatDate(p.getFechaVencimiento()) : "—", null));
        if (p.getProximaRevision() != null)
            rowList.add(new Row("Próxima revisión", FormatUtils.formatDate(p.getProximaRevision()), null));
        if (p.getNotasMantenimiento() != null && !p.getNotasMantenimiento().isBlank())
            rowList.add(new Row("Notas mantenimiento", p.getNotasMantenimiento(), null));
        // 11-dic-2026: the ficha never showed it, and 2,944 of 2,986 bienes have one: the inventario
        // anterior, what the bien is like and, of a vehicle, its placas, estatus and papers.
        if (p.getDescripcion() != null && !p.getDescripcion().isBlank())
            rowList.add(new Row("Descripción", p.getDescripcion().trim(), null));
        for (int i = 0; i < rowList.size(); i++) {
            Row row = rowList.get(i);
            Label key = DialogUtil.fieldLabel(row.key());
            Label val = new Label(row.val());
            // Its whole height (27-nov-2026: a Ubicación of two lines showed the second cut in half)
            // and the column's whole width, not 310 px of it.
            val.setWrapText(true); val.setMaxWidth(Double.MAX_VALUE);
            val.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            if (row.styleClass() != null) val.getStyleClass().add(row.styleClass());
            g.add(key, 0, i);
            if ("Resguardante".equals(row.key()) && p.getFechaBaja() == null && com.sibim.session.Permisos.gestionaDocumentos()
                    && !com.sibim.db.DatabaseConfig.isDemoMode() && !com.sibim.db.DatabaseConfig.isOfflineMode()) {
                Hyperlink cambiar = new Hyperlink("Cambiar");
                cambiar.setTooltip(new Tooltip("Pasarlo a otra persona de su área"));
                cambiar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                cambiar.setPadding(Insets.EMPTY);
                cambiar.setOnAction(e -> {
                    dialog.close();
                    // After this window is really gone: one opened while its event loop unwinds freezes the app.
                    javafx.application.Platform.runLater(() -> CambiarPersonaDialog.abrir(scene, List.of(p), alCambiar));
                });
                HBox fila = new HBox(10, val, cambiar);
                fila.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                val.setMaxWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
                g.add(fila, 1, i);
            } else {
                g.add(val, 1, i);
            }
        }

        // ── Factura (si tiene): su PDF (9-dic-2026) o una foto de ella ───────
        String facturaUrl = p.getFacturaUrl();
        if (facturaUrl != null && !facturaUrl.isBlank()) {
            final String fUrl = facturaUrl;
            boolean pdf = com.sibim.util.FacturaDelBien.esPdf(fUrl);
            ImageView factIv = new ImageView();
            factIv.setFitWidth(100); factIv.setFitHeight(75); factIv.setPreserveRatio(true);
            org.kordamp.ikonli.javafx.FontIcon factIcono = new org.kordamp.ikonli.javafx.FontIcon(
                pdf ? "mdi2f-file-pdf-box" : "mdi2f-file-image-outline");
            factIcono.setIconSize(30);
            javafx.scene.layout.StackPane factPane = new javafx.scene.layout.StackPane(factIcono, factIv);
            factPane.setPrefSize(100, 75);
            factPane.getStyleClass().addAll("dlg-img-box", "foto-cell-box-clickable");
            factPane.setOnMouseClicked(e -> com.sibim.util.FacturaDelBien.ver(dialog.getDialogPane().getScene(), fUrl,
                "Factura — " + p.getNombre()));
            AccessibilityUtils.asButton(factPane, pdf ? "Ver la factura en PDF" : "Ver foto de factura");
            com.sibim.util.AppExecutor.submit(() -> {
                try {
                    Image img = com.sibim.util.FacturaDelBien.miniatura(fUrl, 200);
                    javafx.application.Platform.runLater(() -> {
                        if (img.isError()) return;
                        factIv.setImage(img);
                        factIcono.setVisible(false);
                    });
                } catch (Exception ex) { log.debug("Sin miniatura de la factura {}: {}", fUrl, ex.getMessage()); }
            });
            Hyperlink verFactura = new Hyperlink(pdf ? "Ver la factura (PDF)" : "Ver la foto");
            verFactura.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2e-eye-outline"));
            verFactura.setOnAction(e -> com.sibim.util.FacturaDelBien.ver(dialog.getDialogPane().getScene(), fUrl,
                "Factura — " + p.getNombre()));
            HBox factFila = new HBox(12, factPane, verFactura);
            factFila.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            VBox factBox = new VBox(4, DialogUtil.fieldLabel(pdf ? "Factura" : "Foto de factura"), factFila);
            int nextRow = rowList.size();
            g.add(factBox, 0, nextRow, 2, 1);
        }

        // ── Galería de fotos (solo si hay más de una) ─────────────────
        VBox gallerySection = null;
        if (_fotosGaleria.size() >= 2) {
            final List<String> galFotos = List.copyOf(_fotosGaleria);
            Label galleryTitle = DialogUtil.fieldLabel("Galería de fotos (" + _fotosGaleria.size() + ")");
            HBox thumbnails = new HBox(8);
            thumbnails.setPadding(new Insets(4, 0, 4, 0));
            for (int fi = 0; fi < _fotosGaleria.size(); fi++) {
                final int idx = fi;
                String fotoPath = _fotosGaleria.get(fi);
                try {
                    ImageView iv = new ImageView(
                        new Image(com.sibim.util.ImageUtils.uri(fotoPath), 90, 70, true, true, true));
                    iv.setFitWidth(90); iv.setFitHeight(70); iv.setPreserveRatio(true);
                    iv.getStyleClass().add("foto-thumbnail-clickable");
                    iv.setOnMouseClicked(e -> openLightbox(galFotos, idx));
                    AccessibilityUtils.asButton(iv, "Ver foto " + (idx + 1) + " de " + galFotos.size());
                    StackPane cell = new StackPane(iv);
                    cell.getStyleClass().add("dlg-img-box");
                    thumbnails.getChildren().add(cell);
                } catch (Exception ex) { log.warn("No se pudo cargar foto de galería: {}", fotoPath, ex); }
            }
            ScrollPane galleryScroll = new ScrollPane(thumbnails);
            galleryScroll.setFitToHeight(true);
            galleryScroll.setPrefHeight(96);
            galleryScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
            galleryScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            galleryScroll.getStyleClass().add("dlg-tabs-scroll");
            gallerySection = new VBox(4, galleryTitle, galleryScroll);
        }

        // ── Depreciación ──────────────────────────────────────────────
        BigDecimal valorDep = p.getValorDepreciadoTotal();   // all of it, like "Valor patrimonial"
        if (valorDep != null) {
            Separator sep = new Separator();
            sep.getStyleClass().add("form-separator");
            root.getChildren().addAll(headerCard, g);
            if (gallerySection != null) root.getChildren().add(gallerySection);
            root.getChildren().add(sep);

            GridPane gDep = new GridPane();
            gDep.setHgap(16); gDep.setVgap(9);
            gDep.setPadding(new Insets(0, 0, 4, 0));
            gDep.getColumnConstraints().addAll(colConstraint(140, false), colConstraint(300, true));

            Integer pct = p.getPorcentajeDepreciado();
            String adqStr = p.getFechaAdquisicion() != null ? FormatUtils.formatDate(p.getFechaAdquisicion()) : "—";
            String vidaStr = p.getVidaUtilAnios() != null ? FormatUtils.plural(p.getVidaUtilAnios(), "año", "años") : "—";
            String residualStr = p.getValorResidual() != null ? com.sibim.session.Permisos.pesos(p.getValorResidual()) : "$0.00";

            int dr = 0;
            Label depTitle = new Label("Depreciación (línea recta)");
            depTitle.getStyleClass().add("dialog-field-label");
            gDep.add(depTitle, 0, dr, 2, 1); dr++;

            gDep.add(DialogUtil.fieldLabel("Fecha adquisición"), 0, dr);
            gDep.add(new Label(adqStr), 1, dr++);

            gDep.add(DialogUtil.fieldLabel("Vida útil"), 0, dr);
            gDep.add(new Label(vidaStr), 1, dr++);

            gDep.add(DialogUtil.fieldLabel("Valor residual"), 0, dr);
            gDep.add(new Label(residualStr), 1, dr++);

            gDep.add(DialogUtil.fieldLabel("Valor actual"), 0, dr);
            Label lblValorDep = new Label(com.sibim.session.Permisos.pesos(valorDep));
            lblValorDep.getStyleClass().add("dlg-detail-total");
            gDep.add(lblValorDep, 1, dr++);

            gDep.add(DialogUtil.fieldLabel("% Depreciado"), 0, dr);
            VBox pctBox = new VBox(4);
            if (pct != null) {
                ProgressBar pb = new ProgressBar(pct / 100.0);
                pb.setMaxWidth(Double.MAX_VALUE);
                String barVariant = pct >= 90 ? "dep-progress-danger" : pct >= 50 ? "dep-progress-warn" : "dep-progress-ok";
                pb.getStyleClass().addAll("dep-progress-bar", barVariant);
                String pctClass = pct >= 90 ? "dlg-detail-stock-low"
                    : pct >= 50 ? "dlg-detail-stock-warn"
                    : "dlg-detail-stock-ok";
                Label pctLbl = new Label(pct + "% depreciado");
                pctLbl.getStyleClass().add(pctClass);
                pctBox.getChildren().addAll(pb, pctLbl);
            } else {
                pctBox.getChildren().add(new Label("—"));
            }
            gDep.add(pctBox, 1, dr);

            root.getChildren().add(gDep);
        } else {
            root.getChildren().addAll(headerCard, g);
            if (gallerySection != null) root.getChildren().add(gallerySection);
        }
        // ── Movimientos recientes ──────────────────────────────────────
        if (!movs.isEmpty()) {
            Separator sepMovs = new Separator();
            sepMovs.getStyleClass().add("form-separator");
            root.getChildren().add(sepMovs);

            Label movsTitle = new Label("Movimientos recientes");
            movsTitle.getStyleClass().add("dialog-field-label");

            VBox movsList = new VBox(4);
            movs.stream().limit(6).forEach(m -> {
                String tipoLabel = m.getTipo() != null ? m.getTipo().getEtiqueta() : "—";
                String signo = switch (m.getTipo()) {
                    case ENTRADA -> "+";
                    case SALIDA  -> "−";
                    default      -> "~";
                };
                FontIcon icon = new FontIcon(switch (m.getTipo()) {
                    case ENTRADA       -> "mdi2a-arrow-down-circle-outline";
                    case SALIDA        -> "mdi2a-arrow-up-circle-outline";
                    case TRANSFERENCIA -> "mdi2s-swap-horizontal-circle-outline";
                    default            -> "mdi2a-adjust";
                });
                icon.setIconSize(14);
                icon.getStyleClass().add(switch (m.getTipo()) {
                    case ENTRADA -> "icon-entrada";
                    case SALIDA  -> "icon-salida";
                    default      -> "icon-ajuste";
                });
                Label lTipo = new Label(tipoLabel);
                lTipo.getStyleClass().add("muted-sm");
                Label lQty = new Label(signo + m.getCantidad());
                lQty.getStyleClass().add(switch (m.getTipo()) {
                    case ENTRADA -> "dlg-detail-stock-ok";
                    case SALIDA  -> "dlg-detail-stock-low";
                    default      -> "dlg-detail-code";
                });
                Label lFecha = new Label(m.getCreadoEn() != null ? FormatUtils.formatDateTime(m.getCreadoEn()) : "");
                lFecha.getStyleClass().add("muted-sm");
                Label lUser = new Label(m.getUsuarioNombre() != null ? m.getUsuarioNombre() : "");
                lUser.getStyleClass().add("muted-sm");
                HBox row = new HBox(8, icon, lTipo, lQty, new javafx.scene.layout.Region(), lFecha, lUser);
                HBox.setHgrow(row.getChildren().get(3), Priority.ALWAYS);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("mov-history-row");
                movsList.getChildren().add(row);
            });
            if (movs.size() > 6) {
                Label mas = new Label("… y " + (movs.size() - 6) + " más (ver ficha técnica)");
                mas.getStyleClass().add("muted-sm");
                movsList.getChildren().add(mas);
            }
            root.getChildren().addAll(movsTitle, movsList);
        }

        // ── Historial de precios ──────────────────────────────────────
        List<PriceHistoryRepository.PriceHistoryEntry> priceHistory = loaded.precios();
        if (!priceHistory.isEmpty()) {
            Separator sepPrices = new Separator();
            sepPrices.getStyleClass().add("form-separator");
            root.getChildren().add(sepPrices);

            Label pricesTitle = new Label("Historial de precios");
            pricesTitle.getStyleClass().add("dialog-field-label");

            TableView<PriceHistoryRepository.PriceHistoryEntry> priceTable = new TableView<>();
            priceTable.setPrefHeight(Math.min(priceHistory.size() * 32 + 32, 160));
            priceTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            priceTable.getStyleClass().add("data-table");

            TableColumn<PriceHistoryRepository.PriceHistoryEntry, String> colCampo = new TableColumn<>("Campo");
            colCampo.setCellValueFactory(c -> new SimpleStringProperty(
                "precio_compra".equals(c.getValue().campo()) ? "Costo de adquisición" : "Otro valor"));
            colCampo.setPrefWidth(100);

            TableColumn<PriceHistoryRepository.PriceHistoryEntry, BigDecimal> colAnt = new TableColumn<>("Anterior");
            colAnt.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().valorAnterior()));
            colAnt.setCellFactory(col -> new TableCell<>() {
                @Override protected void updateItem(BigDecimal v, boolean empty) {
                    super.updateItem(v, empty); setText(empty || v == null ? "—" : com.sibim.session.Permisos.pesos(v));
                }
            });
            colAnt.setPrefWidth(90);

            TableColumn<PriceHistoryRepository.PriceHistoryEntry, BigDecimal> colNuevo = new TableColumn<>("Nuevo");
            colNuevo.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().valorNuevo()));
            colNuevo.setCellFactory(col -> new TableCell<>() {
                @Override protected void updateItem(BigDecimal v, boolean empty) {
                    super.updateItem(v, empty); setText(empty || v == null ? "—" : com.sibim.session.Permisos.pesos(v));
                }
            });
            colNuevo.setPrefWidth(90);

            TableColumn<PriceHistoryRepository.PriceHistoryEntry, String> colUsuario = new TableColumn<>("Usuario");
            colUsuario.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().usuarioNombre()));
            colUsuario.setPrefWidth(110);

            TableColumn<PriceHistoryRepository.PriceHistoryEntry, String> colFecha = new TableColumn<>("Fecha");
            colFecha.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().creadoEn() != null ? FormatUtils.formatDateTime(c.getValue().creadoEn()) : "—"));
            colFecha.setPrefWidth(130);

            priceTable.getColumns().addAll(colCampo, colAnt, colNuevo, colUsuario, colFecha);
            priceTable.getItems().setAll(priceHistory);
            root.getChildren().addAll(pricesTitle, priceTable);
        }

        // ── Historial de resguardos ────────────────────────────────────
        if (!_resguardos.isEmpty()) {
            Separator sepRsg = new Separator();
            sepRsg.getStyleClass().add("form-separator");
            root.getChildren().add(sepRsg);

            Label rsgTitle = new Label("Resguardos (" + _resguardos.size() + ")");
            rsgTitle.getStyleClass().add("dialog-field-label");

            VBox rsgList = new VBox(4);
            for (Resguardo rsg : _resguardos) {
                String fecha = rsg.getCreadoEn() != null
                    ? rsg.getCreadoEn().toLocalDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "—";
                String estadoBadgeClass = Resguardo.ESTADO_ACTIVO.equals(rsg.getEstado())
                    ? "cell-badge-ok" : "cell-badge-muted";
                Label lblFolio = new Label(rsg.getNumero() != null ? rsg.getNumero() : "—");
                lblFolio.getStyleClass().add("dlg-detail-code");
                Label lblFecha = new Label(fecha);
                lblFecha.getStyleClass().add("muted-sm");
                Label lblEstado = new Label(rsg.getEstado() != null ? rsg.getEstado() : "—");
                lblEstado.getStyleClass().add(estadoBadgeClass);
                javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                HBox row = new HBox(8, lblFolio, lblFecha, spacer, lblEstado);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("mov-history-row");
                rsgList.getChildren().add(row);
            }
            root.getChildren().addAll(rsgTitle, rsgList);
        }

        // ── Historial de préstamos ─────────────────────────────────────
        if (!_prestamos.isEmpty()) {
            Separator sepPrs = new Separator();
            sepPrs.getStyleClass().add("form-separator");
            root.getChildren().add(sepPrs);

            Label prsTitle = new Label("Préstamos (" + _prestamos.size() + ")");
            prsTitle.getStyleClass().add("dialog-field-label");

            DateTimeFormatter fmtPrs = DateTimeFormatter.ofPattern("dd/MM/yyyy");
            VBox prsList = new VBox(4);
            for (Prestamo prs : _prestamos) {
                String fecha = prs.getFechaPrestamo() != null ? prs.getFechaPrestamo().format(fmtPrs) : "—";
                String badgeClass = switch (prs.getEstado() != null ? prs.getEstado() : "") {
                    case "DEVUELTO" -> "cell-badge-muted";
                    case "VENCIDO"  -> "cell-badge-warning";
                    default         -> "cell-badge-ok";
                };
                Label lblFolio = new Label(prs.getNumero() != null ? prs.getNumero() : "—");
                lblFolio.getStyleClass().add("dlg-detail-code");
                Label lblResponsable = new Label(prs.getResponsableNombre() != null ? prs.getResponsableNombre() : "—");
                lblResponsable.getStyleClass().add("muted-sm");
                Label lblFecha = new Label(fecha);
                lblFecha.getStyleClass().add("muted-sm");
                Label lblEstado = new Label(prs.getEstado() != null ? prs.getEstado() : "—");
                lblEstado.getStyleClass().add(badgeClass);
                javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                HBox row = new HBox(8, lblFolio, lblResponsable, lblFecha, spacer, lblEstado);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("mov-history-row");
                prsList.getChildren().add(row);
            }
            root.getChildren().addAll(prsTitle, prsList);
        }

        // ── Alertas de mantenimiento ───────────────────────────────────
        {
            MantenimientoService mantSvc = new MantenimientoService();
            List<MantenimientoService.Alerta> alertasIniciales = loaded.alertas();

            Separator sepMant = new Separator();
            sepMant.getStyleClass().add("form-separator");
            root.getChildren().add(sepMant);

            HBox mantHeader = new HBox(8);
            mantHeader.setAlignment(Pos.CENTER_LEFT);
            Label mantTitle = new Label("Mantenimiento");
            mantTitle.getStyleClass().add("dialog-field-label");
            javafx.scene.layout.Region mantSpacer = new javafx.scene.layout.Region();
            HBox.setHgrow(mantSpacer, Priority.ALWAYS);
            Button btnAgregarMant = new Button("+ Agregar mantenimiento");
            btnAgregarMant.getStyleClass().addAll("btn-secondary", "btn-sm");
            btnAgregarMant.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            mantHeader.getChildren().addAll(mantTitle, mantSpacer, btnAgregarMant);

            VBox mantList = new VBox(4);
            root.getChildren().addAll(mantHeader, mantList);

            DateTimeFormatter fmtMant = DateTimeFormatter.ofPattern("dd/MM/yyyy");
            // Use a holder to allow self-referential Runnable (rebuild triggers itself via buttons)
            Runnable[] rebuildHolder = { null };
            Consumer<List<MantenimientoService.Alerta>> renderAlertas = current -> {
                mantList.getChildren().clear();
                // Only what is still to be done counts: the done ones vanished from the list but
                // stayed in the number, and with all of them done the list said nothing at all.
                List<MantenimientoService.Alerta> pendientes = current.stream().filter(a -> !a.completada()).toList();
                long hechas = current.size() - pendientes.size();
                mantTitle.setText("Mantenimiento" + (pendientes.isEmpty() ? "" : " (" + pendientes.size() + ")"));
                if (pendientes.isEmpty()) {
                    Label empty = new Label("Sin mantenimientos pendientes"
                        + (hechas > 0 ? " · " + FormatUtils.plural((int) hechas, "hecho", "hechos") : "")
                        + ". Los que agregues salen en Alertas 30 días antes.");
                    empty.getStyleClass().add("muted-sm");
                    empty.setWrapText(true);
                    mantList.getChildren().add(empty);
                    return;
                }
                for (MantenimientoService.Alerta a : pendientes) {
                    boolean vencida = a.fecha() != null && a.fecha().isBefore(LocalDate.now());
                    Label lblDesc = new Label(a.descripcion());
                    lblDesc.getStyleClass().add(vencida ? "cell-badge-warning" : "muted-sm");
                    Label lblFecha = new Label(a.fecha() != null ? a.fecha().format(fmtMant) : "—");
                    lblFecha.getStyleClass().add(vencida ? "cell-badge-warning" : "muted-sm");
                    Button btnOk = new Button("Hecho");
                    btnOk.getStyleClass().addAll("btn-secondary", "btn-sm");
                    btnOk.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                    btnOk.setTooltip(new Tooltip("Ya se hizo: deja de salir en Alertas"));
                    btnOk.setAccessibleText("Marcar «" + a.descripcion() + "» como hecho");
                    btnOk.setOnAction(ev -> DialogUtil.runAsync(
                        () -> { mantSvc.marcarCompletada(a.id()); return null; },
                        v -> rebuildHolder[0].run(),
                        ex -> NotificacionUtil.error(scene, ex instanceof IllegalStateException ? ex.getMessage() : "No se pudo marcar como hecho")
                    ));
                    // One added by mistake could not be taken away (the service could, no button did).
                    Button btnQuitar = new Button();
                    btnQuitar.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2c-close"));
                    btnQuitar.getStyleClass().addAll("btn-secondary", "btn-sm");
                    btnQuitar.setTooltip(new Tooltip("Quitar (lo agregué por error)"));
                    btnQuitar.setAccessibleText("Quitar «" + a.descripcion() + "»");
                    btnQuitar.setOnAction(ev -> {
                        if (!com.sibim.util.ConfirmacionUtil.confirmar("Quitar mantenimiento",
                                "¿Quitar «" + a.descripcion() + "» del " + (a.fecha() != null ? a.fecha().format(fmtMant) : "—")
                                + "? Si ya se hizo, usa «Hecho».", "Quitar")) return;
                        DialogUtil.runAsync(
                            () -> { mantSvc.eliminarAlerta(a.id()); return null; },
                            v -> rebuildHolder[0].run(),
                            ex -> NotificacionUtil.error(scene, ex instanceof IllegalStateException ? ex.getMessage() : "No se pudo quitar"));
                    });
                    javafx.scene.layout.Region sp2 = new javafx.scene.layout.Region();
                    HBox.setHgrow(sp2, Priority.ALWAYS);
                    HBox row = new HBox(8, lblDesc, sp2, lblFecha, btnOk, btnQuitar);
                    row.setAlignment(Pos.CENTER_LEFT);
                    row.getStyleClass().add("mov-history-row");
                    mantList.getChildren().add(row);
                }
            };
            // Rebuilding re-fetches (an "agregar"/"completar" may have changed the list on the
            // server) — done off the FX thread like the initial load, instead of the JDBC call
            // that used to run straight on the FX thread every time this fired.
            rebuildHolder[0] = () -> DialogUtil.runAsync(
                () -> mantSvc.getAlertas(p.getId()),
                renderAlertas,
                ex -> NotificacionUtil.error(scene, "No se pudieron actualizar las alertas de mantenimiento")
            );
            renderAlertas.accept(alertasIniciales);

            btnAgregarMant.setOnAction(e -> showAgregarMantenimientoDialog(p, mantSvc, scene, rebuildHolder[0]));
        }

        AnimationUtils.staggeredFadeInUp(root.getChildren(), 270, 70);

        // Same overflow risk as the create/edit "Nuevo Bien" dialog: the header
        // card + 12-row detail grid + depreciación block easily exceed a
        // laptop's usable screen height with nothing bounding it. Capping it
        // in a ScrollPane keeps the dialog (and its Close button) on-screen.
        ScrollPane rootScroll = new ScrollPane(root);
        rootScroll.setFitToWidth(true);
        // DialogPane sizes itself to the content's PREFERRED height, so a max alone did not
        // cap it: the dialog came out 900 px tall and "Cerrar" fell below a 768 px screen.
        double alto = Math.min(520, javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() * 0.6);
        rootScroll.setPrefHeight(alto);
        rootScroll.setMaxHeight(alto);
        rootScroll.getStyleClass().add("dlg-tabs-scroll");
        dialog.getDialogPane().setContent(rootScroll);
        dialog.showAndWait();
    }

    private static void showAgregarMantenimientoDialog(Producto p,
                                                        MantenimientoService mantSvc,
                                                        Scene scene, Runnable onSaved) {
        Dialog<ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.setTitle("Agregar mantenimiento");
        ButtonType okType = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dlg.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);

        HBox header = DialogUtil.gradientHeader("mdi2w-wrench-outline",
            "Agregar mantenimiento", p.getNombre(),
            AppColors.CYAN, AppColors.CYAN_D);

        Label lblDesc = new Label("Descripción / tarea:");
        lblDesc.getStyleClass().add("dialog-field-label");
        TextField tfDesc = new TextField();
        tfDesc.setPromptText("ej. Calibración anual, Limpieza de filtros…");
        tfDesc.getStyleClass().add("form-input");

        Label lblFecha = new Label("Fecha de revisión:");
        lblFecha.getStyleClass().add("dialog-field-label");
        DatePicker dpFecha = new DatePicker(LocalDate.now().plusMonths(6));
        dpFecha.getStyleClass().add("form-input");
        dpFecha.setPrefWidth(Double.MAX_VALUE);

        Label aviso = new Label("Sale en Alertas › Mantenimiento próximo 30 días antes de esta fecha, y ahí "
            + "sigue hasta que en esta ficha pulses «Hecho».");
        aviso.getStyleClass().add("muted-sm");
        aviso.setWrapText(true);
        VBox form = new VBox(10, lblDesc, tfDesc, lblFecha, dpFecha, aviso);
        form.setPadding(new Insets(16));

        dlg.getDialogPane().setContent(new VBox(0, header, form));
        dlg.getDialogPane().setPrefWidth(440);
        DialogUtil.applyStylesheet(dlg.getDialogPane());

        Button btnOk = (Button) dlg.getDialogPane().lookupButton(okType);
        btnOk.getStyleClass().add("btn-primary");
        btnOk.setDisable(true);
        tfDesc.textProperty().addListener((obs, ov, nv) -> btnOk.setDisable(nv.isBlank()));
        javafx.application.Platform.runLater(tfDesc::requestFocus);

        dlg.showAndWait().ifPresent(bt -> {
            if (bt == okType && !tfDesc.getText().isBlank() && dpFecha.getValue() != null) {
                String descripcion = tfDesc.getText().trim();
                LocalDate fecha = dpFecha.getValue();
                DialogUtil.runAsync(
                    () -> { mantSvc.agregarAlerta(p.getId(), descripcion, fecha); return null; },
                    v -> onSaved.run(),
                    ex -> NotificacionUtil.error(scene, ex instanceof IllegalStateException ? ex.getMessage() : "No se pudo agregar la alerta")
                );
            }
        });
    }

    private static void showQrPopup(Producto p, String contenido, Scene scene) {
        javafx.scene.image.Image qrFull = QrUtils.generateQr(contenido, 520);
        if (qrFull == null) return;

        ButtonType savePng = new ButtonType("Guardar PNG", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.setTitle("Código QR — " + p.getCodigo());
        dlg.getDialogPane().getButtonTypes().addAll(savePng, ButtonType.CLOSE);
        DialogUtil.applyStylesheet(dlg.getDialogPane());
        dlg.getDialogPane().setPrefWidth(440);
        dlg.getDialogPane().setContent(QrDelBien.vista(p, contenido, qrFull));

        dlg.showAndWait().ifPresent(result -> {
            if (result != savePng) return;
            FileChooser fc = new FileChooser();
            fc.setTitle("Guardar código QR como imagen");
            fc.setInitialFileName("QR_" + p.getCodigo() + ".png");
            fc.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Imagen PNG (*.png)", "*.png"));
            File dest = fc.showSaveDialog(scene != null ? scene.getWindow() : null);
            if (dest != null) {
                try {
                    QrUtils.saveAsPng(qrFull, dest);
                    DialogUtil.showExportResultDialog(scene, dest);
                } catch (Exception ex) {
                    NotificacionUtil.error(scene, "No se pudo guardar el QR");
                }
            }
        });
    }

    private static ColumnConstraints colConstraint(double width, boolean grow) {
        ColumnConstraints cc = new ColumnConstraints();
        if (grow) {
            cc.setPrefWidth(width);
            cc.setHgrow(Priority.ALWAYS);
        } else {
            // The labels' column: at least this wide, wider when a label needs it
            // ("Costo de adquisición" at "Texto: Extra" ran into its value).
            cc.setMinWidth(width);
        }
        return cc;
    }

    private static void openLightbox(List<String> fotos, int startIndex) {
        int[] idx = { startIndex };

        Dialog<ButtonType> dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dlg.getDialogPane().setPrefWidth(700);
        dlg.getDialogPane().setPrefHeight(560);
        DialogUtil.applyStylesheet(dlg.getDialogPane());

        ImageView bigImg = new ImageView();
        bigImg.setFitWidth(620);
        bigImg.setFitHeight(440);
        bigImg.setPreserveRatio(true);
        bigImg.getStyleClass().add("lightbox-image");

        Label counter = new Label();
        counter.getStyleClass().add("lightbox-counter");

        Runnable refresh = () -> {
            String path = fotos.get(idx[0]);
            try {
                bigImg.setImage(new Image(com.sibim.util.ImageUtils.uri(path), 620, 440, true, true, true));
            } catch (Exception ex) {
                bigImg.setImage(null);
            }
            counter.setText((idx[0] + 1) + " / " + fotos.size());
        };

        Button btnPrev = new Button();
        btnPrev.setGraphic(new FontIcon("mdi2c-chevron-left"));
        btnPrev.setTooltip(new Tooltip("Foto anterior"));
        btnPrev.setAccessibleText("Foto anterior");
        btnPrev.getStyleClass().addAll("btn-secondary", "lightbox-nav");
        btnPrev.setDisable(fotos.size() <= 1);
        btnPrev.setOnAction(e -> { idx[0] = (idx[0] - 1 + fotos.size()) % fotos.size(); refresh.run(); });

        Button btnNext = new Button();
        btnNext.setGraphic(new FontIcon("mdi2c-chevron-right"));
        btnNext.setTooltip(new Tooltip("Foto siguiente"));
        btnNext.setAccessibleText("Foto siguiente");
        btnNext.getStyleClass().addAll("btn-secondary", "lightbox-nav");
        btnNext.setDisable(fotos.size() <= 1);
        btnNext.setOnAction(e -> { idx[0] = (idx[0] + 1) % fotos.size(); refresh.run(); });

        BorderPane navRow = new BorderPane();
        navRow.setLeft(btnPrev);
        navRow.setCenter(counter);
        navRow.setRight(btnNext);
        navRow.getStyleClass().add("lightbox-nav-bar");

        VBox lightboxContent = new VBox(12, bigImg, navRow);
        lightboxContent.getStyleClass().add("lightbox-content");
        lightboxContent.setAlignment(Pos.CENTER);
        lightboxContent.setPadding(new Insets(16));

        dlg.getDialogPane().setContent(new VBox(lightboxContent));   // keeps its padding (the pane's content has 0)
        refresh.run();
        dlg.showAndWait();
    }
}
