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

class PrestamosControllerSmokeTest extends ControllerSmokeTestBase {

    private PrestamosController controller;

    /** Demo mode has no préstamos: four made here (two in time, one late, one returned). */
    private static List<com.sibim.model.Prestamo> cuatro() {
        LocalDate hoy = LocalDate.now();
        List<com.sibim.model.Prestamo> l = new java.util.ArrayList<>();
        String[] estados = {"ACTIVO", "ACTIVO", "VENCIDO", "DEVUELTO"};
        int[] faltan = {12, 6, -1, -17};
        for (int i = 0; i < 4; i++) {
            com.sibim.model.Prestamo p = new com.sibim.model.Prestamo();
            p.setId("p" + i);
            p.setNumero("PRS-2026-00000" + (i + 1));
            p.setProductoId("b" + i);
            p.setProductoCodigo(i == 0 ? "RMP/70" : "RMP/7" + (i + 4));
            p.setProductoNombre("SILLAS NEGRAS CROMADAS PLEGABLES " + i);
            p.setAreaOrigen("Recursos Materiales y Patrimonio");
            p.setAreaDestino("Dirección de Salud");
            p.setResponsableNombre("ANA EJEMPLO");
            p.setResponsableCargo("COORDINADORA DE PROMOCIÓN DE LA SALUD");
            p.setMotivo("Jornada de vacunación");
            p.setEstado(estados[i]);
            p.setFechaPrestamo(hoy.minusDays(20));
            p.setFechaDevolucionPrevista(hoy.plusDays(faltan[i]));
            if (i == 3) p.setFechaDevolucionReal(hoy.minusDays(20));
            l.add(p);
        }
        return l;
    }

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(adminUser());
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/prestamos.fxml"));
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
        assertNotNull(lookup("#btnKanban").query(),   "btnKanban debe existir");
        assertNotNull(lookup("#estadoFilter").query(),"estadoFilter debe existir");
    }

    @Test
    void btnDevolver_deshabilitado_sinSeleccion() {
        // Sin fila seleccionada, devolver no debe estar disponible
        javafx.scene.control.Button btn = lookup("#btnDevolver").queryAs(javafx.scene.control.Button.class);
        assertNotNull(btn, "btnDevolver debe existir");
        org.junit.jupiter.api.Assertions.assertTrue(btn.isDisabled(),
            "btnDevolver debe estar deshabilitado cuando no hay selección");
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

    /** 3-dic-2026 («A», as Resguardos): estado, área, periodo and «Vista Kanban» in the row of the
     *  search; Exportar up; two lines a row; the estado in a word; the count below; ⋮. */
    @Test
    void filtrosEnUnRenglon_dosLineas_yLaCuentaAbajo() throws Exception {
        javafx.scene.layout.HBox barra = lookup("#filterBar").queryAs(javafx.scene.layout.HBox.class);
        assertSame(lookup("#btnKanban").query(), barra.getChildren().get(barra.getChildren().size() - 1),
            "«Vista Kanban» al final del renglón");
        assertTrue(barra.getChildren().stream().noneMatch(n -> n instanceof javafx.scene.control.DatePicker
            || n instanceof javafx.scene.control.MenuButton), "sin fechas sueltas, Exportar ni «Columnas» en el renglón");
        // Each list sits in its box with its drawing (4-dic-2026): looked for inside the row.
        assertTrue(barra.lookupAll(".combo-box").stream().anyMatch(n -> n instanceof javafx.scene.control.ComboBox<?> c
            && c.getItems().contains(MovimientosController.ENTRE_FECHAS)), "el periodo");
        assertNotNull(lookup("#btnExportar").query(), "Exportar arriba");

        javafx.scene.control.TableView<?> t = lookup("#table").queryTableView();
        Thread.sleep(800);   // its own load (empty in demo) first
        interact(() -> controller.onDataLoaded(cuatro()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> t.getItems().size() == 4);
        for (int i = 0; i < 3; i++) WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of("Bien", "Prestado a", "Responsable", "Se devuelve", "Folio", "Estado"), columnas(t));
        List<String> palabras = textos(".table-cell .cell-badge");
        assertTrue(palabras.containsAll(List.of("Prestado", "Vencido", "Devuelto")), palabras.toString());
        List<String> abajo = textos(".dl-abajo");
        assertTrue(abajo.contains("faltan 12 días") && abajo.contains("venció ayer"), abajo.toString());
        assertTrue(abajo.stream().anyMatch(x -> x.equals("de Recursos Materiales y Patrimonio")), abajo.toString());
        assertTrue(textos(".dl-codigo").contains("RMP/70"));
        assertEquals("2 prestados · 1 vencido · 1 devuelto",
            lookup("#lblCuenta").queryAs(javafx.scene.control.Label.class).getText());
        List<String> menu = menuDeLaTabla();
        assertTrue(menu.contains("Columnas que se ven") && menu.contains("Restaurar columnas"), menu.toString());
    }

    /** 4-dic-2026: the tabs are the estado list — choosing one sets the other, each with its number. */
    @Test
    @SuppressWarnings("unchecked")
    void lasPestanas_vanConLaListaDeEstado() throws Exception {
        javafx.scene.control.TableView<?> t = lookup("#table").queryTableView();
        javafx.scene.control.ComboBox<String> estado = lookup("#estadoFilter").queryComboBox();
        Thread.sleep(800);
        interact(() -> controller.onDataLoaded(cuatro()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> t.getItems().size() == 4);
        assertEquals("4", controller.numeroDePestana(BaseDocumentController.TODOS_LOS_ESTADOS));
        assertEquals("2", controller.numeroDePestana(PrestamosController.PRESTADOS));
        assertEquals("1", controller.numeroDePestana(PrestamosController.VENCIDOS));
        assertEquals("1", controller.numeroDePestana(PrestamosController.DEVUELTOS));
        javafx.scene.control.ToggleButton vencidos = lookup("#pestanas").queryAs(javafx.scene.layout.HBox.class)
            .getChildren().stream().map(n -> (javafx.scene.control.ToggleButton) n)
            .filter(b -> PrestamosController.VENCIDOS.equals(b.getUserData())).findFirst().orElseThrow();
        try {
            interact(() -> vencidos.setSelected(true));
            WaitForAsyncUtils.waitForFxEvents();
            assertEquals(PrestamosController.VENCIDOS, estado.getValue(), "la lista sigue a la pestaña");
            assertEquals(List.of("PRS-2026-000003"),
                t.getItems().stream().map(p -> ((com.sibim.model.Prestamo) p).getNumero()).toList());
            interact(() -> estado.setValue(PrestamosController.DEVUELTOS));
            WaitForAsyncUtils.waitForFxEvents();
            assertEquals(PrestamosController.DEVUELTOS, controller.pestanaElegida(), "la pestaña sigue a la lista");
            assertEquals(1, t.getItems().size());
            assertEquals("4", controller.numeroDePestana(BaseDocumentController.TODOS_LOS_ESTADOS),
                "los números no cambian con la pestaña");
        } finally {
            interact(() -> estado.setValue(BaseDocumentController.TODOS_LOS_ESTADOS));
        }
    }
}
