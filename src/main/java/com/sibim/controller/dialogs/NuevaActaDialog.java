package com.sibim.controller.dialogs;

import com.sibim.config.Areas;
import com.sibim.controller.FiltroArea;
import com.sibim.model.ActaEntregaRecepcion;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.service.ActaService;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.service.TitularesArea;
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
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;

/**
 * «Nueva acta de entrega-recepción» (2-dic-2026): of one person who leaves (what they have, and their
 * resguardos to who receives in the same step, also as encargado), of one área (its titular changes)
 * or of the whole municipio. What is handed over is kept as it was (V38).
 */
public final class NuevaActaDialog {

    static final List<String> MOTIVOS = List.of("Renuncia", "Cambio de adscripción", "Jubilación", "Licencia",
        "Se dio de baja", "Cambio de titular");

    /** What makes it: the service, or a stand-in in the tests. */
    interface Generador {
        ActaEntregaRecepcion persona(String sal, String cSal, String ent, String cEnt, String motivo, LocalDate f, String obs,
                                     boolean pasar, boolean temporal) throws Exception;
        ActaEntregaRecepcion area(String area, String sal, String cSal, String ent, String cEnt, String motivo, LocalDate f,
                                  String obs, boolean titular) throws Exception;
        ActaEntregaRecepcion municipio(String sal, String cSal, String ent, String cEnt, LocalDate f, String obs) throws Exception;
    }

    private NuevaActaDialog() {}

