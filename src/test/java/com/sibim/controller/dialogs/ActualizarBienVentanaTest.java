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
        return abrir(p, List.of());
    }

    private DialogPane abrir(Producto p, List<com.sibim.model.Solicitud> propuestas) throws Exception {
        Platform.runLater(() -> respuesta.complete(ActualizarBienDialog.show(p, List.of(), List.of(), propuestas)));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        return (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow().getScene().getRoot();
    }

    private ActualizarBienDialog.Captura guardar(DialogPane p) throws Exception {
        Platform.runLater(((Button) p.lookupButton(ButtonType.OK))::fire);
        return respuesta.get(10, TimeUnit.SECONDS).orElseThrow();
    }

    // ── 17-dic-2026: marca, modelo, serie y color, para que Patrimonio los ponga ──

    @Test
    void escribeLaSerie_ySoloVaLoQueCambio_elBienNoCambia() throws Exception {
        DatabaseConfig.setDemoMode(false);   // with a server: Patrimonio has to receive them
        Producto p = bien();
        p.setMarca("HP");
        p.setModelo("SIN MODELO");
        DialogPane panel = abrir(p);
        assertEquals("HP", ((TextField) panel.lookup("#proponeMarca")).getText());
        assertEquals("", ((TextField) panel.lookup("#proponeModelo")).getText(), "«SIN MODELO» es que falta");
        interact(() -> ((TextField) panel.lookup("#proponeSerie")).setText(" 8cc1234 "));
        ActualizarBienDialog.Captura c = guardar(panel);
        assertEquals(java.util.Map.of(com.sibim.service.PropuestaDatos.Campo.SERIE, "8CC1234"), c.datos());
        assertNull(c.bien().getNumeroSerie(), "el bien no cambia: Patrimonio lo pone");
    }

    @Test
    void loQueYaEnvio_seVeEnSuCampo_yNoSeVuelveAEnviar() throws Exception {
        DatabaseConfig.setDemoMode(false);
        var enviada = new com.sibim.model.Solicitud("s1", com.sibim.model.Solicitud.TIPO_DATOS, "b1", "ESCRITORIO", "DJ/24", AREA,
            "Prueba", null, "Prueba", null, "Color: NOGAL", null, com.sibim.model.Solicitud.ESTADO_PENDIENTE,
            null, null, null, null, LocalDateTime.now());
        DialogPane panel = abrir(bien(), List.of(enviada));
        assertEquals("NOGAL", ((TextField) panel.lookup("#proponeColor")).getText());
        assertTrue(textos(panel).contains("Patrimonio todavía no revisa lo que enviaste"));
        assertEquals(java.util.Map.of(), guardar(panel).datos());
    }

    @Test
    void siPatrimonioNoLoPuso_elAreaLeePorQue() throws Exception {
        DatabaseConfig.setDemoMode(false);
        var rechazada = new com.sibim.model.Solicitud("s1", com.sibim.model.Solicitud.TIPO_DATOS, "b1", "ESCRITORIO", "DJ/24", AREA,
            "Prueba", null, "Prueba", null, "Color: AZUL", null, com.sibim.model.Solicitud.ESTADO_RECHAZADA,
            "Es gris: lo vimos en la visita", null, null, null, LocalDateTime.now());
        DialogPane panel = abrir(bien(), List.of(rechazada));
        assertEquals("", ((TextField) panel.lookup("#proponeColor")).getText());
        assertTrue(textos(panel).contains("«Es gris: lo vimos en la visita»"));
    }

    @Test
    void sinServidor_niPatrimonio_noSeOfrecen() throws Exception {
        assertNull(abrir(bien()).lookup("#proponeSerie"), "en la demostración no hay a quién enviarlos");
    }

    private static String textos(DialogPane panel) {
        return panel.lookupAll(".label").stream().filter(n -> n instanceof Label).map(n -> ((Label) n).getText())
            .filter(java.util.Objects::nonNull).reduce("", (a, b) -> a + "\n" + b);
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
