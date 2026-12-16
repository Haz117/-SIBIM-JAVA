package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.service.SiacorExcel;
import com.sibim.service.SiacorPorPoner;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** 16-dic-2026: Bienes › Revisar datos › «Claves SIACOR desde su Excel…». */
class ClavesSiacorExcelVentanaTest extends ApplicationTest {

    private final List<String> puestas = Collections.synchronizedList(new ArrayList<>());
    private final AtomicReference<List<String>> devuelto = new AtomicReference<>();

    @Override
    public void start(Stage stage) {
        DatabaseConfig.setDemoMode(true);
        stage.setScene(new Scene(new Pane(), 200, 100));
        stage.show();
    }

    @AfterEach
    void salir() {
        interact(() -> new ArrayList<>(Window.getWindows()).stream()
            .filter(w -> w.getScene().getRoot() instanceof DialogPane).forEach(Window::hide));
        DatabaseConfig.setDemoMode(false);
    }

    private static Producto bien(String id, String codigo, String nombre, String serie) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo(codigo); p.setNombre(nombre); p.setNumeroSerie(serie);
        p.setPrecioCompra(new BigDecimal("22371.76")); p.setArea("Despacho de Presidencia");
        return p;
    }

    private static SiacorExcel.Renglon renglon(String clave, String desc, String serie) {
        boolean laptop = desc.startsWith("LAP");
        return new SiacorExcel.Renglon(3, clave, desc, laptop ? "DELL" : "SIN MARCA", laptop ? "INSPIRON 3520" : "SIN MODELO", serie, new BigDecimal("22371.76"),
            LocalDate.of(2023, 12, 11), "ANA PRUEBA", "");
    }

    private DialogPane abrir() throws Exception {
        List<Producto> bienes = List.of(bien("a", "PRES/08", "LAPTOP DELL INSPIRON 3520", "AB12CD3"),
            bien("b", "TES/42", "LAPTOP DELL INSPIRON 3520", "EF34GH5"),
            bien("c", "SOP/01", "SILLA OPERATIVA", null));
        SiacorExcel.Lectura lectura = new SiacorExcel.Lectura(List.of(
            renglon("5150010045I", "LAP TOP HP", "AB12CD3"),
            renglon("5150010046I", "LAP TOP HP", "QR90ST1"),
            renglon("5110010068I", "ESCRITORIO EN L", "SERIE 55")), 2, 0);
        SiacorPorPoner.Propuesta propuesta = SiacorPorPoner.proponer(lectura, bienes);
        Platform.runLater(() -> devuelto.set(ClavesSiacorExcelDialog.show("SIACOR.xlsx", lectura, propuesta,
            (id, clave) -> puestas.add(id + "=" + clave))));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        return (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane).findFirst().orElseThrow().getScene().getRoot();
    }

    private static List<String> textos(DialogPane p, Class<? extends Labeled> tipo) {
        List<String> out = new ArrayList<>();
        for (Node n : p.lookupAll("*")) if (tipo.isInstance(n) && n.isVisible() && ((Labeled) n).getText() != null) out.add(((Labeled) n).getText());
        return out;
    }

    private void cerrar(DialogPane p) {
        Button b = p.lookupAll(".button").stream().map(n -> (Button) n).filter(x -> "Cerrar".equals(x.getText())).findFirst().orElseThrow();
        interact(b::fire);
    }

    private static ToggleButton chip(DialogPane p, String empieza) {
        return p.lookupAll(".filter-chip").stream().map(n -> (ToggleButton) n)
            .filter(b -> b.getText().startsWith(empieza)).findFirst().orElseThrow();
    }

    @Test
    void abreEnLasClaras_yPonerLaGuardaEnSuBien() throws Exception {
        DialogPane panel = abrir();
        assertEquals("Claras (1)", chip(panel, "Claras").getText(), "PRES/08 tiene la serie de 5150010045I");
        assertEquals("Por elegir (1)", chip(panel, "Por elegir").getText(), "5150010046I se parece a las dos laptops");
        assertEquals("Sin parecido (1)", chip(panel, "Sin parecido").getText(), "ninguna silla es escritorio");
        assertTrue(chip(panel, "Claras").isSelected());
        assertTrue(textos(panel, Label.class).stream().anyMatch(t -> t.startsWith("En SIACOR: Serie AB12CD3")));

        Button poner = panel.lookupAll(".button").stream().map(n -> (Button) n)
            .filter(b -> "Poner".equals(b.getText()) && b.isVisible()).findFirst().orElseThrow();
        interact(poner::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> !puestas.isEmpty());
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> textos(panel, ToggleButton.class).contains("Puestas aquí (1)"));

        assertEquals(List.of("a=5150010045I"), puestas);
        assertEquals("Claras (0)", chip(panel, "Claras").getText());
        interact(() -> chip(panel, "Por elegir").setSelected(true));
        @SuppressWarnings("unchecked") ComboBox<SiacorPorPoner.Candidato> cual =
            (ComboBox<SiacorPorPoner.Candidato>) panel.lookupAll(".combo-box").iterator().next();
        assertEquals(List.of("TES/42"), cual.getItems().stream().map(c -> c.bien().getCodigo()).toList(),
            "PRES/08 ya tiene clave: no se ofrece para otra");
        assertTrue(textos(panel, Button.class).contains("Sacar a Excel"), "las que faltan, para revisarlas en papel");

        cerrar(panel);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> devuelto.get() != null);
        assertEquals(List.of("a"), devuelto.get(), "para el Deshacer");
    }

    @Test
    void siNoSePuede_loDiceEnSuRenglon() throws Exception {
        List<Producto> bienes = List.of(bien("a", "PRES/08", "LAPTOP DELL INSPIRON 3520", "AB12CD3"));
        SiacorExcel.Lectura lectura = new SiacorExcel.Lectura(List.of(renglon("5150010045I", "LAP TOP HP", "AB12CD3")), 0, 0);
        Platform.runLater(() -> devuelto.set(ClavesSiacorExcelDialog.show("SIACOR.xlsx", lectura, SiacorPorPoner.proponer(lectura, bienes),
            (id, clave) -> { throw new IllegalStateException("La clave 5150010045I ya la tiene TES/42"); })));
        WaitForAsyncUtils.waitFor(15, TimeUnit.SECONDS, () -> Window.getWindows().stream().anyMatch(w -> w.getScene().getRoot() instanceof DialogPane));
        WaitForAsyncUtils.waitForFxEvents();
        DialogPane panel = (DialogPane) Window.getWindows().stream().filter(w -> w.getScene().getRoot() instanceof DialogPane)
            .findFirst().orElseThrow().getScene().getRoot();

        Button poner = panel.lookupAll(".button").stream().map(n -> (Button) n).filter(b -> "Poner".equals(b.getText())).findFirst().orElseThrow();
        interact(poner::fire);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> textos(panel, Label.class).stream().anyMatch(t -> t.startsWith("No se puso")));

        assertTrue(textos(panel, Label.class).stream().anyMatch(t -> t.contains("ya la tiene TES/42")));
        assertEquals("Claras (1)", chip(panel, "Claras").getText(), "sigue por poner");
        cerrar(panel);
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> devuelto.get() != null);
        assertTrue(devuelto.get().isEmpty());
    }
}
