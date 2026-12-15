package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.service.ReporteService;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import com.sibim.util.QrUtils;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.image.Image;
import javafx.stage.FileChooser;
import org.slf4j.Logger;

import java.io.File;
import java.util.List;
import java.util.Optional;

/**
 * Static helpers that handle every "export" action on the Bienes screen.
 *
 * None of these methods need @FXML access beyond the scene (obtained from
 * {@code table.getScene()} by the caller) and the list of products to export.
 * Receiving {@code scene} as a parameter makes the logic testable and keeps
 * {@link ProductosController} free of repeated export boilerplate.
 */
final class ProductosExporter {

    private ProductosExporter() {}

    // ── Full-inventory exports ──────────────────────────────────────────────

    static void exportCsv(Scene scene, ReporteService reporteService, Runnable onRetry) {
        DialogUtil.runAsyncWithProgress(scene, "Generando CSV…",
            () -> reporteService.exportInventarioCsv(null, null),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.errorConAccion(scene,
                    "No se pudo exportar el CSV", "Reintentar", onRetry)
        );
    }

    static void exportExcel(Scene scene, ReporteService reporteService, Runnable onRetry) {
        DialogUtil.runAsyncWithProgress(scene, "Generando Excel…",
            () -> reporteService.exportInventarioExcel(null, null),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.errorConAccion(scene,
                    "No se pudo exportar el Excel", "Reintentar", onRetry)
        );
    }

    // ── Selection exports ───────────────────────────────────────────────────

    static void exportSeleccionCsv(
            Scene scene, List<Producto> seleccion, ReporteService reporteService, Runnable onRetry) {
        if (seleccion.isEmpty()) return;
        DialogUtil.runAsyncWithProgress(scene, "Generando CSV…",
            () -> reporteService.exportInventarioCsv(seleccion),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.errorConAccion(scene,
                    "No se pudo exportar el CSV", "Reintentar", onRetry)
        );
    }

    static void exportSeleccionExcel(
            Scene scene, List<Producto> seleccion, ReporteService reporteService, Runnable onRetry) {
        if (seleccion.isEmpty()) return;
        DialogUtil.runAsyncWithProgress(scene, "Generando Excel…",
            () -> reporteService.exportInventarioExcel(seleccion),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.errorConAccion(scene,
                    "No se pudo exportar el Excel", "Reintentar", onRetry)
        );
    }

    // ── QR label export ─────────────────────────────────────────────────────

    /** {@code despues} runs once the user closes the "PDF generado" dialog. If the last sheet
     *  of QR labels printed on this PC has free places, asks first where to start. */
    static void exportEtiquetasQr(
            Scene scene, List<Producto> productos, ReporteService reporteService, Runnable despues) {
        java.util.OptionalInt donde = com.sibim.controller.dialogs.DondeEmpezarDialog.preguntar(
            com.sibim.util.HojaDeEtiquetas.Tipo.QR, productos.size());
        if (donde.isEmpty()) return;
        int desde = donde.getAsInt();
        DialogUtil.runAsyncWithProgress(scene, "Generando etiquetas QR…",
            () -> reporteService.exportEtiquetasQrPdf(productos, desde),
            file -> {
                if (file == null) {
                    NotificacionUtil.advertencia(scene, "No se generaron etiquetas");
                    return;
                }
                com.sibim.util.HojaDeEtiquetas.recordar(com.sibim.util.HojaDeEtiquetas.Tipo.QR, desde, productos.size());
                DialogUtil.showExportResultDialog(scene, file);
                despues.run();
            },
            e -> NotificacionUtil.error(scene, "No se pudo generar las etiquetas QR" + causa(e))
        );
    }

    // ── Physical label export ────────────────────────────────────────────────

