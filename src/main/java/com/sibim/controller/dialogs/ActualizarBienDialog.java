package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.model.Solicitud;
import com.sibim.service.PropuestaDatos;
import com.sibim.session.SessionManager;
import com.sibim.util.AppColors;
import com.sibim.util.AutocompleteUtil;
import com.sibim.util.DialogUtil;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What an área keeps current about a bien — ubicación, estado físico,
 * descripción and photos — in one short form. The full one shows the other
 * twenty-odd fields disabled ("solo Patrimonio"), and ProductoService#save
 * keeps them as the database has them for anyone but Patrimonio anyway.
 */
public final class ActualizarBienDialog {

    /** The same values the full form offers (ProductoTabPatrimonioFields). */
    static final List<String> ESTADOS_FISICOS = List.of("", "BUENO", "REGULAR", "MALO", "DEFICIENTE");

    private ActualizarBienDialog() {}

    /** What was captured: the bien with its four fields, and the área's answer to
     *  «¿Es de tu área?» — {@code responde} false when it wasn't asked or it is the
     *  same one it had already given; {@code nota} null for «sí es», else why not.
     *  {@code datos}: the marca, modelo, serie and color it wrote (only those it changed),
     *  for Patrimonio to put (17-dic-2026). */
    public record Captura(Producto bien, boolean responde, String nota,
                          java.util.Map<PropuestaDatos.Campo, String> datos) {
        public Captura(Producto bien, boolean responde, String nota) { this(bien, responde, nota, java.util.Map.of()); }
    }

    /** Whether to offer marca, modelo, serie and color: an área, with connection (Patrimonio gets
     *  them as a solicitud). */
    static boolean proponeDatos() {
        return !SessionManager.isAdmin() && !com.sibim.db.DatabaseConfig.isOfflineMode()
            && com.sibim.service.SolicitudService.disponible();
    }

    /** Whether to ask «¿Es de tu área?»: the área is the one answering, it hasn't said yes
     *  yet, and there is connection (Patrimonio has to see the answer). */
    static boolean preguntaSiEsSuyo(Producto bien) {
        return !SessionManager.isAdmin() && !com.sibim.db.DatabaseConfig.isOfflineMode()
            && (!bien.isRevisadoPorArea() || bien.isObservadoPorArea());
    }

    /**
     * 12-dic-2026: it also asks «¿Es de tu área?» while the bien waits for that answer. On
     * 11-dic a dirección opened its bienes one by one here and saved them without changing
     * anything — that is how it said «sí es mío y está bien» — and its avance stayed in 0:
     * the answer was only taken in «Revisar mis bienes», and nobody had gone there.
     *
     * @param fotos       the photos the bien has now (URLs)
     * @param ubicaciones suggestions for the ubicación field
     * @return what was captured, over a copy of {@code bien}, or empty if cancelled
     */
    public static Optional<Captura> show(Producto bien, List<String> fotos, List<String> ubicaciones) {
        return show(bien, fotos, ubicaciones, List.of());
    }

