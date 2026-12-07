package com.sibim.controller;

import com.sibim.repository.ProductoRepository.CategoriaValor;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.AnimationUtils;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.TextAlignment;
import org.kordamp.ikonli.javafx.FontIcon;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reportes › «Gráficas del período», as Patrimonio chose them on 7-dic-2026 (sample C):
 * three figures on top, the áreas as a list with a thin bar each (name above, count to
 * the right, clic or Enter opens them in Bienes) and the value per category as a donut
 * beside its list. Before: two JavaFX BarCharts with axes and grid, «se ven viejas».
 *
 * <p>One colour, as the rest of SIBIM: the donut does not paint each category in its own
 * shade of guinda (six shades are not told apart); the category in focus is guinda, the
 * others light, and its name and share are written in the middle. Hovering a slice or a
 * row of the list, or reaching a row with Tab, moves the focus.
 */
final class GraficasDelPeriodo extends VBox {

    static final int AREAS_A_LA_VISTA = 10;
    static final int CATEGORIAS_EN_LA_DONA = 5;
    /** Narrower than this, the two cards go one under the other. */
    static final double ANCHO_PARA_DOS = 1040;

    private static final PseudoClass FOCO = PseudoClass.getPseudoClass("foco");
    private static final String SIN_AREA = "Sin área";
    private static final String SIN_CATEGORIA = "Sin categoría";

    /** What the period has: bienes per área (largest first) and value per category (largest first). */
    record Datos(Map<String, Long> areas, List<CategoriaValor> categorias) {
        static final Datos VACIOS = new Datos(Map.of(), List.of());

        long totalBienes() {
            return areas.values().stream().mapToLong(Long::longValue).sum();
        }

