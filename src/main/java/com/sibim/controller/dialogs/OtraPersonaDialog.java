package com.sibim.controller.dialogs;

import com.sibim.service.CalidadDatosService;
import com.sibim.service.ResguardoService.Resguardante;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * «Corregir nombre» with a name that is somebody else's: it is asked whether they are the same
 * person before joining them, with the way to give the bienes to another person one button away.
 * On 27-nov-2026 nothing asked, and three people of one área became one.
 */
public final class OtraPersonaDialog {

    public enum Respuesta { PASAR, ES_LA_MISMA, REGRESAR, CERRAR }

    private OtraPersonaDialog() {}

    /** @param esa whoever already has that name in the inventory; null when nobody does */
    public static Respuesta preguntar(Resguardante persona, String nuevo, Resguardante esa) {
        String otra = esa != null ? esa.nombre() : nuevo;
        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.setTitle("¿Es la misma persona?");
        ButtonType pasar = new ButtonType("Es otra persona: pasarle los bienes", ButtonBar.ButtonData.OK_DONE);
        ButtonType misma = new ButtonType(esa != null ? "Es la misma: juntar" : "Es la misma persona", ButtonBar.ButtonData.OTHER);
        ButtonType regresar = new ButtonType("Regresar", ButtonBar.ButtonData.BACK_PREVIOUS);
        dlg.getDialogPane().getButtonTypes().addAll(pasar, misma, regresar);
        DialogUtil.applyOwner(dlg);
        DialogUtil.applyStylesheet(dlg.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2a-account-question-outline", "¿Es la misma persona?",
            persona.nombre() + "  →  " + otra, AppColors.PRIMARY, AppColors.PRIMARY_D);

        VBox textos = new VBox(10, texto(que(persona, nuevo, esa)), texto("Si los bienes los tiene ahora otra persona, pásaselos: los resguardos de "
            + persona.nombre() + " se cancelan como se firmaron y se hace uno nuevo a nombre de " + otra + " para que lo firme."));
        textos.setPadding(new Insets(16, 24, 10, 24));
        dlg.getDialogPane().setContent(new VBox(header, textos));
        dlg.getDialogPane().setPrefWidth(640);
        dlg.getDialogPane().lookupButton(pasar).getStyleClass().add("dialog-ok-btn");
        for (ButtonType t : dlg.getDialogPane().getButtonTypes()) {
            Node n = dlg.getDialogPane().lookupButton(t);
            if (!(n instanceof Button b)) continue;
            ButtonBar.setButtonUniformSize(b, false);
            b.setMinWidth(Region.USE_PREF_SIZE);
            // Joining two people can't be told apart later: an Enter out of habit doesn't do it.
            if (t == misma) b.setDefaultButton(false);
        }
        ButtonType r = dlg.showAndWait().orElse(null);
        return r == pasar ? Respuesta.PASAR : r == misma ? Respuesta.ES_LA_MISMA : r == regresar ? Respuesta.REGRESAR : Respuesta.CERRAR;
    }

    /** What goes on if it is joined, in numbers. */
    static String que(Resguardante persona, String nuevo, Resguardante esa) {
        int suyos = CalidadDatosService.bienesDe(persona);
        long vigentes = persona.resguardos().stream().filter(com.sibim.model.Resguardo::isActivo).count();
        String loSuyo = FormatUtils.plural(suyos, "bien", "bienes")
            + (vigentes > 0 ? " y " + FormatUtils.plural((int) vigentes, "resguardo vigente", "resguardos vigentes") : "");
        if (esa == null)
            return "«" + nuevo + "» no se parece a «" + persona.nombre() + "». Corregir nombre es para arreglar cómo está escrito el nombre "
                + "de la misma persona: sus " + loSuyo + " van a decir el nombre nuevo, aunque los haya firmado el otro.";
        return "«" + esa.nombre() + "» ya está en el inventario, con " + FormatUtils.plural(CalidadDatosService.bienesDe(esa), "bien", "bienes")
            + ". Si las juntas, " + (suyos == 1 ? "el bien" : "los " + loSuyo) + " de «" + persona.nombre()
            + "» quedan revueltos con los suyos, y los resguardos dirían su nombre aunque los haya firmado la otra persona.";
    }

    private static Label texto(String t) {
        Label l = new Label(t);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.getStyleClass().add("muted-sm");
        return l;
    }
}
