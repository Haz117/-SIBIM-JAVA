package com.sibim.controller.dialogs;

import com.sibim.model.Solicitud;
import com.sibim.service.MovimientoService;
import com.sibim.service.PropuestaDatos;
import com.sibim.service.SolicitudService;
import com.sibim.service.SolicitudService.DatosDeArea;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * The marca, modelo, serie and color the áreas wrote of their bienes (17-dic-2026), for Patrimonio:
 * one row per bien with what it has and what the área wrote, «Poner los datos» — through the usual
 * save, its line in the Auditoría — or «No», with the reason the área reads; «Poner todos» for the
 * whole list. Opened from the bell, «Por hacer» and Bienes.
 */
public final class DatosDeAreasDialog {

    private static final Logger log = LoggerFactory.getLogger(DatosDeAreasDialog.class);

    private DatosDeAreasDialog() {}

    public static void show(Scene scene, Runnable onCambio) {
        if (!SolicitudService.disponible()) {
            NotificacionUtil.advertencia(scene, "Los datos de las áreas requieren conexión con el servidor");
            return;
        }
        SolicitudService servicio = new SolicitudService();
        DialogUtil.runAsync(servicio::datosPorPoner,
            lista -> mostrar(servicio, lista, onCambio),
            e -> NotificacionUtil.error(scene, "No se pudieron cargar los datos de las áreas"));
    }

    /** «Marca: — → HP · Serie: 8CC → 8CC1234»; «ya no está en el inventario» without its bien. */
    static String queCambia(DatosDeArea d) {
        Map<PropuestaDatos.Campo, String> datos = d.datos();
        if (d.bien() == null) return "Ya no está en el inventario · " + PropuestaDatos.escribir(datos).replace("\n", " · ");
        return PropuestaDatos.resumen(d.bien(), datos);
    }

    /** «DIRECCIÓN DE CATASTRO · escrito por Ana · Catastro el 17/12/2026 10:20» (the last one). */
    static String quienLoEscribio(DatosDeArea d) {
        Solicitud ultima = d.propuestas().get(d.propuestas().size() - 1);
        return ultima.area() + " · escrito por " + (ultima.solicitante() != null ? ultima.solicitante() : "—")
            + " el " + FormatUtils.formatDateTime(ultima.creadoEn())
            + (d.propuestas().size() > 1 ? " (lo envió " + d.propuestas().size() + " veces: va lo último de cada dato)" : "");
    }

