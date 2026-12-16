package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.service.SiacorExcel;
import com.sibim.service.SiacorPorPoner;
import com.sibim.service.SiacorPorPoner.Candidato;
import com.sibim.service.SiacorPorPoner.Pendiente;
import com.sibim.util.AppColors;
import com.sibim.util.Busqueda;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.*;
import java.util.function.Function;

/**
 * Bienes › Revisar datos › «Claves SIACOR desde su Excel…» (16-dic-2026): the claves of SIACOR's
 * inventory that no bien has yet, each with the bienes without clave that look most like it
 * ({@link SiacorPorPoner}). Patrimonio was finding each bien and typing its clave by hand, and on
 * 15-dic eight claves ended up on two bienes. Here each one is put with one click in the bien chosen;
 * the clear ones (same serie or old número, and nothing else as close) all at once.
 */
public final class ClavesSiacorExcelDialog {

    private ClavesSiacorExcelDialog() {}

    /** Saves one clave in one bien: {@code ProductoService#cambiarClaveSiacor}. */
    @FunctionalInterface
    public interface Poner { void poner(String bienId, String clave) throws Exception; }

    /** Rows drawn at once; the search finds the rest. */
    static final int MOSTRAR = 120;

    private enum Vista { CLARAS, CON_CANDIDATO, SIN_CANDIDATO, PUESTAS }

