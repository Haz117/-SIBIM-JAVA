package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.service.ReporteParqueVehicularService;
import com.sibim.service.SituacionVehiculos;
import com.sibim.service.SituacionVehiculos.Datos;
import com.sibim.service.SituacionVehiculos.Tiene;
import com.sibim.util.DialogUtil;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * The placas, the estatus and the papers of a vehicle in the bien's form, each in its own field
 * (see {@link SituacionVehiculos}: they are kept in its descripción). Only for a vehicle, or for a
 * bien whose descripción has any of them. A tarjeta or a póliza with its número is one it has, so
 * their «Sí / No» is answered by the número.
 */
final class CamposVehiculo {

    static final List<String> ESTATUS = List.of("Funcionando", "Descompuesta", "Retenida", "Mal estado");

    final TextField fPlacas = new TextField();
    final ComboBox<String> fEstatus = new ComboBox<>(FXCollections.observableArrayList(ESTATUS));
    final ComboBox<Tiene> fTarjeta, fSeguro, fTenencia, fVerificacion;

    private final Datos antes;
    private final boolean deVehiculo;
    private final TextField noTarjeta, noPoliza;
    /** What is hidden when it isn't a vehicle. */
    private final List<Node> suyos = new ArrayList<>();

    CamposVehiculo(Producto existing, TextField noTarjeta, TextField noPoliza) {
        this.noTarjeta = noTarjeta;
        this.noPoliza = noPoliza;
        antes = SituacionVehiculos.datos(existing != null ? existing.getDescripcion() : null);
        deVehiculo = !antes.vacio() || (existing != null && ReporteParqueVehicularService.esVehiculo(existing));

        fPlacas.setText(antes.placas());
        fPlacas.setPromptText("Ej. ABC123D, o NO si no tiene");
        fPlacas.getStyleClass().add("form-input");
        fPlacas.setAccessibleText("Placas");
        fEstatus.setEditable(true);
        fEstatus.setValue(antes.estatus());
        // The editor gets the value only once it is on screen; saved without opening that tab, it was lost.
        fEstatus.getEditor().setText(antes.estatus());
        fEstatus.setPromptText("Funcionando, Descompuesta…");
        fEstatus.setMaxWidth(Double.MAX_VALUE);
        fEstatus.getStyleClass().add("form-input");
        fEstatus.setAccessibleText("Estatus del vehículo");
        fTarjeta = siNo(antes.tarjeta(), "Tiene tarjeta de circulación");
        fSeguro = siNo(antes.seguro(), "Tiene seguro");
        fTenencia = siNo(antes.tenencia(), "Tenencia pagada");
        fVerificacion = siNo(antes.verificacion(), "Verificación");
        fTarjeta.disableProperty().bind(escrito(noTarjeta));
        fSeguro.disableProperty().bind(escrito(noPoliza));
    }

    private static javafx.beans.binding.BooleanBinding escrito(TextField t) {
        return javafx.beans.binding.Bindings.createBooleanBinding(
            () -> t.isDisabled() || (t.getText() != null && !t.getText().isBlank()), t.textProperty(), t.disabledProperty());
    }

