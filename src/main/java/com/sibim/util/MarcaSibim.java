package com.sibim.util;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineJoin;
import javafx.util.Duration;

/** The box of SIBIM (24 × 24), to be drawn line by line: its outline and its four faces. */
public final class MarcaSibim {

    private static final String[] TRAZOS = {
        "M2,10.96C1.5,10.68 1.35,10.07 1.63,9.59L3.13,7C3.24,6.8 3.41,6.66 3.6,6.58L11.43,2.18C11.59,2.06 11.79,2 12,2"
            + "C12.21,2 12.41,2.06 12.57,2.18L20.47,6.62C20.66,6.72 20.82,6.88 20.91,7.08L22.36,9.6C22.64,10.08 22.47,10.69 22,10.96"
            + "L21,11.54V16.5C21,16.88 20.79,17.21 20.47,17.38L12.57,21.82C12.41,21.94 12.21,22 12,22C11.79,22 11.59,21.94 11.43,21.82"
            + "L3.53,17.38C3.21,17.21 3,16.88 3,16.5V10.96C2.7,11.13 2.32,11.14 2,10.96",
        "M12,4.15V10.85L17.96,7.5L12,4.15",
        "M5,15.91L11,19.29V12.58L5,9.21V15.91",
        "M19,15.91V12.69L14,15.59C13.67,15.77 13.3,15.76 13,15.6V19.29L19,15.91",
        "M13.85,13.36L20.13,9.73L19.55,8.72L13.27,12.35L13.85,13.36"
    };
    /** The length of each line, for its dash. */
    private static final double[] LARGOS = {63.8, 20.4, 27.2, 20.7, 16.9};

    private MarcaSibim() {}

    /** The box, filled. */
    public static SVGPath llena(Color color) {
        SVGPath s = new SVGPath();
        s.setContent(String.join(" ", TRAZOS));
        s.setFill(color);
        return s;
    }

    /** Its lines, all drawn. */
    public static Group trazos(Color color, double grueso) {
        Group g = new Group();
        for (String t : TRAZOS) {
            SVGPath s = new SVGPath();
            s.setContent(t);
            s.setFill(Color.TRANSPARENT);
            s.setStroke(color);
            s.setStrokeWidth(grueso);
            s.setStrokeLineJoin(StrokeLineJoin.ROUND);
            g.getChildren().add(s);
        }
        return g;
    }

    /** Adds to {@code linea} the drawing of {@link #trazos}: the outline in {@code ms} from {@code desde}, the faces while it goes. */
    public static void dibuja(Timeline linea, Group trazos, double desde, double ms) {
        for (int i = 0; i < trazos.getChildren().size(); i++) {
            SVGPath s = (SVGPath) trazos.getChildren().get(i);
            double largo = LARGOS[i] + 1;
            s.getStrokeDashArray().setAll(largo, largo);
            s.setStrokeDashOffset(largo);
            double de = i == 0 ? desde : desde + ms * (0.45 + (i - 1) * 0.14), a = i == 0 ? desde + ms : de + ms * 0.54;
            linea.getKeyFrames().addAll(
                new KeyFrame(Duration.millis(de), new KeyValue(s.strokeDashOffsetProperty(), largo)),
                new KeyFrame(Duration.millis(a), new KeyValue(s.strokeDashOffsetProperty(), 0, Interpolator.EASE_BOTH)));
        }
    }
}
