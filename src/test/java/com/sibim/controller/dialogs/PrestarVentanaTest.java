package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Comodato;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

/** «Nuevo préstamo» and «Nuevo comodato» (2-dic-2026): found by número anterior, what can't
 *  go can't be ticked, and what is wrong is said with the window still open. */
class PrestarVentanaTest extends ApplicationTest {

    private static final String TESORERIA = "Tesorería Municipal";
    private final List<List<String>> registrados = new CopyOnWriteArrayList<>();
    private final List<Object> avisados = new CopyOnWriteArrayList<>();
    private Scene escena;

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        Usuario u = new Usuario();
        u.setId("prestar-prueba"); u.setUsername("prueba"); u.setNombre("Prueba"); u.setRol(Rol.ADMIN);
        SessionManager.setCurrentUser(u);
        escena = new Scene(new Pane(), 200, 100);
        stage.setScene(escena);
        stage.show();
    }

    @AfterEach
    void salir() {
        interact(() -> new ArrayList<>(Window.getWindows()).stream()
            .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide));
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    private static Producto bien(String id, String codigo, String anterior) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo(codigo); p.setNombre("SILLA " + codigo); p.setArea(TESORERIA); p.setStockActual(1);
        p.setResguardante("PERSONA DE PRUEBA");
        p.setDescripcion("Inventario anterior: " + anterior + ".");
        return p;
    }

    private PrestarDialog.Datos datos() {
        Prestamo abierto = new Prestamo();
        abierto.setId("p1"); abierto.setNumero("PRS-2026-000001"); abierto.setProductoId("b61"); abierto.setEstado(Prestamo.ESTADO_ACTIVO);
        abierto.setResponsableNombre("Persona que ya recibió"); abierto.setResponsableCargo("Auxiliar");
        Comodato c = new Comodato();
        c.setNumero("CDT-2026-000001"); c.setEntidadReceptora("Escuela de prueba"); c.setContactoNombre("Director de prueba");
        c.setDomicilio("Calle 1"); c.setEstado(Comodato.ESTADO_CONCLUIDO); c.setProductoId("b70");
        return new PrestarDialog.Datos(
            List.of(bien("b16", "TES/16", "STM-028"), bien("b58", "TES/58", "STM-02"), bien("b61", "TES/61", "STM-011")),
            List.of(abierto), List.of(c));
    }

    private DialogPane abierta() {
        return (DialogPane) Window.getWindows().stream().filter(w -> w.isShowing() && w.getScene().getRoot() instanceof DialogPane)
            .findFirst().map(w -> w.getScene().getRoot()).orElse(null);
    }

    private void escribirYEnter(DialogPane d, String texto) {
        interact(() -> {
            TextField t = (TextField) d.lookup("#buscarBien");
            t.setText(texto);
            t.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        });
    }

    private String texto(DialogPane d, String id) {
        Label l = (Label) d.lookup(id);
        return l.isVisible() ? l.getText() : "";
    }

    @Test
    void prestamo_porNumeroAnterior_conAvisosSinCerrar() {
        interact(() -> PrestarDialog.mostrar(escena, datos(), List.of(),
            (ids, area, nombre, cargo, motivo, fecha) -> { registrados.add(ids); return List.of(); },
            avisados::add));
        DialogPane d = abierta();
        assertNotNull(d);

        escribirYEnter(d, "STM-02");
        assertTrue(texto(d, "#resumenBienes").startsWith("1 bien elegido: TES/58"), texto(d, "#resumenBienes"));
        escribirYEnter(d, "TES/61");
        assertTrue(texto(d, "#resumenBienes").startsWith("1 bien elegido: TES/58"), "TES/61 ya está prestado: no se marca");

        Button ok = (Button) d.lookupButton(ButtonType.OK);
        interact(() -> { ((ComboBox<String>) d.lookup("#areaDestino")).setValue(TESORERIA); ok.fire(); });
        assertTrue(texto(d, "#errorPrestamo").contains("TES/58 ya es de " + TESORERIA), texto(d, "#errorPrestamo"));
        assertNotNull(abierta(), "la ventana sigue abierta con lo escrito");

        interact(() -> { ((ComboBox<String>) d.lookup("#areaDestino")).setValue("Despacho de Presidencia"); ok.fire(); });
        assertEquals("Escribe el nombre de quien los recibe", texto(d, "#errorPrestamo"));
        assertTrue(registrados.isEmpty());

        interact(() -> {
            ((TextField) d.lookup("#responsable")).setText("Persona que ya recibió");
            ok.fire();
        });
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.sleep(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of(List.of("b58")), registrados);
        assertNull(abierta(), "registrado, se cierra");
        assertEquals(1, avisados.size());
    }

    @Test
    void prestamo_desdeBienes_yaVienenElegidos_yElCargoSeLlena() {
        PrestarDialog.Datos d0 = datos();
        interact(() -> PrestarDialog.mostrar(escena, d0, List.of(d0.bienes().get(0), d0.bienes().get(1)),
            (ids, area, nombre, cargo, motivo, fecha) -> List.of(), null));
        DialogPane d = abierta();
        assertTrue(texto(d, "#resumenBienes").startsWith("2 bienes elegidos: TES/16, TES/58"), texto(d, "#resumenBienes"));
        assertEquals("Registrar 2 préstamos", ((Button) d.lookupButton(ButtonType.OK)).getText());
        interact(() -> ((TextField) d.lookup("#responsable")).setText("persona que ya recibio"));
        assertEquals("Auxiliar", ((TextField) d.lookup("#cargo")).getText(), "el cargo de su último préstamo");
    }

    @Test
    void comodato_laEntidadConocidaTraeSuContacto() {
        interact(() -> ComodatoDialog.mostrar(escena, datos(), List.of(),
            (ids, entidad, contacto, cargo, domicilio, motivo, condiciones, inicio, fin) -> { registrados.add(ids); return List.of(); },
            null));
        DialogPane d = abierta();
        escribirYEnter(d, "TES/61");
        assertTrue(texto(d, "#resumenBienes").startsWith("Escribe un código"), "prestado: tampoco va en comodato");
        escribirYEnter(d, "STM-02");
        interact(() -> ((TextField) d.lookup("#entidad")).setText("escuela de prueba"));
        assertEquals("Director de prueba", ((TextField) d.lookup("#contacto")).getText());
        interact(() -> ((Button) d.lookupButton(ButtonType.OK)).fire());
        WaitForAsyncUtils.waitForFxEvents();
        WaitForAsyncUtils.sleep(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(List.of(List.of("b58")), registrados);
    }

    @Test
    void comodato_finAntesDelInicio_seDiceEnLaVentana() {
        assertEquals("Elige al menos un bien", ComodatoDialog.validar(
            new SelectorDeBienes(List.of(), List.of()), "Escuela", "Director", LocalDate.now(), null));
        SelectorDeBienes s = new SelectorDeBienes(List.of(bien("b58", "TES/58", "STM-02")), List.of(bien("b58", "TES/58", "STM-02")));
        assertEquals("La fecha de fin debe ser posterior a la de inicio",
            ComodatoDialog.validar(s, "Escuela", "Director", LocalDate.now(), LocalDate.now()));
        assertNull(ComodatoDialog.validar(s, "Escuela", "Director", LocalDate.now(), null));
    }
}
