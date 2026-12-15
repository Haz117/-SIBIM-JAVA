package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.util.EmptyStateUtil;
import com.sibim.util.FormatUtils;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** "Pendientes patrimoniales": bienes whose control record is incomplete —
 *  nobody signed for them (sin resguardante) or they carry no physical label
 *  (sin etiquetar). Stock-based alerts say nothing about an inventory where
 *  every bien is a single numbered item; these are what an audit asks for.
 *  Not counted in the red alert badge: they're paperwork to catch up on, not
 *  an emergency. */
class AlertasPatrimonialesSection {

    /** Not in any resguardo in force: what Patrimonio has to do (18-nov-2026: 256; the card
     *  said «2961» because every bien still waits for its área to confirm its label). */
    static final String SIN_RESGUARDO = "Sin resguardo";
    static final String SIN_RESGUARDANTE = "Sin resguardante";
    static final String SIN_ETIQUETAR = "Sin etiquetar";
    /** Above this many bienes the section opens grouped by área: a list of
     *  thousands of rows is not something anyone can work through. */
    private static final int UMBRAL_POR_AREA = 50;
    private static final String COL_AREA = "colPendientesArea";

    /** One row per área: how many of its bienes are missing what. */
    record PorArea(String area, long bienes, long sinResguardo, long sinResguardante, long sinEtiquetar) {}

    /** Whether the view «Por área» says something: with the bienes of a single área (an área's
     *  own account) it's one row that only repeats the total (11-dic-2026). */
    static boolean deVariasAreas(List<Pendiente> pendientes) {
        return porArea(pendientes).size() > 1;
    }

    static List<PorArea> porArea(List<Pendiente> pendientes) {
        java.util.Map<String, long[]> m = new java.util.TreeMap<>();
        for (Pendiente x : pendientes) {
            String area = x.producto().getArea() != null && !x.producto().getArea().isBlank()
                ? x.producto().getArea() : "Sin área";
            long[] n = m.computeIfAbsent(area, k -> new long[4]);
            n[0]++;
            if (x.falta().contains(SIN_RESGUARDO)) n[1]++;
            if (x.falta().contains(SIN_RESGUARDANTE)) n[2]++;
            if (x.falta().contains(SIN_ETIQUETAR)) n[3]++;
        }
        List<PorArea> out = new ArrayList<>();
        m.forEach((area, n) -> out.add(new PorArea(area, n[0], n[1], n[2], n[3])));
        // What Patrimonio has to do first: the áreas with more bienes without resguardo.
        out.sort(java.util.Comparator.comparingLong(PorArea::sinResguardo).reversed()
            .thenComparing(java.util.Comparator.comparingLong(PorArea::bienes).reversed()));
        return out;
    }

    /** One row per bien, with what's missing. */
    record Pendiente(Producto producto, String falta) {}

    static List<Pendiente> pendientes(List<Producto> bienes) {
        return pendientes(bienes, null);
    }

    /** @param enResguardo the bienes in a resguardo in force; null when they could not be read
     *                     (then nobody is said to be «sin resguardo») */
    static List<Pendiente> pendientes(List<Producto> bienes, java.util.Set<String> enResguardo) {
        List<Pendiente> out = new ArrayList<>();
        for (Producto p : bienes) {
            if (p.getFechaBaja() != null) continue;
            List<String> falta = new ArrayList<>(3);
            if (enResguardo != null && !enResguardo.contains(p.getId())) falta.add(SIN_RESGUARDO);
            if (p.getResguardante() == null || p.getResguardante().isBlank()) falta.add(SIN_RESGUARDANTE);
            if (!p.isEtiquetado()) falta.add(SIN_ETIQUETAR);
            if (!falta.isEmpty()) out.add(new Pendiente(p, String.join(" · ", falta)));
        }
        return out;
    }

    static long contar(List<Pendiente> pendientes, String falta) {
        return pendientes.stream().filter(x -> x.falta().contains(falta)).count();
    }

