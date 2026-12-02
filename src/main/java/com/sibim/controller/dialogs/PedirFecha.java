package com.sibim.controller.dialogs;

import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * One date for one or several préstamos/comodatos (2-dic-2026): the day they came back,
 * or the new end of the plazo. The ones it applies to are listed, and a wrong date is
 * said in the window, which stays open, instead of after it closed.
 */
public final class PedirFecha {

    private PedirFecha() {}

    /** @param cuales   one line per document it applies to («PRS-… · TES/58 Librero»)
     *  @param atajos   quick buttons as {texto, días desde {@code base}}, or empty
     *  @param error    what is wrong with a date, or null when it is fine
     *  @return the date, or empty when cancelled */
    public static Optional<LocalDate> pedir(String icono, String titulo, String subtitulo, List<String> cuales,
                                            String etiqueta, LocalDate inicial, LocalDate base, List<Object[]> atajos,
                                            Function<LocalDate, String> error, String textoOk) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle(titulo);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(520);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        HBox header = DialogUtil.gradientHeader(icono, titulo, subtitulo, AppColors.PRIMARY, AppColors.PRIMARY_D);

        VBox lista = new VBox(3);
        for (String c : cuales.subList(0, Math.min(6, cuales.size()))) {
            Label l = new Label(c);
            l.getStyleClass().add("dlg-detail-value");
            l.setTextOverrun(OverrunStyle.ELLIPSIS);
            lista.getChildren().add(l);
        }
        if (cuales.size() > 6) {
            Label mas = new Label("y " + FormatUtils.plural(cuales.size() - 6, "más", "más"));
            mas.getStyleClass().add("muted-sm");
            lista.getChildren().add(mas);
        }

        DatePicker fecha = new DatePicker(inicial);
        fecha.setId("fecha");
        fecha.setConverter(FormatUtils.datePickerConverter());
        fecha.getStyleClass().add("form-input");
        fecha.setMaxWidth(Double.MAX_VALUE);
        Label lEtiqueta = DialogUtil.fieldLabel(etiqueta);

        FlowPane rapidos = new FlowPane(6, 6);
        for (Object[] a : atajos) {
            Button b = new Button((String) a[0]);
            b.getStyleClass().addAll("btn-secondary", "btn-sm");
            b.setOnAction(e -> fecha.setValue(base.plusDays(((Number) a[1]).longValue())));
            rapidos.getChildren().add(b);
        }

        Label lblError = new Label();
        lblError.getStyleClass().add("field-error-label");
        lblError.setWrapText(true);
        lblError.setVisible(false);
        lblError.setManaged(false);

        VBox cuerpo = new VBox(10, lista, lEtiqueta, fecha);
        if (!atajos.isEmpty()) cuerpo.getChildren().add(rapidos);
        cuerpo.getChildren().add(lblError);
        cuerpo.setPadding(new Insets(4, 22, 16, 22));
        cuerpo.setAlignment(Pos.TOP_LEFT);
        dialog.getDialogPane().setContent(new VBox(10, header, cuerpo));

        Button ok = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        ok.setText(textoOk);
        ok.getStyleClass().add("dialog-ok-btn");
        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            // A date typed and not confirmed with Enter is still in the editor.
            try {
                LocalDate escrita = fecha.getConverter().fromString(fecha.getEditor().getText());
                if (escrita != null) fecha.setValue(escrita);
            } catch (Exception ignorada) { /* the check below says it */ }
            String e = error.apply(fecha.getValue());
            if (e != null) {
                ev.consume();
                lblError.setText(e);
                lblError.setVisible(true);
                lblError.setManaged(true);
                AnimationUtils.shake(lblError);
            }
        });
        javafx.application.Platform.runLater(fecha::requestFocus);
        return dialog.showAndWait().filter(b -> b == ButtonType.OK).map(b -> fecha.getValue());
    }
}
