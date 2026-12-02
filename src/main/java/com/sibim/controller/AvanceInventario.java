package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.service.CalidadDatosService;
import com.sibim.service.CalidadDatosService.Dato;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.NavigationContext;
import com.sibim.util.AnimationUtils;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.StrokeLineCap;
import javafx.util.Duration;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * How the inventory is going, in rings that fill (1-dic-2026): of every bien, how many have their costo,
 * their date, vida útil, photo, resguardo and label. A click goes where the missing ones are completed.
 * In Inicio, beside the total and its value; two of the four cards said «0 movimientos» and «18 categorías».
 */
final class AvanceInventario {

    /** @param vista  where it is completed, and {@code abrir} what it opens there */
    record Meta(String nombre, long hechos, long total, String vista, String abrir) {
        /** Never 100 % while one is missing, nor 0 % when there is one. */
        int porciento() {
            if (total == 0) return 0;
            int p = (int) Math.round(hechos * 100.0 / total);
            return hechos < total && p == 100 ? 99 : hechos > 0 && p == 0 ? 1 : p;
        }
        long faltan() { return total - hechos; }
    }

    private static final Color GUINDA = Color.web("#9F2241"), VERDE = Color.web("#047857"), PISTA = Color.web("#F3E3E8");
    private static final double RADIO = 29, GRUESO = 7;

    private AvanceInventario() {}

    static List<Meta> metas(List<Producto> bienes, Set<String> enResguardo) {
        long n = bienes.size();
        return List.of(
            con("Costo", bienes, n, p -> !CalidadDatosService.falta(p, Dato.PRECIO), "productos", "completar:PRECIO"),
            con("Fecha", bienes, n, p -> !CalidadDatosService.falta(p, Dato.FECHA), "productos", "completar:FECHA"),
            con("Vida útil", bienes, n, p -> !CalidadDatosService.falta(p, Dato.VIDA_UTIL), "productos", "completar:VIDA_UTIL"),
            con("Foto", bienes, n, p -> !CalidadDatosService.falta(p, Dato.FOTO), "productos", "fotoscarpeta"),
            con("Resguardo", bienes, n, p -> enResguardo.contains(p.getId()), "resguardos", "lote"),
            con("Etiqueta", bienes, n, Producto::isEtiquetado, "productos", "etiquetas"));
    }

    private static Meta con(String nombre, List<Producto> bienes, long n, Predicate<Producto> tiene, String vista, String abrir) {
        return new Meta(nombre, bienes.stream().filter(tiene).count(), n, vista, abrir);
    }

    /** Into {@code caja}, worked out in the background. */
    static void cargar(HBox caja) {
        DialogUtil.runAsync(
            () -> {
                Set<String> en = new HashSet<>();
                new ResguardoService().getAll().stream().filter(r -> r.isActivo())
                    .forEach(r -> r.getItems().forEach(it -> en.add(it.getProductoId())));
                return metas(new ProductoService().getAll(), en);
            },
            metas -> pintar(caja, metas),
            e -> { /* It is a summary: without it, Inicio is what it was. */ });
    }

    static void pintar(HBox caja, List<Meta> metas) {
        boolean otraVez = !caja.getChildren().isEmpty();
        caja.getChildren().clear();
        int i = 0;
        for (Meta m : metas) {
            VBox a = anillo(m, otraVez ? -1 : i++);
            HBox.setHgrow(a, Priority.ALWAYS);
            caja.getChildren().add(a);
        }
    }

    /** @param turno its place in the row, to fill one after another; -1 already full (it is only refreshed) */
    private static VBox anillo(Meta m, int turno) {
        Circle pista = new Circle(RADIO);
        pista.setFill(Color.TRANSPARENT);
        pista.setStroke(PISTA);
        pista.setStrokeWidth(GRUESO);
        Arc lleno = new Arc(0, 0, RADIO, RADIO, 90, 0);
        lleno.setType(ArcType.OPEN);
        lleno.setFill(Color.TRANSPARENT);
        lleno.setStroke(m.porciento() >= 95 ? VERDE : GUINDA);
        lleno.setStrokeWidth(GRUESO);
        lleno.setStrokeLineCap(StrokeLineCap.ROUND);
        Label cuanto = new Label();
        cuanto.getStyleClass().add("anillo-porciento");
        // The arc at its own place: a Pane's bounds move with what it has filled.
        javafx.scene.layout.Pane dibujo = new javafx.scene.layout.Pane(pista, lleno);
        double lado = (RADIO + GRUESO) * 2;
        for (javafx.scene.shape.Shape s : List.of(pista, lleno)) { s.setLayoutX(lado / 2); s.setLayoutY(lado / 2); }
        dibujo.setMinSize(lado, lado);
        dibujo.setMaxSize(lado, lado);
        StackPane aro = new StackPane(dibujo, cuanto);
        aro.setMaxSize(lado, lado);

        Label nombre = new Label(m.nombre());
        nombre.getStyleClass().add("anillo-nombre");
        Label falta = new Label(m.faltan() == 0 ? "completo" : m.faltan() == 1 ? "falta 1" : "faltan " + FormatUtils.miles(m.faltan()));
        falta.getStyleClass().add("anillo-falta");
        for (Label l : List.of(nombre, falta)) l.setMinWidth(0);
        VBox caja = new VBox(1, aro, nombre, falta);
        VBox.setMargin(nombre, new javafx.geometry.Insets(6, 0, 0, 0));
        caja.setAlignment(Pos.CENTER);
        caja.getStyleClass().add("anillo");
        caja.setMinWidth(0);

        DoubleProperty p = new SimpleDoubleProperty(0);
        p.addListener((o, a, v) -> {
            lleno.setLength(-3.6 * v.doubleValue());
            lleno.setVisible(v.doubleValue() > 0.2);
            cuanto.setText(Math.round(v.doubleValue()) + " %");
        });
        cuanto.setText("0 %");
        lleno.setVisible(false);
        if (turno < 0 || !AnimationUtils.isEnabled()) p.set(m.porciento());
        else {
            double de = 200 + turno * 110;
            Timeline t = new Timeline(
                new KeyFrame(Duration.millis(de), new KeyValue(p, 0)),
                new KeyFrame(Duration.millis(de + 950), new KeyValue(p, m.porciento(), Interpolator.SPLINE(0.3, 0, 0.1, 1))));
            t.play();
        }

        if (m.faltan() > 0) {
            caja.getStyleClass().add("anillo-clic");
            Tooltip.install(caja, new Tooltip("Clic para completar lo que falta"));
            caja.setOnMouseClicked(e -> {
                NavigationContext.setPendingAbrir(m.abrir());
                MainController mc = MainController.getInstance();
                if (mc != null) mc.navigateToView(m.vista());
            });
            com.sibim.util.AccessibilityUtils.asButton(caja, m.nombre() + ": " + m.porciento() + " por ciento, " + falta.getText() + ". Completarlo");
        } else {
            caja.setAccessibleRole(AccessibleRole.TEXT);
            caja.setAccessibleText(m.nombre() + ": completo");
        }
        return caja;
    }
}
