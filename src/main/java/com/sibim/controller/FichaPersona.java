package com.sibim.controller;

import com.sibim.controller.dialogs.NuevoResguardoDialog;
import com.sibim.controller.dialogs.OtraPersonaDialog;
import com.sibim.controller.dialogs.ResguardantePdfDialog;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.service.CalidadDatosService;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.NavigationContext;
import com.sibim.session.Permisos;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.NotificacionUtil;
import javafx.animation.PauseTransition;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.util.Duration;

import java.util.List;
import java.util.function.BiConsumer;

/** Everything about one person, from wherever their name shows up (Bienes, Resguardos,
 *  Ctrl+K, Reportes): their resguardos, the PDF, what they hold without a resguardo and
 *  their bienes. It was spread across three screens. */
public final class FichaPersona {

    private static final int ESPERA_DOBLE_CLIC_MS = 280;

    private FichaPersona() {}

    /** Loads what it needs, then opens on that person; null opens on nobody yet. */
    public static void abrir(String nombre, Scene scene) {
        if (scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Cargando resguardantes…",
            () -> java.util.Map.entry(new ResguardoService().getAll(), new ProductoService().getAll()),
            datos -> mostrar(datos.getKey(), datos.getValue(), nombre, scene),
            e -> NotificacionUtil.error(scene, "No se pudieron cargar los resguardos"));
    }

    static void mostrar(List<Resguardo> resguardos, List<Producto> bienes, String nombre, Scene scene) {
        List<ResguardoService.Resguardante> personas = ResguardoService.porResguardante(resguardos, bienes);
        if (personas.isEmpty()) { NotificacionUtil.advertencia(scene, "No hay bienes con resguardante"); return; }
        ResguardantePdfDialog.show(personas, nombre,
            (persona, elegidos, sueltos) -> generar(persona, elegidos, sueltos, scene),
            !Permisos.creaResguardos() ? null : persona ->
                NuevoResguardoDialog.show(bienes, resguardos, persona.nombre(), scene, resguardo -> {
                    if (ConfirmacionUtil.elegir("Exportar PDF", "¿Deseas abrir el PDF del resguardo ahora?", "Abrir el PDF", "Ahora no"))
                        generarUno(resguardo, scene);
                }),
            persona -> verSusBienes(persona.nombre()),
            !com.sibim.session.SessionManager.isAdmin() ? null : persona -> corregirNombre(persona, personas, bienes, resguardos, persona.nombre(), scene),
            !com.sibim.session.SessionManager.isAdmin() ? null : persona -> PasarBienes.deUnaPersona(persona, null, bienes, resguardos, scene),
            !com.sibim.session.SessionManager.isAdmin() ? null : persona -> com.sibim.controller.dialogs.NuevaActaDialog.abrir(scene,
                persona.nombre(), acta -> {
                    NotificacionUtil.exito(scene, "Acta " + acta.getNumero() + " generada · " + com.sibim.util.FormatUtils.plural(
                        acta.getTotalBienes(), "bien", "bienes"));
                    DialogUtil.runAsync(() -> new com.sibim.service.ActaService().exportarPdf(acta),
                        f -> com.sibim.util.ArchivoUtil.abrir(f, scene),
                        e -> NotificacionUtil.error(scene, "Se generó el acta, pero no su PDF"));
                }));
    }

