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
import org.kordamp.ikonli.javafx.FontIcon;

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

    /** The four numbers on top: accounts that already signed in, PCs, accounts without a sign-in and
     *  PCs that haven't said their connection yet. Only active accounts count. */
    record Resumen(int entraron, int activas, int computadoras, int sinIngreso, int sinDato) {}

    static Resumen resumen(List<Cuenta> cuentas, LocalDateTime ahora) {
        int entraron = 0, activas = 0, sinIngreso = 0;
        java.util.Map<String, Equipo> ultimo = ultimoPorEquipo(cuentas);
        for (Cuenta c : cuentas) {
            if (!c.activa()) continue;
            activas++;
            if (c.equipos().isEmpty()) sinIngreso++; else entraron++;
        }
        LocalDateTime reciente = ahora.minusDays(30);
        int sinDato = (int) ultimo.values().stream()
            .filter(e -> e.conexion() == null && e.ultimoAcceso() != null && e.ultimoAcceso().isAfter(reciente)).count();
        return new Resumen(entraron, activas, ultimo.size(), sinIngreso, sinDato);
    }

    /** «hoy», «ayer», «hace 5 días»: how long ago, as it is said. */
    static String hace(LocalDateTime cuando, LocalDateTime ahora) {
        if (cuando == null) return "—";
        long dias = java.time.temporal.ChronoUnit.DAYS.between(cuando.toLocalDate(), ahora.toLocalDate());
        if (dias <= 0) return "hoy";
        if (dias == 1) return "ayer";
        return "hace " + dias + " días";
    }

    private static void mostrar(List<Cuenta> cuentas) {
        Dialog<ButtonType> dialog = new Dialog<>();
        DialogUtil.applyOwner(dialog);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(760);
        DialogUtil.applyStylesheet(dialog.getDialogPane());

        LocalDateTime ahora = LocalDateTime.now();
        Resumen r = resumen(cuentas, ahora);
        HBox header = DialogUtil.gradientHeader("mdi2l-laptop",
            "Equipos por cuenta",
            r.sinIngreso() == 0
                ? "Todas las cuentas activas ya entraron en alguna computadora"
                : (r.sinIngreso() == 1 ? "1 cuenta aún no entra en ninguna computadora: sin internet no podrá entrar"
                   : r.sinIngreso() + " cuentas aún no entran en ninguna computadora: sin internet no podrán entrar"),
            AppColors.PRIMARY_D, AppColors.INDIGO);

        // 11-dic-2026 (sample «B», chosen): the numbers on top, then the accounts that already signed
        // in with their PCs, then the ones that haven't, in short. Before: 59 cards, the 55 without a
        // sign-in first and the 4 useful ones at the bottom.
        HBox tiles = new HBox(10,
            tile("mdi2a-account-check-outline", "YA ENTRARON", r.entraron(),
                "de " + FormatUtils.plural(r.activas(), "cuenta activa", "cuentas activas"), false),
            tile("mdi2m-monitor", "COMPUTADORAS", r.computadoras(), "donde ya se abrió SIBIM", false),
            tile("mdi2a-account-clock-outline", "SIN INGRESO", r.sinIngreso(), "sin internet no podrán entrar",
                r.sinIngreso() > 0),
            tile("mdi2l-lan-pending", "CONEXIÓN SIN DATO", r.sinDato(), "abren una versión anterior a la 1.0.54",
                r.sinDato() > 0));

        Label nota = new Label("Una cuenta puede entrar sin internet solo en las computadoras donde ya entró con "
            + "conexión en los últimos " + OfflineUserCache.OFFLINE_CACHE_TTL_DAYS + " días. Haz ese primer ingreso "
            + "al instalar SIBIM en cada equipo.");
        nota.getStyleClass().add("muted-sm");
        nota.setWrapText(true);
        nota.setMinHeight(Region.USE_PREF_SIZE);

        VBox list = new VBox(10, tiles, nota);
        String porConexion = porConexion(cuentas);
        if (porConexion != null) {
            Label conexiones = new Label(porConexion);
            conexiones.getStyleClass().add("muted-sm");
            conexiones.setWrapText(true);
            conexiones.setMinHeight(Region.USE_PREF_SIZE);
            list.getChildren().add(conexiones);
        }
        list.setPadding(new Insets(12, 20, 14, 20));

        LocalDateTime limite = ahora.minusDays(OfflineUserCache.OFFLINE_CACHE_TTL_DAYS);
        String nueva = cuentas.stream().flatMap(c -> c.equipos().stream()).map(Equipo::version)
            .filter(java.util.Objects::nonNull)
            .reduce(null, (a, b) -> a == null || com.sibim.util.UpdateChecker.isNewer(b, a) ? b : a);
        List<Cuenta> conEquipo = cuentas.stream().filter(c -> c.activa() && !c.equipos().isEmpty())
            .sorted(java.util.Comparator.comparing((Cuenta c) -> c.equipos().stream().map(Equipo::ultimoAcceso)
                .filter(java.util.Objects::nonNull).max(LocalDateTime::compareTo).orElse(LocalDateTime.MIN)).reversed())
            .toList();
        if (!conEquipo.isEmpty()) {
            VBox filas = new VBox(8);
            for (Cuenta c : conEquipo) filas.getChildren().add(cuenta(c, limite, ahora, nueva));
            list.getChildren().add(FichaSecciones.seccion("mdi2a-account-check-outline",
                "Ya entraron (" + conEquipo.size() + ")", null, filas));
        }
        List<Cuenta> sinEquipo = cuentas.stream().filter(c -> c.activa() && c.equipos().isEmpty())
            .sorted(java.util.Comparator.comparing(Cuenta::nombre, String.CASE_INSENSITIVE_ORDER)).toList();
        if (!sinEquipo.isEmpty()) {
            list.getChildren().add(FichaSecciones.seccion("mdi2a-account-clock-outline",
                "Aún no entran (" + sinEquipo.size() + ")", null, sinIngreso(sinEquipo)));
        }

        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        double alto = Math.min(560, javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() * 0.68);
        scroll.setPrefHeight(alto);
        scroll.getStyleClass().add("dlg-tabs-scroll");

        AnimationUtils.staggeredFadeInUp(List.of(header, scroll), 260, 70);
        dialog.getDialogPane().setContent(new VBox(0, header, scroll));
        dialog.showAndWait();
    }

    private static VBox tile(String icono, String clave, int valor, String pie, boolean aviso) {
        Label k = new Label(clave, new FontIcon(icono));
        k.getStyleClass().add("equipos-tile-clave");
        Label v = new Label(String.format(java.util.Locale.forLanguageTag("es-MX"), "%,d", valor));
        v.getStyleClass().add("equipos-tile-valor");
        Label p = new Label(pie);
        p.getStyleClass().add("equipos-tile-pie");
        p.setWrapText(true);
        p.setMinHeight(Region.USE_PREF_SIZE);
        VBox t = new VBox(2, k, v, p);
        t.getStyleClass().add("equipos-tile");
        if (aviso) t.getStyleClass().add("equipos-tile-aviso");
        t.setMaxWidth(Double.MAX_VALUE);
        t.setPrefWidth(0);
        HBox.setHgrow(t, Priority.ALWAYS);
        return t;
    }

    /** One account: its drawing, its name, its área, whether it can sign in without internet, and its PCs. */
    private static VBox cuenta(Cuenta c, LocalDateTime limite, LocalDateTime ahora, String nueva) {
        boolean admin = "admin".equalsIgnoreCase(c.rol());
        FontIcon icono = new FontIcon(admin ? "mdi2s-shield-account" : "mdi2o-office-building");
        javafx.scene.layout.StackPane avatar = new javafx.scene.layout.StackPane(icono);
        avatar.getStyleClass().addAll("equipos-avatar", admin ? "equipos-avatar-admin" : "equipos-avatar-area");

        Label nombre = new Label(c.nombre());
        nombre.getStyleClass().add("equipos-nombre");
        nombre.setWrapText(true);
        String rol = c.rol() == null ? null : switch (c.rol().toLowerCase(java.util.Locale.ROOT)) {
            case "admin" -> "Administrador";
            case "secretario" -> "Secretaría";
            case "direccion" -> "Dirección";
            default -> null;
        };
        Label sub = new Label("@" + c.username() + (c.area() != null && !c.area().isBlank() ? " · " + c.area() : "")
            + (rol != null ? " · " + rol : ""));
        sub.getStyleClass().add("equipos-sub");
        sub.setWrapText(true);
        VBox textos = new VBox(1, nombre, sub);
        HBox.setHgrow(textos, Priority.ALWAYS);

        boolean vigente = c.equipos().stream().anyMatch(e -> e.ultimoAcceso() != null && e.ultimoAcceso().isAfter(limite));
        HBox estado = vigente
            ? FichaSecciones.chip("mdi2w-wifi-check", "Listo sin internet", "ok")
            : FichaSecciones.chip("mdi2w-wifi-off", "Vencido sin internet", "ambar");
        HBox cab = new HBox(10, avatar, textos, estado);
        cab.setAlignment(Pos.CENTER_LEFT);

        javafx.scene.layout.FlowPane pcs = new javafx.scene.layout.FlowPane(8, 8);
        for (Equipo e : c.equipos()) pcs.getChildren().add(pc(e, limite, ahora, nueva));
        VBox caja = new VBox(8, cab, pcs);
        caja.setPadding(new Insets(4, 0, 4, 0));
        return caja;
    }

    /** One PC of an account: name, version (amber when another PC has a newer one), when, connection. */
    private static VBox pc(Equipo e, LocalDateTime limite, LocalDateTime ahora, String nueva) {
        Label nombre = new Label(e.nombre(), new FontIcon("mdi2m-monitor"));
        nombre.getStyleClass().add("equipos-pc-nombre");
        boolean atrasada = e.version() != null && nueva != null && com.sibim.util.UpdateChecker.isNewer(nueva, e.version());
        HBox version = FichaSecciones.chip(null, e.version() != null ? "v" + e.version() : "versión —", atrasada ? "ambar" : "gris");
        if (atrasada) javafx.scene.control.Tooltip.install(version, new javafx.scene.control.Tooltip("Otra computadora ya tiene la v" + nueva));
        HBox linea1 = new HBox(8, nombre, version);
        linea1.setAlignment(Pos.CENTER_LEFT);
        Label cuando = new Label(hace(e.ultimoAcceso(), ahora)
            + (e.ultimoAcceso() != null ? " · " + FormatUtils.formatDateTime(e.ultimoAcceso()) : ""));
        cuando.getStyleClass().add("equipos-pc-dato");
        Label conexion = new Label(e.conexion() != null ? e.conexion().texto() : "Conexión: sin dato");
        conexion.getStyleClass().add("equipos-pc-dato");
        VBox caja = new VBox(2, linea1, cuando, conexion);
        caja.getStyleClass().add("equipos-pc");
        boolean viejo = e.ultimoAcceso() == null || !e.ultimoAcceso().isAfter(limite);
        if (viejo) {
            caja.getStyleClass().add("equipos-pc-viejo");
            Label aviso = new Label("Más de " + OfflineUserCache.OFFLINE_CACHE_TTL_DAYS + " días: sin internet ya no entra aquí",
                new FontIcon("mdi2w-wifi-off"));
            aviso.getStyleClass().add("equipos-pc-aviso");
            caja.getChildren().add(aviso);
        }
        caja.setMinWidth(Region.USE_PREF_SIZE);
        return caja;
    }

    /** The accounts that never signed in, by kind, each a small pill with its name. */
    private static VBox sinIngreso(List<Cuenta> cuentas) {
        VBox grupos = new VBox(10);
        String[][] tipos = {{"admin", "Administración", "mdi2s-shield-account-outline"},
            {"secretario", "Secretarías", "mdi2o-office-building-outline"},
            {"direccion", "Direcciones", "mdi2d-domain"},
            {null, "Otras", "mdi2a-account-outline"}};
        for (String[] t : tipos) {
            List<Cuenta> deEste = cuentas.stream().filter(c -> t[0] == null
                ? !java.util.Set.of("admin", "secretario", "direccion").contains(c.rol() == null ? "" : c.rol().toLowerCase(java.util.Locale.ROOT))
                : t[0].equalsIgnoreCase(c.rol())).toList();
            if (deEste.isEmpty()) continue;
            Label titulo = new Label(t[1] + " (" + deEste.size() + ")", new FontIcon(t[2]));
            titulo.getStyleClass().add("ficha-dato-clave");
            javafx.scene.layout.FlowPane chips = new javafx.scene.layout.FlowPane(6, 6);
            chips.getStyleClass().add("equipos-sin-ingreso");
            for (Cuenta c : deEste) {
                HBox chip = FichaSecciones.chip(null, c.nombre(), "gris");
                javafx.scene.control.Tooltip.install(chip, new javafx.scene.control.Tooltip("@" + c.username()
                    + (c.area() != null ? " · " + c.area() : "")));
                chips.getChildren().add(chip);
            }
            grupos.getChildren().add(new VBox(6, titulo, chips));
        }
        return grupos;
    }

    private static java.util.Map<String, Equipo> ultimoPorEquipo(List<Cuenta> cuentas) {
        java.util.Map<String, Equipo> ultimo = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Cuenta c : cuentas)
            for (Equipo e : c.equipos()) {
                Equipo antes = ultimo.get(e.nombre());
                if (antes == null || (e.ultimoAcceso() != null
                        && (antes.ultimoAcceso() == null || e.ultimoAcceso().isAfter(antes.ultimoAcceso()))))
                    ultimo.put(e.nombre(), e);
            }
        return ultimo;
    }

    /** 11-dic-2026: before changing the password of Patrimonio's connection (the one every installer
     *  carried until 1.0.54), the PCs that use it — they get the new file — and those that haven't
     *  said yet (a version before 1.0.54, in the last 30 days). Each PC as of its latest sign-in. */
    static String porConexion(List<Cuenta> cuentas) {
        java.util.Map<String, Equipo> ultimo = ultimoPorEquipo(cuentas);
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
