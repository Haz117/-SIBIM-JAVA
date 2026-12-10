package com.sibim.util;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The little animation over the points of a step of the guides: what it says, done once in front of
 * whoever reads it (1-dic-2026: «animaciones ilustrativas o mini videos para que quede todo claro»).
 *
 * <p>Drawn, not recorded: no real data, sharp at any size, and it doesn't get old when a button
 * changes. A scene is written as a script — each call goes after the one before ({@link #junto} for
 * what happens at the same time). It plays {@value #VUELTAS} times and stays on its end, with a button
 * to see it again; with animations off (or in light mode) it shows its end and only plays if asked.
 * Everything is placed by hand on {@value #W} × {@value #H} and its letters have their own size, so
 * «Texto: Grande» doesn't move anything.
 */
final class GuiaEscena {

    static final double W = 412, H = 134;
    private static final int VUELTAS = 2;

    static final String GUINDA = "#9F2241", GUINDA_D = "#691C32", ROSA = "#FBEFF3", TINTA = "#334155", GRIS = "#5B6B80",
        LINEA = "#D8E0EA", FONDO = "#F6F8FB", VERDE = "#047857", VERDE_F = "#DCFCE7", AMBAR = "#92400E", AMBAR_F = "#FEF3C7",
        DORADO = "#8A6A2F", DORADO_F = "#F6EEDD";

    /** Something drawn: where it is, so the cursor can go to it. */
    static class Pieza {
        final Node nodo;
        double x, y;
        final double w, h;
        Label letra;
        Pieza(Node nodo, double x, double y, double w, double h) { this.nodo = nodo; this.x = x; this.y = y; this.w = w; this.h = h; }
        /** The text it has now, after {@link #cambia}, as a piece of its own. */
        Pieza conLetra() { return letra == null || letra == nodo ? this : new Pieza(letra, x, y, w, h); }
    }

    /** A row of a table: its number, its name and who has it, each one apart to change it. */
    static final class Fila extends Pieza {
        Pieza codigo, nombre, persona, luz;
        Fila(Node n, double x, double y, double w, double h) { super(n, x, y, w, h); }
    }

    /** A box to write in. */
    static final class Campo extends Pieza {
        Pieza marco;
        Label pista;
        Campo(Node n, double x, double y, double w, double h) { super(n, x, y, w, h); }
    }

    private final String que;
    private final Pane lienzo = new Pane();
    private final List<KeyFrame> cuadros = new ArrayList<>();
    private final Map<DoubleProperty, Double> inicial = new LinkedHashMap<>(), valor = new LinkedHashMap<>();
    private final Polygon cursor = new Polygon(0, 0, 0, 15, 3.6, 11.8, 6.2, 17.4, 8.7, 16.2, 6.2, 10.8, 11, 10.8);
    private final Circle onda = new Circle(7);
    private double t = 300, cx, cy;
    private boolean conCursor;

    /** @param que what it shows, for a screen reader */
    GuiaEscena(String que) {
        this.que = que;
        lienzo.setMinSize(W, H);
        lienzo.setPrefSize(W, H);
        lienzo.setMaxSize(W, H);
        Rectangle recorte = new Rectangle(W, H);
        recorte.setArcWidth(20);
        recorte.setArcHeight(20);
        lienzo.setClip(recorte);
        cursor.setFill(Color.WHITE);
        cursor.setStroke(Color.web("#1E293B"));
        cursor.setStrokeWidth(1.2);
        cursor.setVisible(false);
        onda.setFill(Color.TRANSPARENT);
        onda.setStroke(Color.web(GUINDA));
        onda.setStrokeWidth(2);
        onda.setOpacity(0);
        cx = W - 46;
        cy = H - 30;
        cursor.setTranslateX(cx);
        cursor.setTranslateY(cy);
    }

    // ── Lo que se dibuja ──────────────────────────────────────────────────────

    private <T extends Pieza> T pon(T p) {
        p.nodo.setLayoutX(p.x);
        p.nodo.setLayoutY(p.y);
        lienzo.getChildren().add(p.nodo);
        return p;
    }

    private static Label letra(String s, double tam, boolean negra, String color) {
        Label l = new Label(s);
        l.setStyle("-fx-font-size:" + tam + "px;-fx-text-fill:" + color + ";" + (negra ? "-fx-font-weight:bold;" : "-fx-font-weight:normal;"));
        l.setMinWidth(0);
        return l;
    }

    static FontIcon icono(String codigo, int tam, String color) {
        FontIcon f = new FontIcon(codigo);
        f.setIconSize(tam);
        f.setIconColor(Color.web(color));
        // After its own: the icon keeps its font in the style, and a rule of the theme paints them all.
        f.setStyle(f.getStyle() + ";-fx-icon-size:" + tam + "px;-fx-icon-color:" + color + ";");
        return f;
    }

    private static Region fondo(double w, double h, String relleno, String borde, double radio) {
        Region r = new Region();
        r.setMinSize(w, h);
        r.setPrefSize(w, h);
        r.setMaxSize(w, h);
        r.setStyle("-fx-background-color:" + relleno + ";-fx-background-radius:" + radio + ";"
            + (borde == null ? "" : "-fx-border-color:" + borde + ";-fx-border-radius:" + radio + ";-fx-border-width:1;"));
        return r;
    }

    Pieza caja(double x, double y, double w, double h, String relleno, String borde, double radio) {
        return pon(new Pieza(fondo(w, h, relleno, borde, radio), x, y, w, h));
    }

    Pieza texto(double x, double y, double w, String s, double tam, boolean negra, String color) {
        Label l = letra(s, tam, negra, color);
        l.setPrefSize(w, tam + 8);
        l.setMinHeight(tam + 8);
        l.setMaxWidth(w);
        Pieza p = new Pieza(l, x, y, w, tam + 8);
        p.letra = l;
        return pon(p);
    }

    /** Centered on {@code cx}. */
    Pieza centrado(double cx, double y, double w, String s, double tam, boolean negra, String color) {
        Pieza p = texto(Math.round(cx - w / 2), y, w, s, tam, negra, color);
        p.letra.setAlignment(Pos.CENTER);
        return p;
    }

    Pieza icono(double x, double y, String codigo, int tam, String color) {
        StackPane s = new StackPane(icono(codigo, tam, color));
        s.setPrefSize(tam + 4, tam + 4);
        s.setMinSize(tam + 4, tam + 4);
        return pon(new Pieza(s, x, y, tam + 4, tam + 4));
    }

    /** A pill with its text. */
    Pieza chip(double x, double y, double w, String s, String relleno, String color) {
        Label l = letra(s, 10.5, true, color);
        StackPane caja = new StackPane(fondo(w, 20, relleno, null, 10), l);
        caja.setPrefSize(w, 20);
        Pieza p = new Pieza(caja, x, y, w, 20);
        p.letra = l;
        return pon(p);
    }

    Pieza boton(double x, double y, double w, String s, String icono, boolean principal) {
        Label l = letra(s, 11, true, principal ? "white" : TINTA);
        if (icono != null) {
            l.setGraphic(icono(icono, 13, principal ? "#FFFFFF" : GUINDA));
            l.setGraphicTextGap(5);
        }
        StackPane caja = new StackPane(fondo(w, 26, principal ? GUINDA : "white", principal ? null : LINEA, 8), l);
        caja.setPrefSize(w, 26);
        Pieza p = new Pieza(caja, x, y, w, 26);
        p.letra = l;
        return pon(p);
    }

    /** {@code i} from the top: 0 is the first row. */
    Fila fila(int i, String codigo, String nombre, String persona) { return fila(12, 10 + i * 30, W - 24, codigo, nombre, persona); }

    Fila fila(double x, double y, double w, String codigo, String nombre, String persona) {
        Pane p = new Pane(fondo(w, 26, "white", LINEA, 7));
        p.setPrefSize(w, 26);
        Region luz = fondo(w, 26, ROSA, GUINDA, 7);
        luz.setOpacity(0);
        Fila f = new Fila(p, x, y, w, 26);
        f.luz = new Pieza(luz, x, y, w, 26);
        p.getChildren().add(luz);
        double xp = persona == null ? w - 8 : w - 118;
        f.codigo = dentro(p, f, 10, 66, codigo, true, GUINDA);
        f.nombre = dentro(p, f, 80, xp - 86, nombre, false, TINTA);
        if (persona != null) {
            Region pildora = fondo(110, 18, "#EEF2F7", null, 9);
            pildora.setLayoutX(w - 116);
            pildora.setLayoutY(4);
            p.getChildren().add(pildora);
            f.persona = dentro(p, f, w - 110, 100, persona, false, TINTA);
        }
        return pon(f);
    }

    private Pieza dentro(Pane p, Pieza f, double dx, double w, String s, boolean negra, String color) {
        Label l = letra(s, 11, negra, color);
        StackPane caja = new StackPane(l);
        caja.setAlignment(Pos.CENTER_LEFT);
        caja.setPrefSize(w, 26);
        caja.setMaxWidth(w);
        l.setMaxWidth(w);
        caja.setLayoutX(dx);
        p.getChildren().add(caja);
        Pieza z = new Pieza(caja, f.x + dx, f.y, w, 26);
        z.letra = l;
        return z;
    }

    Campo campo(double x, double y, double w, String etiqueta, String pista) {
        Label e = letra(etiqueta, 10, true, GRIS);
        e.setLayoutX(1);
        Region marco = fondo(w, 24, "white", LINEA, 7);
        marco.setLayoutY(15);
        Region foco = fondo(w, 24, "transparent", GUINDA, 7);
        foco.setLayoutY(15);
        foco.setOpacity(0);
        Label pi = letra(pista, 11, false, "#64748B");
        pi.setLayoutX(9);
        pi.setLayoutY(19);
        pi.setMaxWidth(w - 16);
        Pane p = new Pane(e, marco, foco, pi);
        p.setPrefSize(w, 39);
        Campo c = new Campo(p, x, y, w, 39);
        c.marco = new Pieza(foco, x, y + 15, w, 24);
        c.pista = pi;
        return pon(c);
    }

    /** Somebody's card: their initials, their name and what they have. */
    Pieza persona(double x, double y, String nombre, String tiene) {
        double w = 112, h = 62;
        String[] n = nombre.split(" ");
        Label ini = letra(n[0].substring(0, 1) + (n.length > 1 ? n[1].substring(0, 1) : ""), 11, true, GUINDA_D);
        StackPane cara = new StackPane(new Circle(13, Color.web("#F3D3DC")), ini);
        cara.setPrefSize(26, 26);
        cara.setLayoutX(9);
        cara.setLayoutY(7);
        Label l = letra(nombre, 10.5, true, TINTA);
        l.setLayoutX(9);
        l.setLayoutY(38);
        l.setMaxWidth(w - 16);
        Pane p = new Pane(fondo(w, h, "white", LINEA, 10), cara, l);
        p.setPrefSize(w, h);
        Pieza z = new Pieza(p, x, y, w, h);
        if (tiene != null) {
            Label c = letra(tiene, 10.5, false, GRIS);
            StackPane caja = new StackPane(c);
            caja.setAlignment(Pos.CENTER_LEFT);
            caja.setPrefSize(66, 18);
            caja.setLayoutX(42);
            caja.setLayoutY(11);
            p.getChildren().add(caja);
            z.letra = c;
        }
        return pon(z);
    }

    /** A bien: its icon in a tile. */
    Pieza bien(double x, double y, String icono, String color) {
        StackPane s = new StackPane(fondo(34, 34, "white", color, 9), icono(icono, 20, color));
        s.setPrefSize(34, 34);
        return pon(new Pieza(s, x, y, 34, 34));
    }

    /** An área's card, with its icon. */
    Pieza area(double x, double y, double w, String nombre) {
        Label l = letra(nombre, 11, true, TINTA);
        l.setGraphic(icono("mdi2o-office-building-outline", 15, GUINDA));
        l.setGraphicTextGap(6);
        l.setLayoutX(9);
        l.setLayoutY(6);
        Pane p = new Pane(fondo(w, 112, "white", LINEA, 10), l);
        p.setPrefSize(w, 112);
        return pon(new Pieza(p, x, y, w, 112));
    }

    /** A form of «Formularios PDF» (1.0.51): its icon, its name and how many fields SIBIM fills; it is
     *  chosen like a row, with {@link #ilumina}. */
    Fila formulario(double x, double y, double w, String nombre, String detalle) {
        Label n = letra(nombre, 10.5, true, TINTA);
        n.setLayoutX(28);
        n.setLayoutY(2);
        n.setMaxWidth(w - 34);
        Label d = letra(detalle, 9, false, GRIS);
        d.setLayoutX(28);
        d.setLayoutY(18);
        d.setMaxWidth(w - 34);
        StackPane i = new StackPane(icono("mdi2f-file-document-edit-outline", 15, GUINDA));
        i.setLayoutX(6);
        i.setLayoutY(8);
        Region luz = fondo(w, 34, ROSA, GUINDA, 7);
        luz.setOpacity(0);
        Pane p = new Pane(fondo(w, 34, "white", LINEA, 7), luz, i, n, d);
        p.setPrefSize(w, 34);
        Fila f = new Fila(p, x, y, w, 34);
        f.luz = new Pieza(luz, x, y, w, 34);
        return pon(f);
    }

    /** A printed sheet, with its title and its lines. */
    Pieza hoja(double x, double y, double w, double h, String titulo) { return hoja(x, y, w, h, titulo, true); }

    /** @param renglones false for a sheet something is written on */
    Pieza hoja(double x, double y, double w, double h, String titulo, boolean renglones) {
        Pane p = new Pane(fondo(w, h, "white", "#B9C4D3", 4));
        p.setPrefSize(w, h);
        Region franja = fondo(w - 12, 4, GUINDA, null, 2);
        franja.setLayoutX(6);
        franja.setLayoutY(7);
        Label l = letra(titulo, 9.5, true, TINTA);
        l.setLayoutX(6);
        l.setLayoutY(13);
        l.setMaxWidth(w - 10);
        p.getChildren().addAll(franja, l);
        for (int i = 0; renglones && 32 + i * 8 < h - 22; i++) {
            Region r = fondo(i % 3 == 2 ? w * 0.5 : w - 12, 3, "#DDE4EC", null, 2);
            r.setLayoutX(6);
            r.setLayoutY(32 + i * 8);
            p.getChildren().add(r);
        }
        return pon(new Pieza(p, x, y, w, h));
    }

    /** Only some lines, under the title: there is something else on the sheet. */
    void llevaRenglones(Pieza hoja, int cuantos) {
        for (int i = 0; i < cuantos; i++) {
            Region r = fondo(hoja.w - 12, 3, "#DDE4EC", null, 2);
            r.setLayoutX(6);
            r.setLayoutY(32 + i * 8);
            ((Pane) hoja.nodo).getChildren().add(r);
        }
    }

    /** The green notice of SIBIM, on top; hidden until {@link #aparece}. */
    Pieza aviso(String s, boolean deshacer) {
        double w = deshacer ? 262 : 222;
        Label l = letra(s, 11, true, VERDE);
        l.setGraphic(icono("mdi2c-check-circle", 15, VERDE));
        l.setGraphicTextGap(6);
        l.setLayoutX(10);
        l.setLayoutY(6);
        l.setMaxWidth(deshacer ? w - 86 : w - 18);
        Pane p = new Pane(fondo(w, 28, VERDE_F, "#86D3A8", 8), l);
        p.setPrefSize(w, 28);
        if (deshacer) {
            Label d = letra("Deshacer", 10.5, true, VERDE);
            StackPane b = new StackPane(fondo(66, 20, "white", "#86D3A8", 6), d);
            b.setPrefSize(66, 20);
            b.setLayoutX(w - 72);
            b.setLayoutY(4);
            p.getChildren().add(b);
        }
        Pieza z = new Pieza(p, W - w - 10, 8, w, 28);
        p.setOpacity(0);
        return pon(z);
    }

    Pieza tecla(double x, double y, double w, String s) {
        Region abajo = fondo(w, 28, "#C3CEDB", null, 7);
        Region arriba = fondo(w, 25, "white", "#C3CEDB", 7);
        StackPane.setAlignment(arriba, Pos.TOP_CENTER);
        Label l = letra(s, 11, true, TINTA);
        StackPane p = new StackPane(abajo, arriba, l);
        p.setPrefSize(w, 28);
        return pon(new Pieza(p, x, y, w, 28));
    }

    /** A box to mark: {@link #marca} fills it. */
    Pieza casilla(double x, double y) {
        StackPane lleno = new StackPane(fondo(16, 16, GUINDA, null, 4), icono("mdi2c-check", 13, "#FFFFFF"));
        lleno.setPrefSize(16, 16);
        lleno.setOpacity(0);
        caja(x, y, 16, 16, "white", "#94A3B8", 4);
        return pon(new Pieza(lleno, x, y, 16, 16));
    }

    /** A photo: a picture of one color with what is in it. */
    Pieza foto(double x, double y, double w, double h, String icono, String color) {
        StackPane s = new StackPane(fondo(w, h, color, "#B9C4D3", 6), icono(icono, (int) Math.min(h - 10, 26), "#FFFFFF"));
        s.setPrefSize(w, h);
        return pon(new Pieza(s, x, y, w, h));
    }

    /** A progress bar; {@link #llena} moves it. */
    Pieza barra(double x, double y, double w, double desde) { return barra(x, y, w, desde, VERDE, "#E2E8F0", 8); }

    /** A bar of {@code color} on its {@code pista}, {@code alto} high (the áreas of Reportes: guinda, 6). */
    Pieza barra(double x, double y, double w, double desde, String color, String pista, double alto) {
        caja(x, y, w, alto, pista, null, alto / 2);
        Region lleno = fondo(w, alto, color, null, alto / 2);
        Scale e = new Scale(desde, 1, 0, 0);
        lleno.getTransforms().add(e);
        return pon(new Pieza(lleno, x, y, w, alto));
    }

    /** A donut as Reportes draws it: the slice {@code foco} guinda, the others light, 2 px apart. */
    Pieza dona(double x, double y, double d, double[] partes, int foco) {
        Pane p = new Pane();
        p.setPrefSize(d, d);
        p.setMinSize(d, d);
        double grosor = Math.round(d * 0.17), r = (d - grosor) / 2, c = d / 2;
        double suma = 0, acumulado = 0, hueco = Math.toDegrees(1.6 / r);
        for (double v : partes) suma += v;
        for (int i = 0; i < partes.length; i++) {
            double g = 360 * partes[i] / suma;
            javafx.scene.shape.Arc a = new javafx.scene.shape.Arc(c, c, r, r, 90 - acumulado - hueco / 2, -Math.max(g - hueco, 0.8));
            a.setType(javafx.scene.shape.ArcType.OPEN);
            a.setFill(null);
            a.setStroke(Color.web(i == foco ? GUINDA_D : "#F0BCCB"));
            a.setStrokeWidth(grosor);
            a.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.BUTT);
            p.getChildren().add(a);
            acumulado += g;
        }
        return pon(new Pieza(p, x, y, d, d));
    }

    Pieza raya(double x1, double y1, double x2, double y2, String color) {
        Line l = new Line(x1, y1, x2, y2);
        l.setStroke(Color.web(color));
        l.setStrokeWidth(1.6);
        Pieza p = new Pieza(l, 0, 0, 0, 0);
        lienzo.getChildren().add(l);
        return p;
    }

    /** A frame around what is drawn, in guinda; hidden until {@link #aparece}. */
    Pieza marco(Pieza p) {
        Pieza m = caja(p.x - 3, p.y - 3, p.w + 6, p.h + 6, "transparent", GUINDA, 10);
        m.nodo.setStyle(m.nodo.getStyle() + "-fx-border-width:2;");
        m.nodo.setOpacity(0);
        return m;
    }

    /** Dimmer from the beginning: a button that isn't the one, or that waits. */
    void opacidadInicial(Pieza p, double o) { p.nodo.setOpacity(o); }

    /** What a box already has written. */
    void escribirDeInicio(Campo c, String s) {
        c.pista.setText(s);
        c.pista.setStyle("-fx-font-size:11px;-fx-font-weight:bold;-fx-text-fill:" + TINTA + ";");
    }

    /** Not there from the beginning: it comes with {@link #aparece}. */
    <T extends Pieza> T oculto(T p) { p.nodo.setOpacity(0); return p; }

    // ── Lo que pasa ───────────────────────────────────────────────────────────

    private void anima(DoubleProperty p, double a, double ms, Interpolator i) {
        Double v = valor.get(p);
        if (v == null) { v = p.get(); inicial.put(p, v); }
        cuadros.add(new KeyFrame(Duration.millis(t), new KeyValue(p, v)));
        cuadros.add(new KeyFrame(Duration.millis(t + ms), new KeyValue(p, a, i)));
        valor.put(p, a);
    }

    private void anima(DoubleProperty p, double a, double ms) { anima(p, a, ms, Interpolator.EASE_BOTH); }

    GuiaEscena espera(double ms) { t += ms; return this; }

    /** All of them at once; what comes next waits for the longest. */
    GuiaEscena junto(Runnable... que) {
        double inicio = t, fin = t;
        for (Runnable r : que) { t = inicio; r.run(); fin = Math.max(fin, t); }
        t = fin;
        return this;
    }

    /** One after another, {@code cada} ms apart, without waiting for each to end. */
    GuiaEscena cascada(double cada, Runnable... que) {
        double inicio = t, fin = t;
        for (int i = 0; i < que.length; i++) { t = inicio + i * cada; que[i].run(); fin = Math.max(fin, t); }
        t = fin;
        return this;
    }

    GuiaEscena aparece(Pieza p) { return opacidad(p, 1, 260); }
    GuiaEscena desaparece(Pieza p) { return opacidad(p, 0, 220); }

    GuiaEscena opacidad(Pieza p, double a, double ms) {
        anima(p.nodo.opacityProperty(), a, ms);
        t += ms;
        return this;
    }

    /** Comes up from below, as a sheet out of the printer. */
    GuiaEscena sube(Pieza p) {
        double y = p.nodo.getTranslateY();
        if (!valor.containsKey(p.nodo.translateYProperty())) { p.nodo.setTranslateY(y + 26); }
        anima(p.nodo.translateYProperty(), y, 360, Interpolator.EASE_OUT);
        anima(p.nodo.opacityProperty(), 1, 300);
        t += 360;
        return this;
    }

    /** Takes it to a place of the drawing. */
    GuiaEscena lleva(Pieza p, double x, double y, double ms) {
        anima(p.nodo.translateXProperty(), x - p.nodo.getLayoutX(), ms);
        anima(p.nodo.translateYProperty(), y - p.nodo.getLayoutY(), ms);
        p.x = x;
        p.y = y;
        t += ms;
        return this;
    }

    GuiaEscena ilumina(Fila f) { return opacidad(f.luz, 1, 160); }
    GuiaEscena apaga(Fila f) { return opacidad(f.luz, 0, 160); }
    GuiaEscena marca(Pieza casilla) { return opacidad(casilla, 1, 140); }

    GuiaEscena llena(Pieza barra, double a, double ms) {
        anima(((Scale) barra.nodo.getTransforms().get(0)).xProperty(), a, ms);
        t += ms;
        return this;
    }

    /** A beat, to say «this one». */
    GuiaEscena late(Pieza p) {
        double t0 = t;
        for (DoubleProperty e : List.of(p.nodo.scaleXProperty(), p.nodo.scaleYProperty())) {
            t = t0;
            anima(e, 1.1, 140);
            t = t0 + 140;
            anima(e, 1, 160);
        }
        t = t0 + 300;
        return this;
    }

    GuiaEscena tamano(Pieza p, double a, double ms) {
        anima(p.nodo.scaleXProperty(), a, ms);
        anima(p.nodo.scaleYProperty(), a, ms);
        t += ms;
        return this;
    }

    /** The text becomes another one. */
    GuiaEscena cambia(Pieza p, String s) { return cambia(p, s, null); }

    GuiaEscena cambia(Pieza p, String s, String color) {
        Label viejo = p.letra, nuevo = new Label(s);
        nuevo.setStyle(viejo.getStyle() + (color == null ? "" : "-fx-text-fill:" + color + ";"));
        nuevo.setMinWidth(0);
        nuevo.setMaxWidth(viejo.getMaxWidth());
        nuevo.setOpacity(0);
        if (p.nodo instanceof StackPane caja) {
            caja.getChildren().add(nuevo);
        } else if (viejo.getParent() == lienzo) {   // a text on its own
            nuevo.setPrefSize(viejo.getPrefWidth(), viejo.getPrefHeight());
            nuevo.setMinHeight(viejo.getMinHeight());
            nuevo.setAlignment(viejo.getAlignment());
            nuevo.setLayoutX(p.x);
            nuevo.setLayoutY(p.y);
            lienzo.getChildren().add(lienzo.getChildren().indexOf(viejo) + 1, nuevo);
        } else if (viejo.getParent() instanceof StackPane caja) {
            caja.getChildren().add(nuevo);
        }
        anima(viejo.opacityProperty(), 0, 160);
        t += 100;
        anima(nuevo.opacityProperty(), 1, 220);
        t += 220;
        p.letra = nuevo;
        return this;
    }

    /** Written letter by letter. */
    GuiaEscena escribe(Campo c, String s) {
        Label l = letra("", 11, true, TINTA);
        l.setLayoutX(9);
        l.setLayoutY(19);
        l.setMaxWidth(c.w - 16);
        ((Pane) c.nodo).getChildren().add(l);
        DoubleProperty n = new SimpleDoubleProperty(0);
        n.addListener((o, a, b) -> l.setText(s.substring(0, Math.max(0, Math.min(s.length(), (int) Math.round(b.doubleValue()))))));
        anima(c.marco.nodo.opacityProperty(), 1, 120);
        anima(c.pista.opacityProperty(), 0, 60);
        t += 80;
        double ms = Math.min(1100, 60 * s.length());
        anima(n, s.length(), ms, Interpolator.LINEAR);
        t += ms;
        anima(c.marco.nodo.opacityProperty(), 0, 160);
        t += 60;
        return this;
    }

    /** A value that comes already written (copied, or read from a file). */
    GuiaEscena pone(Campo c, String s) {
        Label l = letra(s, 11, true, VERDE);
        l.setLayoutX(9);
        l.setLayoutY(19);
        l.setMaxWidth(c.w - 16);
        l.setOpacity(0);
        ((Pane) c.nodo).getChildren().add(l);
        anima(c.pista.opacityProperty(), 0, 120);
        anima(l.opacityProperty(), 1, 260);
        t += 260;
        return this;
    }

    private GuiaEscena va(double x, double y) {
        conCursor = true;
        double ms = Math.max(260, Math.min(620, Math.hypot(x - cx, y - cy) * 2.4));
        anima(cursor.translateXProperty(), x, ms);
        anima(cursor.translateYProperty(), y, ms);
        cx = x;
        cy = y;
        t += ms;
        return this;
    }

    GuiaEscena mueve(Pieza p) { return va(p.x + Math.min(p.w * 0.6, p.w - 8), p.y + Math.min(p.h * 0.62, p.h - 4)); }

    /** Goes to it and clicks it. */
    GuiaEscena clic(Pieza p) {
        mueve(p);
        t += 90;
        double t0 = t;
        anima(onda.translateXProperty(), cx, 1);
        anima(onda.translateYProperty(), cy, 1);
        anima(onda.scaleXProperty(), 0.4, 1);
        anima(onda.scaleYProperty(), 0.4, 1);
        anima(onda.opacityProperty(), 0.9, 1);
        t = t0 + 2;
        anima(onda.scaleXProperty(), 2.1, 340, Interpolator.EASE_OUT);
        anima(onda.scaleYProperty(), 2.1, 340, Interpolator.EASE_OUT);
        anima(onda.opacityProperty(), 0, 340);
        t = t0 + 200;
        return this;
    }

    /** Pressed, as on the keyboard. */
    GuiaEscena pulsa(Pieza tecla) {
        double t0 = t;
        anima(tecla.nodo.translateYProperty(), 3, 90);
        t = t0 + 140;
        anima(tecla.nodo.translateYProperty(), 0, 110);
        t = t0 + 280;
        return this;
    }

    // ── La vista ──────────────────────────────────────────────────────────────

    /** @param sola whether it starts by itself (animations on) */
    Vista vista(boolean sola) { return new Vista(sola); }

    /** As it starts. */
    private void alPrincipio() { inicial.forEach(DoubleProperty::set); }

    /** @param espera how long its end stays */
    private Timeline linea(int vueltas, double espera) {
        Timeline l = new Timeline();
        List<KeyValue> al = new ArrayList<>();
        inicial.forEach((p, v) -> al.add(new KeyValue(p, v)));
        l.getKeyFrames().add(new KeyFrame(Duration.ZERO, al.toArray(KeyValue[]::new)));
        l.getKeyFrames().addAll(cuadros);
        l.getKeyFrames().add(new KeyFrame(Duration.millis(t + espera)));
        l.setCycleCount(vueltas);
        return l;
    }

    /** For the tests: how long it lasts. */
    double dura() { return t; }

    final class Vista extends javafx.scene.layout.HBox {
        private final Timeline linea = linea(VUELTAS, 1900);
        private final Button ver = new Button();
        private final FontIcon dibujo = icono("mdi2p-pause", 14, TINTA);

        private Vista(boolean sola) {
            super(3);
            setAlignment(Pos.BOTTOM_LEFT);
            setMaxHeight(H);
            StackPane tablero = new StackPane(lienzo);
            tablero.getStyleClass().add("tutorial-escena");
            tablero.setMinSize(W, H);
            tablero.setMaxSize(W, H);
            lienzo.getChildren().addAll(onda, cursor);
            cursor.setVisible(conCursor);
            tablero.setAccessibleRole(javafx.scene.AccessibleRole.IMAGE_VIEW);
            tablero.setAccessibleText("Animación: " + que);

            linea.setRate(0.85);
            linea.statusProperty().addListener((o, a, b) -> pintar());

            ver.getStyleClass().add("tutorial-escena-ver");
            ver.setGraphic(dibujo);
            ver.setOnAction(e -> {
                if (linea.getStatus() == Animation.Status.RUNNING) linea.pause();
                else if (linea.getStatus() == Animation.Status.PAUSED) linea.play();
                else ver();
            });
            // Beside the board, in the card's margin: on it, it covered what was in the corner.
            getChildren().addAll(tablero, ver);

            if (sola) ver(); else alFinal();
            pintar();
            // A step that is no longer on screen doesn't go on moving.
            sceneProperty().addListener((o, a, b) -> { if (b == null) linea.stop(); });
        }

        void ver() {
            alPrincipio();
            linea.playFromStart();
        }

        void parar() { linea.stop(); }

        /** As it ends: what there is to see without moving. */
        void alFinal() {
            linea.stop();
            valor.forEach(DoubleProperty::set);
        }

        private void pintar() {
            Animation.Status s = linea.getStatus();
            String que = s == Animation.Status.RUNNING ? "Pausar la animación" : s == Animation.Status.PAUSED ? "Seguir con la animación" : "Ver la animación";
            dibujo.setIconLiteral(s == Animation.Status.RUNNING ? "mdi2p-pause" : s == Animation.Status.PAUSED ? "mdi2p-play" : "mdi2r-replay");
            ver.setAccessibleText(que);
            ver.setTooltip(new Tooltip(que));
        }
    }
}
