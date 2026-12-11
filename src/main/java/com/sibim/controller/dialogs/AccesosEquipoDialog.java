package com.sibim.controller.dialogs;

import com.sibim.db.offline.OfflineUserCache;
import com.sibim.service.AccesosEquipoService;
import com.sibim.service.AccesosEquipoService.Cuenta;
import com.sibim.service.AccesosEquipoService.Equipo;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.util.List;

/** For the administrator: which PCs each account has signed in on, so the
 *  accounts that could not work without internet are found before an outage. */
public final class AccesosEquipoDialog {

    private AccesosEquipoDialog() {}

    public static void show(Scene scene) {
        DialogUtil.runAsync(
            () -> new AccesosEquipoService().porCuenta(),
            AccesosEquipoDialog::mostrar,
            e -> NotificacionUtil.error(scene, e instanceof IllegalStateException ? e.getMessage()
                : "No se pudieron cargar los accesos por equipo"));
    }

    private static void mostrar(List<Cuenta> cuentas) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(700);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        long sinEntrar = cuentas.stream().filter(c -> c.activa() && c.equipos().isEmpty()).count();
        HBox header = DialogUtil.gradientHeader("mdi2l-laptop",
            "Equipos por cuenta",
            sinEntrar == 0
                ? "Todas las cuentas activas ya entraron en alguna computadora"
                : (sinEntrar == 1 ? "1 cuenta aún no entra en ninguna computadora: sin internet no podrá entrar"
                   : sinEntrar + " cuentas aún no entran en ninguna computadora: sin internet no podrán entrar"),
            AppColors.PRIMARY_D, AppColors.INDIGO);

        Label nota = new Label("Una cuenta puede entrar sin internet solo en las computadoras donde ya entró con "
            + "conexión en los últimos " + OfflineUserCache.OFFLINE_CACHE_TTL_DAYS + " días. Haz ese primer ingreso "
            + "al instalar SIBIM en cada equipo.");
        nota.getStyleClass().add("muted-sm");
        nota.setWrapText(true);
        nota.setMinHeight(Region.USE_PREF_SIZE);

        VBox list = new VBox(8, nota);
        String porConexion = porConexion(cuentas);
        if (porConexion != null) {
            Label conexiones = new Label(porConexion);
            conexiones.getStyleClass().add("muted-sm");
            conexiones.setWrapText(true);
            conexiones.setMinHeight(Region.USE_PREF_SIZE);
            list.getChildren().add(conexiones);
        }
        list.setPadding(new Insets(12, 22, 14, 22));
        LocalDateTime limite = LocalDateTime.now().minusDays(OfflineUserCache.OFFLINE_CACHE_TTL_DAYS);
        for (Cuenta c : cuentas) {
            if (!c.activa()) continue;
            Label titulo = new Label(c.nombre() + "  (@" + c.username() + ")");
            titulo.getStyleClass().add("dlg-detail-value");
            titulo.setWrapText(true);
            VBox info = new VBox(4, titulo);
            if (c.equipos().isEmpty()) {
                Label detalle = new Label((c.area() != null ? c.area() + " · " : "") + "No ha entrado en ninguna computadora");
                detalle.getStyleClass().add("muted-sm");
                detalle.setWrapText(true);
                info.getChildren().add(detalle);
            } else {
                info.getChildren().add(equipos(c.equipos()));
            }
            HBox.setHgrow(info, Priority.ALWAYS);

            boolean vigente = c.equipos().stream()
                .anyMatch(e -> e.ultimoAcceso() != null && e.ultimoAcceso().isAfter(limite));
            Label estado = new Label(c.equipos().isEmpty() ? "Sin ingreso" : vigente ? "Listo sin internet" : "Vencido");
            estado.getStyleClass().addAll("cell-badge", c.equipos().isEmpty() ? "cell-badge-danger"
                : vigente ? "cell-badge-success" : "cell-badge-warning");
            estado.setMinWidth(Region.USE_PREF_SIZE);

            HBox row = new HBox(12, info, estado);
            row.getStyleClass().add("dlg-detail-header");
            row.setPadding(new Insets(10, 14, 10, 14));
            row.setAlignment(Pos.TOP_LEFT);
            list.getChildren().add(row);
        }

        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        // As tall as its accounts, up to a point: with one, three quarters of the window were empty.
        int renglones = cuentas.stream().filter(Cuenta::activa).mapToInt(c -> 2 + Math.max(1, c.equipos().size())).sum();
        scroll.setPrefHeight(Math.max(180, Math.min(440, 70 + renglones * 24)));
        scroll.getStyleClass().add("dlg-tabs-scroll");