    /** Patrimonio fixes how the name is written ("GÓNZALEZ"), everywhere at once, and
     *  the ficha opens again on the new name; Deshacer puts it back. A name that is somebody
     *  else's is asked about first: it was used to change who holds the bienes (27-nov-2026).
     *  @param escrito what the box starts with */
    private static void corregirNombre(ResguardoService.Resguardante persona, List<ResguardoService.Resguardante> personas,
                                       List<Producto> bienes, List<Resguardo> resguardos, String escrito, Scene scene) {
        javafx.scene.control.TextInputDialog d = new javafx.scene.control.TextInputDialog(escrito);
        DialogUtil.applyOwner(d);
        d.setTitle("Corregir nombre");
        d.setHeaderText("Se corrige en sus bienes, en sus resguardos vigentes y donde sea titular de área. "
            + "Los resguardos cancelados y los bienes dados de baja se quedan como se firmaron.");
        d.setContentText("Nombre como debe quedar:");
        DialogUtil.conEncabezado(d, "mdi2a-account-edit-outline");
        d.getEditor().setPrefColumnCount(32);
        javafx.scene.Node ok = d.getDialogPane().lookupButton(javafx.scene.control.ButtonType.OK);
        if (ok instanceof javafx.scene.control.Button b) b.setText("Corregir");
        ok.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(() -> {
            String t = d.getEditor().getText() == null ? "" : d.getEditor().getText().trim();
            return t.isEmpty() || t.equals(persona.nombre());
        }, d.getEditor().textProperty()));
        d.showAndWait().map(String::trim).filter(t -> !t.isEmpty() && !t.equals(persona.nombre())).ifPresent(nuevo -> {
            List<String> conocidos = personas.stream().map(ResguardoService.Resguardante::nombre).toList();
            CalidadDatosService.DeQuien deQuien = CalidadDatosService.deQuienEs(persona.nombre(), nuevo, conocidos);
            if (deQuien != CalidadDatosService.DeQuien.LA_MISMA) {
                String clave = ResguardoService.clavePersona(nuevo);
                ResguardoService.Resguardante esa = deQuien != CalidadDatosService.DeQuien.OTRA_QUE_YA_ESTA ? null
                    : personas.stream().filter(p -> ResguardoService.clavePersona(p.nombre()).equals(clave)).findFirst().orElse(null);
                switch (OtraPersonaDialog.preguntar(persona, nuevo, esa)) {
                    case PASAR -> { PasarBienes.deUnaPersona(persona, esa != null ? esa.nombre() : nuevo, bienes, resguardos, scene); return; }
                    case REGRESAR -> { corregirNombre(persona, personas, bienes, resguardos, nuevo, scene); return; }
                    case CERRAR -> { return; }
                    case ES_LA_MISMA -> { }
                }
            }
            CalidadDatosService calidad = new CalidadDatosService();
            List<Producto> activos = bienes.stream().filter(p -> p.getFechaBaja() == null).toList();
            DialogUtil.runAsyncWithProgress(scene, "Corrigiendo el nombre…",
                () -> calidad.corregirNombre(persona, nuevo, activos),
                c -> {
                    String nombre = c.union().nombre();
                    NotificacionUtil.exitoConAccion(scene, "Nombre corregido a «" + nombre + "» en "
                            + com.sibim.util.FormatUtils.plural(c.union().cuantosBienes(), "bien", "bienes") + " y "
                            + com.sibim.util.FormatUtils.plural(c.cuantosResguardos(), "resguardo", "resguardos"),
                        "Deshacer", () -> DialogUtil.runAsync(() -> { calidad.deshacerCorreccion(c); return null; },
                            r -> NotificacionUtil.exito(scene, "Se regresó el nombre «" + persona.nombre() + "»"),
                            e -> NotificacionUtil.error(scene, "No se pudo deshacer: " + com.sibim.util.MensajeError.de(e))));
                    abrir(nombre, scene);
                },
                e -> NotificacionUtil.error(scene, "No se pudo corregir el nombre: " + com.sibim.util.MensajeError.de(e)));
        });
    }

    /**
     * Only printing, from the Inicio of an área (15-dic-2026: «que las personas puedan imprimir sus
     * resguardos, solo imprimir»): the resguardos in force of {@code nombre} and the bienes in their
     * name that no resguardo covers, in one PDF with «Imprimir». Nothing is created or changed.
     */
    public static void imprimirResguardo(String nombre, Scene scene) {
        if (nombre == null || nombre.isBlank() || scene == null) return;
        DialogUtil.runAsyncWithProgress(scene, "Preparando el resguardo de " + nombre + "…",
            () -> {
                ResguardoService servicio = new ResguardoService();
                ResguardoService.Resguardante p = deQuien(nombre,
                    ResguardoService.porResguardante(servicio.getAll(), new ProductoService().getAll()));
                if (p == null) return null;
                List<Resguardo> vigentes = p.resguardos().stream().filter(Resguardo::isActivo).toList();
                if (vigentes.isEmpty() && p.sinResguardo().isEmpty()) return null;
                return servicio.exportarDePersona(p, vigentes, true);
            },
            file -> {
                if (file == null) NotificacionUtil.advertencia(scene, nombre + " ya no tiene bienes a su nombre");
                else com.sibim.util.ArchivoListo.mostrar(scene, file, true);
            },
            e -> NotificacionUtil.error(scene, "No se pudo generar el resguardo: " + com.sibim.util.MensajeError.de(e)));
    }

    /** The person written as {@code nombre}, however the accents and spaces go; null if none. */
    static ResguardoService.Resguardante deQuien(String nombre, List<ResguardoService.Resguardante> personas) {
        String clave = ResguardoService.clavePersona(nombre);
        return personas.stream().filter(x -> ResguardoService.clavePersona(x.nombre()).equals(clave)).findFirst().orElse(null);
    }

    private static void generar(ResguardoService.Resguardante persona, List<Resguardo> elegidos, boolean sueltos, Scene scene) {
        DialogUtil.runAsyncWithProgress(scene, "Generando reporte…",
            () -> new ResguardoService().exportarDePersona(persona, elegidos, sueltos),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.error(scene, "No se pudo generar el PDF: " + com.sibim.util.MensajeError.de(e)));
    }

    static void generarUno(Resguardo r, Scene scene) {
        DialogUtil.runAsyncWithProgress(scene, "Generando reporte…",
            () -> new ResguardoService().exportarPdf(r),
            file -> DialogUtil.showExportResultDialog(scene, file),
            e -> NotificacionUtil.error(scene, "No se pudo generar el PDF: " + com.sibim.util.MensajeError.de(e)));
    }

    /** Bienes, opened on a search of that name. */
    private static void verSusBienes(String nombre) {
        NavigationContext.setPendingBusqueda(nombre);
        MainController mc = MainController.getInstance();
        if (mc != null) mc.navigateToView("productos");
    }

    /** A name in a cell of its own making (Bienes, 4-dic-2026: with the person's initials):
     *  a click on it opens that person, as {@link #columnaDeNombre}. */
    static void alClicAbre(Label nombre) {
        nombre.setTooltip(new Tooltip("Ver a esta persona: sus resguardos, su PDF y sus bienes"));
        alClicAbre(nombre, new PauseTransition(Duration.millis(ESPERA_DOBLE_CLIC_MS)), FichaPersona::abrir);
    }

    /** The table's double click is "ver detalle", also on top of the name: a lone click has
     *  to wait a moment to know it is one. */
    private static void alClicAbre(Label nombre, PauseTransition espera, BiConsumer<String, Scene> alAbrir) {
        nombre.setOnMouseClicked(e -> {
            if (e.getButton() != MouseButton.PRIMARY) return;
            if (e.getClickCount() > 1) { espera.stop(); return; }
            e.consume();
            String quien = nombre.getText();
            espera.setOnFinished(f -> alAbrir.accept(quien, nombre.getScene()));
            espera.playFromStart();
        });
    }

    /** A column of names: a click on the name opens that person; anywhere else in the
     *  cell selects the row as always. */
    static <S> void columnaDeNombre(TableColumn<S, String> col) {
        columnaDeNombre(col, FichaPersona::abrir);
    }

    /** The same, with a second line under the name (Resguardos: the cargo, 3-dic-2026). */
    static <S> void columnaDeNombre(TableColumn<S, String> col, java.util.function.Function<S, String> abajo) {
        columnaDeNombre(col, FichaPersona::abrir, abajo);
    }

    static <S> void columnaDeNombre(TableColumn<S, String> col, BiConsumer<String, Scene> alAbrir) {
        columnaDeNombre(col, alAbrir, null);
    }

    private static <S> void columnaDeNombre(TableColumn<S, String> col, BiConsumer<String, Scene> alAbrir,
                                            java.util.function.Function<S, String> abajo) {
        col.setCellFactory(c -> new TableCell<>() {
            private final Label nombre = new Label();
            private final Label sub = new Label();
            // 4-dic-2026, as in Bienes: the person's initials in a pink circle, and the cargo
            // after a briefcase.
            private final com.sibim.util.ConIconos.Chip chip = new com.sibim.util.ConIconos.Chip();
            private final org.kordamp.ikonli.javafx.FontIcon maletin =
                com.sibim.util.ConIconos.icono("mdi2b-briefcase-outline", "dl-icono-abajo");
            private final javafx.scene.layout.HBox linea2 = new javafx.scene.layout.HBox(4, maletin, sub);
            private final javafx.scene.layout.VBox dos = new javafx.scene.layout.VBox(1, nombre, linea2);
            private final javafx.scene.layout.HBox conChip = new javafx.scene.layout.HBox(10, chip, dos);
            private final PauseTransition espera = new PauseTransition(Duration.millis(ESPERA_DOBLE_CLIC_MS));
            {
                nombre.getStyleClass().add("celda-persona");
                nombre.setTooltip(new Tooltip("Ver a esta persona: sus resguardos, su PDF y sus bienes"));
                // With a second line, the circle and its gap (42 px) come first.
                nombre.maxWidthProperty().bind(widthProperty().subtract(abajo != null ? 58 : 16));
                sub.getStyleClass().add("celda-persona-sub");
                sub.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
                sub.setMinWidth(0);
                sub.maxWidthProperty().bind(widthProperty().subtract(76));
                linea2.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                linea2.setMinWidth(0);
                dos.setMinWidth(0);
                dos.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                conChip.setMinWidth(0);
                conChip.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                alClicAbre(nombre, espera, alAbrir);
            }
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                boolean hay = !empty && v != null && !v.isBlank() && !"—".equals(v);
                nombre.setText(hay ? v : "");
                if (abajo != null && hay) {
                    int i = getIndex();
                    S fila = i >= 0 && i < getTableView().getItems().size() ? getTableView().getItems().get(i) : null;
                    String texto = fila == null ? null : abajo.apply(fila);
                    boolean conCargo = texto != null && !texto.isBlank();
                    // A blank that still takes its line: every row as tall as the others.
                    sub.setText(conCargo ? texto : "\u00A0");
                    maletin.setVisible(conCargo);
                    chip.iniciales(v, false);
                }
                setGraphic(hay ? (abajo != null ? conChip : nombre) : null);
                setText(hay || empty ? null : "—");
            }
        });
    }
}