    /** What Patrimonio has to do: sin resguardo or sin resguardante (the labels are confirmed
     *  by the áreas). */
    static long dePatrimonio(List<Pendiente> pendientes) {
        return pendientes.stream().filter(x -> x.falta().contains(SIN_RESGUARDO) || x.falta().contains(SIN_RESGUARDANTE)).count();
    }

    /** The card and the line over the table, in the words of who reads them.
     *  @param numero the big number: what the one reading has to do */
    record Resumen(long numero, String detalle, String linea) {}

    /** 12-dic-2026: an área read «Pendientes 0 · 0 sin resguardo · 0 sin resguardante» over a list
     *  with its 34 bienes «Sin etiquetar». That number is Patrimonio's (18-nov-2026); the área's
     *  is the labels, which nobody else can confirm. */
    static Resumen resumen(List<Pendiente> p, boolean dePatrimonio) {
        long resguardo = contar(p, SIN_RESGUARDO), resguardante = contar(p, SIN_RESGUARDANTE), etiqueta = contar(p, SIN_ETIQUETAR);
        String papeles = FormatUtils.miles(resguardo) + " sin resguardo · " + FormatUtils.miles(resguardante) + " sin resguardante";
        // Short: beside the filters, at 1366 px, the line came out cut («(la confirman l…»).
        if (dePatrimonio) return new Resumen(dePatrimonio(p), papeles,   // the labels, below: the áreas confirm them
            papeles + " · " + FormatUtils.miles(etiqueta) + " sin etiqueta (la confirman las áreas)");
        List<String> deEllos = new ArrayList<>();
        if (resguardo > 0) deEllos.add(FormatUtils.miles(resguardo) + " sin resguardo");
        if (resguardante > 0) deEllos.add(FormatUtils.miles(resguardante) + " sin resguardante");
        String porConfirmar = etiqueta == 1 ? "etiqueta por confirmar" : "etiquetas por confirmar";
        String tuyo = etiqueta == 0 ? "Ya confirmaste todas tus etiquetas"
            : !deEllos.isEmpty() ? FormatUtils.miles(etiqueta) + " " + porConfirmar
            : etiqueta == 1 ? "1 bien espera que confirmes que ya trae su etiqueta pegada"
            : FormatUtils.miles(etiqueta) + " bienes esperan que confirmes que ya traen su etiqueta pegada";
        return new Resumen(etiqueta, porConfirmar,
            tuyo + (deEllos.isEmpty() ? "" : " · Patrimonio ve " + String.join(" y ", deEllos)));
    }

    /** What Patrimonio has to do first: its 172 without resguardo were among 2,982 rows in
     *  alphabetical order, almost all of them only waiting for their label (12-dic-2026). */
    static List<Pendiente> enOrden(List<Pendiente> p, boolean dePatrimonio) {
        if (!dePatrimonio) return p;
        return p.stream().sorted(java.util.Comparator.comparingInt(x ->
            x.falta().contains(SIN_RESGUARDO) || x.falta().contains(SIN_RESGUARDANTE) ? 0 : 1)).toList();   // stable
    }

    private final Supplier<javafx.scene.Node> okPlaceholder;
    private final TableView<Pendiente> tabla;
    /** «Confirmar etiquetas», only for the áreas. */
    private final javafx.scene.control.Button confirmar;
    private final TableView<PorArea> tablaAreas;
    private final ToggleGroup vistas = new ToggleGroup();
    private final ToggleButton porAreaBtn = new ToggleButton("Por área");
    private final ToggleButton porBienBtn = new ToggleButton("Por bien");
    private final HBox barraVistas;
    private final StackPane contenido;
    private boolean vistaElegida;

