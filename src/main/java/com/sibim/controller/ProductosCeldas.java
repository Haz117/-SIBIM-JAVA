package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.util.AppColors;
import com.sibim.util.CategoriaCorta;
import com.sibim.util.CategoriaIcons;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import org.kordamp.ikonli.javafx.FontIcon;
import org.slf4j.Logger;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The cells of Bienes (4-dic-2026, «A»: «fácil de ver, de entender y con íconos»). The bien
 * with its photo and, in its corner, the icon of its categoría in its color; the categoría as
 * a pill with that icon; who holds it with their initials in a circle and the building of
 * their área; the costo to the right; the estado físico with a drawing and its word. The
 * colors and icons are those of Categorías. Only {@link #foto} is for other screens.
 */
public final class ProductosCeldas {

    private ProductosCeldas() {}

    /** The photo of a bien as Bienes shows it (a click enlarges it), for the lists of the
     *  windows; the thumbnails are the same ones, so what Bienes already brought isn't asked
     *  for again. */
    public static javafx.scene.Node foto(Producto p) {
        Foto f = new Foto(ProductosController.THUMBNAIL_CACHE, org.slf4j.LoggerFactory.getLogger(ProductosCeldas.class));
        f.mostrar(p, FOTO);
        // A click on it is for the photo, not for the row it is in.
        f.setOnMouseClicked(javafx.scene.input.MouseEvent::consume);
        return f;
    }

    /** A categoría without a color of its own. */
    static final String SIN_COLOR = "#64748B";
    /** The side of the photo; with «Filas: Comp.» a smaller one, so the rows stay low. */
    private static final double FOTO = 44, FOTO_COMPACTA = 34;
    /** The table's cell padding (CSS .bienes-tabla .table-cell, 14 a side). */
    private static final double RELLENO = 28;

    // ── Bien: photo, name, número · marca · modelo · serie ─────────────────────────────────

    /** @param conPiezas the pieces of a lot under its name: when there is no Costo column, where they go
     *  @param conSiacor whether its clave SIACOR goes after the número (the list is of those that have it) */
    static void bien(TableColumn<Producto, String> col, Map<String, Image> cache, Logger log, boolean conPiezas,
                     java.util.function.BooleanSupplier conSiacor) {
        col.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        col.setCellFactory(c -> new TableCell<>() {
            private final Foto foto = new Foto(cache, log);
            private final Label nombre = new Label();
            private final FontIcon barras = new FontIcon("mdi2b-barcode");
            private final Label codigo = new Label();
            private final Label detalle = new Label();
            private final HBox linea2 = new HBox(5, barras, codigo, detalle);
            private final VBox textos = new VBox(2, nombre, linea2);
            private final HBox caja = new HBox(12, foto, textos);
            private final Tooltip tip = new Tooltip();
            {
                nombre.getStyleClass().add("bien-celda-nombre");
                barras.getStyleClass().add("bien-celda-barras");
                codigo.getStyleClass().add("dl-codigo");
                codigo.setMinWidth(Region.USE_PREF_SIZE);   // the número is never what gets cut
                detalle.getStyleClass().add("dl-abajo");
                for (Label l : new Label[]{nombre, detalle}) {
                    l.setMinWidth(0);
                    l.setTextOverrun(OverrunStyle.ELLIPSIS);
                }
                linea2.setAlignment(Pos.CENTER_LEFT);
                linea2.setMinWidth(0);
                textos.setAlignment(Pos.CENTER_LEFT);
                textos.setMinWidth(0);
                caja.setAlignment(Pos.CENTER_LEFT);
                caja.setMinWidth(0);
                caja.maxWidthProperty().bind(widthProperty().subtract(RELLENO));
                tip.setWrapText(true);
                tip.setMaxWidth(340);
                setText(null);
            }
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                Producto p = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (p == null) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                foto.mostrar(p, filasCompactas() ? FOTO_COMPACTA : FOTO);
                String n = p.getNombre() == null || p.getNombre().isBlank() ? "—" : p.getNombre().trim();
                nombre.setText(n);
                boolean hayCodigo = p.getCodigo() != null && !p.getCodigo().isBlank();
                codigo.setText(hayCodigo ? p.getCodigo().trim() : "");
                for (javafx.scene.Node x : new javafx.scene.Node[]{barras, codigo}) { x.setVisible(hayCodigo); x.setManaged(hayCodigo); }
                String d = detalle(p, conPiezas);
                if (conSiacor.getAsBoolean() && p.getClaveSiacor() != null && !p.getClaveSiacor().isBlank())
                    d = "SIACOR " + com.sibim.util.ClavesSiacor.resumen(p.getClaveSiacor()) + (d.isEmpty() ? "" : " · " + d);
                detalle.setText(d.isEmpty() ? "" : (hayCodigo ? "· " : "") + d);
                boolean dos = hayCodigo || !d.isEmpty();
                linea2.setVisible(dos);
                linea2.setManaged(dos);
                StringBuilder t = new StringBuilder(n);
                if (hayCodigo) t.append("\nNúmero: ").append(p.getCodigo().trim());
                if (!d.isEmpty()) t.append("\n").append(d);
                if (p.getCreadoEn() != null)
                    t.append("\nRegistrado el ").append(p.getCreadoEn().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
                tip.setText(t.toString());
                setTooltip(tip);
                setAccessibleText(t.toString().replace('\n', ','));
                setGraphic(caja);
            }
        });
    }

    /** What goes after the número: marca · modelo · serie, and the pieces of a lot first when asked. */
    static String detalle(Producto p, boolean conPiezas) {
        String d = ProductosColumnSetup.detalle(p);
        if (conPiezas || p == null || p.getStockActual() <= 1) return d;
        String piezas = FormatUtils.plural(p.getStockActual(), "pieza", "piezas");
        return d.startsWith(piezas) ? d.substring(piezas.length()).replaceFirst("^ · ", "") : d;
    }

    private static boolean filasCompactas() {
        return java.util.prefs.Preferences.userRoot().node("sibim/ui/density").getInt("index", 1) == 0;
    }

    /** The photo, square and with round corners, with the badge of its categoría in a corner
     *  (it sticks out 5 px into the cell's padding, so the row is not taller for it); without a
     *  photo, a dashed square that says so. A click on the photo enlarges it. */
    static final class Foto extends Pane {
        private static final double INSIGNIA = 21;
        private final Map<String, Image> cache;
        private final Logger log;
        private final ImageView iv = new ImageView();
        private final Rectangle recorte = new Rectangle();
        private final FontIcon sinFoto = new FontIcon("mdi2i-image-off-outline");
        private final StackPane marco = new StackPane(sinFoto, iv);
        private final FontIcon icono = new FontIcon();
        private final StackPane insignia = new StackPane(icono);
        private final Tooltip tipFoto = new Tooltip(), tipCategoria = new Tooltip();
        private double lado = FOTO;
        private Producto bien;

        Foto(Map<String, Image> cache, Logger log) {
            this.cache = cache;
            this.log = log;
            getStyleClass().add("bien-foto");
            marco.getStyleClass().add("bien-foto-marco");
            sinFoto.getStyleClass().add("bien-foto-sin");
            insignia.getStyleClass().add("bien-insignia");
            icono.getStyleClass().add("bien-insignia-icono");
            iv.setClip(recorte);
            recorte.setArcWidth(18);
            recorte.setArcHeight(18);
            insignia.setMinSize(INSIGNIA, INSIGNIA);
            insignia.setMaxSize(INSIGNIA, INSIGNIA);
            getChildren().addAll(marco, insignia);
            Tooltip.install(marco, tipFoto);
            Tooltip.install(insignia, tipCategoria);
            marco.setOnMouseClicked(e -> {
                if (bien == null || !iv.isVisible()) return;
                DialogUtil.showPhotoViewer(bien.getFotoUrl(), bien.getNombre());
            });
            tamano(FOTO);
        }

        private void tamano(double l) {
            lado = l;
            setMinSize(l, l);
            setPrefSize(l, l);
            setMaxSize(l, l);
            marco.setMinSize(l, l);
            marco.setPrefSize(l, l);
            marco.setMaxSize(l, l);
            iv.setFitWidth(l);
            iv.setFitHeight(l);
            recorte.setWidth(l);
            recorte.setHeight(l);
            sinFoto.setIconSize(l > 40 ? 20 : 16);
            icono.setIconSize(l > 40 ? 11 : 10);
        }

        void mostrar(Producto p, double l) {
            bien = p;
            if (l != lado) tamano(l);
            String hex = p.getCategoriaColor() != null && !p.getCategoriaColor().isBlank() ? p.getCategoriaColor() : SIN_COLOR;
            String cat = p.getCategoriaNombre();
            icono.setIconLiteral(cat == null || cat.isBlank() ? CategoriaIcons.DEFAULT : CategoriaIcons.literalFor(cat));
            insignia.setStyle("-fx-background-color: " + AppColors.legibleSobreBlanco(hex) + ";");
            boolean conCategoria = cat != null && !cat.isBlank();
            insignia.setVisible(conCategoria);
            tipCategoria.setText(conCategoria ? cat : "");
            Image img = imagen(p.getFotoUrl());
            boolean hay = img != null;
            iv.setImage(img);
            iv.setVisible(hay);
            sinFoto.setVisible(!hay);
            marco.getStyleClass().remove("bien-foto-sin-marco");
            marco.getStyleClass().remove("bien-foto-clic");
            marco.getStyleClass().add(hay ? "bien-foto-clic" : "bien-foto-sin-marco");
            tipFoto.setText(hay ? "Foto — clic para ampliar" : "Sin foto");
            if (hay) cubrir(img);
        }

        /** Its thumbnail, twice the size shown so it is sharp at 150 %; null without a photo. */
        private Image imagen(String url) {
            if (url == null || url.isBlank()) return null;
            try {
                Image cached = cache.get(url);
                if (cached == null || cached.isError()) {
                    boolean remota = url.startsWith("http://") || url.startsWith("https://");
                    cached = new Image(com.sibim.util.ImageUtils.uri(url), FOTO * 2, FOTO * 2, true, true, remota);
                    if (cached.isError()) return null;
                    cache.put(url, cached);
                }
                return cached;
            } catch (Exception ex) {
                log.warn("No se pudo cargar la miniatura: {}", url, ex);
                return null;
            }
        }

        /** The middle square of the photo, as a «cover»: a long photo neither squashed nor in a band. */
        private void cubrir(Image img) {
            Runnable recortar = () -> {
                if (iv.getImage() != img || img.isError() || img.getWidth() <= 0) return;
                double w = img.getWidth(), h = img.getHeight(), s = Math.min(w, h);
                iv.setViewport(new Rectangle2D((w - s) / 2, (h - s) / 2, s, s));
            };
            iv.setViewport(null);
            iv.setPreserveRatio(false);
            if (img.getProgress() >= 1) recortar.run();
            else img.progressProperty().addListener((o, a, b) -> { if (b.doubleValue() >= 1) recortar.run(); });
        }

        @Override protected void layoutChildren() {
            marco.resizeRelocate(0, 0, lado, lado);
            insignia.resizeRelocate(lado - INSIGNIA + 5, lado - INSIGNIA + 5, INSIGNIA, INSIGNIA);
        }
    }

    // ── Categoría: a pill with its icon in its color ───────────────────────────────────────

    static void categoria(TableColumn<Producto, String> col) {
        col.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getCategoriaNombre() != null ? c.getValue().getCategoriaNombre() : ""));
        col.setCellFactory(c -> new TableCell<>() {
            private final FontIcon icono = new FontIcon();
            private final StackPane bola = new StackPane(icono);
            private final Label nombre = new Label();
            private final HBox pildora = new HBox(7, bola, nombre);
            private final Tooltip tip = new Tooltip();
            {
                pildora.getStyleClass().add("bien-cat");
                bola.getStyleClass().add("bien-cat-bola");
                bola.setMinSize(22, 22);
                bola.setMaxSize(22, 22);
                icono.setIconSize(13);
                nombre.getStyleClass().add("bien-cat-nombre");
                nombre.setMinWidth(0);
                nombre.setTextOverrun(OverrunStyle.ELLIPSIS);
                pildora.setAlignment(Pos.CENTER_LEFT);
                pildora.setMinWidth(0);
                pildora.maxWidthProperty().bind(widthProperty().subtract(RELLENO));
                pildora.setMaxHeight(Region.USE_PREF_SIZE);
                setText(null);
            }
            @Override protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null || value.isBlank()) { setGraphic(null); setTooltip(null); return; }
                Producto p = getTableRow() != null ? getTableRow().getItem() : null;
                String hex = p != null && p.getCategoriaColor() != null && !p.getCategoriaColor().isBlank()
                    ? p.getCategoriaColor() : SIN_COLOR;
                Color color = color(hex);
                // Each against the tint behind it (11-dic-2026: «Cómputo» read 3.23:1 measured on white).
                String legible = AppColors.legibleSobreTinte(hex, 0.08, AppColors.CONTRASTE_TEXTO);
                icono.setIconLiteral(CategoriaIcons.literalFor(value));
                icono.setIconColor(Color.web(AppColors.legibleSobreTinte(hex, 0.17, AppColors.CONTRASTE_ICONO)));
                bola.setStyle("-fx-background-color: " + rgba(color, 0.17) + "; -fx-background-radius: 99;");
                pildora.setStyle("-fx-background-color: " + rgba(color, 0.08) + ";");
                nombre.setText(CategoriaCorta.de(value));
                nombre.setStyle("-fx-text-fill: " + legible + ";");
                tip.setText(value);
                setTooltip(tip);
                setAccessibleText("Categoría: " + value);
                setGraphic(pildora);
            }
        });
    }

    static Color color(String hex) {
        try { return Color.web(hex); }
        catch (IllegalArgumentException | NullPointerException e) { return Color.web(SIN_COLOR); }
    }

    /** A color with its transparency, for CSS: «#9F2241» plus «14» was only good for six-digit colors. */
    static String rgba(Color c, double alfa) {
        return AppColors.rgba(c, alfa);
    }

    // ── Quién lo tiene: initials, name (opens the person), building + área ────────────────

    /** @param enResguardo the bienes of the page in a resguardo in force; null when it can't be
     *                     known (the demo): then «sin resguardo» is having no resguardante */
    static void quien(TableColumn<Producto, String> col, Supplier<Set<String>> enResguardo) {
        col.setCellValueFactory(c -> new SimpleStringProperty(
            c.getValue().getResguardante() != null ? c.getValue().getResguardante() : ""));
        col.setCellFactory(c -> new TableCell<>() {
            private final Label iniciales = new Label();
            private final FontIcon nadie = new FontIcon("mdi2a-account-question-outline");
            private final StackPane circulo = new StackPane(iniciales, nadie);
            private final Label nombre = new Label();
            private final FontIcon edificio = new FontIcon("mdi2o-office-building-outline");
            private final FontIcon alerta = new FontIcon("mdi2f-file-alert-outline");
            private final Label sinResguardo = new Label("sin resguardo");
            private final Label area = new Label();
            private final HBox linea2 = new HBox(4, edificio, alerta, sinResguardo, area);
            private final VBox textos = new VBox(2, nombre, linea2);
            private final HBox caja = new HBox(10, circulo, textos);
            private final Tooltip tip = new Tooltip();
            {
                circulo.getStyleClass().add("bien-iniciales");
                circulo.setMinSize(34, 34);
                circulo.setMaxSize(34, 34);
                iniciales.getStyleClass().add("bien-iniciales-texto");
                nadie.getStyleClass().add("bien-iniciales-nadie");
                nombre.getStyleClass().addAll("celda-persona", "bien-persona");
                nombre.setMinWidth(0);
                nombre.setTextOverrun(OverrunStyle.ELLIPSIS);
                edificio.getStyleClass().add("bien-linea-icono");
                alerta.getStyleClass().add("bien-sin-resguardo-icono");
                sinResguardo.getStyleClass().add("bien-sin-resguardo");
                sinResguardo.setMinWidth(Region.USE_PREF_SIZE);
                area.getStyleClass().add("dl-abajo");
                area.setMinWidth(0);
                area.setTextOverrun(OverrunStyle.ELLIPSIS);
                linea2.setAlignment(Pos.CENTER_LEFT);
                linea2.setMinWidth(0);
                textos.setAlignment(Pos.CENTER_LEFT);
                textos.setMinWidth(0);
                caja.setAlignment(Pos.CENTER_LEFT);
                caja.setMinWidth(0);
                caja.maxWidthProperty().bind(widthProperty().subtract(RELLENO));
                tip.setWrapText(true);
                tip.setMaxWidth(340);
                FichaPersona.alClicAbre(nombre);
                setText(null);
            }
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                Producto p = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (p == null) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                boolean conNombre = v != null && !v.isBlank();
                boolean sin = sinResguardo(p, enResguardo.get());
                iniciales.setText(conNombre ? iniciales(v) : "");
                iniciales.setVisible(conNombre);
                nadie.setVisible(!conNombre);
                circulo.getStyleClass().remove("bien-iniciales-sin");
                if (sin) circulo.getStyleClass().add("bien-iniciales-sin");
                nombre.setText(conNombre ? v.trim() : "Sin resguardante");
                nombre.getStyleClass().remove("bien-persona-nadie");
                if (!conNombre) nombre.getStyleClass().add("bien-persona-nadie");
                // Only a name opens a person.
                nombre.setMouseTransparent(!conNombre);
                String a = p.getArea() == null || p.getArea().isBlank() ? "" : p.getArea().trim();
                edificio.setVisible(!sin); edificio.setManaged(!sin);
                alerta.setVisible(sin); alerta.setManaged(sin);
                sinResguardo.setVisible(sin); sinResguardo.setManaged(sin);
                area.setText(sin && !a.isEmpty() ? "· " + a : a);
                String t = (conNombre ? v.trim() : "Sin resguardante")
                    + (sin ? "\nSin resguardo: nadie ha firmado por este bien" : "")
                    + (a.isEmpty() ? "" : "\nÁrea: " + a);
                tip.setText(t);
                setTooltip(tip);
                setAccessibleText(t.replace('\n', ','));
                setGraphic(caja);
            }
        });
    }

    /** Nobody has signed for it: not in a resguardo in force, or, when that can't be known, no resguardante. */
    static boolean sinResguardo(Producto p, Set<String> enResguardo) {
        if (enResguardo != null) return p.getId() == null || !enResguardo.contains(p.getId());
        return p.getResguardante() == null || p.getResguardante().isBlank();
    }

    /** «JI» for «JUANA ISABEL FICTICIA»: the first letter of the first two words. */
    static String iniciales(String nombre) {
        if (nombre == null) return "";
        StringBuilder s = new StringBuilder();
        for (String w : nombre.trim().split("\\s+")) {
            if (w.isEmpty() || !Character.isLetter(w.charAt(0))) continue;
            s.append(Character.toUpperCase(w.charAt(0)));
            if (s.length() == 2) break;
        }
        return s.toString();
    }

    // ── Costo: the total to the right, «N piezas» under it, «sin costo» in gray ──────────

    static void costo(TableColumn<Producto, BigDecimal> col) {
        col.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getValorTotal()));
        col.setComparator(java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()));
        if (!col.getStyleClass().contains("col-derecha")) col.getStyleClass().add("col-derecha");
        col.setCellFactory(c -> new TableCell<>() {
            private final Label importe = new Label();
            private final FontIcon sinIcono = new FontIcon("mdi2c-cash-remove");
            private final Label piezas = new Label();
            private final VBox caja = new VBox(2, importe, piezas);
            {
                importe.getStyleClass().add("bien-costo");
                sinIcono.getStyleClass().add("bien-sin-costo-icono");
                piezas.getStyleClass().add("dl-abajo");
                caja.setAlignment(Pos.CENTER_RIGHT);
                setAlignment(Pos.CENTER_RIGHT);
                setText(null);
            }
            @Override protected void updateItem(BigDecimal total, boolean empty) {
                super.updateItem(total, empty);
                Producto p = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (p == null) { setGraphic(null); setTooltip(null); setAccessibleText(null); return; }
                boolean sin = sinCosto(p);
                importe.getStyleClass().remove("bien-sin-costo");
                if (sin) {
                    importe.setText("sin costo");
                    importe.setGraphic(sinIcono);
                    importe.getStyleClass().add("bien-sin-costo");
                    setTooltip(new Tooltip(p.getPrecioCompra() != null && p.getPrecioCompra().signum() > 0
                        ? "Tiene " + FormatUtils.formatCurrency(p.getPrecioCompra()) + ": se escribió para no dejarlo vacío"
                        : "Sin el costo de adquisición capturado"));
                } else {
                    importe.setText(FormatUtils.formatCurrency(total));
                    importe.setGraphic(null);
                    setTooltip(p.getStockActual() > 1
                        ? new Tooltip(FormatUtils.formatCurrency(p.getValorUnitario()) + " cada pieza") : null);
                }
                boolean lote = p.getStockActual() > 1;
                piezas.setText(lote ? FormatUtils.plural(p.getStockActual(), "pieza", "piezas") : "");
                piezas.setVisible(lote);
                piezas.setManaged(lote);
                setAccessibleText((sin ? "Sin costo" : "Costo " + importe.getText()) + (lote ? ", " + piezas.getText() : ""));
                setGraphic(caja);
            }
        });
    }

    /** As the tab «Sin costo» (and Completar datos): no costo, or $1.00 written so as not to leave it empty. */
    static boolean sinCosto(Producto p) {
        return p.getPrecioCompra() == null || p.getPrecioCompra().compareTo(BigDecimal.ONE) <= 0;
    }

    // ── Estado físico: drawing and word ───────────────────────────────────────────────────

    static void estadoFisico(TableColumn<Producto, String> col) {
        col.setCellValueFactory(c -> new SimpleStringProperty(estado(c.getValue().getEstadoFisico())));
        col.setCellFactory(c -> new TableCell<>() {
            private final FontIcon icono = new FontIcon();
            private final Label texto = new Label();
            private final HBox pildora = new HBox(5, icono, texto);
            {
                pildora.setAlignment(Pos.CENTER_LEFT);
                pildora.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
                texto.setMinWidth(Region.USE_PREF_SIZE);
                icono.setIconSize(15);
                setText(null);
            }
            @Override protected void updateItem(String e, boolean empty) {
                super.updateItem(e, empty);
                getStyleClass().remove("muted-text");
                if (empty || e == null) { setGraphic(null); setText(null); setAccessibleText(null); return; }
                if (e.isEmpty()) {
                    setGraphic(null);
                    setText("—");
                    getStyleClass().add("muted-text");
                    setAccessibleText("Estado físico sin capturar");
                    return;
                }
                setText(null);
                pildora.getStyleClass().setAll("bien-estado", claseDeEstado(e));
                icono.setIconLiteral(com.sibim.util.EstadoFisico.icono(e));
                texto.setText(e);
                setAccessibleText("Estado físico: " + e);
                setGraphic(pildora);
            }
        });
    }

    /** «BUENO» → «Bueno»; blank → "" (shown as a gray dash). */
    static String estado(String fisico) {
        if (fisico == null || fisico.isBlank()) return "";
        return FormatUtils.estado(fisico);
    }

    static String claseDeEstado(String estado) {
        return com.sibim.util.EstadoFisico.clase(estado);
    }
}
