package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.util.AccessibilityUtils;
import com.sibim.util.ConIconos;
import com.sibim.util.FormatUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * «Quién tiene los bienes», in the Inicio of an área account: each person with how many bienes
 * are in their name; a click opens them in Bienes, and the printer prints their resguardo
 * (15-dic-2026: «que las personas puedan imprimir sus resguardos, solo imprimir»).
 *
 * <p>12-dic-2026: in that place an área had the movimientos of the week, which are Patrimonio's:
 * a line flat on zero, under a table that said «Sin movimientos recientes».
 */
final class PersonasDelArea {

    /** Past these, «Ver las 23 personas»: a secretaría has many more than a dirección. */
    static final int VISIBLES = 8;

    /** @param nombre who has them; null for the bienes in nobody's name */
    record Persona(String nombre, int bienes) {}

    private PersonasDelArea() {}

    /** The ones with more bienes first, and at the end what is in nobody's name. */
    static List<Persona> de(List<Producto> bienes) {
        Map<String, String> nombres = new LinkedHashMap<>();
        Map<String, Integer> cuantos = new LinkedHashMap<>();
        int sinNadie = 0;
        for (Producto p : bienes) {
            if (p.getFechaBaja() != null) continue;
            String n = p.getResguardante();
            if (n == null || n.isBlank()) { sinNadie++; continue; }
            String clave = n.strip().toUpperCase(Locale.ROOT);
            nombres.putIfAbsent(clave, n.strip());
            cuantos.merge(clave, 1, Integer::sum);
        }
        List<Persona> out = new java.util.ArrayList<>(cuantos.entrySet().stream()
            .map(e -> new Persona(nombres.get(e.getKey()), e.getValue()))
            .sorted(Comparator.comparingInt(Persona::bienes).reversed().thenComparing(Persona::nombre))
            .toList());
        if (sinNadie > 0) out.add(new Persona(null, sinNadie));
        return out;
    }

    /** How many people there are, leaving aside «sin resguardante». */
    static int cuantas(List<Persona> personas) {
        return (int) personas.stream().filter(p -> p.nombre() != null).count();
    }

    /** @param abrir    what to do with the name clicked
     *  @param imprimir prints that person's resguardo; null for no printer */
    static void pintar(VBox caja, List<Persona> personas, Consumer<String> abrir, Consumer<String> imprimir) {
        pintar(caja, personas, abrir, imprimir, personas.size() <= VISIBLES + 2);
    }

    private static void pintar(VBox caja, List<Persona> personas, Consumer<String> abrir, Consumer<String> imprimir, boolean todas) {
        FontIcon icono = new FontIcon("mdi2a-account-group-outline");
        icono.getStyleClass().add("card-icon");
        Label titulo = new Label("Quién tiene los bienes");
        titulo.getStyleClass().add("card-title");
        Label cuantas = new Label(FormatUtils.plural(cuantas(personas), "persona", "personas"));
        cuantas.getStyleClass().add("dash-section-badge");
        cuantas.setMinWidth(Region.USE_PREF_SIZE);
        HBox encabezado = new HBox(8, icono, titulo, cuantas);
        encabezado.setAlignment(Pos.CENTER_LEFT);

        GridPane lista = new GridPane();
        lista.setHgap(28);
        lista.setVgap(12);
        ColumnConstraints mitad = new ColumnConstraints();
        mitad.setPercentWidth(50);
        lista.getColumnConstraints().setAll(mitad, mitad);
        int max = personas.stream().mapToInt(Persona::bienes).max().orElse(1);
        List<Persona> se = todas ? personas : personas.subList(0, VISIBLES);
        // Down one column and then the other: the order is by how many each one has.
        int filas = (se.size() + 1) / 2;
        for (int i = 0; i < se.size(); i++) lista.add(renglon(se.get(i), max, abrir, imprimir), i / filas, i % filas);

        caja.getChildren().setAll(encabezado, lista);
        if (!todas) {
            Button mas = new Button("Ver las " + FormatUtils.plural(cuantas(personas), "persona", "personas"),
                new FontIcon("mdi2c-chevron-down"));
            mas.getStyleClass().addAll("btn-ghost", "btn-sm");
            mas.setOnAction(e -> pintar(caja, personas, abrir, imprimir, true));
            caja.getChildren().add(mas);
        }
    }

    static final String CLASE_IMPRIMIR = "persona-imprimir";

    private static HBox renglon(Persona p, int max, Consumer<String> abrir, Consumer<String> imprimir) {
        boolean alguien = p.nombre() != null;
        ConIconos.Chip chip = new ConIconos.Chip();
        if (alguien) chip.iniciales(p.nombre(), false);
        else chip.icono("mdi2a-account-question-outline", ConIconos.SIN_COLOR);

        Label nombre = new Label(alguien ? p.nombre() : "Sin resguardante");
        nombre.getStyleClass().add("area-bar-name");
        nombre.setMinWidth(0);
        nombre.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(nombre, Priority.ALWAYS);
        String cuantos = FormatUtils.plural(p.bienes(), "bien", "bienes");
        Label n = new Label(cuantos);
        n.getStyleClass().add("area-bar-count");
        n.setMinWidth(Region.USE_PREF_SIZE);
        HBox arriba = new HBox(8, nombre, n);
        arriba.setAlignment(Pos.CENTER_LEFT);

        ProgressBar barra = new ProgressBar(p.bienes() / (double) max);
        barra.setMaxWidth(Double.MAX_VALUE);
        barra.getStyleClass().addAll("area-bar-pb", alguien ? "area-bar-pb-1" : "area-bar-pb-5");
        barra.setFocusTraversable(false);

        VBox textos = new VBox(5, arriba, barra);
        textos.setMinWidth(0);
        HBox.setHgrow(textos, Priority.ALWAYS);
        HBox fila = new HBox(10, chip, textos);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setPadding(new Insets(2));
        if (alguien) {
            fila.getStyleClass().add("stat-card-clickable");
            fila.setCursor(Cursor.HAND);
            fila.setOnMouseClicked(e -> abrir.accept(p.nombre()));
            AccessibilityUtils.asButton(fila, p.nombre() + ": " + cuantos + " — ver en Bienes");
            Tooltip.install(fila, new Tooltip("Ver los bienes de " + p.nombre()));
            if (imprimir != null) {
                // With its word: a grey printer alone went unseen beside the bar.
                Button boton = new Button("Resguardo", new FontIcon("mdi2p-printer"));
                boton.getStyleClass().addAll("btn-secondary", "btn-sm", CLASE_IMPRIMIR);
                boton.setMinWidth(Region.USE_PREF_SIZE);
                boton.setTooltip(new Tooltip("Imprimir el resguardo de " + p.nombre()));
                boton.setAccessibleText("Imprimir el resguardo de " + p.nombre());
                boton.setOnAction(e -> imprimir.accept(p.nombre()));
                // The row opens Bienes on a click: the printer's click stays its own.
                boton.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, javafx.event.Event::consume);
                fila.getChildren().add(boton);
            }
        }
        return fila;
    }
}
