package com.sibim.controller.dialogs;

import com.sibim.model.Resguardo;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/** Resguardos › Pasar a otra persona, after choosing who receives: why, and the cargo
 *  of whoever receives, with what is going to happen said before it happens. */
public final class PasarResguardoDialog {

    /** @param temporal       held only until whoever takes the post of who hands them over arrives
     *  @param cambiarTitular whoever receives becomes the área's titular in the formatos */
    public record Datos(String motivo, String cargo, boolean temporal, boolean cambiarTitular) {
        public Datos(String motivo, String cargo, boolean temporal) { this(motivo, cargo, temporal, false); }
    }

    static final List<String> MOTIVOS = List.of("Se dio de baja", "Renuncia", "Cambio de adscripción",
        "Jubilación", "Licencia");

    private PasarResguardoDialog() {}

    /**
     * @param suyos         the resguardos in force of whoever hands over the bienes
     * @param aQuien        who receives them
     * @param delQueRecibe  the resguardos in force that person already has in the área
     */
    public static Optional<Datos> pedir(List<Resguardo> suyos, String aQuien, List<Resguardo> delQueRecibe) {
        return pedir(suyos, aQuien, delQueRecibe, null);
    }

    /** @param titular the área's titular in the formatos, or null when there is none written */
    public static Optional<Datos> pedir(List<Resguardo> suyos, String aQuien, List<Resguardo> delQueRecibe, String titular) {
        Resguardo uno = suyos.get(0);
        int bienes = suyos.stream().mapToInt(r -> r.getItems() == null ? 0 : r.getItems().size()).sum();
        String area = Objects.requireNonNullElse(uno.getResguardanteArea(), "su área");
        String folios = suyos.stream().map(Resguardo::getNumero).collect(Collectors.joining(", "));

        Dialog<Datos> dlg = new Dialog<>();
        dlg.setTitle("Pasar a otra persona");
        ButtonType pasar = new ButtonType("Pasar los bienes", ButtonBar.ButtonData.OK_DONE);
        dlg.getDialogPane().getButtonTypes().addAll(pasar, ButtonType.CANCEL);
        DialogUtil.applyOwner(dlg);
        DialogUtil.applyStylesheet(dlg.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2a-account-switch-outline", "Pasar a otra persona",
            uno.getResguardanteNombre() + "  →  " + aQuien + "\n"
                + FormatUtils.plural(bienes, "bien", "bienes") + " que se quedan en " + area,
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        Label queSucede = new Label("Se cancela" + (suyos.size() == 1 ? " el resguardo " : "n los resguardos ") + folios
            + " (quedan como se firmaron, con una nota de a quién pasaron) y se hace uno nuevo a nombre de "
            + aQuien + " para que lo firme."
            + (delQueRecibe.isEmpty() ? "" : "\n\n" + aQuien + " ya tiene "
                + delQueRecibe.stream().map(Resguardo::getNumero).collect(Collectors.joining(", "))
                + " en esta área: sus bienes también van en el nuevo, para que tenga uno solo."));
        queSucede.setWrapText(true);
        queSucede.getStyleClass().add("muted-sm");

        ComboBox<String> motivo = new ComboBox<>();
        motivo.getItems().setAll(MOTIVOS);
        motivo.setEditable(true);
        motivo.setPromptText("Por qué cambia quién los tiene");
        motivo.setMaxWidth(Double.MAX_VALUE);
        motivo.setAccessibleText("Motivo");

        TextField cargo = new TextField(delQueRecibe.stream().map(Resguardo::getResguardanteCargo)
            .filter(c -> c != null && !c.isBlank()).reduce((a, b) -> b).orElse(""));
        cargo.setPromptText("Cargo de " + aQuien + " (opcional)");
        cargo.setAccessibleText("Cargo de quien recibe");

        // 1-dic-2026: an asesor técnico resigned and his bienes went to two people of the área
        // «en lo que llega la nueva persona»; there was no way to say so.
        CheckBox temporal = new CheckBox("Temporal: los tiene en lo que llega quien ocupe el puesto de "
            + uno.getResguardanteNombre());
        temporal.setId("temporal");
        temporal.setWrapText(true);
        Label notaTemporal = new Label("Van en un resguardo aparte a nombre de " + aQuien + " como ENCARGADO (lo suyo no se"
            + " toca), marcados «Temporal»; en Inicio › Por hacer sale el aviso para pasarlos a quien llegue.");
        notaTemporal.getStyleClass().add("muted-sm");
        notaTemporal.setWrapText(true);
        notaTemporal.visibleProperty().bind(temporal.selectedProperty());
        notaTemporal.managedProperty().bind(temporal.selectedProperty());

        // 17-dic-2026: Reglamentos printed for ten days the director who had handed over his bienes.
        boolean esTitular = titular != null && !titular.isBlank()
            && com.sibim.service.ResguardoService.mismaPersona(titular, uno.getResguardanteNombre());
        CheckBox cambiarTitular = new CheckBox("Desde hoy " + aQuien + " es titular de " + area);
        cambiarTitular.setId("cambiarTitular");
        cambiarTitular.setWrapText(true);
        cambiarTitular.setSelected(esTitular);
        cambiarTitular.setVisible(esTitular);
        cambiarTitular.setManaged(esTitular);
        Label notaTitular = new Label(uno.getResguardanteNombre() + " es quien sale como titular del área en los formatos "
            + "(Anexo V.4, resguardo del área, actas). Déjalo marcado si " + aQuien + " ocupa su lugar.");
        notaTitular.getStyleClass().add("muted-sm");
        notaTitular.setWrapText(true);
        notaTitular.setVisible(esTitular);
        notaTitular.setManaged(esTitular);

        Label lMotivo = new Label("Motivo *");
        lMotivo.setLabelFor(motivo);
        Label lCargo = new Label("Cargo de quien recibe");
        lCargo.setLabelFor(cargo);

        Node ok = dlg.getDialogPane().lookupButton(pasar);
        ok.getStyleClass().add("dialog-ok-btn");
        Runnable validar = () -> ok.setDisable(texto(motivo).isBlank());
        motivo.getEditor().textProperty().addListener((o, a, b) -> validar.run());
        motivo.valueProperty().addListener((o, a, b) -> validar.run());
        validar.run();

        VBox form = new VBox(8, queSucede, lMotivo, motivo, lCargo, cargo, temporal, notaTemporal, cambiarTitular, notaTitular);
        form.setPadding(new Insets(16, 24, 8, 24));
        dlg.getDialogPane().setContent(new VBox(header, form));
        dlg.getDialogPane().setPrefWidth(460);
        javafx.application.Platform.runLater(motivo::requestFocus);
        // As encargado: its cargo says so, and nothing is joined.
        String cargoPropio = cargo.getText();
        String textoJunta = queSucede.getText();
        temporal.selectedProperty().addListener((o, a, si) -> {
            cargo.setText(si ? com.sibim.service.ResguardoService.cargoDeEncargado(uno) : cargoPropio);
            // An encargado holds them until someone arrives: the titular isn't changed unless they say so.
            if (esTitular) cambiarTitular.setSelected(!si);
            queSucede.setText(si ? "Se cancela" + (suyos.size() == 1 ? " el resguardo " : "n los resguardos ") + folios
                + " (quedan como se firmaron, con una nota de a quién pasaron) y se hace uno aparte a nombre de " + aQuien
                + " como encargado, para que lo firme." : textoJunta);
        });
        dlg.setResultConverter(bt -> bt != pasar ? null
            : new Datos(texto(motivo).trim(), cargo.getText().trim(), temporal.isSelected(), esTitular && cambiarTitular.isSelected()));
        return dlg.showAndWait();
    }

    /** What is written in the motivo, chosen from the list or typed. */
    private static String texto(ComboBox<String> c) {
        String t = c.getEditor().getText();
        if (t == null || t.isBlank()) t = c.getValue();
        return t == null ? "" : t;
    }
}
