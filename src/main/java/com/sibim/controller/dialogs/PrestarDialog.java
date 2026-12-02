package com.sibim.controller.dialogs;

import com.sibim.config.Areas;
import com.sibim.controller.FiltroArea;
import com.sibim.model.Comodato;
import com.sibim.model.Prestamo;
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
 * «Nuevo préstamo», from Préstamos or from a right click in Bienes (2-dic-2026). Several
 * bienes at once (an event's chairs), found by código, número anterior or serie; who
 * receives with the names the inventory already has; and what would stop it (already
 * lent, of the área that receives) is said before closing, so nothing typed is lost.
 */
public final class PrestarDialog {

    /** What registers them: the service, or a stand-in in the tests. */
    @FunctionalInterface
    interface Registro {
        List<Prestamo> crear(List<String> ids, String area, String nombre, String cargo, String motivo, LocalDate fecha)
            throws Exception;
    }

    private PrestarDialog() {}

    /** Loads the inventory and what is out now, then opens the window.
     *  @param preseleccion the bienes picked in Bienes, or empty
     *  @param alRegistrar  run with the new préstamos, after the window closed */
    public static void abrir(Scene scene, List<Producto> preseleccion, Consumer<List<Prestamo>> alRegistrar) {
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…",
            () -> new Datos(new ProductoService().getAll(), new PrestamoService().getAll(), new ComodatoService().getAll()),
            d -> mostrar(scene, d, preseleccion, new PrestamoService()::crearVarios, alRegistrar),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario: " + MensajeError.de(e)));
    }

    record Datos(List<Producto> bienes, List<Prestamo> prestamos, List<Comodato> comodatos) { }

    static Dialog<ButtonType> mostrar(Scene scene, Datos d, List<Producto> preseleccion, Registro registro,
                                      Consumer<List<Prestamo>> alRegistrar) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Nuevo préstamo");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(Math.min(700, javafx.stage.Screen.getPrimary().getVisualBounds().getWidth() * 0.94));
        dialog.setResizable(true);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        HBox header = DialogUtil.gradientHeader("mdi2s-swap-horizontal", "Nuevo préstamo",
            "Bienes que otra área usa por un tiempo y regresan en la fecha que se acuerde",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        // A secretario lends only inside his secretaría: neither list offers anything else.
        List<Producto> propios = d.bienes().stream()
            .filter(p -> com.sibim.session.Permisos.esAreaPropia(p.getArea())).toList();
        Map<String, String> ocupados = PrestamoService.ocupados(d.prestamos(), d.comodatos());
        SelectorDeBienes selector = new SelectorDeBienes(propios, preseleccion);

        List<String> areasCatalogo = Areas.getAllAreaNames().stream()
            .filter(com.sibim.session.Permisos::esAreaPropia)
            .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        ComboBox<String> areaDestino = new ComboBox<>();
        areaDestino.setId("areaDestino");
        FiltroArea.conIconos(areaDestino);
        DialogUtil.makeFilterable(areaDestino, areasCatalogo);
        areaDestino.setMaxWidth(Double.MAX_VALUE);
        areaDestino.setPromptText("Área que recibe los bienes…");
        areaDestino.getStyleClass().add("form-input");

        TextField fResponsable = new TextField();
        fResponsable.setId("responsable");
        fResponsable.setPromptText("Nombre de quien los recibe");
        fResponsable.getStyleClass().add("form-input");
        Map<String, String> cargoDe = cargos(d.prestamos());
        AutocompleteUtil.attach(fResponsable, personas(d.bienes(), d.prestamos()));
        TextField fCargo = new TextField();
        fCargo.setId("cargo");
        fCargo.setPromptText("Cargo o puesto");
        fCargo.getStyleClass().add("form-input");
        // Picking somebody who already received a préstamo brings the cargo he had.
        fResponsable.textProperty().addListener((o, a, b) -> {
            String cargo = b == null ? null : cargoDe.get(clave(b));
            if (cargo != null && fCargo.getText().isBlank()) fCargo.setText(cargo);
        });

        DatePicker fFecha = new DatePicker(LocalDate.now().plusWeeks(2));
        fFecha.setId("fechaDevolucion");
        fFecha.setMaxWidth(Double.MAX_VALUE);
        fFecha.getStyleClass().add("form-input");
        fFecha.setConverter(FormatUtils.datePickerConverter());

        TextField fMotivo = new TextField();
        fMotivo.setPromptText("Para qué (opcional): evento, apoyo, reparación…");
        fMotivo.getStyleClass().add("form-input");

        GridPane form = DialogUtil.formGrid(150);
        int row = 0;
        Label lBienes = DialogUtil.fieldLabel("Bienes *");
        GridPane.setValignment(lBienes, VPos.TOP);
        form.add(lBienes, 0, row); form.add(selector, 1, row++);
        form.add(DialogUtil.fieldLabel("Área que recibe *"), 0, row); form.add(areaDestino, 1, row++);
        form.add(DialogUtil.fieldLabel("Quién recibe *"), 0, row); form.add(fResponsable, 1, row++);
        form.add(DialogUtil.fieldLabel("Cargo"), 0, row); form.add(fCargo, 1, row++);
        form.add(DialogUtil.fieldLabel("Devolución *"), 0, row); form.add(fFecha, 1, row++);
        form.add(DialogUtil.fieldLabel("Motivo / uso"), 0, row); form.add(fMotivo, 1, row++);

        Label lblError = new Label();
        lblError.setId("errorPrestamo");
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
            okBtn.setText(n > 1 ? "Registrar " + n + " préstamos" : "Registrar préstamo");
        };
        selector.setPorQueNo(p -> PrestamoService.porQueNo(p, areaDestino.getValue(), ocupados));
        selector.setAlCambiar(() -> { rotulo.run(); lblError.setVisible(false); lblError.setManaged(false); });
        areaDestino.valueProperty().addListener((o, a, b) ->
            selector.setPorQueNo(p -> PrestamoService.porQueNo(p, b, ocupados)));
        rotulo.run();

        AnimationUtils.staggeredFadeInUp(List.of(header, form), 280, 70);
        Platform.runLater(() -> (preseleccion.isEmpty() ? selector.campo() : areaDestino).requestFocus());

        okBtn.addEventFilter(ActionEvent.ACTION, ev -> {
            ev.consume();
            String error = validar(selector, areaDestino.getValue(), fResponsable.getText(), fFecha.getValue());
            if (error != null) { mostrarError(lblError, error); return; }
            List<String> ids = selector.elegidos().stream().map(Producto::getId).toList();
            okBtn.setDisable(true);
            okBtn.setText("Registrando…");
            DialogUtil.runAsync(
                () -> registro.crear(ids, areaDestino.getValue().trim(), fResponsable.getText().trim(),
                    fCargo.getText().trim(), fMotivo.getText().trim(), fFecha.getValue()),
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

    /** After registering: the notice with Deshacer, and the comprobante (one page each)
     *  opened to print and sign. It opens in the PDF viewer, not in a window of ours, so
     *  the Deshacer of the notice can still be clicked. */
    public static void avisar(Scene scene, List<Prestamo> hechos, Runnable recargar) {
        if (hechos.isEmpty()) return;
        PrestamoService service = new PrestamoService();
        String folios = folios(hechos.stream().map(Prestamo::getNumero).toList());
        NotificacionUtil.exitoConAccion(scene,
            hechos.size() == 1 ? "Préstamo " + folios + " registrado" : hechos.size() + " préstamos registrados (" + folios + ")",
            "Deshacer",
            () -> DialogUtil.runAsync(() -> { service.quitarRecienRegistrados(hechos); return true; },
                x -> {
                    if (recargar != null) recargar.run();
                    NotificacionUtil.info(scene, "Se deshizo: " + (hechos.size() == 1
                        ? "el préstamo " + folios + " ya no está" : "los " + hechos.size() + " préstamos ya no están"));
                },
                e -> NotificacionUtil.error(scene, "No se pudo deshacer: " + MensajeError.de(e))));
        DialogUtil.runAsync(() -> service.exportarPdf(hechos),
            f -> com.sibim.util.ArchivoUtil.abrir(f, scene),
            e -> NotificacionUtil.error(scene, "Se registró, pero no se pudo generar el PDF: " + MensajeError.de(e)));
    }

    /** «PRS-2026-000004» or «PRS-2026-000004 a PRS-2026-000006». */
    static String folios(List<String> numeros) {
        if (numeros.isEmpty()) return "";
        if (numeros.size() == 1) return numeros.get(0);
        return numeros.get(0) + " a " + numeros.get(numeros.size() - 1);
    }

    /** What is missing or wrong, in the order of the form; null when it can be saved. */
    static String validar(SelectorDeBienes selector, String area, String responsable, LocalDate fecha) {
        if (selector.elegidos().isEmpty()) return "Elige al menos un bien";
        if (area == null || area.isBlank()) return "Elige el área que recibe los bienes";
        String impedimento = selector.impedimento();
        if (impedimento != null) return "Quita de la lista lo que no se puede prestar: " + impedimento;
        if (responsable == null || responsable.isBlank()) return "Escribe el nombre de quien los recibe";
        if (fecha == null || !fecha.isAfter(LocalDate.now())) return "La fecha de devolución debe ser posterior a hoy";
        return null;
    }

    private static void mostrarError(Label lbl, String texto) {
        lbl.setText(texto);
        lbl.setVisible(true);
        lbl.setManaged(true);
        AnimationUtils.shake(lbl);
    }

    /** The people the inventory already knows (resguardantes) and who received préstamos,
     *  the most frequent first, so the same person isn't written two ways. */
    static List<String> personas(List<Producto> bienes, List<Prestamo> prestamos) {
        Map<String, Integer> veces = new HashMap<>();
        Map<String, String> escrito = new LinkedHashMap<>();
        java.util.function.Consumer<String> contar = n -> {
            if (n == null || n.isBlank() || n.equalsIgnoreCase("Sin resguardante")) return;
            String k = clave(n);
            veces.merge(k, 1, Integer::sum);
            escrito.putIfAbsent(k, n.trim());
        };
        prestamos.forEach(p -> contar.accept(p.getResponsableNombre()));
        bienes.forEach(p -> contar.accept(p.getResguardante()));
        return escrito.keySet().stream()
            .sorted(Comparator.comparing((String k) -> -veces.get(k)))
            .map(escrito::get).toList();
    }

    /** The cargo each person had in his last préstamo. */
    static Map<String, String> cargos(List<Prestamo> prestamos) {
        Map<String, String> m = new HashMap<>();
        for (Prestamo p : prestamos)   // newest first: keep the first one seen
            if (p.getResponsableNombre() != null && p.getResponsableCargo() != null && !p.getResponsableCargo().isBlank())
                m.putIfAbsent(clave(p.getResponsableNombre()), p.getResponsableCargo());
        return m;
    }

    static String clave(String nombre) {
        return com.sibim.service.ResguardoService.clavePersona(nombre);
    }
}
