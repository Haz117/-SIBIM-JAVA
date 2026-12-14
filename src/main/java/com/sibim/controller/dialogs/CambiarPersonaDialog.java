package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.service.CambioDePersona;
import com.sibim.service.CambioDePersona.Paso;
import com.sibim.service.CambioDePersona.Pedido;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.service.ResguardoService.Resguardante;
import com.sibim.session.Permisos;
import com.sibim.util.AppColors;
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
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * «Cambiar de persona»: who has this chair from now on, in one window. Type the name and Enter; or, when
 * two people exchanged theirs, the other bien. It says what will happen to each resguardo before doing it
 * ({@link CambioDePersona}), and what is printed to be signed is chosen here. Patrimonio only.
 */
public final class CambiarPersonaDialog {

    /** What does it on accepting: the service, or a stand-in in the tests. */
    @FunctionalInterface
    interface Aplicar { void con(List<Pedido> pedidos, String motivo, AplicarCambio.Imprimir que, boolean temporal); }

    private final List<Producto> bienes;
    private final List<Producto> inventario;
    private final List<Resguardo> resguardos;
    private final List<Resguardante> personas;
    private final List<Producto> otros;
    private final Aplicar aplicar;

    private final ToggleButton modoPersona = new ToggleButton("A otra persona"), modoIntercambio = new ToggleButton("Intercambiar con otro bien");
    private final TextField buscar = new TextField(), buscarOtro = new TextField();
    private final ListView<Resguardante> lista = new ListView<>();
    private final ListView<Producto> listaOtros = new ListView<>();
    private final Button nueva = new Button();
    private final ComboBox<String> motivo = AplicarCambio.comboMotivo("Reacomodo del área");
    private final ComboBox<AplicarCambio.Imprimir> imprimir = AplicarCambio.comboImprimir();
    /** Held only until whoever takes the post of who had it arrives (2-dic-2026). */
    private final CheckBox temporal = new CheckBox("Temporal: lo tiene en lo que llega quien ocupe el puesto de quien lo tenía");
    private final Label resumen = new Label(), aviso = new Label();
    private Button ok;
    /** The name typed as somebody new, when that was the choice. */
    private String nombreNuevo;

    private CambiarPersonaDialog(List<Producto> bienes, List<Producto> inventario, List<Resguardo> resguardos, Aplicar aplicar) {
        this.bienes = bienes;
        this.inventario = inventario;
        this.resguardos = resguardos;
        this.aplicar = aplicar;
        List<String> areas = bienes.stream().map(Producto::getArea).distinct().toList();
        String de = bienes.size() == 1 ? quienTiene(bienes.get(0)) : null;
        // The people of its área first; not who already has it.
        this.personas = ResguardoService.porResguardante(resguardos, inventario).stream()
            .filter(p -> de == null || !ResguardoService.mismaPersona(p.nombre(), de) || folioDe(bienes.get(0)) == null)
            .sorted(Comparator.comparing((Resguardante p) -> !tieneEn(p, areas)).thenComparing(p -> p.activos() == 0 && p.sinResguardo().isEmpty()))
            .toList();
        this.otros = bienes.size() != 1 ? List.of() : inventario.stream()
            .filter(p -> p.getFechaBaja() == null && Objects.equals(p.getArea(), bienes.get(0).getArea()) && !p.getId().equals(bienes.get(0).getId()))
            .filter(p -> { String q = quienTiene(p); return q != null && de != null && !ResguardoService.mismaPersona(q, de); })
            .sorted(Comparator.comparing(p -> Objects.requireNonNullElse(p.getCodigo(), ""), com.sibim.util.OrdenCodigo.POR_CODIGO))
            .toList();
    }

    /** Holds something there now: who only had a resguardo, already cancelled, doesn't come first. */
    private static boolean tieneEn(Resguardante p, List<String> areas) {
        return p.resguardos().stream().anyMatch(r -> r.isActivo() && areas.contains(r.getResguardanteArea()))
            || p.sinResguardo().stream().anyMatch(b -> areas.contains(b.getArea()));
    }

