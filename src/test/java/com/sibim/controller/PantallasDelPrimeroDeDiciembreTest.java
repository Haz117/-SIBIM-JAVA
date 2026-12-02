package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.util.Desplazamiento;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** What came on 1-dic-2026 for the screens: the rings of Inicio, what goes under a bien's name and
 *  Configuración by sections. */
class PantallasDelPrimeroDeDiciembreTest extends ApplicationTest {

    private StackPane raiz;

    @Override
    public void start(Stage stage) {
        raiz = new StackPane();
        Scene s = new Scene(raiz, 1000, 700);
        s.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        stage.setScene(s);
        stage.show();
    }

    private static Producto bien(String id) {
        Producto p = new Producto();
        p.setId(id);
        p.setCodigo("TES/" + id);
        p.setNombre("SILLA");
        p.setStockActual(1);
        return p;
    }

    @Test
    void losAnillos_cuentanLoQueYaTieneCadaBien() {
        Producto a = bien("1"), b = bien("2"), c = bien("3");
        a.setPrecioCompra(new BigDecimal("100"));
        a.setFechaAdquisicion(LocalDate.of(2026, 1, 1));
        a.setEtiquetado(true);
        b.setPrecioCompra(BigDecimal.ONE);   // $1.00 is as good as none
        var m = AvanceInventario.metas(List.of(a, b, c), Set.of("1", "2"));
        assertEquals(List.of("Costo", "Fecha", "Vida útil", "Foto", "Resguardo", "Etiqueta"), m.stream().map(AvanceInventario.Meta::nombre).toList());
        assertEquals(List.of(1L, 1L, 0L, 0L, 2L, 1L), m.stream().map(AvanceInventario.Meta::hechos).toList());
        assertEquals(33, m.get(0).porciento());
        assertEquals(2, m.get(0).faltan());
        assertEquals("completar:PRECIO", m.get(0).abrir());
        // Never 100 % with one missing, nor 0 % with one done.
        assertEquals(99, new AvanceInventario.Meta("x", 2978, 2979, "", "").porciento());
        assertEquals(1, new AvanceInventario.Meta("x", 1, 2979, "", "").porciento());
        assertEquals(100, new AvanceInventario.Meta("x", 5, 5, "", "").porciento());
        assertEquals(0, new AvanceInventario.Meta("x", 0, 0, "", "").porciento());
    }

    @Test
    void losAnillos_sePintan_yElCompletoNoEsBoton() {
        HBox caja = new HBox();
        interact(() -> {
            AvanceInventario.pintar(caja, List.of(new AvanceInventario.Meta("Costo", 1, 4, "productos", "completar:PRECIO"),
                new AvanceInventario.Meta("Foto", 4, 4, "productos", "fotoscarpeta")));
            raiz.getChildren().setAll(caja);
        });
        assertEquals(2, caja.getChildren().size());
        assertEquals(javafx.scene.AccessibleRole.BUTTON, caja.getChildren().get(0).getAccessibleRole());
        assertEquals(javafx.scene.AccessibleRole.TEXT, caja.getChildren().get(1).getAccessibleRole());
        assertTrue(caja.getChildren().get(0).getAccessibleText().contains("25 por ciento"), caja.getChildren().get(0).getAccessibleText());
        assertTrue(caja.lookupAll(".anillo-falta").stream().anyMatch(n -> n instanceof Label l && l.getText().equals("faltan 3")));
    }

    @Test
    void bajoElNombre_loQueDistingueUnBienDeOtro() {
        Producto p = bien("1");
        assertEquals("", ProductosColumnSetup.detalle(p));
        p.setMarca("REQUIEZ");
        p.setModelo("S/M");
        p.setNumeroSerie("SN-4471");
        assertEquals("REQUIEZ · serie SN-4471", ProductosColumnSetup.detalle(p));
        p.setMarca("SIN MARCA");
        p.setStockActual(4);
        assertEquals("4 piezas · serie SN-4471", ProductosColumnSetup.detalle(p));
        p.setNumeroSerie("N/A");
        assertEquals("4 piezas", ProductosColumnSetup.detalle(p));
        assertEquals("", ProductosColumnSetup.detalle(null));
    }

    private static VBox tarjeta(String titulo, Node... dentro) {
        Label l = new Label(titulo);
        l.getStyleClass().add("card-title");
        VBox v = new VBox(l);
        v.getChildren().addAll(dentro);
        return v;
    }

    @Test
    void configuracion_unaSeccionALaVez_yLoDeDentroTraeLaSuya() {
        HBox encabezado = new HBox();
        encabezado.getStyleClass().add("page-header");
        VBox aviso = new VBox(), cuenta = new VBox(new Label("yo"));
        aviso.setId("avisoFormatos");
        cuenta.setId("profileCard");
        TextField firma = new TextField();
        VBox municipio = tarjeta("Configuración del Sistema", firma), usuarios = tarjeta("Gestión de Usuarios"), oculta = tarjeta("Otra"),
            respaldos = tarjeta("Respaldo y Restauración");
        oculta.setVisible(false);
        oculta.setManaged(false);   // not for this account
        VBox pagina = new VBox(encabezado, aviso, cuenta, municipio, usuarios, oculta, respaldos);
        interact(() -> {
            raiz.getChildren().setAll(new ScrollPane(pagina));
            raiz.applyCss();
            ConfigIndice.actualizar(cuenta);
        });
        VBox lista = (VBox) pagina.lookup("#configLista");
        assertEquals(List.of("Mi cuenta y versión", "Municipio y firmas", "Usuarios", "Respaldos"),
            lista.getChildren().stream().map(n -> ((Button) n).getText()).toList());
        assertSame(encabezado, pagina.getChildren().get(0), "el encabezado se queda arriba");
        assertTrue(cuenta.isManaged());
        assertFalse(municipio.isManaged());
        interact(() -> Desplazamiento.mostrar(firma));
        assertTrue(municipio.isManaged());
        assertFalse(cuenta.isManaged());
        // A card that comes later gets in the list, and what was open stays open.
        interact(() -> {
            ((VBox) respaldos.getParent()).getChildren().add(tarjeta("Notificaciones por Email"));
            ConfigIndice.actualizar(cuenta);
        });
        assertEquals(5, lista.getChildren().size());
        assertTrue(municipio.isManaged());
        assertFalse(oculta.isManaged());
        interact(() -> ((Button) lista.getChildren().get(0)).fire());
        assertTrue(cuenta.isManaged());
    }

    @Test
    void configuracion_conPocasSecciones_seQuedaComoEra() {
        VBox cuenta = new VBox();
        cuenta.setId("profileCard");
        VBox acc = tarjeta("Accesibilidad y rendimiento");
        HBox encabezado = new HBox();
        encabezado.getStyleClass().add("page-header");
        VBox pagina = new VBox(encabezado, cuenta, acc);
        interact(() -> { raiz.getChildren().setAll(new ScrollPane(pagina)); raiz.applyCss(); ConfigIndice.actualizar(cuenta); });
        assertTrue(cuenta.isManaged());
        assertTrue(acc.isManaged());
        assertFalse(pagina.lookup("#configLista").isManaged());
    }
}
