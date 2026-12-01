package com.sibim.util;

import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Separator;
import javafx.scene.layout.FlowPane;

import java.util.List;

/**
 * The lines between the groups of a filter bar, only where they separate something. The bar
 * wraps to what fits, and a line ended up alone at the end of a row (after it, the next group
 * was already below) or at the end of the bar, before a «Limpiar filtros» that isn't showing:
 * Bienes and Movimientos had two each at 1366 px (30-nov-2026). Such a line keeps its place and
 * isn't drawn, so nothing moves and the next layout finds the same.
 */
public final class SeparadoresDeFiltros {

    private static final String YA = "sibim.separadoresDeFiltros";

    private SeparadoresDeFiltros() {}

    public static void instalarTodas(Node raiz) {
        AccessibilityUtils.forEachNode(raiz, n -> {
            if (n instanceof FlowPane f && f.getStyleClass().contains("filter-bar")) instalar(f);
        });
    }

    public static void instalar(FlowPane barra) {
        if (barra.getProperties().putIfAbsent(YA, Boolean.TRUE) != null) return;
        barra.needsLayoutProperty().addListener((o, antes, falta) -> {
            if (!falta) Platform.runLater(() -> revisar(barra));
        });
        Platform.runLater(() -> revisar(barra));
    }

    static void revisar(FlowPane barra) {
        List<Node> vistos = barra.getChildren().stream().filter(Node::isManaged).toList();
        for (int i = 0; i < vistos.size(); i++) {
            if (!(vistos.get(i) instanceof Separator s) || s.getOrientation() != Orientation.VERTICAL) continue;
            Node antes = i > 0 ? vistos.get(i - 1) : null;
            Node despues = i + 1 < vistos.size() ? vistos.get(i + 1) : null;
            s.setVisible(separa(antes, s) && separa(despues, s));
        }
    }

    /** There is something at its side: a group (not another line) in its same row. */
    private static boolean separa(Node otro, Separator s) {
        if (otro == null || otro instanceof Separator) return false;
        Bounds a = otro.getBoundsInParent(), b = s.getBoundsInParent();
        return a.getMinY() < b.getMaxY() - 2 && b.getMinY() < a.getMaxY() - 2;
    }
}
