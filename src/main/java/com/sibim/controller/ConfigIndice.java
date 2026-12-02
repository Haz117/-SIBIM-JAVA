package com.sibim.controller;

import com.sibim.util.Desplazamiento;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The sections of Configuración, one at a time (1-dic-2026): the page is up to eight cards long, several
 * built by the section builders after the data arrives, and an index of nine links on top only scrolled it.
 * Now they are listed at the left, each with its icon, and the chosen one is at the right; with three or
 * fewer (an área's account) the page is as it was. Something inside a section that isn't showing
 * — a guide, a link from another screen — brings it with {@link Desplazamiento#mostrar}.
 */
final class ConfigIndice {

    private ConfigIndice() {}

    private static final String CUERPO = "configCuerpo", LISTA = "configLista", CONTENIDO = "configContenido", DE = "config.seccion";
    private static final Set<String> CLASES_TITULO = Set.of("card-title", "card-section-title", "dash-section-label");
    private static final String CUENTA = "Mi cuenta y versión";
    /** What was open, while SIBIM is. */
    private static String elegida = CUENTA;

    /** Lists (or lists again) the sections of the page {@code enLaPagina} belongs to. */
    static void actualizar(Node enLaPagina) {
        if (enLaPagina == null || !(enLaPagina.getParent() instanceof VBox donde)) return;
        VBox contenido = CONTENIDO.equals(donde.getId()) ? donde : preparar(donde);
        if (contenido == null) return;
        Map<String, List<Node>> secciones = new LinkedHashMap<>();
        for (Node n : contenido.getChildren()) {
            boolean deAqui = n.getProperties().containsKey(DE);
            if (!deAqui && !n.isManaged()) continue;   // not for this account
            String nombre = nombreDe(n);
            if (nombre == null) continue;
            secciones.computeIfAbsent(nombre, k -> new ArrayList<>()).add(n);
        }
        if (secciones.size() < 4) return;
        HBox cuerpo = (HBox) contenido.getParent();
        VBox lista = (VBox) cuerpo.getChildren().get(0);
        lista.getChildren().clear();
        secciones.forEach((nombre, nodos) -> {
            Button b = new Button(nombre);
            b.setGraphic(new FontIcon(iconoDe(nombre)));
            b.setGraphicTextGap(10);
            b.setMaxWidth(Double.MAX_VALUE);
            b.setAlignment(Pos.CENTER_LEFT);
            b.getStyleClass().add("config-seccion");
            Runnable mostrar = () -> {
                elegida = nombre;
                secciones.forEach((otro, suyos) -> suyos.forEach(n -> {
                    n.setVisible(otro.equals(nombre));
                    n.setManaged(otro.equals(nombre));
                }));
                for (Node x : lista.getChildren()) {
                    x.getStyleClass().remove("config-seccion-elegida");
                    if (x == b) x.getStyleClass().add("config-seccion-elegida");
                }
            };
            b.setOnAction(e -> { mostrar.run(); Desplazamiento.arriba(contenido); com.sibim.util.AnimationUtils.fadeInUp(nodos.get(0), 220, 0); });
            nodos.forEach(n -> {
                n.getProperties().put(DE, nombre);
                n.getProperties().put(Desplazamiento.MOSTRAR, mostrar);
            });
            b.getProperties().put(DE, mostrar);
            lista.getChildren().add(b);
        });
        Node primera = lista.getChildren().stream().filter(b -> ((Button) b).getText().equals(elegida)).findFirst().orElse(lista.getChildren().get(0));
        ((Runnable) primera.getProperties().get(DE)).run();
        lista.setVisible(true);
        lista.setManaged(true);
    }

    /** The cards, from under the header, into the right side of the page. */
    private static VBox preparar(VBox pagina) {
        if (pagina.getChildren().size() < 3) return null;
        VBox lista = new VBox(4);
        lista.setId(LISTA);
        lista.getStyleClass().add("config-lista");
        lista.setMinWidth(Region.USE_PREF_SIZE);
        lista.setVisible(false);
        lista.setManaged(false);
        VBox contenido = new VBox(20);
        contenido.setId(CONTENIDO);
        HBox.setHgrow(contenido, Priority.ALWAYS);
        contenido.setMinWidth(0);
        HBox cuerpo = new HBox(18, lista, contenido);
        cuerpo.setId(CUERPO);
        cuerpo.setAlignment(Pos.TOP_LEFT);
        List<Node> tarjetas = new ArrayList<>();
        for (Node n : pagina.getChildren())
            if (!n.getStyleClass().contains("page-header") && !"avisoFormatos".equals(n.getId())) tarjetas.add(n);
        pagina.getChildren().removeAll(tarjetas);
        contenido.getChildren().setAll(tarjetas);
        pagina.getChildren().add(cuerpo);
        return contenido;
    }

    private static String nombreDe(Node n) {
        if (n.getProperties().get(DE) instanceof String s) return s;
        if ("profileCard".equals(n.getId()) || "sysInfoCard".equals(n.getId())) return CUENTA;
        String t = tituloDe(n);
        return t == null ? null : switch (t.toLowerCase()) {
            case "configuración del sistema" -> "Municipio y firmas";
            case "gestión de usuarios" -> "Usuarios";
            case "auditoría del sistema" -> "Auditoría";
            case "respaldo y restauración" -> "Respaldos";
            case "notificaciones por email" -> "Correos";
            case "reportes programados" -> "Reportes programados";
            default -> t;
        };
    }

    private static String iconoDe(String nombre) {
        return switch (nombre) {
            case CUENTA -> "mdi2a-account-outline";
            case "Municipio y firmas" -> "mdi2o-office-building-outline";
            case "Accesibilidad y rendimiento" -> "mdi2s-speedometer";
            case "Usuarios" -> "mdi2a-account-multiple-outline";
            case "Auditoría" -> "mdi2s-shield-lock-outline";
            case "Áreas y prefijos" -> "mdi2s-sitemap";
            case "Respaldos" -> "mdi2d-database-export-outline";
            case "Correos" -> "mdi2e-email-outline";
            case "Reportes programados" -> "mdi2c-calendar-clock";
            default -> "mdi2c-cog-outline";
        };
    }

    /** The first title label inside a section, in sentence case. */
    private static String tituloDe(Node n) {
        if (n instanceof Label l && l.getStyleClass().stream().anyMatch(CLASES_TITULO::contains)) {
            String t = l.getText();
            if (t == null || t.isBlank()) return null;
            return t.equals(t.toUpperCase()) ? t.charAt(0) + t.substring(1).toLowerCase() : t;
        }
        if (n instanceof Parent p)
            for (Node hijo : p.getChildrenUnmodifiable()) {
                if (!hijo.isManaged()) continue;
                String t = tituloDe(hijo);
                if (t != null) return t;
            }
        return null;
    }
}
