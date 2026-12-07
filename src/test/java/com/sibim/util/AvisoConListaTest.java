package com.sibim.util;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** The warning when part of a batch failed (7-dic-2026): SIBIM's window, not Windows' alert. */
class AvisoConListaTest {

    @BeforeAll
    static void arrancarFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException yaArrancado) { /* ok */ }
    }

    private static <T> T enFx(Callable<T> c) throws Exception {
        var listo = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try { listo.complete(c.call()); } catch (Throwable t) { listo.completeExceptionally(t); }
        });
        return listo.get(60, TimeUnit.SECONDS);
    }

    private static DialogPane armado(Dialog<ButtonType> d) {
        DialogPane pane = d.getDialogPane();
        DialogUtil.applyStylesheet(pane);
        pane.getStyleClass().add("root");
        // The dialog already gave the pane its own scene (not shown): lay it out at its width.
        pane.applyCss();
        pane.resize(460, pane.prefHeight(460));
        pane.layout();
        return pane;
    }

    @Test
    void cadaRazonEnSuRenglon_yUnSoloBotonQueCierraConEnterYEsc() throws Exception {
        List<String> razones = List.of("MESA (TES/12): ya está en otro resguardo", "SILLA (TES/13): el área no existe");
        enFx(() -> {
            Dialog<ButtonType> d = ConfirmacionUtil.avisoConLista("Algunos bienes no se movieron",
                "2 bienes no se pudieron transferir; siguen donde estaban.", razones);
            DialogPane pane = armado(d);
            assertNull(pane.getGraphic(), "sin el triángulo de Windows");
            assertNull(pane.getHeaderText());
            assertEquals(1, pane.getButtonTypes().size());
            ButtonType bt = pane.getButtonTypes().get(0);
            assertEquals("Entendido", bt.getText());
            assertEquals(ButtonBar.ButtonData.OK_DONE, bt.getButtonData(), "el guinda; al ser el único, Esc y × también cierran");
            Button b = (Button) pane.lookupButton(bt);
            assertTrue(b.isDefaultButton(), "Enter lo presiona");
            List<String> textos = new ArrayList<>();
            for (var n : pane.lookupAll(".aviso-lista-renglon")) textos.add(((Label) n).getText());
            assertEquals(razones, textos);
            assertTrue(pane.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l
                && "Algunos bienes no se movieron".equals(l.getText())));
            return null;
        });
    }

    @Test
    void muchasRazones_seDeslizanSinQueLaVentanaCrezca() throws Exception {
        List<String> muchas = new ArrayList<>();
        for (int i = 1; i <= 40; i++) muchas.add("BIEN " + i + " (TES/" + i + "): ya no existe");
        enFx(() -> {
            DialogPane pane = armado(ConfirmacionUtil.avisoConLista("Algunos no se registraron",
                "40 no se registraron.", muchas));
            ScrollPane marco = (ScrollPane) pane.lookup(".aviso-lista-marco");
            assertNotNull(marco);
            assertTrue(marco.getHeight() <= 200, "alto del marco: " + marco.getHeight());
            assertTrue(pane.prefHeight(460) < 480, "alto de la ventana: " + pane.prefHeight(460));
            assertEquals(40, pane.lookupAll(".aviso-lista-renglon").size());
            return null;
        });
    }

    @Test
    void sinRazones_noQuedaUnMarcoVacio() throws Exception {
        enFx(() -> {
            DialogPane pane = armado(ConfirmacionUtil.avisoConLista("No se deshizo todo",
                "No se deshizo la transferencia: los bienes siguen en Tesorería.", List.of()));
            assertNull(pane.lookup(".aviso-lista-marco"));
            return null;
        });
    }
}
