package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.service.ProductoService;
import com.sibim.session.Permisos;
import com.sibim.util.AppColors;
import com.sibim.util.ClavesSiacor;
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
import java.util.Objects;

/**
 * The clave SIACOR of one bien, put, corrected or taken away without opening the whole form
 * (12-dic-2026: «poder modificar el número de SIACOR»). From the ficha («Cambiar») and from the
 * right click in Bienes. If another bien already has that clave it says which one, with both series,
 * and saving passes it to this one (15-dic-2026: a clave left on two laptops). A bien of several
 * pieces has one per piece, separated by spaces or as the first and the last (16-dic-2026: the 40
 * of RMP/52 were typed three times). Patrimonio only.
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
                else show(ahora, todos, (clave, otro) -> guardar(scene, servicio, ahora, clave, otro, alCambiar));
            },
            e -> NotificacionUtil.error(scene, "No se pudo abrir: " + MensajeError.de(e)));
    }

    /** @param otro the bien that had the clave and is left without it; null if none */
    private static void guardar(Scene scene, ProductoService servicio, Producto antes, String clave, Producto otro, Runnable alCambiar) {
        String era = antes.getClaveSiacor();
        // Deshacer: the other one gets it back after this one gave it up.
        java.util.LinkedHashMap<String, String> como = new java.util.LinkedHashMap<>();
        como.put(antes.getId(), era);
        if (otro != null) como.put(otro.getId(), otro.getClaveSiacor());
        DialogUtil.runAsync(() -> servicio.pasarClaveSiacor(antes.getId(), clave, otro == null ? null : otro.getId()),
            x -> {
                if (alCambiar != null) alCambiar.run();
                NotificacionUtil.exitoConAccion(scene, aviso(antes, clave, otro), "Deshacer",
                    () -> DialogUtil.runAsync(() -> { servicio.volverClavesSiacor(como); return null; },
                        y -> {
                            if (alCambiar != null) alCambiar.run();
                            NotificacionUtil.info(scene, "Se deshizo: " + aviso(antes, era));
                        },
                        ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + MensajeError.de(ex))));
            },
            ex -> NotificacionUtil.error(scene, "No se guardó la clave: " + MensajeError.de(ex)));
    }

    static String aviso(Producto p, String clave, Producto otro) {
        return otro == null ? aviso(p, clave) : aviso(p, clave) + " (" + otro.getCodigo() + " quedó sin ella)";
    }

    static String aviso(Producto p, String clave) {
        return clave == null || clave.isBlank() ? p.getCodigo() + " quedó sin clave SIACOR"
            : (ClavesSiacor.cuantas(clave) > 1 ? "Claves SIACOR de " : "Clave SIACOR de ") + p.getCodigo() + ": " + ClavesSiacor.resumen(clave);
    }

    /** As SIACOR writes it: in capitals, each clave once and separated by a space; null when nothing is left. */
    static String limpia(String escrita) {
        return ClavesSiacor.texto(escrita);
    }

    /** The bien that already has one of the claves of {@code clave}, other than {@code p}; null if none. */
    static Producto quienLaTiene(String clave, Producto p, List<Producto> todos) {
        if (limpia(clave) == null) return null;
        return todos.stream().filter(x -> !x.getId().equals(p.getId()) && !x.isDadoDeBaja()
                && ClavesSiacor.enComun(clave, x.getClaveSiacor()) != null)
            .findFirst().orElse(null);
    }

    /** Under the field when there is more than one: «40 claves: 5110130109I a 5110130148I». */
    static String cuantasTexto(String escrita) {
        int n = ClavesSiacor.cuantas(escrita);
        return n < 2 ? "" : n + " claves: " + ClavesSiacor.resumen(escrita).replaceAll(" \\(\\d+ claves\\)$", "");
    }

    /** «TES/05 · LAPTOP… · serie AB12CD3 · Tesorería Municipal»: what tells two equal bienes apart. */
    static String quien(Producto x) {
        String n = x.getNombre() == null ? "" : x.getNombre().length() > 40 ? x.getNombre().substring(0, 40).trim() + "…" : x.getNombre();
        return x.getCodigo() + (n.isEmpty() ? "" : " · " + n)
            + (FichaSecciones.hay(x.getNumeroSerie()) ? " · serie " + x.getNumeroSerie().trim() : " · sin serie")
            + (FichaSecciones.hay(x.getArea()) ? " · " + x.getArea() : "");
    }

    /** What the window says when the clave is another's: both bienes, to compare them. */
    static String repetidaTexto(Producto otro, Producto p) {
        return repetidaTexto(otro, p, null);
    }

    /** @param clave the one they share when this one has several; null to say «Esa clave» */
    static String repetidaTexto(Producto otro, Producto p, String clave) {
        return (clave == null ? "Esa clave" : "La clave " + clave) + " ya la tiene " + quien(otro) + ".\nEste bien: " + quien(p) + ".\n"
            + "Una clave SIACOR es de un solo bien: si es de este, «Pasársela a este» se la quita a " + otro.getCodigo()
            + ". Si no, revisa la serie en el listado de SIACOR.";
    }

    /** @param guardar receives the clave as it is saved (null: the bien is left without it) and the
     *                 bien that had it and gives it up (null if none) */
    static void show(Producto p, List<Producto> todos, java.util.function.BiConsumer<String, Producto> guardar) {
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
        campo.setTooltip(new Tooltip("Varias piezas: sepáralas con un espacio, o escribe la primera y la última "
            + "(5110130109I a 5110130148I)"));
        campo.getStyleClass().add("form-input");
        campo.setAccessibleText("Clave SIACOR");
        Label ayuda = new Label("El número del bien en SIACOR, el sistema de contabilidad. No cambia su número de inventario."
            + " Si son varias piezas con su clave cada una (sillas de un lote), sepáralas con un espacio "
            + "o escribe la primera y la última: 5110130109I a 5110130148I."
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
        repetida.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2a-alert-outline"));
        Label varias = new Label();
        varias.setId("clavesVarias");
        varias.getStyleClass().addAll("field-hint", "muted-sm");
        varias.setGraphic(new org.kordamp.ikonli.javafx.FontIcon("mdi2f-format-list-numbered"));
        varias.setWrapText(true);
        varias.setMinHeight(Region.USE_PREF_SIZE);

        VBox cuerpo = new VBox(6, DialogUtil.fieldLabel("Clave SIACOR"), campo, varias, repetida, ayuda);
        cuerpo.setPadding(new Insets(6, 22, 16, 22));
        dialog.getDialogPane().setContent(new VBox(10, header, cuerpo));

        Button btn = (Button) dialog.getDialogPane().lookupButton(ok);
        btn.getStyleClass().add("dialog-ok-btn");
        btn.setDisable(true);
        // Also on opening: a bien that already shares its clave says so before anything is typed.
        java.util.function.Consumer<String> revisar = t -> {
            btn.setDisable(Objects.equals(limpia(t), limpia(p.getClaveSiacor())));
            Producto otro = quienLaTiene(t, p, todos);
            String varias0 = cuantasTexto(t);
            varias.setText(varias0);
            varias.setVisible(!varias0.isEmpty());
            varias.setManaged(!varias0.isEmpty());
            repetida.setText(otro == null ? "" : repetidaTexto(otro, p,
                ClavesSiacor.cuantas(t) > 1 ? ClavesSiacor.enComun(t, otro.getClaveSiacor()) : null));
            repetida.setVisible(otro != null);
            repetida.setManaged(otro != null);
            btn.setText(otro == null ? "Guardar" : "Pasársela a este");
            var escena = dialog.getDialogPane().getScene();
            if (escena != null && escena.getWindow() != null) escena.getWindow().sizeToScene();
        };
        revisar.accept(campo.getText());
        campo.textProperty().addListener((o, a, b) -> revisar.accept(b));
        javafx.application.Platform.runLater(() -> { campo.requestFocus(); campo.selectAll(); });
        dialog.showAndWait().filter(b -> b == ok)
            .ifPresent(b -> guardar.accept(limpia(campo.getText()), quienLaTiene(campo.getText(), p, todos)));
    }
}
