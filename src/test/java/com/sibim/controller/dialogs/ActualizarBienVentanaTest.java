package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 12-dic-2026: an área saved its bienes one by one without changing anything, to say «sí es
 *  mío», and its avance stayed in 0. «Actualizar datos» asks it, and saving answers. */
class ActualizarBienVentanaTest extends ApplicationTest {

    private static final String AREA = "Dirección Jurídica";

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        entrar(Rol.DIRECCION);
        stage.setScene(new Scene(new Pane(), 200, 100));
        stage.show();
    }

    @AfterEach
    void salir() {
        interact(() -> new ArrayList<>(Window.getWindows()).stream()
            .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide));
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    private static void entrar(Rol rol) {
        Usuario u = new Usuario();
        u.setId("actualizar-" + rol); u.setUsername("prueba"); u.setNombre("Prueba"); u.setRol(rol);
        if (rol != Rol.ADMIN) u.setArea(AREA);
        SessionManager.setCurrentUser(u);
    }

    private static Producto bien() {
        Producto p = new Producto();
        p.setId("b1"); p.setCodigo("DJ/24"); p.setNombre("ESCRITORIO"); p.setArea(AREA); p.setEstadoFisico("REGULAR");
        return p;
    }

    private final CompletableFuture<Optional<ActualizarBienDialog.Captura>> respuesta = new CompletableFuture<>();

    private DialogPane abrir(Producto p) throws Exception {
        Platform.runLater(() -> respuesta.complete(ActualizarBienDialog.show(p, List.of(), List.of())));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        return (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow().getScene().getRoot();
    }

    private ActualizarBienDialog.Captura guardar(DialogPane p) throws Exception {
        Platform.runLater(((Button) p.lookupButton(ButtonType.OK))::fire);
        return respuesta.get(10, TimeUnit.SECONDS).orElseThrow();
    }

    @Test
    void guardarSinCambiarNada_contestaQueSiEsSuyo() throws Exception {
        DialogPane panel = abrir(bien());
        assertTrue(((RadioButton) panel.lookup("#esDeMiArea")).isSelected());
        assertFalse(panel.lookup("#porQueNoEs").isVisible());
        ActualizarBienDialog.Captura c = guardar(panel);
        assertTrue(c.responde());
        assertNull(c.nota());
        assertEquals("REGULAR", c.bien().getEstadoFisico());
    }

    @Test
    void siNoEsSuyo_pideElPorQueAntesDeGuardar() throws Exception {
        DialogPane panel = abrir(bien());
        Button guardar = (Button) panel.lookupButton(ButtonType.OK);
        interact(() -> ((RadioButton) panel.lookup("#noEsDeMiArea")).setSelected(true));
        assertTrue(guardar.isDisabled(), "sin decir por qué, Patrimonio no sabría qué buscar");
        interact(() -> ((TextField) panel.lookup("#porQueNoEs")).setText("  "));
        assertTrue(guardar.isDisabled());
        interact(() -> ((TextField) panel.lookup("#porQueNoEs")).setText(" La tiene Oficialía "));
        assertFalse(guardar.isDisabled());
        ActualizarBienDialog.Captura c = guardar(panel);
        assertTrue(c.responde());
        assertEquals("La tiene Oficialía", c.nota());
    }

    @Test
    void alQueYaDijoQueNo_seLeAcuerda_yGuardarIgualNoVuelveAAvisar() throws Exception {
        Producto p = bien();
        p.setRevisadoAreaEn(LocalDateTime.now()); p.setRevisionAreaNota("No está en la oficina");
        DialogPane panel = abrir(p);
        assertTrue(((RadioButton) panel.lookup("#noEsDeMiArea")).isSelected());
        assertEquals("No está en la oficina", ((TextField) panel.lookup("#porQueNoEs")).getText());
        assertFalse(guardar(panel).responde(), "es la misma respuesta");
    }

    @Test
    void loQueDijoPatrimonioAlRegresarlo_seLeeAhi() throws Exception {
        Producto p = bien();
        p.setRevisionAreaNota("Sí es suyo: está en la bodega");
        DialogPane panel = abrir(p);
        assertTrue(panel.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l
            && l.getText() != null && l.getText().contains("está en la bodega")));
        assertEquals("", ((TextField) panel.lookup("#porQueNoEs")).getText(), "el mensaje de Patrimonio no es la respuesta del área");
    }

    @Test
    void noSePregunta_alYaRevisado_niAPatrimonio() {
        Producto revisado = bien();
        revisado.setRevisadoAreaEn(LocalDateTime.now());
        assertFalse(ActualizarBienDialog.preguntaSiEsSuyo(revisado));
        assertTrue(ActualizarBienDialog.preguntaSiEsSuyo(bien()));
        entrar(Rol.ADMIN);
        assertFalse(ActualizarBienDialog.preguntaSiEsSuyo(bien()), "Patrimonio no contesta por el área aquí");
    }

    @Test
    void alYaRevisado_laVentanaVaSinPregunta() throws Exception {
        Producto revisado = bien();
        revisado.setRevisadoAreaEn(LocalDateTime.now());
        DialogPane panel = abrir(revisado);
        assertNull(panel.lookup("#esDeMiArea"));
        assertFalse(guardar(panel).responde());
    }
}
