package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 12-dic-2026: «poder modificar el número de SIACOR», in its own window. */
class ClaveSiacorVentanaTest extends ApplicationTest {

    private final List<String> guardado = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        stage.setScene(new Scene(new Pane(), 200, 100));
        stage.show();
    }

    @AfterEach
    void salir() {
        interact(() -> new ArrayList<>(Window.getWindows()).stream()
            .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide));
        DatabaseConfig.setDemoMode(false);
    }

    private static Producto bien(String id, String codigo, String clave) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo(codigo); p.setNombre("SILLA " + codigo); p.setArea("Tesorería Municipal"); p.setClaveSiacor(clave);
        p.setNumeroSerie("S-" + codigo);
        return p;
    }

    private final Producto a = bien("a", "TES/04", "5110010049I"), b = bien("b", "TES/05", "5110010050I"), c = bien("c", "TES/06", null),
        d = bien("d", "DJ/18", "5110010049I");

    private DialogPane abrir(Producto p) throws Exception {
        Platform.runLater(() -> ClaveSiacorDialog.show(p, List.of(a, b, c, d), (x, otro) ->
            guardado.add(String.valueOf(x) + (otro == null ? "" : " de " + otro.getCodigo()))));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        return (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow().getScene().getRoot();
    }

    private static Button guardar(DialogPane p) {
        return (Button) p.lookupButton(p.getButtonTypes().stream().filter(t -> t.getButtonData() == ButtonBar.ButtonData.OK_DONE).findFirst().orElseThrow());
    }

    private void aceptar(DialogPane p) throws Exception {
        Platform.runLater(guardar(p)::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !guardado.isEmpty());
    }

    @Test
    void seCorrige_enMayusculasYSinEspacios() throws Exception {
        DialogPane panel = abrir(b);
        TextField campo = (TextField) panel.lookup("#claveSiacor");
        assertEquals("5110010050I", campo.getText(), "trae la que tiene");
        assertTrue(guardar(panel).isDisabled(), "sin cambiar nada no hay qué guardar");
        interact(() -> campo.setText("5110010050i "));
        assertTrue(guardar(panel).isDisabled(), "es la misma");
        interact(() -> campo.setText(" 5110 010051i"));
        assertFalse(guardar(panel).isDisabled());
        aceptar(panel);
        assertEquals(List.of("5110010051I"), guardado);
    }

    @Test
    void siYaLaTieneOtro_diceCual_yVaciaLaQuita() throws Exception {
        DialogPane panel = abrir(c);
        TextField campo = (TextField) panel.lookup("#claveSiacor");
        Label aviso = (Label) panel.lookup("#claveRepetida");
        assertFalse(aviso.isVisible());
        interact(() -> campo.setText("5110010050i"));
        assertTrue(aviso.isVisible());
        assertTrue(aviso.getText().contains("TES/05 · SILLA TES/05 · serie S-TES/05 · Tesorería Municipal"), aviso.getText());
        assertTrue(aviso.getText().contains("Este bien: TES/06"), aviso.getText());
        assertEquals("Pasársela a este", guardar(panel).getText());
        interact(() -> campo.clear());
        assertFalse(aviso.isVisible(), "los que no tienen clave no se repiten");
        assertEquals("Guardar", guardar(panel).getText());
        assertTrue(guardar(panel).isDisabled(), "no tenía clave: vacía es lo mismo");
        assertEquals("TES/04 quedó sin clave SIACOR", ClaveSiacorDialog.aviso(a, null));
    }

    /** 15-dic-2026: DDU/31 had the clave of DJ/18, and the window let both keep it. */
    @Test
    void laQueYaComparte_loDiceAlAbrir_yPasarlaSeLaQuitaAlOtro() throws Exception {
        DialogPane panel = abrir(a);
        Label aviso = (Label) panel.lookup("#claveRepetida");
        assertTrue(aviso.isVisible(), "TES/04 y DJ/18 tienen la misma: se ve sin escribir nada");
        assertTrue(aviso.getText().contains("DJ/18"), aviso.getText());
        TextField campo = (TextField) panel.lookup("#claveSiacor");
        interact(() -> campo.setText("5110010050I"));
        aceptar(panel);
        assertEquals(List.of("5110010050I de TES/05"), guardado, "se la pasa: TES/05 se queda sin ella");
        assertEquals("Clave SIACOR de TES/04: 5110010050I (TES/05 quedó sin ella)", ClaveSiacorDialog.aviso(a, "5110010050I", b));
    }

    @Test
    void vaciaLaQuita() throws Exception {
        DialogPane panel = abrir(b);
        TextField campo = (TextField) panel.lookup("#claveSiacor");
        interact(() -> campo.clear());
        aceptar(panel);
        assertEquals(List.of("null"), guardado);
    }

    /** 16-dic-2026: RMP/52, 40 sillas: the first and the last clave make the 40, and the window says so. */
    @Test
    void variasPiezas_laPrimeraYLaUltima() throws Exception {
        DialogPane panel = abrir(c);
        TextField campo = (TextField) panel.lookup("#claveSiacor");
        Label varias = (Label) panel.lookup("#clavesVarias");
        Label repetida = (Label) panel.lookup("#claveRepetida");
        assertFalse(varias.isVisible(), "con una sola clave no se dice nada");
        interact(() -> campo.setText("5110130109i a 5110130148i"));
        assertTrue(varias.isVisible());
        assertEquals("40 claves: 5110130109I a 5110130148I", varias.getText());
        assertFalse(repetida.isVisible());
        // One of them is TES/04's.
        interact(() -> campo.setText("5110010048I 5110010049I"));
        assertEquals("2 claves: 5110010048I y 5110010049I", varias.getText());
        assertTrue(repetida.isVisible());
        assertTrue(repetida.getText().startsWith("La clave 5110010049I ya la tiene TES/04"), repetida.getText());
        interact(() -> campo.setText("5110130109I a 5110130111I"));
        aceptar(panel);
        assertEquals(List.of("5110130109I 5110130110I 5110130111I"), guardado);
        assertEquals("Claves SIACOR de TES/06: 5110130109I a 5110130111I (3 claves)",
            ClaveSiacorDialog.aviso(c, "5110130109I 5110130110I 5110130111I"));
    }
}
