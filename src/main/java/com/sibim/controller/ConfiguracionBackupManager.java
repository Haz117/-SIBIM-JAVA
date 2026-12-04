package com.sibim.controller;

import com.sibim.MainApp;
import com.sibim.db.DatabaseConfig;
import com.sibim.service.BackupEncryption;
import com.sibim.service.BackupService;
import com.sibim.session.SessionManager;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import javafx.animation.PauseTransition;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.event.ActionEvent;
import javafx.util.Duration;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Optional;

/** Backup creation and restore logic — extracted from ConfiguracionController. */
class ConfiguracionBackupManager {

    private final BackupService backupService;
    private final VBox backupSection;

    ConfiguracionBackupManager(BackupService backupService, VBox backupSection) {
        this.backupService = backupService;
        this.backupSection = backupSection;
    }

    void onGenerarRespaldo() {
        if (DatabaseConfig.isOfflineMode() || DatabaseConfig.isDemoMode()) {
            NotificacionUtil.advertencia(scene(),
                "La copia de seguridad solo está disponible con la base de datos principal conectada.");
            return;
        }

        if (!ConfirmacionUtil.confirmar("Información sensible en el respaldo",
                "El archivo generado contendrá todos los datos del sistema: bienes, movimientos, "
                + "usuarios y auditoría.\n\nSe cifrará con la contraseña que definas a continuación — "
                + "sin ella, el respaldo no podrá restaurarse. ¿Continuar?", "Crear el respaldo"))
            return;

        Optional<char[]> passwordOpt = promptBackupPassword(true);
        if (passwordOpt.isEmpty()) return;
        char[] password = passwordOpt.get();

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Guardar respaldo de la base de datos");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JSON", "*.json"));
        chooser.setInitialFileName("sibim_backup_"
            + LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) + ".json");
        File destino = chooser.showSaveDialog(MainApp.getPrimaryStage());
        if (destino == null) { Arrays.fill(password, '\0'); return; }

        DialogUtil.runAsyncWithProgress(scene(), "Generando respaldo…",
            () -> { backupService.backup(destino, password); return destino; },
            file -> { Arrays.fill(password, '\0');
                NotificacionUtil.exito(scene(), "Respaldo generado: " + file.getName()); },
            e -> { Arrays.fill(password, '\0');
                NotificacionUtil.error(scene(),
                    e instanceof SQLException ? e.getMessage() : "No se pudo generar el respaldo"); }
        );
    }

    void onRestaurar() {
        if (DatabaseConfig.isOfflineMode() || DatabaseConfig.isDemoMode()) {
            NotificacionUtil.advertencia(scene(),
                "La restauración solo está disponible con la base de datos principal conectada.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Restaurar desde un archivo de respaldo");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Respaldo de SIBIM (*.json)", "*.json"));
        // The daily ones of this PC are where it looks first.
        File automaticos = com.sibim.service.RespaldoAutomatico.carpeta().toFile();
        if (automaticos.isDirectory()) chooser.setInitialDirectory(automaticos);
        File origen = chooser.showOpenDialog(MainApp.getPrimaryStage());
        if (origen == null) return;

        // The password first, to say what the backup holds before asking to replace everything.
        Optional<char[]> passwordOpt = promptBackupPassword(false);
        if (passwordOpt.isEmpty()) return;
        char[] password = passwordOpt.get();

        DialogUtil.runAsyncWithProgress(scene(), "Abriendo el respaldo…",
            () -> new BackupService.Contenido[]{ backupService.contenido(origen, password), backupService.actual() },
            c -> confirmarYRestaurar(origen, password, c[0], c[1]),
            e -> {
                Arrays.fill(password, '\0');
                NotificacionUtil.error(scene(), mensajeDe(e, "No se pudo abrir el respaldo"));
            });
    }

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm");

    /** Says what the backup has against what there is now; before replacing, a copy of what there
     *  is now goes, with the same password, next to the daily backups: the way back if the file
     *  was the wrong one («esta acción no se puede deshacer» was all there was). */
    private void confirmarYRestaurar(File origen, char[] password, BackupService.Contenido respaldo, BackupService.Contenido hoy) {
        String deCuando = respaldo.exportadoEn() != null ? "del " + respaldo.exportadoEn().format(FECHA_HORA) : "sin fecha";
        if (!ConfirmacionUtil.confirmarPeligro("Restaurar base de datos",
                "El respaldo «" + origen.getName() + "» es " + deCuando + " y tiene " + cuenta(respaldo) + ".\n"
                + "Hoy hay " + cuenta(hoy) + ".\n\n"
                + "Se reemplaza todo con el respaldo: lo que se hizo después se pierde, en todas las computadoras. "
                + "Antes, SIBIM guarda una copia de lo de hoy (con esta misma contraseña) en:\n"
                + com.sibim.service.RespaldoAutomatico.carpeta() + "\n\n¿Restaurar?", "Restaurar y reemplazar")) {
            Arrays.fill(password, '\0');
            return;
        }
        File copia = com.sibim.service.RespaldoAutomatico.carpeta().resolve("antes-de-restaurar-"
            + java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".json").toFile();
        DialogUtil.runAsyncWithProgress(scene(), "Guardando una copia de lo de hoy y restaurando…",
            () -> {
                try {
                    java.nio.file.Files.createDirectories(copia.toPath().getParent());
                    // Without the copy, nothing is replaced.
                    backupService.backup(copia, password);
                    backupService.restore(origen, password);
                    return null;
                } finally {
                    Arrays.fill(password, '\0');
                }
            },
            v -> {
                NotificacionUtil.restauracionCompletada(scene(), origen.getName());
                NotificacionUtil.info(scene(), "Lo de antes quedó en " + copia.getName());
                PauseTransition delay =
                    new PauseTransition(Duration.seconds(2));
                delay.setOnFinished(e -> {
                    SessionManager.logout();
                    try { MainApp.showLogin(); }
                    catch (Exception ex) { /* toast ya mostrado — usuario reiniciará manualmente */ }
                });
                delay.play();
            },
            e -> NotificacionUtil.error(scene(), mensajeDe(e, "No se pudo restaurar el respaldo; la base quedó como estaba"))
        );
    }

    static String cuenta(BackupService.Contenido c) {
        return com.sibim.util.FormatUtils.miles(c.bienes()) + " bienes, "
            + com.sibim.util.FormatUtils.miles(c.resguardos()) + " resguardos y "
            + com.sibim.util.FormatUtils.miles(c.movimientos()) + " movimientos";
    }

    private static String mensajeDe(Throwable e, String otro) {
        return e instanceof BackupEncryption.WrongPasswordException ? "Contraseña incorrecta para este respaldo"
            : e instanceof SQLException || e instanceof java.io.IOException ? e.getMessage() : otro;
    }

    private javafx.scene.Scene scene() {
        return backupSection != null ? backupSection.getScene() : null;
    }

    /** Turns this PC's daily encrypted backup on or off (see RespaldoAutomatico). */
    void onRespaldoAutomatico() {
        if (!com.sibim.service.RespaldoAutomatico.soportado()) {
            NotificacionUtil.advertencia(scene(), "El respaldo automático solo está disponible en Windows");
            return;
        }
        String carpeta = com.sibim.service.RespaldoAutomatico.carpeta().toString();
        if (com.sibim.service.RespaldoAutomatico.activado()) {
            File ultimo = com.sibim.service.RespaldoAutomatico.ultimo();
            if (!ConfirmacionUtil.elegir("Respaldo automático activo",
                    "Esta computadora guarda un respaldo cifrado cada día en:\n" + carpeta
                    + "\n\nÚltimo: " + (ultimo != null ? ultimo.getName() : "todavía ninguno")
                    + "\n\n¿Quieres DESACTIVARLO? (los respaldos ya hechos se conservan)", "Desactivar", "Dejarlo activo")) return;
            try {
                com.sibim.service.RespaldoAutomatico.desactivar();
                NotificacionUtil.info(scene(), "Respaldo automático desactivado");
            } catch (java.io.IOException e) {
                NotificacionUtil.error(scene(), "No se pudo desactivar: " + com.sibim.util.MensajeError.de(e));
            }
            return;
        }
        if (!ConfirmacionUtil.confirmar("Activar respaldo automático",
                "Cada día, con una sesión de administrador abierta en esta computadora, SIBIM guardará un "
                + "respaldo cifrado en:\n" + carpeta + "\n\nSe conservan los últimos 30. A continuación define la "
                + "contraseña con la que se cifran: la necesitarás para restaurar, así que anótala en un lugar "
                + "seguro. Copia esa carpeta de vez en cuando a una memoria o a otro equipo.", "Activar")) return;
        Optional<char[]> passwordOpt = promptBackupPassword(true);
        if (passwordOpt.isEmpty()) return;
        char[] password = passwordOpt.get();
        try {
            com.sibim.service.RespaldoAutomatico.activar(password);
        } catch (java.io.IOException e) {
            NotificacionUtil.error(scene(), "No se pudo activar: " + com.sibim.util.MensajeError.de(e));
            return;
        } finally {
            Arrays.fill(password, '\0');
        }
        DialogUtil.runAsyncWithProgress(scene(), "Haciendo el primer respaldo…",
            () -> { com.sibim.service.RespaldoAutomatico.ejecutarSiToca(LocalDate.now());
                    return com.sibim.service.RespaldoAutomatico.ultimo(); },
            archivo -> NotificacionUtil.exito(scene(), archivo != null
                ? "Respaldo automático activado. Primer respaldo: " + archivo.getName()
                : "Respaldo automático activado; el primero se hará en la próxima hora"),
            e -> NotificacionUtil.error(scene(), "Activado, pero el primer respaldo falló: " + com.sibim.util.MensajeError.de(e)));
    }

    private Optional<char[]> promptBackupPassword(boolean confirmar) {
        Dialog<ButtonType> dialog = new Dialog<>();
        if (MainApp.getPrimaryStage() != null) dialog.initOwner(MainApp.getPrimaryStage());
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.getDialogPane().setPrefWidth(440);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        HBox header = DialogUtil.gradientHeader("mdi2l-lock-outline",
            confirmar ? "Cifrar respaldo" : "Descifrar respaldo",
            confirmar ? "Esta contraseña será necesaria para restaurar el respaldo"
                      : "Ingresa la contraseña usada al generar este respaldo",
            AppColors.PRIMARY_D, AppColors.PURPLE);

        PasswordField fPass = new PasswordField();
        fPass.setPromptText(confirmar ? "Contraseña (mínimo 8 caracteres)" : "Contraseña del respaldo");
        fPass.getStyleClass().add("form-input");

        PasswordField fConfirmar = new PasswordField();
        fConfirmar.setPromptText("Confirmar contraseña");
        fConfirmar.getStyleClass().add("form-input");

        Label errorLbl = new Label();
        errorLbl.getStyleClass().add("field-error-label");
        errorLbl.setVisible(false);
        errorLbl.setManaged(false);
        errorLbl.setWrapText(true);

        VBox form = new VBox(10, DialogUtil.fieldLabel("Contraseña *"), fPass);
        if (confirmar) form.getChildren().addAll(DialogUtil.fieldLabel("Confirmar contraseña *"), fConfirmar);
        form.getChildren().add(errorLbl);
        form.setPadding(new Insets(18, 22, 20, 22));
        dialog.getDialogPane().setContent(new VBox(header, form));

        ButtonType btnOk = new ButtonType(confirmar ? "Cifrar y guardar" : "Abrir el respaldo", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(btnOk, ButtonType.CANCEL);
        Node okBtn = dialog.getDialogPane().lookupButton(btnOk);
        DialogUtil.styleButton(dialog.getDialogPane(), btnOk, AppColors.PRIMARY_D);

        Runnable hideError = () -> { errorLbl.setVisible(false); errorLbl.setManaged(false); };
        fPass.textProperty().addListener((o, a, b) -> hideError.run());
        fConfirmar.textProperty().addListener((o, a, b) -> hideError.run());

        okBtn.addEventFilter(ActionEvent.ACTION, event -> {
            if (confirmar && fPass.getText().length() < 8) {
                event.consume();
                errorLbl.setText("La contraseña debe tener al menos 8 caracteres");
                errorLbl.setVisible(true); errorLbl.setManaged(true);
                AnimationUtils.shake(fPass);
            } else if (confirmar && !fPass.getText().equals(fConfirmar.getText())) {
                event.consume();
                errorLbl.setText("Las contraseñas no coinciden");
                errorLbl.setVisible(true); errorLbl.setManaged(true);
                AnimationUtils.shake(fConfirmar);
            } else if (fPass.getText().isEmpty()) {
                event.consume();
                errorLbl.setText("La contraseña no puede estar vacía");
                errorLbl.setVisible(true); errorLbl.setManaged(true);
                AnimationUtils.shake(fPass);
            }
        });

        javafx.application.Platform.runLater(fPass::requestFocus);

        Optional<ButtonType> result = dialog.showAndWait();
        return (result.isPresent() && result.get() == btnOk)
            ? Optional.of(fPass.getText().toCharArray())
            : Optional.empty();
    }
}
