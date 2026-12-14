package com.sibim.controller.dialogs;

import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.repository.ConexionCompartidaRepository;
import com.sibim.repository.UsuarioRepository;
import com.sibim.service.ConexionCompartida;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.MensajeError;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Configuración › Conexión de esta PC › «Guardarla para las demás…» (14-dic-2026): Patrimonio's
 * connection is kept encrypted with the password of each administrator account, so the PCs where
 * they sign in get it without a USB (ConexionCompartida). The passwords are asked here because
 * SIBIM only keeps their hash, and the hash can't open anything.
 */
final class GuardarConexionDialog {

    private GuardarConexionDialog() {}

    private record Datos(List<Usuario> cuentas, Map<String, LocalDateTime> guardadas) {}

    /** @param conexion Patrimonio's connection, already checked
     *  @param alGuardar runs in the background once at least one account has it */
    static void mostrar(Scene scene, String conexion, Runnable alGuardar) {
        DialogUtil.runAsync(
            () -> new Datos(new UsuarioRepository().findAll().stream()
                    .filter(u -> u.getRol() == Rol.ADMIN && u.isActivo()).toList(),
                new ConexionCompartidaRepository().guardadas()),
            d -> pedir(scene, conexion, d, alGuardar),
            e -> NotificacionUtil.error(scene, "No se pudieron leer las cuentas. " + MensajeError.de(e)));
    }

    private static void pedir(Scene scene, String conexion, Datos d, Runnable alGuardar) {
        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Conexión para las PCs de Patrimonio");
        dialog.getDialogPane().getButtonTypes().addAll(guardar, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(460);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        DialogUtil.applyOwner(dialog);

        Map<Usuario, PasswordField> campos = new LinkedHashMap<>();
        VBox form = new VBox(10);
        form.setPadding(new Insets(18, 22, 20, 22));
        Label que = new Label("Escribe la contraseña de cada cuenta. Al entrar con ella en otra PC de Patrimonio, "
            + "SIBIM le pone la conexión, sin USB. La que dejes vacía se queda como está.");
        que.setWrapText(true);
        que.getStyleClass().add("muted-sm");
        form.getChildren().add(que);
        for (Usuario u : d.cuentas()) {
            PasswordField f = new PasswordField();
            f.getStyleClass().add("form-input");
            f.setPromptText("Contraseña de " + u.getUsername());
            LocalDateTime cuando = d.guardadas().get(u.getId());
            Label estado = new Label(cuando == null ? "Todavía no la tiene"
                : "Ya la tiene, desde el " + cuando.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            estado.getStyleClass().add("muted-sm");
            form.getChildren().addAll(DialogUtil.fieldLabel(u.getUsername()), f, estado);
            campos.put(u, f);
        }
        dialog.getDialogPane().setContent(new VBox(DialogUtil.gradientHeader("mdi2l-lan-connect",
            "Conexión para las PCs de Patrimonio", "Se guarda cifrada: solo la abre la contraseña de cada cuenta",
            AppColors.PRIMARY_D, AppColors.INDIGO), form));
        var boton = dialog.getDialogPane().lookupButton(guardar);
        boton.getStyleClass().add("dialog-ok-btn");
        Runnable revisar = () -> boton.setDisable(campos.values().stream().allMatch(f -> f.getText().isEmpty()));
        campos.values().forEach(f -> f.textProperty().addListener((o, a, b) -> revisar.run()));
        revisar.run();

        if (dialog.showAndWait().orElse(ButtonType.CANCEL) != guardar) return;
        Map<Usuario, String> escritas = new LinkedHashMap<>();
        campos.forEach((u, f) -> { if (!f.getText().isEmpty()) escritas.put(u, f.getText()); });
        DialogUtil.runAsyncWithProgress(scene, "Guardando la conexión…",
            () -> {
                List<String> hechas = new ArrayList<>(), no = new ArrayList<>();
                for (var e : escritas.entrySet()) {
                    String falla = guardarUna(e.getKey(), e.getValue(), conexion);
                    if (falla == null) hechas.add(e.getKey().getUsername());
                    else no.add(e.getKey().getUsername() + ": " + falla);
                }
                if (!hechas.isEmpty() && alGuardar != null) alGuardar.run();
                return new Resultado(hechas, no);
            },
            r -> avisar(scene, r),
            e -> NotificacionUtil.error(scene, "No se guardó la conexión. " + MensajeError.de(e)));
    }

    /** Null when it was kept; otherwise why not. */
    static String guardarUna(Usuario cuenta, String contrasena, String conexion) throws java.sql.SQLException {
        if (cuenta.getPasswordHash() == null || !at.favre.lib.crypto.bcrypt.BCrypt.verifyer()
                .verify(contrasena.toCharArray(), cuenta.getPasswordHash()).verified)
            return "esa no es su contraseña.";
        String no = ConexionCompartida.porQueNoSirve(contrasena, cuenta.getUsername());
        if (no != null) return "su contraseña " + no + ". Cámbiala primero y vuelve a guardar la conexión.";
        ConexionCompartida.guardar(cuenta, contrasena, conexion);
        return null;
    }

    private record Resultado(List<String> hechas, List<String> no) {}

    private static void avisar(Scene scene, Resultado r) {
        String hechas = String.join(" y ", r.hechas());
        if (r.no().isEmpty()) {
            NotificacionUtil.exito(scene, "Conexión guardada para " + hechas + ". En las demás PCs de Patrimonio solo hay que entrar.");
            return;
        }
        NotificacionUtil.importante(r.hechas().isEmpty() ? "No se guardó la conexión" : "Falta una cuenta",
            (r.hechas().isEmpty() ? "" : "Se guardó para " + hechas + ".\n\n")
                + String.join("\n\n", r.no()));
    }
}
