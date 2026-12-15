package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.service.ProductoService;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Alertas as an área sees it (12-dic-2026): «Pendientes» counts what the list below shows — its
 *  labels to confirm — with the button that opens them, and no column repeating its own área. */
class AlertasDeUnAreaSmokeTest extends ControllerSmokeTestBase {

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        Usuario u = new Usuario();
        u.setId("smoke-alertas-area"); u.setUsername("direccion"); u.setNombre("Dirección de prueba");
        u.setRol(Rol.DIRECCION); u.setArea("Tesorería Municipal");
        SessionManager.setCurrentUser(u);
        Parent root = new FXMLLoader(getClass().getResource("/fxml/alertas.fxml")).load();
        stage.setScene(new Scene(root, 1280, 800));
        stage.show();
        stage.toFront();
    }

    @Test
    void pendientes_diceLoMismoQueSuLista_yAbreLasEtiquetas() throws Exception {
        long sinConfirmar = new ProductoService().getAll().stream()
            .filter(p -> p.getFechaBaja() == null && !p.isEtiquetado()).count();
        TableView<?> tabla = (TableView<?>) lookup("#tablePatrimoniales").queryAll().iterator().next();
        for (int i = 0; i < 80 && tabla.getItems().isEmpty(); i++) sleep(100);
        sleep(900);   // the figure counts up
        assertEquals(String.valueOf(sinConfirmar), lookup("#lblSumPendientes").<Label>query().getText());

        Node tarjeta = lookup("#statCardPendientesSum").query();
        interact(() -> tarjeta.getOnMouseClicked().handle(null));
        assertEquals(sinConfirmar > 0, lookup("#btnConfirmarEtiquetas").query().isVisible());
        // 15-dic-2026: and before confirming them, the área prints them.
        assertEquals(sinConfirmar > 0, lookup("#btnImprimirEtiquetas").query().isVisible());
        if (new ProductoService().getAll().stream().map(Producto::getArea).distinct().count() == 1)
            assertFalse(tabla.getColumns().stream().filter(c -> "colPendientesArea".equals(c.getId()))
                .findFirst().orElseThrow().isVisible(), "es la misma en todos los renglones");
    }
}