    /** @param persona who hands over, chosen already (from their ficha), or null */
    public static void abrir(Scene scene, String persona, Consumer<ActaEntregaRecepcion> alGenerar) {
        DialogUtil.runAsyncWithProgress(scene, "Cargando personas y áreas…",
            () -> Map.entry(new ProductoService().getAll(), new ResguardoService().getAll()),
            d -> mostrar(scene, d.getKey(), d.getValue(), persona, servicio(), alGenerar),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario: " + MensajeError.de(e)));
    }

    private static Generador servicio() {
        ActaService s = new ActaService();
        return new Generador() {
            @Override public ActaEntregaRecepcion persona(String sal, String cSal, String ent, String cEnt, String motivo,
                                                          LocalDate f, String obs, boolean pasar, boolean temporal) throws Exception {
                return s.entregaDePersona(sal, cSal, ent, cEnt, motivo, f, obs, pasar, temporal).acta();
            }
            @Override public ActaEntregaRecepcion area(String area, String sal, String cSal, String ent, String cEnt, String motivo,
                                                       LocalDate f, String obs, boolean titular) throws Exception {
                return s.entregaDeArea(area, sal, cSal, ent, cEnt, motivo, f, obs, titular);
            }
            @Override public ActaEntregaRecepcion municipio(String sal, String cSal, String ent, String cEnt, LocalDate f, String obs) throws Exception {
                return s.generar(sal, cSal, ent, cEnt, f, obs);
            }
        };
    }

    static Dialog<ButtonType> mostrar(Scene scene, List<Producto> bienes, List<Resguardo> resguardos, String persona,
                                      Generador gen, Consumer<ActaEntregaRecepcion> alGenerar) {
        List<Producto> activos = bienes.stream().filter(p -> p.getFechaBaja() == null).toList();
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Nueva acta de entrega-recepción");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(Math.min(680, javafx.stage.Screen.getPrimary().getVisualBounds().getWidth() * 0.94));
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2f-file-swap-outline", "Acta de entrega-recepción",
            "Quién entrega, a quién, y los bienes como estaban ese día", AppColors.PRIMARY, AppColors.PRIMARY_D);

        // The three kinds, as the modes of «Cambiar de persona».
        ToggleGroup tg = new ToggleGroup();
        ToggleButton mPersona = modo("De una persona", "mdi2a-account-arrow-right-outline", tg);
        ToggleButton mArea = modo("De un área", "mdi2o-office-building-outline", tg);
        ToggleButton mMunicipio = modo("Todo el municipio", "mdi2c-city-variant-outline", tg);
        mPersona.setId("modoPersona"); mArea.setId("modoArea"); mMunicipio.setId("modoMunicipio");
        mPersona.setSelected(true);
        HBox modos = new HBox(6, mPersona, mArea, mMunicipio);
        modos.setAlignment(Pos.CENTER_LEFT);

        // ── De una persona ──
        Map<String, Long> porPersona = new LinkedHashMap<>();
        Map<String, String> escrito = new HashMap<>();
        for (Producto p : activos) {
            String r = p.getResguardante();
            if (r == null || r.isBlank() || r.equalsIgnoreCase("Sin resguardante")) continue;
            String k = ResguardoService.clavePersona(r);
            porPersona.merge(k, 1L, Long::sum);
            escrito.putIfAbsent(k, r.trim());
        }
        List<String> nombres = porPersona.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed())
            .map(e -> escrito.get(e.getKey())).toList();
        TextField pSale = campo("quienEntrega", "Nombre de quien entrega (se va)");
        AutocompleteUtil.attach(pSale, nombres);
        TextField pCargoSale = campo(null, "Su cargo");
        TextField pEntra = campo("quienRecibe", "Nombre de quien recibe");
        AutocompleteUtil.attach(pEntra, nombres);
        TextField pCargoEntra = campo(null, "Su cargo");
        ComboBox<String> pMotivo = motivo("Renuncia");
        CheckBox pasar = new CheckBox("Pasar sus resguardos a quien recibe (se hace uno nuevo para que lo firme)");
        pasar.setId("pasarResguardos");
        pasar.setSelected(true);
        pasar.setWrapText(true);
        CheckBox temporal = new CheckBox("Temporal: los tiene como ENCARGADO, en lo que llega quien ocupe el puesto");
        temporal.setId("temporal");
        temporal.setWrapText(true);
        temporal.disableProperty().bind(pasar.selectedProperty().not());
        Label pResumen = new Label();
        pResumen.setId("resumenPersona");
        pResumen.getStyleClass().add("table-count-label");
        pResumen.setWrapText(true);
        Runnable verPersona = () -> {
            String n = pSale.getText() == null ? "" : pSale.getText().trim();
            if (n.isEmpty()) { pResumen.setText("Escribe el nombre y elige a la persona de la lista"); return; }
            List<Producto> suyos = activos.stream().filter(p -> ResguardoService.mismaPersona(p.getResguardante(), n)).toList();
            if (suyos.isEmpty()) { pResumen.setText("No tiene bienes a su nombre"); return; }
            Map<String, Long> porArea = new TreeMap<>();
            suyos.forEach(p -> porArea.merge(Objects.requireNonNullElse(p.getArea(), "Sin área"), 1L, Long::sum));
            long folios = resguardos.stream().filter(r -> r.isActivo() && ResguardoService.mismaPersona(r.getResguardanteNombre(), n)).count();
            pResumen.setText("Entrega " + FormatUtils.plural(suyos.size(), "bien", "bienes") + ": "
                + porArea.entrySet().stream().map(e -> e.getKey() + " (" + e.getValue() + ")").reduce((a, b) -> a + ", " + b).orElse("")
                + " · " + FormatUtils.plural(folios, "resguardo vigente", "resguardos vigentes"));
            if (pCargoSale.getText().isBlank())
                resguardos.stream().filter(r -> ResguardoService.mismaPersona(r.getResguardanteNombre(), n)
                        && r.getResguardanteCargo() != null && !r.getResguardanteCargo().isBlank())
                    .findFirst().ifPresent(r -> pCargoSale.setText(r.getResguardanteCargo().trim()));
        };
        pSale.textProperty().addListener((o, a, b) -> verPersona.run());
        pEntra.textProperty().addListener((o, a, b) -> {
            if (b == null || !pCargoEntra.getText().isBlank()) return;
            resguardos.stream().filter(r -> ResguardoService.mismaPersona(r.getResguardanteNombre(), b)
                    && r.getResguardanteCargo() != null && !r.getResguardanteCargo().isBlank()
                    && !r.getResguardanteCargo().startsWith("ENCARGADO"))
                .findFirst().ifPresent(r -> pCargoEntra.setText(r.getResguardanteCargo().trim()));
        });
        GridPane gPersona = DialogUtil.formGrid(150);
        int f = 0;
        gPersona.add(DialogUtil.fieldLabel("Quién entrega *"), 0, f); gPersona.add(dos(pSale, pCargoSale), 1, f++);
        gPersona.add(new Region(), 0, f); gPersona.add(pResumen, 1, f++);
        gPersona.add(DialogUtil.fieldLabel("Quién recibe *"), 0, f); gPersona.add(dos(pEntra, pCargoEntra), 1, f++);
        gPersona.add(DialogUtil.fieldLabel("Motivo"), 0, f); gPersona.add(pMotivo, 1, f++);
        gPersona.add(new Region(), 0, f); gPersona.add(new VBox(6, pasar, temporal), 1, f++);

