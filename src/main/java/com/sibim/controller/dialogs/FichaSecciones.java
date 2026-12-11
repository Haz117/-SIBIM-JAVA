package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.service.SituacionVehiculos;
import com.sibim.util.AppColors;
import com.sibim.util.CategoriaIcons;
import com.sibim.util.FormatUtils;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The pieces of the ficha del bien by sections (11-dic-2026, sample «A»): each section a white
 * box with its title and its icon in a pink square, each dato its gray name with a drawing and
 * its dark value, and a vehicle's papers as ✓ and ✗ instead of read in its descripción. The
 * same boxes serve Equipos por cuenta and Errores de los equipos. Colors in
 * {@code 24-secciones-ficha-equipos.css}; no icon is colored with setStyle.
 */
final class FichaSecciones {

    private FichaSecciones() {}

    /** A dato: its drawing, its name and its value. */
    record Dato(String icono, String clave, Node valor) {}

    /** How a paper of a vehicle stands. */
    enum Estado { SI, NO, OTRO }

    /** A paper of a vehicle (or a neutral dato of it, as its cilindros): what it is and what it says. */
    record Papel(String clave, String valor, Estado estado, String icono) {}

    // ── Sections ────────────────────────────────────────────────────────────────────────────

    static VBox seccion(String icono, String titulo, Node derecha, Node cuerpo) {
        return seccion(icono, new Label(titulo), derecha, cuerpo);
    }

    /** @param titulo a Label so its text can change later (Mantenimiento counts what is pending) */
    static VBox seccion(String icono, Label titulo, Node derecha, Node cuerpo) {
        FontIcon fi = new FontIcon(icono);
        fi.getStyleClass().add("ficha-seccion-icono");
        StackPane caja = new StackPane(fi);
        caja.getStyleClass().add("ficha-seccion-icono-caja");
        titulo.getStyleClass().add("ficha-seccion-titulo");
        titulo.setMinWidth(Region.USE_PREF_SIZE);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox cab = new HBox(8, caja, titulo, espacio);
        if (derecha != null) cab.getChildren().add(derecha);
        cab.setAlignment(Pos.CENTER_LEFT);
        cab.getStyleClass().add("ficha-seccion-cab");
        VBox cuerpoCaja = new VBox(6, cuerpo);
        cuerpoCaja.getStyleClass().add("ficha-seccion-cuerpo");
        VBox s = new VBox(cab, cuerpoCaja);
        s.getStyleClass().add("ficha-seccion");
        s.setMinHeight(Region.USE_PREF_SIZE);
        return s;
    }

    // ── Datos ───────────────────────────────────────────────────────────────────────────────

    static Dato dato(String icono, String clave, String texto) {
        return new Dato(icono, clave, valor(texto));
    }

    /** A value that wraps and is never cut (27-nov-2026: a Ubicación of two lines lost the second). */
    static Label valor(String texto) {
        Label v = new Label(texto == null || texto.isBlank() ? "—" : texto.trim());
        v.getStyleClass().add("ficha-dato-valor");
        v.setWrapText(true);
        v.setMaxWidth(Double.MAX_VALUE);
        v.setMinHeight(Region.USE_PREF_SIZE);
        return v;
    }

    static Label mono(String texto) {
        Label v = valor(texto);
        v.getStyleClass().add("ficha-mono");
        return v;
    }

    static GridPane datos(List<Dato> datos) {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(7);
        ColumnConstraints claves = new ColumnConstraints();
        claves.setMinWidth(150);   // wider when a name needs it, as the old grid
        ColumnConstraints valores = new ColumnConstraints();
        valores.setPrefWidth(300);
        valores.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(claves, valores);
        for (int i = 0; i < datos.size(); i++) {
            Dato d = datos.get(i);
            FontIcon fi = new FontIcon(d.icono());
            Label k = new Label(d.clave(), fi);
            k.getStyleClass().add("ficha-dato-clave");
            k.setMinWidth(Region.USE_PREF_SIZE);
            g.add(k, 0, i);
            g.add(d.valor(), 1, i);
            GridPane.setValignment(k, javafx.geometry.VPos.TOP);
        }
        return g;
    }

    // ── Pills ───────────────────────────────────────────────────────────────────────────────

    /** @param variante ok, gris, ambar, rojo or guinda */
    static HBox chip(String icono, String texto, String variante) {
        Label l = new Label(texto);
        l.setMinWidth(Region.USE_PREF_SIZE);
        HBox c = icono == null ? new HBox(l) : new HBox(4, new FontIcon(icono), l);
        c.getStyleClass().addAll("ficha-chip", "ficha-chip-" + variante);
        c.setAlignment(Pos.CENTER_LEFT);
        c.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return c;
    }

