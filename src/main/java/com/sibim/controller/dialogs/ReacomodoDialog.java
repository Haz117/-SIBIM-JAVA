package com.sibim.controller.dialogs;

import com.sibim.config.Areas;
import com.sibim.controller.FiltroArea;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.service.CalidadDatosService;
import com.sibim.service.CambioDePersona.Pedido;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.Permisos;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Resguardos › «Reacomodo de un área»: an office was moved around and half its things changed hands. Its
 * bienes on the left, its people on the right: tick some, click who keeps them, and so on; nothing is saved
 * until «Guardar los cambios», all at once. The same board as «Transferir», inside one área.
 */
public final class ReacomodoDialog {

    @FunctionalInterface
    interface Aplicar { void con(Scene scene, List<Pedido> pedidos, String motivo, AplicarCambio.Imprimir que, Runnable alCambiar); }

    private final ComboBox<String> area = new ComboBox<>();
    private final TextField buscar = new TextField(), buscarPersona = new TextField();
    private final ListView<Producto> lista = new ListView<>();
    private final FlowPane tarjetas = new FlowPane(12, 12);
    private final Label seleccion = new Label(), resumen = new Label();
    private final ComboBox<String> motivo = AplicarCambio.comboMotivo("Reacomodo del área");
    private final ComboBox<AplicarCambio.Imprimir> imprimir = AplicarCambio.comboImprimir();
    private final Button guardar = new Button("Guardar los cambios");
    private final Set<String> marcados = new LinkedHashSet<>();
    /** By bien id, who keeps it: what «Guardar» does. */
    private final Map<String, String> cambios = new LinkedHashMap<>();
    /** People written here who have nothing yet. */
    private final List<String> nuevas = new ArrayList<>();
    private final Aplicar aplicar;
    private final Runnable alCambiar;
    private Map<String, List<Producto>> porArea = Map.of();
    private Map<String, Resguardo> resguardoDe = Map.of();
    private List<Resguardo> vigentes = List.of();
    private Dialog<ButtonType> dialog;

    private ReacomodoDialog(Aplicar aplicar, Runnable alCambiar) {
        this.aplicar = aplicar;
        this.alCambiar = alCambiar;
    }