        // ── De un área ──
        Map<String, String> titulares = TitularesArea.todos(new com.sibim.repository.ConfiguracionRepository());
        List<String> areas = new ArrayList<>(Areas.getAllAreaNames());
        ComboBox<String> aArea = new ComboBox<>();
        aArea.setId("area");
        FiltroArea.conIconos(aArea);
        DialogUtil.makeFilterable(aArea, areas);
        aArea.setMaxWidth(Double.MAX_VALUE);
        aArea.setPromptText("El área que se entrega");
        aArea.getStyleClass().add("form-input");
        TextField aSale = campo("titularSale", "Titular que entrega");
        TextField aCargoSale = campo(null, "Su cargo");
        TextField aEntra = campo("titularEntra", "Titular que recibe");
        AutocompleteUtil.attach(aEntra, nombres);
        TextField aCargoEntra = campo(null, "Su cargo");
        ComboBox<String> aMotivo = motivo("Cambio de titular");
        CheckBox ponerTitular = new CheckBox("Poner a quien recibe como titular del área (Configuración)");
        ponerTitular.setSelected(true);
        Label aResumen = new Label();
        aResumen.getStyleClass().add("table-count-label");
        aArea.valueProperty().addListener((o, a, b) -> {
            long n = b == null ? 0 : activos.stream().filter(p -> b.equals(p.getArea())).count();
            aResumen.setText(b == null ? "" : "Entrega " + FormatUtils.plural(n, "bien", "bienes") + " del área");
            String t = b == null ? null : titulares.get(b);
            if (t != null && !t.isBlank()) aSale.setText(t);
        });
        GridPane gArea = DialogUtil.formGrid(150);
        f = 0;
        gArea.add(DialogUtil.fieldLabel("Área *"), 0, f); gArea.add(aArea, 1, f++);
        gArea.add(new Region(), 0, f); gArea.add(aResumen, 1, f++);
        gArea.add(DialogUtil.fieldLabel("Entrega *"), 0, f); gArea.add(dos(aSale, aCargoSale), 1, f++);
        gArea.add(DialogUtil.fieldLabel("Recibe *"), 0, f); gArea.add(dos(aEntra, aCargoEntra), 1, f++);
        gArea.add(DialogUtil.fieldLabel("Motivo"), 0, f); gArea.add(aMotivo, 1, f++);
        gArea.add(new Region(), 0, f); gArea.add(ponerTitular, 1, f++);

        // ── Todo el municipio ──
        TextField mSale = campo(null, "Presidente o titular que entrega");
        TextField mCargoSale = campo(null, "Su cargo");
        TextField mEntra = campo(null, "Quien recibe");
        TextField mCargoEntra = campo(null, "Su cargo");
        Label mResumen = new Label("Entrega todo el inventario: " + FormatUtils.plural(activos.size(), "bien", "bienes")
            + ", por área. Es para el cambio de administración.");
        mResumen.getStyleClass().add("table-count-label");
        mResumen.setWrapText(true);
        GridPane gMunicipio = DialogUtil.formGrid(150);
        f = 0;
        gMunicipio.add(DialogUtil.fieldLabel("Entrega *"), 0, f); gMunicipio.add(dos(mSale, mCargoSale), 1, f++);
        gMunicipio.add(DialogUtil.fieldLabel("Recibe *"), 0, f); gMunicipio.add(dos(mEntra, mCargoEntra), 1, f++);
        gMunicipio.add(new Region(), 0, f); gMunicipio.add(mResumen, 1, f++);

        // ── Common ──
        DatePicker fecha = new DatePicker(LocalDate.now());
        fecha.setConverter(FormatUtils.datePickerConverter());
        fecha.getStyleClass().add("form-input");
        fecha.setMaxWidth(Double.MAX_VALUE);
        TextField obs = campo(null, "Observaciones (opcional)");
        GridPane gComun = DialogUtil.formGrid(150);
        gComun.add(DialogUtil.fieldLabel("Fecha *"), 0, 0); gComun.add(fecha, 1, 0);
        gComun.add(DialogUtil.fieldLabel("Observaciones"), 0, 1); gComun.add(obs, 1, 1);

