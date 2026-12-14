package com.sibim.controller.dialogs;

import com.sibim.db.ConexionDelEquipo;
import com.sibim.db.ConexionDelEquipo.Tipo;
import com.sibim.db.DatabaseConfig;
import com.sibim.service.ConexionCompartida;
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
 * 14-dic-2026: without the USB either. «Guardarla para las demás…» keeps it encrypted in the
 * database, and an administrator who signs in at a PC with the áreas' connection is asked whether
 * the PC is Patrimonio's (alEntrar).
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
        ButtonType compartir = new ButtonType("Guardarla para las demás…", ButtonBar.ButtonData.OTHER);
        if (tipo != Tipo.ADMINISTRACION) dialog.getDialogPane().getButtonTypes().add(elegir);
        if (tipo != Tipo.AREAS) dialog.getDialogPane().getButtonTypes().add(compartir);
        if (tipo == Tipo.ADMINISTRACION) DialogUtil.styleButton(dialog.getDialogPane(), compartir, AppColors.PRIMARY);
        if (puedeVolver) dialog.getDialogPane().getButtonTypes().add(volver);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        if (tipo != Tipo.ADMINISTRACION) DialogUtil.styleButton(dialog.getDialogPane(), elegir, AppColors.PRIMARY);

        ButtonType r = dialog.showAndWait().orElse(ButtonType.CLOSE);
        if (r == elegir) elegirArchivo(scene, propio);
        else if (r == volver) volverAlInstalador(scene, propio, delInstalador);
        else if (r == compartir) guardarParaLasDemas(scene, tipo, propio);
    }

    /** An administrator signed in at a PC with the áreas' connection: nothing they change is saved.
     *  If the connection was kept for their account it is one click; if not, the file on the USB. */
    public static void alEntrar(Scene scene) {
        var yo = com.sibim.session.SessionManager.getCurrentUser();
        if (yo != null && ConexionCompartida.hayParaEstaPc(yo.getId())) {
            if (ConfirmacionUtil.elegir("¿Esta PC es de Patrimonio?", TEXTO_PONERLA, "Es de Patrimonio", "Es de un área"))
                ponerla(scene);
            else ConexionCompartida.olvidar();
            return;
        }
        if (ConfirmacionUtil.elegir("En esta PC no se guardan cambios", TEXTO_USB, "Elegir archivo", "Solo consultar"))
            elegirArchivo(scene, DatabaseConfig.archivoPropio());
    }

    static final String TEXTO_PONERLA = "Ahora tiene la conexión de las áreas, y con ella no se guardan tus cambios a los "
        + "bienes (sus datos, su factura) ni los movimientos, bajas, resguardos y cuentas.\n\n"
        + "Si es de Patrimonio, SIBIM le pone su conexión en este momento. Se hace una sola vez.\n\n"
        + "Si la usa un área, déjala como está: aquí solo podrás consultar.";
    static final String TEXTO_USB = "Tiene la conexión de las áreas: aquí puedes consultar, pero lo que cambies en los "
        + "bienes (sus datos, su factura), las altas, movimientos, bajas, resguardos y cuentas no se guardan.\n\n"
        + "Si esta PC es de Patrimonio, conecta la USB y elige el archivo «conexion-patrimonio.env». Se hace una sola vez.";

    private static void ponerla(Scene scene) {
        DialogUtil.runAsyncWithProgress(scene, "Poniendo la conexión de Patrimonio…",
            () -> { ConexionCompartida.ponerEnEstaPc(); return Boolean.TRUE; },
            ok -> NotificacionUtil.exito(scene, "Listo: esta PC ya guarda los cambios de Patrimonio"),
            e -> NotificacionUtil.importante("No se cambió la conexión", mensaje(e)
                + "\n\nMientras tanto, aquí solo puedes consultar."));
    }

    /** Keeps Patrimonio's connection for its other PCs: the one this PC uses, or on the
     *  administration PC (which uses the owner's) the one in the file. */
    private static void guardarParaLasDemas(Scene scene, Tipo tipo, Path propio) {
        Path origen = propio;
        if (tipo == Tipo.ADMINISTRACION) {
            File f = pedirArchivo(scene);
            if (f == null) return;
            origen = f.toPath();
        }
        Path archivo = origen;
        DialogUtil.runAsyncWithProgress(scene, "Comprobando la conexión de Patrimonio…",
            () -> { comprobar(archivo); return ConexionDelEquipo.soloLaConexion(archivo); },
            conexion -> GuardarConexionDialog.mostrar(scene, conexion, () -> {
                if (tipo != Tipo.ADMINISTRACION) return;
                // Kept here too, to renew it alone when one of those passwords changes.
                try { Files.writeString(ConexionCompartida.copiaDeAdministracion(), conexion); }
                catch (java.io.IOException e) { log.warn("No se guardó la copia de la conexión de Patrimonio: {}", e.getMessage()); }
            }),
            e -> NotificacionUtil.error(scene, "No se guardó la conexión. " + mensaje(e)));
    }

    private static void comprobar(Path archivo) throws java.io.IOException {
        var valores = ConexionDelEquipo.leer(archivo);
        String no = ConexionDelEquipo.porQueNoEsDePatrimonio(valores);
        if (no != null) throw new IllegalArgumentException("Ese archivo " + no + ".");
        String falla = ConexionDelEquipo.probar(valores);
        if (falla != null) throw new IllegalStateException("No entra con ese archivo: " + falla + ".");
    }

    static String texto(Tipo tipo, boolean puedeVolver) {
        return switch (tipo) {
            case AREAS -> "Esta PC usa la conexión que trae el instalador, la de las áreas: aquí se consulta, "
                + "pero los cambios a los datos de los bienes, las altas de Patrimonio, los movimientos, las bajas, "
                + "los resguardos y las cuentas no se guardan.\n\nSi esta PC es de Patrimonio, cierra sesión y vuelve a entrar como "
                + "administrador: SIBIM ofrece ponerle su conexión. Si no lo ofrece, elige aquí el archivo "
                + "«conexion-patrimonio.env» de la USB; SIBIM lo comprueba antes de usarlo.";
            case PATRIMONIO -> "Esta PC usa la conexión de Patrimonio (su propio archivo).\n\n"
                + "«Guardarla para las demás…» la deja cifrada para que las otras PCs de Patrimonio la reciban "
                + "al entrar, sin USB."
                + (puedeVolver ? "\n\nSi esta PC es de un área, vuelve a la conexión del instalador." : "");
            case ADMINISTRACION -> "Esta es la PC de administración: usa el usuario dueño de la base y es la "
                + "que aplica los cambios de cada versión. Su conexión no se cambia desde aquí.\n\n"
                + "«Guardarla para las demás…»: elige el archivo «conexion-patrimonio.env» y SIBIM lo deja cifrado "
                + "en la base. Cada PC de Patrimonio lo recibe al entrar como administrador, sin USB.";
        };
    }

    private static File pedirArchivo(Scene scene) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Archivo de la conexión de Patrimonio");
        fc.getExtensionFilters().addAll(
            new FileChooser.ExtensionFilter("Conexión de SIBIM (*.env)", "*.env"),
            new FileChooser.ExtensionFilter("Todos los archivos", "*.*"));
        return fc.showOpenDialog(scene.getWindow());
    }

    private static void elegirArchivo(Scene scene, Path propio) {
        File archivo = pedirArchivo(scene);
        if (archivo == null) return;

        DialogUtil.runAsyncWithProgress(scene, "Comprobando la conexión de Patrimonio…",
            () -> {
                comprobar(archivo.toPath());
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
