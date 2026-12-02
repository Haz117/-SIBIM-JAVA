package com.sibim.controller.dialogs;

import com.sibim.model.Comodato;
import com.sibim.model.Producto;
import com.sibim.service.ComodatoService;
import com.sibim.service.PrestamoService;
import com.sibim.service.ProductoService;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.AutocompleteUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.MensajeError;
import com.sibim.util.NotificacionUtil;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;

/**
 * «Nuevo comodato», from Comodatos or from a right click in Bienes (2-dic-2026): the same
 * search of bienes as a préstamo, several at once (one folio each), the entities already
 * known with their contact, and what would stop it said before closing.
 */
public final class ComodatoDialog {

    @FunctionalInterface
    interface Registro {
        List<Comodato> crear(List<String> ids, String entidad, String contacto, String cargo, String domicilio,
                             String motivo, String condiciones, LocalDate inicio, LocalDate fin) throws Exception;
    }

    private ComodatoDialog() {}

    public static void abrir(Scene scene, List<Producto> preseleccion, Consumer<List<Comodato>> alRegistrar) {
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> new PrestarDialog.Datos(new ProductoService().getAll(), new PrestamoService().getAll(), new ComodatoService().getAll()),
            d -> mostrar(scene, d, preseleccion, new ComodatoService()::crearVarios, alRegistrar),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario: " + MensajeError.de(e)));
    }

