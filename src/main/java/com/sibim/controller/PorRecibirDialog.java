package com.sibim.controller;

import com.sibim.model.Movimiento;
import com.sibim.service.MovimientoService;
import com.sibim.session.SessionManager;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Transfers already applied that the receiving área still has to confirm
 *  it physically has — same layout as {@link PendientesDialog}. Grouped by área:
 *  Patrimonio confirms an área's whole batch at once when its acuse arrives
 *  signed on paper (an área without an account can't do it in SIBIM). */
class PorRecibirDialog {

    private final MovimientoService service;
    private final Runnable onDataRefresh;
    /** Patrimonio confirms for the áreas, with their acuse on paper. */
    private final boolean enPapel = SessionManager.isAdmin();
    /** Where the photo of each bien goes, by its id (a bien can come in two movements). */
    private final Map<String, List<javafx.scene.layout.StackPane>> lugarDeFoto = new java.util.HashMap<>();

    PorRecibirDialog(MovimientoService service, Runnable onDataRefresh) {
        this.service       = service;
        this.onDataRefresh = onDataRefresh;
    }

    void show(List<Movimiento> porRecibir) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(680);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        HBox header = DialogUtil.gradientHeader("mdi2i-inbox-arrow-down-outline",
            "Bienes por recibir",
            enPapel ? "Transferencias que el área aún no confirma: confírmalas cuando tengas su acuse firmado"
                    : "Transferencias hacia tu área: confirma cuando tengas el bien físicamente",
            AppColors.PURPLE, AppColors.PURPLE_D);

        VBox list = new VBox(10);
        list.setPadding(new Insets(12, 22, 12, 22));

        if (porRecibir.isEmpty()) {
            Label empty = new Label("No hay bienes por recibir");
            empty.getStyleClass().add("muted");
            list.getChildren().add(empty);
        }

        // The área with the most first: that is the paper that clears the most.
        Map<String, List<Movimiento>> porArea = porRecibir.stream()
            .collect(Collectors.groupingBy(m -> m.getAreaDestino() != null ? m.getAreaDestino() : "—",
                LinkedHashMap::new, Collectors.toList()));
        porArea.entrySet().stream()
            .sorted(Comparator.comparingInt((Map.Entry<String, List<Movimiento>> e) -> -e.getValue().size())
                .thenComparing(Map.Entry::getKey))
            .forEach(e -> list.getChildren().add(grupo(dialog, list, e.getKey(), new ArrayList<>(e.getValue()))));

        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(420);
        scroll.getStyleClass().add("dlg-tabs-scroll");

        ponerFotos();
        AnimationUtils.staggeredFadeInUp(List.of(header, scroll), 260, 70);
        dialog.getDialogPane().setContent(new VBox(0, header, scroll));
        dialog.showAndWait();
    }

    /** The photo of each bien at the start of its row (12-dic-2026): «confirma cuando lo tengas»
     *  is answered by looking at it. They come after the window opens; without them the row is
     *  as it was. */
    private void ponerFotos() {
        if (lugarDeFoto.isEmpty()) return;
        DialogUtil.runAsync(
            () -> new com.sibim.service.ProductoService().getAll().stream()
                .filter(p -> lugarDeFoto.containsKey(p.getId())).toList(),
            bienes -> bienes.forEach(p -> lugarDeFoto.get(p.getId()).forEach(lugar -> {
                lugar.getChildren().setAll(ProductosCeldas.foto(p));
                lugar.setVisible(true);
                lugar.setManaged(true);
            })),
            e -> org.slf4j.LoggerFactory.getLogger(PorRecibirDialog.class).warn("Por recibir se queda sin fotos", e));
    }

    /** One área: its name, how many, "Confirmar las N" for Patrimonio, and its rows. */
    private VBox grupo(Dialog<ButtonType> dialog, VBox list, String area, List<Movimiento> suyos) {
        VBox grupo = new VBox(6);
        Label titulo = new Label();
        titulo.getStyleClass().add("org-area-name");
        Runnable contar = () -> titulo.setText(area + " · " + FormatUtils.plural(suyos.size(), "bien", "bienes"));
        contar.run();
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox encabezado = new HBox(8, titulo, espacio);
        encabezado.setAlignment(Pos.CENTER_LEFT);
        grupo.getChildren().add(encabezado);

        VBox filas = new VBox(6);
        grupo.getChildren().add(filas);
        Runnable quitar = () -> {
            contar.run();
            if (suyos.isEmpty()) list.getChildren().remove(grupo);
        };
        for (Movimiento m : suyos) filas.getChildren().add(fila(dialog, m, filas, suyos, quitar));

        if (enPapel && suyos.size() > 1) {
            Button todas = new Button();
            todas.setGraphic(new FontIcon("mdi2c-check-all"));
            todas.getStyleClass().add("btn-secondary");
            todas.setMinWidth(Region.USE_PREF_SIZE);
            // 11-dic-2026: a separación de área moved nothing, nobody signs an acuse for it. An área can have
            // both (Mercado Municipal: 35 of its separation and a transfer of 1-dic): the button closes the
            // separation's, and the other keeps its own «Confirmar recepción».
            Tooltip ayuda = new Tooltip("Pasaron a " + area + " al separar el área: no se movieron");
            Runnable rotular = () -> {
                todas.setText(rotulo(suyos));
                todas.setTooltip(suyos.stream().anyMatch(MovimientoService::esSeparacion) ? ayuda : null);
            };
            rotular.run();
            todas.setOnAction(e -> {
                List<Movimiento> lote = delBoton(suyos);
                boolean separacion = !lote.isEmpty() && MovimientoService.esSeparacion(lote.get(0));
                String bienes = lote.size() == 1 ? "el bien" : "los " + lote.size() + " bienes";
                if (separacion ? !ConfirmacionUtil.confirmar("Separación de área",
                        "Pasaron a " + area + " al separar el área: " + bienes + " no se movieron, así que nadie firma "
                        + "un acuse.\n\n¿Marcarlos como recibidos «sin entrega física»? Queda registrado con tu nombre "
                        + "y la fecha de hoy.", "Marcar sin entrega")
                    : !ConfirmacionUtil.confirmar("Confirmar recepción",
                        "¿" + area + " ya firmó de recibido " + bienes
                        + "?\n\nÚsalo cuando tengas su acuse firmado en papel. Queda registrado con tu nombre, "
                        + "«acuse en papel» y la fecha de hoy.", "Confirmar recepción")) return;
                todas.setDisable(true);
                DialogUtil.runAsync(() -> {
                    List<Movimiento> hechos = new ArrayList<>();
                    for (Movimiento m : lote) {
                        try {
                            if (separacion) service.marcarSinEntrega(m);
                            else service.confirmarRecepcion(m, true);
                            hechos.add(m);
                        }
                        catch (MovimientoService.ValidationException ya) { hechos.add(m); }   // already confirmed elsewhere
                    }
                    return hechos;
                }, hechos -> {
                    int i = 0;
                    for (Movimiento m : hechos) {
                        int pos = suyos.indexOf(m);
                        if (pos >= 0) { suyos.remove(pos); filas.getChildren().remove(pos); i++; }
                    }
                    quitar.run();
                    rotular.run();
                    todas.setDisable(suyos.isEmpty());
                    onDataRefresh.run();
                    NotificacionUtil.exito(dialog.getDialogPane().getScene(), (separacion
                        ? FormatUtils.plural(i, "bien marcado sin entrega física", "bienes marcados sin entrega física")
                        : FormatUtils.plural(i, "recepción confirmada", "recepciones confirmadas")) + " de " + area);
                }, ex -> {
                    todas.setDisable(false);
                    NotificacionUtil.error(dialog.getDialogPane().getScene(), "No se pudieron confirmar todas; vuelve a intentarlo");
                });
            });
            encabezado.getChildren().add(todas);
        }
        return grupo;
    }

    /** What the button of an área says: the separation's first, when it has any. */
    static String rotulo(List<Movimiento> suyos) {
        long sep = suyos.stream().filter(MovimientoService::esSeparacion).count();
        if (sep > 0) return "Marcar " + (sep == 1 ? "1" : "las " + sep) + " sin entrega";
        return "Confirmar " + (suyos.size() == 1 ? "la" : "las " + suyos.size());
    }

    /** What the button of an área closes: only the separation's, when it has any; otherwise all of them. */
    static List<Movimiento> delBoton(List<Movimiento> suyos) {
        List<Movimiento> sep = suyos.stream().filter(MovimientoService::esSeparacion).toList();
        return sep.isEmpty() ? List.copyOf(suyos) : sep;
    }

    private HBox fila(Dialog<ButtonType> dialog, Movimiento m, VBox filas, List<Movimiento> suyos, Runnable quitar) {
        HBox row = new HBox(12);
        row.getStyleClass().add("dlg-detail-header");
        row.setPadding(new Insets(10, 14, 10, 14));
        row.setAlignment(Pos.CENTER_LEFT);

        VBox info = new VBox(3);
        Label titulo = new Label(m.getProductoNombre()
            + (m.getCodigoNuevo() != null ? "  [" + m.getCodigoNuevo() + "]" : ""));
        titulo.getStyleClass().add("dlg-detail-value");
        titulo.setWrapText(true);
        Label detalle = new Label(
            "De " + (m.getAreaOrigen() != null ? m.getAreaOrigen() : "—") + " → " + m.getAreaDestino()
            + " · " + FormatUtils.formatDateTime(m.getCreadoEn())
            + (m.getMotivo() != null && !m.getMotivo().isBlank() ? " · " + m.getMotivo() : ""));
        detalle.getStyleClass().add("muted-sm");
        detalle.setWrapText(true);
        info.getChildren().addAll(titulo, detalle);
        HBox.setHgrow(info, Priority.ALWAYS);

        boolean separacion = enPapel && MovimientoService.esSeparacion(m);
        Button btnRecibir = new Button(separacion ? "Sin entrega física" : "Confirmar recepción");
        btnRecibir.setGraphic(new FontIcon("mdi2c-check-circle-outline"));
        btnRecibir.setContentDisplay(ContentDisplay.LEFT);
        btnRecibir.getStyleClass().add("btn-primary");
        btnRecibir.setMinWidth(Region.USE_PREF_SIZE);
        if (separacion) btnRecibir.setTooltip(new Tooltip("Pasó a " + m.getAreaDestino() + " al separar el área: no se movió"));
        btnRecibir.setOnAction(e -> {
            if (separacion ? !ConfirmacionUtil.confirmar("Separación de área",
                    "\"" + m.getProductoNombre() + "\" pasó a " + m.getAreaDestino() + " al separar el área: no se movió, "
                    + "así que nadie firma un acuse.\n\n¿Marcarlo como recibido «sin entrega física»?", "Marcar sin entrega")
                : !ConfirmacionUtil.confirmar("Confirmar recepción",
                    "¿Confirmas que " + m.getAreaDestino() + " ya tiene \"" + m.getProductoNombre() + "\"?\n\n"
                    + (enPapel ? "Úsalo cuando tengas su acuse firmado en papel. Queda registrado con tu nombre, «acuse en papel» y la fecha de hoy."
                               : "Quedará registrado con tu nombre y la fecha de hoy."), "Confirmar recepción")) return;
            btnRecibir.setDisable(true);
            DialogUtil.runAsync(
                () -> { if (separacion) service.marcarSinEntrega(m); else service.confirmarRecepcion(m, enPapel); },
                () -> {
                    int pos = suyos.indexOf(m);
                    if (pos >= 0) suyos.remove(pos);
                    filas.getChildren().remove(row);
                    quitar.run();
                    onDataRefresh.run();
                    NotificacionUtil.exito(dialog.getDialogPane().getScene(),
                        "Recepción de \"" + m.getProductoNombre() + "\" confirmada");
                },
                ex -> {
                    btnRecibir.setDisable(false);
                    NotificacionUtil.error(dialog.getDialogPane().getScene(),
                        ex instanceof MovimientoService.ValidationException
                            ? ex.getMessage() : "No se pudo confirmar la recepción");
                }
            );
        });

        if (m.getProductoId() != null) {
            javafx.scene.layout.StackPane lugar = new javafx.scene.layout.StackPane();
            lugar.setMinWidth(Region.USE_PREF_SIZE);
            lugar.setVisible(false);
            lugar.setManaged(false);
            lugarDeFoto.computeIfAbsent(m.getProductoId(), k -> new ArrayList<>()).add(lugar);
            row.getChildren().add(lugar);
        }
        row.getChildren().addAll(info, btnRecibir);
        return row;
    }
}
