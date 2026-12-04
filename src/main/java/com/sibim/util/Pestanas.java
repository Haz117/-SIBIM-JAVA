package com.sibim.util;

import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The tabs over a table, each with its drawing, its name and how many it has (Bienes «A»,
 * 4-dic-2026, and then every list): «Todos 2,981 · Sin foto 267 · …». One is always chosen —
 * clicking the one already chosen does not leave none — and a tab whose number can't be known
 * (null) goes away. {@code K} names each tab; the first one may be null («Todos»).
 */
public final class Pestanas<K> {

    /** How a tab's drawing is colored while not chosen: guinda, amber (needs attention) or gray (done). */
    public enum Tono { NORMAL, AVISO, GRIS }

    private final HBox caja;
    private final ToggleGroup grupo = new ToggleGroup();
    private final Map<K, ToggleButton> pestanaDe = new LinkedHashMap<>();
    private final Map<ToggleButton, Label> numeroDe = new LinkedHashMap<>();
    private Consumer<K> alCambiar = k -> {};
    private K elegida;
    private boolean poniendo;

    /** @param caja where the tabs go (an HBox of the FXML, over the table) */
    public Pestanas(HBox caja) {
        this.caja = caja;
        caja.getStyleClass().add("pestanas");
        caja.setAlignment(Pos.CENTER_LEFT);
        if (caja.getSpacing() == 0) caja.setSpacing(8);
        grupo.selectedToggleProperty().addListener((o, antes, ahora) -> {
            if (ahora == null) { if (antes != null) antes.setSelected(true); return; }
            @SuppressWarnings("unchecked") K que = (K) ahora.getUserData();
            if (java.util.Objects.equals(que, elegida)) return;
            elegida = que;
            if (!poniendo) alCambiar.accept(que);
        });
    }

    public Pestanas<K> agregar(K que, String icono, String nombre, String ayuda, Tono tono) {
        FontIcon dibujo = new FontIcon(icono);
        dibujo.getStyleClass().add("pestana-icono");
        Label texto = new Label(nombre);
        texto.getStyleClass().add("pestana-nombre");
        Label numero = new Label();
        numero.getStyleClass().add("pestana-numero");
        numero.setMinWidth(Region.USE_PREF_SIZE);
        HBox contenido = new HBox(7, dibujo, texto, numero);
        contenido.setAlignment(Pos.CENTER_LEFT);
        ToggleButton t = new ToggleButton(nombre, contenido);
        t.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        t.setMnemonicParsing(false);
        t.setUserData(que);
        t.setToggleGroup(grupo);
        t.getStyleClass().add("pestana");
        if (tono == Tono.AVISO) t.getStyleClass().add("pestana-aviso");
        if (tono == Tono.GRIS) t.getStyleClass().add("pestana-gris");
        t.setMinWidth(Region.USE_PREF_SIZE);
        t.setFocusTraversable(true);
        if (ayuda != null) {
            Tooltip tip = new Tooltip(ayuda);
            tip.setWrapText(true);
            tip.setMaxWidth(280);
            t.setTooltip(tip);
        }
        t.setAccessibleText(nombre);
        pestanaDe.put(que, t);
        numeroDe.put(t, numero);
        caja.getChildren().add(t);
        if (pestanaDe.size() == 1) elegir(que);
        return this;
    }

    /** What to do when another tab is chosen (not when {@link #elegir} is called). */
    public void alCambiar(Consumer<K> c) { alCambiar = c == null ? k -> {} : c; }

    public K elegida() { return elegida; }

    /** Chooses a tab without telling {@link #alCambiar}. */
    public void elegir(K que) {
        ToggleButton t = pestanaDe.get(que);
        if (t == null) return;
        poniendo = true;
        try { t.setSelected(true); elegida = que; }
        finally { poniendo = false; }
    }

    /** The number of a tab, with its thousands; null hides it (and goes back to the first one if it was chosen). */
    public void numero(K que, Integer n) {
        ToggleButton t = pestanaDe.get(que);
        if (t == null) return;
        boolean se = n != null;
        t.setVisible(se);
        t.setManaged(se);
        String texto = se ? FormatUtils.miles(n) : "";
        numeroDe.get(t).setText(texto);
        t.setAccessibleText(t.getText() + (se ? ": " + texto : ""));
        if (!se && t.isSelected() && !pestanaDe.isEmpty()) {
            K primera = pestanaDe.keySet().iterator().next();
            if (!java.util.Objects.equals(primera, que)) {
                pestanaDe.get(primera).setSelected(true);
            }
        }
    }

    public ToggleButton pestana(K que) { return pestanaDe.get(que); }

    public HBox caja() { return caja; }
}