    /** @return the ids of the bienes that got a clave here, in the order they got it (for Deshacer) */
    public static List<String> show(String archivo, SiacorExcel.Lectura lectura, SiacorPorPoner.Propuesta propuesta, Poner poner) {
        Estado e = new Estado(propuesta.pendientes(), poner);
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("Claves SIACOR desde su Excel");
        dialog.getDialogPane().getButtonTypes().add(new ButtonType("Cerrar", ButtonBar.ButtonData.CANCEL_CLOSE));
        javafx.geometry.Rectangle2D pantalla = javafx.stage.Screen.getPrimary().getVisualBounds();
        dialog.getDialogPane().setPrefSize(Math.min(1000, pantalla.getWidth() * 0.94), Math.min(680, pantalla.getHeight() * 0.9));
        dialog.setResizable(true);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        String sub = archivo + " · " + FormatUtils.plural(propuesta.pendientes().size(), "clave que ningún bien tiene", "claves que ningún bien tiene")
            + (propuesta.yaPuestas() > 0 ? " · " + FormatUtils.plural(propuesta.yaPuestas(), "ya puesta", "ya puestas") : "");
        HBox header = DialogUtil.gradientHeader("mdi2k-key-chain-variant", "Claves SIACOR desde su Excel", sub,
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        Label aviso = new Label("Junto a cada clave del Excel, los bienes sin clave que más se le parecen. Revisa y pulsa «Poner»: "
            + "se guarda en ese bien, queda en la Auditoría y ese bien ya no se ofrece para otra clave."
            + (lectura.deBaja() + lectura.conVariasClaves() > 0 ? " No se ofrecen " + FormatUtils.plural(lectura.deBaja(), "renglón dado de baja", "renglones dados de baja")
                + (lectura.conVariasClaves() > 0 ? " ni " + FormatUtils.plural(lectura.conVariasClaves(), "renglón con varias claves", "renglones con varias claves") : "") + "." : ""));
        aviso.getStyleClass().add("cnt-aviso");
        aviso.setWrapText(true);
        aviso.setMaxWidth(Double.MAX_VALUE);
        aviso.setMinHeight(Region.USE_PREF_SIZE);
        aviso.setPadding(new Insets(8, 12, 8, 12));

        ToggleGroup vistas = new ToggleGroup();
        Map<Vista, ToggleButton> chips = new EnumMap<>(Vista.class);
        HBox filtros = new HBox(6);
        filtros.setAlignment(Pos.CENTER_LEFT);
        for (Vista v : Vista.values()) {
            ToggleButton b = new ToggleButton();
            b.setUserData(v);
            b.setToggleGroup(vistas);
            b.getStyleClass().add("filter-chip");
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setGraphic(new FontIcon(switch (v) {
                case CLARAS -> "mdi2c-check-decagram";
                case CON_CANDIDATO -> "mdi2h-help-circle-outline";
                case SIN_CANDIDATO -> "mdi2m-magnify-close";
                case PUESTAS -> "mdi2c-check-circle-outline";
            }));
            chips.put(v, b);
            filtros.getChildren().add(b);
        }
        TextField buscar = new TextField();
        buscar.setPromptText("Buscar clave, descripción, persona o número");
        buscar.setPrefWidth(280);
        HBox.setHgrow(buscar, Priority.ALWAYS);
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.SOMETIMES);
        filtros.getChildren().addAll(hueco, new FontIcon("mdi2m-magnify"), buscar);

        VBox lista = new VBox();
        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("edge-to-edge");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        Label total = new Label();
        total.getStyleClass().add("table-count-label");
        HBox.setHgrow(total, Priority.ALWAYS);
        total.setMaxWidth(Double.MAX_VALUE);
        Button todas = new Button();
        todas.getStyleClass().add("btn-primary");
        todas.setGraphic(new FontIcon("mdi2c-check-all"));
        todas.setMinWidth(Region.USE_PREF_SIZE);
        // 16-dic-2026: the ones still to put, to go through on paper or with the áreas.
        Button sacar = new Button("Sacar a Excel");
        sacar.getStyleClass().add("btn-secondary");
        sacar.setGraphic(new FontIcon("mdi2m-microsoft-excel"));
        sacar.setMinWidth(Region.USE_PREF_SIZE);
        sacar.setTooltip(new Tooltip("Las claves que faltan, con lo que dice SIACOR y el bien que más se les parece"));
        sacar.setOnAction(ev -> {
            List<com.sibim.service.SiacorPendientesExcel.Fila> filas = e.porSacar();
            javafx.scene.Scene escena = dialog.getDialogPane().getScene();
            if (filas.isEmpty()) { com.sibim.util.NotificacionUtil.info(escena, "Ya no falta ninguna clave"); return; }
            sacar.setDisable(true);
            DialogUtil.runAsync(() -> new com.sibim.service.SiacorPendientesExcel().exportar(filas, archivo),
                file -> { sacar.setDisable(false); DialogUtil.showExportResultDialog(escena, file); },
                ex -> { sacar.setDisable(false);
                    com.sibim.util.NotificacionUtil.error(escena, "No se pudo sacar el Excel: " + com.sibim.util.MensajeError.de(ex)); });
        });
        HBox abajo = new HBox(12, total, sacar, todas);
        abajo.setAlignment(Pos.CENTER_LEFT);

        Runnable[] pintar = new Runnable[1];
        pintar[0] = () -> {
            List<SiacorPorPoner.Clara> claras = SiacorPorPoner.claras(e.sinPoner(), e.usados);
            Map<Vista, List<Pendiente>> por = e.porVista(claras);
            chips.forEach((v, b) -> {
                b.setText(switch (v) {
                    case CLARAS -> "Claras";
                    case CON_CANDIDATO -> "Por elegir";
                    case SIN_CANDIDATO -> "Sin parecido";
                    case PUESTAS -> "Puestas aquí";
                } + " (" + por.get(v).size() + ")");
                b.setVisible(v != Vista.PUESTAS || !por.get(v).isEmpty());
                b.setManaged(b.isVisible());
            });
            if (vistas.getSelectedToggle() == null)
                vistas.selectToggle(chips.get(por.get(Vista.CLARAS).isEmpty() ? Vista.CON_CANDIDATO : Vista.CLARAS));
            Vista v = (Vista) vistas.getSelectedToggle().getUserData();
            Busqueda q = Busqueda.de(buscar.getText());
            List<Pendiente> estas = por.get(v).stream().filter(p -> q.vacia() || q.en(textos(p))).toList();
            Map<Pendiente, Candidato> claro = new IdentityHashMap<>();
            claras.forEach(c -> claro.put(c.pendiente(), c.candidato()));
            lista.getChildren().clear();
            for (Pendiente p : estas.subList(0, Math.min(MOSTRAR, estas.size())))
                lista.getChildren().add(fila(p, e, claro.get(p), pintar[0]));
            if (estas.isEmpty()) lista.getChildren().add(vacia(q.vacia() ? "No hay ninguna aquí" : "Ninguna con «" + buscar.getText().trim() + "»"));
            else if (estas.size() > MOSTRAR) lista.getChildren().add(vacia("Hay " + (estas.size() - MOSTRAR) + " más: búscalas arriba"));
            total.setText(e.ids.isEmpty() ? "Todavía no se pone ninguna"
                : FormatUtils.plural(e.ids.size(), "clave puesta aquí", "claves puestas aquí") + " · se deshacen al cerrar, desde el aviso");
            todas.setText("Poner las " + claras.size() + " claras");
            todas.setVisible(!claras.isEmpty());
            todas.setManaged(!claras.isEmpty());
            todas.setDisable(e.guardando);
        };
        vistas.selectedToggleProperty().addListener((o, antes, ahora) -> {
            if (ahora == null && antes != null) vistas.selectToggle(antes);
            else pintar[0].run();
        });
        buscar.textProperty().addListener((o, a, b) -> pintar[0].run());
        todas.setOnAction(ev -> {
            List<SiacorPorPoner.Clara> claras = SiacorPorPoner.claras(e.sinPoner(), e.usados);
            if (claras.isEmpty()) return;
            if (!ConfirmacionUtil.confirmar("Poner las claves claras",
                "Se pone cada clave en el bien que tiene su misma serie o su número de antes, y nada más se le parece tanto ("
                    + FormatUtils.plural(claras.size(), "bien", "bienes") + "). Las demás se quedan para que las elijas.\n\n"
                    + "Se deshacen todas desde el aviso al cerrar esta ventana.",
                "Poner " + FormatUtils.plural(claras.size(), "clave", "claves"))) return;
            e.ponerVarias(claras, total, pintar[0]);
        });
        pintar[0].run();

        VBox cuerpo = new VBox(10, aviso, filtros, scroll, abajo);
        cuerpo.setPadding(new Insets(0, 22, 14, 22));
        VBox.setVgrow(cuerpo, Priority.ALWAYS);
        dialog.getDialogPane().setContent(new VBox(12, header, cuerpo));
        dialog.setOnCloseRequest(ev -> { if (e.guardando) ev.consume(); });
        dialog.showAndWait();
        return List.copyOf(e.ids);
    }