    /** @param confirmarEtiquetas where an área confirms its labels (not shown to Patrimonio) */
    AlertasPatrimonialesSection(Supplier<javafx.scene.Node> okPlaceholder,
                                Consumer<Producto> abrirBien, Consumer<String> abrirArea, Runnable confirmarEtiquetas) {
        this.okPlaceholder = okPlaceholder;
        this.tabla = buildTable(abrirBien);
        this.tablaAreas = buildTablaAreas(abrirArea);

        // Two ways to read the same pendientes: grouped by área (what to chase,
        // and whom) or one row per bien.
        for (ToggleButton b : List.of(porAreaBtn, porBienBtn)) {
            b.setToggleGroup(vistas);
            b.getStyleClass().add("filter-chip");
            b.setOnAction(e -> vistaElegida = true);
        }
        Label ayuda = new Label();
        ayuda.getStyleClass().add("muted-sm");
        barraVistas = new HBox(8, porAreaBtn, porBienBtn, ayuda);
        barraVistas.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        // From saying how many to fixing them, without looking for where.
        boolean admin = com.sibim.session.Permisos.editaFichaCompleta();
        confirmar = new javafx.scene.control.Button("Confirmar etiquetas", new org.kordamp.ikonli.javafx.FontIcon("mdi2t-tag-outline"));
        confirmar.getStyleClass().add("btn-primary");
        confirmar.setId("btnConfirmarEtiquetas");
        confirmar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        confirmar.setOnAction(e -> confirmarEtiquetas.run());
        if (!admin) {
            Region espacio = new Region();
            HBox.setHgrow(espacio, Priority.ALWAYS);
            // 15-dic-2026: the área prints its labels before confirming them.
            javafx.scene.control.Button imprimir = resolver("Imprimir etiquetas", "mdi2p-printer", "productos", "etiquetas");
            imprimir.setId("btnImprimirEtiquetas");
            barraVistas.getChildren().addAll(espacio, imprimir, confirmar);
            HBox.setHgrow(barraVistas, Priority.ALWAYS);
        }
        if (admin)
            barraVistas.getChildren().addAll(
                resolver("Etiquetas por área", "mdi2t-tag-multiple-outline", "productos", "etiquetas"),
                resolver("Resguardos en lote", "mdi2c-clipboard-multiple-outline", "resguardos", "lote"));
        contenido = new StackPane(tablaAreas, tabla);
        vistas.selectedToggleProperty().addListener((obs, antes, ahora) -> {
            if (ahora == null) { vistas.selectToggle(antes); return; }   // one stays selected
            boolean areas = ahora == porAreaBtn;
            tablaAreas.setVisible(areas); tablaAreas.setManaged(areas);
            tabla.setVisible(!areas);     tabla.setManaged(!areas);
            ayuda.setText(areas ? "Doble clic en un área para ver sus bienes en Bienes"
                                : "Doble clic en un bien para ver su detalle");
        });
        vistas.selectToggle(porBienBtn);
    }

    private static javafx.scene.control.Button resolver(String texto, String icono, String vista, String abrir) {
        javafx.scene.control.Button b = new javafx.scene.control.Button(texto, new org.kordamp.ikonli.javafx.FontIcon(icono));
        b.getStyleClass().add("btn-secondary");
        b.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        b.setOnAction(e -> {
            com.sibim.session.NavigationContext.setPendingAbrir(abrir);
            MainController mc = MainController.getInstance();
            if (mc != null) mc.navigateToView(vista);
        });
        return b;
    }

    /** The two tables, one on top of the other; the chosen view is the visible one. */
    javafx.scene.Node contenido() { return contenido; }

    /** "Por área / Por bien" chips, for the panel's toolbar. */
    javafx.scene.Node barraVistas() { return barraVistas; }

    List<TableView<?>> tablas() { return List.of(tabla, tablaAreas); }

