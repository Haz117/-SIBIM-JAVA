package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.FormularioPdf;
import com.sibim.model.Producto;
import com.sibim.service.FormularioPdfService;
import com.sibim.service.FormularioPdfService.Campo;
import com.sibim.service.FormularioPdfService.Dato;
import com.sibim.service.FormularioPdfService.Tipo;
import com.sibim.service.ProductoService;
import com.sibim.session.SessionManager;
import com.sibim.util.AppColors;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.MensajeError;
import com.sibim.util.NotificacionUtil;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import org.kordamp.ikonli.javafx.FontIcon;

import java.io.File;
import java.util.*;

/**
 * «Formularios PDF» (10-dic-2026: «agrega PDF con campos AcroForms, como para trámites; el
 * objetivo es llenar los PDF desde el sistema»). On the left, the forms; on the right, the fields
 * of the one chosen and what fills each («Se llena con»). Recursos Materiales y Patrimonio adds,
 * changes and removes them; everyone fills them with their bienes: one copy per bien, in one PDF.
 */
public final class FormulariosPdfDialog {

    /** One choice of «Se llena con»: its regla and what it says. */
    record Opcion(String regla, String texto, String grupo) {
        @Override public String toString() { return texto; }
    }

    static final String EN_BLANCO = "", TEXTO_FIJO = "texto-fijo";

    private final List<Producto> bienes;
    private final FormularioPdfService service = new FormularioPdfService();
    private final boolean puedeCambiar = SessionManager.isAdmin();
    private final ObservableList<FormularioPdf> formularios = FXCollections.observableArrayList();
    private final Map<String, List<Campo>> camposDe = new HashMap<>();
    private final Map<String, Map<String, String>> guardados = new HashMap<>();
    private final Map<String, String> nombresGuardados = new HashMap<>();

    private Dialog<ButtonType> dlg;
    private ListView<FormularioPdf> lista;
    private final StackPane derecha = new StackPane();
    private Button guardar, llenar, sinBien, quitar;
    private final CheckBox editable = new CheckBox("Dejar los campos para corregir a mano");
    private Label resumen;

    private FormulariosPdfDialog(List<Producto> bienes) {
        this.bienes = bienes == null ? List.of() : List.copyOf(bienes);
    }

    /** Opens the window; {@code bienes} (may be empty) are the ones it fills with. */
    public static void abrir(Scene escena, List<Producto> bienes) {
        new FormulariosPdfDialog(bienes).mostrar(escena);
    }

