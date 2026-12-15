package com.sibim.controller;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The Inicio of an área account starts with "Pendientes de tu área": its three
 *  steps and what is left to do, each a click away. What its bienes lack (photo,
 *  ubicación, estado físico) is one card to «Revisar mis bienes» (9-nov-2026). */
class DashboardMiAreaSmokeTest extends ControllerSmokeTestBase {

    @Override
    public void start(Stage stage) throws Exception {
        DatabaseConfig.setDemoMode(true);
        Usuario u = new Usuario();
        u.setId("smoke-dir-mi-area");
        u.setUsername("direccion");
        u.setNombre("Dirección de prueba");
        u.setRol(Rol.DIRECCION);
        u.setArea("Tesorería Municipal");
        SessionManager.setCurrentUser(u);
        Parent root = new FXMLLoader(getClass().getResource("/fxml/dashboard.fxml")).load();
        stage.setScene(new Scene(root, 1280, 800));
        stage.show();
        stage.toFront();
    }

    @Test
    void unaDireccion_veSusPendientes_yCadaUnoAbreAlgo() {
        VBox seccion = lookup("#miAreaSection").query();
        assertTrue(seccion.isVisible() && seccion.isManaged());
        FlowPane tarjetas = (FlowPane) seccion.getChildren().stream().filter(n -> n instanceof FlowPane)
            .findFirst().orElseThrow();
        for (int i = 0; i < 40 && tarjetas.getChildren().isEmpty(); i++) sleep(100);
        assertFalse(tarjetas.getChildren().isEmpty(), "una tarjeta por pendiente, o \"Todo al día\"");
        for (Node t : tarjetas.getChildren()) {
            boolean todoAlDia = t.getStyleClass().contains("quick-action-card-static");
            assertEquals(!todoAlDia, t.getOnMouseClicked() != null, "cada pendiente se abre con un clic (y con Enter)");
        }
    }

    /** A dirección doesn't see amounts: no "Valor patrimonial" card showing
     *  "—"; the other three figures share the row instead of leaving a gap. */
    @Test
    void unaDireccion_noVeLaTarjetaDeValor_yLasOtrasTresLlenanLaFila() {
        javafx.scene.layout.GridPane cifras = lookup("#statsGrid").query();
        assertTrue(lookup("#cardValorTotal").tryQuery().isEmpty());
        assertEquals(3, cifras.getChildren().size());
        assertEquals(3, cifras.getColumnConstraints().size());
        for (Node tarjeta : cifras.getChildren()) {
            Integer columna = javafx.scene.layout.GridPane.getColumnIndex(tarjeta);
            assertTrue(columna != null && columna < 3, "sin hueco donde estaba la tarjeta de valor");
        }
    }

    /** 12-dic-2026: «Movimientos hoy 0», «Categorías activas 2», a flat chart and a «Ver todos →» that
     *  did nothing (Movimientos is Patrimonio's) were half of an área's Inicio. */
    @Test
    void enLugarDeMovimientos_suGenteYLoQueEstaEnMalEstado() throws Exception {
        assertEquals("PERSONAS CON BIENES", lookup("#tituloMovimientosHoy").<javafx.scene.control.Label>query().getText());
        assertEquals("EN MAL ESTADO", lookup("#tituloCategorias").<javafx.scene.control.Label>query().getText());
        assertFalse(lookup("#cardMovSemana").query().isManaged(), "los movimientos son de Patrimonio");
        assertFalse(lookup("#btnVerTodos").query().isManaged(), "llevaba a una pantalla que el área no tiene");

        int cuantas = PersonasDelArea.cuantas(PersonasDelArea.de(new com.sibim.service.ProductoService().getAll()));
        javafx.scene.control.Label cifra = lookup("#lblMovimientosHoy").query();
        for (int i = 0; i < 60 && !String.valueOf(cuantas).equals(cifra.getText()); i++) sleep(100);
        assertEquals(String.valueOf(cuantas), cifra.getText());
        sleep(300);
        assertEquals(cuantas > 0, lookup("#cardPersonas").query().isVisible(), "sin nadie, no se queda la tarjeta vacía");
        assertEquals(cuantas > 0, lookup("#tituloAnalisis").query().isVisible(), "ni su título solo");
    }

