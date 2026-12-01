package com.sibim.util;

import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 30-nov-2026: «Deshacer» couldn't be seen in its notice, the fields of a form had two heights and the
 *  filter bars ended in a loose line. */
class DisenoParejoTest {

    @BeforeAll
    static void arrancar() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException yaArrancado) { /* ok */ }
        Platform.setImplicitExit(false);
    }

    private static <T> T enFx(Callable<T> c) throws Exception {
        CompletableFuture<T> f = new CompletableFuture<>();
        Platform.runLater(() -> {
            try { f.complete(c.call()); } catch (Throwable t) { f.completeExceptionally(t); }
        });
        return f.get(30, TimeUnit.SECONDS);
    }

    @Test
    void elBotonDeUnAviso_seLee() throws Exception {
        Map<String, Double> contraste = enFx(() -> {
            Map<String, Double> r = new LinkedHashMap<>();
            for (String tipo : List.of("toast-success", "toast-error", "toast-warning", "toast-info")) {
                Button deshacer = new Button("Deshacer");
                deshacer.getStyleClass().add("toast-action-btn");
                HBox aviso = new HBox(deshacer);
                aviso.getStyleClass().addAll("toast-box", tipo);
                Scene s = new Scene(aviso, 400, 60);
                s.getStylesheets().addAll(EscalaTexto.hojas());
                aviso.applyCss();
                Color letra = (Color) deshacer.getTextFill();
                Color fondo = (Color) deshacer.getBackground().getFills().get(0).getFill();
                r.put(tipo, razon(letra, fondo));
            }
            return r;
        });
        contraste.forEach((tipo, r) -> assertTrue(r >= 4.5, tipo + ": «Deshacer» " + r + ":1"));
    }

    private static double razon(Color a, Color b) {
        double la = luz(a), lb = luz(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luz(Color c) {
        double[] v = {c.getRed(), c.getGreen(), c.getBlue()};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    @Test
    void losCamposDeUnFormulario_midenLoMismo() throws Exception {
        Map<String, Double> altos = enFx(() -> {
            ComboBox<String> escribible = new ComboBox<>(), fijo = new ComboBox<>();
            escribible.setEditable(true);
            fijo.getItems().add("BUENO");
            fijo.setValue("BUENO");
            Map<String, Control> campos = new LinkedHashMap<>();
            campos.put("texto", new TextField("A"));
            campos.put("lista escribible", escribible);
            campos.put("lista", fijo);
            campos.put("fecha", new DatePicker());
            Spinner<Integer> numero = new Spinner<>(0, 9, 1);
            numero.setEditable(true);
            campos.put("número", numero);
            VBox caja = new VBox();
            campos.values().forEach(c -> { c.getStyleClass().add("form-input"); caja.getChildren().add(c); });
            DialogPane pane = new DialogPane();
            pane.setContent(caja);
            Scene s = new Scene(pane, 500, 500);
            s.getStylesheets().addAll(EscalaTexto.hojas());
            // Twice: a date's editor comes with its first layout.
            for (int i = 0; i < 2; i++) { pane.applyCss(); pane.layout(); }
            Map<String, Double> r = new LinkedHashMap<>();
            campos.forEach((n, c) -> r.put(n, c.getHeight()));
            return r;
        });
        double texto = altos.get("texto");
        altos.forEach((n, h) -> assertEquals(texto, h, 2.5, n + " — " + altos));
    }

    @Test
    void unaLineaQueNoSeparaNada_noSeDibuja() throws Exception {
        boolean[] seVe = enFx(() -> {
            Region a = grupo(), b = grupo(), c = grupo();
            Separator ab = linea(), bc = linea(), fin = linea();
            Region oculto = grupo();
            oculto.setManaged(false);
            oculto.setVisible(false);
            // 100 + 10 + line + 10 + 100 fits in 240; the third group goes to the next row.
            FlowPane barra = new FlowPane(10, 8, a, ab, b, bc, c, fin, oculto);
            new Scene(barra, 240, 200);
            barra.applyCss();
            barra.resize(240, 200);
            barra.layout();
            SeparadoresDeFiltros.revisar(barra);
            return new boolean[]{ab.isVisible(), bc.isVisible(), fin.isVisible(), bc.isManaged()};
        });
        assertTrue(seVe[0], "entre dos grupos del mismo renglón");
        assertFalse(seVe[1], "al final del renglón, con el siguiente grupo abajo");
        assertFalse(seVe[2], "al final de la barra, antes de un botón que no se ve");
        assertTrue(seVe[3], "guarda su lugar: nada se mueve");
    }

    private static Region grupo() {
        Region r = new Region();
        r.setMinSize(100, 30);
        r.setPrefSize(100, 30);
        return r;
    }

    private static Separator linea() {
        Separator s = new Separator(Orientation.VERTICAL);
        s.setMinSize(4, 20);
        s.setPrefSize(4, 20);
        return s;
    }
}