    /** @param alCambiar run after each batch, to refresh the screen behind */
    public static void abrir(Scene scene, String areaInicial, Runnable alCambiar) {
        if (!Permisos.gestionaDocumentos()) return;
        DialogUtil.runAsyncWithProgress(scene, "Cargando los bienes…",
            () -> Map.entry(new ProductoService().getAll(), new ResguardoService().getAll()),
            d -> show(d.getKey(), d.getValue(), areaInicial, AplicarCambio::aplicar, alCambiar),
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario"));
    }

    static void show(List<Producto> inventario, List<Resguardo> resguardos, String areaInicial, Aplicar aplicar, Runnable alCambiar) {
        ReacomodoDialog d = new ReacomodoDialog(aplicar, alCambiar);
        d.cargar(inventario, resguardos);
        d.mostrar(areaInicial);
    }

    private void cargar(List<Producto> inventario, List<Resguardo> resguardos) {
        porArea = inventario.stream().filter(p -> p.getFechaBaja() == null && p.getArea() != null)
            .collect(Collectors.groupingBy(Producto::getArea));
        vigentes = resguardos.stream().filter(Resguardo::isActivo).toList();
        Map<String, Resguardo> m = new HashMap<>();
        for (Resguardo r : vigentes) if (r.getItems() != null) r.getItems().forEach(it -> { if (it.getProductoId() != null) m.put(it.getProductoId(), r); });
        resguardoDe = m;
    }

    private void mostrar(String areaInicial) {
        dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Reacomodo de un área");
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        javafx.geometry.Rectangle2D pantalla = javafx.stage.Screen.getPrimary().getVisualBounds();
        dialog.getDialogPane().setPrefSize(Math.min(1180, pantalla.getWidth() * 0.94), Math.min(740, pantalla.getHeight() * 0.9));
        dialog.setResizable(true);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2a-account-switch-outline", "Reacomodo de un área",
            "Marca los bienes y da clic en quien se queda con ellos; nada se guarda hasta «Guardar los cambios»",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        area.setPromptText("Buscar el área…");
        area.setMaxWidth(Double.MAX_VALUE);
        area.getStyleClass().add("form-input");
        FiltroArea.conIconos(area);
        List<String> areas = Areas.getAllAreaNames().stream().filter(porArea::containsKey).toList();
        DialogUtil.makeFilterable(area, new ArrayList<>(areas));
        area.valueProperty().addListener((o, a, b) -> elegirArea(a, b));

        buscar.setPromptText("Código y Enter, o busca por nombre o persona…");
        buscar.getStyleClass().add("form-input");
        buscar.textProperty().addListener((o, a, b) -> filtrar());
        buscar.setOnKeyPressed(e -> {
            if (e.getCode() != KeyCode.ENTER) return;
            e.consume();
            String q = buscar.getText() == null ? "" : buscar.getText().trim();
            if (q.isEmpty() || lista.getItems().isEmpty()) return;
            Producto p = lista.getItems().stream().filter(x -> q.equalsIgnoreCase(x.getCodigo())).findFirst().orElse(lista.getItems().get(0));
            marcados.add(p.getId());
            buscar.clear();
            actualizar();
        });
        lista.getStyleClass().addAll("trf-lista", "cnt-lista", "rsg-lista");
        lista.setCellFactory(lv -> new CeldaBien(lv));
        lista.setPlaceholder(new Label("Elige un área para ver sus bienes"));
        lista.setOnKeyPressed(e -> {
            Producto p = lista.getSelectionModel().getSelectedItem();
            if (e.getCode() == KeyCode.SPACE && p != null) { alternar(p); e.consume(); }
        });
        VBox.setVgrow(lista, Priority.ALWAYS);
        seleccion.getStyleClass().add("table-count-label");
        Hyperlink ninguno = new Hyperlink("Quitar las marcas");
        ninguno.setOnAction(e -> { marcados.clear(); actualizar(); });
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox barra = new HBox(4, seleccion, hueco, ninguno);
        barra.setAlignment(Pos.CENTER_LEFT);
        VBox izquierda = new VBox(8, TransferenciaArrastreDialog.paso(1, "Elige el área"), area,
            TransferenciaArrastreDialog.paso(2, "Marca los bienes"), buscar, barra, lista);
        izquierda.getStyleClass().add("trf-panel");
        izquierda.setPrefWidth(460);
        izquierda.setMinWidth(360);

        buscarPersona.setPromptText("Buscar a la persona, o escribe una nueva…");
        buscarPersona.getStyleClass().add("form-input");
        buscarPersona.textProperty().addListener((o, a, b) -> construir());
        tarjetas.setPadding(new Insets(4, 4, 8, 4));
        tarjetas.widthProperty().addListener((o, a, w) -> TransferenciaArrastreDialog.repartir(tarjetas, w.doubleValue() - 8));
        ScrollPane scroll = new ScrollPane(tarjetas);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("dialog-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox derecha = new VBox(8, TransferenciaArrastreDialog.paso(3, "Da clic en quien se queda con ellos"), buscarPersona, scroll);
        com.sibim.util.ConIconos.campo(buscarPersona, "mdi2m-magnify");
        com.sibim.util.ConIconos.campo(buscar, "mdi2m-magnify");
        HBox.setHgrow(derecha, Priority.ALWAYS);
        HBox cuerpo = new HBox(16, izquierda, derecha);
        VBox.setVgrow(cuerpo, Priority.ALWAYS);

        guardar.getStyleClass().add("btn-primary");
        guardar.setGraphic(new FontIcon("mdi2c-check"));
        guardar.setMinWidth(Region.USE_PREF_SIZE);
        guardar.setOnAction(e -> guardar());
        resumen.getStyleClass().add("table-count-label");
        resumen.setMinWidth(Region.USE_PREF_SIZE);
        motivo.setPrefWidth(215);
        imprimir.setPrefWidth(200);
        motivo.getEditor().textProperty().addListener((o, a, b) -> actualizar());
        Region hueco2 = new Region();
        HBox.setHgrow(hueco2, Priority.ALWAYS);
        Label lMotivo = DialogUtil.fieldLabel("Motivo"), lImprimir = DialogUtil.fieldLabel("Para firma");
        for (Label l : List.of(lMotivo, lImprimir)) l.setMinWidth(Region.USE_PREF_SIZE);
        // Its own «Cerrar» next to «Guardar»: the dialog's bar took the height of one more row of bienes.
        Button cerrar = new Button("Cerrar");
        cerrar.getStyleClass().add("btn-secondary");
        cerrar.setMinWidth(Region.USE_PREF_SIZE);
        cerrar.setOnAction(e -> ((Button) dialog.getDialogPane().lookupButton(ButtonType.CLOSE)).fire());
        dialog.setOnShowing(e -> DialogUtil.sinBarraDeBotones(dialog.getDialogPane()));
        HBox pie = new HBox(10, lMotivo, motivo, lImprimir, imprimir, hueco2, resumen, guardar, cerrar);
        pie.setAlignment(Pos.CENTER_LEFT);

        VBox debajo = new VBox(12, cuerpo, new Separator(), pie);
        debajo.setPadding(new Insets(0, 22, 14, 22));
        VBox.setVgrow(debajo, Priority.ALWAYS);
        dialog.getDialogPane().setContent(new VBox(12, header, debajo));
        // Closing with changes not saved: asked, as the forms do.
        dialog.getDialogPane().lookupButton(ButtonType.CLOSE).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            if (!cambios.isEmpty() && !ConfirmacionUtil.confirmarPeligro("Cambios sin guardar",
                    "Hay " + FormatUtils.plural(cambios.size(), "cambio", "cambios") + " sin guardar.", "Salir sin guardar")) e.consume();
        });
        actualizar();
        construir();
        if (areaInicial != null && porArea.containsKey(areaInicial)) area.setValue(areaInicial);
        Platform.runLater((area.getValue() == null ? (Node) area : buscar)::requestFocus);
        dialog.showAndWait();
    }

