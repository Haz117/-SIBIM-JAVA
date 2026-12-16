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
        dialog.getDialogPane().setPrefWidth(620);   // the sections, as wide as the sample chosen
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

        VBox root = new VBox(10);
        root.setPadding(new Insets(14, 18, 14, 18));   // the header card stuck to the window's top edge

        // 11-dic-2026 (sample «A», chosen): by sections, each with its icon, instead of one list of
        // 20 rows; a vehicle's papers as ✓ and ✗ instead of read in its descripción.
        boolean vehiculo = com.sibim.service.ReporteParqueVehicularService.esVehiculo(p);
        root.getChildren().add(cabecera(p, scene, log, loaded.qr()));
        root.getChildren().add(seccionDonde(p, scene, dialog, _resguardos, alCambiar));
        root.getChildren().add(seccionBien(p, vehiculo));
        if (vehiculo) {
            root.getChildren().add(FichaSecciones.seccion("mdi2c-car-outline", "Vehículo", FichaSecciones.estatus(p),
                FichaSecciones.papelesEnRejilla(FichaSecciones.papeles(p))));
        }
        root.getChildren().add(seccionCompra(p, scene, dialog, log, alCambiar));
        VBox depreciacion = seccionDepreciacion(p);
        if (depreciacion != null) root.getChildren().add(depreciacion);
        if (_fotosGaleria.size() >= 2) root.getChildren().add(seccionFotos(_fotosGaleria, log));
        String descripcion = FichaSecciones.descripcion(p, vehiculo);
        if (!descripcion.isBlank()) {
            Label texto = FichaSecciones.valor(descripcion);
            texto.getStyleClass().add("ficha-texto");
            root.getChildren().add(FichaSecciones.seccion("mdi2t-text-box-outline", "Descripción", null, texto));
        }
        if (!_prestamos.isEmpty()) {
            root.getChildren().add(FichaSecciones.seccion("mdi2h-handshake-outline",
                "Préstamos (" + _prestamos.size() + ")", null, listaPrestamos(_prestamos)));
        }
        root.getChildren().add(seccionMantenimiento(p, scene, loaded.alertas()));
        if (!movs.isEmpty()) {
            root.getChildren().add(FichaSecciones.seccion("mdi2s-swap-horizontal", "Movimientos recientes", null,
                listaMovimientos(movs)));
        }
        if (!loaded.precios().isEmpty()) {
            root.getChildren().add(FichaSecciones.seccion("mdi2c-cash-multiple", "Historial de precios", null,
                tablaPrecios(loaded.precios())));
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

    // ── The sections (11-dic-2026) ─────────────────────────────────────────────────────────

    /** Its photo (or the monogram of its categoría), its name, its número, its estado and its QR. */
    private static HBox cabecera(Producto p, Scene scene, Logger log, String qr) {
        HBox headerCard = new HBox(14);
        headerCard.setAlignment(Pos.CENTER_LEFT);
        headerCard.setPadding(new Insets(12, 16, 12, 14));
        headerCard.getStyleClass().add("dlg-detail-header");

        StackPane thumbPane = new StackPane();
        thumbPane.setMinSize(56, 56); thumbPane.setMaxSize(56, 56);
        boolean photoLoaded = false;
        if (p.getFotoUrl() != null && !p.getFotoUrl().isBlank()) {
            try {
                ImageView iv = new ImageView(
                    new Image(com.sibim.util.ImageUtils.uri(p.getFotoUrl()), 56, 56, true, true, true));
                iv.setFitWidth(56); iv.setFitHeight(56); iv.setPreserveRatio(true);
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

        VBox nameSection = new VBox(6);
        HBox.setHgrow(nameSection, Priority.ALWAYS);
        Label nameLbl = new Label(p.getNombre());
        nameLbl.getStyleClass().add("dlg-detail-name");
        // 27-nov-2026: at 280 px a long name took four lines beside an empty half of the card.
        nameLbl.setWrapText(true); nameLbl.setMaxWidth(Double.MAX_VALUE);
        nameLbl.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);

        FlowPane chips = new FlowPane(6, 6);
        chips.getChildren().add(FichaSecciones.chip("mdi2b-barcode", p.getCodigo(), "gris"));
        if (p.getFechaBaja() != null) {
            chips.getChildren().add(FichaSecciones.chip("mdi2a-archive-outline", "Dado de baja", "rojo"));
        } else if (p.getEstado() == com.sibim.model.enums.EstadoProducto.VENCIDO) {
            // «Vencido» is its warranty, not the bien (11-dic-2026: Inicio says it so now too).
            chips.getChildren().add(FichaSecciones.chip("mdi2s-shield-alert-outline", "Garantía vencida", "ambar"));
        } else {
            chips.getChildren().add(FichaSecciones.chip("mdi2c-check-circle", "Activo", "ok"));
        }
        if (p.getFechaBaja() == null && !p.isEtiquetado()) {
            chips.getChildren().add(FichaSecciones.chip("mdi2t-tag-off-outline", "Sin etiqueta", "ambar"));
        }
        nameSection.getChildren().addAll(nameLbl, chips);

        // QR thumbnail — small preview, click to expand
        javafx.scene.image.Image qrSmall = QrUtils.generateQr(qr, 104);
        StackPane qrPane = new StackPane();
        qrPane.setMinSize(52, 52); qrPane.setMaxSize(52, 52);
        qrPane.getStyleClass().add("dlg-qr-thumb");
        if (qrSmall != null) {
            ImageView qrIv = new ImageView(qrSmall);
            qrIv.setFitWidth(44); qrIv.setFitHeight(44); qrIv.setPreserveRatio(true);
            qrPane.getChildren().add(qrIv);
            Tooltip.install(qrPane, new Tooltip("Código QR — clic para ampliar"));
            qrPane.setOnMouseClicked(e -> showQrPopup(p, qr, scene));
            AccessibilityUtils.asButton(qrPane, "Ampliar código QR");
            qrPane.getStyleClass().add("dlg-qr-thumb-clickable");
        }
        headerCard.getChildren().addAll(thumbPane, nameSection, qrPane);
        return headerCard;
    }

    /** Área, ubicación, who has it (with «Cambiar») and its resguardos. */
    private static VBox seccionDonde(Producto p, Scene scene, Dialog<ButtonType> dialog,
                                     List<Resguardo> resguardos, Runnable alCambiar) {
        List<FichaSecciones.Dato> datos = new ArrayList<>();
        datos.add(FichaSecciones.dato("mdi2o-office-building-outline", "Área", p.getArea()));
        datos.add(FichaSecciones.dato("mdi2m-map-marker-outline", "Ubicación", p.getUbicacion()));

        Resguardo vigente = resguardos.stream()
            .filter(r -> Resguardo.ESTADO_ACTIVO.equals(r.getEstado())).findFirst().orElse(null);
        Label nombre = FichaSecciones.valor(p.getResguardante());
        VBox quien = new VBox(1);
        if (p.getFechaBaja() == null && com.sibim.session.Permisos.gestionaDocumentos()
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
            nombre.setMaxWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            HBox fila = new HBox(10, nombre, cambiar);
            fila.setAlignment(Pos.CENTER_LEFT);
            quien.getChildren().add(fila);
        } else {
            quien.getChildren().add(nombre);
        }
        if (vigente != null && FichaSecciones.hay(vigente.getResguardanteCargo())) {
            Label cargo = new Label(vigente.getResguardanteCargo().trim());
            cargo.getStyleClass().add("ficha-dato-sub");
            cargo.setWrapText(true);
            quien.getChildren().add(cargo);
        }
        datos.add(new FichaSecciones.Dato("mdi2a-account-outline", "Resguardante", quien));

        VBox lista = new VBox(4);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        for (Resguardo rsg : resguardos) {
            boolean activo = Resguardo.ESTADO_ACTIVO.equals(rsg.getEstado());
            Label folio = new Label((rsg.getNumero() != null ? rsg.getNumero() : "—")
                + (rsg.getCreadoEn() != null ? " · " + rsg.getCreadoEn().toLocalDate().format(fmt) : ""));
            folio.getStyleClass().add(activo ? "ficha-dato-valor" : "ficha-dato-sub");
            HBox fila = new HBox(8, folio, FichaSecciones.chip(null,
                rsg.getEstado() != null ? FormatUtils.estado(rsg.getEstado()) : "—", activo ? "ok" : "gris"));
            fila.setAlignment(Pos.CENTER_LEFT);
            lista.getChildren().add(fila);
        }
        if (resguardos.isEmpty()) {
            lista.getChildren().add(FichaSecciones.chip("mdi2c-clipboard-alert-outline", "Sin resguardo firmado", "ambar"));
        }
        datos.add(new FichaSecciones.Dato("mdi2c-clipboard-check-outline",
            resguardos.size() > 1 ? "Resguardos (" + resguardos.size() + ")" : "Resguardo", lista));
        return FichaSecciones.seccion("mdi2m-map-marker-radius-outline", "Dónde está y quién lo tiene", null,
            FichaSecciones.datos(datos));
    }

    /** What the bien is: categoría, marca y modelo, serie, color, estado físico. */
    private static VBox seccionBien(Producto p, boolean vehiculo) {
        List<FichaSecciones.Dato> datos = new ArrayList<>();
        if (FichaSecciones.hay(p.getCategoriaNombre())) {
            datos.add(new FichaSecciones.Dato("mdi2s-shape-outline", "Categoría",
                FichaSecciones.categoria(p.getCategoriaNombre(), p.getCategoriaColor())));
        } else {
            datos.add(FichaSecciones.dato("mdi2s-shape-outline", "Categoría", null));
        }
        String marcaModelo = java.util.stream.Stream.of(p.getMarca(), p.getModelo())
            .filter(FichaSecciones::hay).map(String::trim).collect(java.util.stream.Collectors.joining(" · "));
        if (!marcaModelo.isEmpty()) datos.add(FichaSecciones.dato("mdi2f-factory", "Marca y modelo", marcaModelo));
        if (FichaSecciones.hay(p.getNumeroSerie())) {
            datos.add(new FichaSecciones.Dato("mdi2i-identifier", vehiculo ? "Serie (NIV)" : "Número de serie",
                FichaSecciones.mono(p.getNumeroSerie())));
        }
        if (FichaSecciones.hay(p.getColor())) datos.add(FichaSecciones.dato("mdi2p-palette-outline", "Color", p.getColor()));
        if (FichaSecciones.hay(p.getEstadoFisico())) {
            datos.add(new FichaSecciones.Dato("mdi2h-heart-pulse", "Estado físico",
                com.sibim.util.EstadoFisico.pildora(p.getEstadoFisico())));
        } else {
            datos.add(FichaSecciones.dato("mdi2h-heart-pulse", "Estado físico", "Sin capturar"));
        }
        // A lot of several: how many and of what (a single piece said «Cantidad 1 · Pieza»).
        if (p.getStockActual() != 1) {
            datos.add(FichaSecciones.dato("mdi2c-counter", "Cantidad", p.getStockActual()
                + (p.getUnidad() != null ? " · " + p.getUnidad().getEtiqueta() : "")));
        }
        return FichaSecciones.seccion("mdi2c-cube-outline", "El bien", null, FichaSecciones.datos(datos));
    }

    /** Where it came from and what it cost: proveedor, factura, costo, claves and warranty. */
    private static VBox seccionCompra(Producto p, Scene scene, Dialog<ButtonType> dialog, Logger log, Runnable alCambiar) {
        List<FichaSecciones.Dato> datos = new ArrayList<>();
        if (FichaSecciones.hay(p.getProveedor())) datos.add(FichaSecciones.dato("mdi2s-store-outline", "Proveedor", p.getProveedor()));
        String factura = java.util.stream.Stream.of(p.getNumeroFactura(),
                p.getFechaAdquisicion() != null ? FormatUtils.formatDate(p.getFechaAdquisicion()) : null)
            .filter(FichaSecciones::hay).map(String::trim).collect(java.util.stream.Collectors.joining(" · "));
        datos.add(FichaSecciones.dato("mdi2f-file-document-outline",
            FichaSecciones.hay(p.getNumeroFactura()) ? "Factura" : "Fecha de compra", factura));
        if (FichaSecciones.hay(p.getFolioFiscal())) {
            datos.add(new FichaSecciones.Dato("mdi2c-certificate-outline", "Folio fiscal", FichaSecciones.mono(p.getFolioFiscal())));
        }
        // Without its costo captured it is not worth $0.00 (18-nov-2026: 1,080 bienes have 0
        // saved): said as such, as Bienes and the resguardo say «—».
        boolean sinCosto = p.getPrecioCompra() == null || p.getPrecioCompra().signum() == 0;
        String sinCapturar = com.sibim.session.Permisos.veValores() ? "Sin capturar" : "—";
        Label costo = FichaSecciones.valor(sinCosto ? sinCapturar : com.sibim.session.Permisos.pesos(p.getPrecioCompra()));
        if (!sinCosto) costo.getStyleClass().add("ficha-dato-fuerte");
        datos.add(new FichaSecciones.Dato("mdi2c-currency-usd", "Costo de adquisición", costo));
        if (!sinCosto && p.getStockActual() != 1) {
            Label total = FichaSecciones.valor(com.sibim.session.Permisos.pesos(p.getValorTotal()));
            total.getStyleClass().add("ficha-dato-fuerte");
            datos.add(new FichaSecciones.Dato("mdi2s-sigma", "Valor patrimonial", total));
        }
        boolean conSiacor = FichaSecciones.hay(p.getClaveSiacor());
        if (p.getFechaBaja() == null && com.sibim.session.Permisos.editaFichaCompleta()) {
            // Put or corrected from here (12-dic-2026), without going through the whole form.
            Label clave = conSiacor ? clavesSiacor(p) : FichaSecciones.valor("Sin clave");
            clave.setMaxWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            Hyperlink cambiar = new Hyperlink(conSiacor ? "Cambiar" : "Poner");
            cambiar.setId("cambiarSiacor");
            cambiar.setAccessibleText(conSiacor ? "Cambiar la clave SIACOR" : "Poner la clave SIACOR");
            cambiar.setTooltip(new Tooltip("El número del bien en SIACOR, el sistema de contabilidad"));
            cambiar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            cambiar.setPadding(Insets.EMPTY);
            cambiar.setOnAction(e -> {
                dialog.close();
                // After this window is really gone, as «Cambiar» of its resguardante.
                javafx.application.Platform.runLater(() -> ClaveSiacorDialog.abrir(scene, p, alCambiar));
            });
            HBox fila = new HBox(10, clave, cambiar);
            fila.setAlignment(Pos.CENTER_LEFT);
            datos.add(new FichaSecciones.Dato("mdi2p-pound", "Clave SIACOR", fila));
        } else if (conSiacor) {
            datos.add(new FichaSecciones.Dato("mdi2p-pound", "Clave SIACOR", clavesSiacor(p)));
        }
        if (FichaSecciones.hay(p.getClaveArmonizada())) {
            datos.add(new FichaSecciones.Dato("mdi2b-book-outline", "Cuenta CONAC", FichaSecciones.mono(p.getClaveArmonizada())));
        }
        if (p.getFechaVencimiento() != null) {
            Label fecha = FichaSecciones.valor(FormatUtils.formatDate(p.getFechaVencimiento()));
            fecha.setMaxWidth(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            HBox garantia = new HBox(8, fecha);
            garantia.setAlignment(Pos.CENTER_LEFT);
            if (p.getFechaVencimiento().isBefore(LocalDate.now())) garantia.getChildren().add(FichaSecciones.chip(null, "vencida", "ambar"));
            datos.add(new FichaSecciones.Dato("mdi2s-shield-check-outline", "Garantía hasta", garantia));
        }
        VBox cuerpo = new VBox(10, FichaSecciones.datos(datos));

        // ── Factura (si tiene): su PDF (9-dic-2026) o una foto de ella ───────
        String facturaUrl = p.getFacturaUrl();
        if (facturaUrl != null && !facturaUrl.isBlank()) {
            final String fUrl = facturaUrl;
            boolean pdf = com.sibim.util.FacturaDelBien.esPdf(fUrl);
            ImageView factIv = new ImageView();
            factIv.setFitWidth(100); factIv.setFitHeight(75); factIv.setPreserveRatio(true);
            FontIcon factIcono = new FontIcon(pdf ? "mdi2f-file-pdf-box" : "mdi2f-file-image-outline");
            factIcono.setIconSize(30);
            StackPane factPane = new StackPane(factIcono, factIv);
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
            Hyperlink verFactura = new Hyperlink(pdf ? "Ver la factura (PDF)" : "Ver la foto de la factura");
            verFactura.setGraphic(new FontIcon("mdi2e-eye-outline"));
            verFactura.setOnAction(e -> com.sibim.util.FacturaDelBien.ver(dialog.getDialogPane().getScene(), fUrl,
                "Factura — " + p.getNombre()));
            HBox factFila = new HBox(12, factPane, verFactura);
            factFila.setAlignment(Pos.CENTER_LEFT);
            cuerpo.getChildren().add(factFila);
        }
        return FichaSecciones.seccion("mdi2r-receipt", "La compra", null, cuerpo);
    }

    /** Straight-line depreciation, or null when it can't be computed. */
    private static VBox seccionDepreciacion(Producto p) {
        BigDecimal valorDep = p.getValorDepreciadoTotal();   // all of it, like "Valor patrimonial"
        if (valorDep == null) return null;
        Integer pct = p.getPorcentajeDepreciado();
        List<FichaSecciones.Dato> datos = new ArrayList<>();
        datos.add(FichaSecciones.dato("mdi2c-calendar-outline", "Fecha de adquisición",
            p.getFechaAdquisicion() != null ? FormatUtils.formatDate(p.getFechaAdquisicion()) : null));
        datos.add(FichaSecciones.dato("mdi2t-timer-sand", "Vida útil",
            p.getVidaUtilAnios() != null ? FormatUtils.plural(p.getVidaUtilAnios(), "año", "años") : null));
        datos.add(FichaSecciones.dato("mdi2c-cash-lock", "Valor residual",
            p.getValorResidual() != null ? com.sibim.session.Permisos.pesos(p.getValorResidual()) : "$0.00"));
        Label libros = FichaSecciones.valor(com.sibim.session.Permisos.pesos(valorDep));
        libros.getStyleClass().add("ficha-dato-fuerte");
        datos.add(new FichaSecciones.Dato("mdi2s-scale-balance", "Valor en libros", libros));

        VBox cuerpo = new VBox(8, FichaSecciones.datos(datos));
        if (pct != null) {
            ProgressBar pb = new ProgressBar(pct / 100.0);
            pb.setMaxWidth(Double.MAX_VALUE);
            String barVariant = pct >= 90 ? "dep-progress-danger" : pct >= 50 ? "dep-progress-warn" : "dep-progress-ok";
            pb.getStyleClass().addAll("dep-progress-bar", barVariant, "ficha-dep-barra");
            Label pctLbl = new Label(pct + " % depreciado");
            pctLbl.getStyleClass().add(pct >= 90 ? "dlg-detail-stock-low" : pct >= 50 ? "dlg-detail-stock-warn" : "dlg-detail-stock-ok");
            pctLbl.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            HBox.setHgrow(pb, Priority.ALWAYS);
            HBox barra = new HBox(10, pb, pctLbl);
            barra.setAlignment(Pos.CENTER_LEFT);
            cuerpo.getChildren().add(barra);
        }
        Label metodo = new Label("línea recta");
        metodo.getStyleClass().add("ficha-dato-sub");
        return FichaSecciones.seccion("mdi2c-chart-line", "Depreciación", metodo, cuerpo);
    }

    /** All its photos, wrapping to the next row instead of a strip that scrolls sideways. */
    private static VBox seccionFotos(List<String> fotos, Logger log) {
        final List<String> galFotos = List.copyOf(fotos);
        FlowPane thumbnails = new FlowPane(8, 8);
        for (int fi = 0; fi < galFotos.size(); fi++) {
            final int idx = fi;
            String fotoPath = galFotos.get(fi);
            try {
                ImageView iv = new ImageView(new Image(com.sibim.util.ImageUtils.uri(fotoPath), 96, 70, true, true, true));
                iv.setFitWidth(96); iv.setFitHeight(70); iv.setPreserveRatio(true);
                iv.getStyleClass().add("foto-thumbnail-clickable");
                iv.setOnMouseClicked(e -> openLightbox(galFotos, idx));
                AccessibilityUtils.asButton(iv, "Ver foto " + (idx + 1) + " de " + galFotos.size());
                StackPane cell = new StackPane(iv);
                cell.getStyleClass().add("dlg-img-box");
                thumbnails.getChildren().add(cell);
            } catch (Exception ex) { log.warn("No se pudo cargar foto de galería: {}", fotoPath, ex); }
        }
        return FichaSecciones.seccion("mdi2i-image-multiple-outline", "Fotos (" + galFotos.size() + ")", null, thumbnails);
    }

    private static VBox listaPrestamos(List<Prestamo> prestamos) {
        DateTimeFormatter fmtPrs = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        VBox prsList = new VBox(4);
        for (Prestamo prs : prestamos) {
            String fecha = prs.getFechaPrestamo() != null ? prs.getFechaPrestamo().format(fmtPrs) : "—";
            String variante = switch (prs.getEstado() != null ? prs.getEstado() : "") {
                case "DEVUELTO" -> "gris";
                case "VENCIDO"  -> "ambar";
                default         -> "ok";
            };
            Label lblFolio = new Label(prs.getNumero() != null ? prs.getNumero() : "—");
            lblFolio.getStyleClass().add("dlg-detail-code");
            Label lblResponsable = new Label(prs.getResponsableNombre() != null ? prs.getResponsableNombre() : "—");
            lblResponsable.getStyleClass().add("muted-sm");
            Label lblFecha = new Label(fecha);
            lblFecha.getStyleClass().add("muted-sm");
            javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(8, lblFolio, lblResponsable, lblFecha, spacer,
                FichaSecciones.chip(null, prs.getEstado() != null ? FormatUtils.estado(prs.getEstado()) : "—", variante));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("mov-history-row");
            prsList.getChildren().add(row);
        }
        return prsList;
    }

    private static VBox listaMovimientos(List<Movimiento> movs) {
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
            Label mas = new Label("… y " + (movs.size() - 6) + " más (en «Historial del bien»)");
            mas.getStyleClass().add("muted-sm");
            movsList.getChildren().add(mas);
        }
        return movsList;
    }

    // TableColumn<PriceHistoryRepository.PriceHistoryEntry,?>... varargs to addAll() triggers
    // Java's inherent generic-array-creation warning — inescapable with this API, not a real risk.
    @SuppressWarnings("unchecked")
    private static TableView<PriceHistoryRepository.PriceHistoryEntry> tablaPrecios(
            List<PriceHistoryRepository.PriceHistoryEntry> priceHistory) {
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
        return priceTable;
    }

    /** What is to be done to it: próxima revisión, notas and the pending ones, with «Agregar» in the title. */
    private static VBox seccionMantenimiento(Producto p, Scene scene, List<MantenimientoService.Alerta> alertasIniciales) {
        MantenimientoService mantSvc = new MantenimientoService();
        Label mantTitle = new Label("Mantenimiento");
        Button btnAgregarMant = new Button("Agregar mantenimiento");
        btnAgregarMant.setGraphic(new FontIcon("mdi2p-plus"));
        btnAgregarMant.getStyleClass().addAll("btn-secondary", "btn-sm");
        btnAgregarMant.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);

        VBox cuerpo = new VBox(8);
        List<FichaSecciones.Dato> datos = new ArrayList<>();
        if (p.getProximaRevision() != null)
            datos.add(FichaSecciones.dato("mdi2c-calendar-clock", "Próxima revisión", FormatUtils.formatDate(p.getProximaRevision())));
        if (FichaSecciones.hay(p.getNotasMantenimiento()))
            datos.add(FichaSecciones.dato("mdi2n-note-text-outline", "Notas", p.getNotasMantenimiento()));
        if (!datos.isEmpty()) cuerpo.getChildren().add(FichaSecciones.datos(datos));
        VBox mantList = new VBox(4);
        cuerpo.getChildren().add(mantList);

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
                empty.getStyleClass().add("ficha-vacio");
                empty.setWrapText(true);
                empty.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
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
                btnQuitar.setGraphic(new FontIcon("mdi2c-close"));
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
        return FichaSecciones.seccion("mdi2w-wrench-outline", mantTitle, btnAgregarMant, cuerpo);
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

    /** Its clave SIACOR; a bien of several pieces in one line («5110130109I a 5110130148I (40 claves)»),
     *  each one in the tooltip (16-dic-2026). */
    static Label clavesSiacor(Producto p) {
        Label l = FichaSecciones.mono(com.sibim.util.ClavesSiacor.resumen(p.getClaveSiacor()));
        if (com.sibim.util.ClavesSiacor.cuantas(p.getClaveSiacor()) > 1)
            l.setTooltip(new Tooltip(String.join("\n", com.sibim.util.ClavesSiacor.lista(p.getClaveSiacor()))));
        return l;
    }
}