    /** @param alCambiar run when it was done, and again if it is undone */
    public static void abrir(Scene scene, List<Producto> elegidos, Runnable alCambiar) {
        if (!Permisos.gestionaDocumentos()) return;
        List<String> ids = elegidos.stream().filter(p -> p != null && p.getFechaBaja() == null).map(Producto::getId).toList();
        if (ids.isEmpty()) {
            NotificacionUtil.info(scene, "Selecciona el bien que cambia de persona");
            return;
        }
        DialogUtil.runAsyncWithProgress(scene, "Cargando personas…",
            () -> Map.entry(new ProductoService().getAll(), new ResguardoService().getAll()),
            d -> {
                List<Producto> ahora = d.getKey().stream().filter(p -> ids.contains(p.getId())).toList();
                if (ahora.isEmpty()) NotificacionUtil.advertencia(scene, "Ese bien ya no está en el inventario");
                else show(ahora, d.getKey(), d.getValue(), (pedidos, por, que, temp) -> AplicarCambio.aplicar(scene, pedidos, por, que, temp, alCambiar));
            },
            e -> NotificacionUtil.error(scene, "No se pudo cargar a las personas"));
    }

    static void show(List<Producto> bienes, List<Producto> inventario, List<Resguardo> resguardos, Aplicar aplicar) {
        new CambiarPersonaDialog(bienes, inventario, resguardos, aplicar).mostrar();
    }

    private void mostrar() {
        boolean uno = bienes.size() == 1;
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Cambiar de persona");
        ButtonType cambiar = new ButtonType("Cambiar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(cambiar, ButtonType.CANCEL);
        javafx.geometry.Rectangle2D pantalla = javafx.stage.Screen.getPrimary().getVisualBounds();
        dialog.getDialogPane().setPrefSize(Math.min(680, pantalla.getWidth() * 0.94), Math.min(680, pantalla.getHeight() * 0.9));
        dialog.setResizable(true);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader("mdi2a-account-switch-outline", "Cambiar de persona",
            uno ? "El bien sigue en su área y con su número: solo cambia quién lo tiene"
                : "Los " + bienes.size() + " bienes siguen en su área y con su número: solo cambia quién los tiene",
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        ToggleGroup modo = new ToggleGroup();
        for (ToggleButton t : List.of(modoPersona, modoIntercambio)) {
            t.setToggleGroup(modo);
            t.getStyleClass().add("filter-chip");
            t.setMinWidth(Region.USE_PREF_SIZE);
        }
        modoPersona.setSelected(true);
        modo.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null) { a.setSelected(true); return; }
            ponerModo();
        });
        HBox modos = new HBox(6, modoPersona, modoIntercambio);
        ver(modos, uno && !otros.isEmpty());

        // ── A otra persona ──
        buscar.setId("buscarPersona");
        buscar.setPromptText("Nombre o área de la persona…");
        buscar.getStyleClass().add("form-input");
        buscar.textProperty().addListener((o, a, b) -> filtrar());
        conFlechas(buscar, lista);
        lista.getStyleClass().add("trf-areas");
        lista.setCellFactory(lv -> new ResguardantePdfDialog.CeldaPersona(lv));
        lista.setPlaceholder(new Label("Nadie coincide con lo escrito"));
        lista.getSelectionModel().selectedItemProperty().addListener((o, a, p) -> {
            if (p != null) nombreNuevo = null;
            actualizar();
        });
        VBox.setVgrow(lista, Priority.ALWAYS);
        nueva.setGraphic(new FontIcon("mdi2a-account-plus-outline"));
        nueva.getStyleClass().add("btn-secondary");
        nueva.setMaxWidth(Double.MAX_VALUE);
        nueva.setOnAction(e -> {
            nombreNuevo = buscar.getText().trim().replaceAll("\\s+", " ");
            lista.getSelectionModel().clearSelection();
            actualizar();
        });
        List<String> nombres = personas.stream().map(Resguardante::nombre).toList();
        VBox panelPersona = new VBox(8, buscar, new AvisoNombreParecido(buscar, () -> nombres), lista, nueva);
        com.sibim.util.ConIconos.campo(buscar, "mdi2m-magnify");