    /** What was put in this window, and the saving. */
    static final class Estado {
        final List<Pendiente> pendientes;
        final Poner poner;
        final Set<String> usados = new HashSet<>();
        final Map<String, String> puestaEn = new HashMap<>();   // clave → código of the bien
        final Map<String, String> fallo = new HashMap<>();      // clave → why it wasn't put
        final List<String> ids = new ArrayList<>();
        boolean guardando;

        Estado(List<Pendiente> pendientes, Poner poner) { this.pendientes = pendientes; this.poner = poner; }

        List<Pendiente> sinPoner() {
            return pendientes.stream().filter(p -> !puestaEn.containsKey(p.renglon().clave())).toList();
        }

        Map<Vista, List<Pendiente>> porVista(List<SiacorPorPoner.Clara> claras) {
            Set<Pendiente> deClaras = Collections.newSetFromMap(new IdentityHashMap<>());
            claras.forEach(c -> deClaras.add(c.pendiente()));
            Map<Vista, List<Pendiente>> m = new EnumMap<>(Vista.class);
            for (Vista v : Vista.values()) m.put(v, new ArrayList<>());
            for (Pendiente p : pendientes) {
                if (puestaEn.containsKey(p.renglon().clave())) m.get(Vista.PUESTAS).add(p);
                else if (deClaras.contains(p)) m.get(Vista.CLARAS).add(p);
                else if (!p.libres(usados).isEmpty()) m.get(Vista.CON_CANDIDATO).add(p);
                else m.get(Vista.SIN_CANDIDATO).add(p);
            }
            return m;
        }

        /** The claves still without a bien, for «Sacar a Excel»: the clear ones, then the ones to choose,
         *  then the ones nothing looks like; each with the bienes still free. */
        List<com.sibim.service.SiacorPendientesExcel.Fila> porSacar() {
            Map<Vista, List<Pendiente>> por = porVista(SiacorPorPoner.claras(sinPoner(), usados));
            List<com.sibim.service.SiacorPendientesExcel.Fila> out = new ArrayList<>();
            Map<Vista, com.sibim.service.SiacorPendientesExcel.Situacion> como = Map.of(
                Vista.CLARAS, com.sibim.service.SiacorPendientesExcel.Situacion.CLARA,
                Vista.CON_CANDIDATO, com.sibim.service.SiacorPendientesExcel.Situacion.POR_ELEGIR,
                Vista.SIN_CANDIDATO, com.sibim.service.SiacorPendientesExcel.Situacion.SIN_PARECIDO);
            for (Vista v : List.of(Vista.CLARAS, Vista.CON_CANDIDATO, Vista.SIN_CANDIDATO))
                for (Pendiente p : por.get(v))
                    out.add(new com.sibim.service.SiacorPendientesExcel.Fila(p, como.get(v), p.libres(usados)));
            return out;
        }