    /** @param q the search text, blank when not searching
     *  @return how many pendientes match */
    int mostrar(List<Pendiente> todos, String q) {
        com.sibim.util.Busqueda busca = com.sibim.util.Busqueda.de(q);
        List<Pendiente> visibles = q.isBlank() ? todos : todos.stream()
            .filter(x -> busca.enBien(x.producto()) || busca.en(x.producto().getArea())).toList();
        tabla.setPlaceholder(q.isBlank() || todos.isEmpty() ? okPlaceholder.get() : EmptyStateUtil.buildSearch(q));
        tabla.getItems().setAll(enOrden(visibles, com.sibim.session.Permisos.editaFichaCompleta()));
        tablaAreas.getItems().setAll(porArea(visibles));
        // A single área has nothing to group: one row per bien and no chips to switch.
        boolean variasAreas = deVariasAreas(todos);
        for (ToggleButton b : List.of(porAreaBtn, porBienBtn)) { b.setVisible(variasAreas); b.setManaged(variasAreas); }
        // Nor does the column say anything: the same área on every row, and the names came out cut.
        if (!todos.isEmpty()) tabla.getColumns().stream().filter(c -> COL_AREA.equals(c.getId())).forEach(c -> c.setVisible(variasAreas));
        boolean hayEtiquetas = contar(todos, SIN_ETIQUETAR) > 0;
        confirmar.setVisible(hayEtiquetas); confirmar.setManaged(hayEtiquetas);
        if (!variasAreas) vistas.selectToggle(porBienBtn);
        // Until the user picks a view, a long list opens grouped by área.
        else if (!vistaElegida) vistas.selectToggle(todos.size() > UMBRAL_POR_AREA ? porAreaBtn : porBienBtn);
        return visibles.size();
    }