    private void mostrar(Scene escena) {
        dlg = new Dialog<>();
        DialogUtil.applyOwner(dlg);
        dlg.setTitle("Formularios PDF");
        ButtonType tLlenar = new ButtonType("Llenar", ButtonBar.ButtonData.OK_DONE);
        ButtonType tSinBien = new ButtonType("Llenar sin bien", ButtonBar.ButtonData.OTHER);
        dlg.getDialogPane().getButtonTypes().addAll(tSinBien, tLlenar, ButtonType.CLOSE);
        DialogUtil.applyStylesheet(dlg.getDialogPane());
        javafx.geometry.Rectangle2D pantalla = javafx.stage.Screen.getPrimary().getVisualBounds();
        dlg.getDialogPane().setPrefSize(Math.min(1120, pantalla.getWidth() * 0.94), Math.min(760, pantalla.getHeight() * 0.9));
        dlg.setResizable(true);

        HBox header = DialogUtil.gradientHeader("mdi2f-form-select", "Formularios PDF",
            bienes.isEmpty()
                ? "PDF con campos para llenar (como los de trámites): SIBIM los llena con los datos de cada bien"
                : "Llenar un formulario con " + (bienes.size() == 1 ? bienes.get(0).getCodigo()
                    : "los " + FormatUtils.plural(bienes.size(), "bien seleccionado", "bienes seleccionados")),
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        HBox cuerpo = new HBox(16, panelIzquierdo(), derecha);
        HBox.setHgrow(derecha, Priority.ALWAYS);
        VBox.setVgrow(cuerpo, Priority.ALWAYS);
        VBox todo = new VBox(12, header);
        if (DatabaseConfig.isOfflineMode()) {
            Label sin = new Label("Sin conexión: los formularios están en el servidor. Vuelve a abrir esta ventana con internet.");
            sin.getStyleClass().add("muted-sm");
            VBox.setMargin(sin, new Insets(0, 22, 0, 22));
            todo.getChildren().add(sin);
        }
        VBox.setMargin(cuerpo, new Insets(0, 22, 0, 22));
        editable.setAccessibleText("Dejar los campos para corregir a mano en el lector de PDF");
        Label comoSale = new Label("Sin marcar, lo escrito queda fijo en la hoja, para imprimir.");
        comoSale.getStyleClass().add("muted-sm");
        HBox abajo = new HBox(10, editable, comoSale);
        abajo.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(abajo, new Insets(0, 22, 0, 22));
        todo.getChildren().addAll(cuerpo, abajo);
        dlg.getDialogPane().setContent(todo);

        llenar = (Button) dlg.getDialogPane().lookupButton(tLlenar);
        llenar.getStyleClass().add("btn-primary");
        llenar.setGraphic(new FontIcon("mdi2f-file-pdf-box"));
        llenar.addEventFilter(ActionEvent.ACTION, e -> { e.consume(); onLlenar(false); });
        sinBien = (Button) dlg.getDialogPane().lookupButton(tSinBien);
        sinBien.getStyleClass().add("btn-secondary");
        sinBien.setTooltip(new Tooltip("Una copia solo con los datos del municipio y la fecha, sin los de un bien"));
        sinBien.addEventFilter(ActionEvent.ACTION, e -> { e.consume(); onLlenar(true); });
        sinBien.setVisible(bienes.isEmpty());
        sinBien.setManaged(bienes.isEmpty());
        Button cerrar = (Button) dlg.getDialogPane().lookupButton(ButtonType.CLOSE);
        cerrar.setText("Cerrar");
        cerrar.addEventFilter(ActionEvent.ACTION, e -> { if (!puedeCerrar()) e.consume(); });
        dlg.setOnCloseRequest(e -> { if (!puedeCerrar()) e.consume(); });
        editable.setSelected(true);
        editable.setTooltip(new Tooltip("Marcado: el PDF sale con sus campos, para corregir o completar en el lector de PDF.\n"
            + "Sin marcar: lo escrito queda fijo en la hoja, para imprimir."));

        dlg.getDialogPane().getProperties().put(FormulariosPdfDialog.class, this);   // the tests reach it here
        pintarVacio();
        cargar(null);
        actualizar();
        dlg.showAndWait();
    }

    // ── The forms (left) ───────────────────────────────────────────────────────

    private Node panelIzquierdo() {
        Label t = new Label("Formularios");
        t.getStyleClass().add("formatos-dato-titulo");
        lista = new ListView<>(formularios);
        lista.setPlaceholder(new Label("Ninguno todavía"));
        lista.setCellFactory(v -> new ListCell<>() {
            @Override protected void updateItem(FormularioPdf f, boolean empty) {
                super.updateItem(f, empty);
                if (empty || f == null) { setText(null); setGraphic(null); return; }
                FontIcon i = new FontIcon("mdi2f-file-document-edit-outline");
                i.setIconSize(18);
                i.setIconColor(javafx.scene.paint.Color.web(AppColors.PRIMARY));
                Label n = new Label(f.getNombre() + (cambio(f) ? "  •" : ""));
                n.getStyleClass().add("formatos-dato-titulo");
                n.setWrapText(true);
                List<Campo> cs = camposDe.get(f.getId());
                Label d = new Label((cs != null ? FormatUtils.plural(cs.stream().filter(Campo::seLlena).count(), "campo", "campos") + " · " : "")
                    + "SIBIM llena " + f.camposQueLlena());
                d.getStyleClass().add("muted-sm");
                VBox textos = new VBox(1, n, d);
                HBox h = new HBox(8, i, textos);
                h.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(h);
                setAccessibleText(f.getNombre() + ", SIBIM llena " + f.camposQueLlena() + " campos");
            }
        });
        lista.getSelectionModel().selectedItemProperty().addListener((o, a, f) -> elegir(f));
        VBox.setVgrow(lista, Priority.ALWAYS);

        VBox panel = new VBox(8, t, lista);
        if (puedeCambiar) {
            Button agregar = new Button("Agregar PDF…");
            agregar.setGraphic(new FontIcon("mdi2p-plus"));
            agregar.getStyleClass().add("btn-secondary");
            agregar.setMaxWidth(Double.MAX_VALUE);
            agregar.setOnAction(e -> onAgregar());
            agregar.setDisable(DatabaseConfig.isOfflineMode());
            quitar = new Button("Quitar");
            quitar.setGraphic(new FontIcon("mdi2d-delete-outline"));
            quitar.getStyleClass().add("btn-ghost");
            quitar.setOnAction(e -> onQuitar());
            HBox.setHgrow(agregar, Priority.ALWAYS);
            HBox botones = new HBox(6, agregar, quitar);
            panel.getChildren().add(botones);
        }
        panel.setPrefWidth(270);
        panel.setMinWidth(230);
        panel.setMaxWidth(300);
        return panel;
    }

    /** Reads the list again (after adding or removing one), {@code elegirId} chosen. */
    void cargar(String elegirId) {
        DialogUtil.runAsync(service::todos,
            leidos -> {
                // 10-dic-2026: adding or removing one read the list again and lost, without asking,
                // what another had changed and not saved. The ones already here stay as they are.
                Map<String, FormularioPdf> yaEstan = new HashMap<>();
                for (FormularioPdf f : formularios) yaEstan.put(f.getId(), f);
                List<FormularioPdf> todos = new ArrayList<>();
                for (FormularioPdf f : leidos) {
                    FormularioPdf ya = yaEstan.get(f.getId());
                    if (ya != null) { todos.add(ya); continue; }
                    todos.add(f);
                    guardados.put(f.getId(), new LinkedHashMap<>(f.getCampos()));
                    nombresGuardados.put(f.getId(), f.getNombre());
                }
                Set<String> ids = new HashSet<>();
                for (FormularioPdf f : todos) ids.add(f.getId());
                guardados.keySet().retainAll(ids);
                nombresGuardados.keySet().retainAll(ids);
                camposDe.keySet().retainAll(ids);
                formularios.setAll(todos);
                FormularioPdf elegido = todos.stream().filter(f -> f.getId().equals(elegirId)).findFirst()
                    .orElse(todos.isEmpty() ? null : todos.get(0));
                if (elegido != null) lista.getSelectionModel().select(elegido);
                else pintarVacio();
                actualizar();
            },
            e -> {
                derecha.getChildren().setAll(aviso("mdi2a-alert-circle-outline", "No se pudieron leer los formularios",
                    MensajeError.de(e)));
                actualizar();
            });
    }

    private void elegir(FormularioPdf f) {
        if (f == null) { pintarVacio(); actualizar(); return; }
        List<Campo> cs = camposDe.get(f.getId());
        if (cs != null) { pintarDetalle(f, cs); actualizar(); return; }
        ProgressIndicator p = new ProgressIndicator();
        p.setMaxSize(36, 36);
        derecha.getChildren().setAll(p);
        DialogUtil.runAsync(() -> service.campos(f),
            leidos -> {
                camposDe.put(f.getId(), leidos);
                // A field the PDF has and the saved reglas don't: empty.
                Map<String, String> antes = guardados.computeIfAbsent(f.getId(), k -> new LinkedHashMap<>(f.getCampos()));
                for (Campo c : leidos) {
                    f.getCampos().putIfAbsent(c.nombre(), EN_BLANCO);
                    antes.putIfAbsent(c.nombre(), EN_BLANCO);
                }
                if (lista.getSelectionModel().getSelectedItem() == f) pintarDetalle(f, leidos);
                lista.refresh();
                actualizar();
            },
            e -> derecha.getChildren().setAll(aviso("mdi2a-alert-circle-outline", "No se pudo abrir este formulario",
                MensajeError.de(e))));
    }

    // ── The fields of one (right) ──────────────────────────────────────────────

    private void pintarVacio() {
        String detalle = puedeCambiar
            ? "Agrega el PDF de un trámite o formulario: uno de los que se pueden escribir en el lector de PDF, con cuadros "
                + "para escribir y casillas. SIBIM reconoce sus campos y propone con qué dato llenar cada uno."
            : "Recursos Materiales y Patrimonio agrega los formularios; aquí los llenas con tus bienes.";
        Node vacio = aviso("mdi2f-form-select", "Aún no hay formularios", detalle);
        // The first step right where the eye is, not only in the corner of the list (11-dic-2026).
        if (puedeCambiar && vacio instanceof VBox v) {
            Button agregar = new Button("Agregar PDF…", new FontIcon("mdi2p-plus"));
            agregar.getStyleClass().add("btn-primary");
            agregar.setOnAction(e -> onAgregar());
            agregar.setDisable(DatabaseConfig.isOfflineMode());
            v.getChildren().add(agregar);
            VBox.setMargin(agregar, new Insets(6, 0, 0, 0));
        }
        derecha.getChildren().setAll(vacio);
    }

    private Node aviso(String icono, String titulo, String texto) {
        // The icon in a circle, like the empty states of the tables (11-dic-2026: setIconSize lost
        // to the stylesheet and it came out 16 px and grey).
        FontIcon i = new FontIcon(icono);
        i.getStyleClass().add("empty-state-icon");
        StackPane circulo = new StackPane(i);
        circulo.getStyleClass().add("empty-state-icon-circle");
        circulo.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
        Label t = new Label(titulo);
        t.getStyleClass().add("empty-state-title");
        Label d = new Label(texto);
        d.getStyleClass().add("muted");
        d.setWrapText(true);
        d.setMaxWidth(460);
        d.setAlignment(Pos.CENTER);
        d.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox v = new VBox(10, circulo, t, d);
        v.setAlignment(Pos.CENTER);
        v.setPadding(new Insets(30));
        v.getStyleClass().add("avance-marco");
        return v;
    }

    private void pintarDetalle(FormularioPdf f, List<Campo> campos) {
        TextField nombre = new TextField(f.getNombre());
        nombre.getStyleClass().add("form-input");
        nombre.setPromptText("Nombre del formulario");
        nombre.setEditable(puedeCambiar);
        nombre.setAccessibleText("Nombre del formulario");
        nombre.textProperty().addListener((o, a, b) -> { f.setNombre(b); actualizar(); lista.refresh(); });
        HBox.setHgrow(nombre, Priority.ALWAYS);
        Button ver = new Button("Ver el PDF");
        ver.setGraphic(new FontIcon("mdi2e-eye-outline"));
        ver.getStyleClass().add("btn-secondary");
        ver.setTooltip(new Tooltip("El formulario como se subió, sin llenar"));
        ver.setOnAction(e -> DialogUtil.runAsync(() -> service.original(f),
            archivo -> DialogUtil.showExportResultDialog(dlg.getDialogPane().getScene(), archivo),
            ex -> NotificacionUtil.error(dlg.getDialogPane().getScene(), "No se pudo abrir el PDF: " + MensajeError.de(ex))));
        HBox arriba = new HBox(8, nombre, ver);
        arriba.setAlignment(Pos.CENTER_LEFT);
        if (puedeCambiar) {
            guardar = new Button("Guardar");
            guardar.setGraphic(new FontIcon("mdi2c-content-save-outline"));
            guardar.getStyleClass().add("btn-primary");
            guardar.setOnAction(e -> onGuardar());
            arriba.getChildren().add(guardar);
        } else {
            guardar = null;
        }

        resumen = new Label();
        resumen.getStyleClass().add("muted-sm");
        resumen.setWrapText(true);
        TextField buscar = new TextField();
        buscar.setPromptText("Buscar campo…");
        buscar.getStyleClass().add("search-field");
        buscar.setPrefWidth(240);
        buscar.setAccessibleText("Buscar campo");
        ToggleButton soloLlena = new ToggleButton("Solo los que llena SIBIM");
        soloLlena.getStyleClass().add("filter-chip");
        HBox barra = new HBox(10, buscar, soloLlena);
        com.sibim.util.ConIconos.campo(buscar, "mdi2m-magnify");
        barra.setAlignment(Pos.CENTER_LEFT);

        Map<Campo, Node> filas = new LinkedHashMap<>();
        for (Campo c : campos) filas.put(c, fila(f, c));
        VBox lineas = new VBox();
        lineas.getStyleClass().add("formatos-lista");
        ScrollPane scroll = new ScrollPane(lineas);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("avance-lista-scroll");
        VBox marco = new VBox(scroll);
        marco.getStyleClass().add("avance-marco");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox.setVgrow(marco, Priority.ALWAYS);
        Runnable pintar = () -> {
            String q = buscar.getText() == null ? "" : buscar.getText();
            lineas.getChildren().clear();
            filas.forEach((c, n) -> {
                String regla = f.getCampos().getOrDefault(c.nombre(), EN_BLANCO);
                boolean llena = regla != null && !regla.isBlank() && !FormularioPdf.TEXTO_FIJO.equals(regla);
                if (soloLlena.isSelected() && !llena) return;
                if (!q.isBlank() && !DialogUtil.coincide(c.titulo() + " " + c.nombre(), q)) return;
                lineas.getChildren().add(n);
            });
            if (lineas.getChildren().isEmpty()) {
                Label v = new Label(soloLlena.isSelected() && q.isBlank() ? "SIBIM no llena ningún campo todavía: elige en «Se llena con»"
                    : "Ningún campo coincide con la búsqueda");
                v.getStyleClass().add("muted");
                StackPane s = new StackPane(v);
                s.setPadding(new Insets(30));
                lineas.getChildren().add(s);
            }
            scroll.setVvalue(0);
        };
        buscar.textProperty().addListener((o, a, b) -> pintar.run());
        soloLlena.selectedProperty().addListener((o, a, b) -> pintar.run());
        pintar.run();

        VBox v = new VBox(10, arriba, resumen, barra, marco);
        VBox.setVgrow(v, Priority.ALWAYS);
        derecha.getChildren().setAll(v);
        StackPane.setAlignment(v, Pos.TOP_LEFT);
    }

    private Node fila(FormularioPdf f, Campo c) {
        FontIcon icono = new FontIcon(switch (c.tipo()) {
            case TEXTO -> "mdi2f-form-textbox";
            case CASILLA -> "mdi2c-checkbox-marked-outline";
            case OPCION -> "mdi2r-radiobox-marked";
            case LISTA -> "mdi2f-format-list-bulleted";
            case FIRMA -> "mdi2d-draw";
            case BOTON -> "mdi2g-gesture-tap-button";
        });
        icono.setIconSize(18);
        icono.setIconColor(javafx.scene.paint.Color.web(c.seLlena() ? AppColors.PRIMARY : "#64748B"));
        Label titulo = new Label(c.titulo().isBlank() ? c.nombre() : c.titulo());
        titulo.getStyleClass().add("formatos-dato-titulo");
        titulo.setWrapText(true);
        String nombreLegible = FormularioPdfService.plano(c.titulo()).equals(FormularioPdfService.plano(FormularioPdfService.legible(c.nombre())))
            ? null : FormularioPdfService.legible(c.nombre());
        Label det = new Label(c.tipo().nombre + " · hoja " + c.pagina()
            + (nombreLegible != null && !nombreLegible.isBlank() ? " · campo «" + nombreLegible + "»" : "")
            + (c.tipo() == Tipo.LISTA || c.tipo() == Tipo.OPCION ? " · " + String.join(", ", c.opciones()) : ""));
        det.getStyleClass().add("muted-sm");
        det.setWrapText(true);
        VBox izquierda = new VBox(2, titulo, det);
        izquierda.setMinWidth(220);
        HBox.setHgrow(izquierda, Priority.ALWAYS);

        Node control;
        if (!c.seLlena()) {
            Label no = new Label(c.tipo() == Tipo.FIRMA ? "No se llena: es para firmar" : "No se llena: es un botón");
            no.getStyleClass().add("muted-sm");
            control = no;
        } else {
            control = seLlenaCon(f, c);
        }
        HBox h = new HBox(14, icono, izquierda, control);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("formatos-fila");
        return h;
    }

    /** «Se llena con»: en blanco, a fixed text, or a dato of SIBIM. */
    private Node seLlenaCon(FormularioPdf f, Campo c) {
        List<Opcion> opciones = opciones(c);
        ComboBox<Opcion> combo = new ComboBox<>(FXCollections.observableArrayList(opciones));
        combo.setPrefWidth(290);
        combo.setVisibleRowCount(14);
        combo.setAccessibleText("Se llena con, campo " + c.titulo());
        combo.setCellFactory(v -> celda(true));
        combo.setButtonCell(celda(false));
        combo.setDisable(!puedeCambiar);
        TextField fijo = new TextField();
        fijo.setPromptText("Texto que siempre va");
        fijo.getStyleClass().add("form-input");
        fijo.setPrefWidth(200);
        fijo.setEditable(puedeCambiar);
        fijo.setAccessibleText("Texto fijo del campo " + c.titulo());

        String regla = f.getCampos().getOrDefault(c.nombre(), EN_BLANCO);
        Opcion actual = opciones.stream().filter(o -> Objects.equals(o.regla(), regla)).findFirst().orElse(null);
        if (actual == null && regla != null && regla.startsWith(FormularioPdf.TEXTO_FIJO) && c.tipo() == Tipo.TEXTO) {
            actual = opciones.stream().filter(o -> TEXTO_FIJO.equals(o.regla())).findFirst().orElse(null);
            fijo.setText(regla.substring(1));
        }
        combo.getSelectionModel().select(actual != null ? actual : opciones.get(0));
        Runnable mostrarFijo = () -> {
            boolean si = combo.getValue() != null && TEXTO_FIJO.equals(combo.getValue().regla());
            fijo.setVisible(si);
            fijo.setManaged(si);
        };
        mostrarFijo.run();
        combo.valueProperty().addListener((o, a, b) -> {
            mostrarFijo.run();
            if (b == null) return;
            f.getCampos().put(c.nombre(), TEXTO_FIJO.equals(b.regla()) ? FormularioPdf.TEXTO_FIJO + fijo.getText() : b.regla());
            if (TEXTO_FIJO.equals(b.regla())) javafx.application.Platform.runLater(fijo::requestFocus);
            actualizar();
            lista.refresh();
        });
        fijo.textProperty().addListener((o, a, b) -> {
            if (combo.getValue() != null && TEXTO_FIJO.equals(combo.getValue().regla())) {
                f.getCampos().put(c.nombre(), FormularioPdf.TEXTO_FIJO + b);
                actualizar();
            }
        });
        HBox h = new HBox(8, combo, fijo);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    /** What a field can take, by its kind. */
    static List<Opcion> opciones(Campo c) {
        List<Opcion> out = new ArrayList<>();
        switch (c.tipo()) {
            case CASILLA -> {
                out.add(new Opcion(EN_BLANCO, "Sin marcar", null));
                out.add(new Opcion(FormularioPdf.TEXTO_FIJO + "Sí", "Marcada siempre", null));
            }
            case OPCION, LISTA -> {
                out.add(new Opcion(EN_BLANCO, "Lo dejo en blanco", null));
                for (String o : c.opciones()) out.add(new Opcion(FormularioPdf.TEXTO_FIJO + o, "Siempre «" + o + "»", null));
                for (Dato d : FormularioPdfService.DATOS) out.add(new Opcion(d.clave(), d.etiqueta(), d.grupo()));
            }
            default -> {
                out.add(new Opcion(EN_BLANCO, "Lo dejo en blanco", null));
                out.add(new Opcion(TEXTO_FIJO, "Un texto que siempre va…", null));
                for (Dato d : FormularioPdfService.DATOS) out.add(new Opcion(d.clave(), d.etiqueta(), d.grupo()));
            }
        }
        return out;
    }

    /** The dato, and in the list its group in gray after it («Número de serie  del bien»). */
    private static ListCell<Opcion> celda(boolean conGrupo) {
        return new ListCell<>() {
            @Override protected void updateItem(Opcion o, boolean empty) {
                super.updateItem(o, empty);
                setGraphic(null);
                if (empty || o == null) { setText(null); return; }
                setText(o.texto());
                if (conGrupo && o.grupo() != null) {
                    Label g = new Label(o.grupo().toLowerCase());
                    g.getStyleClass().add("muted-sm");
                    setGraphic(g);
                    setContentDisplay(ContentDisplay.RIGHT);
                    setGraphicTextGap(8);
                }
            }
        };
    }

    // ── Actions ────────────────────────────────────────────────────────────────

    private FormularioPdf elegido() { return lista.getSelectionModel().getSelectedItem(); }

    private boolean cambio(FormularioPdf f) {
        Map<String, String> antes = guardados.get(f.getId());
        if (antes == null) return false;
        if (!Objects.equals(nombresGuardados.get(f.getId()), f.getNombre())) return true;
        Set<String> claves = new HashSet<>(antes.keySet());
        claves.addAll(f.getCampos().keySet());
        for (String k : claves)
            if (!Objects.equals(vacioSiNada(antes.get(k)), vacioSiNada(f.getCampos().get(k)))) return true;
        return false;
    }

    private static String vacioSiNada(String s) { return s == null || FormularioPdf.TEXTO_FIJO.equals(s) ? "" : s; }

    private List<FormularioPdf> conCambios() { return formularios.stream().filter(this::cambio).toList(); }

    private void actualizar() {
        FormularioPdf f = elegido();
        int n = conCambios().size();
        if (guardar != null) {
            guardar.setText(n == 0 ? "Guardado" : n == 1 ? "Guardar" : "Guardar los " + n);
            guardar.setDisable(n == 0 || DatabaseConfig.isOfflineMode());
        }
        if (quitar != null) quitar.setDisable(f == null || DatabaseConfig.isOfflineMode());
        boolean listo = f != null && camposDe.containsKey(f.getId());
        llenar.setDisable(!listo);
        sinBien.setDisable(!listo);
        llenar.setText(bienes.isEmpty() ? "Elegir bienes y llenar…"
            : bienes.size() == 1 ? "Llenar con " + bienes.get(0).getCodigo()
            : "Llenar con los " + bienes.size());
        if (resumen != null && f != null) {
            List<Campo> cs = camposDe.getOrDefault(f.getId(), List.of());
            long seLlenan = cs.stream().filter(Campo::seLlena).count();
            resumen.setText(FormatUtils.plural(seLlenan, "campo para llenar", "campos para llenar") + " · SIBIM llena "
                + f.camposQueLlena() + "; los demás quedan en blanco para escribirlos a mano."
                + (puedeCambiar ? " SIBIM propuso por el nombre de cada campo: revísalo antes de usarlo." : ""));
        }
    }

    private boolean puedeCerrar() {
        int n = conCambios().size();
        return n == 0 || ConfirmacionUtil.confirmarPeligro("Cambios sin guardar",
            (n == 1 ? "Un formulario tiene" : n + " formularios tienen") + " cambios sin guardar. Si cierras, se pierden.",
            "Cerrar sin guardar");
    }

    private void onAgregar() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Elegir el PDF del formulario");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF", "*.pdf"));
        File archivo = chooser.showOpenDialog(dlg.getDialogPane().getScene().getWindow());
        if (archivo == null) return;
        Scene scene = dlg.getDialogPane().getScene();
        DialogUtil.runAsyncWithProgress(scene, "Leyendo los campos del PDF…", () -> service.agregar(archivo, null),
            f -> {
                NotificacionUtil.exito(scene, "«" + f.getNombre() + "» agregado: SIBIM propone qué lleva "
                    + FormatUtils.plural(f.camposQueLlena(), "campo", "campos") + ". Revísalo y guarda.");
                cargar(f.getId());
            },
            e -> NotificacionUtil.error(scene, MensajeError.de(e)));
    }

    private void onQuitar() {
        FormularioPdf f = elegido();
        if (f == null) return;
        if (!ConfirmacionUtil.confirmarPeligro("Quitar «" + f.getNombre() + "»",
                "Ya no saldrá en ninguna computadora. Los PDF que ya se llenaron no cambian.", "Quitar")) return;
        Scene scene = dlg.getDialogPane().getScene();
        DialogUtil.runAsync(() -> { service.quitar(f); return true; },
            x -> {
                camposDe.remove(f.getId());
                guardados.remove(f.getId());
                NotificacionUtil.exito(scene, "«" + f.getNombre() + "» se quitó");
                cargar(null);
            },
            e -> NotificacionUtil.error(scene, "No se quitó: " + MensajeError.de(e)));
    }

    private void onGuardar() {
        List<FormularioPdf> cuales = conCambios();
        if (cuales.isEmpty()) return;
        Scene scene = dlg.getDialogPane().getScene();
        DialogUtil.runAsync(() -> { for (FormularioPdf f : cuales) service.guardar(f); return true; },
            x -> {
                for (FormularioPdf f : cuales) {
                    guardados.put(f.getId(), new LinkedHashMap<>(f.getCampos()));
                    nombresGuardados.put(f.getId(), f.getNombre());
                }
                lista.refresh();
                actualizar();
                NotificacionUtil.exito(scene, cuales.size() == 1 ? "«" + cuales.get(0).getNombre() + "» guardado"
                    : cuales.size() + " formularios guardados");
            },
            e -> NotificacionUtil.error(scene, "No se guardó: " + MensajeError.de(e)));
    }

    /** Fills the chosen form: with the bienes it was opened with, with the ones picked now, or
     *  ({@code sinBienes}) with no bien. What is not saved yet is used too: it can be tried first. */
    private void onLlenar(boolean sinBienes) {
        FormularioPdf f = elegido();
        if (f == null) return;
        Scene scene = dlg.getDialogPane().getScene();
        if (sinBienes || !bienes.isEmpty()) { generar(f, sinBienes ? List.of() : bienes); return; }
        DialogUtil.runAsyncWithProgress(scene, "Cargando bienes…", () -> new ProductoService().getAll(),
            todos -> {
                List<Producto> activos = todos.stream().filter(p -> !p.isDadoDeBaja()).toList();
                if (activos.isEmpty()) { NotificacionUtil.advertencia(scene, "No hay bienes para llenar el formulario"); return; }
                List<Producto> elegidos = ElegirBienesDialog.show("Llenar «" + f.getNombre() + "»",
                    "Elige con qué bienes llenarlo", "mdi2f-form-select", "una copia del formulario por bien", activos);
                if (!elegidos.isEmpty()) generar(f, elegidos);
            },
            e -> NotificacionUtil.error(scene, "No se pudo cargar el inventario: " + MensajeError.de(e)));
    }

    private void generar(FormularioPdf f, List<Producto> con) {
        Scene scene = dlg.getDialogPane().getScene();
        boolean conCampos = editable.isSelected();
        // 10-dic-2026: hundreds of copies in one PDF could take all of SIBIM's memory. Past a
        // PDF's worth they go in parts, to a folder she picks.
        int porParte = FormularioPdfService.copiasPorParte(f.getArchivo() != null ? f.getArchivo().length : 0);
        File carpeta = null;
        if (con.size() > porParte) {
            int partes = (con.size() + porParte - 1) / porParte;
            if (!ConfirmacionUtil.confirmar("Llenar " + con.size() + " copias",
                    "Son " + con.size() + " copias: salen en " + partes + " PDF de hasta " + porParte + " copias cada uno, "
                        + "para que SIBIM no se trabe y cada PDF se pueda abrir e imprimir.\n\nElige la carpeta donde guardarlos.",
                    "Elegir la carpeta…")) return;
            javafx.stage.DirectoryChooser dc = new javafx.stage.DirectoryChooser();
            dc.setTitle("Carpeta para los " + partes + " PDF de «" + f.getNombre() + "»");
            File documentos = new File(System.getProperty("user.home"), "Documents");
            if (documentos.isDirectory()) dc.setInitialDirectory(documentos);
            carpeta = dc.showDialog(scene.getWindow());
            if (carpeta == null) return;
        }
        File destino = carpeta;
        DialogUtil.runAsyncWithProgress(scene, con.size() > 1 ? "Llenando " + con.size() + " copias…" : "Llenando el formulario…",
            () -> service.llenarTodo(f, con, conCampos, destino),
            llenado -> {
                if (!llenado.sinEscribir().isEmpty())
                    ConfirmacionUtil.avisarConLista("Unos campos quedaron en blanco",
                        "En la hoja fija no se pudo escribir lo que llevan: escríbelos a mano, o llénalo otra vez con "
                            + "«Dejar los campos para corregir a mano» marcado.", new ArrayList<>(llenado.sinEscribir()));
                if (destino == null) {
                    DialogUtil.showExportResultDialog(scene, llenado.archivo());
                } else {
                    NotificacionUtil.exito(scene, llenado.copias() + " copias en " + llenado.archivos().size()
                        + " PDF, guardados en " + destino.getName());
                    com.sibim.util.ArchivoUtil.mostrarEnCarpeta(llenado.archivo(), scene);
                }
            },
            e -> NotificacionUtil.error(scene, "No se pudo llenar el formulario: " + MensajeError.de(e)));
    }
}
