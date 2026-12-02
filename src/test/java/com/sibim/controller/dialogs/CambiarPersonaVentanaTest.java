package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.service.CambioDePersona;
import com.sibim.service.CambioDePersona.Pedido;
import com.sibim.service.ResguardoService;
import com.sibim.session.SessionManager;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** «Cambiar de persona» and «Reacomodo de un área» (1-dic-2026). */
class CambiarPersonaVentanaTest extends ApplicationTest {

    private static final String AREA = "Tesorería Municipal";
    private final List<String> pedido = new ArrayList<>();
    private volatile String motivo;

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        Usuario u = new Usuario();
        u.setId("cambio-prueba"); u.setUsername("prueba"); u.setNombre("Prueba"); u.setRol(Rol.ADMIN);
        SessionManager.setCurrentUser(u);
        stage.setScene(new Scene(new Pane(), 200, 100));
        stage.show();
    }

    @AfterEach
    void salir() {
        interact(() -> new ArrayList<>(Window.getWindows()).stream()
            .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide));
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    private static Producto bien(String id, String codigo, String quien) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo(codigo); p.setNombre("SILLA " + codigo); p.setResguardante(quien); p.setArea(AREA); p.setStockActual(1);
        return p;
    }

    private static Resguardo resguardo(String numero, String quien, Producto... bienes) {
        Resguardo r = new Resguardo();
        r.setId(numero); r.setNumero(numero); r.setResguardanteNombre(quien); r.setResguardanteArea(AREA); r.setEstado(Resguardo.ESTADO_ACTIVO);
        r.setItems(new ArrayList<>(java.util.Arrays.stream(bienes).map(ResguardoService::renglon).toList()));
        return r;
    }

    private final Producto a = bien("a", "TES/4", "ELENA FICTICIA"), b = bien("b", "TES/40", "ANA EJEMPLO"), c = bien("c", "TES/5", "ANA EJEMPLO");
    private final List<Producto> inventario = List.of(a, b, c);
    private final List<Resguardo> resguardos = List.of(resguardo("RSG-901", "ELENA FICTICIA", a), resguardo("RSG-902", "ANA EJEMPLO", b, c));

    private void anotar(List<Pedido> p, String por) {
        synchronized (pedido) { p.forEach(x -> pedido.add(x.bien().getCodigo() + "→" + x.aQuien())); }
        motivo = por;
    }

    private DialogPane abierto() throws Exception {
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        return (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow().getScene().getRoot();
    }

    private static Button aceptar(DialogPane p) {
        return (Button) p.lookupButton(p.getButtonTypes().stream().filter(t -> t.getButtonData() == ButtonBar.ButtonData.OK_DONE).findFirst().orElseThrow());
    }

    private void espera() throws Exception {
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> { synchronized (pedido) { return !pedido.isEmpty(); } });
    }

    @Test
    void escribirElNombre_yAceptar_diceAntesQuePasaConCadaResguardo() throws Exception {
        Platform.runLater(() -> CambiarPersonaDialog.show(List.of(a), inventario, resguardos, (p, por, que, temp) -> anotar(p, por)));
        DialogPane panel = abierto();
        assertTrue(aceptar(panel).isDisabled(), "sin elegir a nadie");
        interact(() -> ((TextField) panel.lookup("#buscarPersona")).setText("ejemplo"));
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(aceptar(panel).isDisabled());
        Label resumen = (Label) panel.lookup(".trf-seleccion-activa");
        assertEquals("TES/4 sale de RSG-901 y entra a RSG-902, de ANA EJEMPLO (ya tiene 2 bienes)", resumen.getText());
        assertTrue(panel.lookupAll(".field-hint-warn").stream().anyMatch(n -> n.isVisible() && n instanceof Label l
            && l.getText().contains("RSG-901 se queda sin bienes")), "lo que conviene saber antes");
        Platform.runLater(aceptar(panel)::fire);
        espera();
        assertEquals(List.of("TES/4→ANA EJEMPLO"), pedido);
        assertEquals("Reacomodo del área", motivo);
    }

    @Test
    void intercambiar_conElNumeroDelOtro_vaPrimeroElQueSeLlamaIgual() throws Exception {
        Platform.runLater(() -> CambiarPersonaDialog.show(List.of(a), inventario, resguardos, (p, por, que, temp) -> anotar(p, por)));
        DialogPane panel = abierto();
        ToggleButton modo = (ToggleButton) panel.lookupAll(".filter-chip").stream()
            .filter(n -> n instanceof ToggleButton t && t.getText().startsWith("Intercambiar")).findFirst().orElseThrow();
        interact(modo::fire);
        interact(() -> ((TextField) panel.lookup("#buscarOtroBien")).setText("tes/40"));
        WaitForAsyncUtils.waitForFxEvents();
        Platform.runLater(aceptar(panel)::fire);
        espera();
        assertEquals(List.of("TES/4→ANA EJEMPLO", "TES/40→ELENA FICTICIA"), pedido);
        assertEquals("Se intercambiaron los bienes", motivo);
    }

    @Test
    void personaNueva_vaAUnResguardoNuevo() throws Exception {
        Platform.runLater(() -> CambiarPersonaDialog.show(List.of(b), inventario, resguardos, (p, por, que, temp) -> anotar(p, por)));
        DialogPane panel = abierto();
        interact(() -> ((TextField) panel.lookup("#buscarPersona")).setText("LUIS NUEVO PRUEBA"));
        WaitForAsyncUtils.waitForFxEvents();
        Button nueva = (Button) panel.lookupAll(".btn-secondary").stream()
            .filter(n -> n.isVisible() && n instanceof Button x && x.getText().startsWith("Persona nueva")).findFirst().orElseThrow();
        interact(nueva::fire);
        assertTrue(((Label) panel.lookup(".trf-seleccion-activa")).getText().contains("resguardo nuevo de LUIS NUEVO PRUEBA"));
        Platform.runLater(aceptar(panel)::fire);
        espera();
        assertEquals(List.of("TES/40→LUIS NUEVO PRUEBA"), pedido);
    }

    @Test
    @SuppressWarnings("unchecked")
    void reacomodo_marcarYDarClicEnLaPersona_nadaSeGuardaHastaElFinal() throws Exception {
        Platform.runLater(() -> ReacomodoDialog.show(inventario, resguardos, AREA, (sc, p, por, que, luego) -> anotar(p, por), null));
        DialogPane panel = abierto();
        ListView<Producto> lista = (ListView<Producto>) panel.lookup(".rsg-lista");
        assertEquals(List.of("TES/4", "TES/5", "TES/40"), lista.getItems().stream().map(Producto::getCodigo).toList(), "por número");
        Button guardar = (Button) panel.lookupAll(".btn-primary").stream().filter(n -> n instanceof Button x && x.getText().startsWith("Guardar")).findFirst().orElseThrow();
        assertTrue(guardar.isDisabled());
        for (String codigo : List.of("TES/5", "TES/40")) {
            Node fila = panel.lookupAll(".cnt-fila").stream().filter(n -> n.isVisible() && n.lookupAll(".trf-codigo").stream()
                .anyMatch(l -> l instanceof Label x && codigo.equals(x.getText()))).findFirst().orElseThrow();
            interact(() -> ((CheckBox) fila.lookup(".check-box")).fire());
        }
        HBox elena = (HBox) panel.lookupAll(".trf-tarjeta").stream().filter(n -> n.lookupAll(".org-area-name").stream()
            .anyMatch(l -> l instanceof Label x && "ELENA FICTICIA".equals(x.getText()))).findFirst().orElseThrow();
        interact(() -> javafx.event.Event.fireEvent(elena, new javafx.scene.input.MouseEvent(javafx.scene.input.MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5,
            javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, true, null)));
        WaitForAsyncUtils.waitForFxEvents();
        assertFalse(guardar.isDisabled());
        assertTrue(pedido.isEmpty(), "todavía no");
        assertTrue(panel.lookupAll(".trf-tarjeta .trf-seleccion-activa").stream().anyMatch(n -> n instanceof Label l && "1 → 3 bienes".equals(l.getText())));

        Platform.runLater(guardar::fire);
        WaitForAsyncUtils.waitFor(10, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane d && d != panel));
        WaitForAsyncUtils.waitForFxEvents();
        DialogPane confirmar = (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane d && d != panel)
            .findFirst().orElseThrow().getScene().getRoot();
        Platform.runLater(aceptar(confirmar)::fire);
        espera();
        assertEquals(List.of("TES/40→ELENA FICTICIA", "TES/5→ELENA FICTICIA"), pedido.stream().sorted().toList());
    }

    /** What is said before: who already has it, a bien without resguardo, and the vehicles apart. */
    @Test
    void elPlan() {
        assertThrows(IllegalArgumentException.class, () -> CambioDePersona.planear(List.of(new Pedido(a, "Ficticia Elena")), resguardos, inventario));
        Producto suelto = bien("d", "TES/6", "ANA EJEMPLO");
        var pasos = CambioDePersona.planear(List.of(new Pedido(suelto, "ANA EJEMPLO")), resguardos, inventario);
        assertNull(pasos.get(0).sale());
        assertEquals("RSG-902", pasos.get(0).entra().getNumero(), "el que no tenía resguardo entra al suyo");
        Producto camioneta = bien("v", "TES/7", "ANA EJEMPLO");
        camioneta.setClaveArmonizada("1.2.4.4.1.541");
        assertNull(CambioDePersona.planear(List.of(new Pedido(camioneta, "ELENA FICTICIA")), resguardos, List.of(a, b, c, camioneta)).get(0).entra(),
            "un vehículo, a un resguardo suyo");
    }
}
