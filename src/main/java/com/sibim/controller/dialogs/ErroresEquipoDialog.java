package com.sibim.controller.dialogs;

import com.sibim.service.ErroresAgrupados;
import com.sibim.service.ErroresEquipoService;
import com.sibim.service.ErroresEquipoService.ErrorEquipo;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TitledPane;
import javafx.geometry.Pos;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.LocalDateTime;
import java.util.List;

/** For the administrator: the errors the áreas' PCs reported, by problem (11-dic-2026). */
public final class ErroresEquipoDialog {

    private ErroresEquipoDialog() {}

    private static final int LIMITE = 200;

    public static void show(Scene scene) {
        DialogUtil.runAsync(
            () -> new ErroresEquipoService().recientes(LIMITE),
            ErroresEquipoDialog::mostrar,
            e -> NotificacionUtil.error(scene, e instanceof IllegalStateException ? e.getMessage()
                : "No se pudieron cargar los errores de los equipos"));
    }

    private static void mostrar(List<ErrorEquipo> errores) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(760);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        // 11-dic-2026 (sample «A», chosen): by problem, in plain words, instead of one row per report
        // as the program wrote it.
        List<ErroresAgrupados.Grupo> grupos = ErroresAgrupados.agrupar(errores, LocalDateTime.now());
        HBox header = DialogUtil.gradientHeader("mdi2a-alert-circle-outline",
            "Errores de los equipos",
            errores.isEmpty() ? "Ninguna computadora ha reportado errores"
                : FormatUtils.plural(errores.size(), "reporte", "reportes") + " en "
                  + FormatUtils.plural(grupos.size(), "problema", "problemas") + " — se conservan 90 días",
            AppColors.DANGER, AppColors.DANGER_D);

        VBox list = new VBox(10);
        list.setPadding(new Insets(12, 20, 12, 20));
        if (errores.isEmpty()) {
            Label vacio = new Label("Cuando SIBIM falle en alguna computadora, el error aparecerá aquí con el "
                + "equipo, la cuenta y la versión instalada.");
            vacio.getStyleClass().add("muted");
            vacio.setWrapText(true);
            list.getChildren().add(vacio);
        }
        for (ErroresAgrupados.Grupo g : grupos) list.getChildren().add(grupo(g));

        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefHeight(Math.min(480, javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() * 0.6));
        scroll.getStyleClass().add("dlg-tabs-scroll");

        VBox contenido = new VBox(0, header, scroll);
        if (!errores.isEmpty()) {
            Button borrar = new Button("Borrar todos");
            borrar.setGraphic(new FontIcon("mdi2d-delete-outline"));
            borrar.getStyleClass().add("btn-secondary");
            borrar.setOnAction(ev -> {
                if (!ConfirmacionUtil.confirmarPeligro("Borrar reportes", "¿Borrar todos los errores reportados?", "Borrar todos")) return;
                DialogUtil.runAsync(
                    () -> { new ErroresEquipoService().borrarTodos(); return null; },
                    ok -> dialog.close(),
                    ex -> NotificacionUtil.error(dialog.getDialogPane().getScene(), "No se pudieron borrar"));
            });
            HBox pie = new HBox(borrar);
            pie.setPadding(new Insets(8, 20, 10, 20));
            contenido.getChildren().add(pie);
        }
        AnimationUtils.staggeredFadeInUp(List.of(header, scroll), 260, 70);
        dialog.getDialogPane().setContent(contenido);
        dialog.showAndWait();
    }

    /** One problem: its drawing, what happened, how many times and where, how it stands, and its reports. */
    private static VBox grupo(ErroresAgrupados.Grupo g) {
        FontIcon icono = new FontIcon(g.tipo().icono);
        StackPane caja = new StackPane(icono);
        caja.getStyleClass().addAll("errores-tipo", "errores-tipo-" + g.tipo().clase);

        Label titulo = new Label(g.titulo());
        titulo.getStyleClass().add("errores-titulo");
        titulo.setWrapText(true);
        titulo.setMinHeight(Region.USE_PREF_SIZE);
        FlowPane chips = new FlowPane(6, 6,
            FichaSecciones.chip("mdi2r-repeat", g.reportes().size() == 1 ? "1 vez" : g.reportes().size() + " veces", "gris"),
            FichaSecciones.chip("mdi2m-monitor", FormatUtils.plural(g.equipos().size(), "computadora", "computadoras"), "gris"),
            switch (g.nivel()) {
                case ARREGLADO -> FichaSecciones.chip("mdi2c-check-circle", g.estado(), "ok");
                case SIN_REPETIRSE -> FichaSecciones.chip("mdi2c-clock-check-outline", g.estado(), "gris");
                case RECIENTE -> FichaSecciones.chip("mdi2a-alert-outline", g.estado(), "ambar");
            });
        Label explica = new Label(g.explicacion());
        explica.getStyleClass().add("errores-explica");
        explica.setWrapText(true);
        explica.setMinHeight(Region.USE_PREF_SIZE);
        ErrorEquipo u = g.ultimo();
        Label ultimo = new Label("La última vez: " + (u.creadoEn() != null ? FormatUtils.formatDateTime(u.creadoEn()) : "—")
            + " · " + u.equipo() + (u.usuario() != null ? " · @" + u.usuario() : "")
            + (u.version() != null ? " · v" + u.version() : ""));
        ultimo.getStyleClass().add("errores-reporte");
        ultimo.setWrapText(true);

        VBox reportes = new VBox(6);
        for (ErrorEquipo e : g.reportes()) {
            Label detalle = new Label((e.origen() != null ? e.origen() + "\n" : "")
                + (e.detalle() != null ? e.detalle() : "Sin detalle técnico"));
            detalle.getStyleClass().addAll("muted-sm", "errores-detalle");
            detalle.setWrapText(true);
            TitledPane fila = new TitledPane(
                FormatUtils.formatDateTime(e.creadoEn()) + " · " + e.equipo()
                    + (e.usuario() != null ? " · @" + e.usuario() : "")
                    + (e.version() != null ? " · v" + e.version() : "") + "\n" + e.mensaje(),
                detalle);
            fila.setExpanded(false);
            fila.setAnimated(false);
            // A long message ends in «…» instead of widening the list past the window.
            fila.setMinWidth(0);
            fila.setPrefWidth(0);
            fila.setMaxWidth(Double.MAX_VALUE);
            fila.setTooltip(new javafx.scene.control.Tooltip(e.mensaje()));
            reportes.getChildren().add(fila);
        }
        TitledPane ver = new TitledPane(g.reportes().size() == 1 ? "Ver el reporte y su detalle técnico"
            : "Ver los " + g.reportes().size() + " reportes y su detalle técnico", reportes);
        ver.setExpanded(false);
        ver.setAnimated(false);
        ver.setMinWidth(0);
        ver.setPrefWidth(0);
        ver.setMaxWidth(Double.MAX_VALUE);

        VBox textos = new VBox(6, titulo, chips, explica, ultimo, ver);
        textos.setMinWidth(0);
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox fila = new HBox(12, caja, textos);
        fila.setAlignment(Pos.TOP_LEFT);
        VBox tarjeta = new VBox(fila);
        tarjeta.getStyleClass().addAll("ficha-seccion", "ficha-seccion-cuerpo");
        tarjeta.setMinHeight(Region.USE_PREF_SIZE);
        return tarjeta;
    }
}
