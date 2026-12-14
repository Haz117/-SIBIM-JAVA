package com.sibim.controller.dialogs;

import com.sibim.config.AreaCodigos;
import com.sibim.model.Categoria;
import com.sibim.model.Producto;
import com.sibim.service.ProductoService;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.ImageUtils;
import com.sibim.util.SupabaseStorage;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Builds and drives the "Nuevo/Editar Bien" dialog.  The form fields for
 *  each tab live in {@link ProductoTabInfoFields}, {@link ProductoTabStockFields},
 *  and {@link ProductoTabPatrimonioFields}; this class only orchestrates the
 *  dialog shell, stepper, dirty-tracking, validation, and result conversion.
 *  Returns the validated {@link Producto} on OK, or empty on cancel — persistence
 *  stays the controller's job. */
public final class ProductoDialogFactory {

    private ProductoDialogFactory() {}

    /** What the form needs from the database besides the bien: the
     *  autocomplete suggestions and the folio of the resguardo that covers it.
     *  Read with {@link #cargarExtras} off the FX thread — five round-trips to
     *  the server froze the window for a second or two on every open. */
    public record Extras(List<String> marcas, List<String> modelos, List<String> proveedores,
                         List<String> ubicaciones, String folioResguardo, List<String> resguardantes,
                         List<String> colores, List<String> tipos, Map<String, Integer> vidaComun) {
        public Extras(List<String> marcas, List<String> modelos, List<String> proveedores,
                      List<String> ubicaciones, String folioResguardo, List<String> resguardantes,
                      List<String> colores, List<String> tipos) {
            this(marcas, modelos, proveedores, ubicaciones, folioResguardo, resguardantes, colores, tipos, Map.of());
        }

        public Extras(List<String> marcas, List<String> modelos, List<String> proveedores,
                      List<String> ubicaciones, String folioResguardo) {
            this(marcas, modelos, proveedores, ubicaciones, folioResguardo, List.of());
        }

        public Extras(List<String> marcas, List<String> modelos, List<String> proveedores,
                      List<String> ubicaciones, String folioResguardo, List<String> resguardantes) {
            this(marcas, modelos, proveedores, ubicaciones, folioResguardo, resguardantes, List.of(), List.of());
        }
    }

    /** Call it in the background (DialogUtil.runAsync…), never on the FX thread. */
    public static Extras cargarExtras(ProductoService productoService, Producto existing, Logger log) {
        String folio = null;
        if (existing != null && existing.getId() != null) {
            try {
                folio = new com.sibim.repository.ResguardoRepository()
                    .findActivoByProductoId(existing.getId())
                    .map(com.sibim.model.Resguardo::getNumero).orElse(null);
            } catch (Exception e) {
                log.debug("No se pudo consultar el resguardo activo de '{}'", existing.getId(), e);
            }
        }
        List<String> resguardantes = List.of();
        List<String> tipos = null;
        Map<String, Integer> vidaComun = Map.of();
        try {
            // The names already in use, to pick one instead of typing a second spelling.
            List<Producto> todos = productoService.getAll();
            resguardantes = todos.stream().map(Producto::getResguardante)
                .filter(r -> r != null && !r.isBlank()).map(String::trim).distinct().sorted().toList();
            // Each tipo once, without colors, to pick from a list (18-nov-2026).
            tipos = com.sibim.service.CalidadDatosService.tiposParaElegir(todos);
            vidaComun = com.sibim.service.CalidadDatosService.vidaUtilDeSuClave(todos);
        } catch (Exception e) {
            log.debug("No se pudieron leer los resguardantes para sugerirlos", e);
        }
        return new Extras(productoService.getMarcas(), productoService.getModelos(),
            productoService.getProveedores(), productoService.getUbicaciones(), folio, resguardantes,
            productoService.getColores(), tipos != null ? tipos : productoService.getTiposBien(), vidaComun);
    }

    public static Optional<Producto> show(Producto existing, List<Categoria> cats,
                                           Map<String, Image> thumbnailCache, Logger log,
                                           List<String> existingFotos, Extras extras) {
        return show(existing, cats, thumbnailCache, log, existingFotos, extras, null);
    }

    /** {@code areaInicial}: the área a new bien starts in (the one the list is
     *  filtered to); null for the user's own área. */
    public static Optional<Producto> show(Producto existing, List<Categoria> cats,
                                           Map<String, Image> thumbnailCache, Logger log,
                                           List<String> existingFotos, Extras extras, String areaInicial) {
        return show(existing, cats, thumbnailCache, log, existingFotos, extras, areaInicial, null);
    }

    /** A second way to save, for working through a series of bienes (on 27 and 28-oct
     *  it was 193 edits in a row, and 33 altas of one área): says whether it was the
     *  one used, and the section to open the next one on. */
    public static final class Seguir {
        private final String texto;
        private final String ayuda;
        private boolean pedido;
        private int pestana;

        public Seguir(String texto, String ayuda, int pestana) {
            this.texto = texto;
            this.ayuda = ayuda;
            this.pestana = pestana;
        }

        public boolean pedido() { return pedido; }
        public int pestana() { return pestana; }
    }

