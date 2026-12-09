package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Smoke test for MovimientosController — this controller has no test coverage
 * despite being one of the largest in the app (paginación, filtros, chips de
 * tipo, exportación en un solo archivo de 1000+ líneas). This does not cover
 * that surface exhaustively; it only guards the load path (table gets
 * populated from demo data) and the most basic filter interaction, so a
 * future refactor has at least one tripwire against an obviously broken
 * screen.
 */
class MovimientosControllerSmokeTest extends ApplicationTest {

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(new Usuario(
            "test-admin", "admin.test", "hash",
            "Admin Test", "Administrador", Rol.ADMIN, null,
            LocalDateTime.now()));

        FXMLLoader loader = new FXMLLoader(
            getClass().getResource("/fxml/movimientos.fxml"));
        Parent root = loader.load();
        stage.setScene(new Scene(root, 1200, 760));
        stage.show();
        stage.toFront();
    }

    @Override
    public void stop() throws Exception {
        super.stop();
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    private TableView<?> table() {
        return lookup(".table-view").queryTableView();
    }

    // TestFX keeps a single Stage/controller instance alive across every
    // @Test in this class (start() runs once), so tests that mutate shared
    // UI state (like typing into the search field) must clean up after
    // themselves — otherwise a later test sees the mutated state instead of
    // a fresh load.

    @Test
    void alCargar_tablaYEstadisticasSePueblanConDatosDemo() throws Exception {
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS,
            () -> !table().getItems().isEmpty());
        assertFalse(table().getItems().isEmpty(),
            "La tabla de movimientos debe poblarse con datos demo al cargar");

        Label lblTotal = lookup("#lblStatTotalMov").queryAs(Label.class);
        assertNotNull(lblTotal);
        assertFalse(lblTotal.getText().isBlank(),
            "La tarjeta de total de movimientos debe mostrar un valor tras cargar");
    }

    @Test
    void buscar_filtraLaTablaYLimpiarLaRestaura() throws Exception {
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS,
            () -> !table().getItems().isEmpty());
        int totalInicial = table().getItems().size();
        assertTrue(totalInicial > 0, "Debia haber datos antes de filtrar");

        TextField search = lookup("#searchField").queryAs(TextField.class);
        try {
            interact(() -> search.setText("producto-que-no-existe-xyz-123"));
            WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS,
                () -> table().getItems().isEmpty());
            assertTrue(table().getItems().isEmpty(),
                "Una busqueda sin coincidencias debe dejar la tabla vacia");
        } finally {
            // Restore shared state for any test that runs after this one.
            interact(() -> search.setText(""));
            WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS,
                () -> !table().getItems().isEmpty());
        }
    }

    /** 3-dic-2026 (the «A» she chose): the filters in one row, the periodo as a list whose
     *  «Entre fechas…» opens the two dates, no «Quién» column (it goes under the hour) and
     *  every row as tall as the others. */
    @Test
    @SuppressWarnings("unchecked")
    void filtrosEnUnRenglon_yRenglonesParejos() throws Exception {
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> !table().getItems().isEmpty());
        javafx.scene.Node barra = lookup("#filterBar").query();
        assertInstanceOf(javafx.scene.layout.HBox.class, barra, "los filtros en un solo renglón");

        javafx.scene.control.ComboBox<String> periodo = lookup("#periodoFilter").queryComboBox();
        javafx.scene.Node fechas = lookup("#fechasBox").query();
        // Looked up before the period changes: changing it reloads the table, and a lookup
        // from this thread while the FX thread rebuilds the rows can trip over a list in flux.
        javafx.scene.control.DatePicker desde = lookup("#desdeFilter").queryAs(javafx.scene.control.DatePicker.class);
        assertFalse(fechas.isVisible(), "sin «Entre fechas…» no se ven Desde y Hasta");
        try {
            interact(() -> periodo.setValue(MovimientosController.ENTRE_FECHAS));
            assertTrue(fechas.isVisible(), "«Entre fechas…» enseña Desde y Hasta");
            interact(() -> periodo.setValue(MovimientosController.HOY));
            assertFalse(fechas.isVisible());
            assertEquals(java.time.LocalDate.now(), desde.getValue());
        } finally {
            interact(() -> periodo.setValue(MovimientosController.TODO_EL_HISTORIAL));
            WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> !table().getItems().isEmpty());
        }

        assertTrue(table().getColumns().stream().noneMatch(c -> "Quién".equals(c.getText())));
        WaitForAsyncUtils.waitForFxEvents();
        java.util.List<Double> altos = WaitForAsyncUtils.asyncFx(() -> lookup(".table-row-cell").queryAll().stream()
            .filter(n -> ((javafx.scene.control.TableRow<?>) n).getItem() != null)
            .map(n -> n.getBoundsInParent().getHeight()).toList()).get(15, TimeUnit.SECONDS);
        assertFalse(altos.isEmpty());
        double min = altos.stream().mapToDouble(Double::doubleValue).min().orElseThrow();
        double max = altos.stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        assertTrue(max - min < 1, "renglones de distinto alto: " + altos);
        // Estado says a word on every row.
        for (javafx.scene.Node n : WaitForAsyncUtils.<java.util.List<javafx.scene.Node>>asyncFx(() -> java.util.List.copyOf(lookup(".table-cell .cell-badge").queryAll())).get(15, TimeUnit.SECONDS))
            assertFalse(((Label) n).getText().isBlank());
    }

    /** The table's ⋮ holds what the row of buttons above it had: «Agregar o quitar piezas» and
     *  «Restaurar columnas», with the columns to show. */
    @Test
    void elMenuDeLaTabla_tieneLoQueEstabaArriba() throws Exception {
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> !table().getItems().isEmpty());
        javafx.scene.Node esquina = lookup(".show-hide-columns-button").query();
        assertNotNull(esquina);
        clickOn(esquina);
        WaitForAsyncUtils.waitForFxEvents();
        java.util.List<String> textos = javafx.stage.Window.getWindows().stream()
            .filter(w -> w instanceof javafx.scene.control.ContextMenu && w.isShowing())
            .flatMap(w -> ((javafx.scene.control.ContextMenu) w).getItems().stream())
            .map(javafx.scene.control.MenuItem::getText).filter(java.util.Objects::nonNull).toList();
        try {
            assertTrue(textos.stream().anyMatch(t -> t.startsWith("Agregar o quitar piezas")), textos.toString());
            assertTrue(textos.contains("Restaurar columnas"), textos.toString());
            assertTrue(textos.contains("Columnas que se ven"), textos.toString());
        } finally {
            interact(() -> javafx.stage.Window.getWindows().stream()
                .filter(w -> w instanceof javafx.scene.control.ContextMenu).toList()
                .forEach(javafx.stage.Window::hide));
        }
    }
}
