package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import org.testfx.util.WaitForAsyncUtils;

import static org.junit.jupiter.api.Assertions.*;

class CategoriasControllerSmokeTest extends ControllerSmokeTestBase {

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(adminUser());
        Parent root = new FXMLLoader(getClass().getResource("/fxml/categorias.fxml")).load();
        stage.setScene(new Scene(root, 1280, 800));
        stage.show();
        stage.toFront();
    }

    @Test
    void fxmlCarga_sinExcepcion() { /* llegar aquí = pass */ }

    @Test
    void nodosClavePresentes() {
        assertNotNull(lookup("#table").query(),       "table debe existir");
        assertNotNull(lookup("#btnNueva").query(),    "btnNueva debe existir");
        assertNotNull(lookup("#searchField").query(), "searchField debe existir");
        assertNotNull(lookup("#lblTotal").query(),    "lblTotal debe existir");
    }

    /** 3-dic-2026 («A»): «Categoría» (icon, name, partida) and «Bienes»; the table as tall as
     *  its rows, the count beside the search and «Restaurar columnas» in the ⋮. */
    @Test
    void dosColumnas_yLaTablaMideLoQueSusRenglones() throws Exception {
        TableView<?> t = lookup("#table").queryTableView();
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> !t.getItems().isEmpty());
        for (int i = 0; i < 4; i++) WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of("Categoría", "Bienes"), t.getColumns().stream().map(TableColumn::getText).toList());

        List<javafx.scene.Node> filas = lookup(".table-row-cell").queryAll().stream()
            .filter(n -> ((TableRow<?>) n).getItem() != null).toList();
        assertEquals(t.getItems().size(), filas.size(), "se ven todas");
        double fila = filas.get(0).getBoundsInLocal().getHeight();
        javafx.scene.Node titulos = t.lookup(".column-header-background");
        double justo = titulos.getBoundsInLocal().getHeight() + t.getItems().size() * fila;
        assertTrue(t.getHeight() <= justo + 8, "sin hueco abajo: " + t.getHeight() + " para " + justo);
        assertTrue(t.lookupAll(".scroll-bar").stream()
            .noneMatch(b -> b.isVisible() && ((javafx.scene.control.ScrollBar) b).getOrientation()
                == javafx.geometry.Orientation.VERTICAL), "sin barra para bajar");

        String cuenta = lookup("#lblTotal").queryAs(Label.class).getText();
        assertTrue(cuenta.matches("[0-9]+ categorías? · [0-9,]+ bienes?"), cuenta);
        // The name and its partida under it.
        List<String> textos = lookup(".cat-partida").queryAll().stream().map(n -> ((Label) n).getText()).toList();
        assertFalse(textos.isEmpty());

        javafx.scene.Node esquina = lookup(".show-hide-columns-button").query();
        clickOn(esquina);
        WaitForAsyncUtils.waitForFxEvents();
        List<String> menu = javafx.stage.Window.getWindows().stream()
            .filter(w -> w instanceof javafx.scene.control.ContextMenu && w.isShowing())
            .flatMap(w -> ((javafx.scene.control.ContextMenu) w).getItems().stream())
            .map(javafx.scene.control.MenuItem::getText).filter(java.util.Objects::nonNull).toList();
        interact(() -> javafx.stage.Window.getWindows().stream()
            .filter(w -> w instanceof javafx.scene.control.ContextMenu).toList()
            .forEach(javafx.stage.Window::hide));
        assertTrue(menu.contains("Restaurar columnas"), menu.toString());
    }

    @Test
    void laPartida_yLaDescripcionQueSiDiceAlgo() {
        assertEquals("Partida 511 · 1.2.4.1.1.511", CategoriasController.partida("1.2.4.1.1.511"));
        assertEquals("CONAC 1.2.4.8", CategoriasController.partida("1.2.4.8"));
        assertEquals("Sin partida", CategoriasController.partida(" "));
        assertFalse(CategoriasController.descripcionPropia("Partida 515 del clasificador CONAC (1.2.4.1.5.515)"));
        assertTrue(CategoriasController.descripcionPropia("Animales y plantas del municipio"));
        assertFalse(CategoriasController.descripcionPropia(null));
    }
}
