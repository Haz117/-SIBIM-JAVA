package com.sibim.util;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.function.Function;

/**
 * A cell of two lines, as Resguardos and Movimientos (3-dic-2026, «A» of Préstamos, Comodatos,
 * Entrega-recepción and Depreciación): what matters on top, below in small gray what tells it
 * apart («de Recursos Materiales», «faltan 12 días», «Cómputo · Dirección de Cultura»). A
 * número in guinda may go first in the second line, and a drawing at the left. Each line cut
 * with «…»; the whole text on hover. Before, one line a row cut the bien, the áreas and the
 * person at 1366 px («ANA EJEMPLO · COOR…»).
 *
 * <p>4-dic-2026, with the icons of Bienes «A» in every list: the drawing at the left may be the
 * icon of the bien's categoría in its color ({@link Lineas#conCategoria}) or a person's
 * initials in a pink circle ({@link Lineas#conIniciales}), and each line may start with a
 * small drawing of its own (the building of an área, the calendar of a date).
 */
public final class CeldaDosLineas {

    private CeldaDosLineas() {}

    /** What one row shows. {@code codigo}, {@code icono} and the rest may be null; {@code marca}
     *  is a style class for the second line ({@link #TARDE}, {@link #GRIS}). */
    public record Lineas(String arriba, String codigo, String abajo, String marca, String icono,
                         String color, String iniciales, String iconoArriba, String iconoAbajo, String queEs) {
        public Lineas(String arriba, String codigo, String abajo, String marca, String icono) {
            this(arriba, codigo, abajo, marca, icono, null, null, null, null, null);
        }
        public static Lineas de(String arriba, String abajo) { return new Lineas(arriba, null, abajo, null, null); }
        public static Lineas conCodigo(String arriba, String codigo, String abajo) {
            return new Lineas(arriba, codigo, abajo, null, null);
        }
        public Lineas marcada(String clase) {
            return new Lineas(arriba, codigo, abajo, clase, icono, color, iniciales, iconoArriba, iconoAbajo, queEs);
        }
        public Lineas conIcono(String literal) {
            return new Lineas(arriba, codigo, abajo, marca, literal, color, iniciales, iconoArriba, iconoAbajo, queEs);
        }
        /** The drawing at the left in a color of its own: a categoría's icon in the categoría's color. */
        public Lineas conColor(String hex) {
            return new Lineas(arriba, codigo, abajo, marca, icono, hex, iniciales, iconoArriba, iconoAbajo, queEs);
        }
        /** The icon and the color of the categoría {@code nombre} (as in Categorías and Bienes);
         *  its name on hover over the drawing. */
        public Lineas conCategoria(String nombre, String hex) {
            Lineas l = conIcono(CategoriaIcons.literalFor(nombre)).conColor(hex);
            return new Lineas(l.arriba, l.codigo, l.abajo, l.marca, l.icono, l.color, l.iniciales,
                l.iconoArriba, l.iconoAbajo, nombre == null || nombre.isBlank() ? "Sin categoría" : nombre.trim());
        }
        /** The person's initials in a pink circle, in place of a drawing. */
        public Lineas conIniciales(String nombre) {
            String i = ConIconos.iniciales(nombre);
            return new Lineas(arriba, codigo, abajo, marca, icono, color, i.isEmpty() ? null : i, iconoArriba, iconoAbajo, queEs);
        }
        public Lineas conIconoArriba(String literal) {
            return new Lineas(arriba, codigo, abajo, marca, icono, color, iniciales, literal, iconoAbajo, queEs);
        }
        public Lineas conIconoAbajo(String literal) {
            return new Lineas(arriba, codigo, abajo, marca, icono, color, iniciales, iconoArriba, literal, queEs);
        }

        /** On hover and for a screen reader: both lines as one. */
        public String completo() {
            String dos = String.join(" · ", java.util.stream.Stream.of(codigo, abajo)
                .filter(s -> s != null && !s.isBlank()).toList());
            return limpio(arriba) + (dos.isBlank() ? "" : "\n" + dos);
        }
    }

    /** Late: the second line in amber and bold («venció ayer»). */
    public static final String TARDE = "dl-tarde";
    /** Done with: the second line lighter («cumplida en feb 2024»). */
    public static final String GRIS = "dl-gris";

    /** @param fuerte the first line in bold (the bien, the person) */
    public static <S, T> void instalar(TableColumn<S, T> col, Function<S, Lineas> lineas, boolean fuerte) {
        instalar(col, lineas, fuerte, false);
    }