    static Dialog<ButtonType> mostrar(Scene scene, PrestarDialog.Datos d, List<Producto> preseleccion, Registro registro,
                                      Consumer<List<Comodato>> alRegistrar) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Nuevo comodato");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(Math.min(700, javafx.stage.Screen.getPrimary().getVisualBounds().getWidth() * 0.94));
        dialog.setResizable(true);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        HBox header = DialogUtil.gradientHeader("mdi2c-clipboard-list-outline", "Nuevo comodato",
            "Bienes que usa una escuela, asociación u otra dependencia: siguen siendo del municipio",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        Map<String, String> ocupados = PrestamoService.ocupados(d.prestamos(), d.comodatos());
        SelectorDeBienes selector = new SelectorDeBienes(d.bienes(), preseleccion);
        selector.setPorQueNo(p -> PrestamoService.porQueNo(p, null, ocupados));
        // More fields than a préstamo: a shorter list, so it fits a 1366×768 laptop.
        selector.setAltoDeLista(150);

        TextField fEntidad = campo("entidad", "Escuela, asociación, dependencia…");
        TextField fContacto = campo("contacto", "Nombre de quien la representa");
        TextField fCargo = campo(null, "Su cargo (opcional)");
        TextField fDomicilio = campo(null, "Domicilio de la entidad (opcional)");
        // An entity that already had one brings its contact, cargo and domicilio.
        Map<String, Comodato> ultimo = new HashMap<>();
        for (Comodato c : d.comodatos())   // newest first
            if (c.getEntidadReceptora() != null) ultimo.putIfAbsent(clave(c.getEntidadReceptora()), c);
        AutocompleteUtil.attach(fEntidad, d.comodatos().stream().map(Comodato::getEntidadReceptora)
            .filter(Objects::nonNull).map(String::trim).distinct().toList());
        fEntidad.textProperty().addListener((o, a, b) -> {
            Comodato c = b == null ? null : ultimo.get(clave(b));
            if (c == null) return;
            if (fContacto.getText().isBlank() && c.getContactoNombre() != null) fContacto.setText(c.getContactoNombre());
            if (fCargo.getText().isBlank() && c.getContactoCargo() != null) fCargo.setText(c.getContactoCargo());
            if (fDomicilio.getText().isBlank() && c.getDomicilio() != null) fDomicilio.setText(c.getDomicilio());
        });

        DatePicker fInicio = fecha(LocalDate.now(), null);
        DatePicker fFin = fecha(null, "Sin fecha de término");
        TextField fMotivo = campo(null, "Para qué lo usarán (opcional)");
        TextArea fCondiciones = new TextArea();
        fCondiciones.setPromptText("Condiciones: cuidado, restricciones, obligaciones… (opcional)");
        fCondiciones.getStyleClass().add("form-input");
        fCondiciones.setPrefRowCount(2);
        fCondiciones.setWrapText(true);

        GridPane form = DialogUtil.formGrid(150);
        int row = 0;
        Label lBienes = DialogUtil.fieldLabel("Bienes *");
        GridPane.setValignment(lBienes, VPos.TOP);
        form.add(lBienes, 0, row); form.add(selector, 1, row++);
        form.add(DialogUtil.fieldLabel("Entidad *"), 0, row); form.add(fEntidad, 1, row++);
        HBox contacto = new HBox(10, fContacto, fCargo);
        javafx.scene.layout.HBox.setHgrow(fContacto, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox.setHgrow(fCargo, javafx.scene.layout.Priority.ALWAYS);
        form.add(DialogUtil.fieldLabel("Contacto *"), 0, row); form.add(contacto, 1, row++);
        form.add(DialogUtil.fieldLabel("Domicilio"), 0, row); form.add(fDomicilio, 1, row++);
        HBox fechas = new HBox(10, fInicio, new Label("a"), fFin);
        fechas.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        javafx.scene.layout.HBox.setHgrow(fInicio, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox.setHgrow(fFin, javafx.scene.layout.Priority.ALWAYS);
        form.add(DialogUtil.fieldLabel("Del … al *"), 0, row); form.add(fechas, 1, row++);
        form.add(DialogUtil.fieldLabel("Motivo / uso"), 0, row); form.add(fMotivo, 1, row++);
        form.add(DialogUtil.fieldLabel("Condiciones"), 0, row); form.add(fCondiciones, 1, row++);

        Label lblError = new Label();
        lblError.setId("errorComodato");
        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setVisible(false);
        lblError.setManaged(false);

        VBox content = new VBox(10, header, form, lblError);
        VBox.setMargin(lblError, new Insets(0, 22, 12, 22));
        DialogUtil.setScrollableContent(dialog.getDialogPane(), content);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.getStyleClass().add("dialog-ok-btn");
        okBtn.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        Runnable rotulo = () -> {
            int n = selector.elegidos().size();
            okBtn.setText(n > 1 ? "Registrar " + n + " comodatos" : "Registrar comodato");
        };
        selector.setAlCambiar(() -> { rotulo.run(); lblError.setVisible(false); lblError.setManaged(false); });
        rotulo.run();

        AnimationUtils.staggeredFadeInUp(List.of(header, form), 280, 70);
        Platform.runLater(() -> (preseleccion.isEmpty() ? selector.campo() : fEntidad).requestFocus());

        okBtn.addEventFilter(ActionEvent.ACTION, ev -> {
            ev.consume();
            String error = validar(selector, fEntidad.getText(), fContacto.getText(), fInicio.getValue(), fFin.getValue());
            if (error != null) { mostrarError(lblError, error); return; }
            List<String> ids = selector.elegidos().stream().map(Producto::getId).toList();
            okBtn.setDisable(true);
            okBtn.setText("Registrando…");
            DialogUtil.runAsync(
                () -> registro.crear(ids, fEntidad.getText().trim(), fContacto.getText().trim(), fCargo.getText().trim(),
                    fDomicilio.getText().trim(), fMotivo.getText().trim(), fCondiciones.getText().trim(),
                    fInicio.getValue(), fFin.getValue()),
                hechos -> {
                    dialog.setResult(ButtonType.OK);
                    dialog.close();
                    if (alRegistrar != null) alRegistrar.accept(hechos);
                },
                e -> {
                    okBtn.setDisable(false);
                    rotulo.run();
                    mostrarError(lblError, "No se registró: " + MensajeError.de(e));
                });
        });

        dialog.show();
        return dialog;
    }

    /** After registering: the notice with Deshacer, and the PDF (one page each) to sign. */
    public static void avisar(Scene scene, List<Comodato> hechos, Runnable recargar) {
        if (hechos.isEmpty()) return;
        ComodatoService service = new ComodatoService();
        String folios = PrestarDialog.folios(hechos.stream().map(Comodato::getNumero).toList());
        NotificacionUtil.exitoConAccion(scene,
            hechos.size() == 1 ? "Comodato " + folios + " registrado" : hechos.size() + " comodatos registrados (" + folios + ")",
            "Deshacer",
            () -> DialogUtil.runAsync(() -> { service.quitarRecienRegistrados(hechos); return true; },
                x -> {
                    if (recargar != null) recargar.run();
                    NotificacionUtil.info(scene, "Se deshizo: " + (hechos.size() == 1
                        ? "el comodato " + folios + " ya no está" : "los " + hechos.size() + " comodatos ya no están"));
                },
                e -> NotificacionUtil.error(scene, "No se pudo deshacer: " + MensajeError.de(e))));
        DialogUtil.runAsync(() -> service.exportarPdf(hechos),
            f -> com.sibim.util.ArchivoUtil.abrir(f, scene),
            e -> NotificacionUtil.error(scene, "Se registró, pero no se pudo generar el PDF: " + MensajeError.de(e)));
    }

    static String validar(SelectorDeBienes selector, String entidad, String contacto, LocalDate inicio, LocalDate fin) {
        if (selector.elegidos().isEmpty()) return "Elige al menos un bien";
        String impedimento = selector.impedimento();
        if (impedimento != null) return "Quita de la lista lo que no se puede dar en comodato: " + impedimento;
        if (entidad == null || entidad.isBlank()) return "Escribe la entidad que recibe los bienes";
        if (contacto == null || contacto.isBlank()) return "Escribe el nombre de quien representa a la entidad";
        if (inicio == null) return "Escribe la fecha de inicio";
        if (fin != null && !fin.isAfter(inicio)) return "La fecha de fin debe ser posterior a la de inicio";
        return null;
    }

    private static TextField campo(String id, String prompt) {
        TextField tf = new TextField();
        if (id != null) tf.setId(id);
        tf.setPromptText(prompt);
        tf.getStyleClass().add("form-input");
        return tf;
    }

    private static DatePicker fecha(LocalDate valor, String prompt) {
        DatePicker dp = new DatePicker(valor);
        dp.setMaxWidth(Double.MAX_VALUE);
        dp.getStyleClass().add("form-input");
        dp.setConverter(FormatUtils.datePickerConverter());
        if (prompt != null) dp.setPromptText(prompt);
        return dp;
    }

    private static void mostrarError(Label lbl, String texto) {
        lbl.setText(texto);
        lbl.setVisible(true);
        lbl.setManaged(true);
        AnimationUtils.shake(lbl);
    }

    private static String clave(String texto) {
        return java.text.Normalizer.normalize(texto.trim(), java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