    /** @param propuestas what the área already proposed for this bien (newest first): what still
     *                    waits is shown in the fields, and Patrimonio's last «no» with its reason */
    public static Optional<Captura> show(Producto bien, List<String> fotos, List<String> ubicaciones,
                                         List<Solicitud> propuestas) {
        Dialog<Captura> dialog = DialogUtil.create(600);
        dialog.setTitle("Actualizar datos del bien");
        DialogPane pane = dialog.getDialogPane();
        String codigo = bien.getCodigo() != null && !bien.getCodigo().isBlank() ? "  ·  " + bien.getCodigo() : "";
        pane.setHeader(DialogUtil.gradientHeader("mdi2p-pencil-outline", "Actualizar datos",
            bien.getNombre() + codigo, AppColors.PRIMARY_D, AppColors.INDIGO));

        TextField fUbicacion = new TextField(bien.getUbicacion() != null ? bien.getUbicacion() : "");
        fUbicacion.setPromptText("Dónde está el bien (edificio, oficina, piso…)");
        fUbicacion.getStyleClass().add("form-input");
        AutocompleteUtil.attach(fUbicacion, ubicaciones != null ? ubicaciones : List.of());

        ComboBox<String> fEstado = new ComboBox<>(FXCollections.observableArrayList(ESTADOS_FISICOS));
        fEstado.setValue(bien.getEstadoFisico() != null && ESTADOS_FISICOS.contains(bien.getEstadoFisico())
            ? bien.getEstadoFisico() : "");
        fEstado.setMaxWidth(Double.MAX_VALUE);
        fEstado.getStyleClass().add("form-input");
        fEstado.setAccessibleText("Estado físico");

        // The placas and the papers of a vehicle, kept in its descripción, are Patrimonio's.
        TextArea fDesc = new TextArea(com.sibim.service.SituacionVehiculos.libre(bien.getDescripcion()));
        fDesc.setPromptText("Descripción, señas particulares, accesorios…");
        fDesc.setPrefRowCount(3);
        fDesc.setWrapText(true);
        fDesc.getStyleClass().add("form-input");

        List<String> fotosIniciales = new ArrayList<>(fotos != null ? fotos : List.of());
        if (fotosIniciales.isEmpty() && bien.getFotoUrl() != null && !bien.getFotoUrl().isBlank())
            fotosIniciales.add(bien.getFotoUrl());
        GaleriaFotos galeria = new GaleriaFotos(fotosIniciales, dialog, null);
        galeria.conPie(() -> new FotoEnGrande.Pie(
            String.join(" · ", java.util.stream.Stream.of(bien.getCodigo(), bien.getNombre())
                .filter(s -> s != null && !s.isBlank()).map(String::trim).toList()),
            bien.getNumeroSerie(),
            String.join(" ", java.util.stream.Stream.of(bien.getMarca(), bien.getModelo())
                .filter(s -> s != null && !s.isBlank()).map(String::trim).toList()),
            bien.getResguardante()));

        var grid = DialogUtil.formGrid(120);
        int r = 0;
        grid.add(DialogUtil.fieldLabel("Ubicación"),     0, r); grid.add(fUbicacion, 1, r++);
        grid.add(DialogUtil.fieldLabel("Estado físico"), 0, r); grid.add(fEstado,    1, r++);
        grid.add(DialogUtil.fieldLabel("Descripción"),   0, r); grid.add(fDesc,      1, r++);
        grid.add(DialogUtil.fieldLabel("Fotos"),         0, r); grid.add(galeria.nodo, 1, r++);
        Datos datos = proponeDatos() ? new Datos(bien, propuestas != null ? propuestas : List.of()) : null;
        if (datos != null) {
            grid.add(DialogUtil.fieldLabel("Marca y modelo"), 0, r); grid.add(datos.fila(PropuestaDatos.Campo.MARCA, PropuestaDatos.Campo.MODELO), 1, r++);
            grid.add(DialogUtil.fieldLabel("Serie y color"),  0, r); grid.add(datos.fila(PropuestaDatos.Campo.SERIE, PropuestaDatos.Campo.COLOR), 1, r++);
            grid.add(datos.aviso, 1, r++);
        }

        Label nota = new Label(datos != null
            ? "El código, los valores y el resguardante los actualiza Recursos Materiales y Patrimonio."
            : "El código, los valores, el resguardante y los demás datos los actualiza "
              + "Recursos Materiales y Patrimonio.");
        nota.setWrapText(true);
        nota.getStyleClass().add("muted-sm");
        nota.setPadding(new javafx.geometry.Insets(0, 22, 14, 22));

        Pregunta pregunta = preguntaSiEsSuyo(bien) ? new Pregunta(bien) : null;
        VBox cuerpo = new VBox();
        if (pregunta != null) {
            VBox.setMargin(pregunta.caja, new javafx.geometry.Insets(16, 22, 0, 22));
            cuerpo.getChildren().add(pregunta.caja);
        }
        cuerpo.getChildren().addAll(grid, nota);
        DialogUtil.setScrollableContent(pane, cuerpo);
        Button ok = (Button) pane.lookupButton(ButtonType.OK);
        ok.setText("Guardar");
        ok.getStyleClass().add("dialog-ok-btn");
        if (pregunta != null) ok.disableProperty().bind(pregunta.faltaPorQue);

        dialog.setResultConverter(btn -> {
            if (btn != ButtonType.OK) return null;
            Producto p = bien.copia();
            p.setUbicacion(fUbicacion.getText().trim().isEmpty() ? null : fUbicacion.getText().trim());
            String estado = fEstado.getValue();
            p.setEstadoFisico(estado == null || estado.isBlank() ? null : estado);
            p.setDescripcion(com.sibim.service.SituacionVehiculos.cambiada(bien.getDescripcion(), fDesc.getText(),
                com.sibim.service.SituacionVehiculos.datos(bien.getDescripcion())));
            p.setFotosUrls(new ArrayList<>(galeria.fotos));
            Captura c = pregunta == null ? new Captura(p, false, null) : pregunta.captura(p);
            return datos == null ? c : new Captura(c.bien(), c.responde(), c.nota(), datos.escritos());
        });
        Platform.runLater(fUbicacion::requestFocus);
        return dialog.showAndWait();
    }

