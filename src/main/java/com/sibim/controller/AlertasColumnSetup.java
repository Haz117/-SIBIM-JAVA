package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.util.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Static column-setup helpers extracted from AlertasController.
 *  Package-private — only used by AlertasController. */
class AlertasColumnSetup {

    private AlertasColumnSetup() {}

    /** All columns are nullable — the "Mantenimiento" section is optional in the FXML. */
    static void configureMantenimiento(
            TableColumn<Producto, String> colNombre,
            TableColumn<Producto, String> colCodigo,
            TableColumn<Producto, String> colArea,
            TableColumn<Producto, String> colFecha,
            TableColumn<Producto, String> colNotas) {
        if (colNombre != null) colNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        bienConCategoria(colNombre);
        if (colCodigo != null) colCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCodigo()));
        if (colArea   != null) colArea.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getArea() != null ? c.getValue().getArea() : ""));
        if (colFecha  != null) colFecha.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getProximaRevision() != null ? FormatUtils.formatDate(c.getValue().getProximaRevision()) : "—"));
        if (colNotas  != null) colNotas.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getNotasMantenimiento() != null ? c.getValue().getNotasMantenimiento() : ""));
        com.sibim.util.ConIconos.titulo(colNombre, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colArea, "mdi2o-office-building-outline");
        com.sibim.util.ConIconos.titulo(colFecha, "mdi2c-calendar-outline");
        com.sibim.util.ConIconos.titulo(colNotas, "mdi2n-note-text-outline");
    }

    /** The bien with the icon of its categoría in its color and its número below (4-dic-2026,
     *  as in Bienes); the número's own column stays in the table's ⋮. */
    private static void bienConCategoria(TableColumn<Producto, String> col) {
        bienConCategoria(col, p -> p);
    }

    static <S> void bienConCategoria(TableColumn<S, String> col, java.util.function.Function<S, Producto> bien) {
        com.sibim.util.CeldaDosLineas.instalar(col, fila -> {
            Producto p = bien.apply(fila);
            return com.sibim.util.CeldaDosLineas.Lineas.conCodigo(p.getNombre(), p.getCodigo(), null)
                .conCategoria(p.getCategoriaNombre(), p.getCategoriaColor())
                .conIconoAbajo("mdi2b-barcode");
        }, true);
    }

    /** «Vencida hace 86 días» in red, «Vence hoy», «faltan 12 días» in amber, «faltan 4 meses»
     *  in gray: before, «Vencido» in bold said neither how long ago nor that it was bad. */
    record Falta(String texto, String clase, String icono) {}

    static Falta falta(LocalDate vence, LocalDate hoy) {
        if (vence == null) return null;
        long dias = ChronoUnit.DAYS.between(hoy, vence);
        if (dias < 0) return new Falta(dias == -1 ? "Venció ayer" : "Vencida hace " + FormatUtils.plural(-dias, "día", "días"),
            "cell-badge-danger", "mdi2s-shield-alert-outline");
        if (dias == 0) return new Falta("Vence hoy", "cell-badge-danger", "mdi2s-shield-alert-outline");
        if (dias <= 30) return new Falta(dias == 1 ? "Falta 1 día" : "Faltan " + dias + " días",
            "cell-badge-warning", "mdi2c-clock-outline");
        return new Falta("Faltan " + FormatUtils.plural(dias, "día", "días"), "cell-badge-muted", "mdi2c-clock-outline");
    }

    static void configureGarantias(
            TableColumn<Producto, String> colNombre,
            TableColumn<Producto, String> colCodigo,
            TableColumn<Producto, String> colFecha,
            TableColumn<Producto, String> colDias) {
        colNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        bienConCategoria(colNombre);
        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCodigo()));
        colFecha.setCellValueFactory(c ->
            new SimpleStringProperty(FormatUtils.formatDate(c.getValue().getFechaVencimiento())));
        colDias.setCellValueFactory(c -> {
            LocalDate fv = c.getValue().getFechaVencimiento();
            if (fv == null) return new SimpleStringProperty("—");
            long dias = ChronoUnit.DAYS.between(LocalDate.now(), fv);
            if (dias < 0) return new SimpleStringProperty("Vencido");
            if (dias == 0) return new SimpleStringProperty("Vence hoy");
            return new SimpleStringProperty(com.sibim.util.FormatUtils.plural(dias, "día", "días"));
        });
        colDias.setCellFactory(col -> new TableCell<>() {
            private final javafx.scene.control.Label pastilla = new javafx.scene.control.Label();
            { pastilla.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE); }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                Producto p = empty || getTableRow() == null ? null : getTableRow().getItem();
                Falta f = p == null ? null : falta(p.getFechaVencimiento(), LocalDate.now());
                if (f == null) { setGraphic(null); setText(empty ? null : "—"); setAccessibleText(null); return; }
                pastilla.setText(f.texto());
                pastilla.getStyleClass().setAll("label", "cell-badge", f.clase());
                com.sibim.util.ConIconos.pastilla(pastilla, f.icono());
                setAccessibleText(f.texto());
                setGraphic(pastilla);
            }
        });
        com.sibim.util.ConIconos.titulo(colNombre, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colFecha, "mdi2c-calendar-outline");
        com.sibim.util.ConIconos.titulo(colDias, "mdi2c-clipboard-check-outline");
    }
}
