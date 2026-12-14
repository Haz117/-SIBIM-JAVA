package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.db.DemoDataStore;
import com.sibim.model.Producto;
import com.sibim.session.SessionManager;
import com.sibim.util.ResponsiveHeader;
import javafx.scene.Node;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ProductosControllerSmokeTest extends ControllerSmokeTestBase {

    private Parent root;
    private Stage stage;

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        DatabaseConfig.setDemoMode(true);
        DemoDataStore.reiniciar();
        SessionManager.setCurrentUser(adminUser());
        root = new FXMLLoader(getClass().getResource("/fxml/productos.fxml")).load();
        ResponsiveHeader.installAll(root);   // MainController does this on navigation
        stage.setScene(new Scene(root, 1600, 900));
        stage.show();
        stage.toFront();
    }

    @Override
    public void stop() throws Exception {
        super.stop();
        DemoDataStore.reiniciar();
    }

    private TableView<Producto> tabla() throws Exception {
        TableView<Producto> t = lookup("#table").queryTableView();
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> !t.getItems().isEmpty());
        return t;
    }

    @Test
    void cargaLosBienesDelModoDemo() throws Exception {
        assertFalse(tabla().getItems().isEmpty());
    }

    @Test
    void etiquetaSeHabilitaAlSeleccionar_yOfreceElFormatoOficial() throws Exception {
        TableView<Producto> t = tabla();
        MenuButton etiqueta = lookup("#btnEtiqueta").queryAs(MenuButton.class);
        assertTrue(etiqueta.isDisabled(), "sin selección no hay nada que etiquetar");
        interact(() -> t.getSelectionModel().select(0));
        assertFalse(etiqueta.isDisabled());
        assertTrue(etiqueta.getItems().stream()
            .anyMatch(i -> i.getText() != null && i.getText().contains("formato oficial")));
    }

    @Test
    void fichaOfreceFichaTecnicaEInventarioFotografico() throws Exception {
        TableView<Producto> t = tabla();
        MenuButton ficha = lookup("#btnFicha").queryAs(MenuButton.class);
        assertTrue(ficha.isDisabled());
        interact(() -> t.getSelectionModel().select(0));
        assertFalse(ficha.isDisabled());
        assertTrue(ficha.getItems().stream().anyMatch(i -> i.getText().startsWith("Ficha técnica")));
        assertTrue(ficha.getItems().stream().anyMatch(i -> i.getText().startsWith("Inventario fotográfico")));
    }

    /** The table shows one page: with all of it selected and more bienes in the filter,
     *  the inventario fotográfico asks whether it is the whole filter or just the page. */
    @Test
    void inventarioFotografico_conLaPaginaCompleta_preguntaSiEsTodoElFiltro() throws Exception {
        TableView<Producto> t = tabla();
        @SuppressWarnings("unchecked")
        javafx.scene.control.ComboBox<Integer> tamano = lookup("#pageSizeBox").queryAs(javafx.scene.control.ComboBox.class);
        int total = new com.sibim.service.ProductoService().getAll().size();
        Integer chico = tamano.getItems().stream().filter(n -> n < total).findFirst().orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(chico != null, "el demo cabe en una página");
        interact(() -> tamano.setValue(chico));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> t.getItems().size() == chico);
        interact(() -> t.getSelectionModel().selectAll());

        MenuButton ficha = lookup("#btnFicha").queryAs(MenuButton.class);
        javafx.scene.control.MenuItem foto = ficha.getItems().stream()
            .filter(i -> i.getText().startsWith("Inventario fotográfico")).findFirst().orElseThrow();
        javafx.application.Platform.runLater(foto::fire);   // showAndWait blocks the FX thread
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> lookup(n -> n instanceof javafx.scene.control.Button b
            && b.getText() != null && b.getText().endsWith("del filtro")).tryQuery().isPresent());
        assertTrue(lookup(n -> n instanceof javafx.scene.control.Button b && ("Solo estos " + chico).equals(b.getText()))
            .tryQuery().isPresent());
        javafx.stage.Window pregunta = javafx.stage.Window.getWindows().stream()
            .filter(w -> w instanceof Stage s && "Inventario fotográfico".equals(s.getTitle())).findFirst().orElseThrow();
        interact(pregunta::hide);
    }

    /** At a narrow width with a row selected ("1 seleccionado" appears), every
     *  bottom-bar button must show its full label or just its icon — never "…". */
    @Test
    void barraInferiorAngosta_sinBotonesRecortados() throws Exception {
        TableView<Producto> t = tabla();
        interact(() -> stage.setWidth(1050));
        interact(() -> t.getSelectionModel().select(0));
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.waitForFxEvents();

        HBox barra = lookup(".bottom-action-bar").queryAs(HBox.class);
        for (Node n : barra.getChildren()) {
            if (!(n instanceof ButtonBase b) || !b.isVisible() || b.getText() == null || b.getText().isBlank()) continue;
            if (b.getContentDisplay() == ContentDisplay.GRAPHIC_ONLY) continue;
            Node texto = b.lookup(".text");
            String mostrado = texto instanceof javafx.scene.text.Text tx ? tx.getText() : b.getText();
            assertEquals(b.getText(), mostrado, "botón recortado en la barra inferior: " + b.getText());
        }
    }

    /** The ✕ used to sit outside the box, on its top-left corner. */
    @Test
    void laXDeLimpiar_quedaDentroDeLaCajaDeBusqueda() {
        javafx.scene.control.TextField buscar = lookup("#searchField").query();
        javafx.scene.Node limpiar = lookup("#btnClearSearch").query();
        interact(() -> buscar.setText("silla"));
        org.testfx.util.WaitForAsyncUtils.waitForFxEvents();
        var caja = buscar.localToScene(buscar.getBoundsInLocal());
        var x = limpiar.localToScene(limpiar.getBoundsInLocal());
        org.junit.jupiter.api.Assertions.assertTrue(limpiar.isVisible());
        org.junit.jupiter.api.Assertions.assertTrue(x.getMinX() > caja.getMinX() + caja.getWidth() / 2 && x.getMaxX() <= caja.getMaxX() + 1,
            "a la derecha, dentro de la caja: " + x + " en " + caja);
    }

    private static String numero(javafx.scene.control.ToggleButton t) {
        return ((javafx.scene.control.Label) t.getGraphic().lookup(".pestana-numero")).getText();
    }

    /** 4-dic-2026, Bienes «A»: tabs with what each one is missing and how many. The demo has no
     *  resguardos, so «Sin resguardo» is not offered; its bienes have no photos and no estado. */
    @Test
    void pestanas_conSuNumero_ySiempreUnaElegida() throws Exception {
        TableView<Producto> t = tabla();
        HBox pestanas = lookup("#pestanas").queryAs(HBox.class);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> pestanas.getChildren().stream()
            .anyMatch(n -> n instanceof javafx.scene.control.ToggleButton b && b.isVisible() && !numero(b).isEmpty()));
        java.util.List<javafx.scene.control.ToggleButton> vistas = pestanas.getChildren().stream().filter(Node::isVisible)
            .filter(javafx.scene.control.ToggleButton.class::isInstance)   // the list of SIACOR is at the end
            .map(javafx.scene.control.ToggleButton.class::cast).toList();
        assertEquals(java.util.List.of("Todos", "Sin foto", "Sin costo", "En mal estado"),
            vistas.stream().map(javafx.scene.control.ToggleButton::getText).toList());
        javafx.scene.control.ToggleButton todos = vistas.get(0), sinFoto = vistas.get(1), malo = vistas.get(3);
        assertTrue(todos.isSelected());
        assertEquals(numero(todos), numero(sinFoto), "el demo no tiene fotos");
        assertEquals("0", numero(malo));

        interact(malo::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> t.getItems().isEmpty());
        WaitForAsyncUtils.waitForFxEvents();
        assertTrue(lookup(n -> n instanceof javafx.scene.control.Label l && "Ninguno está en mal estado".equals(l.getText()))
            .tryQuery().isPresent(), "una pestaña vacía es buena noticia");

        interact(malo::fire);   // clicking the tab already chosen does not leave none
        assertTrue(malo.isSelected());

        interact(todos::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> !t.getItems().isEmpty());
        assertEquals(numero(todos), numero(sinFoto), "cambiar de pestaña no cambia los números");
    }

    /** The second row of filters is folded; its button says how many of them are in use, and
     *  «Sin etiquetar» there and the card above are the same filter. */
    @Test
    void masFiltros_diceCuantosHay_ySinEtiquetarIgualQueLaTarjeta() throws Exception {
        tabla();
        javafx.scene.control.Button boton = lookup("#btnToggleFiltros").queryButton();
        javafx.scene.layout.FlowPane fila = lookup("#filterBar").queryAs(javafx.scene.layout.FlowPane.class);
        javafx.scene.control.CheckBox chk = lookup("#chkSinEtiquetar").queryAs(javafx.scene.control.CheckBox.class);
        Node tarjeta = lookup("#cardSinEtiquetar").query();
        if (fila.isVisible()) interact(boton::fire);
        assertEquals("Más filtros", boton.getText());

        interact(() -> chk.setSelected(true));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> "Más filtros (1)".equals(boton.getText()));
        assertTrue(tarjeta.getStyleClass().contains("rich-stat-card-alert-active"));

        interact(boton::fire);
        assertTrue(fila.isVisible());
        assertEquals("Menos filtros", boton.getText());

        interact(() -> tarjeta.getOnMouseClicked().handle(null));   // the card turns it off
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(chk.isSelected());
        assertFalse(tarjeta.getStyleClass().contains("rich-stat-card-alert-active"));

        interact(boton::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> "Más filtros".equals(boton.getText()));
        assertFalse(fila.isVisible());
    }

    /** At 1366 px the bottom bar had «Selecciona un bien para…» cut; now it says which one. */
    @Test
    void pistaDeAbajo_diceCualEstaElegido() throws Exception {
        TableView<Producto> t = tabla();
        javafx.scene.control.Label pista = lookup("#lblPista").queryAs(javafx.scene.control.Label.class);
        assertEquals("Elige un bien", pista.getText());
        interact(() -> t.getSelectionModel().select(0));
        Producto p = t.getItems().get(0);
        assertEquals(p.getCodigo().trim() + " · " + p.getNombre().trim(), pista.getText());
        interact(() -> {
            t.getSelectionModel().setSelectionMode(javafx.scene.control.SelectionMode.MULTIPLE);
            t.getSelectionModel().selectRange(0, 3);
        });
        assertEquals("3 elegidos", pista.getText());
    }

    /** 19-nov-2026: «Más» had 14 options for reviewing the data in a row; now under three titles,
     *  which are not options. */
    @Test
    void elMenuMas_porSecciones() {
        javafx.scene.control.MenuButton mas = lookup("#btnMasBienes").query();
        var titulos = mas.getItems().stream().filter(i -> i.getStyleClass().contains("menu-seccion")).toList();
        assertEquals(java.util.List.of("Completar y corregir, con la factura", "Lo escrito de varias formas", "Repetidos"),
            titulos.stream().map(javafx.scene.control.MenuItem::getText).toList());
        assertTrue(titulos.stream().allMatch(javafx.scene.control.MenuItem::isDisable), "un título no se elige");
    }

    /** 14-dic-2026: «agrega un filtro para filtrar por los que tienen los de SIACOR». */
    @Test
    void filtroDeSiacor_conSinYLimpiar() throws Exception {
        TableView<Producto> t = tabla();
        Producto uno = t.getItems().get(0);
        Producto conClave = DemoDataStore.findProductoById(uno.getId()).orElseThrow();
        conClave.setClaveSiacor("5110010049I");
        DemoDataStore.saveProducto(conClave);
        int todos = (int) DemoDataStore.findAllProductos(null).stream().filter(p -> !p.isDadoDeBaja()).count();
        @SuppressWarnings("unchecked")
        javafx.scene.control.ComboBox<String> siacor = lookup("#siacorFilter").queryAs(javafx.scene.control.ComboBox.class);
        assertEquals(ProductosController.SIACOR_TODOS, siacor.getValue());

        interact(() -> siacor.setValue(ProductosController.SIACOR_CON));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> t.getItems().size() == 1);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(uno.getId(), t.getItems().get(0).getId());
        assertTrue(lookup(n -> n instanceof javafx.scene.control.Label l && l.getText() != null
            && l.getText().contains("SIACOR 5110010049I")).tryQuery().isPresent(), "el renglón dice su clave");
        assertTrue(lookup(n -> n instanceof javafx.scene.control.Label l && "Con clave SIACOR".equals(l.getText())
            && l.getStyleClass().contains("active-chip-label")).tryQuery().isPresent());

        interact(() -> siacor.setValue(ProductosController.SIACOR_SIN));
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> !t.getItems().isEmpty()
            && t.getItems().stream().noneMatch(p -> p.getId().equals(uno.getId())));

        interact(() -> lookup("#btnClearFilters").queryButton().fire());
        assertEquals(ProductosController.SIACOR_TODOS, siacor.getValue());
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> t.getItems().size() == Math.min(todos,
            (Integer) lookup("#pageSizeBox").queryAs(javafx.scene.control.ComboBox.class).getValue()));
    }
}
