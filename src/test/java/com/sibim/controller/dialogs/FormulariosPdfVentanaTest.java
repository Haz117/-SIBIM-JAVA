package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.FormularioPdf;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.repository.FormularioPdfRepository;
import com.sibim.service.FormularioDePrueba;
import com.sibim.service.FormularioPdfService;
import com.sibim.session.SessionManager;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** «Formularios PDF» (10-dic-2026), opened for real in demo mode with a form of seven fields. */
class FormulariosPdfVentanaTest extends ApplicationTest {

    private Scene escena;

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        FormularioPdfRepository.reiniciarDemo();
        escena = new Scene(new Pane(), 200, 100);
        stage.setScene(escena);
        stage.show();
    }

    @AfterEach
    void salir() {
        interact(() -> new ArrayList<>(Window.getWindows()).stream()
            .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide));
        FormularioPdfRepository.reiniciarDemo();
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    private static void como(Rol rol) {
        Usuario u = new Usuario();
        u.setId("formularios-prueba"); u.setUsername("prueba"); u.setNombre("Prueba"); u.setRol(rol);
        if (rol != Rol.ADMIN) u.setArea("Tesorería Municipal");
        SessionManager.setCurrentUser(u);
    }

    private FormularioPdf agregado() throws Exception {
        como(Rol.ADMIN);
        File f = File.createTempFile("Solicitud_de_placas", ".pdf");
        f.deleteOnExit();
        Files.write(f.toPath(), FormularioDePrueba.crear());
        return new FormularioPdfService().agregar(f, "Solicitud de placas");
    }

    private DialogPane abrir() throws Exception {
        Platform.runLater(() -> FormulariosPdfDialog.abrir(escena, List.of()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream()
            .anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        DialogPane panel = (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane)
            .findFirst().orElseThrow().getScene().getRoot();
        // The fields are read in the background.
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> panel.lookupAll(".formatos-fila").size() == 7);
        WaitForAsyncUtils.waitForFxEvents();
        return panel;
    }

    @SuppressWarnings("unchecked")
    private static List<ComboBox<FormulariosPdfDialog.Opcion>> combos(DialogPane panel) {
        return panel.lookupAll(".combo-box").stream().map(n -> (ComboBox<FormulariosPdfDialog.Opcion>) n).toList();
    }

    private static Button boton(DialogPane panel, String empieza) {
        return panel.lookupAll(".button").stream().map(n -> (Button) n)
            .filter(b -> b.getText() != null && b.getText().startsWith(empieza)).findFirst().orElse(null);
    }

    @Test
    void patrimonio_veLoPropuesto_loCambiaYLoGuarda() throws Exception {
        FormularioPdf f = agregado();
        DialogPane panel = abrir();

        List<ComboBox<FormulariosPdfDialog.Opcion>> cs = combos(panel);
        assertEquals(6, cs.size(), "seis campos se llenan; la firma no");
        assertEquals("nombre", cs.get(0).getValue().regla(), "Descripcion del bien");
        assertEquals("numero_serie", cs.get(1).getValue().regla(), "No_Serie");
        assertEquals("marca", cs.get(2).getValue().regla(), "Text3, por su descripción «Marca del equipo»");
        assertTrue(panel.lookupAll(".label").stream().anyMatch(n -> "No se llena: es para firmar".equals(((Label) n).getText())));
        Button guardar = boton(panel, "Guardado");
        assertNotNull(guardar);
        assertTrue(guardar.isDisabled(), "sin cambios");

        // «Funciona», a casilla: marcada siempre.
        ComboBox<FormulariosPdfDialog.Opcion> casilla = cs.get(4);
        interact(() -> casilla.getSelectionModel().select(1));
        Button ahora = boton(panel, "Guardar");
        assertFalse(ahora.isDisabled());
        interact(ahora::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> "Guardado".equals(ahora.getText()));

        FormularioPdf guardado = new FormularioPdfRepository().findAll().get(0);
        assertEquals("=Sí", guardado.getCampos().get("Funciona"));
        assertEquals("numero_serie", guardado.getCampos().get("No_Serie"));

        Button llenar = boton(panel, "Elegir bienes y llenar");
        assertNotNull(llenar);
        assertFalse(llenar.isDisabled());
    }

    /** 10-dic-2026, the review: adding or removing a form read the list again and lost, without
     *  asking, what had been changed and not saved in another. */
    @Test
    void agregarOtro_noPierdeLoQueNoSeHaGuardado() throws Exception {
        FormularioPdf primero = agregado();
        DialogPane panel = abrir();
        ComboBox<FormulariosPdfDialog.Opcion> casilla = combos(panel).get(4);
        interact(() -> casilla.getSelectionModel().select(1));   // «Funciona»: marcada siempre, sin guardar

        File otro = File.createTempFile("Otro_tramite", ".pdf");
        otro.deleteOnExit();
        Files.write(otro.toPath(), FormularioDePrueba.crear());
        FormularioPdf segundo = new FormularioPdfService().agregar(otro, "Otro trámite");
        FormulariosPdfDialog ventana = (FormulariosPdfDialog) panel.getProperties().get(FormulariosPdfDialog.class);
        interact(() -> ventana.cargar(segundo.getId()));   // what «Agregar PDF…» does after adding it
        @SuppressWarnings("unchecked")
        ListView<FormularioPdf> lista = (ListView<FormularioPdf>) panel.lookup(".list-view");
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> lista.getItems().size() == 2);
        WaitForAsyncUtils.waitForFxEvents();

        FormularioPdf elPrimero = lista.getItems().stream().filter(f -> f.getId().equals(primero.getId())).findFirst().orElseThrow();
        assertEquals("=Sí", elPrimero.getCampos().get("Funciona"), "sigue lo que cambió");
        assertNotNull(boton(panel, "Guardar"), "y sigue por guardar");
        assertNotEquals("=Sí", new FormularioPdfRepository().findAll().stream().filter(f -> f.getId().equals(primero.getId()))
            .findFirst().orElseThrow().getCampos().get("Funciona"), "todavía no se guarda");
    }

    @Test
    void unTextoQueSiempreVa_aparecesuCampo() throws Exception {
        agregado();
        DialogPane panel = abrir();
        ComboBox<FormulariosPdfDialog.Opcion> descripcion = combos(panel).get(0);
        interact(() -> descripcion.getSelectionModel().select(1));
        TextField fijo = panel.lookupAll(".text-field").stream().map(n -> (TextField) n)
            .filter(t -> "Texto que siempre va".equals(t.getPromptText()) && t.isVisible()).findFirst().orElseThrow();
        interact(() -> fijo.setText("MUNICIPIO DE PRUEBA"));
        assertEquals("=MUNICIPIO DE PRUEBA", ((ListView<FormularioPdf>) panel.lookup(".list-view")).getItems().get(0)
            .getCampos().get("Descripcion del bien"));
    }

    @Test
    void unaDireccion_loLlenaPeroNoLoCambia() throws Exception {
        agregado();
        como(Rol.DIRECCION);
        DialogPane panel = abrir();
        assertTrue(combos(panel).stream().allMatch(Node::isDisabled), "no cambia qué lleva cada campo");
        assertNull(boton(panel, "Agregar PDF"));
        assertNull(boton(panel, "Guardar"));
        assertNotNull(boton(panel, "Llenar sin bien"));
    }

    @Test
    void sinFormularios_diceQueHacer() throws Exception {
        como(Rol.ADMIN);
        Platform.runLater(() -> FormulariosPdfDialog.abrir(escena, List.of()));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream()
            .anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        DialogPane panel = (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane)
            .findFirst().orElseThrow().getScene().getRoot();
        assertTrue(panel.lookupAll(".label").stream().anyMatch(n -> "Aún no hay formularios".equals(((Label) n).getText())));
        assertNotNull(boton(panel, "Agregar PDF"));
        assertTrue(boton(panel, "Elegir bienes y llenar").isDisabled());
    }
}
