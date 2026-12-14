package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.service.VidaUtilDeIguales;
import com.sibim.service.VidaUtilDeIguales.Grupo;
import com.sibim.util.AppColors;
import com.sibim.util.ConIconos;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Bienes › Más and Inicio › Por hacer: bienes with the same name and different vida útil (see
 *  {@link VidaUtilDeIguales}). Nothing comes ticked: choosing how many years leaves the group
 *  ticked, and «Están bien así» takes it out of the list for good. */
public final class VidaUtilDeIgualesDialog {

    private VidaUtilDeIgualesDialog() {}

    /** @param estanBien keeps that a group is right as it is, at once (not only on «Igualar»)
     *  @return the vida útil chosen for each ticked group, or empty if declined */
    public static Optional<Map<Grupo, Integer>> show(List<Grupo> grupos, Consumer<Grupo> estanBien) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Vida útil distinta en bienes iguales");
        ButtonType ok = new ButtonType("Igualar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);
        javafx.geometry.Rectangle2D pantalla = javafx.stage.Screen.getPrimary().getVisualBounds();
        dialog.getDialogPane().setPrefSize(Math.min(920, pantalla.getWidth() * 0.94), Math.min(640, pantalla.getHeight() * 0.9));
        dialog.setResizable(true);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        DialogUtil.styleOkButton(dialog.getDialogPane(), AppColors.PRIMARY_D);
        HBox header = DialogUtil.gradientHeader("mdi2t-timer-sand", "Vida útil distinta en bienes iguales",
            FormatUtils.plural(grupos.size(), "nombre", "nombres") + " con bienes a los que se les puso distinta vida útil",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        Label aviso = new Label("Se llaman igual, pero unos se deprecian más rápido que otros. Elige cuántos años deben tener todos, "
            + "o pulsa «Están bien así» si la diferencia es a propósito (no se vuelve a preguntar).");
        aviso.getStyleClass().add("cnt-aviso");
        aviso.setWrapText(true);
        aviso.setMaxWidth(Double.MAX_VALUE);
        aviso.setMinHeight(Region.USE_PREF_SIZE);
        aviso.setPadding(new Insets(8, 12, 8, 12));

        Map<Grupo, ToggleGroup> elegidos = new LinkedHashMap<>();
        VBox lista = new VBox();
        Label total = new Label();
        total.getStyleClass().add("table-count-label");
        Button boton = (Button) dialog.getDialogPane().lookupButton(ok);
        Runnable contar = () -> {
            long n = 0;
            for (var e : elegidos.entrySet()) if (anios(e.getValue()) != null) n += e.getKey().cambian(anios(e.getValue())).size();
            total.setText(n == 0 ? "Elige los años en los nombres que quieras igualar" : FormatUtils.plural(n, "bien cambia", "bienes cambian") + " de vida útil");
            boton.setDisable(n == 0);
        };
        for (Grupo g : grupos) {
            ToggleGroup cual = new ToggleGroup();
            elegidos.put(g, cual);
            lista.getChildren().add(fila(g, cual, contar, fila -> {
                estanBien.accept(g);
                elegidos.remove(g);
                lista.getChildren().remove(fila);
                if (lista.getChildren().isEmpty()) lista.getChildren().add(vacia());
                contar.run();
            }));
        }
        contar.run();
        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("edge-to-edge");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        Label ayuda = new Label("Se guarda bien por bien, como en el formulario, y cambia su valor en libros. Se deshace desde el aviso.");
        ayuda.getStyleClass().add("muted-sm");
        ayuda.setWrapText(true);
        ayuda.setMinHeight(Region.USE_PREF_SIZE);
        VBox cuerpo = new VBox(10, aviso, scroll, total, ayuda);
        cuerpo.setPadding(new Insets(0, 22, 14, 22));
        VBox.setVgrow(cuerpo, Priority.ALWAYS);
        dialog.getDialogPane().setContent(new VBox(12, header, cuerpo));

        Optional<ButtonType> r = dialog.showAndWait();
        if (r.isEmpty() || r.get() != ok) return Optional.empty();
        Map<Grupo, Integer> out = new LinkedHashMap<>();
        elegidos.forEach((g, t) -> { if (anios(t) != null) out.put(g, anios(t)); });
        return out.isEmpty() ? Optional.empty() : Optional.of(out);
    }

    private static Integer anios(ToggleGroup g) {
        return g.getSelectedToggle() == null ? null : (Integer) g.getSelectedToggle().getUserData();
    }

    private static Node vacia() {
        Label l = new Label("No queda ninguno por revisar");
        l.getStyleClass().add("muted");
        l.setPadding(new Insets(18));
        return l;
    }

    /** One name: its categoría's icon, who has what, and a button per vida útil. */
    private static Node fila(Grupo g, ToggleGroup cual, Runnable contar, Consumer<Node> bienAsi) {
        ConIconos.Chip chip = new ConIconos.Chip().categoria(g.categoria(), g.bienes().get(0).getCategoriaColor());
        Label nombre = new Label(g.nombre());
        nombre.getStyleClass().add("dialog-field-label");
        nombre.setWrapText(true);
        Label tienen = new Label(g.resumen());
        tienen.getStyleClass().add("muted-sm");
        Label cambian = new Label();
        cambian.getStyleClass().add("field-hint");
        cambian.setWrapText(true);
        cambian.setVisible(false);
        cambian.managedProperty().bind(cambian.visibleProperty());
        HBox botones = new HBox(6);
        botones.setAlignment(Pos.CENTER_RIGHT);
        for (int a : g.anios().keySet()) {
            ToggleButton b = new ToggleButton(VidaUtilDeIguales.texto(a));
            b.setUserData(a);
            b.setToggleGroup(cual);
            b.getStyleClass().add("filter-chip");
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setAccessibleText("Dejar todos en " + VidaUtilDeIguales.texto(a) + ": " + g.nombre());
            botones.getChildren().add(b);
        }
        Hyperlink asi = new Hyperlink("Están bien así");
        asi.setMinWidth(Region.USE_PREF_SIZE);
        asi.setTooltip(new Tooltip("Los deja como están y no vuelve a preguntar por ellos"));
        botones.getChildren().add(asi);
        botones.setMinWidth(Region.USE_PREF_SIZE);
        cual.selectedToggleProperty().addListener((o, x, t) -> {
            Integer a = anios(cual);
            cambian.setVisible(a != null);
            if (a != null) cambian.setText("Cambian a " + VidaUtilDeIguales.texto(a) + ": " + g.cambian(a).stream()
                .map(VidaUtilDeIgualesDialog::codigo).collect(Collectors.joining(", ")));
            contar.run();
        });
        VBox texto = new VBox(2, nombre, tienen, cambian);
        HBox.setHgrow(texto, Priority.ALWAYS);
        texto.setMinWidth(0);
        HBox fila = new HBox(12, chip, texto, botones);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setPadding(new Insets(10, 12, 10, 2));
        VBox conRaya = new VBox(fila, new Separator());
        asi.setOnAction(e -> bienAsi.accept(conRaya));
        return conRaya;
    }

    private static String codigo(Producto p) {
        return Objects.requireNonNullElse(p.getCodigo(), "?") + " (" + p.getVidaUtilAnios() + ")";
    }
}
