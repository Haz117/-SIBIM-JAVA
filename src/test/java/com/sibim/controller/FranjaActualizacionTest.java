package com.sibim.controller;

import com.sibim.service.ActualizacionService;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 15-dic-2026: the newer version stays at the top of the window (the toast went away by itself). */
class FranjaActualizacionTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // toolkit already running
        }
    }

    private static ActualizacionService.Version version(String v) {
        return new ActualizacionService.Version(v, "SIBIM-Desktop-" + v + "-win64-setup.exe", 118L * 1024 * 1024,
            "abc", "Novedades", 23, "firma");
    }

    /** A service that answers without the database. */
    private static ActualizacionService con(ActualizacionService.Version v) {
        return new ActualizacionService(null) {
            @Override public Optional<Version> disponible() { return Optional.ofNullable(v); }
        };
    }

    private static void enFx(Runnable r) throws Exception {
        CountDownLatch listo = new CountDownLatch(1);
        Platform.runLater(() -> { try { r.run(); } finally { listo.countDown(); } });
        assertTrue(listo.await(5, TimeUnit.SECONDS));
    }

    @Test
    void conVersionNuevaLaFranjaSeQuedaYDiceCual() throws Exception {
        HBox franja = new HBox();
        Label texto = new Label();
        Button boton = new Button();
        franja.setVisible(false);
        franja.setManaged(false);
        var f = new FranjaActualizacion(franja, texto, boton, con(null));
        enFx(() -> f.mostrar(version("1.0.63")));
        assertTrue(franja.isVisible());
        assertTrue(franja.isManaged());
        assertTrue(texto.getText().contains("1.0.63"), texto.getText());
        assertEquals("Actualizar ahora", boton.getText());
        assertFalse(boton.isDisabled());
        assertNotNull(boton.getOnAction(), "el botón instala");

        enFx(() -> f.mostrar(null));
        assertFalse(franja.isVisible());
        assertFalse(franja.isManaged(), "sin versión nueva no ocupa lugar");
    }

    @Test
    void revisarLaEnciendeCuandoHayVersionNueva() throws Exception {
        HBox franja = new HBox();
        franja.setVisible(false);
        var f = new FranjaActualizacion(franja, new Label(), new Button(), con(version("1.0.63")));
        f.revisar();
        long hasta = System.currentTimeMillis() + 5000;
        while (!franja.isVisible() && System.currentTimeMillis() < hasta) Thread.sleep(20);
        assertTrue(f.visible());
    }

    @Test
    void sinVersionNuevaNoSeVe() throws Exception {
        HBox franja = new HBox();
        franja.setVisible(true);
        var f = new FranjaActualizacion(franja, new Label(), new Button(), con(null));
        f.revisar();
        long hasta = System.currentTimeMillis() + 5000;
        while (franja.isVisible() && System.currentTimeMillis() < hasta) Thread.sleep(20);
        assertFalse(f.visible());
    }

    @Test
    void elMensajeDiceQueNoSePierdeNada() {
        String m = FranjaActualizacion.mensaje("1.0.63");
        assertTrue(m.startsWith("Hay una versión nueva de SIBIM (1.0.63)"), m);
        assertTrue(m.contains("no se pierde nada"), m);
    }

    @Test
    void cadaHoraSeVuelveABuscar() {
        assertEquals(60, FranjaActualizacion.CADA.toMinutes(), 0.001);
    }
}
