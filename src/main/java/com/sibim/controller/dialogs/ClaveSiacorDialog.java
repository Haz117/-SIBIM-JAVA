package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.service.ProductoService;
import com.sibim.session.Permisos;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.MensajeError;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The clave SIACOR of one bien, put, corrected or taken away without opening the whole form
 * (12-dic-2026: «poder modificar el número de SIACOR»). From the ficha («Cambiar») and from the
 * right click in Bienes. If another bien already has that clave it says which one. Patrimonio only.
 */
public final class ClaveSiacorDialog {

    private ClaveSiacorDialog() {}

    /** @param alCambiar run when it was saved, and again if it is undone; or null */
    public static void abrir(Scene scene, Producto p, Runnable alCambiar) {
        if (p == null || !Permisos.editaFichaCompleta()) return;
        ProductoService servicio = new ProductoService();
        DialogUtil.runAsyncWithProgress(scene, "Abriendo la clave SIACOR…",
            servicio::getAll,
            todos -> {
                Producto ahora = todos.stream().filter(x -> x.getId().equals(p.getId())).findFirst().orElse(null);
                if (ahora == null) NotificacionUtil.advertencia(scene, "Ese bien ya no está en el inventario");
                else show(ahora, todos, clave -> guardar(scene, servicio, ahora, clave, alCambiar));
            },
            e -> NotificacionUtil.error(scene, "No se pudo abrir: " + MensajeError.de(e)));
    }

    private static void guardar(Scene scene, ProductoService servicio, Producto antes, String clave, Runnable alCambiar) {
        String era = antes.getClaveSiacor();
        DialogUtil.runAsync(() -> servicio.cambiarClaveSiacor(antes.getId(), clave),
            x -> {
                if (alCambiar != null) alCambiar.run();
                NotificacionUtil.exitoConAccion(scene, aviso(antes, clave), "Deshacer",
                    () -> DialogUtil.runAsync(() -> servicio.cambiarClaveSiacor(antes.getId(), era),
                        y -> {
                            if (alCambiar != null) alCambiar.run();
                            NotificacionUtil.info(scene, "Se deshizo: " + aviso(antes, era));
                        },
                        ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + MensajeError.de(ex))));
            },
            ex -> NotificacionUtil.error(scene, "No se guardó la clave: " + MensajeError.de(ex)));
    }

    static String aviso(Producto p, String clave) {
        return clave == null || clave.isBlank() ? p.getCodigo() + " quedó sin clave SIACOR"
            : "Clave SIACOR de " + p.getCodigo() + ": " + clave;
    }

    /** As SIACOR writes it: in capitals and without spaces; null when nothing is left. */
    static String limpia(String escrita) {
        String s = escrita == null ? "" : escrita.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        return s.isEmpty() ? null : s;
    }

    /** The bien that already has {@code clave}, other than {@code p}; null if none. */
    static Producto quienLaTiene(String clave, Producto p, List<Producto> todos) {
        String buscada = limpia(clave);
        if (buscada == null) return null;
        return todos.stream().filter(x -> !x.getId().equals(p.getId()) && buscada.equals(limpia(x.getClaveSiacor())))
            .findFirst().orElse(null);
    }

    /** @param guardar receives the clave as it is saved (null: the bien is left without it) */
    static void show(Producto p, List<Producto> todos, Consumer<String> guardar) {
        boolean tiene = FichaSecciones.hay(p.getClaveSiacor());
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Clave SIACOR");
        ButtonType ok = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(480);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2p-pound", tiene ? "Cambiar la clave SIACOR" : "Poner la clave SIACOR",
            p.getCodigo() + " · " + p.getNombre(), AppColors.PRIMARY, AppColors.PRIMARY_D);

        TextField campo = new TextField(tiene ? p.getClaveSiacor().trim() : "");
        campo.setId("claveSiacor");
        campo.setPromptText("Ej. 5110010049I");
        campo.getStyleClass().add("form-input");
        campo.setAccessibleText("Clave SIACOR");
        Label ayuda = new Label("El número del bien en SIACOR, el sistema de contabilidad. No cambia su número de inventario."
            + (tiene ? " Si lo dejas vacío, el bien se queda sin clave." : ""));
        ayuda.getStyleClass().addAll("field-hint", "muted-sm");
        ayuda.setWrapText(true);
        ayuda.setMinHeight(Region.USE_PREF_SIZE);
        Label repetida = new Label();
        repetida.setId("claveRepetida");
        repetida.getStyleClass().addAll("field-hint", "field-hint-warn");
        repetida.setWrapText(true);
        repetida.setMinHeight(Region.USE_PREF_SIZE);
        repetida.setVisible(false);
        repetida.setManaged(false);

        VBox cuerpo = new VBox(6, DialogUtil.fieldLabel("Clave SIACOR"), campo, repetida, ayuda);
        cuerpo.setPadding(new Insets(6, 22, 16, 22));
        dialog.getDialogPane().setContent(new VBox(10, header, cuerpo));

        Button btn = (Button) dialog.getDialogPane().lookupButton(ok);
        btn.getStyleClass().add("dialog-ok-btn");
        btn.setDisable(true);
        campo.textProperty().addListener((o, a, b) -> {
            btn.setDisable(Objects.equals(limpia(b), limpia(p.getClaveSiacor())));
            Producto otro = quienLaTiene(b, p, todos);
            repetida.setText(otro == null ? "" : "Esa clave ya la tiene " + otro.getCodigo() + " · " + otro.getNombre()
                + ". Revisa cuál de los dos es; si la guardas, quedan los dos con la misma.");
            repetida.setVisible(otro != null);
            repetida.setManaged(otro != null);
        });
        javafx.application.Platform.runLater(() -> { campo.requestFocus(); campo.selectAll(); });
        dialog.showAndWait().filter(b -> b == ok).ifPresent(b -> guardar.accept(limpia(campo.getText())));
    }
}