    /** Marca, modelo, serie and color: the área has the bien in front of it and writes what is
     *  missing or wrong; Patrimonio gets it and puts it with one click (17-dic-2026). Each field
     *  starts with what the bien has, or with what the área already sent and still waits. */
    private static final class Datos {
        final java.util.Map<PropuestaDatos.Campo, TextField> campos = new java.util.EnumMap<>(PropuestaDatos.Campo.class);
        final java.util.Map<PropuestaDatos.Campo, String> inicial = new java.util.EnumMap<>(PropuestaDatos.Campo.class);
        final Label aviso = new Label();

        Datos(Producto bien, List<Solicitud> propuestas) {
            java.util.Map<PropuestaDatos.Campo, String> esperan = PropuestaDatos.juntas(propuestas);
            for (PropuestaDatos.Campo c : PropuestaDatos.Campo.values()) {
                String valor = esperan.containsKey(c) ? esperan.get(c) : c.de(bien);
                if (valor == null || com.sibim.util.ProductoUtils.esSinDato(valor)) valor = "";
                TextField f = new TextField(valor);
                f.setId("propone" + c.etiqueta);
                f.setPromptText(c.etiqueta + (c == PropuestaDatos.Campo.SERIE ? " (la de la placa del equipo)" : ""));
                f.setAccessibleText(c.etiqueta);
                f.getStyleClass().add("form-input");
                f.setTextFormatter(new TextFormatter<String>(ch -> ch.getControlNewText().length() <= 120 ? ch : null));
                javafx.scene.layout.HBox.setHgrow(f, javafx.scene.layout.Priority.ALWAYS);
                f.setMaxWidth(Double.MAX_VALUE);
                campos.put(c, f);
                inicial.put(c, valor);
            }
            Solicitud ultima = propuestas.isEmpty() ? null : propuestas.get(0);
            String texto;
            if (!esperan.isEmpty())
                texto = "Patrimonio todavía no revisa lo que enviaste. Si cambias algo, le llega también.";
            else if (ultima != null && Solicitud.ESTADO_RECHAZADA.equals(ultima.estado()) && ultima.respuesta() != null)
                texto = "Patrimonio no puso lo último que enviaste: «" + ultima.respuesta().trim() + "»";
            else
                texto = "Si falta o está mal, escríbelo como viene en el equipo: le llega a Patrimonio para que lo ponga.";
            aviso.setText(texto);
            aviso.setGraphic(new org.kordamp.ikonli.javafx.FontIcon(
                esperan.isEmpty() ? "mdi2i-information-outline" : "mdi2c-clock-outline"));
            aviso.setWrapText(true);
            aviso.getStyleClass().add("muted-sm");
        }