    private void elegirArea(String antes, String ahora) {
        if (Objects.equals(antes, ahora) || ahora != null && !porArea.containsKey(ahora)) return;
        if (antes != null && !cambios.isEmpty() && !ConfirmacionUtil.confirmarPeligro("Cambios sin guardar",
                "Hay " + FormatUtils.plural(cambios.size(), "cambio", "cambios") + " sin guardar en " + antes + ".", "Cambiar de área sin guardar")) {
            Platform.runLater(() -> area.setValue(antes));
            return;
        }
        marcados.clear();
        cambios.clear();
        nuevas.clear();
        filtrar();
        construir();
        actualizar();
    }

    private void filtrar() {
        List<Producto> todos = porArea.getOrDefault(Objects.requireNonNullElse(area.getValue(), ""), List.of()).stream()
            .sorted(Comparator.comparing(p -> Objects.requireNonNullElse(p.getCodigo(), ""), com.sibim.util.OrdenCodigo.POR_CODIGO)).toList();
        lista.getItems().setAll(DialogUtil.coincidencias(todos, p -> p.getCodigo() + " " + p.getNombre() + " "
            + Objects.requireNonNullElse(quienTiene(p), "") + " " + cambios.getOrDefault(p.getId(), ""), buscar.getText()));
    }

    private String quienTiene(Producto b) {
        Resguardo r = resguardoDe.get(b.getId());
        String q = r != null ? r.getResguardanteNombre() : b.getResguardante();
        return q == null || q.isBlank() ? null : q.trim();
    }

    /** The people of the área, each once however written, and how many bienes they would have. */
    private Map<String, int[]> personas() {
        Map<String, String> nombre = new HashMap<>();
        Map<String, int[]> cuenta = new TreeMap<>();
        String a = area.getValue();
        if (a == null) return Map.of();
        vigentes.stream().filter(r -> a.equals(r.getResguardanteArea()) && r.getResguardanteNombre() != null && !r.getResguardanteNombre().isBlank())
            .forEach(r -> nombre.putIfAbsent(CalidadDatosService.clavePalabras(r.getResguardanteNombre()), r.getResguardanteNombre().trim()));
        for (Producto p : porArea.getOrDefault(a, List.of())) {
            String q = quienTiene(p);
            if (q != null) nombre.putIfAbsent(CalidadDatosService.clavePalabras(q), q);
        }
        nuevas.forEach(n -> nombre.putIfAbsent(CalidadDatosService.clavePalabras(n), n));
        Map<String, int[]> out = new TreeMap<>();
        nombre.forEach((k, n) -> { int[] c = new int[2]; cuenta.put(k, c); out.put(n, c); });
        for (Producto p : porArea.getOrDefault(a, List.of())) {
            String q = quienTiene(p), luego = cambios.getOrDefault(p.getId(), q);
            if (q != null) cuenta.get(CalidadDatosService.clavePalabras(q))[0]++;
            if (luego != null) cuenta.get(CalidadDatosService.clavePalabras(luego))[1]++;
        }
        return out;
    }