        BigDecimal totalValor() {
            return categorias.stream().map(CategoriaValor::valor)
                .filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    /** A slice of the donut: one category, or «Otras N categorías» with the ones it joins. */
    record Rebanada(String nombre, BigDecimal valor, List<CategoriaValor> juntas) {
        boolean esOtras() { return !juntas.isEmpty(); }
    }

    private final boolean veValores;
    private final Consumer<String> verArea;
    private final Consumer<String> verCategoria;

    private final HBox cifras = new HBox(14);
    private final GridPane tarjetas = new GridPane();
    private final VBox tarjetaAreas;
    private final VBox tarjetaValor;
    private final Label subAreas = new Label();
    private final VBox renglonesAreas = new VBox(2);
    private final Button verTodas = new Button();
    /** Donut beside its list when the card is wide and short (one under the other), donut above
     *  the list when the card stands next to the áreas: there it is tall, and beside it was empty. */
    private final StackPane cuerpoValor = new StackPane();
    private final Label sinValor = new Label("Ningún bien de este período tiene su costo capturado.");
    private final Dona dona = new Dona();
    private final VBox leyenda = new VBox(2);
    /** 0 → 1 when the data arrives: the bars and the slices grow with it. */
    private final DoubleProperty avance = new SimpleDoubleProperty(1);

    private Datos datos = Datos.VACIOS;
    private List<Rebanada> rebanadas = List.of();
    private boolean todas;
    private Boolean dosColumnas;
    private Timeline crecer;

    /**
     * @param veValores     false for an área: no amounts, so no value card nor value figure
     * @param verArea       opens Bienes filtered by that área
     * @param verCategoria  opens Bienes filtered by that category
     */
    GraficasDelPeriodo(boolean veValores, Consumer<String> verArea, Consumer<String> verCategoria) {
        super(14);
        this.veValores = veValores;
        this.verArea = verArea;
        this.verCategoria = verCategoria;
        getStyleClass().add("graficas-periodo");

        cifras.getStyleClass().add("graf-cifras");

        verTodas.getStyleClass().add("graf-ver-todas");
        verTodas.setOnAction(e -> {
            todas = !todas;
            pintarAreas();
        });
        tarjetaAreas = tarjeta("mdi2o-office-building-outline", "Bienes por área", subAreas,
            "Cuántos bienes tiene cada área, de más a menos, dentro del período elegido arriba. "
                + "Un área sin bienes en ese período no aparece: no es que falte, es que no tiene nada que mostrar. "
                + "Clic o Enter sobre un área la abre en Bienes.",
            renglonesAreas, verTodas);
        tarjetaAreas.setId("tarjetaAreas");

        leyenda.getStyleClass().add("graf-leyenda");
        leyenda.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(leyenda, Priority.ALWAYS);
        VBox.setVgrow(cuerpoValor, Priority.ALWAYS);
        sinValor.getStyleClass().add("graf-sin-valor");
        sinValor.setWrapText(true);
        tarjetaValor = tarjeta("mdi2c-cash-multiple", "Valor por categoría", new Label("Qué parte del valor es de cada tipo de bien"),
            "Suma del costo de los bienes (precio × piezas) por categoría, dentro del período elegido arriba: "
                + "en qué tipo de bienes está el patrimonio. Clic o Enter sobre una categoría la abre en Bienes.",
            cuerpoValor, sinValor);
        // The id the screen always had: an área must not see it (it shows amounts).
        tarjetaValor.setId("categoriaCard");
        ver(tarjetaValor, veValores);
        tarjetaValor.setOnMouseExited(e -> foco(indiceConTeclado()));

        tarjetas.setHgap(14);
        tarjetas.setVgap(14);
        getChildren().addAll(cifras, tarjetas);
        acomodar(0);
        widthProperty().addListener((o, a, w) -> acomodar(w.doubleValue()));
    }

    // ── Data ──────────────────────────────────────────────────────────────────

    void mostrar(Datos d) {
        datos = d == null ? Datos.VACIOS : d;
        todas = false;
        pintarCifras();
        pintarAreas();
        if (veValores) pintarValor();
        crecer();
    }

    private void crecer() {
        if (crecer != null) crecer.stop();
        avance.set(0);
        crecer = new Timeline(new KeyFrame(AnimationUtils.duracion(650),
            new KeyValue(avance, 1, Interpolator.EASE_OUT)));
        AnimationUtils.reproducir(crecer);
    }

    // ── Layout ────────────────────────────────────────────────────────────────

    /** Side by side when there is room (and a value card to show), else one under the other. */
    private void acomodar(double ancho) {
        boolean dos = veValores && ancho >= ANCHO_PARA_DOS;
        if (dosColumnas != null && dosColumnas == dos) return;
        dosColumnas = dos;
        tarjetas.getChildren().clear();
        tarjetas.getColumnConstraints().clear();
        if (dos) {
            VBox arriba = new VBox(18, dona, leyenda);
            arriba.setAlignment(Pos.TOP_CENTER);
            cuerpoValor.getChildren().setAll(arriba);
        } else {
            HBox lado = new HBox(22, dona, leyenda);
            lado.setAlignment(Pos.CENTER_LEFT);
            cuerpoValor.getChildren().setAll(lado);
        }
        if (dos) {
            tarjetas.getColumnConstraints().addAll(columna(50), columna(50));
            tarjetas.add(tarjetaAreas, 0, 0);
            tarjetas.add(tarjetaValor, 1, 0);
        } else {
            tarjetas.getColumnConstraints().add(columna(100));
            tarjetas.add(tarjetaAreas, 0, 0);
            tarjetas.add(tarjetaValor, 0, 1);
        }
    }

    boolean ladoALado() {
        return Boolean.TRUE.equals(dosColumnas);
    }

    private static ColumnConstraints columna(double porciento) {
        ColumnConstraints c = new ColumnConstraints();
        c.setPercentWidth(porciento);
        c.setHgrow(Priority.ALWAYS);
        c.setFillWidth(true);
        return c;
    }

    private static VBox tarjeta(String icono, String titulo, Label sub, String ayuda, Node... cuerpo) {
        FontIcon ic = new FontIcon(icono);
        ic.getStyleClass().add("graf-icono");
        StackPane insignia = new StackPane(ic);
        insignia.getStyleClass().add("graf-insignia");
        Label t = new Label(titulo);
        t.getStyleClass().add("card-title");
        sub.getStyleClass().add("graf-sub");
        sub.setWrapText(true);
        VBox textos = new VBox(1, t, sub);
        HBox.setHgrow(textos, Priority.ALWAYS);
        Label help = new Label("?");
        help.getStyleClass().add("help-badge");
        Tooltip tt = new Tooltip(ayuda);
        tt.setWrapText(true);
        tt.setMaxWidth(300);
        help.setTooltip(tt);
        DialogUtil.enableClickToShowTooltip(help);
        HBox cabeza = new HBox(12, insignia, textos, help);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(14, cabeza);
        card.getChildren().addAll(cuerpo);
        card.getStyleClass().addAll("card", "graf-tarjeta");
        card.setPadding(new Insets(18, 20, 18, 20));
        card.setMaxWidth(Double.MAX_VALUE);
        card.setMaxHeight(Double.MAX_VALUE);
        return card;
    }

    private static void ver(Node n, boolean visible) {
        n.setVisible(visible);
        n.setManaged(visible);
    }

    // ── The three figures ─────────────────────────────────────────────────────

    private void pintarCifras() {
        cifras.getChildren().clear();
        long total = datos.totalBienes();
        int areas = datos.areas().size();
        cifras.getChildren().add(cifra("Bienes en el período", FormatUtils.miles(total),
            "en " + FormatUtils.plural(areas, "área", "áreas"), null, null));
        datos.areas().entrySet().stream().findFirst().ifPresent(e -> cifras.getChildren().add(
            cifra("Área con más bienes", e.getKey(),
                FormatUtils.plural(e.getValue(), "bien", "bienes") + " · " + porcentaje(e.getValue(), total),
                "graf-cifra-nombre", e.getKey())));
        if (veValores) {
            BigDecimal valor = datos.totalValor();
            int categorias = datos.categorias().size();
            cifras.getChildren().add(cifra("Valor", montoCorto(valor),
                categorias == 0 ? "sin costos capturados" : "en " + FormatUtils.plural(categorias, "categoría", "categorías"),
                null, FormatUtils.formatCurrency(valor)));
        }
    }

    private static VBox cifra(String titulo, String valor, String nota, String clase, String completo) {
        Label t = new Label(titulo.toUpperCase(Locale.ROOT));
        t.getStyleClass().add("graf-cifra-titulo");
        Label v = new Label(valor);
        v.getStyleClass().add("graf-cifra-valor");
        if (clase != null) v.getStyleClass().add(clase);
        v.setTextOverrun(OverrunStyle.ELLIPSIS);
        v.setMinWidth(0);
        Label n = new Label(nota);
        n.getStyleClass().add("graf-cifra-nota");
        n.setMinWidth(0);
        VBox caja = new VBox(3, t, v, n);
        caja.getStyleClass().add("graf-cifra");
        caja.setMaxWidth(Double.MAX_VALUE);
        caja.setPrefWidth(0);
        caja.setMinWidth(0);
        HBox.setHgrow(caja, Priority.ALWAYS);
        if (completo != null) Tooltip.install(caja, new Tooltip(completo));
        caja.setFocusTraversable(false);
        caja.setAccessibleText(titulo + ": " + (completo != null ? completo : valor) + ", " + nota);
        return caja;
    }

    // ── Bienes por área ───────────────────────────────────────────────────────

    private void pintarAreas() {
        renglonesAreas.getChildren().clear();
        List<Map.Entry<String, Long>> lista = new ArrayList<>(datos.areas().entrySet());
        long total = datos.totalBienes();
        long mayor = lista.isEmpty() ? 1 : Math.max(1, lista.get(0).getValue());
        int cuantas = todas ? lista.size() : Math.min(AREAS_A_LA_VISTA, lista.size());
        for (int i = 0; i < cuantas; i++)
            renglonesAreas.getChildren().add(renglonArea(lista.get(i).getKey(), lista.get(i).getValue(), mayor, total));

        boolean sobran = lista.size() > AREAS_A_LA_VISTA;
        subAreas.setText(subtituloAreas(lista.size(), todas));
        ver(verTodas, sobran);
        verTodas.setText(todas ? "Ver solo las " + AREAS_A_LA_VISTA + " primeras" : "Ver las " + lista.size() + " áreas");
        FontIcon flecha = new FontIcon(todas ? "mdi2c-chevron-up" : "mdi2c-chevron-down");
        flecha.getStyleClass().add("graf-ver-todas-icono");
        verTodas.setGraphic(flecha);
        verTodas.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
    }

    static String subtituloAreas(int areas, boolean todas) {
        if (areas <= 1) return "La única con bienes · clic para verlos en Bienes";
        if (areas <= AREAS_A_LA_VISTA || todas) return "Las " + areas + ", de más a menos · clic para verlas en Bienes";
        return "Las " + AREAS_A_LA_VISTA + " con más, de " + areas + " · clic para verlas en Bienes";
    }

    private VBox renglonArea(String area, long n, long mayor, long total) {
        Label nombre = new Label(area);
        nombre.getStyleClass().add("graf-nombre");
        nombre.setMinWidth(0);
        nombre.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(nombre, Priority.ALWAYS);
        Label numero = new Label(FormatUtils.miles(n));
        numero.getStyleClass().add("graf-numero");
        numero.setMinWidth(Region.USE_PREF_SIZE);
        HBox linea = new HBox(10, nombre, numero);
        linea.setAlignment(Pos.CENTER_LEFT);

        VBox renglon = new VBox(5, linea, barra(proporcion(n, mayor)));
        renglon.getStyleClass().add("graf-renglon");
        String que = area + ": " + FormatUtils.plural(n, "bien", "bienes") + ", " + porcentaje(n, total) + " del período";
        if (SIN_AREA.equals(area)) {
            Tooltip.install(renglon, new Tooltip(que));
            renglon.setAccessibleText(que);
        } else {
            Tooltip.install(renglon, new Tooltip(que + "\nClic para verlos en Bienes"));
            renglon.setOnMouseClicked(e -> verArea.accept(area));
            AccessibilityUtils.asButton(renglon, que + ". Enter para verlos en Bienes");
        }
        return renglon;
    }

    /** A thin guinda bar on a light track: {@code proporcion} of the track, grown by {@link #avance}. */
    private Node barra(double proporcion) {
        Region relleno = new Region();
        relleno.getStyleClass().add("graf-relleno");
        relleno.setMinWidth(0);
        StackPane pista = new StackPane(relleno);
        pista.getStyleClass().add("graf-pista");
        pista.setAlignment(Pos.CENTER_LEFT);
        relleno.maxWidthProperty().bind(pista.widthProperty().multiply(proporcion).multiply(avance));
        return pista;
    }

    /** Never thinner than a dot: one bien next to 300 still shows. */
    static double proporcion(long n, long mayor) {
        if (mayor <= 0 || n <= 0) return 0;
        return Math.max(n / (double) mayor, 0.012);
    }

    // ── Valor por categoría ───────────────────────────────────────────────────

    private void pintarValor() {
        rebanadas = rebanadas(datos.categorias(), CATEGORIAS_EN_LA_DONA);
        BigDecimal total = datos.totalValor();
        boolean hay = total.signum() > 0 && !rebanadas.isEmpty();
        ver(cuerpoValor, hay);
        ver(sinValor, !hay);
        leyenda.getChildren().clear();
        if (!hay) return;
        dona.poner(rebanadas, total, this::foco);
        for (int i = 0; i < rebanadas.size(); i++)
            leyenda.getChildren().add(renglonCategoria(i, rebanadas.get(i), total));
        foco(0);
    }

    private HBox renglonCategoria(int i, Rebanada r, BigDecimal total) {
        Circle punto = new Circle(5);
        punto.getStyleClass().add("graf-punto");
        Label nombre = new Label(r.nombre());
        nombre.getStyleClass().add("graf-nombre");
        nombre.setWrapText(true);
        nombre.setMinWidth(0);
        nombre.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(nombre, Priority.ALWAYS);
        Label pct = new Label(porcentaje(r.valor(), total));
        pct.getStyleClass().add("graf-pct");
        pct.setMinWidth(Region.USE_PREF_SIZE);
        Label monto = new Label(montoCorto(r.valor()));
        monto.getStyleClass().add("graf-monto");
        monto.setMinWidth(Region.USE_PREF_SIZE);
        HBox renglon = new HBox(10, punto, nombre, pct, monto);
        renglon.setAlignment(Pos.CENTER_LEFT);
        renglon.getStyleClass().add("graf-leyenda-renglon");
        renglon.setOnMouseEntered(e -> foco(i));
        renglon.focusedProperty().addListener((o, a, f) -> { if (f) foco(i); });

        String que = r.nombre() + ": " + FormatUtils.formatCurrency(r.valor()) + ", " + porcentaje(r.valor(), total) + " del valor";
        if (r.esOtras()) {
            StringBuilder cuales = new StringBuilder(que);
            for (CategoriaValor c : r.juntas())
                cuales.append("\n· ").append(nombreDe(c)).append(": ").append(montoCorto(c.valor()));
            Tooltip.install(renglon, new Tooltip(cuales.toString()));
            renglon.setFocusTraversable(true);
            renglon.setAccessibleText(cuales.toString().replace("\n· ", "; "));
        } else if (SIN_CATEGORIA.equals(r.nombre())) {
            Tooltip.install(renglon, new Tooltip(que));
            renglon.setFocusTraversable(true);
            renglon.setAccessibleText(que);
        } else {
            Tooltip.install(renglon, new Tooltip(que + "\nClic para verlos en Bienes"));
            renglon.setOnMouseClicked(e -> verCategoria.accept(r.nombre()));
            AccessibilityUtils.asButton(renglon, que + ". Enter para verlos en Bienes");
        }
        return renglon;
    }

    /** The row reached with the keyboard keeps the focus when the mouse leaves; else the largest. */
    private int indiceConTeclado() {
        for (int i = 0; i < leyenda.getChildren().size(); i++)
            if (leyenda.getChildren().get(i).isFocused()) return i;
        return 0;
    }

    private void foco(int i) {
        if (rebanadas.isEmpty()) return;
        int k = Math.max(0, Math.min(i, rebanadas.size() - 1));
        dona.foco(k, rebanadas.get(k), porcentaje(rebanadas.get(k).valor(), datos.totalValor()));
        for (int j = 0; j < leyenda.getChildren().size(); j++)
            leyenda.getChildren().get(j).pseudoClassStateChanged(FOCO, j == k);
    }

    /** The {@code max} largest categories, and the rest in one «Otras N categorías» (never «Otras 1»). */
    static List<Rebanada> rebanadas(List<CategoriaValor> categorias, int max) {
        List<CategoriaValor> conValor = categorias.stream()
            .filter(c -> c.valor() != null && c.valor().signum() > 0).toList();
        List<Rebanada> r = new ArrayList<>();
        if (conValor.size() <= max + 1) {
            conValor.forEach(c -> r.add(new Rebanada(nombreDe(c), c.valor(), List.of())));
            return r;
        }
        for (int i = 0; i < max; i++) r.add(new Rebanada(nombreDe(conValor.get(i)), conValor.get(i).valor(), List.of()));
        List<CategoriaValor> resto = conValor.subList(max, conValor.size());
        BigDecimal suma = resto.stream().map(CategoriaValor::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        r.add(new Rebanada("Otras " + resto.size() + " categorías", suma, List.copyOf(resto)));
        return r;
    }

    private static String nombreDe(CategoriaValor c) {
        return c.nombre() == null || c.nombre().isBlank() ? SIN_CATEGORIA : c.nombre();
    }

    // ── Numbers ───────────────────────────────────────────────────────────────

    /** «$71.2 M», «$850 mil», «$900»: as Depreciación writes its chart. */
    static String montoCorto(BigDecimal v) {
        return DepreciacionController.montoCorto(v == null ? 0 : v.doubleValue());
    }

    /** «15.3 %», «64 %», «menos de 0.1 %». */
    static String porcentaje(double parte, double total) {
        if (total <= 0) return "0 %";
        double p = 100.0 * parte / total;
        if (p > 0 && p < 0.1) return "menos de 0.1 %";
        java.text.DecimalFormat uno = new java.text.DecimalFormat("0.#",
            java.text.DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-MX")));
        return uno.format(p) + " %";
    }

    static String porcentaje(BigDecimal parte, BigDecimal total) {
        return porcentaje(parte == null ? 0 : parte.doubleValue(), total == null ? 0 : total.doubleValue());
    }

    // ── The donut ─────────────────────────────────────────────────────────────

    /** A ring of open arcs with a 2 px gap between them; the one in focus guinda, the name and share in the hole. */
    private final class Dona extends StackPane {
        static final double DIAMETRO = 190;
        static final double GROSOR = 26;
        static final double HUECO_PX = 2.5;

        private final Pane lienzo = new Pane();
        private final Label nombre = new Label();
        private final Label pct = new Label();
        private final List<Arc> arcos = new ArrayList<>();

        Dona() {
            getStyleClass().add("graf-dona");
            setMinSize(DIAMETRO, DIAMETRO);
            setPrefSize(DIAMETRO, DIAMETRO);
            setMaxSize(DIAMETRO, DIAMETRO);
            lienzo.setMinSize(DIAMETRO, DIAMETRO);
            lienzo.setPrefSize(DIAMETRO, DIAMETRO);
            lienzo.setMaxSize(DIAMETRO, DIAMETRO);
            nombre.getStyleClass().add("graf-dona-nombre");
            nombre.setWrapText(true);
            nombre.setTextAlignment(TextAlignment.CENTER);
            nombre.setAlignment(Pos.CENTER);
            nombre.setMaxWidth(DIAMETRO - 2 * GROSOR - 28);
            pct.getStyleClass().add("graf-dona-pct");
            VBox centro = new VBox(1, nombre, pct);
            centro.setAlignment(Pos.CENTER);
            centro.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            centro.setMouseTransparent(true);
            getChildren().addAll(lienzo, centro);
        }

        void poner(List<Rebanada> rs, BigDecimal total, java.util.function.IntConsumer alPasar) {
            lienzo.getChildren().clear();
            arcos.clear();
            double c = DIAMETRO / 2, r = (DIAMETRO - GROSOR) / 2;
            double hueco = rs.size() > 1 ? Math.toDegrees(HUECO_PX / r) : 0;
            double acumulado = 0, suma = total.doubleValue();
            for (int i = 0; i < rs.size(); i++) {
                double grados = 360 * rs.get(i).valor().doubleValue() / suma;
                double largo = rs.size() == 1 ? 360 : Math.max(grados - hueco, Math.min(grados, 0.8));
                // Clockwise from twelve o'clock: JavaFX counts angles counter-clockwise from three.
                Arc a = new Arc(c, c, r, r, 90 - acumulado - hueco / 2, 0);
                a.setType(ArcType.OPEN);
                a.setFill(null);
                a.setStrokeWidth(GROSOR);
                a.setStrokeLineCap(StrokeLineCap.BUTT);
                a.getStyleClass().add("graf-rebanada");
                a.lengthProperty().bind(avance.multiply(-largo));
                int k = i;
                a.setOnMouseEntered(e -> alPasar.accept(k));
                Tooltip.install(a, new Tooltip(rs.get(i).nombre() + ": " + FormatUtils.formatCurrency(rs.get(i).valor())
                    + " · " + porcentaje(rs.get(i).valor(), total)));
                arcos.add(a);
                lienzo.getChildren().add(a);
                acumulado += grados;
            }
        }

        void foco(int i, Rebanada r, String porcentaje) {
            for (int j = 0; j < arcos.size(); j++) arcos.get(j).pseudoClassStateChanged(FOCO, j == i);
            nombre.setText(r.nombre());
            pct.setText(porcentaje);
        }
    }
}