        javafx.scene.Node fila(PropuestaDatos.Campo a, PropuestaDatos.Campo b) {
            return new javafx.scene.layout.HBox(8, campos.get(a), campos.get(b));
        }

        /** Only what the área changed here: what was already sent and wasn't touched isn't sent again. */
        java.util.Map<PropuestaDatos.Campo, String> escritos() {
            java.util.Map<PropuestaDatos.Campo, String> out = new java.util.EnumMap<>(PropuestaDatos.Campo.class);
            campos.forEach((c, f) -> {
                String ahora = PropuestaDatos.limpio(f.getText());
                if (ahora != null && !ahora.equals(PropuestaDatos.limpio(inicial.get(c)))) out.put(c, ahora);
            });
            return out;
        }
    }

    /** «¿Es de tu área?», the same answer as in «Revisar mis bienes»: «Sí» already chosen
     *  (one who updates a bien has it), «No» asks why and Patrimonio gets the aviso. */
    private static final class Pregunta {
        final RadioButton si = new RadioButton("Sí, es de mi área");
        final RadioButton no = new RadioButton("No es de mi área, o no lo tengo");
        final TextField porQue = new TextField();
        final VBox caja = new VBox(8);
        final javafx.beans.binding.BooleanBinding faltaPorQue;
        /** What the área had said: why it isn't its own, or null when it hadn't answered. */
        final String antes;

        Pregunta(Producto bien) {
            antes = bien.isObservadoPorArea() ? bien.getRevisionAreaNota() : null;
            Label titulo = new Label("¿Este bien es de tu área?",
                new org.kordamp.ikonli.javafx.FontIcon("mdi2c-clipboard-check-outline"));
            titulo.getStyleClass().add("revisar-mensajes-titulo");
            ToggleGroup g = new ToggleGroup();
            si.setToggleGroup(g);
            no.setToggleGroup(g);
            si.setId("esDeMiArea");
            no.setId("noEsDeMiArea");
            (antes == null ? si : no).setSelected(true);
            porQue.setId("porQueNoEs");
            porQue.setText(antes == null ? "" : antes);
            porQue.setPromptText("¿Por qué? Ej. lo tiene Obras Públicas; no está en la oficina");
            porQue.setAccessibleText("Por qué no es de tu área");
            porQue.getStyleClass().add("form-input");
            porQue.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().length() <= 300 ? c : null));
            porQue.visibleProperty().bind(no.selectedProperty());
            porQue.managedProperty().bind(no.selectedProperty());
            no.selectedProperty().addListener((o, a, b) -> { if (b) Platform.runLater(porQue::requestFocus); });
            faltaPorQue = javafx.beans.binding.Bindings.createBooleanBinding(
                () -> no.isSelected() && porQue.getText().isBlank(), no.selectedProperty(), porQue.textProperty());
            Label pie = new Label();
            pie.textProperty().bind(javafx.beans.binding.Bindings.when(no.selectedProperty())
                .then("Al guardar, Patrimonio recibe el aviso y lo revisa.")
                .otherwise("Al guardar, cuenta como revisado en el avance de tu área."));
            pie.getStyleClass().add("muted-sm");
            pie.setWrapText(true);

            javafx.scene.layout.FlowPane opciones = new javafx.scene.layout.FlowPane(22, 6, si, no);
            caja.getStyleClass().add("revisar-mensajes");
            caja.getChildren().add(titulo);
            if (bien.getMensajePatrimonio() != null) {
                Label dice = new Label("Patrimonio te dice: «" + bien.getMensajePatrimonio().trim() + "»");
                dice.getStyleClass().add("revisar-mensaje");
                dice.setWrapText(true);
                caja.getChildren().add(dice);
            }
            caja.getChildren().addAll(opciones, porQue, pie);
        }

        Captura captura(Producto p) {
            String nota = no.isSelected() ? porQue.getText().trim() : null;
            return new Captura(p, nota == null || !nota.equals(antes), nota);
        }
    }
}