    private void construir() {
        tarjetas.getChildren().clear();
        String q = buscarPersona.getText() == null ? "" : buscarPersona.getText().trim().replaceAll("\\s+", " ");
        Map<String, int[]> todas = personas();
        List<String> ver = DialogUtil.coincidencias(new ArrayList<>(todas.keySet()), x -> x, q);
        for (String n : ver) tarjetas.getChildren().add(tarjeta(n, todas.get(n)));
        // After their style, which asks for 330 px each.
        if (tarjetas.getScene() != null) tarjetas.applyCss();
        TransferenciaArrastreDialog.repartir(tarjetas, tarjetas.getWidth() - 8);
        if (area.getValue() != null && q.length() >= 3 && ver.isEmpty()) {
            Button nueva = new Button("Persona nueva: " + q);
            nueva.setGraphic(new FontIcon("mdi2a-account-plus-outline"));
            nueva.getStyleClass().add("btn-secondary");
            nueva.setOnAction(e -> {
                nuevas.add(com.sibim.util.NombrePersona.sinTitulos(q));
                buscarPersona.clear();
            });
            tarjetas.getChildren().add(nueva);
        }
        if (area.getValue() == null) {
            Label vacio = new Label("Primero elige el área a la izquierda");
            vacio.getStyleClass().add("muted");
            tarjetas.getChildren().add(vacio);
        }
    }

    private HBox tarjeta(String persona, int[] cuenta) {
        Label nombre = new Label(persona);
        nombre.getStyleClass().add("org-area-name");
        nombre.setWrapText(true);
        Label cuantos = new Label(cuenta[0] == cuenta[1] ? FormatUtils.plural(cuenta[0], "bien", "bienes")
            : cuenta[0] + " → " + FormatUtils.plural(cuenta[1], "bien", "bienes"));
        cuantos.getStyleClass().add(cuenta[0] == cuenta[1] ? "org-table-sub" : "trf-seleccion-activa");
        FontIcon icono = new FontIcon("mdi2a-account-outline");
        icono.getStyleClass().add("trf-tarjeta-icono");
        StackPane fondo = new StackPane(icono);
        fondo.getStyleClass().add("trf-tarjeta-icono-fondo");
        fondo.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        fondo.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        VBox textos = new VBox(2, nombre, cuantos);
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox t = new HBox(10, fondo, textos);
        t.getStyleClass().addAll("org-acomodo-col", "trf-tarjeta");
        t.setAlignment(Pos.CENTER_LEFT);
        t.setMinHeight(64);
        Tooltip.install(t, new Tooltip("Haz clic para que " + persona + " se quede con los bienes marcados"));
        t.setOnMouseClicked(e -> asignar(persona));
        AccessibilityUtils.asButton(t, "Los bienes marcados, para " + persona);
        return t;
    }

    private void asignar(String persona) {
        if (marcados.isEmpty()) {
            NotificacionUtil.info(dialog.getDialogPane().getScene(), "Primero marca a la izquierda los bienes que se queda " + persona);
            return;
        }
        for (Producto p : porArea.getOrDefault(area.getValue(), List.of())) {
            if (!marcados.contains(p.getId())) continue;
            String q = quienTiene(p);
            // Back with who has it: no change. Loose and with the same person: into their resguardo.
            if (q != null && ResguardoService.mismaPersona(q, persona) && resguardoDe.containsKey(p.getId())) cambios.remove(p.getId());
            else cambios.put(p.getId(), persona);
        }
        marcados.clear();
        construir();
        actualizar();
    }

    private void alternar(Producto p) {
        if (!marcados.remove(p.getId())) marcados.add(p.getId());
        actualizar();
    }

    private void actualizar() {
        lista.refresh();
        seleccion.getStyleClass().remove("trf-seleccion-activa");
        if (!marcados.isEmpty()) seleccion.getStyleClass().add("trf-seleccion-activa");
        seleccion.setText(marcados.isEmpty() ? (area.getValue() == null ? "" : "Un clic en cada bien para marcarlo")
            : FormatUtils.plural(marcados.size(), "marcado", "marcados"));
        resumen.setText(cambios.isEmpty() ? "Sin cambios" : FormatUtils.plural(cambios.size(), "cambio por guardar", "cambios por guardar"));
        guardar.setDisable(cambios.isEmpty() || AplicarCambio.escrito(motivo).isEmpty());
    }