    /** @param derecha both lines to the right (amounts, so the pesos line up), and the title */
    public static <S, T> void instalar(TableColumn<S, T> col, Function<S, Lineas> lineas,
                                       boolean fuerte, boolean derecha) {
        if (col == null) return;
        if (derecha && !col.getStyleClass().contains("col-derecha")) col.getStyleClass().add("col-derecha");
        col.setCellFactory(c -> new TableCell<S, T>() {
            private final FontIcon dibujoArriba = new FontIcon();
            private final Label arriba = new Label();
            private final HBox linea1 = new HBox(5, dibujoArriba, arriba);
            private final FontIcon dibujoAbajo = new FontIcon();
            private final Label codigo = new Label();
            private final Label abajo = new Label();
            private final HBox linea2 = new HBox(4, dibujoAbajo, codigo, abajo);
            private final VBox caja = new VBox(1, linea1, linea2);
            private final ConIconos.Chip chip = new ConIconos.Chip();
            private final Tooltip tipChip = new Tooltip();
            private final HBox conChip = new HBox(10, chip, caja);
            private final Tooltip tip = new Tooltip();
            {
                arriba.getStyleClass().add(fuerte ? "dl-fuerte" : "dl-arriba");
                codigo.getStyleClass().add("dl-codigo");
                codigo.setMinWidth(Region.USE_PREF_SIZE);   // the número is never what gets cut
                for (Label l : new Label[]{arriba, abajo}) {
                    l.setMinWidth(0);
                    l.setTextOverrun(OverrunStyle.ELLIPSIS);
                }
                dibujoArriba.getStyleClass().add("dl-icono-arriba");
                dibujoAbajo.getStyleClass().add("dl-icono-abajo");
                Pos lado = derecha ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT;
                linea1.setAlignment(lado);
                linea1.setMinWidth(0);
                linea2.setAlignment(lado);
                linea2.setMinWidth(0);
                caja.setAlignment(lado);
                caja.setMinWidth(0);
                conChip.setAlignment(Pos.CENTER_LEFT);
                conChip.setMinWidth(0);
                tip.setWrapText(true);
                tip.setMaxWidth(420);
                setAlignment(lado);
            }

            private void dibujoDe(FontIcon f, String literal) {
                boolean hay = literal != null;
                if (hay) f.setIconLiteral(literal);
                f.setVisible(hay);
                f.setManaged(hay);
            }

            @Override protected void updateItem(T valor, boolean empty) {
                super.updateItem(valor, empty);
                setText(null);
                S fila = empty || getTableRow() == null ? null : getTableRow().getItem();
                Lineas l = fila == null ? null : lineas.apply(fila);
                if (l == null) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                arriba.setText(texto(l.arriba()));
                dibujoDe(dibujoArriba, l.iconoArriba());
                boolean hayCodigo = l.codigo() != null && !l.codigo().isBlank();
                codigo.setText(hayCodigo ? l.codigo().trim() : "");
                codigo.setVisible(hayCodigo);
                codigo.setManaged(hayCodigo);
                boolean hayTexto = l.abajo() != null && !l.abajo().isBlank();
                boolean hayAbajo = hayCodigo || hayTexto;
                abajo.setText(hayTexto ? (hayCodigo ? "· " : "") + l.abajo().trim() : "");
                abajo.getStyleClass().setAll("label", "dl-abajo");
                if (l.marca() != null) abajo.getStyleClass().add(l.marca());
                dibujoDe(dibujoAbajo, hayAbajo ? l.iconoAbajo() : null);
                dibujoAbajo.getStyleClass().setAll("ikonli-font-icon", "dl-icono-abajo");
                if (l.marca() != null) dibujoAbajo.getStyleClass().add(l.marca());
                // One line alone (a folio without a date) sits in the middle, not at the top.
                linea2.setVisible(hayAbajo);
                linea2.setManaged(hayAbajo);
                tip.setText(l.completo());
                setTooltip(tip);
                setAccessibleText(l.completo().replace('\n', ','));
                if (l.icono() == null && l.iniciales() == null) { setGraphic(caja); return; }
                if (l.iniciales() != null) chip.letras(l.iniciales(), TARDE.equals(l.marca()));
                else chip.icono(l.icono(), l.color());
                tipChip.setText(l.queEs());
                Tooltip.install(chip, l.queEs() == null ? null : tipChip);
                if (caja.getParent() != conChip) conChip.getChildren().setAll(chip, caja);
                setGraphic(conChip);
            }
        });
    }

    private static String texto(String s) { return s == null || s.isBlank() ? "—" : s.trim(); }

    private static String limpio(String s) { return s == null ? "" : s.trim(); }
}
