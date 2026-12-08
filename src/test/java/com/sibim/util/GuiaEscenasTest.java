package com.sibim.util;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
import javafx.animation.Animation;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** The animations of the guides: every step keeps its own, and they are shown without one ending up
 *  moving for nobody. */
class GuiaEscenasTest extends ApplicationTest {

    private StackPane raiz;

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        raiz = new StackPane();
        Scene s = new Scene(raiz, 1280, 800);
        s.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        stage.setScene(s);
        stage.show();
    }

    @AfterEach
    void salir() {
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    /** The titles of every step of every guide, for an account of Patrimonio, one of a secretaría
     *  (it registers bienes, 8-dic-2026) and one of a dirección. */
    private static Set<String> titulos() {
        Set<String> t = new HashSet<>();
        for (Rol rol : new Rol[]{Rol.ADMIN, Rol.SECRETARIO, Rol.DIRECCION}) {
            Usuario u = new Usuario();
            u.setId("escenas-" + rol); u.setUsername("escenas-" + rol); u.setNombre("Ana Prueba"); u.setRol(rol);
            if (rol == Rol.DIRECCION) u.setCargo(com.sibim.service.CuentasAreaService.CARGO_COMPARTIDA);
            SessionManager.setCurrentUser(u);
            TutorialGuias.disponibles().forEach(g -> g.pasos().forEach(p -> t.add(p.title())));
            TutorialGuias.novedades().pasos().forEach(p -> t.add(p.title()));
        }
        return t;
    }

    /** A step renamed would lose its animation without anyone noticing. */
    @Test
    void cadaPasoTieneSuAnimacion_yNingunaEsDeUnPasoQueYaNoEsta() {
        Set<String> pasos = titulos();
        Set<String> sinEscena = new TreeSet<>();
        for (String p : pasos) if (GuiaEscenas.de(p) == null) sinEscena.add(p);
        assertEquals(Set.of(), sinEscena, "pasos sin animación");
        Set<String> sobran = new TreeSet<>(GuiaEscenas.titulos());
        sobran.removeAll(pasos);
        sobran.remove("Bienvenido a SIBIM");   // «¡Hola, …!» when the account has a name
        assertEquals(Set.of(), sobran, "animaciones de pasos que ya no están");
    }

    /** Short enough to be watched; as they end, no text is cut or out of the board. */
    @Test
    void todasSeDibujan_cabenYDuranPoco() {
        Set<String> cortados = new TreeSet<>();
        for (String t : GuiaEscenas.titulos()) {
            interact(() -> {
                GuiaEscena e = GuiaEscenas.de(t);
                assertTrue(e.dura() > 1000 && e.dura() < 9000, t + ": " + e.dura());
                GuiaEscena.Vista v = e.vista(false);
                raiz.getChildren().setAll(v);
                raiz.applyCss();
                raiz.layout();
                Node tablero = v.lookup(".tutorial-escena");
                for (Node n : v.lookupAll(".label")) {
                    if (!(n instanceof Label l) || !seVe(l) || l.getText() == null || l.getText().isBlank()) continue;
                    if (l.lookup(".text") instanceof javafx.scene.text.Text x && !x.getText().equals(l.getText())) cortados.add(t + ": " + l.getText());
                    var b = tablero.sceneToLocal(l.localToScene(l.getLayoutBounds()));
                    if (b.getMinX() < -1 || b.getMinY() < -6 || b.getMaxX() > GuiaEscena.W + 2 || b.getMaxY() > GuiaEscena.H + 6) cortados.add(t + " (fuera): " + l.getText() + " " + b);
                }
            });
        }
        assertEquals(Set.of(), cortados);
    }

    private static boolean seVe(Node n) {
        for (Node p = n; p != null; p = p.getParent()) if (p.getOpacity() < 0.05 || !p.isVisible()) return false;
        return true;
    }

    @Test
    void seVe_sePausa_yAlSalirDeLaPantallaYaNoSeMueve() throws Exception {
        GuiaEscena.Vista[] v = new GuiaEscena.Vista[1];
        interact(() -> {
            v[0] = GuiaEscenas.de("1. Una cosa a otra persona").vista(true);
            raiz.getChildren().setAll(v[0]);
        });
        var f = GuiaEscena.Vista.class.getDeclaredField("linea");
        f.setAccessible(true);
        Timeline linea = (Timeline) f.get(v[0]);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> linea.getStatus() == Animation.Status.RUNNING);
        Button ver = (Button) v[0].lookup(".tutorial-escena-ver");
        assertEquals("Pausar la animación", ver.getAccessibleText());
        interact(ver::fire);
        assertEquals(Animation.Status.PAUSED, linea.getStatus());
        assertEquals("Seguir con la animación", ver.getAccessibleText());
        interact(ver::fire);
        assertEquals(Animation.Status.RUNNING, linea.getStatus());
        interact(() -> raiz.getChildren().clear());
        assertEquals(Animation.Status.STOPPED, linea.getStatus());
    }

    /** With animations off it is its last frame: who has the chair now. */
    @Test
    void sinAnimaciones_seVeComoTermina() {
        interact(() -> {
            GuiaEscena.Vista v = GuiaEscenas.de("1. Una cosa a otra persona").vista(false);
            raiz.getChildren().setAll(v);
            assertTrue(v.lookupAll(".label").stream().anyMatch(n -> n instanceof Label l && "LUIS PRUEBA".equals(l.getText()) && l.getOpacity() == 1 && !visibleEnCampo(l)), "la persona nueva");
            assertTrue(v.lookupAll(".label").stream().noneMatch(n -> n instanceof Label l && "ANA EJEMPLO".equals(l.getText()) && l.getOpacity() > 0));
            assertEquals("Ver la animación", ((Button) v.lookup(".tutorial-escena-ver")).getAccessibleText());
        });
    }

    private static boolean visibleEnCampo(Label l) {
        return l.getParent() != null && l.getParent().getOpacity() == 0;
    }

    @Test
    void laTarjetaLaTrae_yEnUnaVentanaBajaNo() throws Exception {
        titulos();   // leaves an account in
        Platform.runLater(() -> TutorialOverlay.buildAndShow(raiz, TutorialGuias.disponibles().get(0)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-card") != null);
        WaitForAsyncUtils.waitForFxEvents();
        assertNotNull(raiz.lookup(".tutorial-escena"));
        interact(() -> javafx.event.Event.fireEvent(raiz, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
            javafx.scene.input.KeyCode.ESCAPE, false, false, false, false)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-card") == null);
        interact(() -> raiz.getScene().getWindow().setHeight(560));
        WaitForAsyncUtils.waitForFxEvents();
        Platform.runLater(() -> TutorialOverlay.buildAndShow(raiz, TutorialGuias.disponibles().get(0)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-card") != null);
        WaitForAsyncUtils.waitForFxEvents();
        assertNull(raiz.lookup(".tutorial-escena"), "sin lugar, se quedan sus puntos");
        interact(() -> javafx.event.Event.fireEvent(raiz, new javafx.scene.input.KeyEvent(javafx.scene.input.KeyEvent.KEY_PRESSED, "", "",
            javafx.scene.input.KeyCode.ESCAPE, false, false, false, false)));
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> raiz.lookup(".tutorial-card") == null);
    }
}
