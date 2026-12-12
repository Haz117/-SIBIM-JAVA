package com.sibim.controller;

import com.sibim.controller.dialogs.ProductoDetailDialog;
import com.sibim.model.Movimiento;
import com.sibim.service.MovimientoService;
import com.sibim.service.ProductoService;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import org.slf4j.Logger;

class DashboardTablaRecienteSetup {

    private final TableView<Movimiento> tablaReciente;
    private final ProductoService       productoService;
    private final MovimientoService     movimientoService;
    private final Logger                log;

    DashboardTablaRecienteSetup(TableView<Movimiento> tablaReciente,
                                 ProductoService productoService,
                                 MovimientoService movimientoService,
                                 Logger log) {
        this.tablaReciente    = tablaReciente;
        this.productoService  = productoService;
        this.movimientoService = movimientoService;
        this.log              = log;
    }

    /** As tall as whole rows: at a fixed 190 px the last one showed only its upper half, whatever
     *  «Filas» and «Texto» (30-nov-2026). As many as come closest to that height. */
    static void renglonesEnteros(TableView<?> tabla, double alto) {
        javafx.animation.PauseTransition espera = new javafx.animation.PauseTransition(javafx.util.Duration.millis(150));
        espera.setOnFinished(e -> {
            if (!(tabla.lookup(".column-header-background") instanceof javafx.scene.layout.Region cabecera)) return;
            double renglon = 0;
            for (javafx.scene.Node n : tabla.lookupAll(".table-row-cell"))
                if (n instanceof TableRow<?> r && !r.isEmpty() && r.getHeight() > 0) { renglon = r.getHeight(); break; }
            if (renglon <= 0) return;
            double fijo = cabecera.getHeight() + tabla.getInsets().getTop() + tabla.getInsets().getBottom();
            double entero = altoDeRenglones(alto, fijo, renglon, tabla.getItems().size());
            if (Math.abs(tabla.getPrefHeight() - entero) >= 1) tabla.setPrefHeight(entero);
        });
        Runnable luego = () -> javafx.application.Platform.runLater(espera::playFromStart);
        tabla.getItems().addListener((javafx.collections.ListChangeListener<Object>) c -> luego.run());
        tabla.itemsProperty().addListener((o, antes, ahora) -> {
            if (ahora != null) ahora.addListener((javafx.collections.ListChangeListener<Object>) c -> luego.run());
            luego.run();
        });
        tabla.widthProperty().addListener((o, antes, ahora) -> luego.run());
    }

    static double altoDeRenglones(double alto, double fijo, double renglon, int cuantos) {
        long caben = Math.max(3, Math.round((alto - fijo) / renglon));
        return Math.ceil(fijo + renglon * Math.min(caben, Math.max(1, cuantos)));
    }

    void setup() {
        if (tablaReciente == null) return;
        tablaReciente.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        renglonesEnteros(tablaReciente, tablaReciente.getPrefHeight());

        MovimientosColumnSetup.configureRowFactory(tablaReciente, () -> null);

        // The cells of Movimientos (12-dic-2026): it said «Transferencia · 1» and who did it, not from
        // which área to which nor the número the bien got, and it was the last table without icons.
        TableColumn<Movimiento, String> cProd = new TableColumn<>("Bien");
        MovimientosColumnSetup.configureProducto(cProd, () -> "");
        cProd.setPrefWidth(300); cProd.setMinWidth(180);
        TableColumn<Movimiento, String> cTipo = new TableColumn<>("Tipo");
        MovimientosColumnSetup.configureTipo(cTipo);
        cTipo.setPrefWidth(146); cTipo.setMinWidth(140); cTipo.setMaxWidth(160);
        TableColumn<Movimiento, String> cCambio = new TableColumn<>("Qué cambió");
        MovimientosColumnSetup.configureStock(cCambio);
        cCambio.setPrefWidth(290); cCambio.setMinWidth(170);
        TableColumn<Movimiento, java.time.LocalDateTime> cFecha = new TableColumn<>("Cuándo");
        MovimientosColumnSetup.configureFecha(cFecha);
        cFecha.setPrefWidth(180); cFecha.setMinWidth(140); cFecha.setMaxWidth(210);
        TableColumn<Movimiento, String> cEstado = new TableColumn<>("Estado");
        MovimientosColumnSetup.configureEstado(cEstado);
        cEstado.setPrefWidth(140); cEstado.setMinWidth(130); cEstado.setMaxWidth(160);
        com.sibim.util.ConIconos.titulo(cProd, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(cTipo, "mdi2s-swap-horizontal");
        com.sibim.util.ConIconos.titulo(cCambio, "mdi2s-swap-vertical");
        com.sibim.util.ConIconos.titulo(cFecha, "mdi2c-calendar-outline");
        com.sibim.util.ConIconos.titulo(cEstado, "mdi2c-clipboard-check-outline");
        tablaReciente.getColumns().addAll(java.util.List.of(cProd, cTipo, cCambio, cFecha, cEstado));

        tablaReciente.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                Movimiento sel = tablaReciente.getSelectionModel().getSelectedItem();
                if (sel != null) showMovimientoDetalle(sel);
            }
        });
        tablaReciente.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                tablaReciente.getSelectionModel().clearSelection(); e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                Movimiento sel = tablaReciente.getSelectionModel().getSelectedItem();
                if (sel != null) { showMovimientoDetalle(sel); e.consume(); }
            }
        });

        MenuItem cmDetalle = new MenuItem("Ver detalle del movimiento");
        cmDetalle.setOnAction(e -> {
            Movimiento sel = tablaReciente.getSelectionModel().getSelectedItem();
            if (sel != null) showMovimientoDetalle(sel);
        });
        MenuItem cmVerBien = new MenuItem("Ver ficha del bien");
        cmVerBien.setOnAction(e -> {
            Movimiento sel = tablaReciente.getSelectionModel().getSelectedItem();
            if (sel == null || sel.getProductoId() == null) return;
            DialogUtil.runAsyncWithProgress(tablaReciente.getScene(), "Cargando bien…",
                () -> productoService.findById(sel.getProductoId()),
                opt -> opt.ifPresent(p -> ProductoDetailDialog.show(
                    p, tablaReciente.getScene(), movimientoService, log)),
                ex -> { log.error("Error cargando bien desde dashboard", ex);
                    NotificacionUtil.error(tablaReciente.getScene(), "No se pudo cargar el bien"); });
        });
        ContextMenu cm = new ContextMenu(cmDetalle, new SeparatorMenuItem(), cmVerBien);
        tablaReciente.setContextMenu(cm);
        cm.setOnShowing(e -> {
            boolean none = tablaReciente.getSelectionModel().getSelectedItem() == null;
            cmDetalle.setDisable(none); cmVerBien.setDisable(none);
        });
    }

    /** The same window as in Movimientos (it had its own, without the áreas or the números). */
    private void showMovimientoDetalle(Movimiento m) {
        com.sibim.controller.dialogs.MovimientoDetailDialog.show(m, tablaReciente.getScene(), movimientoService, null);
    }
}
