package com.sibim.util;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Optional;

public class ConfirmacionUtil {

    public static boolean confirmar(String titulo, String mensaje) {
        return showDialog("mdi2h-help-circle-outline", titulo, mensaje, "Confirmar", false);
    }

    public static boolean confirmarEliminar(String nombreElemento) {
        return showDialog(
            "mdi2d-delete-outline",
            "Confirmar eliminación",
            "¿Eliminar \"" + nombreElemento + "\"?\nEsta acción no se puede deshacer.",
            "Eliminar", true
        );
    }

    /** Prompts for a required motivo before an irreversible-in-spirit action
     *  (e.g. baja patrimonial) — returns empty if the user cancels or leaves
     *  it blank. Kept as a separate method from {@link #confirmarEliminar}
     *  since a baja needs a recorded reason (it's a soft-delete, not a
     *  physical one, but the reason is what makes it auditable). */
    public static Optional<String> confirmarConMotivo(String icon, String title, String message,
            String confirmLabel, boolean danger, String promptText) {
        return conCampo(icon, title, message, confirmLabel, danger, promptText, s -> !s.isBlank());
    }

    /** For what erases something that had a history (a bien registered by mistake, 10-dic-2026):
     *  the button stays off until {@code clave} (its número) is written, so a click out of habit
     *  can't do it. */
    public static boolean confirmarEscribiendo(String titulo, String mensaje, String accion, String clave) {
        return conCampo("mdi2a-alert-outline", titulo, mensaje + "\n\nPara confirmar, escribe " + clave + ":",
            accion, true, clave, s -> s.trim().equalsIgnoreCase(clave.trim())).isPresent();
    }

    private static Optional<String> conCampo(String icon, String title, String message,
            String confirmLabel, boolean danger, String promptText, java.util.function.Predicate<String> vale) {
        ButtonType btnConfirm = new ButtonType(confirmLabel, ButtonBar.ButtonData.OK_DONE);
        ButtonType btnCancel  = new ButtonType("Cancelar",   ButtonBar.ButtonData.CANCEL_CLOSE);

        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle(title);
        dialog.getDialogPane().getButtonTypes().addAll(btnConfirm, btnCancel);
        dialog.getDialogPane().setPrefWidth(420);
        dialog.getDialogPane().getStyleClass().add("confirm-pane");

        dialog.getDialogPane().getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(dialog.getDialogPane());

        FontIcon iconLbl = new FontIcon(icon);
        iconLbl.setIconSize(20);
        iconLbl.getStyleClass().add("confirm-icon-text");
        StackPane iconBadge = new StackPane(iconLbl);
        iconBadge.getStyleClass().addAll("confirm-icon-badge",
            danger ? "confirm-icon-badge-danger" : "confirm-icon-badge-default");

        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("confirm-title");
        Label msgLbl = new Label(message);
        msgLbl.getStyleClass().add("confirm-msg");
        msgLbl.setWrapText(true);
        msgLbl.setMaxWidth(290);

        VBox textBox = new VBox(5, titleLbl, msgLbl);
        textBox.setAlignment(Pos.CENTER_LEFT);
        HBox content = new HBox(16, iconBadge, textBox);
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(22, 22, 12, 22));

        TextField motivoField = new TextField();
        motivoField.setPromptText(promptText);
        motivoField.setAccessibleText(promptText);
        motivoField.getStyleClass().add("form-input");
        VBox motivoBox = new VBox(4, motivoField);
        motivoBox.setPadding(new Insets(0, 22, 20, 22));

        VBox root = new VBox(content, motivoBox);
        dialog.getDialogPane().setContent(root);
        AnimationUtils.springIn(root);

        Node confirmBtn = dialog.getDialogPane().lookupButton(btnConfirm);
        if (confirmBtn != null) {
            confirmBtn.getStyleClass().add("confirm-ok-btn");
            if (danger) confirmBtn.getStyleClass().add("confirm-ok-btn-danger");
            confirmBtn.setDisable(true);
            motivoField.textProperty().addListener((o, a, b) -> confirmBtn.setDisable(!vale.test(b)));
        }
        Node cancelBtn = dialog.getDialogPane().lookupButton(btnCancel);
        if (cancelBtn != null) cancelBtn.getStyleClass().add("confirm-cancel-btn");