        for (GridPane g : List.of(gPersona, gArea, gMunicipio)) { g.setManaged(false); g.setVisible(false); }
        Runnable verModo = () -> {
            gPersona.setVisible(mPersona.isSelected()); gPersona.setManaged(mPersona.isSelected());
            gArea.setVisible(mArea.isSelected()); gArea.setManaged(mArea.isSelected());
            gMunicipio.setVisible(mMunicipio.isSelected()); gMunicipio.setManaged(mMunicipio.isSelected());
            if (dialog.getDialogPane().getScene() != null && dialog.getDialogPane().getScene().getWindow() != null)
                dialog.getDialogPane().getScene().getWindow().sizeToScene();
        };
        tg.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null) { a.setSelected(true); return; }
            verModo.run();
        });

        Label error = new Label();
        error.setId("errorActa");
        error.getStyleClass().add("field-error-label");
        error.setWrapText(true);
        error.setVisible(false);
        error.setManaged(false);

        VBox cuerpo = new VBox(10, modos, gPersona, gArea, gMunicipio, gComun, error);
        cuerpo.setPadding(new Insets(0, 22, 12, 22));
        DialogUtil.setScrollableContent(dialog.getDialogPane(), new VBox(12, header, cuerpo));
        gPersona.setVisible(true); gPersona.setManaged(true);

        Button ok = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        ok.setText("Generar acta");
        ok.getStyleClass().add("dialog-ok-btn");
        ok.setMinWidth(Region.USE_PREF_SIZE);
        if (persona != null) pSale.setText(persona);
        verPersona.run();
        AnimationUtils.staggeredFadeInUp(List.of(header, cuerpo), 260, 60);
        Platform.runLater(() -> (persona != null ? pEntra : pSale).requestFocus());

        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            ev.consume();
            String mal = null;
            if (fecha.getValue() == null) mal = "Escribe la fecha de entrega";
            else if (mPersona.isSelected()) {
                if (pSale.getText().isBlank()) mal = "Escribe quién entrega";
                else if (activos.stream().noneMatch(p -> ResguardoService.mismaPersona(p.getResguardante(), pSale.getText())))
                    mal = pSale.getText().trim() + " no tiene bienes a su nombre: elígela de la lista";
                else if (pEntra.getText().isBlank()) mal = "Escribe quién recibe";
                else if (ResguardoService.mismaPersona(pSale.getText(), pEntra.getText())) mal = "Quien entrega y quien recibe son la misma persona";
            } else if (mArea.isSelected()) {
                if (aArea.getValue() == null) mal = "Elige el área";
                else if (aSale.getText().isBlank()) mal = "Escribe el titular que entrega";
                else if (aEntra.getText().isBlank()) mal = "Escribe el titular que recibe";
            } else if (mSale.getText().isBlank() || mEntra.getText().isBlank()) mal = "Escribe quién entrega y quién recibe";
            if (mal != null) {
                error.setText(mal); error.setVisible(true); error.setManaged(true);
                AnimationUtils.shake(error);
                return;
            }
            error.setVisible(false); error.setManaged(false);
            ok.setDisable(true);
            ok.setText("Generando…");
            DialogUtil.runAsync(
                () -> mPersona.isSelected()
                    ? gen.persona(pSale.getText(), pCargoSale.getText(), pEntra.getText(), pCargoEntra.getText(),
                        AplicarCambio.escrito(pMotivo), fecha.getValue(), obs.getText(), pasar.isSelected(), temporal.isSelected())
                    : mArea.isSelected()
                    ? gen.area(aArea.getValue(), aSale.getText(), aCargoSale.getText(), aEntra.getText(), aCargoEntra.getText(),
                        AplicarCambio.escrito(aMotivo), fecha.getValue(), obs.getText(), ponerTitular.isSelected())
                    : gen.municipio(mSale.getText(), mCargoSale.getText(), mEntra.getText(), mCargoEntra.getText(),
                        fecha.getValue(), obs.getText()),
                acta -> {
                    dialog.setResult(ButtonType.OK);
                    dialog.close();
                    if (alGenerar != null) alGenerar.accept(acta);
                },
                e -> {
                    ok.setDisable(false);
                    ok.setText("Generar acta");
                    error.setText("No se generó: " + MensajeError.de(e)); error.setVisible(true); error.setManaged(true);
                });
        });
        dialog.show();
        return dialog;
    }

    private static ToggleButton modo(String texto, String icono, ToggleGroup tg) {
        ToggleButton b = new ToggleButton(texto, new org.kordamp.ikonli.javafx.FontIcon(icono));
        b.setToggleGroup(tg);
        b.getStyleClass().add("filter-chip");
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }

    private static TextField campo(String id, String prompt) {
        TextField t = new TextField();
        if (id != null) t.setId(id);
        t.setPromptText(prompt);
        t.getStyleClass().add("form-input");
        return t;
    }

    private static ComboBox<String> motivo(String inicial) {
        ComboBox<String> c = new ComboBox<>(javafx.collections.FXCollections.observableArrayList(MOTIVOS));
        c.setEditable(true);
        c.getEditor().setText(inicial);
        c.setMaxWidth(Double.MAX_VALUE);
        c.getStyleClass().add("form-input");
        return c;
    }

    /** The name and its cargo side by side, the name wider. */
    private static Node dos(TextField nombre, TextField cargo) {
        HBox h = new HBox(10, nombre, cargo);
        HBox.setHgrow(nombre, Priority.ALWAYS);
        nombre.setPrefWidth(250);
        cargo.setPrefWidth(215);
        cargo.setMinWidth(180);
        return h;
    }
}
