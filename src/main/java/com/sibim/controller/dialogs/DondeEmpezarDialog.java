package com.sibim.controller.dialogs;

import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.HojaDeEtiquetas;
import com.sibim.util.HojaDeEtiquetas.Tipo;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.OptionalInt;

/**
 * Before printing labels: if the last sheet of that kind printed on this PC still has free places,
 * a drawing of it to start there (or on a new sheet). Asks nothing when the last sheet was used up
 * (15-dic-2026: «se desperdicia mucho espacio»).
 */
public final class DondeEmpezarDialog {

    private DondeEmpezarDialog() {}

    /** The place where the labels start (0: a new sheet); empty if the user cancelled. */
    public static OptionalInt preguntar(Tipo tipo, int cuantas) {
        int libre = HojaDeEtiquetas.libreDesde(tipo);
        if (libre == 0 || cuantas <= 0) return OptionalInt.of(0);
        Integer r = crear(tipo, cuantas, libre).showAndWait().orElse(null);
        return r == null ? OptionalInt.empty() : OptionalInt.of(r);
    }

    static final String ID_HOJA = "hojaEtiquetas";

    static Dialog<Integer> crear(Tipo tipo, int cuantas, int libre) {
        Dialog<Integer> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.setTitle("¿Dónde empiezo?");
        ButtonType aqui = new ButtonType("Seguir en esa hoja", ButtonBar.ButtonData.OK_DONE);
        ButtonType nueva = new ButtonType("Hoja nueva", ButtonBar.ButtonData.OTHER);
        dialog.getDialogPane().getButtonTypes().addAll(aqui, nueva, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(500);
        DialogUtil.applyStylesheet(dialog.getDialogPane());
        int libres = tipo.porHoja - libre;
        HBox header = DialogUtil.gradientHeader(tipo == Tipo.QR ? "mdi2q-qrcode" : "mdi2t-tag-outline",
            "¿Dónde empiezo?", "A la última hoja de " + tipo.nombre + " le "
                + (libres == 1 ? "quedó 1 lugar libre" : "quedaron " + libres + " lugares libres"),
            AppColors.PRIMARY, AppColors.PRIMARY_D);

        IntegerProperty inicio = new SimpleIntegerProperty(libre);
        GridPane hoja = new GridPane();
        hoja.setId(ID_HOJA);
        hoja.getStyleClass().add("hoja-etq");
        hoja.setHgap(5);
        hoja.setVgap(5);
        // Letter paper: the drawing keeps its shape, whatever the kind of label.
        double ancho = 168, alto = ancho * 11 / 8.5;
        hoja.setPrefSize(ancho, alto);
        hoja.setMinSize(ancho, alto);
        hoja.setMaxSize(ancho, alto);
        double lugarAncho = (ancho - 16 - 5 * (tipo.columnas - 1)) / tipo.columnas;
        double lugarAlto = (alto - 16 - 5 * (tipo.filas() - 1)) / tipo.filas();
        Label[] lugares = new Label[tipo.porHoja];
        for (int i = 0; i < tipo.porHoja; i++) {
            int lugar = i;
            Label l = new Label();
            l.setAlignment(Pos.CENTER);
            l.setPrefSize(lugarAncho, lugarAlto);
            l.setMinSize(lugarAncho, lugarAlto);
            l.setMaxSize(lugarAncho, lugarAlto);
            l.setFocusTraversable(true);
            l.setOnMouseClicked(e -> inicio.set(lugar));
            l.setOnKeyPressed(e -> {
                switch (e.getCode()) {
                    case ENTER, SPACE -> { inicio.set(lugar); e.consume(); }
                    default -> { }
                }
            });
            lugares[i] = l;
            hoja.add(l, i % tipo.columnas, i / tipo.columnas);
        }

        Label cuenta = new Label();
        cuenta.setId("dondeEmpezarCuenta");
        cuenta.getStyleClass().add("hoja-etq-cuenta");
        cuenta.setWrapText(true);
        cuenta.setMinHeight(Region.USE_PREF_SIZE);
        Label ayuda = new Label("Toca el lugar donde va la primera. Las demás siguen en orden, "
            + "de izquierda a derecha; las que no quepan salen en hojas nuevas.");
        ayuda.getStyleClass().addAll("field-hint", "muted-sm");
        ayuda.setWrapText(true);
        ayuda.setMinHeight(Region.USE_PREF_SIZE);
        VBox leyenda = new VBox(6,
            muestra("hoja-etq-usado", "Ya se usó"),
            muestra("hoja-etq-libre", "Libre"),
            muestra("hoja-etq-va", "Aquí van estas"));
        VBox texto = new VBox(12, cuenta, leyenda, ayuda);
        texto.setFillWidth(true);
        HBox.setHgrow(texto, Priority.ALWAYS);
        HBox cuerpo = new HBox(20, hoja, texto);
        cuerpo.setPadding(new Insets(14, 22, 16, 22));
        dialog.getDialogPane().setContent(new VBox(header, cuerpo));

        Runnable pintar = () -> {
            int desde = inicio.get(), van = HojaDeEtiquetas.enEsaHoja(tipo, desde, cuantas);
            for (int i = 0; i < lugares.length; i++) {
                Label l = lugares[i];
                l.getStyleClass().removeAll("hoja-etq-usado", "hoja-etq-libre", "hoja-etq-va");
                boolean va = i >= desde && i < desde + van;
                l.getStyleClass().add(va ? "hoja-etq-va" : i < libre ? "hoja-etq-usado" : "hoja-etq-libre");
                l.setText(va ? String.valueOf(i - desde + 1) : "");
                l.setAccessibleText("Lugar " + (i + 1) + (va ? ": va la etiqueta " + (i - desde + 1)
                    : i < libre ? ", ya se usó" : ", libre"));
            }
            cuenta.setText(cuantoVa(tipo, desde, cuantas));
        };
        inicio.addListener((o, a, b) -> pintar.run());
        pintar.run();

        // Integer, not int: «? inicio.get() : … null» unboxed the null of Cancelar and threw.
        dialog.setResultConverter(b -> b == aqui ? Integer.valueOf(inicio.get()) : b == nueva ? Integer.valueOf(0) : null);
        javafx.application.Platform.runLater(() -> {
            if (dialog.getDialogPane().lookupButton(aqui) != null) dialog.getDialogPane().lookupButton(aqui).requestFocus();
        });
        return dialog;
    }

    /** «Van las 3 en esa hoja, del lugar 10 al 12.» / «Van 3 en esa hoja y 5 en 1 hoja nueva.» */
    static String cuantoVa(Tipo tipo, int desde, int cuantas) {
        int n = Math.min(cuantas, tipo.maximo);
        int van = HojaDeEtiquetas.enEsaHoja(tipo, desde, n);
        if (desde == 0) return "Van en " + FormatUtils.plural(HojaDeEtiquetas.hojas(tipo, 0, n), "hoja nueva", "hojas nuevas") + ".";
        if (van >= n) return n == 1 ? "Va en el lugar " + (desde + 1) + " de esa hoja."
            : "Van las " + n + " en esa hoja, del lugar " + (desde + 1) + " al " + (desde + n) + ".";
        int resto = n - van;
        return "Van " + van + " en esa hoja y " + resto + " en "
            + FormatUtils.plural((resto + tipo.porHoja - 1) / tipo.porHoja, "hoja nueva", "hojas nuevas") + ".";
    }

    private static HBox muestra(String clase, String texto) {
        Region cuadro = new Region();
        cuadro.getStyleClass().addAll("hoja-etq-muestra", clase);
        cuadro.setMinSize(18, 14);
        cuadro.setMaxSize(18, 14);
        Label l = new Label(texto);
        l.getStyleClass().add("hoja-etq-leyenda");
        HBox h = new HBox(8, cuadro, l);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }
}
