package com.sibim.controller.dialogs;

import com.sibim.config.Areas;
import com.sibim.config.AreaCodigos;
import com.sibim.model.Categoria;
import com.sibim.model.Producto;
import com.sibim.service.ProductoService;
import com.sibim.session.SessionManager;
import com.sibim.util.AppColors;
import com.sibim.util.AppExecutor;
import com.sibim.util.DialogUtil;
import com.sibim.util.ImageUtils;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Builds and holds all fields for the "Información General" tab of the
 *  "Nuevo/Editar Bien" dialog.  Package-private — only used by
 *  {@link ProductoDialogFactory}. */
class ProductoTabInfoFields {

    final GridPane grid;
    final TextField fNombre;
    final TextField fCodigo;
    final TextArea  fDesc;
    final ComboBox<Categoria> fCat;
    final ComboBox<String>    fArea;
    final Label lblCodigoHint;
    final Label lblNombreHint;
    final Label lblNombreWarn;
    final Label lblCatHint;
    final Label lblAreaHint;
    final Label lblAreaBloqueada;
    final List<String> fotosHolder;
    /** Its photos; ProductoDialogFactory gives it the serie and resguardante of the other tab. */
    final GaleriaFotos galeria;
    final String[] facturaHolder;
    /** Keeps this PDF as the bien's factura when it has none; whether it did (14-dic-2026). */
    final java.util.function.Predicate<File> facturaSiFalta;
    /** «Elegir…» and «Quitar» of the factura: Patrimonio's, like the rest of the purchase (an área
     *  editing one of its bienes only sees it, with «Ver»). */
    final Button btnElegirFactura, btnQuitarFactura;