    /** {@code despues} runs once the user closes the "PDF generado" dialog. If the last sheet
     *  of labels printed on this PC has free places, asks first where to start. */
    static void exportEtiquetaFisica(
            Scene scene, List<Producto> productos, ReporteService reporteService, Runnable despues) {
        java.util.OptionalInt donde = com.sibim.controller.dialogs.DondeEmpezarDialog.preguntar(
            com.sibim.util.HojaDeEtiquetas.Tipo.OFICIAL, productos.size());
        if (donde.isEmpty()) return;
        int desde = donde.getAsInt();
        DialogUtil.runAsyncWithProgress(scene, "Generando etiquetas…",
            () -> reporteService.exportEtiquetaFisicaPdf(productos, desde),
            file -> {
                if (file == null) {
                    NotificacionUtil.advertencia(scene, "No se generaron etiquetas");
                    return;
                }
                com.sibim.util.HojaDeEtiquetas.recordar(com.sibim.util.HojaDeEtiquetas.Tipo.OFICIAL, desde, productos.size());
                DialogUtil.showExportResultDialog(scene, file);
                despues.run();
            },
            e -> NotificacionUtil.error(scene, "No se pudo generar las etiquetas" + causa(e))
        );
    }

    /** ": <reason>" for an error toast, so the user can report what failed. */
    private static String causa(Exception e) {
        Throwable t = e.getCause() != null && e instanceof RuntimeException ? e.getCause() : e;
        String m = t.getMessage();
        if (m == null || m.isBlank()) m = t.getClass().getSimpleName();
        return ": " + (m.length() > 140 ? m.substring(0, 140) + "…" : m);
    }

    // ── Single QR label preview/save ────────────────────────────────────────

    /** Shows a preview dialog for one bien's QR with an optional "Guardar PNG". */
    static void showQrDialog(Scene scene, Producto producto, Logger log) {
        // Publishing the ficha the QR downloads is network work: off the FX thread.
        DialogUtil.runAsyncWithProgress(scene, "Preparando el código QR…",
            () -> com.sibim.service.FichaPublica.publicar(producto),
            contenido -> showQrDialog(scene, producto, contenido, log),
            e -> showQrDialog(scene, producto, QrUtils.contenidoBien(producto), log));
    }

    private static void showQrDialog(Scene scene, Producto producto, String contenido, Logger log) {
        Image qrImg = QrUtils.generateQr(contenido, 520);
        if (qrImg == null) { NotificacionUtil.error(scene, "No se pudo generar el QR"); return; }

        ButtonType savePng = new ButtonType("Guardar PNG", ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.setTitle("Código QR — " + producto.getCodigo());
        dlg.initOwner(scene.getWindow());
        dlg.getDialogPane().getButtonTypes().addAll(savePng, ButtonType.CLOSE);
        DialogUtil.applyStylesheet(dlg.getDialogPane());
        dlg.getDialogPane().setPrefWidth(440);   // at the QR's width "Guardar PNG" was cut to "Guardar…"
        if (dlg.getDialogPane().lookupButton(savePng) instanceof javafx.scene.layout.Region b)
            b.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);

        dlg.getDialogPane().setContent(com.sibim.controller.dialogs.QrDelBien.vista(producto, contenido, qrImg));

        Optional<ButtonType> result = dlg.showAndWait();
        if (result.isPresent() && result.get() == savePng) {
            FileChooser fc = new FileChooser();
            fc.setTitle("Guardar código QR como imagen");
            fc.setInitialFileName("QR_" + producto.getCodigo() + ".png");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imagen PNG (*.png)", "*.png"));
            File dest = fc.showSaveDialog(scene.getWindow());
            if (dest != null) {
                try {
                    QrUtils.saveAsPng(qrImg, dest);
                    DialogUtil.showExportResultDialog(scene, dest);
                } catch (Exception e) {
                    log.error("Error guardando QR para {}", producto.getCodigo(), e);
                    NotificacionUtil.error(scene, "No se pudo guardar el QR");
                }
            }
        }
    }

    // ── Resguardo PDF (bulk selection) ──────────────────────────────────────

    static void exportResguardoPdf(
            Scene scene, List<Producto> seleccionados, ReporteService reporteService) {
        if (seleccionados.isEmpty()) return;
        DialogUtil.runAsync(
            () -> reporteService.exportarResguardoPorResguardante(seleccionados),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.error(scene, "Error al generar el resguardo PDF")
        );
    }
}
