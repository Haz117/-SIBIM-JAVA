package com.sibim.controller.dialogs;

import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

/** The reminder for one or several áreas (see {@link com.sibim.service.MensajeAvance}), ready to
 *  be read, corrected and copied: it is pasted in WhatsApp or in a mail. SIBIM sends nothing. */
public final class MensajeAreasDialog {

    private MensajeAreasDialog() {}

    public static void show(Scene escena, String para, String mensaje) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Mensaje para " + para);
        ButtonType copiar = new ButtonType("Copiar mensaje", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(copiar, ButtonType.CANCEL);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2w-whatsapp", "Mensaje para " + para,
            "Léelo, cámbiale lo que quieras y cópialo: luego lo pegas en WhatsApp o en un correo",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        TextArea texto = new TextArea(mensaje);
        texto.setId("mensajeAreas");
        texto.setWrapText(true);
        texto.setPrefRowCount(15);
        texto.getStyleClass().add("form-input");
        texto.setAccessibleText("Mensaje para " + para);
        VBox.setVgrow(texto, Priority.ALWAYS);
        Label nota = new Label("En WhatsApp, lo que va *entre asteriscos* se ve en negritas. La contraseña no va en el mensaje.");
        nota.getStyleClass().add("muted-sm");
        nota.setWrapText(true);
        nota.setMinHeight(Region.USE_PREF_SIZE);
        VBox cuerpo = new VBox(10, texto, nota);
        cuerpo.setPadding(new Insets(16, 24, 12, 24));
        VBox.setVgrow(cuerpo, Priority.ALWAYS);
        dialog.getDialogPane().setContent(new VBox(header, cuerpo));
        dialog.getDialogPane().setPrefWidth(600);
        dialog.setResizable(true);

        Button b = (Button) dialog.getDialogPane().lookupButton(copiar);
        b.getStyleClass().add("btn-primary");
        FontIcon icono = new FontIcon("mdi2c-content-copy");
        icono.getStyleClass().add("avance-aviso-boton-icono");
        b.setGraphic(icono);
        b.disableProperty().bind(texto.textProperty().isEmpty());
        dialog.setOnShown(e -> { texto.positionCaret(0); texto.setScrollTop(0); b.requestFocus(); });
        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != copiar) return;
        ClipboardContent c = new ClipboardContent();
        c.putString(texto.getText());
        Clipboard.getSystemClipboard().setContent(c);
        NotificacionUtil.exito(escena, "Mensaje copiado: pégalo en WhatsApp o en un correo");
    }
}
