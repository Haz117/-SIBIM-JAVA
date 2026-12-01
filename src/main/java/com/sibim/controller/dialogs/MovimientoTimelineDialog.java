package com.sibim.controller.dialogs;

import com.sibim.model.AuditLog;
import com.sibim.model.Movimiento;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.repository.AuditLogRepository;
import com.sibim.service.MovimientoService;
import com.sibim.service.PrestamoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.SessionManager;
import com.sibim.util.AnimationUtils;
import com.sibim.util.AppColors;
import com.sibim.util.DialogUtil;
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
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import com.sibim.util.FormatUtils;

/**
 * "Cadena de custodia" del bien: une en una sola línea de tiempo cronológica
 * los movimientos, resguardos, préstamos y (si el usuario es admin) el
 * registro de auditoría — antes había que cruzar a mano cada una de esas
 * cuatro pantallas para reconstruir quién ha tenido un bien.
 */
public final class MovimientoTimelineDialog {

    private MovimientoTimelineDialog() {}

    enum Fuente { MOVIMIENTO, RESGUARDO, PRESTAMO, AUDITORIA }

    record Entrada(LocalDateTime fecha, Fuente fuente, String iconLit,
                    String badgeClass, String etiqueta, String detalle) {}

    record TimelineData(List<Movimiento> movs, List<Resguardo> resguardos,
                         List<Prestamo> prestamos, List<AuditLog> auditoria) {}

    public static void show(Producto p, Scene ownerScene, MovimientoService movimientoService) {
        DialogUtil.runAsyncWithProgress(ownerScene, "Cargando historial…",
            () -> {
                List<Movimiento> movs        = movimientoService.getByProducto(p.getId());
                List<Resguardo> resguardos   = new ResguardoService().getByProductoId(p.getId());
                List<Prestamo> prestamos     = new PrestamoService().getByProductoId(p.getId());
                // Auditoría es admin-only (ver AuditLogRepository#requireAdmin) — un
                // usuario sin ese rol simplemente no ve esa parte de la línea de tiempo.
                List<AuditLog> auditoria = SessionManager.isAdmin()
                    ? new AuditLogRepository().findByEntidadId("producto", p.getId())
                    : List.of();
                return new TimelineData(movs, resguardos, prestamos, auditoria);
            },
            data -> {
                List<Entrada> entradas = mergeEntradas(data);

                Dialog<ButtonType> dlg = new Dialog<>();
                DialogUtil.applyOwner(dlg);
                dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
                dlg.getDialogPane().setPrefWidth(560);
                dlg.getDialogPane().setPrefHeight(520);
                DialogUtil.applyStylesheet(dlg.getDialogPane());

                VBox content = new VBox(0);
                content.getStyleClass().add("timeline-root");
                HBox header = DialogUtil.gradientHeader(
                    "mdi2h-history", "Historial del bien",
                    FormatUtils.plural(entradas.size(), "registro", "registros")
                        + (p.getCodigo() != null && !p.getCodigo().isBlank() ? " · " + p.getCodigo() : "")
                        + (p.getNombre() != null ? " · " + p.getNombre() : ""),
                    AppColors.SLATE, AppColors.SLATE_D);
                header.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                content.getChildren().add(header);

                ScrollPane scroll = new ScrollPane();
                scroll.setFitToWidth(true);
                scroll.getStyleClass().add("edge-to-edge");
                VBox list = new VBox(0);
                list.getStyleClass().add("timeline-list");
                list.setPadding(new Insets(4, 22, 14, 22));

                DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
                if (entradas.isEmpty()) {
                    list.getChildren().add(com.sibim.util.EmptyStateUtil.build("mdi2h-history", "Sin historial registrado",
                        "Aquí salen sus movimientos, resguardos, préstamos y cambios"));
                } else {
                    for (Entrada en : entradas) {
                        HBox row = new HBox(10);
                        row.getStyleClass().add("timeline-row");
                        row.setAlignment(Pos.CENTER_LEFT);
                        row.setPadding(new Insets(9, 0, 9, 0));

                        FontIcon ico = new FontIcon(en.iconLit());
                        ico.setIconSize(16);
                        ico.getStyleClass().add("timeline-icon");

                        Label tipo = new Label(en.etiqueta());
                        tipo.getStyleClass().addAll("audit-pill", en.badgeClass());
                        tipo.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                        // The dates one under the other, whatever the pill says («cambio_precio» moved its own).
                        HBox pildora = new HBox(tipo);
                        pildora.setAlignment(Pos.CENTER_LEFT);
                        pildora.setMinWidth(126);
                        pildora.setPrefWidth(126);

                        VBox details = new VBox(1);
                        Label fechaLbl = new Label(en.fecha() != null ? en.fecha().format(fmt) : "—");
                        fechaLbl.getStyleClass().add("muted-sm");
                        Label detLbl = new Label(en.detalle());
                        detLbl.getStyleClass().add("timeline-detail");
                        detLbl.setWrapText(true);
                        details.getChildren().addAll(fechaLbl, detLbl);
                        HBox.setHgrow(details, Priority.ALWAYS);
                        row.getChildren().addAll(ico, pildora, details);
                        list.getChildren().add(row);
                    }
                }
                scroll.setContent(list);
                scroll.setPrefHeight(430);
                content.getChildren().add(scroll);
                VBox.setVgrow(scroll, Priority.ALWAYS);
                dlg.getDialogPane().setContent(content);
                AnimationUtils.staggeredFadeInUp(
                    List.of(header, scroll), 240, 60);
                dlg.showAndWait();
            },
            ex -> NotificacionUtil.error(ownerScene, "No se pudo cargar el historial"));
    }