    @Test
    void cadaPersona_seAbreConUnClic_ySiSonMuchasSePidenLasDemas() {
        java.util.List<PersonasDelArea.Persona> muchas = new java.util.ArrayList<>();
        for (int i = 0; i < 14; i++) muchas.add(new PersonasDelArea.Persona("PERSONA FICTICIA " + (char) ('A' + i), 20 - i));
        muchas.add(new PersonasDelArea.Persona(null, 3));
        VBox caja = new VBox();
        java.util.List<String> abiertas = new java.util.ArrayList<>(), impresas = new java.util.ArrayList<>();
        interact(() -> PersonasDelArea.pintar(caja, muchas, abiertas::add, impresas::add));
        javafx.scene.layout.GridPane lista = (javafx.scene.layout.GridPane) caja.getChildren().get(1);
        assertEquals(PersonasDelArea.VISIBLES, lista.getChildren().size());
        var mas = (javafx.scene.control.Button) caja.getChildren().get(2);
        assertEquals("Ver las 14 personas", mas.getText());
        interact(() -> lista.getChildren().get(0).getOnMouseClicked().handle(null));
        assertEquals(java.util.List.of("PERSONA FICTICIA A"), abiertas);
        // 15-dic-2026: each person's resguardo, printed from the same row without opening Bienes.
        var impresora = lista.getChildren().get(0).lookup("." + PersonasDelArea.CLASE_IMPRIMIR);
        assertNotNull(impresora, "cada persona trae su impresora");
        interact(((javafx.scene.control.Button) impresora)::fire);
        assertEquals(java.util.List.of("PERSONA FICTICIA A"), impresas);
        assertEquals(java.util.List.of("PERSONA FICTICIA A"), abiertas, "imprimir no abre Bienes");

        interact(mas::fire);
        var todas = ((javafx.scene.layout.GridPane) caja.getChildren().get(1)).getChildren();
        assertEquals(15, todas.size());
        assertEquals(2, caja.getChildren().size(), "ya no queda qué pedir");
        assertNull(todas.get(14).getOnMouseClicked(), "«Sin resguardante» no es nadie que abrir");
        assertNull(todas.get(14).lookup("." + PersonasDelArea.CLASE_IMPRIMIR), "ni de quién imprimir un resguardo");
    }

    @Test
    void quienTieneLosBienes_deMasAMenos_yAlFinalLosDeNadie() {
        java.util.function.BiFunction<String, Boolean, com.sibim.model.Producto> de = (quien, baja) -> {
            var p = new com.sibim.model.Producto();
            p.setResguardante(quien);
            if (baja) p.setFechaBaja(java.time.LocalDate.of(2026, 1, 5));
            return p;
        };
        var personas = PersonasDelArea.de(java.util.List.of(de.apply("ANA FICTICIA", false), de.apply(null, false),
            de.apply("LUIS EJEMPLO", false), de.apply(" luis ejemplo ", false), de.apply("LUIS EJEMPLO", true), de.apply("  ", false)));
        assertEquals(java.util.List.of(new PersonasDelArea.Persona("LUIS EJEMPLO", 2), new PersonasDelArea.Persona("ANA FICTICIA", 1),
            new PersonasDelArea.Persona(null, 2)), personas, "el de baja no cuenta, y el mismo nombre es una persona");
        assertEquals(2, PersonasDelArea.cuantas(personas));
    }

    @Test
    void loQueFalta_esLoQueFaltaDeVerdad_enUnaSolaTarjeta() {
        com.sibim.model.Producto completo = new com.sibim.model.Producto();
        completo.setFotoUrl("https://x/foto.jpg");
        completo.setUbicacion("Oficina 2");
        completo.setEstadoFisico("BUENO");
        com.sibim.model.Producto vacio = new com.sibim.model.Producto();
        vacio.setUbicacion("   ");
        com.sibim.model.Producto sinFoto = new com.sibim.model.Producto();
        sinFoto.setUbicacion("Bodega");
        sinFoto.setEstadoFisico("REGULAR");
        com.sibim.model.Producto deBaja = new com.sibim.model.Producto();
        deBaja.setFechaBaja(java.time.LocalDate.of(2026, 1, 5));

        MiAreaPanel.Faltas f = MiAreaPanel.faltas(java.util.List.of(completo, vacio, sinFoto, deBaja));
        assertEquals(new MiAreaPanel.Faltas(2, 2, 1, 1), f, "el de baja no cuenta; el completo tampoco");
        assertEquals("sin foto 2 · sin ubicación 1 · sin estado físico 1", f.texto());
        assertEquals("sin foto 1", MiAreaPanel.faltas(java.util.List.of(sinFoto)).texto(), "solo lo que falta");
        assertEquals(0, MiAreaPanel.faltas(java.util.List.of(completo)).bienes());
    }
}
