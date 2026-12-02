package com.sibim.util;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

import java.util.List;

/**
 * Coming into the system after the sign-in (1-dic-2026: «se siente brusco»): the wine of the sign-in covers
 * the window and greets by name, the window takes its size behind it, and it shrinks into the welcome band
 * of Inicio while the menu comes in from the left and the cards rise. Each part asks here whether somebody
 * is coming in, so going back to Inicio later is as quick as always.
 */
public final class Entrada {

    /** How long the wine covers the system before it shrinks: the window has its size by then. */
    public static final int CUBIERTO = 420;
    private static final int ENCOGE = 740;
    public static final Interpolator CURVA = Interpolator.SPLINE(0.6, 0, 0.15, 1);
    private static final Interpolator LLEGADA = Interpolator.SPLINE(0.25, 0.1, 0.1, 1);
    private static volatile long hasta;
    private static boolean delInicio;

    /** The sign-in that is being loaded comes out of the splash (MainApp moves its panels). */
    public static boolean delInicio() { return delInicio; }
    public static void delInicio(boolean v) { delInicio = v; }

    private Entrada() {}

    /** Somebody is coming in, from now. */
    public static void empieza() { hasta = System.nanoTime() + 1_500_000_000L; }

    public static boolean enCurso() { return AnimationUtils.isEnabled() && System.nanoTime() < hasta; }

    /** From ({@code x}, {@code y}) to its place, {@code espera} ms after the wine starts to shrink. */
    public static void llega(Node n, double x, double y, int ms, int espera) {
        if (n == null || !AnimationUtils.isEnabled()) return;
        n.setTranslateX(x);
        n.setTranslateY(y);
        if (y != 0) n.setOpacity(0);
        TranslateTransition va = new TranslateTransition(Duration.millis(ms), n);
        va.setToX(0);
        va.setToY(0);
        va.setInterpolator(LLEGADA);
        ParallelTransition t = new ParallelTransition(va);
        if (y != 0) {
            FadeTransition f = new FadeTransition(Duration.millis(ms * 0.8), n);
            f.setToValue(1);
            t.getChildren().add(f);
        }
        t.setDelay(Duration.millis(CUBIERTO + espera));
        t.play();
    }

    /** One after another, from below. */
    public static void suben(List<? extends Node> nodos, int espera, int cada) {
        int i = 0;
        for (Node n : nodos) llega(n, 0, 26, 420, espera + cada * i++);
    }

    /** The wine, with its greeting; on top of everything, where it is put by hand. */
    public static final class Manto extends Pane {
        private static final double GRANDE = 1.75;
        private final VBox textos;
        private final Rectangle recorte = new Rectangle();
        private final Scale escala = new Scale(GRANDE, GRANDE, 0, 0);
        private double ancho, alto;

        public Manto(String saludo, String nombre) {
            getStyleClass().add("entrada-manto");
            setManaged(false);
            Label s = new Label(saludo), n = new Label(nombre);
            s.getStyleClass().add("banner-greeting");
            n.getStyleClass().add("banner-name");
            textos = new VBox(5, s, n);
            textos.getTransforms().add(escala);
            getChildren().add(textos);
            setClip(recorte);
        }

        /** Over a whole window. */
        public void cubre(double y, double w, double h) {
            ancho = w;
            alto = h;
            coloca(0, y, w, h, 0);
        }

        /** {@code p}: 0 over the window, 1 in its band. */
        private void coloca(double x, double y, double w, double h, double p) {
            resizeRelocate(x, y, w, h);
            recorte.setWidth(w);
            recorte.setHeight(h);
            recorte.setArcWidth(28 * p);
            recorte.setArcHeight(28 * p);
            double k = GRANDE + (1 - GRANDE) * p;
            escala.setX(k);
            escala.setY(k);
            textos.applyCss();
            textos.autosize();
            double deX = Math.max(60, ancho * 0.09), deY = Math.max(40, (alto - textos.prefHeight(-1) * GRANDE) / 2);
            textos.relocate(Math.round(deX + (22 - deX) * p), Math.round(deY + (14 - deY) * p));
        }

        @Override
        protected void layoutChildren() { /* placed by hand */ }

        /** Covers the sign-in, from its panel ({@code desde} px wide) to the whole of it, and greets. */
        public void entra(double desde, Runnable luego) {
            recorte.setWidth(desde);
            setOpacity(desde > 0 ? 0 : 1);   // out of the panel's own dark
            Timeline t = new Timeline(new KeyFrame(Duration.millis(200), new KeyValue(opacityProperty(), 1, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(560), new KeyValue(recorte.widthProperty(), ancho, CURVA)));
            for (int i = 0; i < textos.getChildren().size(); i++) {
                Node n = textos.getChildren().get(i);
                n.setOpacity(0);
                n.setTranslateY(8);
                t.getKeyFrames().addAll(
                    new KeyFrame(Duration.millis(260 + i * 130), new KeyValue(n.opacityProperty(), 0), new KeyValue(n.translateYProperty(), 8)),
                    new KeyFrame(Duration.millis(600 + i * 130), new KeyValue(n.opacityProperty(), 1, Interpolator.EASE_OUT),
                        new KeyValue(n.translateYProperty(), 0, Interpolator.EASE_OUT)));
            }
            t.getKeyFrames().add(new KeyFrame(Duration.millis(1050)));
            t.setOnFinished(e -> luego.run());
            t.play();
        }

        /** Into {@code b}, the welcome band, in its parent's coordinates. */
        public void encoge(Bounds b, Runnable luego) {
            double y0 = getLayoutY();
            DoubleProperty p = new SimpleDoubleProperty(0);
            p.addListener((o, a, v) -> {
                double q = v.doubleValue();
                coloca(b.getMinX() * q, y0 + (b.getMinY() - y0) * q,
                    ancho + (b.getWidth() - ancho) * q, alto + (b.getHeight() - alto) * q, q);
            });
            Timeline t = new Timeline(new KeyFrame(Duration.millis(ENCOGE), new KeyValue(p, 1, CURVA)));
            t.setOnFinished(e -> luego.run());
            t.play();
        }
    }
}