        AnimationUtils.staggeredFadeInUp(List.of(header, scroll), 260, 70);
        dialog.getDialogPane().setContent(new VBox(0, header, scroll));
        dialog.showAndWait();
    }

    /** One line per PC, its version in amber when another one already has a newer one: one after the
     *  other they broke anywhere, and ended in a loose «·». */
    private static javafx.scene.layout.GridPane equipos(List<Equipo> equipos) {
        String nueva = equipos.stream().map(Equipo::version).filter(java.util.Objects::nonNull)
            .reduce(null, (a, b) -> a == null || com.sibim.util.UpdateChecker.isNewer(b, a) ? b : a);
        javafx.scene.layout.GridPane g = new javafx.scene.layout.GridPane();
        g.setHgap(18);
        g.setVgap(3);
        int fila = 0;
        for (Equipo e : equipos) {
            Label nombre = new Label(e.nombre());
            Label version = new Label(e.version() != null ? "v" + e.version() : "—");
            boolean atrasada = e.version() != null && nueva != null && com.sibim.util.UpdateChecker.isNewer(nueva, e.version());
            Label cuando = new Label(e.ultimoAcceso() != null ? FormatUtils.formatDateTime(e.ultimoAcceso()) : "—");
            Label conexion = new Label(e.conexion() != null ? e.conexion().texto() : "Conexión: sin dato");
            for (Label l : List.of(nombre, version, cuando, conexion)) {
                l.getStyleClass().add("muted-sm");
                l.setMinWidth(Region.USE_PREF_SIZE);
            }
            if (atrasada) {
                version.getStyleClass().setAll("label", "field-hint", "field-hint-warn");
                version.setPadding(Insets.EMPTY);
                version.setTooltip(new javafx.scene.control.Tooltip("Otra computadora ya tiene la v" + nueva));
            }
            g.addRow(fila++, nombre, version, cuando, conexion);
        }
        return g;
    }

    /** 11-dic-2026: before changing the password of Patrimonio's connection (the one every installer
     *  carried until 1.0.54), the PCs that use it — they get the new file — and those that haven't
     *  said yet (a version before 1.0.54, in the last 30 days). Each PC as of its latest sign-in. */
    static String porConexion(List<Cuenta> cuentas) {
        java.util.Map<String, Equipo> ultimo = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Cuenta c : cuentas)
            for (Equipo e : c.equipos()) {
                Equipo antes = ultimo.get(e.nombre());
                if (antes == null || (e.ultimoAcceso() != null
                        && (antes.ultimoAcceso() == null || e.ultimoAcceso().isAfter(antes.ultimoAcceso()))))
                    ultimo.put(e.nombre(), e);
            }
        if (ultimo.isEmpty()) return null;
        LocalDateTime reciente = LocalDateTime.now().minusDays(30);
        List<String> patrimonio = new java.util.ArrayList<>(), sinDato = new java.util.ArrayList<>();
        int areas = 0;
        for (Equipo e : ultimo.values()) {
            if (e.conexion() == com.sibim.db.ConexionDelEquipo.Tipo.PATRIMONIO) patrimonio.add(e.nombre());
            else if (e.conexion() == com.sibim.db.ConexionDelEquipo.Tipo.AREAS) areas++;
            else if (e.conexion() == null && e.ultimoAcceso() != null && e.ultimoAcceso().isAfter(reciente))
                sinDato.add(e.nombre());
        }
        StringBuilder sb = new StringBuilder("Con la conexión de Patrimonio: ")
            .append(patrimonio.isEmpty() ? "ninguna" : String.join(", ", patrimonio))
            .append(" · con la de las áreas: ").append(FormatUtils.plural(areas, "computadora", "computadoras"));
        if (!sinDato.isEmpty())
            sb.append(" · sin dato todavía (abren una versión anterior a la 1.0.54): ").append(String.join(", ", sinDato));
        return sb.append('.').toString();
    }
}