        /** Put on the FX thread once saved. */
        void anotar(Pendiente p, Producto bien) {
            usados.add(bien.getId());
            puestaEn.put(p.renglon().clave(), bien.getCodigo());
            fallo.remove(p.renglon().clave());
            ids.add(bien.getId());
        }

        void ponerUna(Pendiente p, Producto bien, Runnable pintar) {
            guardando = true;
            pintar.run();
            DialogUtil.runAsync(() -> { poner.poner(bien.getId(), p.renglon().clave()); },
                () -> { guardando = false; anotar(p, bien); pintar.run(); },
                ex -> { guardando = false; fallo.put(p.renglon().clave(), com.sibim.util.MensajeError.de(ex)); pintar.run(); });
        }

        void ponerVarias(List<SiacorPorPoner.Clara> claras, Label total, Runnable pintar) {
            guardando = true;
            pintar.run();
            List<SiacorPorPoner.Clara> pendientesDeGuardar = List.copyOf(claras);
            DialogUtil.runAsync(() -> {
                List<Object[]> hechas = new ArrayList<>();
                int i = 0;
                for (SiacorPorPoner.Clara c : pendientesDeGuardar) {
                    int n = ++i;
                    javafx.application.Platform.runLater(() -> total.setText("Poniendo " + n + " de " + pendientesDeGuardar.size() + "…"));
                    try {
                        poner.poner(c.candidato().bien().getId(), c.pendiente().renglon().clave());
                        hechas.add(new Object[]{c, null});
                    } catch (Exception ex) {
                        hechas.add(new Object[]{c, com.sibim.util.MensajeError.de(ex)});
                    }
                }
                return hechas;
            }, hechas -> {
                guardando = false;
                for (Object[] h : hechas) {
                    SiacorPorPoner.Clara c = (SiacorPorPoner.Clara) h[0];
                    if (h[1] == null) anotar(c.pendiente(), c.candidato().bien());
                    else fallo.put(c.pendiente().renglon().clave(), (String) h[1]);
                }
                pintar.run();
            }, ex -> { guardando = false; pintar.run(); });
        }
    }

    private static String[] textos(Pendiente p) {
        SiacorExcel.Renglon r = p.renglon();
        List<String> t = new ArrayList<>(List.of(r.clave(), r.descripcion(), r.marca(), r.modelo(), r.serie(), r.persona(), r.interno()));
        for (Candidato c : p.candidatos()) {
            t.add(Objects.requireNonNullElse(c.bien().getCodigo(), ""));
            t.add(Objects.requireNonNullElse(c.bien().getResguardante(), ""));
        }
        return t.toArray(String[]::new);
    }

    private static Node vacia(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("muted");
        l.setPadding(new Insets(18));
        return l;
    }

