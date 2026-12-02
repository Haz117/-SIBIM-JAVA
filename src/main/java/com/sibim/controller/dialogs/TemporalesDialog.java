package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.service.CambioDePersona.Pedido;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.service.ResguardoService.Temporal;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.MensajeError;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.*;

/**
 * Resguardos › Más › «Bienes temporales» and Inicio › Por hacer (2-dic-2026): the bienes somebody
 * holds only until whoever takes the post of the one who left arrives, by whose they were. When
 * the new person arrives, «Pasar a quien llegó» moves them all to that person (a resguardo for
 * them, with the sheet to sign) and they stop being temporal; «Se quedan con quien los tiene»
 * just takes the mark off.
 */
public final class TemporalesDialog {

    private TemporalesDialog() {}

    /** @param alCambiar run after something changed (to reload the screen behind) */
    public static void abrir(Scene scene, Runnable alCambiar) {
        DialogUtil.runAsyncWithProgress(scene, "Buscando los bienes temporales…",
            () -> Map.entry(new ResguardoService().getAll(), new ProductoService().getAll()),
            d -> mostrar(scene, d.getKey(), d.getValue(), alCambiar),
            e -> NotificacionUtil.error(scene, "No se pudieron cargar los resguardos: " + MensajeError.de(e)));
    }

    static Dialog<ButtonType> mostrar(Scene scene, List<Resguardo> resguardos, List<Producto> inventario, Runnable alCambiar) {
        Map<String, List<Temporal>> grupos = ResguardoService.temporales(resguardos);
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Bienes temporales");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(Math.min(760, javafx.stage.Screen.getPrimary().getVisualBounds().getWidth() * 0.94));
        dialog.setResizable(true);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        int total = grupos.values().stream().mapToInt(List::size).sum();
        HBox header = DialogUtil.gradientHeader("mdi2c-clock-outline", "Bienes temporales",
            total == 0 ? "Ninguno: todos los bienes están con quien los tiene de fijo"
                : FormatUtils.plural(total, "bien está", "bienes están") + " con alguien en lo que llega quien ocupe el puesto",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        ComboBox<AplicarCambio.Imprimir> imprimir = AplicarCambio.comboImprimir();
        Map<String, Producto> porId = new HashMap<>();
        for (Producto p : inventario) porId.put(p.getId(), p);

        VBox lista = new VBox(12);
        lista.setPadding(new Insets(4, 22, 8, 22));
        if (grupos.isEmpty()) {
            Label nada = new Label("Para marcar uno: abre su resguardo, selecciona los bienes y pulsa «Temporal…». "
                + "También al «Pasar a otra persona» o «Cambiar de persona», con su casilla «Temporal».");
            nada.setWrapText(true);
            nada.getStyleClass().add("muted-sm");
            lista.getChildren().add(nada);
        }
        for (Map.Entry<String, List<Temporal>> g : grupos.entrySet())
            lista.getChildren().add(grupo(g.getKey(), g.getValue(), porId, imprimir, scene, dialog, alCambiar));

        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(Math.min(Math.max(120, 40 + grupos.size() * 110 + total * 24.0),
            Math.min(460, javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() - 300)));
        scroll.getStyleClass().add("edge-to-edge");
        HBox pie = new HBox(10, DialogUtil.fieldLabel("Para firma se imprime"), imprimir);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(0, 22, 8, 22));
        dialog.getDialogPane().setContent(new VBox(10, header, scroll, pie));
        dialog.show();
        return dialog;
    }

