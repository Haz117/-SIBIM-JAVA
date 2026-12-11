package com.sibim.util;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Locale;

/**
 * The estado físico as Bienes shows it (4-dic-2026): a pill with a drawing and its word, green
 * for good, amber for regular, red for bad, gray for anything else. In one place so the ficha
 * del bien (11-dic-2026) shows it the same; the colors are the CSS rules {@code .bien-estado-*}.
 */
public final class EstadoFisico {

    private EstadoFisico() {}

    /** The CSS class of its color. */
    public static String clase(String estado) {
        String u = estado == null ? "" : estado.strip().toUpperCase(Locale.ROOT);
        return switch (u) {
            case "BUENO", "EXCELENTE", "NUEVO" -> "bien-estado-bueno";
            case "REGULAR" -> "bien-estado-regular";
            case "MALO", "DEFICIENTE" -> "bien-estado-malo";
            default -> "bien-estado-otro";
        };
    }

    /** Its drawing. */
    public static String icono(String estado) {
        return switch (clase(estado)) {
            case "bien-estado-bueno" -> "mdi2c-check-circle-outline";
            case "bien-estado-regular" -> "mdi2a-alert-outline";
            case "bien-estado-malo" -> "mdi2c-close-circle-outline";
            default -> "mdi2h-help-circle-outline";
        };
    }

    /** The pill, with the word as {@link FormatUtils#estado} writes it («BUENO» → «Bueno»). */
    public static HBox pildora(String estado) {
        FontIcon icono = new FontIcon(icono(estado));
        icono.setIconSize(15);
        Label texto = new Label(FormatUtils.estado(estado));
        texto.setMinWidth(Region.USE_PREF_SIZE);
        HBox p = new HBox(5, icono, texto);
        p.getStyleClass().setAll("bien-estado", clase(estado));
        p.setAlignment(Pos.CENTER_LEFT);
        p.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return p;
    }
}
