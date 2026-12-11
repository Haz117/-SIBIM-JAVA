package com.sibim.controller.dialogs;

import com.sibim.db.ConexionDelEquipo;
import com.sibim.db.ConexionDelEquipo.Tipo;
import com.sibim.db.DatabaseConfig;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Configuración › «Conexión de esta PC» (administrators only).
 *
 * 11-dic-2026: the installer carries the áreas' connection (sibim_areas); a Patrimonio PC gets
 * sibim_app by choosing the file carried on a USB (packaging/conexion-patrimonio.env), the same
 * after its password is changed. No PowerShell at the PC: before, it was
 * configurar-sibim.ps1 -Archivo.
 */
public final class ConexionEquipoDialog {

    private static final Logger log = LoggerFactory.getLogger(ConexionEquipoDialog.class);

    private ConexionEquipoDialog() {}

    public static void show(Scene scene) {
        Tipo tipo = ConexionDelEquipo.actual();
        Path propio = DatabaseConfig.archivoPropio();
        Path delInstalador = DatabaseConfig.archivoDelInstalador();
        boolean puedeVolver = tipo == Tipo.PATRIMONIO && ConexionDelEquipo.tieneArchivoPropio(propio)
            && delInstalador != null && Files.isRegularFile(delInstalador);

        Dialog<ButtonType> dialog = DialogUtil.styledMessage("mdi2l-lan-connect", "Conexión de esta PC",
            tipo.texto(), AppColors.PRIMARY_D, AppColors.INDIGO, texto(tipo, puedeVolver));
        ButtonType elegir = new ButtonType("Elegir el archivo de Patrimonio…", ButtonBar.ButtonData.OK_DONE);
        ButtonType volver = new ButtonType("Volver a la del instalador", ButtonBar.ButtonData.OTHER);
        if (tipo != Tipo.ADMINISTRACION) dialog.getDialogPane().getButtonTypes().add(elegir);
        if (puedeVolver) dialog.getDialogPane().getButtonTypes().add(volver);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        if (tipo != Tipo.ADMINISTRACION) DialogUtil.styleButton(dialog.getDialogPane(), elegir, AppColors.PRIMARY);

        ButtonType r = dialog.showAndWait().orElse(ButtonType.CLOSE);
        if (r == elegir) elegirArchivo(scene, propio);
        else if (r == volver) volverAlInstalador(scene, propio, delInstalador);
    }

    static String texto(Tipo tipo, boolean puedeVolver) {
        return switch (tipo) {
            case AREAS -> "Esta PC usa la conexión que trae el instalador, la de las áreas: aquí se consulta, "
                + "pero las altas de Patrimonio, los movimientos, las bajas, los resguardos y las cuentas no se "
                + "pueden.\n\nSi esta PC es de Patrimonio, conecta la USB y elige el archivo "
                + "«conexion-patrimonio.env». SIBIM lo comprueba antes de usarlo.";
            case PATRIMONIO -> "Esta PC usa la conexión de Patrimonio (su propio archivo).\n\n"
                + "Cuando se cambie la contraseña de esa conexión, elige aquí el archivo nuevo."
                + (puedeVolver ? "\n\nSi esta PC es de un área, vuelve a la conexión del instalador." : "");
            case ADMINISTRACION -> "Esta es la PC de administración: usa el usuario dueño de la base y es la "
                + "que aplica los cambios de cada versión. Su conexión no se cambia desde aquí.";
        };
    }

    private static void elegirArchivo(Scene scene, Path propio) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Archivo de la conexión de Patrimonio");
        fc.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Conexión de SIBIM (*.env)", "*.env"),
            new FileChooser.ExtensionFilter("Todos los archivos", "*.*"));
        File archivo = fc.showOpenDialog(scene.getWindow());
        if (archivo == null) return;

        DialogUtil.runAsyncWithProgress(scene, "Comprobando la conexión de Patrimonio…",
            () -> {
                var valores = ConexionDelEquipo.leer(archivo.toPath());
                String no = ConexionDelEquipo.porQueNoEsDePatrimonio(valores);
                if (no != null) throw new IllegalArgumentException("Ese archivo " + no + ".");
                String falla = ConexionDelEquipo.probar(valores);
                if (falla != null) throw new IllegalStateException("No entra con ese archivo: " + falla + ".");
                ConexionDelEquipo.usarDePatrimonio(archivo.toPath(), propio);
                return Boolean.TRUE;
            },
            ok -> {
                log.info("Esta PC usará la conexión de Patrimonio (archivo {})", archivo.getName());
                cerrarParaUsarla(scene, "Esta PC ya tiene la conexión de Patrimonio.");
            },
            e -> NotificacionUtil.error(scene, "No se cambió la conexión. " + mensaje(e)));
    }

    private static void volverAlInstalador(Scene scene, Path propio, Path delInstalador) {
        if (!ConfirmacionUtil.elegir("Volver a la conexión del instalador",
                "Esta PC dejará de usar la conexión de Patrimonio y usará la de las áreas: aquí ya no se "
                + "podrán hacer altas de Patrimonio, movimientos, bajas, resguardos ni cuentas.",
                "Volver a la del instalador", "Cancelar")) return;
        try {
            ConexionDelEquipo.volverAlDelInstalador(propio, delInstalador);
            log.info("Esta PC vuelve a la conexión del instalador");
            cerrarParaUsarla(scene, "Esta PC volverá a la conexión del instalador.");
        } catch (Exception e) {
            NotificacionUtil.error(scene, "No se cambió la conexión. " + mensaje(e));
        }
    }

    /** The pool keeps the old connection until SIBIM opens again. */
    private static void cerrarParaUsarla(Scene scene, String hecho) {
        if (ConfirmacionUtil.elegir("Conexión de esta PC",
                hecho + " La usará desde que SIBIM se abra otra vez.", "Cerrar SIBIM ahora", "Más tarde")) {
            Platform.exit();
            System.exit(0);
        } else {
            NotificacionUtil.exito(scene, hecho + " Cierra y abre SIBIM para usarla.");
        }
    }

    private static String mensaje(Throwable e) {
        String m = e.getMessage();
        return (m == null || m.isBlank()) ? com.sibim.util.MensajeError.de(e) : m;
    }
}