        // ── Intercambiar ──
        buscarOtro.setId("buscarOtroBien");
        buscarOtro.setPromptText("Número del otro bien, su nombre o quién lo tiene…");
        buscarOtro.getStyleClass().add("form-input");
        buscarOtro.textProperty().addListener((o, a, b) -> filtrarOtros());
        conFlechas(buscarOtro, listaOtros);
        listaOtros.getStyleClass().addAll("trf-areas");
        listaOtros.setCellFactory(lv -> new CeldaOtro(lv));
        listaOtros.setPlaceholder(new Label("Ningún bien de su área coincide"));
        listaOtros.getSelectionModel().selectedItemProperty().addListener((o, a, p) -> actualizar());
        VBox.setVgrow(listaOtros, Priority.ALWAYS);
        VBox panelOtro = new VBox(8, buscarOtro, listaOtros);
        panelPersona.visibleProperty().bind(modoPersona.selectedProperty());
        panelOtro.visibleProperty().bind(modoIntercambio.selectedProperty());
        StackPane centro = new StackPane(panelPersona, panelOtro);
        centro.setMinHeight(150);
        VBox.setVgrow(centro, Priority.ALWAYS);

        GridPane abajo = new GridPane();
        abajo.setHgap(12);
        abajo.setVgap(4);
        ColumnConstraints mitad = new ColumnConstraints();
        mitad.setPercentWidth(50);
        abajo.getColumnConstraints().addAll(mitad, mitad);
        abajo.add(DialogUtil.fieldLabel("Motivo *"), 0, 0);
        abajo.add(DialogUtil.fieldLabel("Para firma se imprime"), 1, 0);
        abajo.add(motivo, 0, 1);
        abajo.add(imprimir, 1, 1);
        temporal.setId("temporal");
        temporal.setWrapText(true);
        temporal.setTooltip(new Tooltip("Va en un resguardo aparte como ENCARGADO (lo suyo no se toca), marcado «Temporal»; Inicio › Por hacer te recuerda pasarlo a quien llegue"));
        // An exchange is for good: each one keeps the other's.
        temporal.disableProperty().bind(modoIntercambio.selectedProperty());
        abajo.add(temporal, 0, 2, 2, 1);
        motivo.getEditor().textProperty().addListener((o, a, b) -> actualizar());

        resumen.getStyleClass().add("table-count-label");
        resumen.setWrapText(true);
        resumen.setMinHeight(Region.USE_PREF_SIZE);
        aviso.getStyleClass().addAll("field-hint", "field-hint-warn");
        aviso.setPadding(Insets.EMPTY);
        aviso.setWrapText(true);
        aviso.setMinHeight(Region.USE_PREF_SIZE);

        ok = (Button) dialog.getDialogPane().lookupButton(cambiar);
        ok.getStyleClass().add("dialog-ok-btn");
        VBox cuerpo = new VBox(10, ahora(), modos, centro, abajo, resumen, aviso);
        cuerpo.setPadding(new Insets(0, 22, 12, 22));
        VBox.setVgrow(cuerpo, Priority.ALWAYS);
        dialog.getDialogPane().setContent(new VBox(12, header, cuerpo));