    /** One clave: what SIACOR says of it on the left, the bien to put it in on the right. */
    private static Node fila(Pendiente p, Estado e, Candidato claro, Runnable pintar) {
        SiacorExcel.Renglon r = p.renglon();
        Label clave = new Label(r.clave());
        clave.getStyleClass().add("dialog-field-label");
        clave.setGraphic(new FontIcon("mdi2k-key-outline"));
        clave.setMinWidth(Region.USE_PREF_SIZE);
        Label desc = new Label(corto(r.descripcion(), 140));
        desc.setWrapText(true);
        desc.setMinHeight(Region.USE_PREF_SIZE);
        Label datos = new Label(datosSiacor(r));
        datos.getStyleClass().add("muted-sm");
        datos.setWrapText(true);
        datos.setMinHeight(Region.USE_PREF_SIZE);
        VBox izq = new VBox(2, clave, desc, datos);
        izq.setMinWidth(0);
        HBox.setHgrow(izq, Priority.ALWAYS);
        izq.setPrefWidth(420);

        VBox der = new VBox(4);
        der.setAlignment(Pos.CENTER_LEFT);
        der.setPrefWidth(430);
        der.setMinWidth(330);
        String puesta = e.puestaEn.get(r.clave());
        List<Candidato> libres = p.libres(e.usados);
        if (puesta != null) {
            Label l = new Label("Puesta en " + puesta);
            l.setGraphic(new FontIcon("mdi2c-check-circle"));
            l.getStyleClass().add("text-ok");
            der.getChildren().add(l);
        } else if (libres.isEmpty()) {
            Label l = new Label(p.candidatos().isEmpty() ? "Ningún bien sin clave se le parece"
                : "Los que se le parecían ya tienen otra clave");
            l.getStyleClass().add("muted-sm");
            l.setWrapText(true);
            der.getChildren().add(l);
        } else {
            ComboBox<Candidato> cual = new ComboBox<>();
            cual.getItems().setAll(libres);
            cual.getSelectionModel().select(0);
            cual.setMaxWidth(Double.MAX_VALUE);
            Function<Candidato, String> texto = c -> c == null ? "" : Objects.requireNonNullElse(c.bien().getCodigo(), "?") + " · "
                + corto(c.bien().getNombre(), 38) + (c.bien().getResguardante() != null ? " · " + corto(c.bien().getResguardante(), 26) : "");
            cual.setCellFactory(lv -> new ListCell<>() {
                @Override protected void updateItem(Candidato c, boolean empty) {
                    super.updateItem(c, empty);
                    setText(empty || c == null ? null : texto.apply(c) + "\n" + String.join(", ", c.porque()));
                }
            });
            cual.setButtonCell(new ListCell<>() {
                @Override protected void updateItem(Candidato c, boolean empty) {
                    super.updateItem(c, empty);
                    setText(empty || c == null ? null : texto.apply(c));
                }
            });
            cual.setAccessibleText("Bien para la clave " + r.clave());
            Label porque = new Label();
            porque.getStyleClass().add(claro != null ? "field-hint" : "muted-sm");
            porque.setWrapText(true);
            porque.setMinHeight(Region.USE_PREF_SIZE);
            Runnable decir = () -> {
                Candidato c = cual.getValue();
                porque.setText(c == null ? "" : (c == claro ? "Clara: " : "") + String.join(", ", c.porque())
                    + datosBien(c.bien()));
            };
            cual.valueProperty().addListener((o, a, b) -> decir.run());
            decir.run();
            Button poner = new Button("Poner");
            poner.getStyleClass().add("btn-primary");
            poner.setGraphic(new FontIcon("mdi2k-key-plus"));
            poner.setMinWidth(Region.USE_PREF_SIZE);
            poner.setDisable(e.guardando);
            poner.setAccessibleText("Poner la clave " + r.clave() + " en el bien elegido");
            poner.setOnAction(ev -> { if (cual.getValue() != null) e.ponerUna(p, cual.getValue().bien(), pintar); });
            HBox.setHgrow(cual, Priority.ALWAYS);
            HBox elegir = new HBox(8, cual, poner);
            elegir.setAlignment(Pos.CENTER_LEFT);
            der.getChildren().addAll(elegir, porque);
            String mal = e.fallo.get(r.clave());
            if (mal != null) {
                Label l = new Label("No se puso: " + mal);
                l.getStyleClass().add("field-hint-error");
                l.setWrapText(true);
                l.setMinHeight(Region.USE_PREF_SIZE);
                der.getChildren().add(l);
            }
        }
        HBox fila = new HBox(14, izq, der);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setPadding(new Insets(10, 12, 10, 2));
        return new VBox(fila, new Separator());
    }

    /** «Serie AB12CD3 · $22,371.76 · 11/12/2023 · ANA PRUEBA · antes SOP-1522» */
    static String datosSiacor(SiacorExcel.Renglon r) {
        List<String> d = new ArrayList<>();
        if (r.serie() != null && !r.serie().isBlank()) d.add("Serie " + r.serie());
        if (r.costo() != null) d.add(FormatUtils.formatCurrency(r.costo()));
        if (r.fecha() != null) d.add(FormatUtils.formatDate(r.fecha()));
        if (r.persona() != null && !r.persona().isBlank()) d.add(r.persona());
        if (r.interno() != null && !r.interno().isBlank()) d.add("antes " + r.interno());
        return "En SIACOR: " + (d.isEmpty() ? "sin más datos" : String.join(" · ", d));
    }

    private static String datosBien(Producto b) {
        List<String> d = new ArrayList<>();
        if (b.getNumeroSerie() != null && !b.getNumeroSerie().isBlank()) d.add("serie " + b.getNumeroSerie());
        if (b.getPrecioCompra() != null) d.add(FormatUtils.formatCurrency(b.getPrecioCompra()));
        if (b.getArea() != null) d.add(b.getArea());
        return d.isEmpty() ? "" : " — el bien: " + String.join(" · ", d);
    }

    private static String corto(String s, int max) {
        if (s == null) return "";
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max - 1).trim() + "…" : t;
    }
}
