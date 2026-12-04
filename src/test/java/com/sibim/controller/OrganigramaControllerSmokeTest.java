package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class OrganigramaControllerSmokeTest extends ControllerSmokeTestBase {

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(adminUser());
        Parent root = new FXMLLoader(getClass().getResource("/fxml/organigrama.fxml")).load();
        stage.setScene(new Scene(root, 1280, 800));
        stage.show();
        stage.toFront();
    }

    @Test
    void fxmlCarga_sinExcepcion() { /* llegar aquí = pass */ }

    @Test
    void nodosClavePresentes() {
        assertNotNull(lookup("#orgTree").query(),       "orgTree debe existir");
        assertNotNull(lookup("#searchField").query(),   "searchField debe existir");
        assertNotNull(lookup("#spinner").query(),       "spinner debe existir");
        assertNotNull(lookup("#lblStatAreas").query(),  "lblStatAreas debe existir");
    }

    /** 3-dic-2026: the Tarjetas fill the width, three across, and a row's cards are all as tall
     *  as the tallest (they were of every height, with a gap on the right). */
    @Test
    void tarjetas_parejasYDeTresEnTres() throws Exception {
        javafx.scene.control.ToggleButton cards = lookup("#btnVistaCards").queryAs(javafx.scene.control.ToggleButton.class);
        interact(cards::fire);
        org.testfx.util.WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS,
            () -> lookup(".org-tarjeta").queryAll().size() > 1);
        org.testfx.util.WaitForAsyncUtils.waitForFxEvents();

        List<javafx.scene.Node> tarjetas = List.copyOf(lookup(".org-tarjeta").queryAll());
        javafx.scene.layout.GridPane rejilla = (javafx.scene.layout.GridPane) tarjetas.get(0).getParent();
        assertEquals(3, rejilla.getColumnConstraints().size(), "tres por renglón a 1280 px");
        Map<Integer, List<Double>> altos = tarjetas.stream().collect(Collectors.groupingBy(
            n -> javafx.scene.layout.GridPane.getRowIndex(n), Collectors.mapping(n -> n.getBoundsInParent().getHeight(), Collectors.toList())));
        altos.forEach((fila, hs) -> assertEquals(hs.get(0), hs.stream().mapToDouble(Double::doubleValue).max().orElseThrow(), 0.5,
            "el renglón " + fila + " tiene tarjetas de distinto alto: " + hs));
        // Each count says what it is: no badge is a bare number.
        for (javafx.scene.Node n : lookup(".org-tarjeta-insignia").queryAll())
            assertTrue(((javafx.scene.control.Label) n).getText().matches(".*[a-z].*"), ((javafx.scene.control.Label) n).getText());
    }
}