        filtrar();
        filtrarOtros();
        Platform.runLater(buscar::requestFocus);
        if (dialog.showAndWait().filter(b -> b == cambiar).isEmpty()) return;
        aplicar.con(pedidos(), AplicarCambio.escrito(motivo), imprimir.getValue(),
            temporal.isSelected() && !modoIntercambio.isSelected());
    }

    /** Who has it now: the number and the name, its person and its folio. */
    private Node ahora() {
        VBox caja = new VBox(4);
        caja.getStyleClass().add("trf-panel");
        if (bienes.size() == 1) {
            Producto b = bienes.get(0);
            Label codigo = new Label(b.getCodigo());
            codigo.getStyleClass().add("trf-codigo");
            codigo.setMinWidth(Region.USE_PREF_SIZE);
            Label nombre = new Label(b.getNombre());
            nombre.getStyleClass().add("org-child-label");
            nombre.setTooltip(new Tooltip(b.getNombre()));
            HBox fila = new HBox(8, codigo, nombre);
            fila.setAlignment(Pos.CENTER_LEFT);
            String de = quienTiene(b), folio = folioDe(b);
            Label quien = new Label(de == null ? "Sin resguardante" : "Lo tiene " + de + (folio != null ? " · " + folio : " · sin resguardo"),
                new FontIcon(de == null ? "mdi2a-account-off-outline" : "mdi2a-account-outline"));
            quien.getGraphic().getStyleClass().add("trf-persona-icono");
            quien.getStyleClass().add("trf-persona");
            caja.getChildren().addAll(fila, quien);
        } else {
            Map<String, Long> por = bienes.stream().collect(Collectors.groupingBy(
                b -> Objects.requireNonNullElse(quienTiene(b), "Sin resguardante"), LinkedHashMap::new, Collectors.counting()));
            FlowPane codigos = new FlowPane(5, 5);
            bienes.stream().limit(14).forEach(b -> {
                Label c = new Label(b.getCodigo());
                c.getStyleClass().add("trf-codigo");
                c.setTooltip(new Tooltip(b.getNombre()));
                codigos.getChildren().add(c);
            });
            if (bienes.size() > 14) codigos.getChildren().add(new Label("y " + (bienes.size() - 14) + " más"));
            Label quien = new Label("Los " + (por.size() == 1 ? "tiene " : "tienen ") + por.entrySet().stream().limit(3)
                .map(e -> e.getKey() + (por.size() > 1 ? " (" + e.getValue() + ")" : "")).collect(Collectors.joining(", "))
                + (por.size() > 3 ? " y " + (por.size() - 3) + " más" : ""));
            quien.getStyleClass().add("trf-persona");
            quien.setWrapText(true);
            caja.getChildren().addAll(codigos, quien);
        }
        return caja;
    }

    private void ponerModo() {
        boolean cambio = modoIntercambio.isSelected();
        String puesto = AplicarCambio.escrito(motivo);
        // The motivo goes with it, unless one was written.
        if (CambioDePersona.MOTIVOS.contains(puesto) || puesto.isEmpty()) motivo.getEditor().setText(cambio ? "Se intercambiaron los bienes" : "Reacomodo del área");
        Platform.runLater((cambio ? buscarOtro : buscar)::requestFocus);
        actualizar();
    }

    private void filtrar() {
        String q = buscar.getText() == null ? "" : buscar.getText().trim();
        nombreNuevo = null;
        List<Resguardante> hallados = DialogUtil.coincidencias(personas, Resguardante::texto, q);
        lista.getItems().setAll(hallados);
        if (!q.isEmpty() && !hallados.isEmpty()) {
            lista.getSelectionModel().select(0);
            lista.scrollTo(0);
        }
        boolean ofrecer = q.length() >= 3 && hallados.isEmpty();
        ver(nueva, ofrecer);
        if (ofrecer) nueva.setText("Persona nueva: " + q.replaceAll("\\s+", " "));
        actualizar();
    }

    private void filtrarOtros() {
        String q = buscarOtro.getText() == null ? "" : buscarOtro.getText().trim();
        List<Producto> hallados = DialogUtil.coincidencias(otros, p -> p.getCodigo() + " " + p.getNombre() + " "
            + Objects.requireNonNullElse(quienTiene(p), "") + " " + Objects.requireNonNullElse(com.sibim.util.ProductoUtils.inventarioAnterior(p), ""), q);
        // Its number written whole goes first: TES/4 before TES/40.
        List<Producto> orden = new ArrayList<>(hallados);
        orden.sort(Comparator.comparing(p -> !q.equalsIgnoreCase(p.getCodigo())));
        listaOtros.getItems().setAll(orden);
        if (!q.isEmpty() && !orden.isEmpty()) {
            listaOtros.getSelectionModel().select(0);
            listaOtros.scrollTo(0);
        }
        actualizar();
    }

    private String elegido() {
        if (nombreNuevo != null) return nombreNuevo;
        Resguardante p = lista.getSelectionModel().getSelectedItem();
        return p != null ? p.nombre() : null;
    }

    private List<Pedido> pedidos() {
        if (modoIntercambio.isSelected()) {
            Producto otro = listaOtros.getSelectionModel().getSelectedItem(), este = bienes.get(0);
            return otro == null ? List.of() : List.of(new Pedido(este, quienTiene(otro)), new Pedido(otro, quienTiene(este)));
        }
        String quien = elegido();
        return quien == null ? List.of() : bienes.stream().filter(b -> !yaLoTiene(b, quien)).map(b -> new Pedido(b, quien)).toList();
    }

    /** Of several, the ones that person already has in a resguardo are left as they are. */
    private boolean yaLoTiene(Producto b, String quien) {
        return bienes.size() > 1 && folioDe(b) != null && ResguardoService.mismaPersona(quienTiene(b), quien);
    }

    private void actualizar() {
        if (ok == null) return;
        List<Pedido> pedidos = pedidos();
        resumen.getStyleClass().remove("trf-seleccion-activa");
        ver(aviso, false);
        ok.setDisable(true);
        if (pedidos.isEmpty()) {
            resumen.setText(modoIntercambio.isSelected() ? "Elige el bien con el que se intercambia"
                : elegido() != null ? "Esa persona ya los tiene" : "Elige a la persona que se queda con " + (bienes.size() == 1 ? "el bien" : "los bienes"));
            return;
        }
        try {
            List<Paso> pasos = CambioDePersona.planear(pedidos, resguardos, inventario);
            resumen.setText(explicar(pasos));
            resumen.getStyleClass().add("trf-seleccion-activa");
            String ojo = ojo(pasos);
            ver(aviso, ojo != null);
            aviso.setText(ojo == null ? "" : ojo);
            ok.setDisable(AplicarCambio.escrito(motivo).isEmpty());
        } catch (IllegalArgumentException e) {
            resumen.setText(e.getMessage());
        }
    }

    /** «TES/12 sale de RSG-… y entra a RSG-…, de ANA (ya tiene 4 bienes)». */
    static String explicar(List<Paso> pasos) {
        if (pasos.size() <= 2) return pasos.stream().map(p -> {
            String sale = p.sale() != null ? " sale de " + p.sale().getNumero() + " y" : "";
            String entra = p.entra() == null ? " va a un resguardo nuevo de " + p.aQuien()
                : " entra a " + p.entra().getNumero() + ", de " + p.aQuien()
                    + (p.entra().getItems() != null && pasos.size() == 1 ? " (ya tiene " + FormatUtils.plural(p.entra().getItems().size(), "bien", "bienes") + ")" : "");
            return p.bien().getCodigo() + sale + entra;
        }).collect(Collectors.joining("\n"));
        Paso uno = pasos.get(0);
        long nuevos = pasos.stream().filter(p -> p.entra() == null).count();
        return FormatUtils.plural(pasos.size(), "bien pasa", "bienes pasan") + " a " + uno.aQuien() + (nuevos == pasos.size() ? ", en un resguardo nuevo"
            : ", a su resguardo " + pasos.stream().filter(p -> p.entra() != null).findFirst().orElseThrow().entra().getNumero());
    }

    /** What it is good to know before: who is of another área, and a resguardo left without bienes. */
    private String ojo(List<Paso> pasos) {
        List<String> out = new ArrayList<>();
        if (modoPersona.isSelected()) {
            Resguardante p = lista.getSelectionModel().getSelectedItem();
            List<String> suyas = p == null ? List.of() : p.areas();
            Producto b = bienes.get(0);
            if (!suyas.isEmpty() && bienes.stream().noneMatch(x -> suyas.contains(x.getArea())))
                out.add(p.nombre() + " es de " + (suyas.size() == 1 ? suyas.get(0) : "otra área") + " y " + (bienes.size() == 1 ? b.getCodigo() + " sigue" : "los bienes siguen")
                    + " en " + b.getArea() + ". Si se " + (bienes.size() == 1 ? "lo" : "los") + " lleva a su área, usa «Transferir».");
        }
        Map<String, Long> salen = pasos.stream().filter(p -> p.sale() != null).collect(Collectors.groupingBy(p -> p.sale().getId(), Collectors.counting()));
        List<String> entran = pasos.stream().filter(p -> p.entra() != null).map(p -> p.entra().getId()).toList();
        pasos.stream().map(Paso::sale).filter(Objects::nonNull).distinct()
            .filter(r -> !entran.contains(r.getId()) && salen.get(r.getId()) >= r.getItems().size())
            .forEach(r -> out.add("El resguardo " + r.getNumero() + " se queda sin bienes: queda cancelado."));
        return out.isEmpty() ? null : String.join("\n", out);
    }

    private Resguardo resguardoDe(Producto b) {
        return resguardos.stream().filter(r -> r.isActivo() && r.getItems() != null
            && r.getItems().stream().anyMatch(it -> b.getId().equals(it.getProductoId()))).findFirst().orElse(null);
    }

    private String quienTiene(Producto b) {
        Resguardo r = resguardoDe(b);
        String q = r != null ? r.getResguardanteNombre() : b.getResguardante();
        return q == null || q.isBlank() ? null : q.trim();
    }

    private String folioDe(Producto b) {
        Resguardo r = resguardoDe(b);
        return r == null ? null : r.getNumero();
    }

    /** ↑ and ↓ walk the list without leaving the search. */
    private static void conFlechas(TextField campo, ListView<?> l) {
        campo.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            int total = l.getItems().size(), i = l.getSelectionModel().getSelectedIndex();
            if (total == 0 || (e.getCode() != KeyCode.DOWN && e.getCode() != KeyCode.UP)) return;
            l.getSelectionModel().select(e.getCode() == KeyCode.DOWN ? Math.min(total - 1, i + 1) : Math.max(0, i - 1));
            l.scrollTo(Math.max(0, l.getSelectionModel().getSelectedIndex() - 3));
            e.consume();
        });
    }

    private static void ver(Node n, boolean si) {
        n.setVisible(si);
        n.setManaged(si);
    }

    /** Another bien of the área and who has it. */
    private final class CeldaOtro extends ListCell<Producto> {
        private final Label codigo = new Label(), nombre = new Label(), quien = new Label();
        private final HBox caja;

        CeldaOtro(ListView<Producto> lv) {
            codigo.getStyleClass().add("trf-codigo");
            codigo.setMinWidth(Region.USE_PREF_SIZE);
            nombre.getStyleClass().add("org-child-label");
            quien.getStyleClass().add("org-table-sub");
            VBox textos = new VBox(1, nombre, quien);
            textos.setMinWidth(0);
            HBox.setHgrow(textos, Priority.ALWAYS);
            caja = new HBox(10, codigo, textos);
            caja.setAlignment(Pos.CENTER_LEFT);
            caja.maxWidthProperty().bind(lv.widthProperty().subtract(30));
            caja.setMinWidth(0);
        }

        @Override protected void updateItem(Producto p, boolean empty) {
            super.updateItem(p, empty);
            setText(null);
            if (empty || p == null) { setGraphic(null); return; }
            codigo.setText(p.getCodigo());
            nombre.setText(p.getNombre());
            quien.setText("Lo tiene " + quienTiene(p));
            setGraphic(caja);
        }
    }
}
