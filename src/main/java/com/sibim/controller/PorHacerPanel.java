package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.service.CalidadDatosService;
import com.sibim.service.CalidadDatosService.PorHacer;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.NavigationContext;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.DialogUtil;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Inicio, for Patrimonio: what the inventory still needs, with its real count and one
 *  click to the screen that fixes it. Those screens live under "Más", and nothing said
 *  there was anything to do in them. The áreas have "Pendientes de tu área" instead. */
final class PorHacerPanel {

    private record Datos(List<Producto> bienes, List<Resguardo> resguardos, Set<String> distintas, Map<String, String> config,
                         int solicitudesBaja, int altas, int datosAreas, int pcsAtrasadas, int separaciones,
                         int areasSinEntrar) {}

    private final VBox seccion;

    PorHacerPanel(VBox seccion) {
        this.seccion = seccion;
        CalidadDatosService calidad = new CalidadDatosService();
        // Worked out in the background too, not only read: with the factura and «Lo seguro» cards
        // (24-nov-2026) it takes some 2 s over 2,962 bienes, and on the FX thread Inicio froze that long.
        DialogUtil.runAsync(
            () -> {
                List<Producto> bienes = new ProductoService().getAll();
                Datos d = new Datos(bienes, new ResguardoService().getAll(),
                    calidad.personasDistintas(), new ConfiguracionRepository().findAll(), solicitudesBaja(), altas(), datosAreas(), pcsAtrasadas(),
                    separacionesPorCerrar(), areasSinEntrar(bienes));
                return conEquipos(d.pcsAtrasadas(), conAreas(d.areasSinEntrar(), conSeparaciones(d.separaciones(),
                    conSolicitudes(d.solicitudesBaja(), conAltas(d.altas(), conDatos(d.datosAreas(),
                        CalidadDatosService.porHacer(d.bienes(), d.resguardos(), d.distintas(), d.config())))))));
            },
            this::pintar,
            e -> { /* It is a shortcut: without it, Inicio is what it was. */ });
    }

    /** The solicitudes de baja the áreas sent (5-nov-2026); 0 offline, in the demo or if they can't be counted. */
    private static int solicitudesBaja() {
        try {
            return new com.sibim.service.SolicitudService().countPendientes(com.sibim.model.Solicitud.TIPO_BAJA);
        } catch (Exception e) {
            return 0;
        }
    }

    /** The bienes the secretarías gave de alta, for Patrimonio to look over (8-dic-2026); 0 offline,
     *  in the demo or if they can't be counted. */
    private static int altas() {
        try {
            return new com.sibim.service.SolicitudService().countPendientes(com.sibim.model.Solicitud.TIPO_ALTA);
        } catch (Exception e) {
            return 0;
        }
    }

    /** The bienes whose marca, modelo, serie or color an área wrote (17-dic-2026); 0 offline, in the
     *  demo or if they can't be counted. */
    private static int datosAreas() {
        try {
            return new com.sibim.service.SolicitudService().bienesConDatosPorPoner();
        } catch (Exception e) {
            return 0;
        }
    }

    /** PCs used in the last 60 days that still run an older SIBIM; 0 if it can't be told. */
    private static int pcsAtrasadas() {
        try {
            return new com.sibim.service.AccesosEquipoService()
                .desactualizados(com.sibim.util.UpdateChecker.currentVersion(), 60).size();
        } catch (Exception e) {
            return 0;
        }
    }

    /** The transfers of «Separar área» still «Por recibir» (11-dic-2026: 75 of 7 and 13-nov): nobody signs
     *  an acuse for them, they are closed «sin entrega física». 0 offline or if they can't be counted. */
    private static int separacionesPorCerrar() {
        try {
            return (int) new com.sibim.service.MovimientoService().getPorRecibir().stream()
                .filter(com.sibim.service.MovimientoService::esSeparacion).count();
        } catch (Exception e) {
            return 0;
        }
    }

