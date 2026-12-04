package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.geometry.Pos;
import java.util.List;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;


/** Static column-setup helpers extracted from ProductosController.
 *  Package-private — only used by ProductosController. */
class ProductosColumnSetup {

    private ProductosColumnSetup() {}

    /** What goes under a bien's name; the pieces first, when it is a lot. */
    static String detalle(Producto p) {
        if (p == null) return "";
        List<String> partes = new java.util.ArrayList<>();
        if (p.getStockActual() > 1) partes.add(com.sibim.util.FormatUtils.plural(p.getStockActual(), "pieza", "piezas"));
        for (String s : new String[]{p.getMarca(), p.getModelo()}) if (dice(s)) partes.add(s.trim());
        if (dice(p.getNumeroSerie())) partes.add("serie " + p.getNumeroSerie().trim());
        return String.join(" · ", partes);
    }

    /** «S/M», «SIN MARCA», «NA»… don't say anything. */
    private static boolean dice(String s) {
        if (s == null || s.isBlank()) return false;
        String u = s.trim().toUpperCase();
        return !u.startsWith("SIN ") && !u.matches("(S/?[A-Z]{1,2}|N/?A|NO APLICA|NINGUN[AO]|-+|\\.)");
    }

    static void configureCodigo(TableColumn<Producto, String> col) {
        col.setCellValueFactory(new javafx.scene.control.cell.PropertyValueFactory<>("codigo"));
        col.setCellFactory(column -> new TableCell<>() {
            {
                setTooltip(new Tooltip("Ctrl+C copia el código de las filas seleccionadas (también en el clic derecho)"));
            }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("codigo-cell");
                if (empty || item == null) { setText(null); return; }
                setText(item);
                getStyleClass().add("codigo-cell");
            }
        });
    }

    static void configureArea(TableColumn<Producto, String> col) {
        col.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(
            java.util.Objects.requireNonNullElse(c.getValue().getArea(), "")));
        com.sibim.util.CeldaArea.instalar(col);
    }

    /** «Cant.» (hidden by default: the pieces of a lot are said under its costo). */
    static void configureStock(TableColumn<Producto, Integer> colStock) {
        colStock.setCellValueFactory(new javafx.scene.control.cell.PropertyValueFactory<>("stockActual"));

        colStock.setCellFactory(column -> new TableCell<>() {
            private final Label numLabel = new Label();
            private final ProgressBar bar = new ProgressBar(0);
            private final HBox box = new HBox(5, bar, numLabel);
            {
                bar.setPrefHeight(6); bar.setMaxHeight(6); bar.setPrefWidth(34); bar.setMinWidth(34);
                numLabel.setMinWidth(Region.USE_PREF_SIZE);   // never "…" for the count itself
                bar.getStyleClass().add("stock-progress");
                numLabel.getStyleClass().add("stock-num");
                box.setAlignment(Pos.CENTER_LEFT);
            }
            @Override
            protected void updateItem(Integer value, boolean empty) {
                super.updateItem(value, empty);
                setText(null);
                getStyleClass().removeAll("stock-ok","stock-warn","stock-low");
                if (empty || value == null) { setGraphic(null); return; }
                Producto p = getTableRow() != null ? getTableRow().getItem() : null;
                // Just the number: a bar against a "maximum stock" is shop logic.
                bar.setVisible(false);
                bar.setManaged(false);
                numLabel.setText(String.valueOf(value));
                String statusClass = p == null ? "stock-ok" : switch (p.getEstado()) {
                    default         -> "stock-ok";
                };
                getStyleClass().add(statusClass);
                bar.getStyleClass().removeAll("stock-progress-ok","stock-progress-warn","stock-progress-low");
                bar.getStyleClass().add(statusClass.replace("stock-ok","stock-progress-ok")
                    .replace("stock-warn","stock-progress-warn").replace("stock-low","stock-progress-low"));

                setGraphic(box);
            }
        });
    }

    /** The column is the garantía. It was "Estado: Activo" on every bien (almost none has a
     *  garantía captured), which read as the bien's own state: now Vigente, Vencida, or
     *  nothing when it has none. */
    static void configureEstado(TableColumn<Producto, String> col) {
        col.setCellValueFactory(c ->
            new javafx.beans.property.SimpleStringProperty(garantia(c.getValue())));

        col.setCellFactory(DialogUtil.iconBadgeCellFactory(
            item -> switch (item) {
                case "Vencida"    -> "cell-badge-purple";
                case "Vigente"    -> "cell-badge-success";
                default           -> null;
            },
            item -> switch (item) {
                case "Vencida"    -> "mdi2c-clock-alert-outline";
                default           -> "mdi2c-check-circle-outline";
            }
        ));
    }

    static String garantia(Producto p) {
        if (p.getEstado() == com.sibim.model.enums.EstadoProducto.VENCIDO) return "Vencida";
        return p.getFechaVencimiento() != null ? "Vigente" : "—";
    }

    static void configureRowFactory(TableView<Producto> table,
                                    java.util.function.Predicate<String> iluminado) {
        table.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(Producto p, boolean empty) {
                super.updateItem(p, empty);
                getStyleClass().removeAll("row-danger","row-warning","row-vencido","row-new");
                if (!empty && p != null) {
                    switch (p.getEstado()) {
                        case VENCIDO    -> getStyleClass().add("row-vencido");
                        default -> {}
                    }
                    if (p.getId() != null && iluminado.test(p.getId()))
                        getStyleClass().add("row-new");
                }
            }
        });
    }
}
