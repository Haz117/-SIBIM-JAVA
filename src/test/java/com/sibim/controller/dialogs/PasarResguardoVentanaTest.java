package com.sibim.controller.dialogs;

import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 17-dic-2026: the titular of Reglamentos handed over all his bienes on 7-dic, and the formats printed
 *  his name for ten more days. Handing over the titular's bienes offers to make whoever receives them
 *  the área's titular. Made-up names. */
class PasarResguardoVentanaTest extends ApplicationTest {

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new Pane(), 200, 100));
        stage.show();
    }

    @AfterEach
    void cerrar() {
        interact(() -> new ArrayList<>(Window.getWindows()).stream()
            .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide));
    }

    private static Resguardo suyo() {
        Resguardo r = new Resguardo();
        r.setNumero("RSG-2026-000100");
        r.setResguardanteNombre("BETO PRUEBA DOS");
        r.setResguardanteCargo("DIRECTOR DE REGLAMENTOS");
        r.setResguardanteArea("Dirección de Reglamentos");
        r.setItems(new ArrayList<>(List.of(new ResguardoItem())));
        return r;
    }

    private final CompletableFuture<Optional<PasarResguardoDialog.Datos>> respuesta = new CompletableFuture<>();

    private DialogPane abrir(String titular) throws Exception {
        Platform.runLater(() -> respuesta.complete(PasarResguardoDialog.pedir(List.of(suyo()), "ANA PRUEBA UNO", List.of(), titular)));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        return (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane)
            .findFirst().orElseThrow().getScene().getRoot();
    }

    private PasarResguardoDialog.Datos pasar(DialogPane p) throws Exception {
        interact(() -> ((ComboBox<?>) p.lookup(".combo-box")).getEditor().setText("Cambio de titular"));
        interact(() -> ((ComboBox<?>) p.lookup(".combo-box")).getEditor().commitValue());
        Button ok = (Button) p.getButtonTypes().stream().filter(b -> b.getButtonData() == ButtonBar.ButtonData.OK_DONE)
            .map(p::lookupButton).findFirst().orElseThrow();
        assertFalse(ok.isDisabled());
        Platform.runLater(ok::fire);
        return respuesta.get(10, TimeUnit.SECONDS).orElseThrow();
    }

    @Test
    void elTitularEntregaSusBienes_yQuienLosRecibeQuedaDeTitular() throws Exception {
        DialogPane p = abrir("Lic. Beto Prueba Dos");
        CheckBox titular = (CheckBox) p.lookup("#cambiarTitular");
        assertTrue(titular.isVisible());
        assertTrue(titular.isSelected(), "lo normal es que quien recibe ocupe su lugar");
        assertTrue(titular.getText().contains("ANA PRUEBA UNO") && titular.getText().contains("Dirección de Reglamentos"));
        assertTrue(pasar(p).cambiarTitular());
    }

    @Test
    void siEsTemporal_noSeCambiaElTitular() throws Exception {
        DialogPane p = abrir("BETO PRUEBA DOS");
        interact(() -> ((CheckBox) p.lookup("#temporal")).setSelected(true));
        assertFalse(((CheckBox) p.lookup("#cambiarTitular")).isSelected(), "un encargado los tiene en lo que llega alguien");
        PasarResguardoDialog.Datos d = pasar(p);
        assertTrue(d.temporal());
        assertFalse(d.cambiarTitular());
    }

    @Test
    void siNoEsElTitular_niSePregunta() throws Exception {
        DialogPane p = abrir("EVA PRUEBA CINCO");
        assertFalse(p.lookup("#cambiarTitular").isVisible());
        assertFalse(pasar(p).cambiarTitular());
    }
}
