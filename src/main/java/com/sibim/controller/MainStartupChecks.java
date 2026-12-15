package com.sibim.controller;

import com.sibim.service.PrestamoService;
import com.sibim.service.ProductoService;
import com.sibim.util.AppExecutor;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import java.io.File;
import javafx.scene.Scene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.sibim.util.FormatUtils;

/** Startup async checks — vencidos y préstamos (the newer version: {@link FranjaActualizacion}).
 *  Extracted from MainController to keep initialize() focused. */
class MainStartupChecks {

    private static final Logger log = LoggerFactory.getLogger(MainStartupChecks.class);

    private final ProductoService productoService;
    private final PrestamoService prestamoService;

    MainStartupChecks(ProductoService productoService, PrestamoService prestamoService) {
        this.productoService = productoService;
        this.prestamoService = prestamoService;
    }

    void checkPrestamosOnStart(Scene scene) {
        DialogUtil.runAsync(
            () -> {
                int vencidos = prestamoService.getVencidos().size();
                int proximos = prestamoService.getProximosAVencer(3).size();
                return new int[]{vencidos, proximos};
            },
            counts -> {
                int vencidos = counts[0], proximos = counts[1];
                if (vencidos > 0)
                    NotificacionUtil.advertencia(scene,
                        FormatUtils.plural(vencidos, "préstamo vencido", "préstamos vencidos") + " — revisa la sección Préstamos");
                else if (proximos > 0)
                    NotificacionUtil.advertencia(scene,
                        (proximos == 1 ? "1 préstamo vence" : proximos + " préstamos vencen") + " en los próximos 3 días");
            },
            e -> log.debug("Startup préstamos check failed", e)
        );
    }

    void checkVencidosOnStart(Scene scene) {
        DialogUtil.runAsync(
            () -> productoService.getGarantiasPorAvisar(7),
            vencidos -> {
                if (!vencidos.isEmpty())
                    // The list includes garantías that expired in the last 30 days, not
                    // only the ones about to: say what it counts.
                    NotificacionUtil.advertencia(scene,
                        FormatUtils.plural(vencidos.size(), "bien", "bienes") + " con garantía vencida o por vencer en 7 días — revisa Alertas");
            },
            e -> log.debug("Startup vencidos check failed", e)
        );
    }

    /** Deletes leftover {@code sibim_*} export temp files from a previous session that
     *  crashed or was killed before its shutdown hook ({@code File.deleteOnExit()}, see
     *  ReporteService#tempFile) could run. Those PDFs/Excel files can hold patrimonial
     *  data (bienes, precios, custodios) and would otherwise sit in the OS temp dir
     *  indefinitely. Safe to always run: nothing in a NEW session holds a handle to a
     *  PREVIOUS session's export — and on Windows, deleting a file some other still-open
     *  process (e.g. a PDF viewer left open from last time) is still reading simply fails
     *  silently (File#delete() returns false), it doesn't throw. */
    void cleanupStaleTempFiles() {
        AppExecutor.submit(() -> {
            File tmpDir = new File(System.getProperty("java.io.tmpdir"));
            File[] stale = tmpDir.listFiles((dir, name) -> name.startsWith("sibim_"));
            if (stale == null) return;
            int deleted = 0;
            for (File f : stale) {
                if (f.delete()) deleted++;
            }
            if (deleted > 0)
                log.info("Limpieza de arranque: {} archivo(s) temporal(es) de sesiones anteriores eliminado(s)", deleted);
        });
    }
}