    /** «PRES/02 → RMP/92, a Recursos Materiales»; a transfer said «+1 → cantidad: 1 → 1». */
    static String queMovio(Movimiento m) {
        if (m.getTipo() == com.sibim.model.enums.TipoMovimiento.TRANSFERENCIA) {
            boolean cambio = m.getCodigoAnterior() != null && m.getCodigoNuevo() != null && !m.getCodigoAnterior().equals(m.getCodigoNuevo());
            String numeros = cambio ? m.getCodigoAnterior() + " → " + m.getCodigoNuevo() : "";
            String destino = m.getAreaDestino() != null ? "a " + m.getAreaDestino() : "";
            if (!numeros.isEmpty() || !destino.isEmpty())
                return numeros + (numeros.isEmpty() || destino.isEmpty() ? "" : ", ") + destino;
        }
        return "Cantidad: " + m.getStockAnterior() + " → " + m.getStockNuevo();
    }

    private static String iconoDe(String accion) {
        if (accion == null) return "mdi2s-shield-search";
        return switch (accion) {
            case "crear" -> "mdi2p-plus-circle-outline";
            case "actualizar", "editar" -> "mdi2p-pencil-outline";
            case "cambio_precio" -> "mdi2c-cash";
            case "baja", "eliminar" -> "mdi2t-trash-can-outline";
            case "reactivar", "restaurar" -> "mdi2r-restore";
            default -> accion.startsWith("transferencia") ? "mdi2s-swap-horizontal" : "mdi2s-shield-search";
        };
    }

    static List<Entrada> mergeEntradas(TimelineData data) {
        List<Entrada> entradas = new ArrayList<>();

        for (Movimiento m : data.movs()) {
            String iconLit = switch (m.getTipo()) {
                case ENTRADA       -> "mdi2a-arrow-down-circle-outline";
                case SALIDA        -> "mdi2a-arrow-up-circle-outline";
                case AJUSTE        -> "mdi2a-adjust";
                case TRANSFERENCIA -> "mdi2s-swap-horizontal";
                default            -> "mdi2c-circle-outline";
            };
            String badgeClass = switch (m.getTipo()) {
                case ENTRADA       -> "audit-pill-verde";
                case SALIDA        -> "audit-pill-guinda";
                default            -> "audit-pill-neutro";
            };
            String detalle = queMovio(m)
                + (m.getMotivo() != null && !m.getMotivo().isBlank() ? "  ·  " + m.getMotivo() : "")
                + "  ·  " + (m.getUsuarioNombre() != null ? m.getUsuarioNombre() : "—");
            entradas.add(new Entrada(m.getCreadoEn(), Fuente.MOVIMIENTO, iconLit, badgeClass,
                m.getTipo().getEtiqueta(), detalle));
        }

        for (Resguardo r : data.resguardos()) {
            String detalle = (r.getNumero() != null ? r.getNumero() + "  ·  " : "") + (r.getResguardanteNombre() != null ? r.getResguardanteNombre() : "—")
                + (r.getResguardanteArea() != null ? "  ·  " + r.getResguardanteArea() : "")
                + "  ·  " + com.sibim.util.FormatUtils.estado(r.getEstado());
            entradas.add(new Entrada(r.getCreadoEn(), Fuente.RESGUARDO, "mdi2c-clipboard-account-outline",
                "audit-pill-verde", "Resguardo", detalle));
        }

        for (Prestamo pr : data.prestamos()) {
            String detalle = (pr.getNumero() != null ? pr.getNumero() + "  ·  " : "") + (pr.getResponsableNombre() != null ? pr.getResponsableNombre() : "—")
                + (pr.getAreaDestino() != null ? "  ·  " + pr.getAreaDestino() : "")
                + "  ·  " + com.sibim.util.FormatUtils.estado(pr.getEstado());
            LocalDateTime fecha = pr.getFechaPrestamo() != null ? pr.getFechaPrestamo().atStartOfDay() : pr.getCreadoEn();
            entradas.add(new Entrada(fecha, Fuente.PRESTAMO, "mdi2h-handshake-outline",
                "audit-pill-neutro", "Préstamo", detalle));
        }

        for (AuditLog a : data.auditoria()) {
            // The words and colors of the Auditoría screen: it said «actualizar», «cambio_precio», and
            // «Datos del bien actualizados · número …» before what changed (1-dic-2026).
            String resumen = com.sibim.service.LecturaAuditoria.de(a).resumen();
            String detalle = (resumen == null || resumen.isBlank() ? "—" : resumen)
                + "  ·  " + (a.getUsuarioNombre() != null ? a.getUsuarioNombre() : "—");
            entradas.add(new Entrada(a.getCreadoEn(), Fuente.AUDITORIA, iconoDe(a.getAccion()),
                com.sibim.util.EtiquetasAuditoria.tono(a.getAccion()),
                a.getAccion() != null ? com.sibim.util.EtiquetasAuditoria.accion(a.getAccion()) : "Auditoría", detalle));
        }

        return entradas.stream()
            .sorted((a, b) -> {
                if (a.fecha() == null) return 1;
                if (b.fecha() == null) return -1;
                return b.fecha().compareTo(a.fecha());
            })
            .toList();
    }
}
