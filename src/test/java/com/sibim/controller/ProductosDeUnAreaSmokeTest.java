package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.service.ProductoService;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Bienes as an área sees it (12-dic-2026): no building alone where the área filter was, and
 *  how many of its bienes still wait for its answer, with the button that opens them. */
class ProductosDeUnAreaSmokeTest extends ControllerSmokeTestBase {

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        Usuario u = new Usuario();
        u.setId("smoke-bienes-area"); u.setUsername("direccion"); u.setNombre("Dirección de prueba");
        u.setRol(Rol.DIRECCION); u.setArea("Tesorería Municipal");
        SessionManager.setCurrentUser(u);
        Parent root = new FXMLLoader(getClass().getResource("/fxml/productos.fxml")).load();
        stage.setScene(new Scene(root, 1280, 800));
        stage.show();
        stage.toFront();
    }

    @Test
    void sinFiltroDeArea_tampocoQuedaSuDibujo() {
        Node filtro = lookup("#areaFilter").queryAll().stream().findFirst().orElse(null);
        assertNotNull(filtro);
        assertFalse(filtro.isVisible());
        assertFalse(filtro.getParent().isVisible(), "el edificio no se queda solo");
        assertFalse(filtro.getParent().isManaged(), "ni su hueco");
    }

    /** 15-dic-2026: «las etiquetas a los directores y secretarios». */
    @Test
    void enMas_imprimeLasEtiquetasDeSusBienes() {
        javafx.scene.control.MenuButton mas = lookup("#btnMasBienes").query();
        javafx.scene.control.MenuItem etiquetas = mas.getItems().stream().filter(i -> "btnEtiquetasArea".equals(i.getId())).findFirst().orElseThrow();
        assertTrue(etiquetas.isVisible());
        assertEquals("Imprimir etiquetas", etiquetas.getText());
        assertFalse(mas.getItems().stream().filter(i -> "btnLoSeguro".equals(i.getId())).findFirst().orElseThrow().isVisible(),
            "lo demás de Más sigue siendo de Patrimonio");
    }

    @Test
    void elBotonDice_cuantosFaltanPorRevisar() throws Exception {
        long faltan = new ProductoService().contarPorRevisar();
        assertTrue(faltan > 0, "los del ejemplo no están revisados");
        Button b = (Button) lookup("#btnRevisarMisBienes").queryAll().iterator().next();
        for (int i = 0; i < 80 && !b.isVisible(); i++) sleep(100);
        assertTrue(b.isVisible());
        assertEquals("Revisar mis bienes · " + (faltan == 1 ? "falta 1" : "faltan " + faltan), b.getText());
    }
}