    private static void mostrar(SolicitudService servicio, List<DatosDeArea> lista, Runnable onCambio) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Datos que escribieron las áreas");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(820);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2t-tag-text-outline", "Datos que escribieron las áreas",
            "Marca, modelo, serie o color de bienes que tienen enfrente. Revisa y ponlos con un clic; el área ve tu respuesta",
            AppColors.PRIMARY_D, AppColors.INDIGO);

        VBox list = new VBox(6);
        list.setPadding(new Insets(12, 22, 12, 22));
        if (lista.isEmpty()) {
            VBox nada = com.sibim.util.EmptyStateUtil.build("mdi2t-tag-text-outline", "No hay datos de las áreas por revisar", "");
            nada.setPadding(new Insets(70, 0, 0, 0));
            list.getChildren().add(nada);
        }
        for (DatosDeArea d : lista) list.getChildren().add(fila(servicio, d, list, dialog, onCambio));

        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(440);
        scroll.getStyleClass().add("dlg-tabs-scroll");

        VBox contenido = new VBox(0, header);
        long conBien = lista.stream().filter(d -> d.bien() != null).count();
        if (conBien > 1) contenido.getChildren().add(ponerTodos(servicio, lista, list, dialog, onCambio));
        contenido.getChildren().add(scroll);
        AnimationUtils.staggeredFadeInUp(List.of(header, scroll), 260, 70);
        dialog.getDialogPane().setContent(contenido);
        dialog.showAndWait();
    }

    private static HBox fila(SolicitudService servicio, DatosDeArea d, VBox list, Dialog<ButtonType> dialog,
                             Runnable onCambio) {
        Solicitud s = d.primera();
        HBox row = new HBox(12);
        row.getStyleClass().add("dlg-detail-header");
        row.setPadding(new Insets(10, 14, 10, 14));
        row.setAlignment(Pos.CENTER_LEFT);
        row.setUserData(d);

        String nombre = d.bien() != null ? d.bien().getNombre() : s.productoNombre();
        String codigo = d.bien() != null ? d.bien().getCodigo() : s.productoCodigo();
        Label titulo = new Label(nombre + (codigo != null ? "  [" + codigo + "]" : ""), new FontIcon("mdi2p-package-variant"));
        titulo.getStyleClass().add("dlg-detail-value");
        titulo.setWrapText(true);
        Label cambia = new Label(queCambia(d), new FontIcon("mdi2t-tag-text-outline"));
        cambia.setWrapText(true);
        Label quien = new Label(quienLoEscribio(d), new FontIcon("mdi2o-office-building-outline"));
        quien.getStyleClass().add("muted-sm");
        quien.setWrapText(true);
        VBox info = new VBox(3, titulo, cambia, quien);
        HBox.setHgrow(info, Priority.ALWAYS);

        Button ver = new Button("Ver el bien");
        Button poner = new Button("Poner los datos");
        Button no = new Button("No");
        ver.setGraphic(new FontIcon("mdi2e-eye-outline"));
        poner.setGraphic(new FontIcon("mdi2c-check-circle-outline"));
        no.setGraphic(new FontIcon("mdi2c-close-circle-outline"));
        ver.getStyleClass().add("btn-secondary");
        poner.getStyleClass().add("btn-primary");
        no.getStyleClass().add("btn-secondary");
        for (Button b : List.of(ver, poner, no)) b.setMinWidth(Region.USE_PREF_SIZE);
        poner.setTooltip(new Tooltip("Se guardan en el bien; queda en la Auditoría"));
        no.setTooltip(new Tooltip("No se ponen: escribe por qué y el área lo verá"));
        boolean hayBien = d.bien() != null;
        ver.setDisable(!hayBien);
        poner.setDisable(!hayBien);
        ver.setOnAction(e -> ProductoDetailDialog.show(d.bien(), dialog.getDialogPane().getScene(), new MovimientoService(), log));
        poner.setOnAction(e -> {
            Scene sc = dialog.getDialogPane().getScene();
            for (Button b : List.of(ver, poner, no)) b.setDisable(true);
            DialogUtil.runAsync(
                () -> servicio.ponerDatos(d.propuestas()),
                p -> {
                    quitar(row, list, onCambio);
                    NotificacionUtil.exito(sc, "Datos puestos en «" + p.getNombre() + "»");
                },
                ex -> {
                    for (Button b : List.of(ver, poner, no)) b.setDisable(false);
                    ver.setDisable(!hayBien);
                    NotificacionUtil.error(sc, "No se pudieron poner: " + causa(ex));
                });
        });
        no.setOnAction(e -> {
            TextInputDialog motivo = new TextInputDialog(hayBien ? "" : "El bien ya no está en el inventario");
            motivo.setTitle("No poner los datos");
            motivo.setHeaderText("¿Por qué no se ponen? " + s.area() + " lo verá cuando abra el bien.");
            motivo.setContentText("Motivo:");
            DialogUtil.applyOwner(motivo);
            DialogUtil.conEncabezado(motivo, "mdi2c-close-circle-outline");
            String texto = motivo.showAndWait().map(String::trim).filter(t -> !t.isEmpty()).orElse(null);
            if (texto == null) return;
            Scene sc = dialog.getDialogPane().getScene();
            for (Button b : List.of(ver, poner, no)) b.setDisable(true);
            DialogUtil.runAsync(
                () -> { servicio.rechazarDatos(d.propuestas(), texto); return null; },
                ok -> {
                    quitar(row, list, onCambio);
                    NotificacionUtil.info(sc, "No se pusieron: " + s.area() + " verá el motivo");
                },
                ex -> {
                    no.setDisable(false);
                    ver.setDisable(!hayBien);
                    poner.setDisable(!hayBien);
                    NotificacionUtil.error(sc, "No se pudo guardar: " + causa(ex));
                });
        });

        HBox acciones = new HBox(8, ver, poner, no);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        VBox.setMargin(acciones, new Insets(6, 0, 0, 0));
        info.getChildren().add(acciones);
        row.getChildren().add(info);
        return row;
    }

    private record Todos(List<HBox> puestas, int fallas) {}

    /** «Poner todos»: each bien by itself, so one that can't be saved doesn't stop the rest. */
    private static HBox ponerTodos(SolicitudService servicio, List<DatosDeArea> lista, VBox list,
                                   Dialog<ButtonType> dialog, Runnable onCambio) {
        Label pregunta = new Label("¿Ya los revisaste todos?");
        pregunta.getStyleClass().add("muted-sm");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        Button todos = new Button("Poner todos");
        todos.setGraphic(new FontIcon("mdi2c-check-all"));
        todos.getStyleClass().add("btn-secondary");
        todos.setMinWidth(Region.USE_PREF_SIZE);
        todos.setTooltip(new Tooltip("Pone en cada bien lo que escribió su área"));
        HBox barra = new HBox(10, pregunta, hueco, todos);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.setPadding(new Insets(10, 22, 0, 22));
        list.getChildren().addListener((javafx.collections.ListChangeListener<javafx.scene.Node>) c -> {
            boolean quedan = list.getChildren().stream()
                .anyMatch(n -> n.getUserData() instanceof DatosDeArea d && d.bien() != null);
            barra.setVisible(quedan);
            barra.setManaged(quedan);
        });
        todos.setOnAction(e -> {
            Scene sc = dialog.getDialogPane().getScene();
            List<HBox> filas = list.getChildren().stream()
                .filter(n -> n instanceof HBox h && h.getUserData() instanceof DatosDeArea d && d.bien() != null)
                .map(n -> (HBox) n).toList();
            if (filas.isEmpty()) return;
            todos.setDisable(true);
            DialogUtil.runAsync(
                () -> {
                    List<HBox> puestas = new java.util.ArrayList<>();
                    int fallas = 0;
                    for (HBox f : filas) {
                        try {
                            servicio.ponerDatos(((DatosDeArea) f.getUserData()).propuestas());
                            puestas.add(f);
                        } catch (Exception ex) {
                            fallas++;
                            log.warn("No se pudieron poner los datos de un bien", ex);
                        }
                    }
                    return new Todos(puestas, fallas);
                },
                r -> {
                    List<HBox> puestas = r.puestas();
                    int fallas = r.fallas();
                    for (HBox f : puestas) list.getChildren().remove(f);
                    quitar(null, list, onCambio);
                    todos.setDisable(false);
                    String hecho = puestas.size() == 1 ? "Datos puestos en 1 bien" : "Datos puestos en " + puestas.size() + " bienes";
                    if (fallas == 0) NotificacionUtil.exito(sc, hecho);
                    else NotificacionUtil.advertencia(sc, hecho + "; " + fallas + (fallas == 1 ? " no se pudo" : " no se pudieron")
                        + ": siguen en la lista");
                },
                ex -> {
                    todos.setDisable(false);
                    NotificacionUtil.error(sc, "No se pudieron poner: " + causa(ex));
                });
        });
        return barra;
    }

    private static void quitar(HBox row, VBox list, Runnable onCambio) {
        if (row != null) list.getChildren().remove(row);
        if (list.getChildren().isEmpty()) {
            Label listo = new Label("No queda nada por revisar");
            listo.getStyleClass().add("muted");
            list.getChildren().add(listo);
        }
        if (onCambio != null) onCambio.run();
    }

    private static String causa(Exception e) {
        if (e instanceof com.sibim.service.ProductoService.ValidationException) return e.getMessage();
        return e instanceof IllegalArgumentException || e instanceof IllegalStateException
            || e instanceof SecurityException ? e.getMessage() : "revisa la conexión e inténtalo de nuevo";
    }
}