        javafx.application.Platform.runLater(motivoField::requestFocus);

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && result.get() == btnConfirm && vale.test(motivoField.getText()))
            return Optional.of(motivoField.getText().trim());
        return Optional.empty();
    }

    /** {@link #confirmar(String, String)} with the button saying what it does
     *  ("Reactivar", "Juntar en uno"): "Confirmar" makes the person reread
     *  the question to know what the button will do. */
    public static boolean confirmar(String titulo, String mensaje, String accion) {
        return showDialog("mdi2h-help-circle-outline", titulo, mensaje, accion, "Cancelar", false);
    }

    /** For what can't be undone or loses work (restore, delete, discard): the
     *  button says it, in red, and Enter doesn't press it. */
    public static boolean confirmarPeligro(String titulo, String mensaje, String accion) {
        return showDialog("mdi2a-alert-outline", titulo, mensaje, accion, "Cancelar", true);
    }

    /** Two named ways out, when "Cancelar" would be ambiguous — "¿Cancelar
     *  el resguardo?" with a "Cancelar" button, or a draft that "Cancelar"
     *  threw away. True for {@code accion}; closing the window counts as
     *  {@code alternativa}. */
    public static boolean elegir(String titulo, String mensaje, String accion, String alternativa) {
        return showDialog("mdi2h-help-circle-outline", titulo, mensaje, accion, alternativa, false);
    }

    /** {@link #elegir} for an action that can't be undone. */
    public static boolean elegirPeligro(String titulo, String mensaje, String accion, String alternativa) {
        return showDialog("mdi2a-alert-outline", titulo, mensaje, accion, alternativa, true);
    }

    private static boolean showDialog(String icon, String title, String message,
            String confirmLabel, boolean danger) {
        return showDialog(icon, title, message, confirmLabel, "Cancelar", danger);
    }

    private static boolean showDialog(String icon, String title, String message,
            String confirmLabel, String cancelLabel, boolean danger) {

        ButtonType btnConfirm = new ButtonType(confirmLabel, ButtonBar.ButtonData.OK_DONE);
        ButtonType btnCancel  = new ButtonType(cancelLabel,  ButtonBar.ButtonData.CANCEL_CLOSE);

        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle(title);
        dialog.getDialogPane().getButtonTypes().addAll(btnConfirm, btnCancel);
        dialog.getDialogPane().setPrefWidth(400);
        dialog.getDialogPane().getStyleClass().add("confirm-pane");

        dialog.getDialogPane().getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(dialog.getDialogPane());

        FontIcon iconLbl = new FontIcon(icon);
        iconLbl.setIconSize(20);
        iconLbl.getStyleClass().add("confirm-icon-text");

        StackPane iconBadge = new StackPane(iconLbl);
        iconBadge.getStyleClass().addAll("confirm-icon-badge",
            danger ? "confirm-icon-badge-danger" : "confirm-icon-badge-default");

        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("confirm-title");

        Label msgLbl = new Label(message);
        msgLbl.getStyleClass().add("confirm-msg");
        msgLbl.setWrapText(true);
        msgLbl.setMaxWidth(290);

        VBox textBox = new VBox(5, titleLbl, msgLbl);
        textBox.setAlignment(Pos.CENTER_LEFT);

        HBox content = new HBox(16, iconBadge, textBox);
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(22, 22, 16, 22));

        // Wrapped, like confirmarConMotivo: the dialog stylesheet sets the content's
        // own padding to 0, and the icon ended up against the left border.
        VBox root = new VBox(content);
        dialog.getDialogPane().setContent(root);
        AnimationUtils.springIn(root);

        Node confirmBtn = dialog.getDialogPane().lookupButton(btnConfirm);
        if (confirmBtn != null) {
            confirmBtn.getStyleClass().add("confirm-ok-btn");
            if (danger) confirmBtn.getStyleClass().add("confirm-ok-btn-danger");
        }
        Node cancelBtn = dialog.getDialogPane().lookupButton(btnCancel);
        if (cancelBtn != null) cancelBtn.getStyleClass().add("confirm-cancel-btn");
        // Buttons that say what they do ("Cancelar el resguardo") are longer than
        // "Confirmar": each one as wide as its words, never cut with "…".
        for (Node n : new Node[]{confirmBtn, cancelBtn})
            if (n instanceof javafx.scene.control.Button b) {
                ButtonBar.setButtonUniformSize(b, false);
                b.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            }
        // A red action is never the one an Enter pressed out of habit triggers.
        if (danger && confirmBtn instanceof javafx.scene.control.Button b && cancelBtn instanceof javafx.scene.control.Button c) {
            b.setDefaultButton(false);
            c.setDefaultButton(true);
            dialog.setOnShown(e -> c.requestFocus());
        }

        Optional<ButtonType> result = dialog.showAndWait();
        return result.isPresent() && result.get() == btnConfirm;
    }

    /** When part of a batch didn't go through (some bienes not moved, some resguardos not made):
     *  the same window as the confirmations, with what failed listed underneath and one button,
     *  «Entendido». Before 1.0.44 these were Windows' own alert, with its yellow triangle. */
    public static void avisarConLista(String titulo, String mensaje, java.util.List<String> razones) {
        avisoConLista(titulo, mensaje, razones).showAndWait();
    }

    static Dialog<ButtonType> avisoConLista(String titulo, String mensaje, java.util.List<String> razones) {
        // The only button: a dialog with one button closes with Esc and × too (Dialog's rules),
        // and OK_DONE makes it the guinda one that Enter presses.
        ButtonType entendido = new ButtonType("Entendido", ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle(titulo);
        DialogPane pane = dialog.getDialogPane();
        pane.getButtonTypes().add(entendido);
        pane.setPrefWidth(460);
        pane.getStyleClass().add("confirm-pane");
        pane.getStylesheets().addAll(EscalaTexto.hojas());
        AccessibilityUtils.applyCurrentTextScaleClass(pane);

        FontIcon icono = new FontIcon("mdi2a-alert-outline");
        icono.setIconSize(20);
        icono.getStyleClass().add("confirm-icon-text");
        StackPane globo = new StackPane(icono);
        globo.getStyleClass().addAll("confirm-icon-badge", "confirm-icon-badge-default");

        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("confirm-title");
        lblTitulo.setWrapText(true);
        Label lblMensaje = new Label(mensaje);
        lblMensaje.getStyleClass().add("confirm-msg");
        lblMensaje.setWrapText(true);
        VBox textos = new VBox(5, lblTitulo, lblMensaje);
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox arriba = new HBox(16, globo, textos);
        arriba.setAlignment(Pos.CENTER_LEFT);

        VBox renglones = new VBox(6);
        renglones.getStyleClass().add("aviso-lista");
        for (String r : razones) {
            FontIcon punto = new FontIcon("mdi2c-close-circle-outline");
            punto.getStyleClass().add("aviso-lista-icono");
            Label l = new Label(r, punto);
            l.getStyleClass().add("aviso-lista-renglon");
            l.setWrapText(true);
            l.setGraphicTextGap(8);
            l.setMaxWidth(Double.MAX_VALUE);
            renglones.getChildren().add(l);
        }
        ScrollPane desliza = new ScrollPane(renglones);
        desliza.setFitToWidth(true);
        desliza.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        desliza.getStyleClass().add("aviso-lista-marco");
        // Up to about six reasons in sight; more scroll inside, the window never grows off the screen.
        desliza.setPrefViewportHeight(Math.min(razones.size(), 6) * 30 + 8);
        desliza.setMaxHeight(200);

        VBox raiz = new VBox(16, arriba, desliza);
        raiz.setPadding(new Insets(22, 22, 16, 22));
        if (razones.isEmpty()) raiz.getChildren().remove(desliza);
        // Wrapped, as in showDialog: the stylesheet sets the content's own padding to 0.
        VBox envoltura = new VBox(raiz);
        pane.setContent(envoltura);
        AnimationUtils.springIn(envoltura);

        if (pane.lookupButton(entendido) instanceof Button b) {
            b.getStyleClass().add("confirm-ok-btn");
            b.setDefaultButton(true);
            ButtonBar.setButtonUniformSize(b, false);
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        return dialog;
    }
}
