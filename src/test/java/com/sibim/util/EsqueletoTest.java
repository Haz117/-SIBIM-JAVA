package com.sibim.util;

import javafx.animation.Animation;
import javafx.animation.Timeline;
import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;
import org.testfx.util.WaitForAsyncUtils;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** What a screen shows while its data comes: only if it takes a while, with the shape of its table, and
 *  without leaving anything moving or the table without what it said when it is empty. */
class EsqueletoTest extends ApplicationTest {

    private StackPane raiz;

    @Override
    public void start(Stage stage) {
        raiz = new StackPane();
        Scene s = new Scene(raiz, 900, 500);
        s.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        stage.setScene(s);
        stage.show();
    }

    private TableView<String> tabla() {
        TableView<String> t = new TableView<>();
        for (String c : List.of("Foto", "Nombre", "Código")) t.getColumns().add(new TableColumn<>(c));
        t.setItems(FXCollections.observableArrayList());
        interact(() -> { raiz.getChildren().setAll(t); raiz.applyCss(); raiz.layout(); });
        return t;
    }

    private static List<Rectangle> bloques(Esqueleto e) {
        return e.getChildren().stream().filter(n -> n instanceof Rectangle r && r.getHeight() > 2 && r.getHeight() < 40)
            .map(n -> (Rectangle) n).toList();
    }

    @Test
    void soloSiTarda_conLaFormaDeSusColumnas() throws Exception {
        TableView<String> t = tabla();
        Esqueleto[] e = new Esqueleto[1];
        interact(() -> {
            t.setPlaceholder(e[0] = Esqueleto.tabla(t));
            assertEquals(0, e[0].getOpacity(), "recién puesto no se ve");
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> e[0].getOpacity() > 0.95);
        interact(() -> {
            raiz.layout();
            List<Rectangle> b = bloques(e[0]);
            assertEquals(14 * 3, b.size(), "un bloque por columna y renglón");
            assertEquals(36, b.get(0).getWidth(), "la foto");
            double x = t.getVisibleLeafColumns().get(0).getWidth() + 12;
            assertEquals(x, b.get(1).getLayoutX() + b.get(1).getX(), 1.5, "bajo su columna");
            t.getColumns().get(0).setVisible(false);
        });
        WaitForAsyncUtils.waitForFxEvents();
        assertEquals(14 * 2, bloques(e[0]).size());
        Timeline luz = e[0].linea();
        interact(() -> raiz.getChildren().clear());
        assertNotEquals(Animation.Status.RUNNING, luz.getStatus());
    }

    @Test
    void conElCirculo_alTerminarVuelveLoQueDecia() {
        TableView<String> t = tabla();
        Label vacia = new Label("No hay nada");
        ProgressIndicator circulo = new ProgressIndicator();
        interact(() -> {
            circulo.setVisible(false);
            t.setPlaceholder(vacia);
            Esqueleto.conCirculo(t, circulo);
            circulo.setVisible(true);
            assertTrue(t.getPlaceholder() instanceof Esqueleto);
            circulo.setVisible(false);
            assertSame(vacia, t.getPlaceholder());
            // The controller said something else meanwhile: that stays.
            circulo.setVisible(true);
            Label otra = new Label("Nada coincide");
            t.setPlaceholder(otra);
            circulo.setVisible(false);
            assertSame(otra, t.getPlaceholder());
            // With rows, a refresh doesn't touch it.
            t.getItems().add("x");
            circulo.setVisible(true);
            assertSame(otra, t.getPlaceholder());
        });
    }

    @Test
    void lasCifras_hastaQueLlegan() throws Exception {
        Label cifra = new Label("—"), ya = new Label("12");
        cifra.getStyleClass().add("rich-stat-value");
        ya.getStyleClass().add("rich-stat-value");
        interact(() -> {
            VBox v = new VBox(cifra, ya);
            raiz.getChildren().setAll(v);
            Esqueleto.cifras(v);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> cifra.getStyleClass().contains("esqueleto-cifra"));
        assertFalse(ya.getStyleClass().contains("esqueleto-cifra"));
        interact(() -> cifra.setText("2,979"));
        assertFalse(cifra.getStyleClass().contains("esqueleto-cifra"));
    }

    /** The wine ends exactly in the band, with its texts where the band has them. */
    @Test
    void elManto_terminaEnLaBanda() throws Exception {
        Entrada.Manto[] m = new Entrada.Manto[1];
        boolean[] ya = {false};
        interact(() -> {
            raiz.getChildren().add(m[0] = new Entrada.Manto("Buenas tardes,", "Ana Prueba"));
            m[0].cubre(0, 900, 500);
            assertEquals(900, m[0].getWidth());
            m[0].encoge(new javafx.geometry.BoundingBox(240, 16, 600, 96), () -> ya[0] = true);
        });
        WaitForAsyncUtils.waitFor(5, TimeUnit.SECONDS, () -> ya[0]);
        assertEquals(240, m[0].getLayoutX(), 0.5);
        assertEquals(16, m[0].getLayoutY(), 0.5);
        assertEquals(600, m[0].getWidth(), 0.5);
        assertEquals(96, m[0].getHeight(), 0.5);
        var textos = m[0].getChildren().get(0);
        assertEquals(22, textos.getLayoutX(), 0.5);
        assertEquals(14, textos.getLayoutY(), 0.5);
    }
}
