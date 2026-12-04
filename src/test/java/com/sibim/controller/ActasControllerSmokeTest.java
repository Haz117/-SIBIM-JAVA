package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import org.testfx.util.WaitForAsyncUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ActasControllerSmokeTest extends ControllerSmokeTestBase {

    private ActasController controller;

    private static List<com.sibim.model.ActaEntregaRecepcion> dos() {
        List<com.sibim.model.ActaEntregaRecepcion> l = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) {
            com.sibim.model.ActaEntregaRecepcion a = new com.sibim.model.ActaEntregaRecepcion();
            a.setId("a" + i);
            a.setNumero("AER-2026-00000" + (i + 1));
            a.setAlcance(i == 0 ? com.sibim.model.ActaEntregaRecepcion.PERSONA : com.sibim.model.ActaEntregaRecepcion.MUNICIPIO);
            a.setArea("Despacho de Presidencia");
            a.setMotivo(i == 0 ? "Renuncia" : "Cambio de administración");
            a.setAdminSaliente("ANA EJEMPLO");
            a.setCargoSaliente("ASESORA TÉCNICA");
            a.setAdminEntrante("LUIS PRUEBA");
            a.setCargoEntrante("ASESOR TÉCNICO");
            a.setFechaEntrega(LocalDate.of(2026, 12, 1));
            a.setTotalBienes(i == 0 ? 14 : 2981);
            a.setValorTotal(new java.math.BigDecimal(i == 0 ? "186240.00" : "101264476.58"));
            l.add(a);
        }
        return l;
    }

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(adminUser());
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/actas.fxml"));
        Parent root = loader.load();
        controller = loader.getController();
        stage.setScene(new Scene(root, 1280, 800));
        stage.show();
        stage.toFront();
    }

    @Test
    void fxmlCarga_sinExcepcion() { /* llegar aquí = pass */ }

    @Test
    void nodosClavePresentes() {
        assertNotNull(lookup("#table").query(),        "table debe existir");
        assertNotNull(lookup("#btnNueva").query(),     "btnNueva debe existir");
        assertNotNull(lookup("#spinner").query(),      "spinner debe existir");
        assertNotNull(lookup("#lblStatTotal").query(), "lblStatTotal debe existir");
    }

    @SuppressWarnings("unchecked")
    private List<String> textos(String selector) {
        return lookup(selector).queryAll().stream().filter(javafx.scene.Node::isVisible)
            .map(n -> ((javafx.scene.control.Labeled) n).getText()).toList();
    }

    /** The table's ⋮: the columns to show and «Restaurar columnas». */
    private List<String> menuDeLaTabla() {
        clickOn((javafx.scene.Node) lookup(".show-hide-columns-button").query());
        WaitForAsyncUtils.waitForFxEvents();
        List<String> menu = javafx.stage.Window.getWindows().stream()
            .filter(w -> w instanceof javafx.scene.control.ContextMenu && w.isShowing())
            .flatMap(w -> ((javafx.scene.control.ContextMenu) w).getItems().stream())
            .map(javafx.scene.control.MenuItem::getText).filter(java.util.Objects::nonNull).toList();
        interact(() -> javafx.stage.Window.getWindows().stream()
            .filter(w -> w instanceof javafx.scene.control.ContextMenu).toList()
            .forEach(javafx.stage.Window::hide));
        return menu;
    }

    private List<String> columnas(javafx.scene.control.TableView<?> t) {
        return t.getColumns().stream().map(javafx.scene.control.TableColumn::getText).toList();
    }

    /** 3-dic-2026 («A»): what is handed over in words and with a drawing; who hands over and
     *  who receives with their cargo; the count beside the search; Exportar up; ⋮. */
    @Test
    void queSeEntrega_dosLineas_yLaCuentaJuntoAlBuscador() throws Exception {
        javafx.scene.layout.HBox barra = lookup("#filterBar").queryAs(javafx.scene.layout.HBox.class);
        assertSame(lookup("#lblCuenta").query(), barra.getChildren().get(barra.getChildren().size() - 1));
        assertTrue(barra.getChildren().stream().noneMatch(n -> n instanceof javafx.scene.control.DatePicker
            || n instanceof javafx.scene.control.MenuButton));
        javafx.scene.control.TableView<?> t = lookup("#table").queryTableView();
        Thread.sleep(800);
        interact(() -> controller.onDataLoaded(dos()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> t.getItems().size() == 2);
        for (int i = 0; i < 3; i++) WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of("Qué se entrega", "Entrega", "Recibe", "Bienes", "Folio"), columnas(t));
        assertTrue(textos(".dl-fuerte").containsAll(List.of("Los bienes de ANA EJEMPLO", "Todo el municipio")));
        List<String> abajo = textos(".dl-abajo");
        assertTrue(abajo.contains("Despacho de Presidencia · Renuncia") && abajo.contains("$101,264,476.58"), abajo.toString());
        assertTrue(textos(".dl-arriba").contains("2,981 bienes"));
        assertFalse(lookup(".dl-chip").queryAll().isEmpty(), "el dibujo de qué se entrega");
        assertEquals("2 actas", lookup("#lblCuenta").queryAs(javafx.scene.control.Label.class).getText());
        assertTrue(menuDeLaTabla().contains("Restaurar columnas"));
    }
}
