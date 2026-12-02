package com.sibim.util;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.collections.WeakListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * What a screen shows while its data comes: the shape of what is coming — the photo, the name, the
 * number… under the columns the table really has — with a light that goes across it (1-dic-2026; it was
 * seven gray bars, all the same, on five screens, and a spinning circle on the others).
 *
 * <p>Only when it takes more than {@value #ESPERA} ms: shown always, it flashed on the screens that
 * open at once. The light is one band over the blocks (on white it isn't seen), so a slow computer
 * moves a single thing; with animations off it doesn't move.
 */
public final class Esqueleto extends Pane {

    /** Less than this and nothing is shown: the data gets there first. */
    static final int ESPERA = 200;
    private static final int RENGLONES = 14;
    private static final double ALTO = 44, LUZ = 240;
    private static final Color BLOQUE = Color.web("#F1DFE5"), RAYA = Color.web("#F6EEF1");

    private final TableView<?> tabla;
    private final List<Rectangle> rayas = new ArrayList<>();
    private final List<List<Rectangle>> bloques = new ArrayList<>();
    private final Rectangle luz = new Rectangle(LUZ, 10), recorte = new Rectangle();
    private final DoubleProperty paso = new SimpleDoubleProperty(0);
    private final Timeline linea = new Timeline(
        new KeyFrame(Duration.ZERO, new KeyValue(paso, 0)),
        new KeyFrame(Duration.millis(1350), new KeyValue(paso, 1, Interpolator.EASE_BOTH)));
    private final Timeline entra = new Timeline(
        new KeyFrame(Duration.millis(ESPERA), new KeyValue(opacityProperty(), 0)),
        new KeyFrame(Duration.millis(ESPERA + 180), new KeyValue(opacityProperty(), 1)));
    private final ListChangeListener<TableColumn<?, ?>> alCambiarColumnas = c -> armar();

    private Esqueleto(TableView<?> tabla) {
        this.tabla = tabla;
        getStyleClass().add("skeleton");
        setMouseTransparent(true);
        setAccessibleText("Cargando");
        setClip(recorte);
        luz.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
            new Stop(0, Color.TRANSPARENT), new Stop(0.5, Color.rgb(255, 255, 255, 0.85)), new Stop(1, Color.TRANSPARENT)));
        paso.addListener((o, a, b) -> luz.setTranslateX(-LUZ + b.doubleValue() * (getWidth() + LUZ)));
        if (tabla != null) tabla.getVisibleLeafColumns().addListener(new WeakListChangeListener<>(alCambiarColumnas));
        armar();
        linea.setCycleCount(Animation.INDEFINITE);
        setOpacity(0);
        entra.play();
        if (AnimationUtils.isEnabled()) linea.play();
        // What is no longer on screen doesn't go on moving.
        sceneProperty().addListener((o, a, b) -> { if (b == null && a != null) linea.stop(); });
    }

    /** The shape of the rows of {@code t}, by its columns. */
    public static Esqueleto tabla(TableView<?> t) { return new Esqueleto(t); }

    /** Rows of a list that isn't a table (the Organigrama). */
    public static Esqueleto renglones() {
        Esqueleto e = new Esqueleto(null);
        e.setPrefHeight(ALTO * 9);
        e.getStyleClass().add("esqueleto-lista");
        e.recorte.setArcWidth(28);
        e.recorte.setArcHeight(28);
        return e;
    }

    /** What {@link AnimationUtils#buildSkeletonPlaceholder} gives back: stopping it stops the light. */
    Timeline linea() { return linea; }

    void parar() {
        linea.stop();
        entra.stop();
    }

    private int columnas() { return tabla == null ? 3 : tabla.getVisibleLeafColumns().size(); }

    private double ancho(int columna) {
        if (tabla != null) return tabla.getVisibleLeafColumns().get(columna).getWidth();
        return columna == 0 ? 60 : columna == 1 ? Math.max(200, getWidth() * 0.6) : Math.max(120, getWidth() * 0.3);
    }

    private boolean esFoto(int columna) {
        if (tabla == null) return columna == 0;
        String t = tabla.getVisibleLeafColumns().get(columna).getText();
        return t != null && t.equalsIgnoreCase("Foto");
    }

    private void armar() {
        rayas.clear();
        bloques.clear();
        List<Node> todo = new ArrayList<>();
        for (int i = 0; i < RENGLONES; i++) {
            Rectangle raya = new Rectangle(10, 1, RAYA);
            rayas.add(raya);
            todo.add(raya);
            List<Rectangle> fila = new ArrayList<>();
            for (int c = 0; c < columnas(); c++) {
                Rectangle b = new Rectangle(10, 11, BLOQUE);
                b.setArcWidth(11);
                b.setArcHeight(11);
                b.setOpacity(Math.max(0.35, 1 - i * 0.06));
                fila.add(b);
                todo.add(b);
            }
            bloques.add(fila);
        }
        todo.add(luz);
        getChildren().setAll(todo);
        requestLayout();
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth(), h = getHeight();
        recorte.setWidth(w);
        recorte.setHeight(h);
        luz.setHeight(h);
        for (int i = 0; i < RENGLONES; i++) {
            double y = i * ALTO;
            rayas.get(i).setWidth(w);
            rayas.get(i).relocate(0, y + ALTO - 1);
            double x = 0;
            List<Rectangle> fila = bloques.get(i);
            for (int c = 0; c < fila.size() && c < columnas(); c++) {
                Rectangle b = fila.get(c);
                double a = ancho(c);
                if (esFoto(c)) {
                    b.setWidth(36);
                    b.setHeight(28);
                    b.relocate(x + Math.max(6, (a - 36) / 2), y + (ALTO - 28) / 2);
                } else {
                    // Not all the same: from half to nine tenths of their column, always the same ones.
                    double f = 0.5 + 0.4 * (((i * 37 + c * 61) % 100) / 100.0);
                    b.setWidth(Math.max(14, (a - 24) * f));
                    b.relocate(x + 12, y + (ALTO - 11) / 2);
                }
                x += a;
            }
        }
    }

    /** While {@code circulo} turns and {@code t} has no rows, its skeleton; then, what it had. */
    public static void conCirculo(TableView<?> t, ProgressIndicator circulo) {
        if (t == null || circulo == null) return;
        Esqueleto[] puesto = {null};
        Node[] antes = {null};
        ChangeListener<Boolean> alGirar = (o, a, gira) -> {
            if (gira && puesto[0] == null && t.getItems() != null && t.getItems().isEmpty()) {
                antes[0] = t.getPlaceholder();
                puesto[0] = tabla(t);
                t.setPlaceholder(puesto[0]);
            } else if (!gira && puesto[0] != null) {
                puesto[0].parar();
                if (t.getPlaceholder() == puesto[0]) t.setPlaceholder(antes[0]);
                puesto[0] = null;
            }
        };
        circulo.visibleProperty().addListener(alGirar);
        if (circulo.isVisible()) alGirar.changed(null, false, true);
    }

    /** The figures of the summary cards that still say «—»: a block until they come. */
    public static void cifras(Parent pantalla) {
        for (Node n : pantalla.lookupAll(".rich-stat-value")) {
            if (!(n instanceof Label l) || !"—".equals(l.getText()) || l.textProperty().isBound()) continue;
            ChangeListener<String>[] alLlegar = nuevo();
            PauseTransition espera = new PauseTransition(Duration.millis(ESPERA));
            espera.setOnFinished(e -> {
                if (!"—".equals(l.getText())) return;
                l.getStyleClass().add("esqueleto-cifra");
                l.setMaxWidth(Region.USE_PREF_SIZE);
            });
            // A figure that stays in «—» (there is none) says so in the end.
            PauseTransition tope = new PauseTransition(Duration.seconds(6));
            Runnable quitar = () -> {
                l.getStyleClass().remove("esqueleto-cifra");
                l.textProperty().removeListener(alLlegar[0]);
                espera.stop();
                tope.stop();
            };
            alLlegar[0] = (o, a, b) -> quitar.run();
            l.textProperty().addListener(alLlegar[0]);
            tope.setOnFinished(e -> quitar.run());
            espera.play();
            tope.play();
        }
    }

    @SuppressWarnings("unchecked")
    private static ChangeListener<String>[] nuevo() { return new ChangeListener[]{null}; }
}