    private static TableView<PorArea> buildTablaAreas(Consumer<String> abrirArea) {
        TableView<PorArea> t = new TableView<>();
        t.getStyleClass().add("data-table");
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        t.setId("tablePatrimonialesPorArea");
        TableColumn<PorArea, String> cArea = new TableColumn<>("Área");
        cArea.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().area()));
        cArea.setPrefWidth(340);
        com.sibim.util.CeldaArea.instalar(cArea, "mdi2o-office-building-outline");
        TableColumn<PorArea, Number> cBienes = new TableColumn<>("Bienes con pendientes");
        cBienes.setCellValueFactory(c -> new javafx.beans.property.SimpleLongProperty(c.getValue().bienes()));
        TableColumn<PorArea, Number> cSinRes = new TableColumn<>("Sin resguardo");
        cSinRes.setCellValueFactory(c -> new javafx.beans.property.SimpleLongProperty(c.getValue().sinResguardo()));
        TableColumn<PorArea, Number> cResg = new TableColumn<>("Sin resguardante");
        cResg.setCellValueFactory(c -> new javafx.beans.property.SimpleLongProperty(c.getValue().sinResguardante()));
        TableColumn<PorArea, Number> cEtiq = new TableColumn<>("Sin etiquetar");
        cEtiq.setCellValueFactory(c -> new javafx.beans.property.SimpleLongProperty(c.getValue().sinEtiquetar()));
        t.getColumns().addAll(java.util.List.of(cArea, cBienes, cSinRes, cResg, cEtiq));
        // The icons the other tables give the same columns (11-dic-2026: these had none).
        com.sibim.util.ConIconos.titulo(cArea, "mdi2o-office-building-outline");
        com.sibim.util.ConIconos.titulo(cBienes, "mdi2p-package-variant");
        com.sibim.util.ConIconos.titulo(cSinRes, "mdi2c-clipboard-alert-outline");
        com.sibim.util.ConIconos.titulo(cResg, "mdi2a-account-question-outline");
        com.sibim.util.ConIconos.titulo(cEtiq, "mdi2t-tag-off-outline");
        t.setOnMouseClicked(e -> {
            PorArea sel = t.getSelectionModel().getSelectedItem();
            if (e.getClickCount() == 2 && sel != null) abrirArea.accept(sel.area());
        });
        t.setOnKeyPressed(e -> {
            PorArea sel = t.getSelectionModel().getSelectedItem();
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER && sel != null) { abrirArea.accept(sel.area()); e.consume(); }
        });
        return t;
    }

    /** What is missing, in a pill with its drawing: Patrimonio's in amber, the label in gray. */
    private static Label pastilla(String falta) {
        Label l = new Label(falta);
        l.getStyleClass().setAll("label", "cell-badge", SIN_ETIQUETAR.equals(falta) ? "cell-badge-muted" : "cell-badge-warning");
        l.setMinWidth(Region.USE_PREF_SIZE);
        com.sibim.util.ConIconos.pastilla(l, switch (falta) {
            case SIN_RESGUARDO -> "mdi2f-file-alert-outline";
            case SIN_RESGUARDANTE -> "mdi2a-account-question-outline";
            default -> "mdi2t-tag-off-outline";
        });
        return l;
    }

    private static TableView<Pendiente> buildTable(Consumer<Producto> abrirBien) {
        TableView<Pendiente> table = new TableView<>();
        table.getStyleClass().add("data-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setId("tablePatrimoniales");

        TableColumn<Pendiente, String> colNombre = new TableColumn<>("Bien");
        colNombre.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().producto().getNombre()));
        colNombre.setPrefWidth(300);
        // The icon of its categoría and its número below, as the other tables of this screen: it was
        // the only one with four columns of plain text (12-dic-2026).
        AlertasColumnSetup.bienConCategoria(colNombre, Pendiente::producto);
        TableColumn<Pendiente, String> colCodigo = new TableColumn<>("Código");
        colCodigo.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().producto().getCodigo()));
        colCodigo.setPrefWidth(110);
        colCodigo.setVisible(false);   // under its name; in the table's ⋮, as in Garantías
        TableColumn<Pendiente, String> colArea = new TableColumn<>("Área");
        colArea.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().producto().getArea()));
        colArea.setPrefWidth(200);
        colArea.setId(COL_AREA);
        com.sibim.util.CeldaArea.instalar(colArea, "mdi2o-office-building-outline");
        // Whom to ask for it: the label is on the desk of whoever has the bien.
        TableColumn<Pendiente, String> colQuien = new TableColumn<>("Quién lo tiene");
        colQuien.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().producto().getResguardante()));
        com.sibim.util.CeldaDosLineas.instalar(colQuien, x -> {
            Producto p = x.producto();
            String quien = p.getResguardante() == null || p.getResguardante().isBlank() ? null : p.getResguardante();
            return com.sibim.util.CeldaDosLineas.Lineas.de(quien == null ? "Nadie todavía" : quien,
                    p.getUbicacion() == null || p.getUbicacion().isBlank() ? null : p.getUbicacion())
                .conIniciales(quien);
        }, false);
        colQuien.setPrefWidth(230);
        TableColumn<Pendiente, String> colFalta = new TableColumn<>("Qué falta");
        colFalta.setCellValueFactory(c -> new javafx.beans.property.SimpleStringProperty(c.getValue().falta()));
        colFalta.setPrefWidth(230);
        colFalta.setCellFactory(c -> new TableCell<>() {
            private final FlowPane pastillas = new FlowPane(6, 4);
            { pastillas.setAlignment(javafx.geometry.Pos.CENTER_LEFT); pastillas.setPrefWrapLength(220); pastillas.setPadding(new javafx.geometry.Insets(4, 0, 4, 0)); }
            @Override protected void updateItem(String falta, boolean empty) {
                super.updateItem(falta, empty);
                setText(null);
                setAccessibleText(empty ? null : falta);
                if (empty || falta == null) { setGraphic(null); return; }
                pastillas.getChildren().setAll(java.util.Arrays.stream(falta.split(" · "))
                    .map(AlertasPatrimonialesSection::pastilla).toList());
                setGraphic(pastillas);
            }
        });
        table.setTableMenuButtonVisible(true);
        table.getColumns().addAll(java.util.List.of(colNombre, colCodigo, colArea, colQuien, colFalta));
        com.sibim.util.ConIconos.titulo(colQuien, "mdi2a-account-outline");
        com.sibim.util.ConIconos.titulo(colNombre, "mdi2c-cube-outline");
        com.sibim.util.ConIconos.titulo(colCodigo, "mdi2b-barcode");
        com.sibim.util.ConIconos.titulo(colArea, "mdi2o-office-building-outline");
        com.sibim.util.ConIconos.titulo(colFalta, "mdi2a-alert-circle-outline");

        table.setOnMouseClicked(e -> {
            Pendiente sel = table.getSelectionModel().getSelectedItem();
            if (e.getClickCount() == 2 && sel != null) abrirBien.accept(sel.producto());
        });
        table.setOnKeyPressed(e -> {
            Pendiente sel = table.getSelectionModel().getSelectedItem();
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER && sel != null) { abrirBien.accept(sel.producto()); e.consume(); }
        });
        return table;
    }
}
