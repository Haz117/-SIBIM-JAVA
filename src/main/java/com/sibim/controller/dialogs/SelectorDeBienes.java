package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.service.ReporteService;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.ProductoUtils;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.*;
import java.util.function.Function;

/**
 * The bienes of a préstamo or comodato, picked as in «Elegir bienes» (2-dic-2026): the
 * search finds them by código, nombre, número anterior, serie or resguardante, and a
 * código plus Enter ticks it and leaves the search ready for the next one. Before, a
 * list of names that cut off the código and found nothing by the old number, and one
 * bien at a time. A bien that can't go (already lent, de baja, of the área that
 * receives) says why and can't be ticked.
 */
public final class SelectorDeBienes extends VBox {

    private final List<Producto> bienes;
    private final Set<String> marcados = new LinkedHashSet<>();
    private final TextField buscar = new TextField();
    private final ObservableList<Producto> visibles = FXCollections.observableArrayList();
    private final ListView<Producto> lista = new ListView<>(visibles);
    private final Label resumen = new Label();
    private Function<Producto, String> porQueNo = p -> null;
    private Runnable alCambiar = () -> { };

    /** @param preseleccion ticked from the start (right click in Bienes), may be empty */
    public SelectorDeBienes(List<Producto> bienes, List<Producto> preseleccion) {
        super(6);
        this.bienes = bienes.stream().filter(p -> p.getFechaBaja() == null)
            .sorted(Comparator.comparing(p -> Objects.requireNonNullElse(p.getCodigo(), ""), ReporteService.POR_CODIGO))
            .toList();
        for (Producto p : preseleccion) marcados.add(p.getId());

        buscar.setId("buscarBien");
        buscar.setPromptText("Código, nombre, número anterior, serie o resguardante…");
        buscar.getStyleClass().add("form-input");
        buscar.setAccessibleText("Buscar el bien");
        buscar.textProperty().addListener((o, a, b) -> filtrar());
        // Enter picks while there is text; it never submits the form from here.
        buscar.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.ENTER) return;
            e.consume();
            String q = buscar.getText() == null ? "" : buscar.getText().trim();
            if (q.isEmpty()) return;
            visibles.stream().filter(p -> porQueNo.apply(p) == null).findFirst().ifPresent(p -> {
                marcados.add(p.getId());
                buscar.clear();
                actualizar();
            });
        });

        lista.getStyleClass().addAll("cnt-lista", "rsg-lista");
        lista.setId("listaBienes");
        lista.setCellFactory(lv -> new Celda(lv));
        lista.setPlaceholder(new Label("Ningún bien coincide con lo escrito"));
        lista.setPrefHeight(210);
        lista.setMinHeight(150);
        lista.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() != KeyCode.SPACE) return;
            Producto p = lista.getSelectionModel().getSelectedItem();
            if (p != null) alternar(p);
            e.consume();
        });
        VBox.setVgrow(lista, Priority.ALWAYS);

        resumen.getStyleClass().add("table-count-label");
        resumen.setWrapText(true);
        resumen.setId("resumenBienes");

        getChildren().addAll(buscar, lista, resumen);
        com.sibim.util.ConIconos.campo(buscar, "mdi2m-magnify");
        filtrar();
        actualizar();
    }

    /** Why a bien can't be ticked here, or null when it can; asked again on every change. */
    public void setPorQueNo(Function<Producto, String> porQueNo) {
        this.porQueNo = porQueNo;
        lista.refresh();
        actualizar();
    }

    public void setAlCambiar(Runnable alCambiar) { this.alCambiar = alCambiar; }

    public void setAltoDeLista(double alto) { lista.setPrefHeight(alto); lista.setMinHeight(Math.min(alto, 120)); }

    public TextField campo() { return buscar; }

    /** The bienes ticked, by número. */
    public List<Producto> elegidos() {
        return bienes.stream().filter(p -> marcados.contains(p.getId())).toList();
    }

    /** What stops the ticked ones (the first three), or null when they can all go. */
    public String impedimento() {
        List<String> no = elegidos().stream().map(porQueNo).filter(Objects::nonNull).toList();
        if (no.isEmpty()) return null;
        return String.join("; ", no.subList(0, Math.min(3, no.size())))
            + (no.size() > 3 ? " y " + FormatUtils.plural(no.size() - 3, "más", "más") : "");
    }

    private void alternar(Producto p) {
        if (!marcados.remove(p.getId())) {
            if (porQueNo.apply(p) != null) return;
            marcados.add(p.getId());
        }
        actualizar();
    }

    private void filtrar() {
        String q = buscar.getText();
        if (q == null || q.isBlank()) {
            // The ticked ones first, so they can be seen and unticked.
            List<Producto> orden = new ArrayList<>(elegidos());
            bienes.stream().filter(p -> !marcados.contains(p.getId())).forEach(orden::add);
            visibles.setAll(orden);
        } else {
            visibles.setAll(exactosPrimero(DialogUtil.coincidencias(bienes, SelectorDeBienes::textoDe, q), q));
        }
    }

    /** The bien whose código, número anterior or serie is exactly what was typed goes first:
     *  «STM-02» + Enter ticked TES/16 (STM-028), which came before TES/58 (STM-02) by número. */
    public static List<Producto> exactosPrimero(List<Producto> encontrados, String q) {
        String buscado = ProductoUtils.sinEspacios(q);
        if (buscado.isEmpty()) return encontrados;
        List<Producto> exactos = new ArrayList<>(), demas = new ArrayList<>();
        for (Producto p : encontrados) {
            boolean exacto = buscado.equals(ProductoUtils.sinEspacios(p.getCodigo()))
                || buscado.equals(ProductoUtils.sinEspacios(ProductoUtils.inventarioAnterior(p)))
                || buscado.equals(ProductoUtils.sinEspacios(p.getNumeroSerie()));
            (exacto ? exactos : demas).add(p);
        }
        if (exactos.isEmpty()) return encontrados;
        exactos.addAll(demas);
        return exactos;
    }

    static String textoDe(Producto p) {
        return Objects.requireNonNullElse(p.getCodigo(), "") + " " + Objects.requireNonNullElse(p.getNombre(), "") + " "
            + Objects.requireNonNullElse(p.getNumeroSerie(), "") + " " + Objects.requireNonNullElse(p.getResguardante(), "")
            + " " + Objects.requireNonNullElse(ProductoUtils.inventarioAnterior(p), "")
            + " " + Objects.requireNonNullElse(p.getArea(), "");
    }

    private void actualizar() {
        List<Producto> el = elegidos();
        int n = el.size();
        resumen.getStyleClass().remove("trf-seleccion-activa");
        if (n > 0) resumen.getStyleClass().add("trf-seleccion-activa");
        if (n == 0) resumen.setText("Escribe un código y pulsa Enter, o haz clic en los bienes");
        else resumen.setText(FormatUtils.plural(n, "bien elegido", "bienes elegidos") + ": "
            + String.join(", ", el.stream().limit(6).map(p -> Objects.requireNonNullElse(p.getCodigo(), p.getNombre())).toList())
            + (n > 6 ? "…" : "") + (n > 1 ? " · un folio para cada uno" : ""));
        lista.refresh();
        alCambiar.run();
    }

    private static boolean dentroDe(Object objetivo, Node nodo) {
        for (Node n = objetivo instanceof Node o ? o : null; n != null; n = n.getParent())
            if (n == nodo) return true;
        return false;
    }

    private final class Celda extends ListCell<Producto> {
        private final CheckBox casilla = new CheckBox();
        private final Label codigo = new Label();
        private final Label nombre = new Label();
        private final Label detalle = new Label();
        private final HBox fila;

        Celda(ListView<Producto> lv) {
            codigo.getStyleClass().add("trf-codigo");
            codigo.setMinWidth(Region.USE_PREF_SIZE);
            nombre.getStyleClass().add("org-child-label");
            nombre.setTextOverrun(OverrunStyle.ELLIPSIS);
            nombre.setMinWidth(0);
            HBox linea = new HBox(8, codigo, nombre);
            linea.setAlignment(Pos.CENTER_LEFT);
            detalle.setTextOverrun(OverrunStyle.ELLIPSIS);
            detalle.setMinWidth(0);
            VBox textos = new VBox(2, linea, detalle);
            textos.setMinWidth(0);
            textos.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(textos, Priority.ALWAYS);
            fila = new HBox(10, casilla, textos);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("cnt-fila");
            fila.maxWidthProperty().bind(lv.widthProperty().subtract(30));
            fila.setMinWidth(0);
            casilla.setOnAction(e -> { if (getItem() != null) alternar(getItem()); });
            fila.setOnMouseClicked(e -> { if (getItem() != null && !dentroDe(e.getTarget(), casilla)) alternar(getItem()); });
        }

        @Override protected void updateItem(Producto p, boolean empty) {
            super.updateItem(p, empty);
            setText(null);
            if (empty || p == null) { setGraphic(null); return; }
            codigo.setText(p.getCodigo());
            nombre.setText(p.getNombre());
            nombre.setTooltip(new Tooltip(p.getNombre()));
            boolean marcado = marcados.contains(p.getId());
            String no = porQueNo.apply(p);
            detalle.getStyleClass().removeAll("org-table-sub", "field-error-label");
            if (no != null) {
                // «TES/58 ya es de …» without the código, which the row already shows
                String sinCodigo = p.getCodigo() != null && no.startsWith(p.getCodigo() + " ")
                    ? no.substring(p.getCodigo().length() + 1) : no;
                detalle.setText("No se puede: " + sinCodigo);
                detalle.getStyleClass().add("field-error-label");
            } else {
                String anterior = ProductoUtils.inventarioAnterior(p);
                String serie = p.getNumeroSerie() != null && !p.getNumeroSerie().isBlank() ? " · Serie: " + p.getNumeroSerie() : "";
                detalle.setText((p.getResguardante() != null && !p.getResguardante().isBlank() ? p.getResguardante() : "Sin resguardante")
                    + (p.getArea() != null ? " · " + p.getArea() : "") + (anterior != null ? " · Anterior: " + anterior : "") + serie);
                detalle.getStyleClass().add("org-table-sub");
            }
            casilla.setSelected(marcado);
            casilla.setDisable(no != null && !marcado);
            casilla.setAccessibleText(p.getCodigo() + " " + Objects.requireNonNullElse(p.getNombre(), ""));
            fila.setOpacity(no != null && !marcado ? 0.7 : 1);
            fila.getStyleClass().remove("rsg-fila-sel");
            if (marcado) fila.getStyleClass().add("rsg-fila-sel");
            setGraphic(fila);
        }
    }
}
