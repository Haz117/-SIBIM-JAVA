package com.sibim.controller;

import com.sibim.service.HistoriaAuditoria;
import com.sibim.util.EtiquetasAuditoria;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** A row of the Auditoría story (2-dic-2026): a day's heading, or the hour, the disc with its
 *  icon, the sentence (the bien in bold, the people in guinda, what was crossed out) with its
 *  second line, and the acción. Package-private — only used by AuditoriaController. */
final class AuditoriaHistoriaCelda extends ListCell<HistoriaAuditoria.Renglon> {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    /** What the hour, the disc, the acción and the margins take from the row's width. */
    private static final double FIJO = 18 * 2 + 46 + 34 + 12 * 3 + 14;

    static void instalar(ListView<HistoriaAuditoria.Renglon> lista) {
        lista.setCellFactory(lv -> new AuditoriaHistoriaCelda(lv));
    }

    // A day
    private final Label diaNombre = new Label(), diaFecha = new Label();
    private final HBox dia = new HBox(10, diaNombre, diaFecha);
    // An event
    private final Label hora = new Label();
    private final FontIcon icono = new FontIcon();
    private final StackPane disco = new StackPane(icono);
    private final TextFlow frase = new TextFlow();
    private final Label meta = new Label();
    private final Label pill = new Label();
    private final HBox evento;

    private AuditoriaHistoriaCelda(ListView<HistoriaAuditoria.Renglon> lv) {
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setPrefWidth(0);   // the list's width, not the sentence's: it wraps instead of scrolling sideways
        diaNombre.getStyleClass().add("audit-dia-nombre");
        diaFecha.getStyleClass().add("audit-dia-fecha");
        dia.setAlignment(Pos.BASELINE_LEFT);
        dia.getStyleClass().add("audit-dia");

        hora.getStyleClass().add("audit-hora");
        hora.setMinWidth(46);
        disco.getStyleClass().add("audit-disco");
        disco.setMinSize(34, 34);
        disco.setMaxSize(34, 34);
        icono.getStyleClass().add("audit-disco-icono");
        frase.getStyleClass().add("audit-frase");
        meta.getStyleClass().add("audit-meta");
        meta.setWrapText(true);
        meta.setMinHeight(Region.USE_PREF_SIZE);   // its whole second line, not «Recursos…»
        pill.getStyleClass().add("audit-pill");
        pill.setMinWidth(Region.USE_PREF_SIZE);
        VBox textos = new VBox(2, frase, meta);
        HBox.setHgrow(textos, Priority.ALWAYS);
        // The sentence wraps at what is left beside the hour, the disc and the acción.
        frase.prefWidthProperty().bind(Bindings.createDoubleBinding(
            () -> Math.max(220, lv.getWidth() - FIJO - pill.getWidth()), lv.widthProperty(), pill.widthProperty()));
        frase.maxWidthProperty().bind(frase.prefWidthProperty());
        meta.maxWidthProperty().bind(frase.prefWidthProperty());
        evento = new HBox(12, hora, disco, textos, pill);
        evento.setAlignment(Pos.TOP_LEFT);
        evento.getStyleClass().add("audit-evento");
        HBox.setMargin(hora, new javafx.geometry.Insets(8, 0, 0, 0));
        HBox.setMargin(pill, new javafx.geometry.Insets(6, 0, 0, 0));

        // A day's heading isn't chosen with the mouse.
        addEventFilter(MouseEvent.MOUSE_PRESSED, e -> { if (getItem() instanceof HistoriaAuditoria.Dia) e.consume(); });
        setAccessibleRole(AccessibleRole.LIST_ITEM);
    }

    @Override protected void updateItem(HistoriaAuditoria.Renglon r, boolean empty) {
        super.updateItem(r, empty);
        getStyleClass().removeAll("audit-celda-dia", "audit-celda-evento");
        if (empty || r == null) { setGraphic(null); setAccessibleText(null); return; }
        if (r instanceof HistoriaAuditoria.Dia d) {
            String[] n = HistoriaAuditoria.nombreDelDia(d.fecha(), LocalDate.now());
            diaNombre.setText(n[0]);
            diaFecha.setText(n[1]);
            getStyleClass().add("audit-celda-dia");
            setGraphic(dia);
            setAccessibleText(n[1].isEmpty() ? n[0] : n[0] + ", " + n[1]);
            return;
        }
        HistoriaAuditoria.Evento e = (HistoriaAuditoria.Evento) r;
        getStyleClass().add("audit-celda-evento");
        hora.setText(e.principal().getCreadoEn() == null ? "" : e.principal().getCreadoEn().format(HORA));
        String tono = EtiquetasAuditoria.tono(e.principal().getAccion());           // audit-pill-verde…
        disco.getStyleClass().removeIf(c -> c.startsWith("audit-disco-") && !c.equals("audit-disco-icono"));
        disco.getStyleClass().add(tono.replace("audit-pill-", "audit-disco-"));
        icono.setIconLiteral(e.icono());
        frase.getChildren().setAll(textos(e.frase()));
        meta.setText(e.meta());
        meta.setVisible(!e.meta().isBlank());
        meta.setManaged(!e.meta().isBlank());
        pill.setText(e.juntos().isEmpty() ? EtiquetasAuditoria.accion(e.principal().getAccion()) : "Cambio de persona");
        pill.getStyleClass().removeAll("audit-pill-verde", "audit-pill-guinda", "audit-pill-dorado", "audit-pill-neutro");
        pill.getStyleClass().add(tono);
        setGraphic(evento);
        setAccessibleText(e.texto() + ". " + pill.getText() + ", "
            + EtiquetasAuditoria.cuando(e.principal().getCreadoEn(), LocalDate.now())
            + (e.meta().isBlank() ? "" : ". " + e.meta()));
    }

    /** The pieces of a sentence as text, each with its look. */
    static List<Text> textos(List<HistoriaAuditoria.Parte> partes) {
        List<Text> out = new ArrayList<>();
        for (HistoriaAuditoria.Parte p : partes) {
            Text t = new Text(p.texto());
            t.getStyleClass().addAll("audit-t", "audit-t-" + p.estilo().name().toLowerCase(java.util.Locale.ROOT));
            out.add(t);
        }
        return out;
    }
}