    /** The áreas with bienes that have never entered; 0 offline or if they can't be counted. */
    private static int areasSinEntrar(List<Producto> bienes) {
        try {
            return new com.sibim.service.AvanceAreasService().areasSinEntrar(bienes);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Opens «Avance de las áreas», where «Avisarles» writes the message for them. */
    static List<PorHacer> conAreas(int n, List<PorHacer> resto) {
        if (n <= 0) return resto;
        List<PorHacer> todo = new java.util.ArrayList<>(resto);
        todo.add(new PorHacer(n, n == 1 ? "área que todavía no entra a SIBIM a revisar sus bienes" : "áreas que todavía no entran a SIBIM a revisar sus bienes",
            "Avisarles", "organigrama", "avance"));
        return todo;
    }

    static List<PorHacer> conSeparaciones(int n, List<PorHacer> resto) {
        if (n <= 0) return resto;
        List<PorHacer> todo = new java.util.ArrayList<>(resto);
        todo.add(new PorHacer(n, n == 1 ? "bien de un área separada por cerrar «sin entrega física»" : "bienes de áreas separadas por cerrar «sin entrega física»",
            "Cerrarlos", "movimientos", "por-recibir"));
        return todo;
    }

    /** Last: it is fixed by publishing the update, not in the inventory. */
    static List<PorHacer> conEquipos(int n, List<PorHacer> resto) {
        if (n <= 0) return resto;
        List<PorHacer> todo = new java.util.ArrayList<>(resto);
        todo.add(new PorHacer(n, n == 1 ? "computadora con una versión anterior de SIBIM" : "computadoras con una versión anterior de SIBIM",
            "Ver equipos", "configuracion", "equipos"));
        return todo;
    }

    /** An área waiting for an answer goes first. */
    static List<PorHacer> conSolicitudes(int n, List<PorHacer> resto) {
        if (n <= 0) return resto;
        List<PorHacer> todo = new java.util.ArrayList<>();
        todo.add(new PorHacer(n, n == 1 ? "solicitud de baja de un área por revisar" : "solicitudes de baja de las áreas por revisar",
            "Revisar solicitudes", "bajas", "solicitudes"));
        todo.addAll(resto);
        return todo;
    }

    /** A bien a secretaría registered goes in «Atiende primero», after the solicitudes de baja. */
    static List<PorHacer> conAltas(int n, List<PorHacer> resto) {
        if (n <= 0) return resto;
        List<PorHacer> todo = new java.util.ArrayList<>();
        todo.add(new PorHacer(n, n == 1 ? "bien nuevo de una secretaría por revisar" : "bienes nuevos de las secretarías por revisar",
            "Revisarlos", "productos", "altas"));
        todo.addAll(resto);
        return todo;
    }

    /** What an área wrote of a bien it has (17-dic-2026): one click and it is on the bien. */
    static List<PorHacer> conDatos(int n, List<PorHacer> resto) {
        if (n <= 0) return resto;
        List<PorHacer> todo = new java.util.ArrayList<>();
        todo.add(new PorHacer(n, n == 1 ? "bien con marca, modelo, serie o color que escribió su área"
                                        : "bienes con marca, modelo, serie o color que escribieron sus áreas",
            "Ponerlos", "productos", "datosareas"));
        todo.addAll(resto);
        return todo;
    }

    private void pintar(List<PorHacer> lista) {
        seccion.getChildren().clear();
        boolean hay = !lista.isEmpty();
        seccion.setVisible(hay);
        seccion.setManaged(hay);
        if (!hay) return;

        Label titulo = new Label("POR HACER");
        titulo.getStyleClass().add("dash-section-label");
        Label pista = new Label("Lo que le falta al inventario: da clic para resolverlo");
        pista.getStyleClass().add("muted-sm");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        Button plegar = new Button();
        plegar.getStyleClass().add("btn-ghost");
        plegar.setGraphic(new FontIcon("mdi2c-chevron-up"));
        HBox encabezado = new HBox(10, titulo, pista, hueco, plegar);
        encabezado.setAlignment(Pos.CENTER_LEFT);

        // By kind of work and in the order it is best done, the first one marked
        // (12-nov-2026: fifteen cards of the same weight and no order; «2 proveedores»,
        // a minute's work, looked like «2,960 sin etiquetar», weeks of it).
        VBox cuerpo = enColumnas() ? columnas(lista) : null;
        if (cuerpo != null) {
            DialogUtil.makeCollapsible("inicio.porhacer.colapsado", plegar, cuerpo, "Mostrar", "Ocultar");
            decirLoPrimero(pista, cuerpo, lista);
            seccion.getChildren().setAll(encabezado, cuerpo);
            return;
        }
        cuerpo = new VBox(6);
        boolean primera = true;
        for (Grupo g : Grupo.values()) {
            List<PorHacer> deEste = lista.stream().filter(p -> grupo(p) == g)
                .sorted(java.util.Comparator.comparingInt(PorHacerPanel::orden)).toList();
            if (deEste.isEmpty()) continue;
            Label nombre = new Label(g.titulo);
            nombre.getStyleClass().add("por-hacer-grupo");
            HBox fila = new HBox(8, nombre);
            if (g.pista != null) {
                Label pistaGrupo = new Label(g.pista);
                pistaGrupo.getStyleClass().add("muted-sm");
                fila.getChildren().add(pistaGrupo);
            }
            fila.setAlignment(Pos.CENTER_LEFT);
            FlowPane tarjetas = new FlowPane(10, 10);
            List<javafx.scene.Node> deLaFila = new java.util.ArrayList<>();
            for (PorHacer p : deEste) {
                VBox t = tarjeta(p);
                if (primera) {
                    Label empieza = new Label("Empieza aquí");
                    empieza.getStyleClass().add("dash-section-badge");
                    t.getChildren().add(0, empieza);
                    primera = false;
                }
                deLaFila.add(t);
            }
            conVerMas(tarjetas, g, deLaFila);
            if (!cuerpo.getChildren().isEmpty()) fila.setPadding(new javafx.geometry.Insets(6, 0, 0, 0));
            cuerpo.getChildren().addAll(fila, tarjetas);
        }
        DialogUtil.makeCollapsible("inicio.porhacer.colapsado", plegar, cuerpo, "Mostrar", "Ocultar");
        decirLoPrimero(pista, cuerpo, lista);
        seccion.getChildren().setAll(encabezado, cuerpo);
    }

    /** Folded — as it starts on a laptop of 1366×768 — the title line says what is first and how
     *  much more there is: an área's aviso waiting for an answer was behind «Mostrar» (12-dic-2026). */
    private static void decirLoPrimero(Label pista, VBox cuerpo, List<PorHacer> lista) {
        pista.setMinWidth(0);
        pista.textProperty().bind(javafx.beans.binding.Bindings.when(cuerpo.visibleProperty())
            .then("Lo que le falta al inventario: da clic para resolverlo").otherwise(plegada(lista)));
    }

    /** «Lo primero: 3 bienes sin resguardante · y 11 cosas más». */
    static String plegada(List<PorHacer> lista) {
        PorHacer p = lista.stream().min(java.util.Comparator.comparing(PorHacerPanel::grupo)
            .thenComparingInt(PorHacerPanel::orden)).orElseThrow();
        int mas = lista.size() - 1;
        return "Lo primero: " + com.sibim.util.FormatUtils.miles(p.cantidad()) + " " + p.titulo()
            + (mas == 0 ? "" : " · y " + com.sibim.util.FormatUtils.plural(mas, "cosa más", "cosas más"));
    }

    /** On a wide screen the kinds go side by side, each a column of rows (17-nov-2026: the cards of
     *  205 px left most of each row empty, «Se arreglan en un momento» was one card on a whole row
     *  and the inventory's numbers fell below the first screen). */
    static boolean enColumnas() {
        return javafx.stage.Screen.getPrimary().getVisualBounds().getWidth()
            >= 1280 + 220 * com.sibim.util.AccessibilityUtils.getTextScaleIndex();
    }

    /** «Atiende primero» across the top, then one column per kind, «Empieza aquí» on the first. */
    private static VBox columnas(List<PorHacer> lista) {
        VBox cuerpo = new VBox(10);
        boolean[] primera = { true };
        List<PorHacer> urgentes = lista.stream().filter(p -> grupo(p) == Grupo.PRIMERO)
            .sorted(java.util.Comparator.comparingInt(PorHacerPanel::orden)).toList();
        if (!urgentes.isEmpty()) {
            Label nombre = new Label(Grupo.PRIMERO.titulo);
            nombre.getStyleClass().add("por-hacer-grupo");
            FlowPane filas = new FlowPane(10, 10);
            for (PorHacer p : urgentes) filas.getChildren().add(fila(p, primera, 330));
            cuerpo.getChildren().addAll(nombre, filas);
        }
        javafx.scene.layout.GridPane cols = new javafx.scene.layout.GridPane();
        cols.setHgap(14);
        int c = 0;
        for (Grupo g : Grupo.values()) {
            if (g == Grupo.PRIMERO) continue;
            List<PorHacer> deEste = lista.stream().filter(p -> grupo(p) == g)
                .sorted(java.util.Comparator.comparingInt(PorHacerPanel::orden)).toList();
            if (deEste.isEmpty()) continue;
            Label nombre = new Label(g.titulo);
            nombre.getStyleClass().add("por-hacer-grupo");
            VBox col = new VBox(6, nombre);
            if (g.pista != null) {
                Label pistaGrupo = new Label(g.pista);
                pistaGrupo.getStyleClass().add("muted-sm");
                pistaGrupo.setWrapText(true);
                pistaGrupo.setMinHeight(Region.USE_PREF_SIZE);
                col.getChildren().add(pistaGrupo);
            }
            conVerMas(col, g, deEste.stream().<javafx.scene.Node>map(p -> fila(p, primera, -1)).toList());
            cols.add(col, c++, 0);
            javafx.scene.layout.GridPane.setValignment(col, javafx.geometry.VPos.TOP);
        }
        for (int i = 0; i < c; i++) {
            javafx.scene.layout.ColumnConstraints cc = new javafx.scene.layout.ColumnConstraints();
            cc.setPercentWidth(100.0 / c);
            cc.setHgrow(Priority.ALWAYS);
            cols.getColumnConstraints().add(cc);
        }
        if (c > 0) cuerpo.getChildren().add(cols);
        return cuerpo;
    }

    /** How many tasks of a kind show before «Ver N más» (19-nov-2026: «Se arreglan en un momento»
     *  had 9 and pushed the inventory's numbers far down). One more than this shows whole. */
    static final int A_LA_VISTA = 4;
    private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userNodeForPackage(DialogUtil.class);

    /** How many of {@code total} tasks show at first, unless the kind was left open. */
    static int aLaVista(int total, boolean abierta) {
        return abierta || total <= A_LA_VISTA + 1 ? total : A_LA_VISTA;
    }

    /** The first tasks of a kind and «Ver N más» / «Ver menos» for the rest, remembered per kind. */
    private static void conVerMas(javafx.scene.layout.Pane caja, Grupo g, List<javafx.scene.Node> tareas) {
        String clave = "inicio.porhacer.todas." + g.name();
        int n = aLaVista(tareas.size(), false);
        if (n == tareas.size()) { caja.getChildren().addAll(tareas); return; }
        List<javafx.scene.Node> resto = tareas.subList(n, tareas.size());
        caja.getChildren().addAll(tareas.subList(0, n));
        javafx.scene.control.Hyperlink mas = new javafx.scene.control.Hyperlink();
        mas.getStyleClass().add("por-hacer-mas");
        Runnable pintar = () -> {
            boolean abierta = PREFS.getBoolean(clave, false);
            caja.getChildren().removeAll(resto);
            if (abierta) caja.getChildren().addAll(caja.getChildren().indexOf(mas), resto);
            mas.setText(abierta ? "Ver menos" : "Ver " + resto.size() + " más");
        };
        caja.getChildren().add(mas);
        mas.setOnAction(e -> {
            PREFS.putBoolean(clave, !PREFS.getBoolean(clave, false));
            pintar.run();
        });
        pintar.run();
    }

    /** One task as a row: its number on the left, what it is and what to do on the right. */
    private static HBox fila(PorHacer p, boolean[] primera, double ancho) {
        Label numero = new Label(String.format("%,d", p.cantidad()));
        numero.getStyleClass().add("por-hacer-numero");
        numero.setMinWidth(Region.USE_PREF_SIZE);
        StackPane caja = new StackPane(numero);
        caja.getStyleClass().add("por-hacer-fila-numero");
        Label que = new Label(p.titulo());
        que.getStyleClass().add("por-hacer-titulo");
        que.setWrapText(true);
        que.setMinHeight(Region.USE_PREF_SIZE);
        Label ir = new Label(p.accion() + " →");
        ir.getStyleClass().add("por-hacer-accion");
        VBox texto = new VBox(2, que, ir);
        if (primera[0]) {
            Label empieza = new Label("Empieza aquí");
            empieza.getStyleClass().add("dash-section-badge");
            texto.getChildren().add(0, empieza);
            primera[0] = false;
        }
        HBox.setHgrow(texto, Priority.ALWAYS);
        HBox t = new HBox(12, caja, texto);
        t.setAlignment(Pos.CENTER_LEFT);
        t.getStyleClass().addAll("quick-action-card", "por-hacer-fila");
        if (ancho > 0) { t.setPrefWidth(ancho); t.setMaxWidth(ancho); } else t.setMaxWidth(Double.MAX_VALUE);
        t.setOnMouseClicked(e -> abrir(p));
        AccessibilityUtils.asButton(t, p.cantidad() + " " + p.titulo() + ": " + p.accion());
        return t;
    }

    /** The kinds of «Por hacer», in the order they are best done. */
    enum Grupo {
        PRIMERO("Atiende primero", null),
        RAPIDO("Se arreglan en un momento", "SIBIM te propone el cambio; tú lo revisas y lo confirmas"),
        CAPTURA("Por capturar", "Con la factura o el bien a la vista"),
        SEGUIMIENTO("Para seguir", "Avanzan con las áreas, los vehículos y las computadoras");

        final String titulo, pista;
        Grupo(String titulo, String pista) { this.titulo = titulo; this.pista = pista; }
    }

    static Grupo grupo(PorHacer p) {
        String a = p.abrir();
        // The late backup, an área waiting for an answer, bienes an área says aren't its own.
        if (a == null || "solicitudes".equals(a) || "altas".equals(a) || "datosareas".equals(a) || "observados".equals(a)) return Grupo.PRIMERO;
        if (a.startsWith("completar:") || Set.of("formatos", "titulares", "facturascarpeta", "porfactura", "grupos", "fotoscarpeta").contains(a)) return Grupo.CAPTURA;
        if (Set.of("lote", "juntar", "etiquetas", "vehiculos", "por-recibir", "equipos", "avance").contains(a)) return Grupo.SEGUIMIENTO;
        return Grupo.RAPIDO;
    }

    /** Inside a kind: what SIBIM does without a doubt first (the folio fiscal to its place among it,
     *  because then «misma factura» copies more), then what is reviewed. */
    private static final List<String> ORDEN = List.of("solicitudes", "altas", "datosareas", "observados", "seguro", "proveedores", "mismonombre", "factura",
        "costos", "vidaiguales", "residual", "unir", "titulos", "series", "siacorrepetidas", "facturascarpeta", "porfactura", "grupos", "completar:FOLIO_REVISAR", "formatos", "titulares", "avance", "por-recibir", "lote", "juntar", "etiquetas", "vehiculos", "equipos");

    static int orden(PorHacer p) {
        int i = p.abrir() == null ? -1 : ORDEN.indexOf(p.abrir());
        return i < 0 ? (p.abrir() == null ? -1 : ORDEN.size()) : i;
    }

    private static VBox tarjeta(PorHacer p) {
        Label numero = new Label(String.format("%,d", p.cantidad()));
        numero.getStyleClass().add("por-hacer-numero");
        Label que = new Label(p.titulo());
        que.getStyleClass().add("por-hacer-titulo");
        que.setWrapText(true);
        Label ir = new Label(p.accion() + " →");
        ir.getStyleClass().add("por-hacer-accion");
        VBox t = new VBox(2, numero, que, ir);
        t.getStyleClass().addAll("quick-action-card", "por-hacer-tarjeta");
        t.setOnMouseClicked(e -> abrir(p));
        AccessibilityUtils.asButton(t, p.cantidad() + " " + p.titulo() + ": " + p.accion());
        return t;
    }

    private static void abrir(PorHacer p) {
        // Movimientos reads what to open from its own field (as the campana does).
        if (p.abrir() != null && "movimientos".equals(p.vista())) NavigationContext.setPendingAccionMovimientos(p.abrir());
        else if (p.abrir() != null) NavigationContext.setPendingAbrir(p.abrir());
        MainController mc = MainController.getInstance();
        if (mc != null) mc.navigateToView(p.vista());
    }
}
