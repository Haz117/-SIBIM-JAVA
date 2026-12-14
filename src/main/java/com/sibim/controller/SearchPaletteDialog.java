package com.sibim.controller;

import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.util.Busqueda;
import com.sibim.util.FormatUtils;
import com.sibim.util.ProductoUtils;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Command palette (Ctrl+K).
 * Default state: shows navigation entries. Typed text: filters nav entries
 * + searches áreas, personas, bienes, resguardos and préstamos.
 *
 * <p>Since 14-dic-2026 a bien is found by everything Bienes finds it by ({@link Busqueda#enBien}:
 * serie, placas, factura, clave SIACOR, without accents), says what it was found by and shows its
 * photo; the rest of them are one click away in Bienes; and a resguardo opens, instead of the list
 * it is in.
 */
public final class SearchPaletteDialog {

    public record NavEntry(String icon, String label, String shortcut, Runnable action) {}


    /** A resguardante found by name: opens everything about them. */
    record Persona(String nombre, String detalle) {}

    /** Whoever matches, by their spelling on the newest resguardo, up to five. */
    static List<Persona> personas(List<Producto> productos, List<com.sibim.model.Resguardo> resguardos, String q) {
        java.util.Map<String, String> nombres = new java.util.LinkedHashMap<>();
        java.util.Map<String, Integer> bienes = new java.util.HashMap<>();
        for (com.sibim.model.Resguardo r : resguardos)
            if (r.getResguardanteNombre() != null && !r.getResguardanteNombre().isBlank())
                nombres.putIfAbsent(com.sibim.service.ResguardoService.clavePersona(r.getResguardanteNombre()), r.getResguardanteNombre().trim());
        for (Producto p : productos) {
            if (p.getResguardante() == null || p.getResguardante().isBlank()) continue;
            String clave = com.sibim.service.ResguardoService.clavePersona(p.getResguardante());
            nombres.putIfAbsent(clave, p.getResguardante().trim());
            bienes.merge(clave, 1, Integer::sum);
        }
        // The words in any order: half the inventory is written surname first.
        List<String> palabras = List.of(com.sibim.service.ResguardoService.clavePersona(q).split(" "));
        return nombres.entrySet().stream().filter(e -> palabras.stream().allMatch(e.getKey()::contains)).limit(5)
            .map(e -> new Persona(e.getValue(), com.sibim.util.FormatUtils.plural(bienes.getOrDefault(e.getKey(), 0), "bien", "bienes")))
            .toList();
    }

    /** An área with bienes: opens Bienes on it. */
    record Area(String nombre, int bienes) {}

    /** The bienes that didn't fit: opens Bienes on the same search. */
    record VerTodos(String busqueda, int cuantos) {}

    /** Where each thing chosen takes. */
    public record Destinos(Consumer<Producto> bien, Consumer<String> busqueda, Consumer<String> area,
                           Consumer<Resguardo> resguardo, Consumer<Prestamo> prestamo) {}

    private static final int BIENES = 6, OTROS = 5;

    private final ObservableList<Producto> productos;
    private final ObservableList<Resguardo> resguardos;
    private final ObservableList<Prestamo> prestamos;
    private final List<NavEntry> navEntries;
    private final ReadOnlyBooleanProperty cargando;
    private final Map<String, Set<String>> antes;
    private final Destinos destinos;

    private final ObservableList<Object> hallado = FXCollections.observableArrayList();
    private final ListView<Object> lista = new ListView<>(hallado);
    private final TextField campo = new TextField();
    private Busqueda busqueda = Busqueda.de("");
    private Stage owner;
    private Dialog<Void> dialog;

    /** @param cargando while the bienes are on their way: nothing found yet is not «Sin resultados»
     *  @param antes the números some bienes had before ({@code ProductoService#numerosAnteriores}) */
    public SearchPaletteDialog(ObservableList<Producto> productos, ObservableList<Resguardo> resguardos,
                               ObservableList<Prestamo> prestamos, List<NavEntry> navEntries,
                               ReadOnlyBooleanProperty cargando, Map<String, Set<String>> antes, Destinos destinos) {
        this.productos = productos;
        this.resguardos = resguardos;
        this.prestamos = prestamos;
        this.navEntries = navEntries;
        this.cargando = cargando;
        this.antes = antes;
        this.destinos = destinos;
    }

    // ── What is found ─────────────────────────────────────────────────────

    /** Group headers (String) and what each group has, for what was typed. */
    static List<Object> buscar(String escrito, List<NavEntry> pantallas, List<Producto> productos,
                               List<Resguardo> resguardos, List<Prestamo> prestamos, Map<String, Set<String>> antes) {
        List<Object> out = new ArrayList<>();
        Busqueda b = Busqueda.de(escrito);
        if (b.vacia()) {
            out.add("IR A");
            out.addAll(pantallas);
            return out;
        }
        grupo(out, "IR A", pantallas.stream().filter(p -> b.en(p.label())).toList());
        grupo(out, "PERSONAS", personas(productos, resguardos, escrito));
        Map<String, Integer> porArea = new TreeMap<>();
        for (Producto p : productos) if (p.getArea() != null && !p.getArea().isBlank()) porArea.merge(p.getArea(), 1, Integer::sum);
        if (porArea.size() > 1)
            grupo(out, "ÁREAS", porArea.entrySet().stream().filter(e -> b.en(e.getKey())).limit(OTROS)
                .map(e -> new Area(e.getKey(), e.getValue())).toList());
        Set<String> loTuvieron = antes.getOrDefault(String.valueOf(ProductoUtils.claveCodigo(escrito)), Set.of());
        List<Producto> bienes = productos.stream().filter(p -> b.enBien(p) || loTuvieron.contains(p.getId()))
            .sorted(Comparator.comparingInt(p -> orden(p, escrito, b, loTuvieron))).toList();
        grupo(out, bienes.size() > BIENES ? "BIENES · " + FormatUtils.miles(bienes.size()) : "BIENES",
            bienes.stream().limit(BIENES).toList());
        if (bienes.size() > BIENES) out.add(new VerTodos(escrito.trim(), bienes.size()));
        grupo(out, "RESGUARDOS", resguardos.stream()
            .filter(r -> b.en(r.getResguardanteNombre(), r.getNumero(), r.getResguardanteArea()))
            .sorted(Comparator.comparing(r -> !r.isActivo())).limit(OTROS).toList());
        grupo(out, "PRÉSTAMOS", prestamos.stream()
            .filter(p -> b.en(p.getProductoNombre(), p.getNumero(), p.getResponsableNombre(), p.getAreaDestino())).limit(OTROS).toList());
        return out;
    }

    private static void grupo(List<Object> out, String titulo, List<?> suyos) {
        if (suyos.isEmpty()) return;
        out.add(titulo);
        out.addAll(suyos);
    }

    /** The código typed whole first and the bien that had it before; then what the nombre or
     *  código says, and last what only another dato says. */
    private static int orden(Producto p, String escrito, Busqueda b, Set<String> loTuvieron) {
        String clave = ProductoUtils.claveCodigo(escrito);
        if (clave != null && clave.equals(ProductoUtils.claveCodigo(p.getCodigo()))) return 0;
        if (loTuvieron.contains(p.getId())) return 1;
        return b.en(p.getNombre(), p.getCodigo()) ? 2 : 3;
    }

    // ── The window ────────────────────────────────────────────────────────

    public void show(Stage owner) {
        this.owner = owner;
        dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(null);
        dialog.getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
        ButtonBar barra = (ButtonBar) dialog.getDialogPane().lookup(".button-bar");
        barra.setVisible(false);
        barra.setManaged(false);
        barra.setMinHeight(0);      // hidden, it still took its place: a white strip under the list
        barra.setPrefHeight(0);
        dialog.getDialogPane().setPrefWidth(620);
        dialog.getDialogPane().getStyleClass().add("search-palette-pane");
        VBox content = contenido();
        dialog.getDialogPane().setContent(content);
        com.sibim.util.AnimationUtils.springIn(content);
        Platform.runLater(campo::requestFocus);
        dialog.showAndWait();
    }

    VBox contenido() {
        campo.setPromptText("Bien, persona, serie, placas, factura, área, resguardo…");
        campo.getStyleClass().add("search-palette-field");
        FontIcon lupa = new FontIcon("mdi2m-magnify");
        lupa.getStyleClass().add("search-palette-icon");
        HBox arriba = new HBox(8, lupa, campo);
        arriba.setAlignment(Pos.CENTER_LEFT);
        arriba.getStyleClass().add("search-palette-header");
        HBox.setHgrow(campo, Priority.ALWAYS);

        lista.getStyleClass().add("search-palette-list");
        lista.setPrefHeight(440);
        lista.setCellFactory(lv -> new Celda());
        // The group headers are not chosen with the arrows.
        lista.getSelectionModel().selectedIndexProperty().addListener((obs, antes, ahora) -> {
            int i = ahora.intValue();
            if (i < 0 || i >= hallado.size() || !(hallado.get(i) instanceof String)) return;
            boolean sube = antes.intValue() > i && i > 0;
            Platform.runLater(() -> lista.getSelectionModel().select(sube || i + 1 >= hallado.size() ? i - 1 : i + 1));
        });

        Label nada = new Label();
        nada.getStyleClass().add("muted");
        nada.setWrapText(true);
        nada.setAlignment(Pos.CENTER);
        nada.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        nada.setMaxWidth(Double.MAX_VALUE);
        nada.setPadding(new Insets(28, 20, 28, 20));

        Runnable buscar = () -> {
            busqueda = Busqueda.de(campo.getText());
            hallado.setAll(buscar(campo.getText(), navEntries, productos, resguardos, prestamos, antes));
            boolean vacio = hallado.isEmpty();
            nada.setText(cargando.get() ? "Buscando en los bienes…"
                : "Nada coincide con «" + campo.getText().trim() + "».\nSe busca por nombre, número, serie, placas, factura, clave SIACOR, persona o área.");
            nada.setVisible(vacio);
            nada.setManaged(vacio);
            lista.setVisible(!vacio);
            lista.setManaged(!vacio);
            elegirElPrimero();
        };
        buscar.run();
        PauseTransition espera = new PauseTransition(Duration.millis(180));
        espera.setOnFinished(e -> buscar.run());
        campo.textProperty().addListener((obs, a, b) -> espera.playFromStart());
        // What was typed before the data came in is searched again when it does.
        Runnable otraVez = () -> { if (!Busqueda.de(campo.getText()).vacia()) espera.playFromStart(); };
        productos.addListener((ListChangeListener<Producto>) c -> otraVez.run());
        resguardos.addListener((ListChangeListener<Resguardo>) c -> otraVez.run());
        prestamos.addListener((ListChangeListener<Prestamo>) c -> otraVez.run());
        cargando.addListener((o, a, b) -> otraVez.run());

        campo.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case DOWN -> {
                    lista.requestFocus();
                    if (lista.getSelectionModel().getSelectedIndex() < 0) elegirElPrimero();
                    e.consume();
                }
                // Enter before the pause is over answers what is written, not what was found before.
                case ENTER -> {
                    if (espera.getStatus() == javafx.animation.Animation.Status.RUNNING) { espera.stop(); buscar.run(); }
                    abrir(lista.getSelectionModel().getSelectedItem());
                    e.consume();
                }
                case ESCAPE -> { cerrar(); e.consume(); }
                default -> { }
            }
        });
        lista.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case ENTER -> { abrir(lista.getSelectionModel().getSelectedItem()); e.consume(); }
                case ESCAPE -> { cerrar(); e.consume(); }
                case UP -> {
                    int i = lista.getSelectionModel().getSelectedIndex();
                    if (i <= 0 || (i == 1 && hallado.get(0) instanceof String)) { campo.requestFocus(); e.consume(); }
                }
                default -> { }
            }
        });
        return new VBox(0, arriba, new Separator(), lista, nada);
    }

    private void elegirElPrimero() {
        for (int i = 0; i < hallado.size(); i++)
            if (!(hallado.get(i) instanceof String)) { lista.getSelectionModel().select(i); return; }
    }

    private void cerrar() { if (dialog != null) dialog.close(); }

    private void abrir(Object que) {
        if (que == null || que instanceof String) return;
        javafx.scene.Scene escena = owner != null ? owner.getScene() : null;
        cerrar();
        switch (que) {
            case NavEntry ne -> ne.action().run();
            case Producto p -> destinos.bien().accept(p);
            case VerTodos v -> destinos.busqueda().accept(v.busqueda());
            case Area a -> destinos.area().accept(a.nombre());
            // After this window is really gone: opening another while it unwinds freezes the app.
            case Persona per -> Platform.runLater(() -> FichaPersona.abrir(per.nombre(), escena));
            case Resguardo r -> destinos.resguardo().accept(r);
            case Prestamo p -> destinos.prestamo().accept(p);
            default -> { }
        }
    }

    /** One row: its drawing (the photo of a bien) and what it says. One click opens it. */
    private final class Celda extends ListCell<Object> {
        Celda() {
            setOnMouseClicked(e -> {
                if (!isEmpty() && e.getButton() == javafx.scene.input.MouseButton.PRIMARY) abrir(getItem());
            });
        }

        @Override protected void updateItem(Object item, boolean empty) {
            super.updateItem(item, empty);
            getStyleClass().removeAll("palette-group-header-cell", "palette-nav-cell");
            setGraphic(null);
            setText(null);
            if (empty || item == null) return;
            switch (item) {
                case String titulo -> {
                    getStyleClass().add("palette-group-header-cell");
                    setText(titulo);
                }
                case NavEntry ne -> {
                    getStyleClass().add("palette-nav-cell");
                    Label nombre = new Label(ne.label());
                    nombre.getStyleClass().add("palette-item-nombre");
                    HBox.setHgrow(nombre, Priority.ALWAYS);
                    HBox fila = new HBox(10, icono(ne.icon()), nombre);
                    if (ne.shortcut() != null && !ne.shortcut().isBlank()) fila.getChildren().add(meta(ne.shortcut()));
                    fila.setAlignment(Pos.CENTER_LEFT);
                    setGraphic(fila);
                }
                case VerTodos v -> {
                    getStyleClass().add("palette-nav-cell");
                    Label texto = new Label("Ver los " + FormatUtils.miles(v.cuantos()) + " en Bienes");
                    texto.getStyleClass().add("palette-ver-todos");
                    HBox fila = new HBox(10, icono("mdi2a-arrow-right-circle-outline"), texto);
                    fila.setAlignment(Pos.CENTER_LEFT);
                    setGraphic(fila);
                }
                case Producto p -> {
                    String clave = ProductoUtils.claveCodigo(campo.getText());
                    String porQue = clave != null && antes.getOrDefault(clave, Set.of()).contains(p.getId())
                        ? "Antes era el " + clave : busqueda.porQue(p);
                    HBox abajo = new HBox(6, meta(juntos(p.getCodigo(), p.getArea())));
                    if (porQue != null) {
                        Label dato = new Label(porQue);
                        dato.getStyleClass().add("palette-por-que");
                        // It answers the question; if something has to be cut it is the área.
                        dato.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                        dato.setMaxWidth(280);
                        abajo.getChildren().add(0, dato);
                    }
                    abajo.setAlignment(Pos.CENTER_LEFT);
                    setGraphic(fila(ProductosCeldas.foto(p), p.getNombre(), abajo));
                }
                case Persona per -> setGraphic(fila(icono("mdi2a-account-outline"), per.nombre(), meta(per.detalle())));
                case Area a -> setGraphic(fila(icono(ProductosListCells.areaIcon(a.nombre())), a.nombre(),
                    meta(FormatUtils.plural(a.bienes(), "bien", "bienes"))));
                case Resguardo r -> setGraphic(fila(icono("mdi2c-clipboard-account-outline"),
                    r.getResguardanteNombre() != null ? r.getResguardanteNombre() : "—",
                    meta(juntos(r.getNumero(), r.getResguardanteArea(), r.getEstado()))));
                case Prestamo p -> setGraphic(fila(icono("mdi2h-handshake-outline"),
                    p.getProductoNombre() != null ? p.getProductoNombre() : "—",
                    meta(juntos(p.getNumero(), p.getResponsableNombre(), p.getEstado()))));
                default -> { }
            }
        }

        private HBox fila(javafx.scene.Node dibujo, String titulo, javafx.scene.Node abajo) {
            Label nombre = new Label(titulo);
            nombre.getStyleClass().add("palette-item-nombre");
            VBox textos = new VBox(2, nombre, abajo);
            textos.setMinWidth(0);
            HBox.setHgrow(textos, Priority.ALWAYS);
            HBox fila = new HBox(12, dibujo, textos);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("palette-item-box");
            // The whole name in the width of the list: a long one pushed a scroll bar under it.
            fila.prefWidthProperty().bind(lista.widthProperty().subtract(40));
            fila.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            return fila;
        }
    }

    private static FontIcon icono(String cual) {
        FontIcon i = new FontIcon(cual);
        i.getStyleClass().add("palette-nav-icon");
        return i;
    }

    private static Label meta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("palette-item-meta");
        return l;
    }

    private static String juntos(String... datos) {
        return java.util.Arrays.stream(datos).filter(d -> d != null && !d.isBlank()).collect(java.util.stream.Collectors.joining("  ·  "));
    }
}
