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

class ComodatosControllerSmokeTest extends ControllerSmokeTestBase {

    private ComodatosController controller;

    private static List<com.sibim.model.Comodato> dos() {
        LocalDate hoy = LocalDate.now();
        List<com.sibim.model.Comodato> l = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) {
            com.sibim.model.Comodato c = new com.sibim.model.Comodato();
            c.setId("c" + i);
            c.setNumero("CDT-2026-00000" + (i + 1));
            c.setProductoId("b" + i);
            c.setProductoCodigo("PCB/2" + i);
            c.setProductoNombre("CAMIONETA DE PRUEBA " + i);
            c.setEntidadReceptora("Comisariado ejidal de la comunidad");
            c.setContactoNombre("ROSA DEMO");
            c.setContactoCargo("PRESIDENTA DEL COMISARIADO");
            c.setMotivo("Traslado de faenas comunitarias");
            c.setFechaInicio(hoy.minusDays(60));
            c.setFechaFin(hoy.plusDays(30));
            c.setEstado(i == 0 ? com.sibim.model.Comodato.ESTADO_VIGENTE : com.sibim.model.Comodato.ESTADO_CONCLUIDO);
            if (i == 1) c.setFechaDevolucionReal(hoy.minusDays(2));
            l.add(c);
        }
        return l;
    }

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(adminUser());
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/comodatos.fxml"));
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
        assertNotNull(lookup("#table").query(),       "table debe existir");
        assertNotNull(lookup("#btnNuevo").query(),    "btnNuevo debe existir");
        assertNotNull(lookup("#searchField").query(), "searchField debe existir");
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

    /** 3-dic-2026 («A»): the same row of filters as Préstamos; the entity with its contact below;
     *  one «Periodo» with how long is left; the count below; ⋮. */
    @Test
    void filtrosEnUnRenglon_dosLineas_yLaCuentaAbajo() throws Exception {
        javafx.scene.layout.HBox barra = lookup("#filterBar").queryAs(javafx.scene.layout.HBox.class);
        assertTrue(barra.getChildren().stream().noneMatch(n -> n instanceof javafx.scene.control.DatePicker
            || n instanceof javafx.scene.control.MenuButton));
        assertNotNull(lookup("#btnExportar").query(), "Exportar arriba");
        javafx.scene.control.TableView<?> t = lookup("#table").queryTableView();
        Thread.sleep(800);
        interact(() -> controller.onDataLoaded(dos()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> t.getItems().size() == 2);
        for (int i = 0; i < 3; i++) WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of("Bien", "Entidad", "Periodo", "Folio", "Estado"), columnas(t));
        List<String> abajo = textos(".dl-abajo");
        assertTrue(abajo.contains("ROSA DEMO · PRESIDENTA DEL COMISARIADO"), abajo.toString());
        assertTrue(abajo.contains("faltan 30 días"), abajo.toString());
        assertTrue(textos(".table-cell .cell-badge").containsAll(List.of("Vigente", "Concluido")));
        assertEquals("1 vigente · 1 concluido", lookup("#lblCuenta").queryAs(javafx.scene.control.Label.class).getText());
        assertTrue(menuDeLaTabla().contains("Restaurar columnas"));
    }
}
