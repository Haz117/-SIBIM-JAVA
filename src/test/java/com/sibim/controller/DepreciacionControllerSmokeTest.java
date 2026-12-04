package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class DepreciacionControllerSmokeTest extends ControllerSmokeTestBase {

    private Parent root;

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        SessionManager.setCurrentUser(adminUser());
        Parent root = new FXMLLoader(getClass().getResource("/fxml/depreciacion.fxml")).load();
        this.root = root;
        stage.setScene(new Scene(root, 1280, 800));
        stage.show();
        stage.toFront();
    }

    @Test
    void fxmlCarga_sinExcepcion() { /* llegar aquí = pass */ }

    @Test
    void nodosClavePresentes() {
        assertNotNull(lookup("#table").query(),          "table debe existir");
        assertNotNull(lookup("#searchField").query(),    "searchField debe existir");
        assertNotNull(lookup("#btnExportar").query(),   "btnExportar debe existir");
        assertNotNull(lookup("#spinner").query(),        "spinner debe existir");
    }

    private static com.sibim.model.Producto bien(String nombre, String adquirido, int vida, String costo) {
        com.sibim.model.Producto p = new com.sibim.model.Producto();
        p.setId(nombre);
        p.setNombre(nombre);
        p.setCategoriaNombre("Mobiliario y Equipo de Oficina");
        p.setArea("Dirección de Cultura");
        p.setStockActual(1);
        p.setFechaAdquisicion(LocalDate.parse(adquirido));
        p.setVidaUtilAnios(vida);
        p.setPrecioCompra(costo == null ? null : new BigDecimal(costo));
        return p;
    }

    /** 3-dic-2026 («A»): what is left of the vida útil, below it. */
    @Test
    void laVidaUtilDiceCuantoLeQueda() {
        LocalDate hoy = LocalDate.of(2026, 12, 3);
        java.util.function.Function<com.sibim.model.Producto, String> abajo =
            p -> DepreciacionController.vidaUtil(p, hoy).abajo();
        assertEquals("le quedan 3 años", abajo.apply(bien("A", "2020-01-15", 10, "100")));
        assertEquals("le queda 1 año",   abajo.apply(bien("A", "2025-06-01", 3, "100")));
        assertEquals("le quedan 5 meses", abajo.apply(bien("A", "2025-06-01", 2, "100")));
        assertEquals("le quedan 2 meses", abajo.apply(bien("A", "2024-02-10", 3, "100")));
        assertEquals("le queda 1 mes",   abajo.apply(bien("A", "2024-01-10", 3, "100")));
        assertEquals("la cumple este mes", abajo.apply(bien("A", "2025-12-20", 1, "100")));
        var cumplida = DepreciacionController.vidaUtil(bien("A", "2021-02-05", 3, "100"), hoy);
        assertEquals("3 años", cumplida.arriba());
        assertEquals("cumplida en feb 2024", cumplida.abajo());
        assertEquals(com.sibim.util.CeldaDosLineas.GRIS, cumplida.marca());
        assertEquals("1 año", DepreciacionController.vidaUtil(bien("A", "2026-01-01", 1, "100"), hoy).arriba());
        assertEquals("dic 2026", DepreciacionController.mesYAnio(LocalDate.of(2026, 12, 1)));

        // 4-dic-2026: the categoría is the drawing at the left (its name on hover); below, the área.
        com.sibim.model.Producto p = bien("A", "2020-01-15", 10, "100");
        var celda = DepreciacionController.bien(p);
        assertEquals("Dirección de Cultura", celda.abajo());
        assertEquals("Mobiliario y Equipo de Oficina", celda.queEs());
        assertEquals(com.sibim.util.CategoriaIcons.literalFor("Mobiliario y Equipo de Oficina"), celda.icono());
        assertEquals("mdi2o-office-building-outline", celda.iconoAbajo());
        p.setArea(null);
        assertNull(DepreciacionController.bien(p).abajo());
        p.setCategoriaNombre(null);
        assertEquals("Sin categoría", DepreciacionController.bien(p).queEs());
    }

    private List<String> textos(String selector) {
        return lookup(selector).queryAll().stream().filter(javafx.scene.Node::isVisible)
            .map(n -> ((javafx.scene.control.Labeled) n).getText()).toList();
    }

    /** 3-dic-2026 («A»): five columns of two lines, the count beside the search, the columns in
     *  the ⋮ and not in a button above, and the table as tall as the window, not seven rows. */
    @Test
    void cincoColumnasEnDosLineas_yLaTablaLlenaLaVentana() throws Exception {
        assertNull(lookup("#btnResetColumns").tryQuery().orElse(null));
        javafx.scene.layout.HBox barra = lookup("#barraFiltros").queryAs(javafx.scene.layout.HBox.class);
        assertTrue(barra.getChildren().contains(lookup("#lblTotalFiltrado").query()));
        @SuppressWarnings("unchecked")
        javafx.scene.control.TableView<com.sibim.model.Producto> t = lookup("#table").queryTableView();
        javafx.scene.Node spinner = lookup("#spinner").query();
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> !spinner.isVisible());
        interact(() -> t.setItems(javafx.collections.FXCollections.observableArrayList(
            bien("SILLA EJEMPLO DE VISITA CON BRAZOS", "2021-02-05", 3, "2500.00"),
            bien("ESCRITORIO MUESTRA", "2024-02-10", 10, "8400.00"))));
        for (int i = 0; i < 3; i++) WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of("Bien", "Vida útil", "Costo", "Valor actual", "Depreciado"),
            t.getColumns().stream().filter(javafx.scene.control.TableColumn::isVisible)
                .map(javafx.scene.control.TableColumn::getText).toList());
        assertTrue(textos(".dl-fuerte").contains("SILLA EJEMPLO DE VISITA CON BRAZOS"));
        List<String> abajo = textos(".dl-abajo");
        assertTrue(abajo.contains("5 feb 2021"), abajo.toString());
        assertTrue(abajo.stream().anyMatch(a -> a.startsWith("cumplida en ")), abajo.toString());
        assertTrue(textos(".depr-bar-texto").contains("100 %"));
        assertTrue(t.getPrefHeight() > 500, "alto de la tabla: " + t.getPrefHeight());
    }
}