    /** The categoría as Bienes shows it: its icon in its color, the pill tinted with it. */
    static HBox categoria(String nombre, String hex) {
        String base = hex != null && !hex.isBlank() ? hex : "#64748B";
        Color color;
        try { color = Color.web(base); } catch (IllegalArgumentException e) { color = Color.web("#64748B"); base = "#64748B"; }
        String legible = AppColors.legibleSobreTinte(base, 0.08, AppColors.CONTRASTE_TEXTO);
        FontIcon fi = CategoriaIcons.iconFor(nombre);
        fi.setIconSize(13);
        fi.setIconColor(Color.web(AppColors.legibleSobreTinte(base, 0.17, AppColors.CONTRASTE_ICONO)));
        StackPane bola = new StackPane(fi);
        bola.getStyleClass().add("bien-cat-bola");
        bola.setMinSize(22, 22);
        bola.setMaxSize(22, 22);
        bola.setStyle("-fx-background-color: " + AppColors.rgba(color, 0.17) + "; -fx-background-radius: 99;");
        Label l = new Label(nombre);
        l.getStyleClass().add("bien-cat-nombre");
        l.setStyle("-fx-text-fill: " + legible + ";");
        l.setWrapText(true);
        HBox p = new HBox(7, bola, l);
        p.getStyleClass().add("bien-cat");
        p.setStyle("-fx-background-color: " + AppColors.rgba(color, 0.08) + ";");
        p.setAlignment(Pos.CENTER_LEFT);
        p.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return p;
    }

    // ── A vehicle's papers ──────────────────────────────────────────────────────────────────

    /** What the ficha shows of a vehicle, in order: placas, the four papers, cilindros and motor. */
    static List<Papel> papeles(Producto p) {
        SituacionVehiculos.Situacion s = SituacionVehiculos.de(p);
        List<Papel> r = new ArrayList<>();
        if (s.placas().isBlank()) r.add(new Papel("Placas", "Sin dato", Estado.OTRO, null));
        else if (s.sinPlacas()) r.add(new Papel("Placas", "No tiene", Estado.NO, null));
        else r.add(new Papel("Placas", s.placas(), Estado.SI, null));
        r.add(papel("Tarjeta de circulación", s.tarjeta(), p.getNoTarjetaCirculacion()));
        r.add(papel("Tenencia pagada", s.tenencia(), null));
        r.add(papel("Seguro", s.seguro(), hay(p.getNoPolizaSeguro()) ? "póliza " + p.getNoPolizaSeguro().trim() : null));
        r.add(papel("Verificación", s.verificacion(), null));
        if (hay(p.getCilindraje())) r.add(new Papel("Cilindros", p.getCilindraje().trim(), Estado.OTRO, "mdi2e-engine-outline"));
        // Only a real número de motor: many vehicles have «NO» or «S/N» written there.
        if (hay(p.getNoMotor()) && p.getNoMotor().chars().anyMatch(Character::isDigit))
            r.add(new Papel("Motor", p.getNoMotor().trim(), Estado.OTRO, "mdi2e-engine-outline"));
        return r;
    }

    private static Papel papel(String clave, SituacionVehiculos.Tiene t, String cual) {
        return switch (t) {
            case SI -> new Papel(clave, cual == null || cual.isBlank() ? "Sí" : "Sí · " + cual.trim(), Estado.SI, null);
            case NO -> new Papel(clave, "No", Estado.NO, null);
            case SIN_DATO -> new Papel(clave, "Sin dato", Estado.OTRO, null);
        };
    }

    /** The vehicle's estatus for the section's title: «Funcionando», green; broken or retained in red/amber. */
    static HBox estatus(Producto p) {
        SituacionVehiculos.Situacion s = SituacionVehiculos.de(p);
        if (s.estatus().isBlank()) return null;
        String texto = FormatUtils.estado(s.estatus().toLowerCase(Locale.ROOT));
        if (s.descompuesto()) return chip("mdi2c-car-cog", texto, "rojo");
        if (s.retenido()) return chip("mdi2a-alert-outline", texto, "ambar");
        return chip("mdi2c-check", texto, "ok");
    }

    /** The papers in three columns. */
    static GridPane papelesEnRejilla(List<Papel> papeles) {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100.0 / 3);
            c.setHgrow(Priority.ALWAYS);
            g.getColumnConstraints().add(c);
        }
        for (int i = 0; i < papeles.size(); i++) {
            Papel pa = papeles.get(i);
            String icono = pa.icono() != null ? pa.icono() : switch (pa.estado()) {
                case SI -> "mdi2c-check-circle";
                case NO -> "mdi2c-close-circle";
                case OTRO -> "mdi2h-help-circle-outline";
            };
            Label k = new Label(pa.clave());
            k.getStyleClass().add("ficha-papel-clave");
            Label v = new Label(pa.valor());
            v.getStyleClass().add("ficha-papel-valor");
            v.setWrapText(true);
            v.setMinHeight(Region.USE_PREF_SIZE);
            VBox textos = new VBox(1, k, v);
            textos.setMinWidth(0);
            HBox caja = new HBox(8, new FontIcon(icono), textos);
            caja.setAlignment(Pos.CENTER_LEFT);
            caja.getStyleClass().addAll("ficha-papel", "ficha-papel-" + switch (pa.estado()) {
                case SI -> "si"; case NO -> "no"; case OTRO -> "otro"; });
            caja.setMaxWidth(Double.MAX_VALUE);
            caja.setAccessibleText(pa.clave() + ": " + pa.valor());
            g.add(caja, i % 3, i / 3);
        }
        return g;
    }

    /** The descripción to show: of a vehicle without the six sentences its section already shows. */
    static String descripcion(Producto p, boolean vehiculo) {
        String d = p.getDescripcion();
        if (d == null || d.isBlank()) return "";
        return vehiculo ? SituacionVehiculos.libre(d) : d.trim();
    }

    static boolean hay(String s) { return s != null && !s.isBlank(); }
}