    ProductoTabInfoFields(
            Producto existing,
            boolean isNewProduct,
            String existingId,
            List<Categoria> cats,
            Logger log,
            Dialog<?> dialog,
            Runnable[] markDirtyRef,
            Runnable[] checkOkRef,
            Map<String, Image> thumbnailCache,
            List<String> existingFotos,
            ProductoService productoService,
            String areaInicial) {

        grid = DialogUtil.formGrid(120);

        // ── Nombre ──────────────────────────────────────────────────────────
        fNombre = new TextField(existing != null ? existing.getNombre() : "");
        fNombre.setPromptText("Nombre descriptivo del bien");
        fNombre.getStyleClass().add("form-input");

        // ── Código ──────────────────────────────────────────────────────────
        fCodigo = new TextField(existing != null ? existing.getCodigo() : "");
        fCodigo.getStyleClass().add("form-input");
        fCodigo.setPromptText("Código único de inventario");

        lblCodigoHint = new Label();
        lblCodigoHint.getStyleClass().add("field-hint");
        lblCodigoHint.setVisible(false);
        lblCodigoHint.setManaged(false);

        // Inline código uniqueness check — debounced 280 ms
        // checkOkRef is injected by the factory so the async callback can
        // re-run the OK-button enablement check after availability arrives.
        javafx.animation.Timeline[] codigoDebounce = {null};
        fCodigo.textProperty().addListener((obs, old, val) -> {
            if (codigoDebounce[0] != null) codigoDebounce[0].stop();
            lblCodigoHint.setVisible(false);
            lblCodigoHint.setManaged(false);
            if (val.isBlank()) return;
            codigoDebounce[0] = new javafx.animation.Timeline(new javafx.animation.KeyFrame(
                javafx.util.Duration.millis(280), e -> AppExecutor.submit(() -> {
                    try {
                        boolean exists = productoService.codigoNoDisponible(val.trim(), existingId);
                        Platform.runLater(() -> {
                            lblCodigoHint.setText(exists ? "✕  Este número ya lo usa o lo usó otro bien" : "✓  Disponible");
                            lblCodigoHint.getStyleClass().removeAll("field-hint-ok", "field-hint-error");
                            lblCodigoHint.getStyleClass().add(exists ? "field-hint-error" : "field-hint-ok");
                            lblCodigoHint.setVisible(true);
                            lblCodigoHint.setManaged(true);
                            if (exists) fCodigo.getStyleClass().add("field-error");
                            else fCodigo.getStyleClass().remove("field-error");
                            if (checkOkRef[0] != null) checkOkRef[0].run();
                        });
                    } catch (Exception ignored) {
                        log.debug("Código availability check failed", ignored);
                    }
                })));
            codigoDebounce[0].play();
        });

        // ── Descripción ─────────────────────────────────────────────────────
        // Without the placas, the estatus and the papers of a vehicle: they have their own fields
        // (CamposVehiculo), and 29 were lost on 29-nov-2026 typing the descripción again.
        String descripcion = existing != null ? existing.getDescripcion() : null;
        fDesc = new TextArea(com.sibim.service.SituacionVehiculos.libre(descripcion));
        fDesc.setPrefRowCount(2);
        fDesc.setWrapText(true);
        fDesc.setPromptText("Descripción opcional");
        fDesc.getStyleClass().add("form-input");

        // ── Categoría ────────────────────────────────────────────────────────
        ObservableList<Categoria> allCats = FXCollections.observableArrayList(cats);
        fCat = new ComboBox<>(allCats);
        fCat.setMaxWidth(Double.MAX_VALUE);
        fCat.setPromptText("Buscar categoría…");
        fCat.setEditable(true);
        fCat.getStyleClass().add("form-input");
        fCat.setConverter(new javafx.util.StringConverter<>() {
            public String toString(Categoria c) { return c == null ? "" : c.getNombre(); }
            public Categoria fromString(String s) {
                if (s == null || s.isBlank()) return null;
                return cats.stream()
                    .filter(c -> c.getNombre().equalsIgnoreCase(s.trim()))
                    .findFirst().orElse(null);
            }
        });
        // Type to filter, the same picker as the rest of the system. Its own filter replaced
        // the list in the middle of the key press: Backspace after picking one wrote the name
        // back, or threw "The start must be <= the end" (sent by a PC on 1 and 26-oct-2026).
        DialogUtil.makeFilterable(fCat, cats, Categoria::getNombre);
        if (existing != null) {
            cats.stream()
                .filter(c -> c.getId().equals(existing.getCategoriaId()))
                .findFirst()
                .ifPresent(fCat::setValue);
        }

        // ── Área ─────────────────────────────────────────────────────────────
        List<String> areaNames = new ArrayList<>(Areas.getAllAreaNames());
        // A secretaría registers bienes only in its own áreas: itself and its direcciones (8-dic-2026).
        if (isNewProduct && !SessionManager.isAdmin()) areaNames.removeIf(a -> !SessionManager.isAreaAccessible(a));
        fArea = new ComboBox<>(FXCollections.observableArrayList(areaNames));
        fArea.setMaxWidth(Double.MAX_VALUE);
        com.sibim.controller.FiltroArea.conIconos(fArea);
        DialogUtil.makeFilterable(fArea, areaNames);
        fArea.setPromptText("Área responsable");
        var sessionUser = SessionManager.getCurrentUser();
        // A new bien starts in the área the list is filtered to, so the next
        // bien of an área is registered from that área's own list.
        boolean usaAreaInicial = existing == null && areaInicial != null && !SessionManager.isDireccion()
            && areaNames.contains(areaInicial) && SessionManager.isAreaAccessible(areaInicial);
        fArea.setValue(existing != null ? existing.getArea()
            : usaAreaInicial ? areaInicial
            : sessionUser != null ? sessionUser.getArea() : null);
        // Moving an existing bien to another área is a transferencia: it goes
        // through Movimientos (approval for non-admins, new código, history).
        // Editing it here would skip all of that, so the field is read-only.
        if (SessionManager.isDireccion() || !isNewProduct) fArea.setDisable(true);
        fArea.getStyleClass().add("form-input");
        // Read, though it can't be changed here: disabled faded it to 40 % (18-nov-2026).
        if (fArea.isDisabled()) fArea.getStyleClass().add("campo-fijo");
        lblAreaBloqueada = new Label("Para cambiar el área registra una Transferencia en Movimientos.");
        lblAreaBloqueada.getStyleClass().addAll("field-hint", "muted-sm");
        lblAreaBloqueada.setWrapText(true);
        lblAreaBloqueada.setVisible(!isNewProduct);
        lblAreaBloqueada.setManaged(!isNewProduct);

        // For new products: disable código when the area has an auto-prefix
        if (isNewProduct) {
            Runnable syncCodigo = () -> {
                String a = fArea.getValue();
                if (a == null || a.isBlank()) {
                    fCodigo.setDisable(true);
                    fCodigo.setPromptText("Selecciona un área primero");
                    fCodigo.clear();
                } else if (AreaCodigos.tienePrefijo(a)) {
                    fCodigo.setDisable(true);
                    fCodigo.setPromptText("Se asignará automáticamente según el área");
                    fCodigo.clear();
                    // Shows the número it will get (the one a bien erased by mistake
                    // left, if any); it is picked again when saving.
                    AppExecutor.submit(() -> {
                        try {
                            String siguiente = productoService.siguienteCodigo(a);
                            Platform.runLater(() -> {
                                if (a.equals(fArea.getValue()))
                                    fCodigo.setPromptText("Se asignará " + siguiente + " al guardar");
                            });
                        } catch (Exception e) {
                            log.debug("No se pudo calcular el siguiente código de '{}'", a, e);
                        }
                    });
                } else if (!SessionManager.isAdmin()) {
                    // A secretaría doesn't number by hand (ProductoService says so on saving too).
                    fCodigo.setDisable(true);
                    fCodigo.setPromptText("Esta área aún no tiene letras para numerar: pídelas a Patrimonio");
                    fCodigo.clear();
                } else {
                    fCodigo.setDisable(false);
                    fCodigo.setPromptText("Código único de inventario");
                }
            };
            syncCodigo.run();
            fArea.valueProperty().addListener((o, a, b) -> syncCodigo.run());
        }

        // ── Inline blur-validation hints ─────────────────────────────────────
        lblNombreHint = new Label("Campo requerido");
        lblNombreHint.getStyleClass().addAll("field-hint", "field-hint-error");
        lblNombreHint.setVisible(false);
        lblNombreHint.setManaged(false);

        lblNombreWarn = new Label();
        lblNombreWarn.getStyleClass().addAll("field-hint", "field-hint-warn");
        lblNombreWarn.setVisible(false);
        lblNombreWarn.setManaged(false);

        lblCatHint = new Label("Selecciona una categoría");
        lblCatHint.getStyleClass().addAll("field-hint", "field-hint-error");
        lblCatHint.setVisible(false);
        lblCatHint.setManaged(false);

        lblAreaHint = new Label("Campo requerido");
        lblAreaHint.getStyleClass().addAll("field-hint", "field-hint-error");
        lblAreaHint.setVisible(false);
        lblAreaHint.setManaged(false);

        fNombre.focusedProperty().addListener((obs, was, now) -> {
            if (!now) {
                String typed = fNombre.getText().trim();
                boolean empty = typed.isBlank();
                lblNombreHint.setVisible(empty);
                lblNombreHint.setManaged(empty);
                if (empty) { fNombre.getStyleClass().add("field-error"); return; }
                lblNombreWarn.setVisible(false);
                lblNombreWarn.setManaged(false);
                if (typed.length() < 4) return;
                String typedLow = typed.toLowerCase();
                AppExecutor.submit(() -> {
                    try {
                        List<Producto> all = productoService.getAll();
                        List<String> hits = all.stream()
                            .filter(p -> existingId == null || !existingId.equals(p.getId()))
                            .map(Producto::getNombre)
                            .filter(n -> {
                                String nl = n.toLowerCase();
                                return !nl.equals(typedLow)
                                    && (nl.contains(typedLow) || typedLow.contains(nl)
                                        || ProductoDialogFactory.diceSimilarity(nl, typedLow) >= 0.65);
                            })
                            .limit(2)
                            .toList();
                        Platform.runLater(() -> {
                            if (!hits.isEmpty() && !fNombre.getText().trim().isBlank()) {
                                lblNombreWarn.setText("⚠  Nombre similar a: " + hits.get(0)
                                    + (hits.size() > 1 ? " y otros" : ""));
                                lblNombreWarn.setVisible(true);
                                lblNombreWarn.setManaged(true);
                            }
                        });
                    } catch (Exception ignored) {
                        log.debug("Could not load similar nombre suggestions", ignored);
                    }
                });
            }
        });
        fNombre.textProperty().addListener((o, a, b) -> {
            lblNombreWarn.setVisible(false);
            lblNombreWarn.setManaged(false);
        });
        fCodigo.focusedProperty().addListener((obs, was, now) -> {
            if (!now && fCodigo.getText().isBlank()) {
                lblCodigoHint.setText("Campo requerido");
                lblCodigoHint.getStyleClass().removeAll("field-hint-ok");
                lblCodigoHint.getStyleClass().add("field-hint-error");
                lblCodigoHint.setVisible(true);
                lblCodigoHint.setManaged(true);
                fCodigo.getStyleClass().add("field-error");
            }
        });
        fCat.focusedProperty().addListener((obs, was, now) -> {
            if (!now) {
                boolean empty = fCat.getValue() == null;
                lblCatHint.setVisible(empty);
                lblCatHint.setManaged(empty);
                if (empty) fCat.getStyleClass().add("field-error");
            }
        });
        fArea.focusedProperty().addListener((obs, was, now) -> {
            if (!now && !fArea.isDisabled()) {
                boolean empty = fArea.getValue() == null || fArea.getValue().isBlank();
                lblAreaHint.setVisible(empty);
                lblAreaHint.setManaged(empty);
                if (empty) fArea.getStyleClass().add("field-error");
            }
        });

        // ── Fotos (see GaleriaFotos) ─────────────────────────────────────────
        List<String> fotosIniciales = new ArrayList<>(existingFotos != null ? existingFotos : new ArrayList<>());
        if (fotosIniciales.isEmpty()
                && existing != null
                && existing.getFotoUrl() != null
                && !existing.getFotoUrl().isBlank()) {
            fotosIniciales.add(existing.getFotoUrl());
        }
        galeria = new GaleriaFotos(fotosIniciales, dialog,
            () -> { if (markDirtyRef[0] != null) markDirtyRef[0].run(); });
        fotosHolder = galeria.fotos;
        VBox imgSection = galeria.nodo;

        // ── Factura: its PDF (9-dic-2026), or a photo of it as before ───────────
        facturaHolder = new String[]{ existing != null ? existing.getFacturaUrl() : null };

        FontIcon docIcon = new FontIcon("mdi2f-file-pdf-box");
        docIcon.setIconSize(28);
        Label factPlaceholder = new Label("Sin factura", docIcon);
        factPlaceholder.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        factPlaceholder.getStyleClass().add("dlg-img-placeholder");
        factPlaceholder.setAlignment(Pos.CENTER);

        ImageView factPreview = new ImageView();
        factPreview.setFitWidth(150); factPreview.setFitHeight(112);
        factPreview.setPreserveRatio(true);

        StackPane factBox = new StackPane(factPlaceholder, factPreview);
        factBox.setPrefSize(150, 112);
        // The size of a sheet, not the whole row: a PDF's page was lost in the middle of a grey band.
        factBox.setMaxWidth(Region.USE_PREF_SIZE);
        factBox.getStyleClass().add("dlg-img-box");
        Label lblFactQue = new Label();
        lblFactQue.getStyleClass().addAll("field-hint", "muted-sm");
        lblFactQue.setWrapText(true);
        lblFactQue.setMaxWidth(320);

        Button btnSelFact    = new Button("Elegir…");
        btnSelFact.setGraphic(new FontIcon("mdi2f-file-pdf-box"));
        Button btnVerFact    = new Button("Ver");
        btnVerFact.setGraphic(new FontIcon("mdi2e-eye-outline"));
        Button btnQuitarFact = new Button("Quitar");
        btnQuitarFact.setGraphic(new FontIcon("mdi2c-close-circle-outline"));
        btnSelFact.getStyleClass().add("btn-secondary");
        btnVerFact.getStyleClass().add("btn-secondary");
        btnQuitarFact.getStyleClass().add("btn-secondary");
        btnSelFact.setTooltip(new Tooltip("El PDF de la factura de compra (o una foto de ella)"));
        btnElegirFactura = btnSelFact;
        btnQuitarFactura = btnQuitarFact;

        // The first sheet of a PDF is drawn off the FX thread (one in Storage is downloaded first);
        // a later choice wins over a drawing still on its way.
        final int[] turno = {0};
        Runnable loadFact = () -> {
            String fu = facturaHolder[0];
            int mio = ++turno[0];
            boolean hay = fu != null && !fu.isBlank();
            factPreview.setImage(null);
            factPlaceholder.setVisible(true);
            btnVerFact.setDisable(!hay);
            btnQuitarFact.setDisable(!hay);
            if (!hay) {
                lblFactQue.setText("");
                return;
            }
            boolean pdf = com.sibim.util.FacturaDelBien.esPdf(fu);
            String nombre = com.sibim.util.SupabaseStorage.isRemoteUrl(fu) ? null : new File(fu).getName();
            lblFactQue.setText((pdf ? "Factura en PDF" : "Foto de la factura") + (nombre != null ? " · " + nombre : ""));
            AppExecutor.submit(() -> {
                try {
                    Image img = com.sibim.util.FacturaDelBien.miniatura(fu, 300);
                    Platform.runLater(() -> {
                        if (turno[0] != mio || img.isError()) return;
                        factPreview.setImage(img);
                        factPlaceholder.setVisible(false);
                    });
                } catch (Exception ex) {
                    log.debug("Sin miniatura de la factura {}: {}", fu, ex.getMessage());
                }
            });
        };
        loadFact.run();

        Runnable verFact = () -> com.sibim.util.FacturaDelBien.ver(dialog.getDialogPane().getScene(), facturaHolder[0],
            "Factura — " + fNombre.getText());
        btnVerFact.setOnAction(ev -> verFact.run());
        // With the mouse only: «Ver» is the same for the keyboard, without one more Tab stop.
        factBox.setOnMouseClicked(ev -> { if (!btnVerFact.isDisabled()) verFact.run(); });

        btnSelFact.setOnAction(ev -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Factura del bien (PDF o foto)");
            chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Factura en PDF", "*.pdf", "*.PDF"),
                new FileChooser.ExtensionFilter("Foto de la factura",
                    "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp", "*.webp"));
            File carpeta = com.sibim.util.CarpetaRecordada.FACTURAS.ultima();
            if (carpeta != null) chooser.setInitialDirectory(carpeta);
            File file = chooser.showOpenDialog(dialog.getOwner());
            if (file == null) return;
            com.sibim.util.CarpetaRecordada.FACTURAS.recordar(file);
            String problema = com.sibim.util.FacturaDelBien.esPdf(file.getName())
                ? com.sibim.util.FacturaDelBien.problema(file)
                : ImageUtils.exceedsMaxSize(file)
                    ? "La imagen pesa " + (file.length() / (1024 * 1024)) + " MB; el máximo es "
                        + (ImageUtils.maxSourceBytes() / (1024 * 1024)) + " MB."
                    : null;
            if (problema != null) {
                Dialog<ButtonType> tooBig = DialogUtil.styledMessage(
                    "mdi2a-alert-circle-outline", "No se puede usar ese archivo",
                    "Elige otro", "#D97706", "#B45309", problema, dialog.getOwner());
                tooBig.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
                DialogUtil.styleButton(tooBig.getDialogPane(), ButtonType.OK, "#D97706");
                tooBig.showAndWait();
                return;
            }
            facturaHolder[0] = file.getAbsolutePath();
            loadFact.run();
            if (markDirtyRef[0] != null) markDirtyRef[0].run();
        });
        facturaSiFalta = file -> {
            if (facturaHolder[0] != null && !facturaHolder[0].isBlank()) return false;
            if (com.sibim.util.FacturaDelBien.problema(file) != null) return false;
            facturaHolder[0] = file.getAbsolutePath();
            loadFact.run();
            if (markDirtyRef[0] != null) markDirtyRef[0].run();
            return true;
        };
        btnQuitarFact.setOnAction(ev -> {
            facturaHolder[0] = null;
            loadFact.run();
            if (markDirtyRef[0] != null) markDirtyRef[0].run();
        });

        VBox factSection = new VBox(6, factBox, lblFactQue, new HBox(6, btnSelFact, btnVerFact, btnQuitarFact));

        // ── Assemble gridInfo ─────────────────────────────────────────────────
        VBox codigoBox = new VBox(2, fCodigo, lblCodigoHint);
        Label lblInfoReq = new Label("* Campos obligatorios");
        lblInfoReq.getStyleClass().addAll("muted-sm");

        int r = 0;
        // Área goes before Código: the código is assigned from the área's prefix.
        grid.add(DialogUtil.fieldLabel("Nombre *"),    0, r); grid.add(new VBox(2, fNombre, lblNombreHint, lblNombreWarn), 1, r++);
        grid.add(DialogUtil.fieldLabelWithHelp("Área *",
            "Secretaría o Dirección responsable del bien.\n" +
            "Solo los usuarios de esa área podrán gestionarlo.\n" +
            "Para DIRECCIÓN el área se fija automáticamente."),
                                                            0, r); grid.add(new VBox(2, fArea, lblAreaHint, lblAreaBloqueada), 1, r++);
        grid.add(DialogUtil.fieldLabel("Código *"),    0, r); grid.add(codigoBox,  1, r++);
        grid.add(DialogUtil.fieldLabel("Categoría *"), 0, r); grid.add(new VBox(2, fCat, lblCatHint), 1, r++);
        grid.add(new javafx.scene.control.Separator(), 0, r, 2, 1); r++;
        Label aparte = new Label("Las placas, el estatus y los papeles del vehículo van en el paso «Patrimonio», en «Vehículos»");
        aparte.getStyleClass().addAll("field-hint", "muted-sm");
        aparte.setWrapText(true);
        aparte.setVisible(!com.sibim.service.SituacionVehiculos.datos(descripcion).vacio());
        aparte.setManaged(aparte.isVisible());
        grid.add(DialogUtil.fieldLabel("Descripción"), 0, r); grid.add(new VBox(2, fDesc, aparte), 1, r++);
        grid.add(DialogUtil.fieldLabel("Imagen"),      0, r); grid.add(imgSection, 1, r++);
        grid.add(DialogUtil.fieldLabelWithHelp("Factura (PDF)",
            "El PDF de la factura de compra (o una foto de ella).\nClic en la hoja o «Ver» la abre. Al guardar, SIBIM ofrece\n"
                + "ponerla también a los otros bienes de la misma factura."), 0, r); grid.add(factSection, 1, r++);
        grid.add(lblInfoReq,                           1, r);
    }

    /** Attaches dirty-tracking listeners on all editable fields. Call AFTER
     *  all initial {@code setValue()} calls so pre-filled values on edit don't
     *  immediately mark the form dirty. */
    void wireDirty(Runnable markDirty) {
        fNombre.textProperty().addListener((o, a, b) -> markDirty.run());
        fCodigo.textProperty().addListener((o, a, b) -> markDirty.run());
        fDesc.textProperty().addListener((o, a, b)   -> markDirty.run());
        fCat.valueProperty().addListener((o, a, b)   -> markDirty.run());
        fArea.valueProperty().addListener((o, a, b)  -> markDirty.run());
    }
}