    private void guardar() {
        List<Pedido> pedidos = porArea.getOrDefault(area.getValue(), List.of()).stream()
            .filter(p -> cambios.containsKey(p.getId())).map(p -> new Pedido(p, cambios.get(p.getId()))).toList();
        if (pedidos.isEmpty()) return;
        if (!ConfirmacionUtil.confirmar("Guardar los cambios", FormatUtils.plural(pedidos.size(), "bien cambia", "bienes cambian")
                + " de persona en " + area.getValue() + ", y los resguardos de quienes los tenían y de quienes los reciben.\n\n"
                + "Se puede deshacer desde el aviso.", "Guardar")) return;
        Scene propia = dialog.getDialogPane().getScene();
        aplicar.con(propia, pedidos, AplicarCambio.escrito(motivo), imprimir.getValue(), () -> {
            if (alCambiar != null) alCambiar.run();
            cambios.clear();
            marcados.clear();
            nuevas.clear();
            DialogUtil.runAsync(() -> Map.entry(new ProductoService().getAll(), new ResguardoService().getAll()),
                d -> { cargar(d.getKey(), d.getValue()); filtrar(); construir(); actualizar(); },
                e -> NotificacionUtil.error(propia, "Los cambios quedaron, pero no se pudo recargar la lista"));
        });
    }

    private final class CeldaBien extends ListCell<Producto> {
        private final CheckBox casilla = new CheckBox();
        private final Label codigo = new Label(), nombre = new Label();
        private final FontIcon persona = new FontIcon("mdi2a-account-outline");
        private final Label quien = new Label(null, persona);
        private final Hyperlink quitar = new Hyperlink("Deshacer");
        private final HBox caja;

        CeldaBien(ListView<Producto> lv) {
            codigo.getStyleClass().add("trf-codigo");
            codigo.setMinWidth(Region.USE_PREF_SIZE);
            nombre.getStyleClass().add("org-child-label");
            nombre.setMinWidth(0);
            HBox fila = new HBox(8, codigo, nombre);
            fila.setAlignment(Pos.CENTER_LEFT);
            persona.getStyleClass().add("trf-persona-icono");
            quien.setMinWidth(0);
            VBox textos = new VBox(3, fila, quien);
            textos.setMinWidth(0);
            textos.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(textos, Priority.ALWAYS);
            quitar.setMinWidth(Region.USE_PREF_SIZE);
            quitar.setOnAction(e -> {
                if (getItem() == null) return;
                cambios.remove(getItem().getId());
                construir();
                actualizar();
            });
            caja = new HBox(10, casilla, textos, quitar);
            caja.setAlignment(Pos.CENTER_LEFT);
            caja.getStyleClass().add("cnt-fila");
            caja.maxWidthProperty().bind(lv.widthProperty().subtract(18));
            caja.setMinWidth(0);
            casilla.setFocusTraversable(false);
            casilla.setOnAction(e -> { if (getItem() != null) alternar(getItem()); });
            caja.setOnMouseClicked(e -> {
                for (Node n = e.getTarget() instanceof Node o ? o : null; n != null; n = n.getParent())
                    if (n == casilla || n == quitar) return;
                if (getItem() != null) alternar(getItem());
            });
        }

        @Override protected void updateItem(Producto p, boolean empty) {
            super.updateItem(p, empty);
            setText(null);
            if (empty || p == null) { setGraphic(null); return; }
            codigo.setText(p.getCodigo());
            nombre.setText(p.getNombre());
            nombre.setTooltip(new Tooltip(p.getNombre()));
            String q = quienTiene(p), luego = cambios.get(p.getId());
            quien.setText((q == null ? "Sin resguardante" : q) + (luego != null ? " → " + luego : ""));
            quien.getStyleClass().removeAll("trf-persona", "trf-sin-persona", "trf-seleccion-activa");
            quien.getStyleClass().add(luego == null && q == null ? "trf-sin-persona" : "trf-persona");
            if (luego != null) quien.getStyleClass().add("trf-seleccion-activa");
            quitar.setVisible(luego != null);
            quitar.setManaged(luego != null);
            boolean marcado = marcados.contains(p.getId());
            casilla.setSelected(marcado);
            casilla.setAccessibleText(p.getCodigo());
            caja.getStyleClass().remove("rsg-fila-sel");
            if (marcado) caja.getStyleClass().add("rsg-fila-sel");
            setGraphic(caja);
        }
    }
}
