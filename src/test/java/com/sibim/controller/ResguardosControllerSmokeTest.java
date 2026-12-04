package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ResguardosControllerSmokeTest extends ControllerSmokeTestBase {

    private ResguardosController controller;

    /** Demo mode has no resguardos: three made here, one of them cancelled. */
    private static List<com.sibim.model.Resguardo> tres() {
        List<com.sibim.model.Resguardo> l = new java.util.ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            com.sibim.model.Resguardo r = new com.sibim.model.Resguardo();
            r.setId("r" + i);
            r.setNumero("RSG-2026-00000" + i);
            r.setResguardanteNombre("PERSONA DE PRUEBA " + i);
            r.setResguardanteCargo(i == 2 ? null : "CARGO DE PRUEBA");
            r.setResguardanteArea("Área de prueba");
            r.setCreadoEn(java.time.LocalDateTime.of(2026, 12, i, 10, 0));
            List<com.sibim.model.ResguardoItem> items = new java.util.ArrayList<>();
            for (int k = 0; k < i * 4; k++) {
                com.sibim.model.ResguardoItem it = new com.sibim.model.ResguardoItem();
                it.setProductoCodigo("PRU/" + k);
                it.setProductoNombre("ESCRITORIO DE MADERA CON CAJONES Y CUBIERTA DE CRISTAL NÚMERO " + k);
                if (i == 2) it.setTemporalDe("OTRA PERSONA · CARGO");
                items.add(it);
            }
            r.setItems(items);
            if (i == 3) r.setEstado(com.sibim.model.Resguardo.ESTADO_CANCELADO);
            l.add(r);
        }
        return l;
    }

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(adminUser());
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/resguardos.fxml"));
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
        assertNotNull(lookup("#btnNuevo").query(),     "btnNuevo debe existir");
        assertNotNull(lookup("#searchField").query(),  "searchField debe existir");
        assertNotNull(lookup("#spinner").query(),      "spinner debe existir");
    }

    @Test
    void btnCancelar_deshabilitado_sinSeleccion() {
        javafx.scene.control.Button btn = lookup("#btnCancelar").queryAs(javafx.scene.control.Button.class);
        assertNotNull(btn, "btnCancelar debe existir");
        assertTrue(btn.isDisabled(), "btnCancelar debe estar deshabilitado cuando no hay selección");
    }

    @SuppressWarnings("unchecked")
    private javafx.scene.control.ComboBox<String> periodo() {
        return (javafx.scene.control.ComboBox<String>) lookup("#filterBar").queryAs(javafx.scene.layout.HBox.class)
            .lookupAll(".combo-box").stream()
            .filter(n -> n instanceof javafx.scene.control.ComboBox<?> c && c.getItems().contains(MovimientosController.ENTRE_FECHAS))
            .findFirst().orElseThrow();
    }

    /** 3-dic-2026 («A»): search, área and periodo in one row; Exportar up in the header;
     *  «Entre fechas…» opens the dates in a second row; «Columnas» went to the ⋮. 4-dic-2026:
     *  «Ver cancelados» became the tabs over the table. */
    @Test
    void filtrosEnUnRenglon_yExportarArriba() throws Exception {
        javafx.scene.layout.HBox barra = lookup("#filterBar").queryAs(javafx.scene.layout.HBox.class);
        assertTrue(barra.getChildren().stream().noneMatch(n -> n instanceof javafx.scene.control.CheckBox),
            "sin la casilla «Ver cancelados»: ahora es una pestaña");
        assertEquals(List.of("Vigentes", "Con temporales", "Cancelados"),
            lookup("#pestanas").queryAs(javafx.scene.layout.HBox.class).getChildren().stream()
                .map(n -> ((javafx.scene.control.ToggleButton) n).getText()).toList());
        assertTrue(barra.getChildren().stream().noneMatch(n -> n instanceof javafx.scene.control.DatePicker
            || n instanceof javafx.scene.control.MenuButton), "sin fechas sueltas ni «Columnas» en el renglón");
        assertNotNull(lookup("#btnExportar").query(), "Exportar arriba");

        javafx.scene.Node fechas = lookup("#fechasBox").query();
        assertFalse(fechas.isVisible());
        javafx.scene.control.ComboBox<String> p = periodo();
        try {
            interact(() -> p.setValue(MovimientosController.ENTRE_FECHAS));
            assertTrue(fechas.isVisible(), "«Entre fechas…» enseña las dos fechas");
            interact(() -> p.setValue(MovimientosController.HOY));
            assertFalse(fechas.isVisible());
            javafx.scene.control.DatePicker desde = (javafx.scene.control.DatePicker)
                ((javafx.scene.layout.HBox) fechas).getChildren().stream()
                    .filter(n -> n instanceof javafx.scene.control.DatePicker).findFirst().orElseThrow();
            assertEquals(java.time.LocalDate.now(), desde.getValue());
        } finally {
            interact(() -> p.setValue(MovimientosController.TODO_EL_HISTORIAL));
        }
    }

    /** Two lines a row, all as tall; Estado in a word; the count in the bar below. */
    @Test
    void renglonesParejos_estadoEnPalabras_yLaCuentaAbajo() throws Exception {
        javafx.scene.control.TableView<?> t = lookup("#table").queryTableView();
        Thread.sleep(800);   // its own load (empty in demo) first
        interact(() -> controller.onDataLoaded(tres()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> !t.getItems().isEmpty());
        for (int i = 0; i < 3; i++) WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of("Resguardante", "Área", "Bienes", "Folio", "Estado"),
            t.getColumns().stream().map(javafx.scene.control.TableColumn::getText).toList());
        List<Double> altos = lookup(".table-row-cell").queryAll().stream()
            .filter(n -> ((javafx.scene.control.TableRow<?>) n).getItem() != null)
            .map(n -> n.getBoundsInParent().getHeight()).toList();
        assertFalse(altos.isEmpty());
        double min = altos.stream().mapToDouble(Double::doubleValue).min().orElseThrow();
        double max = altos.stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        assertTrue(max - min < 1, "renglones de distinto alto: " + altos);
        for (javafx.scene.Node n : lookup(".table-cell .cell-badge").queryAll())
            assertTrue(((javafx.scene.control.Label) n).getText().matches("Vigente|Cancelado|Encargado|[0-9]+ temporal(es)?"),
                ((javafx.scene.control.Label) n).getText());
        List<String> palabras = lookup(".table-cell .cell-badge").queryAll().stream()
            .map(n -> ((javafx.scene.control.Label) n).getText()).toList();
        assertTrue(palabras.contains("Vigente") && palabras.contains("Encargado"), palabras.toString());
        assertEquals(2, t.getItems().size(), "el cancelado se ve solo en su pestaña");
        assertTrue(lookup(".resg-y-mas").queryAll().stream()
            .anyMatch(n -> n.isVisible() && "y 3 más".equals(((javafx.scene.control.Label) n).getText())));
        assertEquals("2 vigentes · 1 cancelado",
            lookup("#lblCuenta").queryAs(javafx.scene.control.Label.class).getText());
    }

    /** 4-dic-2026: «Vigentes 2 · Con temporales 1 · Cancelados 1»; each tab shows its own. */
    @Test
    void lasPestanas_conSuNumero() throws Exception {
        javafx.scene.control.TableView<?> t = lookup("#table").queryTableView();
        Thread.sleep(800);
        interact(() -> controller.onDataLoaded(tres()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> !t.getItems().isEmpty());
        assertEquals("2", controller.numeroDePestana(ResguardosController.VIGENTES));
        assertEquals("1", controller.numeroDePestana(ResguardosController.CON_TEMPORALES));
        assertEquals("1", controller.numeroDePestana(ResguardosController.CANCELADOS));
        try {
            elegir(ResguardosController.CANCELADOS);
            assertEquals(List.of("RSG-2026-000003"), numeros(t));
            elegir(ResguardosController.CON_TEMPORALES);
            assertEquals(List.of("RSG-2026-000002"), numeros(t));
            interact(controller::clearFilters);
            assertEquals(ResguardosController.VIGENTES, controller.pestanaElegida(), "Limpiar vuelve a Vigentes");
            assertEquals(2, t.getItems().size());
        } finally {
            elegir(ResguardosController.VIGENTES);
        }
    }

    private void elegir(String clave) {
        javafx.scene.control.ToggleButton b = lookup("#pestanas").queryAs(javafx.scene.layout.HBox.class)
            .getChildren().stream().map(n -> (javafx.scene.control.ToggleButton) n)
            .filter(n -> clave.equals(n.getUserData())).findFirst().orElseThrow();
        interact(() -> b.setSelected(true));
        WaitForAsyncUtils.waitForFxEvents();
    }

    private static List<String> numeros(javafx.scene.control.TableView<?> t) {
        return t.getItems().stream().map(r -> ((com.sibim.model.Resguardo) r).getNumero()).toList();
    }

    @Test
    void lasPalabras() {
        com.sibim.model.Resguardo r = new com.sibim.model.Resguardo();
        com.sibim.model.ResguardoItem a = new com.sibim.model.ResguardoItem();
        a.setProductoCodigo("PRES/47"); a.setProductoNombre("ESCRITORIO");
        com.sibim.model.ResguardoItem b = new com.sibim.model.ResguardoItem();
        b.setProductoCodigo("PRES/48"); b.setProductoNombre("SILLA");
        r.setItems(new java.util.ArrayList<>(List.of(a, b)));
        assertEquals("Vigente", ResguardosController.estadoDe(r).palabra());
        r.setEstado(com.sibim.model.Resguardo.ESTADO_CANCELADO);
        assertEquals("Cancelado", ResguardosController.estadoDe(r).palabra());
        assertEquals("PRES/47 ESCRITORIO", ResguardosController.bienEnUnaLinea(a));
        assertEquals("PRES/47 ESCRITORIO\ny 1 más", ResguardosController.listaDeBienes(r.getItems(), 1));
        assertEquals("1 dic 2026", ResguardosController.fechaCorta(java.time.LocalDate.of(2026, 12, 1)));
        assertEquals("320 vigentes · 36 cancelados", ResguardosController.cuenta(320, 320, 36, false, 0));
        assertEquals("Se ven 12 · 320 vigentes · 36 cancelados", ResguardosController.cuenta(12, 320, 36, true, 0));
        assertEquals("3 marcados de 320", ResguardosController.cuenta(320, 320, 36, false, 3));
    }
}