    private static VBox grupo(String deQuien, List<Temporal> temporales, Map<String, Producto> porId,
                              ComboBox<AplicarCambio.Imprimir> imprimir, Scene scene, Dialog<ButtonType> dialog, Runnable alCambiar) {
        Label titulo = new Label("Esperan a quien ocupe el puesto de " + deQuien);
        titulo.getStyleClass().add("dlg-detail-value");
        titulo.setStyle("-fx-font-weight: bold;");
        titulo.setWrapText(true);
        java.time.LocalDate desde = temporales.get(0).renglon().getTemporalDesde();
        Label sub = new Label(FormatUtils.plural(temporales.size(), "bien", "bienes")
            + (desde != null ? " · desde el " + FormatUtils.formatDate(desde) : ""));
        sub.getStyleClass().add("muted-sm");

        VBox bienes = new VBox(4);
        for (Temporal t : temporales) {
            Label codigo = new Label(Objects.requireNonNullElse(t.renglon().getProductoCodigo(), "—"));
            codigo.getStyleClass().add("trf-codigo");
            codigo.setMinWidth(Region.USE_PREF_SIZE);
            Label nombre = new Label(Objects.requireNonNullElse(t.renglon().getProductoNombre(), ""));
            nombre.setTextOverrun(OverrunStyle.ELLIPSIS);
            nombre.setMinWidth(0);
            HBox.setHgrow(nombre, Priority.ALWAYS);
            nombre.setMaxWidth(Double.MAX_VALUE);
            Label quien = new Label("lo tiene " + t.resguardo().getResguardanteNombre() + " (" + t.resguardo().getNumero() + ")");
            quien.getStyleClass().add("muted-sm");
            quien.setMinWidth(Region.USE_PREF_SIZE);
            HBox fila = new HBox(8, codigo, nombre, quien);
            fila.setAlignment(Pos.CENTER_LEFT);
            bienes.getChildren().add(fila);
        }

        Button pasar = new Button("Pasar a quien llegó…");
        pasar.setGraphic(new FontIcon("mdi2a-account-arrow-right-outline"));
        pasar.getStyleClass().add("btn-primary");
        pasar.setOnAction(e -> {
            List<Producto> suyos = new ArrayList<>();
            for (Temporal t : temporales) {
                Producto p = porId.get(t.renglon().getProductoId());
                if (p != null) suyos.add(p);
            }
            if (suyos.isEmpty()) return;
            ElegirPersonaDialog.show(new ArrayList<>(porId.values()), suyos.size()).ifPresent(aQuien -> {
                dialog.close();
                List<Pedido> pedidos = suyos.stream().map(p -> new Pedido(p, aQuien)).toList();
                AplicarCambio.aplicar(scene, pedidos, "Llegó quien ocupa el puesto", imprimir.getValue(), false, alCambiar);
            });
        });
        Button quedan = new Button("Se quedan con quien los tiene");
        quedan.getStyleClass().add("btn-secondary");
        quedan.setOnAction(e -> {
            if (!com.sibim.util.ConfirmacionUtil.elegir("Ya no son temporales",
                    "Los " + temporales.size() + " bienes se quedan de fijo con quien los tiene y ya no salen en este aviso.",
                    "Quitar la marca", "Cancelar")) return;
            Map<Resguardo, List<com.sibim.model.ResguardoItem>> porResguardo = new LinkedHashMap<>();
            for (Temporal t : temporales) porResguardo.computeIfAbsent(t.resguardo(), k -> new ArrayList<>()).add(t.renglon());
            DialogUtil.runAsync(() -> {
                    ResguardoService s = new ResguardoService();
                    for (var r : porResguardo.entrySet()) s.marcarTemporal(r.getKey(), r.getValue(), null);
                    return true;
                },
                x -> {
                    dialog.close();
                    if (alCambiar != null) alCambiar.run();
                    NotificacionUtil.exito(scene, FormatUtils.plural(temporales.size(), "bien ya no es temporal", "bienes ya no son temporales"));
                },
                ex -> NotificacionUtil.error(scene, "No se pudo: " + MensajeError.de(ex)));
        });
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox botones = new HBox(8, espacio, quedan, pasar);
        botones.setAlignment(Pos.CENTER_RIGHT);

        VBox caja = new VBox(6, titulo, sub, bienes, botones);
        caja.setPadding(new Insets(12));
        caja.getStyleClass().add("cnt-fila");
        return caja;
    }
}