    private static ComboBox<Tiene> siNo(String escrito, String que) {
        ComboBox<Tiene> c = new ComboBox<>(FXCollections.observableArrayList(Tiene.SIN_DATO, Tiene.SI, Tiene.NO));
        c.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Tiene t) { return t == null || t == Tiene.SIN_DATO ? "Sin dato" : t.texto(); }
            @Override public Tiene fromString(String s) { return Tiene.SIN_DATO; }
        });
        c.setValue(SituacionVehiculos.tiene(escrito));
        c.getStyleClass().add("form-input");
        c.setMinWidth(104);
        c.setPrefWidth(104);
        c.setAccessibleText(que);
        return c;
    }

    /** Adds its rows to the form's «Vehículos», around the motor. @return the next row */
    int agregar(GridPane g, int fila, TextField noMotor, TextField cilindraje) {
        renglon(g, fila++, "Placas", fPlacas, true);
        renglon(g, fila++, "Estatus", fEstatus, true);
        renglon(g, fila++, "N° de Motor", noMotor, false);
        renglon(g, fila++, "Cilindraje", cilindraje, true);
        renglon(g, fila++, "N° Tarjeta Circ.", con(noTarjeta, fTarjeta), false);
        renglon(g, fila++, "N° Póliza Seguro", con(noPoliza, fSeguro), false);
        Label verificacion = DialogUtil.fieldLabel("Verificación");
        verificacion.setLabelFor(fVerificacion);
        verificacion.setMinWidth(Region.USE_PREF_SIZE);
        HBox dos = new HBox(12, fTenencia, verificacion, fVerificacion);
        dos.setAlignment(Pos.CENTER_LEFT);
        renglon(g, fila++, "Tenencia pagada", dos, true);
        suyos.add(fTarjeta);
        suyos.add(fSeguro);
        return fila;
    }

    private void renglon(GridPane g, int fila, String etiqueta, Node campo, boolean soloVehiculo) {
        Label l = DialogUtil.fieldLabel(etiqueta);
        if (campo instanceof Control c) l.setLabelFor(c);
        g.add(l, 0, fila);
        g.add(campo, 1, fila);
        if (soloVehiculo) { suyos.add(l); suyos.add(campo); }
    }

    private static HBox con(TextField numero, ComboBox<Tiene> tiene) {
        HBox h = new HBox(8, numero, tiene);
        h.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(numero, Priority.ALWAYS);
        numero.setMaxWidth(Double.MAX_VALUE);
        return h;
    }

    /** Shown for a vehicle, also for a new one as its category says so. */
    void segunClave(String clave) {
        boolean ver = deVehiculo || (clave != null && clave.trim().startsWith("1.2.4.4"));
        for (Node n : suyos) { n.setVisible(ver); n.setManaged(ver); }
    }

    /** Whether the descripción is shown without them, so the form says where they are. */
    boolean aparte() { return deVehiculo; }

    Datos datos() {
        String estatus = fEstatus.getEditor().getText();
        return new Datos(fPlacas.getText(), estatus, SituacionVehiculos.escrito(tieneTarjeta(), antes.tarjeta()),
            SituacionVehiculos.escrito(fTenencia.getValue(), antes.tenencia()),
            SituacionVehiculos.escrito(tieneSeguro(), antes.seguro()),
            SituacionVehiculos.escrito(fVerificacion.getValue(), antes.verificacion()));
    }

    /** With its número typed now where it said «no», it is yes; nothing new is written where nothing was. */
    private Tiene tieneTarjeta() { return conNumero(noTarjeta, fTarjeta); }
    private Tiene tieneSeguro() { return conNumero(noPoliza, fSeguro); }

    private static Tiene conNumero(TextField numero, ComboBox<Tiene> tiene) {
        boolean hay = numero.getText() != null && !numero.getText().isBlank();
        return hay && tiene.getValue() == Tiene.NO ? Tiene.SI : tiene.getValue();
    }

    /** The whole descripción to save, with what its own box says. */
    String descripcion(String antesEntera, String libre) {
        return SituacionVehiculos.cambiada(antesEntera, libre, datos());
    }

    List<Control> controles() {
        return List.of(fPlacas, fEstatus, fTenencia, fVerificacion);
    }

    void wireDirty(Runnable markDirty) {
        fPlacas.textProperty().addListener((o, a, b) -> markDirty.run());
        fEstatus.getEditor().textProperty().addListener((o, a, b) -> markDirty.run());
        for (ComboBox<Tiene> c : List.of(fTarjeta, fSeguro, fTenencia, fVerificacion))
            c.valueProperty().addListener((o, a, b) -> markDirty.run());
    }
}