    /** @param seguir the second way to save, or null for just the one */
    public static Optional<Producto> show(Producto existing, List<Categoria> cats,
                                           Map<String, Image> thumbnailCache, Logger log,
                                           List<String> existingFotos, Extras extras, String areaInicial, Seguir seguir) {
        boolean isNewProduct = existing == null || existing.getId() == null;

        ProductoService productoService = new ProductoService();
        List<String> sugestMarcas      = extras.marcas();
        List<String> sugestModelos     = extras.modelos();
        List<String> sugestProveedores = extras.proveedores();
        List<String> sugestUbicaciones = extras.ubicaciones();

        // On a wide screen the patrimonio data goes in two columns (ProductoTabPatrimonioFields.vista).
        boolean dosColumnas = ProductoTabPatrimonioFields.dosColumnas();
        // One column still as wide as the screen allows: with «Texto: Grande» a 1366 px laptop
        // left the two columns and the form fell to 580 (667 px with the bigger text) while
        // with normal text it was 1040 (18-nov-2026). Bigger text, not a narrower form.
        double ancho = dosColumnas ? 1040
            : javafx.stage.Screen.getPrimary().getVisualBounds().getWidth() >= 1100 ? 860 : 580;
        Dialog<Producto> dialog = DialogUtil.create(ancho);
        if (ancho > 600) dialog.getDialogPane().getStyleClass().add("dialog-ancho");
        DialogUtil.styleOkButton(dialog.getDialogPane(), isNewProduct ? AppColors.PRIMARY_D : AppColors.SUCCESS);

        HBox dialogHeader = DialogUtil.gradientHeader(
            isNewProduct ? "mdi2p-package-variant" : "mdi2p-pencil",
            isNewProduct ? "Nuevo Bien Patrimonial" : "Editar Bien",
            isNewProduct ? (existing != null && (existing.getNombre() == null || existing.getNombre().isBlank())
                    ? "Se conservaron el área, la categoría, la ubicación y el resguardante del anterior"
                    : com.sibim.session.Permisos.editaFichaCompleta() ? "Registra un nuevo bien en el inventario municipal"
                    // A secretaría (8-dic-2026).
                    : "Un bien nuevo de tu secretaría: el número lo pone SIBIM y a Patrimonio le llega el aviso")
                         : "Actualiza los datos de " + existing.getNombre(),
            isNewProduct ? AppColors.PRIMARY_D : AppColors.SUCCESS,
            isNewProduct ? AppColors.PURPLE : AppColors.SUCCESS_D);

        Node okBtn = DialogUtil.getOkButton(dialog.getDialogPane());

        // markDirtyRef declared before tabs because InfoTab's gallery/factura
        // buttons need to call it through the ref at construction time.
        Runnable[] markDirtyRef = {null};
        // checkOkRef is filled in after checkOk is created below; passed into
        // InfoTab so the async código-debounce callback can re-run enablement.
        Runnable[] checkOkRef = {null};

        // ── Build tab field objects ──────────────────────────────────────────
        var infoTab = new ProductoTabInfoFields(existing, isNewProduct,
            existing != null ? existing.getId() : null,
            cats, log, dialog, markDirtyRef, checkOkRef, thumbnailCache, existingFotos, productoService, areaInicial);

        var stockTab = new ProductoTabStockFields(existing);

        String folioResguardo = isNewProduct ? null : extras.folioResguardo();
        var patrimonioTab = new ProductoTabPatrimonioFields(existing,
            sugestMarcas, sugestModelos, sugestProveedores, sugestUbicaciones, folioResguardo,
            extras.resguardantes() != null ? extras.resguardantes() : List.of());
        // The costo is captured with the factura, in «Datos Patrimoniales › Compra».
        patrimonioTab.ponerCosto(stockTab.etiquetaCosto, stockTab.cajaCosto);
        patrimonioTab.ofrecerResidual(stockTab.fPrecioC);
        patrimonioTab.sugerirColorYTipo(extras.colores(), extras.tipos());
        patrimonioTab.ofrecerVidaComun(extras.vidaComun());
        patrimonioTab.ofrecerColorDelNombre(infoTab.fNombre.textProperty(), infoTab.fDesc.textProperty());
        // «Copiar de …» (Ctrl+D): Patrimonio, and a secretaría giving de alta a bien (9-dic-2026:
        // its guide promised the factura and the proveedor in the second of a compra).
        if (com.sibim.session.Permisos.editaFichaCompleta()
                || (isNewProduct && com.sibim.session.Permisos.daDeAltaBienes()))
            patrimonioTab.ofrecerAnterior(BienAnterior.get(), existing != null ? existing.getId() : null);
        patrimonioTab.ofrecerXml(stockTab.fPrecioC, () -> infoTab.fNombre.getText(), infoTab.facturaSiFalta);
        // The photo in large, with what the form says now of the bien, to read it against the photo.
        infoTab.galeria.conPie(() -> new FotoEnGrande.Pie(
            String.join(" · ", java.util.stream.Stream.of(infoTab.fCodigo.getText(), infoTab.fNombre.getText())
                .filter(s -> s != null && !s.isBlank()).map(String::trim).toList()),
            patrimonioTab.fNumeroSerie.getText(),
            String.join(" ", java.util.stream.Stream.of(patrimonioTab.fMarca.getText(), patrimonioTab.fModelo.getText())
                .filter(s -> s != null && !s.isBlank()).map(String::trim).toList()),
            patrimonioTab.fResguardante.getText()));

        // ── TabPane ──────────────────────────────────────────────────────────
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        Tab tabInfo       = new Tab("Información General", infoTab.grid);
        tabInfo.setGraphic(new FontIcon("mdi2i-information-outline"));
        Tab tabStock      = new Tab("Cantidad y garantía", stockTab.grid);
        tabStock.setGraphic(new FontIcon("mdi2c-chart-bar"));
        Tab tabPatrimonio = new Tab("Datos Patrimoniales", patrimonioTab.vista);
        tabPatrimonio.setGraphic(new FontIcon("mdi2b-badge-account-outline"));
        tabs.getTabs().addAll(tabInfo, tabStock, tabPatrimonio);
        tabs.getStyleClass().addAll("dlg-tabpane", "dlg-stepper");

        // ── Step indicator bar ───────────────────────────────────────────────
        String[] stepTitles = {"Datos básicos", "Cantidad y garantía", "Patrimonio"};
        VBox[] stepNodes = new VBox[3];
        Region[] connectors = new Region[2];
        HBox stepBar = new HBox(0);
        stepBar.setAlignment(Pos.CENTER);
        stepBar.getStyleClass().add("stepper-bar");
        for (int si = 0; si < 3; si++) {
            final int stepIdx = si;
            javafx.scene.layout.StackPane circle = new javafx.scene.layout.StackPane();
            circle.getStyleClass().add("stepper-circle");
            Label numLbl = new Label(String.valueOf(si + 1));
            numLbl.getStyleClass().add("stepper-num");
            circle.getChildren().add(numLbl);
            Label nameLbl = new Label(stepTitles[si]);
            nameLbl.getStyleClass().add("stepper-label");
            VBox step = new VBox(4, circle, nameLbl);
            step.setAlignment(Pos.CENTER);
            step.getStyleClass().add("stepper-step");
            step.setOnMouseClicked(e -> tabs.getSelectionModel().select(stepIdx));
            AccessibilityUtils.asButton(step, "Paso " + (si + 1) + ": " + stepTitles[si]);
            String[] stepTooltips = {
                "Nombre, Código, Categoría, Área, Ubicación, Imagen",
                "Costo de adquisición, Cantidad, Garantía",
                "Proveedor, Marca, Modelo, N° serie, Depreciación, Estado"
            };
            Tooltip.install(step, new Tooltip(stepTooltips[si]));
            stepNodes[si] = step;
            if (si < 2) {
                Region conn = new Region();
                conn.getStyleClass().add("stepper-connector");
                conn.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(conn, Priority.ALWAYS);
                connectors[si] = conn;
                stepBar.getChildren().addAll(step, conn);
            } else {
                stepBar.getChildren().add(step);
            }
        }
        stepNodes[0].getStyleClass().add("stepper-step-active");

        Label lblFormError = new Label();
        lblFormError.getStyleClass().add("field-error-label");
        lblFormError.setVisible(false);
        lblFormError.setManaged(false);
        lblFormError.setWrapText(true);

        // Flag set just before firing okBtn so setOnCloseRequest skips the
        // "Descartar cambios?" prompt when the user is intentionally saving.
        boolean[] savingNow = {false};

        String submitLabel = isNewProduct ? "Guardar bien" : "Guardar cambios";
        Button btnGuardar = new Button(submitLabel);
        btnGuardar.setGraphic(new FontIcon("mdi2c-check-circle-outline"));
        btnGuardar.getStyleClass().add("form-submit-btn");
        if (!isNewProduct) btnGuardar.getStyleClass().add("form-submit-btn-edit");
        btnGuardar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        btnGuardar.setDisable(true);
        btnGuardar.setOnAction(e -> {
            boolean inv = false;
            if (infoTab.fNombre.getText().isBlank()) { infoTab.fNombre.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); inv = true; }
            boolean codigoManual = !isNewProduct || (infoTab.fArea.getValue() != null && !AreaCodigos.tienePrefijo(infoTab.fArea.getValue()));
            if (codigoManual && infoTab.fCodigo.getText().isBlank()) { infoTab.fCodigo.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); inv = true; }
            if (infoTab.fArea.getValue() == null || infoTab.fArea.getValue().isBlank()) { infoTab.fArea.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); inv = true; }
            if (infoTab.fCat.getValue() == null) { infoTab.fCat.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); inv = true; }
            String pcText = stockTab.fPrecioC.getText().trim();
            try { var bd = new BigDecimal(pcText); if (bd.signum() < 0) throw new NumberFormatException(); stockTab.fPrecioC.getStyleClass().remove("field-error"); }
            catch (Exception ex) { stockTab.fPrecioC.getStyleClass().add("field-error"); tabs.getSelectionModel().select(2); inv = true; }
            if (stockTab.fStockMin.getValue() > stockTab.fStockMax.getValue()) { stockTab.fStockMin.getStyleClass().add("field-error"); stockTab.fStockMax.getStyleClass().add("field-error"); tabs.getSelectionModel().select(1); inv = true; }
            if (inv) {
                lblFormError.setText("Completa los campos obligatorios marcados en rojo. El costo debe ser un número válido y no negativo (ej. 1500.00), y la existencia mínima no puede superar a la máxima.");
                lblFormError.setVisible(true); lblFormError.setManaged(true);
                AnimationUtils.shake(lblFormError);
                return;
            }
            if (!precioConfirmado(new BigDecimal(pcText), existing)) {
                tabs.getSelectionModel().select(2);
                stockTab.fPrecioC.requestFocus();
                return;
            }
            if (!folioConfirmado(patrimonioTab.fFolioFiscal.getText(), existing)) {
                tabs.getSelectionModel().select(2);
                patrimonioTab.fFolioFiscal.requestFocus();
                patrimonioTab.fFolioFiscal.end();
                return;
            }
            savingNow[0] = true;
            if (okBtn instanceof Button b) b.fire();
        });

        Runnable hideFormError = () -> { lblFormError.setVisible(false); lblFormError.setManaged(false); };
        infoTab.fNombre.textProperty().addListener((o, a, b) -> {
            if (!b.isBlank()) { infoTab.fNombre.getStyleClass().remove("field-error"); infoTab.lblNombreHint.setVisible(false); infoTab.lblNombreHint.setManaged(false); }
            hideFormError.run();
        });
        infoTab.fCodigo.textProperty().addListener((o, a, b) -> { if (!b.isBlank()) infoTab.fCodigo.getStyleClass().remove("field-error"); hideFormError.run(); });
        infoTab.fArea.valueProperty().addListener((o, a, b) -> {
            if (b != null && !b.isBlank()) { infoTab.fArea.getStyleClass().remove("field-error"); infoTab.lblAreaHint.setVisible(false); infoTab.lblAreaHint.setManaged(false); }
            hideFormError.run();
        });
        infoTab.fCat.valueProperty().addListener((o, a, b) -> {
            if (b != null) { infoTab.fCat.getStyleClass().remove("field-error"); infoTab.lblCatHint.setVisible(false); infoTab.lblCatHint.setManaged(false); }
            hideFormError.run();
        });
        // A bien's clave armonizada is its category's CONAC code: picking a
        // category fills it in, unless it holds one typed by hand (kept).
        infoTab.fCat.valueProperty().addListener((o, a, b) -> {
            String nueva = b != null ? b.getCodigoConac() : null;
            String anterior = a != null ? a.getCodigoConac() : null;
            String clave = patrimonioTab.fClaveArm.getText().trim();
            if (nueva != null && !nueva.isBlank() && (clave.isEmpty() || clave.equals(anterior)))
                patrimonioTab.fClaveArm.setText(nueva.trim());
            // The vida útil follows it the same way, but only when someone picks the category:
            // opening a bien that has none must not give it one, or every edit would change its
            // depreciation again. The municipio's own criterion first (what most bienes of the
            // account have: muebles 5 years, not CONAC's 10; 18-nov-2026), CONAC where none.
            if (isNewProduct || a != null) {
                Integer sugerida = vidaPara(nueva, extras.vidaComun());
                Integer previa = vidaPara(anterior, extras.vidaComun());
                Integer actual = patrimonioTab.vidaUtil();
                if (sugerida != null && (actual == null || actual.equals(previa)))
                    patrimonioTab.fVidaUtil.getValueFactory().setValue(sugerida);
            }
        });
        stockTab.fPrecioC.textProperty().addListener((o, a, b) -> { stockTab.fPrecioC.getStyleClass().remove("field-error"); hideFormError.run(); });
        stockTab.fStockMin.valueProperty().addListener((o, a, b) -> { stockTab.fStockMin.getStyleClass().remove("field-error"); stockTab.fStockMax.getStyleClass().remove("field-error"); hideFormError.run(); });
        stockTab.fStockMax.valueProperty().addListener((o, a, b) -> { stockTab.fStockMin.getStyleClass().remove("field-error"); stockTab.fStockMax.getStyleClass().remove("field-error"); hideFormError.run(); });

        // ── checkOk ──────────────────────────────────────────────────────────
        Button[] navNextRef = {null};
        if (okBtn != null) {
            Runnable checkOk = () -> {
                boolean needsCodigo = !isNewProduct || (infoTab.fArea.getValue() != null && !AreaCodigos.tienePrefijo(infoTab.fArea.getValue()));
                boolean codigoError = needsCodigo && infoTab.lblCodigoHint.getStyleClass().contains("field-hint-error");
                boolean codigoBlank = needsCodigo && infoTab.fCodigo.getText().isBlank();
                boolean invalid = infoTab.fNombre.getText().isBlank() || codigoBlank
                    || infoTab.fArea.getValue() == null || infoTab.fArea.getValue().isBlank()
                    || infoTab.fCat.getValue() == null || codigoError;
                okBtn.setDisable(invalid);
                btnGuardar.setDisable(invalid);
                if (navNextRef[0] != null && tabs.getSelectionModel().getSelectedIndex() == 2)
                    navNextRef[0].setDisable(invalid);
            };
            checkOk.run();
            checkOkRef[0] = checkOk;
            infoTab.fNombre.textProperty().addListener((o, a, b) -> checkOk.run());
            infoTab.fCodigo.textProperty().addListener((o, a, b) -> checkOk.run());
            infoTab.fArea.valueProperty().addListener((o, a, b)  -> checkOk.run());
            infoTab.fCat.valueProperty().addListener((o, a, b)   -> checkOk.run());
        }

        ScrollPane tabsScroll = new ScrollPane(tabs);
        tabsScroll.setFitToWidth(true);
        // As tall as the screen allows (was a fixed 420, which scrolled even on a big monitor).
        tabsScroll.setMaxHeight(Math.max(380, Math.min(dosColumnas ? 900 : 580,
            javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() - (dosColumnas ? 300 : 380))));
        tabsScroll.getStyleClass().add("dlg-tabs-scroll");

        // ── Stepper navigation buttons ───────────────────────────────────────
        Button btnPrev = new Button("Anterior");
        btnPrev.setGraphic(new FontIcon("mdi2c-chevron-left"));
        btnPrev.getStyleClass().add("btn-secondary");
        btnPrev.setVisible(false); btnPrev.setManaged(false);
        btnPrev.setOnAction(e -> tabs.getSelectionModel().select(
            tabs.getSelectionModel().getSelectedIndex() - 1));

        Button btnNextNav = new Button("Siguiente");
        btnNextNav.setGraphic(new FontIcon("mdi2c-chevron-right"));
        btnNextNav.setGraphicTextGap(8);
        btnNextNav.getStyleClass().addAll("btn-primary");
        btnNextNav.setOnAction(e -> {
            int idx = tabs.getSelectionModel().getSelectedIndex();
            if (idx < 2) tabs.getSelectionModel().select(idx + 1);
            else btnGuardar.fire();
        });
        navNextRef[0] = btnNextNav;

        tabs.getSelectionModel().selectedIndexProperty().addListener((obs, ov, nv) -> {
            int idx = nv.intValue();
            for (int si = 0; si < stepNodes.length; si++) {
                stepNodes[si].getStyleClass().removeAll("stepper-step-active", "stepper-step-done");
                if (si < idx) stepNodes[si].getStyleClass().add("stepper-step-done");
                else if (si == idx) stepNodes[si].getStyleClass().add("stepper-step-active");
            }
            for (int ci = 0; ci < connectors.length; ci++) {
                connectors[ci].getStyleClass().remove("stepper-connector-done");
                if (ci < idx) connectors[ci].getStyleClass().add("stepper-connector-done");
            }
            btnPrev.setVisible(idx > 0); btnPrev.setManaged(idx > 0);
            boolean onLast = (idx == 2);
            btnNextNav.setText(onLast ? submitLabel : "Siguiente");
            btnNextNav.setGraphic(new FontIcon(onLast ? "mdi2c-check-circle-outline" : "mdi2c-chevron-right"));
            btnNextNav.setDisable(onLast && btnGuardar.isDisable());
        });

        // "Cancelar" sits next to "Siguiente": the dialog's own button bar below
        // held only Cancelar and read as a second footer (hidden further down).
        Button btnCancelar = new Button("Cancelar");
        btnCancelar.getStyleClass().add("btn-secondary");

        Region navSpacer = new Region();
        HBox.setHgrow(navSpacer, Priority.ALWAYS);
        Button btnSeguir = new Button(seguir != null ? seguir.texto : "");
        btnSeguir.getStyleClass().add("btn-secondary");
        btnSeguir.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        btnSeguir.disableProperty().bind(btnGuardar.disableProperty());
        if (seguir != null) {
            btnSeguir.setTooltip(new Tooltip(seguir.ayuda));
            btnSeguir.setOnAction(e -> {
                seguir.pedido = true;
                seguir.pestana = tabs.getSelectionModel().getSelectedIndex();
                btnGuardar.fire();
                if (dialog.isShowing()) seguir.pedido = false;   // something in red: it stays open
            });
        }
        // Editing, everything is already there and the steps at the top are just sections:
        // Guardar is always at hand instead of two "Siguiente" away, even for one datum.
        // A new bien goes through the steps, and at the last one can go on to another.
        HBox navBar = new HBox(10);
        if (isNewProduct) {
            navBar.getChildren().addAll(btnPrev, navSpacer, btnCancelar);
            if (seguir != null) {
                btnSeguir.setVisible(false);
                btnSeguir.setManaged(false);
                tabs.getSelectionModel().selectedIndexProperty().addListener((obs, ov, nv) -> {
                    btnSeguir.setVisible(nv.intValue() == 2);
                    btnSeguir.setManaged(nv.intValue() == 2);
                });
                navBar.getChildren().add(btnSeguir);
            }
            navBar.getChildren().add(btnNextNav);
        } else {
            navBar.getChildren().addAll(btnCancelar, navSpacer);
            if (seguir != null) navBar.getChildren().add(btnSeguir);
            navBar.getChildren().add(btnGuardar);
            tabs.getSelectionModel().select(seguir != null ? seguir.pestana : pasoRecordado());
        }
        navBar.getStyleClass().add("stepper-nav-bar");

        VBox.setMargin(lblFormError, new Insets(4, 22, 0, 22));
        VBox dialogContent = new VBox(0, dialogHeader, stepBar, tabsScroll, lblFormError, navBar);
        dialog.getDialogPane().setContent(dialogContent);
        AnimationUtils.staggeredFadeInUp(List.of(dialogHeader, stepBar, tabs), 280, 70);

        // ── Dirty tracking ───────────────────────────────────────────────────
        boolean[] dirty = {false};
        Runnable markDirty = () -> dirty[0] = true;
        markDirtyRef[0] = markDirty;
        infoTab.wireDirty(markDirty);
        stockTab.wireDirty(markDirty);
        patrimonioTab.wireDirty(markDirty);

        javafx.scene.Node cancelBtn = dialog.getDialogPane().lookupButton(ButtonType.CANCEL);
        if (cancelBtn != null) {
            cancelBtn.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
                if (dirty[0] && !ConfirmacionUtil.elegirPeligro("Descartar cambios",
                        "Tienes cambios sin guardar.\n¿Seguro que deseas descartarlos?", "Descartar cambios", "Seguir editando"))
                    e.consume();
            });
            // The visible Cancelar goes through the dialog's own (same confirmation, same result).
            btnCancelar.setOnAction(e -> ((Button) cancelBtn).fire());
        } else {
            btnCancelar.setOnAction(e -> dialog.close());
        }
        // DialogPane keeps room for its button bar even when it's hidden: no height at all.
        if (dialog.getDialogPane().lookup(".button-bar") instanceof Region buttonBar) {
            buttonBar.setVisible(false);
            buttonBar.setMinHeight(0);
            buttonBar.setPrefHeight(0);
            buttonBar.setMaxHeight(0);
            buttonBar.setPadding(Insets.EMPTY);
        }
        dialog.setOnCloseRequest(e -> {
            if (!savingNow[0] && dirty[0] && !ConfirmacionUtil.elegirPeligro("Descartar cambios",
                    "Tienes cambios sin guardar.\n¿Seguro que deseas descartarlos?", "Descartar cambios", "Seguir editando"))
                e.consume();
        });

        dialogContent.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != javafx.scene.input.KeyCode.ENTER || e.isAltDown()) return;
            javafx.scene.Node t = (javafx.scene.Node) e.getTarget();
            for (javafx.scene.Node n = t; n != null; n = n.getParent()) {
                if (n instanceof ComboBox<?> cb && cb.isShowing()) return;
                if (n instanceof TextArea) return;
            }
            // Enter advances like the stepper's own button: next step, and on the
            // last one "Guardar" (which validates and then saves).
            if (!btnNextNav.isDisabled()) { btnNextNav.fire(); e.consume(); }
        });
        // Ctrl+S saves and Ctrl+Shift+S saves and opens the next one, from any field: the
        // 1,197 edits since 28-oct-2026 each ended reaching for the mouse.
        dialogContent.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != javafx.scene.input.KeyCode.S || !e.isShortcutDown()) return;
            e.consume();
            // A new bien goes through its steps (saving from any of them skipped the rest).
            if (isNewProduct && tabs.getSelectionModel().getSelectedIndex() != 2) return;
            if (e.isShiftDown()) {
                if (seguir != null && btnSeguir.isVisible() && !btnSeguir.isDisabled()) btnSeguir.fire();
            } else if (!btnGuardar.isDisabled()) {
                btnGuardar.fire();
            }
        });
        // Ctrl+D: «Copiar de …» (the purchase data of the bien saved just before), where it is seen.
        dialogContent.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != javafx.scene.input.KeyCode.D || !e.isShortcutDown() || e.isShiftDown()) return;
            e.consume();
            if (tabs.getSelectionModel().getSelectedItem() != tabPatrimonio) {
                if (isNewProduct) return;   // a new bien goes through its steps
                tabs.getSelectionModel().select(tabPatrimonio);
            }
            patrimonioTab.copiarAnterior();
        });
        btnGuardar.setTooltip(new Tooltip("Guardar  (Ctrl+S)"));
        if (seguir != null && btnSeguir.getTooltip() != null)
            btnSeguir.getTooltip().setText(btnSeguir.getTooltip().getText() + "  (Ctrl+Shift+S)");
        // The dialog's own OK button used to sit next to "Siguiente" and saved
        // from any step, skipping the rest of the wizard. It stays in the pane
        // (btnGuardar fires it to run the result converter) but out of sight.
        if (okBtn != null) { okBtn.setVisible(false); okBtn.setManaged(false); }
        // The áreas keep ubicación, descripción, estado físico and the photos current;
        // the rest of the record is Patrimonio's (ProductoService keeps it for them).
        boolean soloDatosDeArea = !isNewProduct && !com.sibim.session.Permisos.editaFichaCompleta();
        if (soloDatosDeArea) {
            java.util.List<javafx.scene.control.Control> dePatrimonio = new java.util.ArrayList<>(patrimonioTab.vehiculo.controles());
            dePatrimonio.addAll(java.util.Arrays.<javafx.scene.control.Control>asList(
                    infoTab.fNombre, infoTab.fCodigo, infoTab.fCat, infoTab.fArea,
                    stockTab.fUnidad, stockTab.fPrecioC, stockTab.fVenc,
                    patrimonioTab.fProveedor, patrimonioTab.fMarca, patrimonioTab.fModelo, patrimonioTab.fNumeroSerie,
                    patrimonioTab.fSinMarca, patrimonioTab.fSinModelo, patrimonioTab.fSinSerie,
                    patrimonioTab.fResguardante, patrimonioTab.fNumeroFactura, patrimonioTab.fFolioFiscal, patrimonioTab.fEtiquetado,
                    patrimonioTab.fFechaAdq, patrimonioTab.fProximaRevision, patrimonioTab.fVidaUtil,
                    patrimonioTab.fValorResidual, patrimonioTab.fNotasMant, patrimonioTab.fClaveArm, patrimonioTab.fClaveSiacor,
                    patrimonioTab.fColor, patrimonioTab.fTipoBien, patrimonioTab.fNoMotor, patrimonioTab.fCilindraje, patrimonioTab.fNoTarjeta,
                    patrimonioTab.fNoPoliza, patrimonioTab.lnkXml, infoTab.btnElegirFactura, infoTab.btnQuitarFactura));
            for (javafx.scene.control.Control c : dePatrimonio) {
                if (c == null) continue;
                c.setDisable(true);
                c.setTooltip(new javafx.scene.control.Tooltip("Solo Patrimonio (administrador) puede cambiar este dato"));
            }
        }
        // A secretaría registering a bien (8-dic-2026): the label is Patrimonio's, who pegs it and marks it.
        if (isNewProduct && !com.sibim.session.Permisos.editaFichaCompleta() && patrimonioTab.fEtiquetado != null) {
            patrimonioTab.fEtiquetado.setSelected(false);
            patrimonioTab.fEtiquetado.setDisable(true);
            patrimonioTab.fEtiquetado.setTooltip(new javafx.scene.control.Tooltip("Patrimonio la marca cuando pega la etiqueta"));
        }
        Platform.runLater(() -> (soloDatosDeArea ? infoTab.fDesc : infoTab.fNombre).requestFocus());

        // ── Result converter ─────────────────────────────────────────────────
        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) return null;
            boolean invalid = false;
            Node firstErrField = null;
            if (infoTab.fNombre.getText().isBlank()) { infoTab.fNombre.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); if (firstErrField == null) firstErrField = infoTab.fNombre; invalid = true; }
            else infoTab.fNombre.getStyleClass().remove("field-error");
            boolean codigoManual = !isNewProduct || (infoTab.fArea.getValue() != null && !AreaCodigos.tienePrefijo(infoTab.fArea.getValue()));
            if (codigoManual && infoTab.fCodigo.getText().isBlank()) { infoTab.fCodigo.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); if (firstErrField == null) firstErrField = infoTab.fCodigo; invalid = true; }
            else infoTab.fCodigo.getStyleClass().remove("field-error");
            if (infoTab.fArea.getValue() == null || infoTab.fArea.getValue().isBlank()) { infoTab.fArea.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); if (firstErrField == null) firstErrField = infoTab.fArea; invalid = true; }
            else infoTab.fArea.getStyleClass().remove("field-error");
            if (infoTab.fCat.getValue() == null) { infoTab.fCat.getStyleClass().add("field-error"); tabs.getSelectionModel().select(0); if (firstErrField == null) firstErrField = infoTab.fCat; invalid = true; }
            else infoTab.fCat.getStyleClass().remove("field-error");

            BigDecimal precioCompra = null;
            try {
                precioCompra = new BigDecimal(stockTab.fPrecioC.getText().trim());
                if (precioCompra.signum() < 0) throw new NumberFormatException("negativo");
                stockTab.fPrecioC.getStyleClass().remove("field-error");
            } catch (Exception ex) {
                stockTab.fPrecioC.getStyleClass().add("field-error"); tabs.getSelectionModel().select(2); invalid = true;
            }

            if (stockTab.fStockMin.getValue() > stockTab.fStockMax.getValue()) {
                stockTab.fStockMin.getStyleClass().add("field-error");
                stockTab.fStockMax.getStyleClass().add("field-error");
                tabs.getSelectionModel().select(1);
                invalid = true;
            } else {
                stockTab.fStockMin.getStyleClass().remove("field-error");
                stockTab.fStockMax.getStyleClass().remove("field-error");
            }

            if (invalid) {
                lblFormError.setText("Completa los campos obligatorios marcados en rojo. El costo debe ser un número válido y no negativo (ej. 1500.00), y la existencia mínima no puede superar a la máxima.");
                lblFormError.setVisible(true);
                lblFormError.setManaged(true);
                AnimationUtils.shake(lblFormError);
                if (firstErrField != null) AnimationUtils.shake(firstErrField);
                return null;
            }

            DialogUtil.commitSpinner(stockTab.fStock);
            DialogUtil.commitSpinner(stockTab.fStockMin);
            DialogUtil.commitSpinner(stockTab.fStockMax);

            // A copy: the table keeps showing what is saved until the save succeeds.
            Producto p = isNewProduct ? new Producto() : existing.copia();
            p.setNombre(infoTab.fNombre.getText().trim());
            p.setCodigo(infoTab.fCodigo.getText().trim());
            p.setDescripcion(patrimonioTab.vehiculo.descripcion(isNewProduct ? null : existing.getDescripcion(), infoTab.fDesc.getText()));
            if (infoTab.fCat.getValue() != null) {
                p.setCategoriaId(infoTab.fCat.getValue().getId());
                p.setCategoriaNombre(infoTab.fCat.getValue().getNombre());
                p.setCategoriaColor(infoTab.fCat.getValue().getColor());
            }
            p.setPrecioCompra(precioCompra);
            p.setPrecioVenta(precioCompra);   // no sale price for a municipal bien (see ProductoService#save)
            p.setStockActual(stockTab.fStock.getValue());
            p.setStockMinimo(stockTab.fStockMin.getValue());
            p.setStockMaximo(stockTab.fStockMax.getValue());
            p.setUnidad(stockTab.fUnidad.getValue());
            p.setProveedor(patrimonioTab.fProveedor.getText().trim().isEmpty() ? null : patrimonioTab.fProveedor.getText().trim());
            p.setMarca(patrimonioTab.marca());
            p.setModelo(patrimonioTab.modelo());
            p.setNumeroSerie(patrimonioTab.serie());
            p.setUbicacion(patrimonioTab.fUbicacion.getText().trim().isEmpty() ? null : patrimonioTab.fUbicacion.getText().trim());
            p.setResguardante(patrimonioTab.fResguardante.getText().trim().isEmpty() ? null : patrimonioTab.fResguardante.getText().trim());
            p.setFechaVencimiento(stockTab.fVenc.getValue());
            p.setFechaAdquisicion(patrimonioTab.fFechaAdq.getValue());
            p.setVidaUtilAnios(patrimonioTab.vidaUtil());
            try {
                String vrText = patrimonioTab.fValorResidual.getText().trim().replace(",", ".");
                p.setValorResidual(vrText.isEmpty() ? BigDecimal.ZERO : new BigDecimal(vrText));
            } catch (NumberFormatException ignored) {
                p.setValorResidual(BigDecimal.ZERO);
            }
            p.setArea(infoTab.fArea.getValue());
            p.setEtiquetado(patrimonioTab.fEtiquetado.isSelected());
            p.setProximaRevision(patrimonioTab.fProximaRevision.getValue());
            String notasMantTxt = patrimonioTab.fNotasMant.getText().trim();
            p.setNotasMantenimiento(notasMantTxt.isEmpty() ? null : notasMantTxt);
            String estadoFisicoVal = patrimonioTab.fEstadoFisico.getValue();
            p.setEstadoFisico(estadoFisicoVal == null || estadoFisicoVal.isBlank() ? null : estadoFisicoVal);
            patrimonioTab.pasarFolioFiscal();   // saved with Enter, the field never lost focus
            patrimonioTab.escribirFactura();
            String numFactTxt = patrimonioTab.fNumeroFactura.getText().trim();
            p.setNumeroFactura(numFactTxt.isEmpty() ? null : numFactTxt);
            String folioTxt = patrimonioTab.fFolioFiscal.getText().trim();
            p.setFolioFiscal(folioTxt.isEmpty() ? null : folioTxt);
            p.setClaveArmonizada(patrimonioTab.fClaveArm.getText().trim().isEmpty() ? null : patrimonioTab.fClaveArm.getText().trim());
            String siacorTxt = patrimonioTab.fClaveSiacor.getText().trim().toUpperCase(java.util.Locale.ROOT);
            p.setClaveSiacor(siacorTxt.isEmpty() ? null : siacorTxt);
            p.setColor(patrimonioTab.fColor.getText().trim().isEmpty() ? null : patrimonioTab.fColor.getText().trim());
            p.setTipoBien(patrimonioTab.fTipoBien.getText().trim().isEmpty() ? null : patrimonioTab.fTipoBien.getText().trim());
            p.setNoMotor(patrimonioTab.fNoMotor.getText().trim().isEmpty() ? null : patrimonioTab.fNoMotor.getText().trim());
            p.setCilindraje(patrimonioTab.fCilindraje.getText().trim().isEmpty() ? null : patrimonioTab.fCilindraje.getText().trim().toUpperCase());
            p.setNoTarjetaCirculacion(patrimonioTab.fNoTarjeta.getText().trim().isEmpty() ? null : patrimonioTab.fNoTarjeta.getText().trim());
            p.setNoPolizaSeguro(patrimonioTab.fNoPoliza.getText().trim().isEmpty() ? null : patrimonioTab.fNoPoliza.getText().trim());
            dirty[0] = false;

            // Photos and factura are resized/uploaded later, off the UI thread
            // (procesarArchivos, called by ProductosController before saving).
            p.setFotosUrls(new ArrayList<>(infoTab.fotosHolder));
            p.setFacturaUrl(infoTab.facturaHolder[0] == null || infoTab.facturaHolder[0].isBlank()
                ? null : infoTab.facturaHolder[0]);
            if (!isNewProduct) recordarPaso(tabs.getSelectionModel().getSelectedIndex());
            return p;
        });

        return dialog.showAndWait();
    }

    /** The vida útil a CONAC account gets: what most bienes of it have, else CONAC's table. */
    static Integer vidaPara(String clave, Map<String, Integer> deSuClave) {
        String corta = com.sibim.service.CalidadDatosService.claveCorta(clave);
        Integer suya = corta == null || deSuClave == null ? null : deSuClave.get(corta);
        return suya != null ? suya : com.sibim.config.VidaUtilConac.anios(clave);
    }

    /** Where an edit opens: the step the last bien was saved from (18-nov-2026: of a week's
     *  changes bien by bien, 9 of 10 were in «Datos Patrimoniales» — color, proveedor, folio,
     *  tipo, vida útil, factura —, and each bien opened on step 1). «Guardar y abrir el
     *  siguiente» already kept its step. */
    private static final java.util.prefs.Preferences PREFS =
        java.util.prefs.Preferences.userNodeForPackage(ProductoDialogFactory.class);
    static final String PASO_AL_EDITAR = "bien.editar.paso";

    static int pasoRecordado() {
        int paso = PREFS.getInt(PASO_AL_EDITAR, 0);
        return paso >= 0 && paso <= 2 ? paso : 0;
    }

    static void recordarPaso(int paso) {
        if (paso >= 0 && paso <= 2) PREFS.putInt(PASO_AL_EDITAR, paso);
    }

    /**
     * Resizes the photos and factura picked in the form and uploads them to
     * Storage (or keeps them on this PC when it isn't reachable; see
     * FotosPendientesService, which shares them later). Network work, so it
     * runs on a background thread just before the bien is saved.
     * @param facturaAnterior kept when the new factura can't be processed
     */
    public static void procesarArchivos(Producto p, String facturaAnterior,
                                        Map<String, Image> thumbnailCache, Logger log) {
        String photoId = p.getId() != null ? p.getId() : UUID.randomUUID().toString();
        // ── Process and save photos ──────────────────────────────────────
        List<String> elegidas = new ArrayList<>(p.getFotosUrls());
        List<String> savedFotos = new ArrayList<>();
        Path imgDir = imgDir();
        boolean useStorage = SupabaseStorage.isAvailable();
        try {
            if (!useStorage) Files.createDirectories(imgDir);
            for (String rawUrl : elegidas) {
                try {
                    if (SupabaseStorage.isRemoteUrl(rawUrl)) {
                        savedFotos.add(rawUrl);
                        continue;
                    }
                    Path src = Path.of(rawUrl);
                    // Already one of ours (kept on this PC earlier): nothing to redo —
                    // FotosPendientesService uploads it once Storage is reachable.
                    if (!useStorage && src.toAbsolutePath().startsWith(imgDir.toAbsolutePath())) {
                        savedFotos.add(rawUrl);
                        continue;
                    }
                    // A new name per upload: reusing "<id>_0.jpg" kept the same URL, so the
                    // table and every PC went on showing the cached old photo.
                    String remoteName = photoId + "_" + nombreUnico() + ".jpg";
                    if (useStorage) {
                        File tmp = Files.createTempFile("sibim-", ".jpg").toFile();
                        try {
                            ImageUtils.resizeAndSave(src.toFile(), tmp);
                            String uploadedUrl = SupabaseStorage.upload(tmp, remoteName);
                            savedFotos.add(uploadedUrl);
                        } catch (Exception uploadEx) {
                            log.warn("Upload a Storage falló para '{}', guardando local: {}", p.getNombre(), uploadEx.getMessage());
                            Files.createDirectories(imgDir);
                            Path dest = imgDir.resolve(remoteName);
                            ImageUtils.resizeAndSave(src.toFile(), dest.toFile());
                            savedFotos.add(dest.toString());
                        } finally { tmp.delete(); }
                    } else {
                        Path dest = imgDir.resolve(remoteName);
                        if (!src.equals(dest)) {
                            ImageUtils.resizeAndSave(src.toFile(), dest.toFile());
                            thumbnailCache.remove(dest.toString());
                        }
                        savedFotos.add(dest.toString());
                    }
                } catch (Exception ex) {
                    log.error("No se pudo procesar imagen del bien '{}': {}", p.getNombre(), rawUrl, ex);
                }
            }
        } catch (Exception ex) {
            log.error("No se pudo crear el directorio de imágenes para '{}'", p.getNombre(), ex);
        }
        p.setFotosUrls(savedFotos);
        p.setFotoUrl(savedFotos.isEmpty() ? null : savedFotos.get(0));

        // ── Process factura ──────────────────────────────────────────────
        String factUrlFinal = p.getFacturaUrl();
        if (factUrlFinal != null && !factUrlFinal.isBlank()) {
            if (!SupabaseStorage.isRemoteUrl(factUrlFinal) && com.sibim.util.FacturaDelBien.esPdf(factUrlFinal)) {
                // The factura in PDF (9-dic-2026) goes as it is: a PDF is not redrawn as a JPG.
                Path factDir = ImageUtils.storageDir().resolve("facturas");
                Path src = Path.of(factUrlFinal);
                try {
                    if (useStorage) {
                        factUrlFinal = SupabaseStorage.subirNuevo(src.toFile(),
                            photoId + "_factura_" + nombreUnico() + ".pdf", "application/pdf");
                    } else if (!src.toAbsolutePath().startsWith(factDir.toAbsolutePath())) {
                        Files.createDirectories(factDir);
                        Path dest = factDir.resolve(photoId + "_factura_" + nombreUnico() + ".pdf");
                        Files.copy(src, dest);
                        factUrlFinal = dest.toString();
                    }
                } catch (Exception ex) {
                    log.warn("No se pudo subir la factura PDF de '{}', se guarda en esta PC: {}", p.getNombre(), ex.getMessage());
                    try {
                        Files.createDirectories(factDir);
                        Path dest = factDir.resolve(photoId + "_factura_" + nombreUnico() + ".pdf");
                        Files.copy(src, dest);
                        factUrlFinal = dest.toString();
                    } catch (Exception ex2) {
                        log.error("No se pudo guardar la factura PDF de '{}', se conserva la anterior", p.getNombre(), ex2);
                        factUrlFinal = facturaAnterior;
                    }
                }
            } else if (!SupabaseStorage.isRemoteUrl(factUrlFinal)) {
                try {
                    if (useStorage) {
                        File tmp = Files.createTempFile("sibim-fact-", ".jpg").toFile();
                        try {
                            ImageUtils.resizeAndSave(Path.of(factUrlFinal).toFile(), tmp);
                            factUrlFinal = SupabaseStorage.upload(tmp, photoId + "_factura_" + nombreUnico() + ".jpg");
                        } finally { tmp.delete(); }
                    } else {
                        Path factDir = ImageUtils.storageDir().resolve("facturas");
                        Files.createDirectories(factDir);
                        Path src = Path.of(factUrlFinal);
                        Path dest = src.toAbsolutePath().startsWith(factDir.toAbsolutePath())
                            ? src : factDir.resolve(photoId + "_" + nombreUnico() + ".jpg");
                        if (!src.equals(dest)) {
                            ImageUtils.resizeAndSave(src.toFile(), dest.toFile());
                            thumbnailCache.remove(dest.toString());
                        }
                        factUrlFinal = dest.toString();
                    }
                } catch (Exception ex) {
                    log.error("No se pudo procesar factura del bien '{}', se conserva la anterior", p.getNombre(), ex);
                    factUrlFinal = facturaAnterior;
                }
            }
            p.setFacturaUrl(factUrlFinal);
        } else {
            p.setFacturaUrl(null);
        }
    }

    /** More than this per piece asks first: the dearest bien of the inventory cost
     *  $4.3 million, and on 28-oct-2026 a camión recolector got $2,880,280,000.00
     *  for $2,880,280.00 — three zeros too many, almost $2,900 million on every total. */
    static final BigDecimal PRECIO_A_CONFIRMAR = new BigDecimal("10000000");

    /** True when the price can be saved: under the limit, the one the bien already
     *  had, or confirmed by whoever typed it. */
    static boolean precioConfirmado(BigDecimal precio, Producto existing) {
        if (existing != null && existing.getPrecioCompra() != null && existing.getPrecioCompra().compareTo(precio) == 0)
            return true;
        if (precio.signum() > 0 && precio.compareTo(BigDecimal.ONE) <= 0)
            return ConfirmacionUtil.elegir("Costo de " + com.sibim.util.FormatUtils.formatCurrency(precio),
                "Un costo de " + com.sibim.util.FormatUtils.formatCurrency(precio) + " no es el de una factura: SIBIM lo sigue contando "
                    + "como «sin precio» (en Completar datos y en Inicio). Si todavía no sabes el costo, déjalo vacío.\n\n¿Lo guardas así?",
                "Guardarlo así", "Corregirlo");
        if (precio.compareTo(PRECIO_A_CONFIRMAR) < 0) return true;
        return ConfirmacionUtil.elegir("Costo muy alto",
            "El costo de adquisición es de " + com.sibim.util.FormatUtils.formatCurrency(precio) + " por pieza, más de diez millones. "
                + "Revisa que no le sobren ceros.\n\n¿Es correcto?", "Sí, es correcto", "Corregirlo");
    }

    /** A folio fiscal typed with another shape is asked about on saving (13 to 17-nov-2026: 34
     *  of 308 typed were left wrong, 16 with the last group a character short): «Corregirlo» is
     *  what Enter or closing does. The one the bien already had is not asked about again. */
    static boolean folioConfirmado(String folio, Producto existing) {
        String problema = com.sibim.service.CalidadDatosService.problemaFolio(folio);
        if (problema == null) return true;
        String antes = existing != null ? existing.getFolioFiscal() : null;
        if (antes != null && antes.trim().equalsIgnoreCase(folio.trim())) return true;
        return ConfirmacionUtil.elegirPeligro("Folio fiscal",
            "El folio fiscal «" + folio.trim() + "» " + problema + ".\n\n"
                + "El folio fiscal (UUID) viene en la factura: 32 caracteres, del 0 al 9 y de la A a la F, "
                + "en grupos de 8-4-4-4-12.\n\n¿Lo corriges o lo guardas así?", "Guardar así", "Corregirlo");
    }

    private static String nombreUnico() {
        return Long.toString(System.currentTimeMillis(), 36) + UUID.randomUUID().toString().substring(0, 4);
    }

    private static Path imgDir() {
        return ImageUtils.storageDir();
    }

    /** Dice-coefficient bigram similarity. Package-private so
     *  {@link ProductoTabInfoFields} can use it for the name-duplicate warning. */
    static double diceSimilarity(String a, String b) {
        if (a.equals(b)) return 1.0;
        if (a.length() < 2 || b.length() < 2) return 0.0;
        Set<String> bigrams = new HashSet<>();
        for (int i = 0; i < a.length() - 1; i++) bigrams.add(a.substring(i, i + 2));
        int shared = 0;
        for (int i = 0; i < b.length() - 1; i++) { if (bigrams.contains(b.substring(i, i + 2))) shared++; }
        return (2.0 * shared) / ((a.length() - 1) + (b.length() - 1));
    }
}
