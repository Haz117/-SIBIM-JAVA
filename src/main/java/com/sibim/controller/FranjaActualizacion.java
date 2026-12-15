package com.sibim.controller;

import com.sibim.service.ActualizacionService;
import com.sibim.util.AppExecutor;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.util.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;

/**
 * «Hay una versión nueva de SIBIM» at the top of the window, until the PC is updated.
 *
 * <p>15-dic-2026: the offer was a toast that went away by itself in seconds, once per start. 1.0.61 was
 * published on 14-dic at 12:29, and that afternoon Jurídica and Desarrollo Económico came in with 1.0.52
 * and Tesorería with 1.0.60 (four accounts in a row) and stayed there. The band does not go away while
 * there is a newer version, and it is looked for again every hour: the PCs are left on all day.
 */
final class FranjaActualizacion {

    private static final Logger log = LoggerFactory.getLogger(FranjaActualizacion.class);

    /** How often an open SIBIM looks for a newer version. */
    static final Duration CADA = Duration.hours(1);

    private final HBox franja;
    private final Label texto;
    private final Button boton;
    private final ActualizacionService servicio;
    private Timeline reloj;
    private ActualizacionService.Version version;

    FranjaActualizacion(HBox franja, Label texto, Button boton) {
        this(franja, texto, boton, new ActualizacionService());
    }

    FranjaActualizacion(HBox franja, Label texto, Button boton, ActualizacionService servicio) {
        this.franja = franja;
        this.texto = texto;
        this.boton = boton;
        this.servicio = servicio;
        if (boton != null) boton.setOnAction(e -> instalar());
    }

    /** The first look after {@code retraso} (the screens load first), then every {@link #CADA}. */
    void empezar(Duration retraso) {
        detener();
        PauseTransition primera = new PauseTransition(retraso);
        primera.setOnFinished(e -> revisar());
        primera.play();
        reloj = new Timeline(new KeyFrame(CADA, e -> revisar()));
        reloj.setCycleCount(Timeline.INDEFINITE);
        reloj.play();
    }

    void detener() {
        if (reloj != null) reloj.stop();
        reloj = null;
    }

    /** Looks in the database, in the background; offline or in the demo there is nothing to show. */
    void revisar() {
        AppExecutor.submit(() -> {
            try {
                var v = servicio.disponible().orElse(null);
                Platform.runLater(() -> mostrar(v));
            } catch (Exception e) {
                log.debug("No se pudo revisar si hay actualizaciones: {}", e.getMessage());
            }
        });
    }

    /** @param v the newer version, or null to hide the band */
    void mostrar(ActualizacionService.Version v) {
        version = v;
        if (franja == null) return;
        franja.setVisible(v != null);
        franja.setManaged(v != null);
        if (v == null) return;
        if (texto != null) texto.setText(mensaje(v.version()));
        if (boton != null) {
            boton.setDisable(false);
            boton.setText("Actualizar ahora");
        }
    }

    static String mensaje(String version) {
        return "Hay una versión nueva de SIBIM (" + version + "). Se instala en unos minutos y no se pierde nada de lo capturado.";
    }

    boolean visible() {
        return franja != null && franja.isVisible();
    }

    private void instalar() {
        ActualizacionService.Version v = version;
        Scene scene = franja != null ? franja.getScene() : null;
        if (v == null || scene == null) return;
        String notas = v.notas() != null && !v.notas().isBlank() ? "\n\nNovedades:\n" + v.notas() : "";
        if (!com.sibim.util.ConfirmacionUtil.elegir("Actualizar SIBIM",
                "Se descargará la versión " + v.version() + " (" + (v.tamano() / (1024 * 1024)) + " MB) y se abrirá "
                + "su instalador. SIBIM se cerrará: guarda lo que estés capturando." + notas, "Actualizar ahora", "Más tarde")) return;
        if (boton != null) {
            boton.setDisable(true);
            boton.setText("Descargando…");
        }
        File destino = new File(System.getProperty("java.io.tmpdir"), ActualizacionService.nombreLocal(v));
        DialogUtil.runAsyncWithProgress(scene, "Descargando la versión " + v.version() + "…",
            (DialogUtil.TareaConAvance<File>) avance -> { servicio.descargar(v, destino, avance); return destino; },
            instalador -> {
                try {
                    new ProcessBuilder(instalador.getAbsolutePath()).start();
                    log.info("Instalador de la versión {} iniciado; cerrando SIBIM", v.version());
                    Platform.exit();
                    System.exit(0);
                } catch (Exception e) {
                    // An error, not only a message: it reaches «Errores de equipos», where Patrimonio sees it.
                    log.error("No se pudo abrir el instalador de la versión {} ({})", v.version(), instalador, e);
                    mostrar(v);
                    NotificacionUtil.error(scene, "No se pudo abrir el instalador. Está en " + instalador.getAbsolutePath());
                }
            },
            e -> {
                log.error("No se pudo descargar la actualización {}", v.version(), e);
                mostrar(v);
                NotificacionUtil.error(scene, "No se pudo descargar la actualización: " + com.sibim.util.MensajeError.de(e));
            });
    }
}
