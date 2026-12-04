package com.sibim.controller;

import com.sibim.model.AuditLog;
import com.sibim.service.HistoriaAuditoria;
import com.sibim.service.LecturaAuditoria;
import com.sibim.util.AnimationUtils;
import com.sibim.util.EtiquetasAuditoria;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextFlow;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** The side of Auditoría (2-dic-2026): what changed in the thing chosen, each change in its box,
 *  before crossed out and after in bold; for a change of person, the two resguardos too.
 *  Package-private — only used by AuditoriaController. */
final class AuditoriaPanel {

    private final VBox panel;
    private final Consumer<AuditLog> verTodo;

    AuditoriaPanel(VBox panel, Consumer<AuditLog> verTodo) {
        this.panel = panel;
        this.verTodo = verTodo;
        panel.setFocusTraversable(false);
        mostrar(null);
    }

    void mostrar(HistoriaAuditoria.Evento e) {
        if (e == null) { panel.getChildren().setAll(vacio()); return; }
        AuditLog a = e.principal();
        LecturaAuditoria.Lectura l = AuditoriaColumnSetup.lectura(a);

        // Top: the acción, when and who; what it is about and its área.
        Label pill = new Label(e.juntos().isEmpty() ? EtiquetasAuditoria.accion(a.getAccion()) : "Cambio de persona");
        pill.getStyleClass().addAll("audit-pill", EtiquetasAuditoria.tono(a.getAccion()));
        pill.setMinWidth(Label.USE_PREF_SIZE);
        Label cuando = new Label(EtiquetasAuditoria.cuando(a.getCreadoEn(), LocalDate.now())
            + (a.getUsuarioNombre() == null || a.getUsuarioNombre().isBlank() ? "" : " · " + a.getUsuarioNombre()));
        cuando.getStyleClass().add("audit-panel-cuando");
        cuando.setWrapText(true);
        if (a.getCreadoEn() != null) cuando.setTooltip(new Tooltip(a.getCreadoEn().format(EtiquetasAuditoria.CON_SEGUNDOS)));
        HBox linea = new HBox(8, pill, cuando);
        linea.setAlignment(Pos.CENTER_LEFT);
        Label titulo = new Label(HistoriaAuditoria.sobre(a, l));
        titulo.getStyleClass().add("audit-panel-titulo");
        titulo.setWrapText(true);
        VBox cabeza = new VBox(6, linea, titulo);
        if (l.area() != null && !l.area().isBlank()) {
            Label area = new Label(l.area());
            area.getStyleClass().add("audit-panel-area");
            area.setWrapText(true);
            cabeza.getChildren().add(area);
        }
        cabeza.getStyleClass().add("audit-panel-cabeza");

        // What changed.
        VBox cuerpo = new VBox(8);
        cuerpo.getStyleClass().add("audit-panel-cuerpo");
        List<LecturaAuditoria.Cambio> cambios = HistoriaAuditoria.cambios(a, l);
        cuerpo.getChildren().add(seccion("QUÉ CAMBIÓ"));
        if (!cambios.isEmpty()) {
            for (LecturaAuditoria.Cambio c : cambios) cuerpo.getChildren().add(caja(c));
        } else {
            TextFlow f = new TextFlow();
            f.getChildren().setAll(AuditoriaHistoriaCelda.textos(e.frase()));
            f.getStyleClass().add("audit-nota");
            cuerpo.getChildren().add(f);
            String d = Objects.requireNonNullElse(a.getDetalle(), "").trim();
            if (!d.isEmpty() && !d.equals(e.texto())) cuerpo.getChildren().add(nota(d));
        }
        if (!e.juntos().isEmpty()) {
            cuerpo.getChildren().add(seccion("SUS RESGUARDOS"));
            for (AuditLog j : e.juntos()) cuerpo.getChildren().add(nota(Objects.requireNonNullElse(j.getDetalle(), "")));
        }
        ScrollPane scroll = new ScrollPane(cuerpo);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().addAll("edge-to-edge", "audit-panel-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // Below: its whole history, and copy it.
        HBox pie = new HBox(8);
        pie.getStyleClass().add("audit-panel-pie");
        pie.setAlignment(Pos.CENTER_LEFT);
        if (a.getEntidadId() != null && !a.getEntidadId().isBlank() && !"sesion".equals(a.getEntidad())) {
            Button todo = new Button("Ver todo lo de " + (l.numero() != null ? l.numero() : "este registro"));
            todo.setGraphic(new FontIcon("mdi2h-history"));
            todo.getStyleClass().add("btn-secondary");
            todo.setTooltip(new Tooltip("Toda su historia, del más nuevo al más viejo"));
            todo.setOnAction(ev -> verTodo.accept(a));
            pie.getChildren().add(todo);
        }
        Button copiar = new Button("Copiar");
        copiar.setGraphic(new FontIcon("mdi2c-content-copy"));
        copiar.getStyleClass().add("btn-ghost");
        copiar.setOnAction(ev -> {
            ClipboardContent cc = new ClipboardContent();
            StringBuilder sb = new StringBuilder(AuditoriaDetailDialog.textoParaCopiar(a, l));
            for (AuditLog j : e.juntos()) sb.append("\n").append(j.getDetalle());
            cc.putString(sb.toString());
            Clipboard.getSystemClipboard().setContent(cc);
            if (panel.getScene() != null) NotificacionUtil.exito(panel.getScene(), "Copiado");
        });
        pie.getChildren().add(copiar);

        panel.getChildren().setAll(cabeza, scroll, pie);
        AnimationUtils.fadeIn(scroll, 140, 0);
    }

    /** Before anything is chosen. */
    private static Node vacio() {
        FontIcon i = new FontIcon("mdi2c-cursor-default-click-outline");
        i.getStyleClass().add("audit-panel-vacio-icono");
        Label t = new Label("Elige un renglón");
        t.getStyleClass().add("audit-panel-vacio-titulo");
        Label s = new Label("Aquí ves qué cambió: lo de antes tachado y lo de ahora en negritas");
        s.getStyleClass().add("audit-panel-vacio-texto");
        s.setWrapText(true);
        s.setAlignment(Pos.CENTER);
        s.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox v = new VBox(8, i, t, s);
        v.setAlignment(Pos.CENTER);
        v.setPadding(new Insets(24));
        VBox.setVgrow(v, Priority.ALWAYS);
        return v;
    }

    private static Label seccion(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("audit-panel-seccion");
        return l;
    }

    /** One change: its name, and before → after. */
    private static Node caja(LecturaAuditoria.Cambio c) {
        Label campo = new Label(capital(c.campo()));
        campo.getStyleClass().add("audit-cambio-campo");
        campo.setWrapText(true);
        VBox caja = new VBox(4, campo);
        caja.getStyleClass().add("audit-cambio");
        if (c.antes() != null || c.ahora() != null) {
            Label antes = new Label(c.antes() == null ? "(vacío)" : c.antes());
            antes.getStyleClass().add(c.antes() == null ? "audit-vacio" : "audit-antes");
            antes.setWrapText(true);
            Label flecha = new Label("→");
            flecha.getStyleClass().add("audit-flecha");
            Label ahora = new Label(c.ahora() == null ? "(vacío)" : c.ahora());
            ahora.getStyleClass().add(c.ahora() == null ? "audit-vacio" : "audit-ahora");
            ahora.setWrapText(true);
            GridPane g = new GridPane();
            g.setHgap(8);
            ColumnConstraints c0 = new ColumnConstraints(), c1 = new ColumnConstraints(), c2 = new ColumnConstraints();
            c0.setPercentWidth(46);
            c2.setPercentWidth(46);
            c0.setHgrow(Priority.ALWAYS);
            c2.setHgrow(Priority.ALWAYS);
            g.getColumnConstraints().addAll(c0, c1, c2);
            g.addRow(0, antes, flecha, ahora);
            caja.getChildren().add(g);
            caja.setAccessibleText(capital(c.campo()) + ": antes " + antes.getText() + ", ahora " + ahora.getText());
        }
        return caja;
    }

    private static Label nota(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("audit-nota");
        l.setWrapText(true);
        l.setMaxWidth(Double.MAX_VALUE);
        return l;
    }

    private static String capital(String s) {
        return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
