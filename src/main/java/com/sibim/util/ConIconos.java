package com.sibim.util;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Locale;

/**
 * The drawings that Bienes «A» brought to every screen (4-dic-2026: «fácil de ver, de entender
 * y con íconos»): one inside each filter, one before each column title, one in each pill of
 * estado. The same Material Design Icons as the rest of SIBIM and one guinda.
 */
public final class ConIconos {

    private ConIconos() {}

    /** A drawing before the title of a column, in the pink of the titles. */
    public static void titulo(TableColumn<?, ?> col, String icono) {
        if (col == null) return;
        FontIcon f = new FontIcon(icono);
        f.getStyleClass().add("col-titulo-icono");
        col.setGraphic(f);
    }

    /**
     * A drawing inside a filter, at its left; the text starts after it. A search field that is
     * already in a StackPane (with its ✕) gets it there; any other field is put in one, in the
     * same place, keeping how it grows.
     */
    public static void campo(Control campo, String icono) {
        if (campo == null || campo.getStyleClass().contains("campo-con-icono")) return;
        campo.getStyleClass().add("campo-con-icono");
        FontIcon f = new FontIcon(icono);
        f.getStyleClass().add("campo-icono");
        f.setMouseTransparent(true);
        StackPane.setAlignment(f, Pos.CENTER_LEFT);
        StackPane.setMargin(f, new Insets(0, 0, 0, esBusqueda(campo) ? 13 : 11));
        Parent padre = campo.getParent();
        if (padre instanceof StackPane s) {
            s.getChildren().add(s.getChildren().indexOf(campo) + 1, f);
            return;
        }
        if (!(padre instanceof Pane p)) return;
        int i = p.getChildren().indexOf(campo);
        // As wide as the field may be, not wider: a box grows without end by itself, and a list
        // would have stretched with it.
        StackPane s = new StackPane() {
            @Override protected double computeMaxWidth(double alto) { return campo.maxWidth(alto); }
        };
        s.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(s, HBox.getHgrow(campo));
        HBox.setMargin(s, HBox.getMargin(campo));
        FlowPane.setMargin(s, FlowPane.getMargin(campo));
        s.visibleProperty().bind(campo.visibleProperty());
        s.managedProperty().bind(campo.managedProperty());
        p.getChildren().set(i, s);
        s.getChildren().addAll(campo, f);
    }

    private static boolean esBusqueda(Control c) {
        return c.getStyleClass().contains("search-field");
    }

    /** The drawing of a pill of estado, before its word; its color comes from the pill. */
    public static void pastilla(Label pastilla, String icono) {
        if (pastilla == null) return;
        if (icono == null) {
            pastilla.setGraphic(null);
            pastilla.getStyleClass().remove("con-icono");
            return;
        }
        FontIcon f = pastilla.getGraphic() instanceof FontIcon g ? g : new FontIcon();
        f.setIconLiteral(icono);
        if (!f.getStyleClass().contains("pastilla-icono")) f.getStyleClass().add("pastilla-icono");
        pastilla.setGraphic(f);
        if (!pastilla.getStyleClass().contains("con-icono")) pastilla.getStyleClass().add("con-icono");
    }

    public static FontIcon icono(String literal, String clase) {
        FontIcon f = new FontIcon(literal);
        if (clase != null) f.getStyleClass().add(clase);
        return f;
    }

    /** «#9F2241» with its transparency, for CSS: «#9F2241» plus «14» was only good for six digits. */
    public static String rgba(String hex, double alfa) {
        Color c = color(hex);
        return String.format(Locale.ROOT, "rgba(%d,%d,%d,%.3f)",
            (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255), alfa);
    }

    /** A categoría's color, or slate gray when it has none or it is not a color. */
    public static Color color(String hex) {
        try { return Color.web(hex); }
        catch (IllegalArgumentException | NullPointerException e) { return Color.web(SIN_COLOR); }
    }

    public static final String SIN_COLOR = "#64748B";

    /**
     * The 32 px square at the left of a row: the icon of the bien's categoría in its color (as
     * in Categorías and Bienes), another drawing in guinda, or a person's initials in a pink
     * circle.
     */
    public static final class Chip extends StackPane {
        private final FontIcon dibujo = new FontIcon();
        private final Label letras = new Label();

        public Chip() {
            getStyleClass().add("dl-chip");
            setMinSize(32, 32);
            setMaxSize(32, 32);
            dibujo.getStyleClass().add("dl-chip-icono");
            letras.getStyleClass().add("dl-iniciales-texto");
            getChildren().setAll(dibujo);
        }

        /** The categoría's icon, in its color ({@code hex} null: gray). */
        public Chip categoria(String nombre, String hex) {
            return icono(CategoriaIcons.literalFor(nombre), hex == null ? SIN_COLOR : hex);
        }

        /** Any drawing; {@code hex} null leaves it in the guinda of the CSS. */
        public Chip icono(String literal, String hex) {
            getStyleClass().setAll("dl-chip");
            try { dibujo.setIconLiteral(literal); }
            catch (IllegalArgumentException e) { dibujo.setIconLiteral(CategoriaIcons.literalFor(null)); }
            getChildren().setAll(dibujo);
            // Its color as a looked-up color of the square (-chip-color), which the drawing's CSS
            // reads: an inline -fx-icon-color on the drawing left an empty box in its place, and
            // setIconColor lost to the theme's own color for every icon.
            if (hex != null) {
                setStyle("-fx-background-color: " + rgba(hex, 0.13) + "; -chip-color: "
                    + AppColors.legibleSobreTinte(hex.matches("#[0-9A-Fa-f]{6}") ? hex : SIN_COLOR, 0.13,
                        AppColors.CONTRASTE_ICONO) + ";");
                dibujo.getStyleClass().setAll("ikonli-font-icon", "dl-chip-icono-color");
            } else {
                setStyle(null);
                dibujo.getStyleClass().setAll("ikonli-font-icon", "dl-chip-icono");
            }
            return this;
        }

        /** «JI» for «JUANA ISABEL FICTICIA» in a pink circle; amber when {@code tarde}. */
        public Chip iniciales(String nombre, boolean tarde) {
            return letras(ConIconos.iniciales(nombre), tarde);
        }

        /** The letters as they are, already taken from the name. */
        public Chip letras(String letrasYa, boolean tarde) {
            letras.setText(letrasYa);
            getChildren().setAll(letras);
            getStyleClass().setAll("dl-chip", "dl-iniciales");
            if (tarde) getStyleClass().add("dl-iniciales-tarde");
            setStyle(null);
            return this;
        }
    }

    /** «JI» for «JUANA ISABEL FICTICIA»: the first letter of the first two words that start with one. */
    public static String iniciales(String nombre) {
        if (nombre == null) return "";
        StringBuilder s = new StringBuilder();
        for (String w : nombre.trim().split("\\s+")) {
            if (w.isEmpty() || !Character.isLetter(w.charAt(0))) continue;
            s.append(Character.toUpperCase(w.charAt(0)));
            if (s.length() == 2) break;
        }
        return s.toString();
    }
}
