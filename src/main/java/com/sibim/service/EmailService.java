package com.sibim.service;

import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.repository.ConfiguracionRepository;
import jakarta.mail.*;
import jakarta.mail.internet.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Properties;

public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private final ConfiguracionRepository config;

    public EmailService() { this(new ConfiguracionRepository()); }
    public EmailService(ConfiguracionRepository config) { this.config = config; }

    public boolean isHabilitado() {
        return "true".equals(config.get("alertas_email_habilitado", "false"))
            && !config.get("smtp_host", "").isBlank()
            && !config.get("alertas_correo_destino", "").isBlank();
    }

    /** Never in the clear: port 465 speaks TLS from the first byte, any other
     *  port must accept STARTTLS before the password is sent (it used to be
     *  optional, so a server or a network that hid it got the password as
     *  plain text). Timeouts, because a silent server would otherwise hold
     *  the scheduler's thread for good. */
    static Properties propiedades(String host, String port) {
        Properties props = new Properties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", port);
        if ("465".equals(port == null ? "" : port.trim())) {
            props.put("mail.smtp.ssl.enable", "true");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        props.put("mail.smtp.ssl.checkserveridentity", "true");
        props.put("mail.smtp.connectiontimeout", "15000");
        props.put("mail.smtp.timeout", "30000");
        props.put("mail.smtp.writetimeout", "30000");
        return props;
    }

    /** Names and folios come from the inventory: as text, never as HTML. */
    static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public void enviarAlertas(List<Producto> vencidos) {
        if (!isHabilitado() || vencidos.isEmpty()) return;
        try {
            String host     = config.get("smtp_host", "");
            String port     = config.get("smtp_port", "587");
            String usuario  = config.get("smtp_usuario", "");
            String password = config.get("smtp_password", "");
            String destino  = config.get("alertas_correo_destino", "");

            Properties props = propiedades(host, port);

            Session session = Session.getInstance(props, new Authenticator() {
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(usuario, password);
                }
            });

            StringBuilder html = new StringBuilder("<html><body style='font-family:sans-serif'>");
            html.append("<h2 style='color:#A2232D'>&#9888; Alertas de Inventario — SIBIM</h2>");
            appendSection(html, "Garantías por Vencer (próximos 30 días)", vencidos, "#A2232D");
            html.append("</body></html>");

            Message msg = new MimeMessage(session);
            msg.setFrom(new InternetAddress(usuario));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(destino));
            msg.setSubject("Alertas de inventario SIBIM — "
                + java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            msg.setContent(html.toString(), "text/html; charset=UTF-8");
            Transport.send(msg);
            log.info("Alerta de inventario enviada a {}", destino);
        } catch (Exception e) {
            log.error("Error al enviar alerta por email", e);
        }
    }

    private static void appendSection(StringBuilder html, String title, List<Producto> items, String color) {
        if (items.isEmpty()) return;
        html.append("<h3 style='color:").append(color).append("'>").append(title)
            .append(" (").append(items.size()).append(")</h3><ul>");
        for (Producto p : items)
            html.append("<li><b>").append(esc(p.getNombre())).append("</b> [").append(esc(p.getCodigo()))
                .append("] — ").append(esc(p.getArea())).append("</li>");
        html.append("</ul>");
    }

    public void enviarAvisoPrestamos(List<Prestamo> vencidos, List<Prestamo> proximos) {
        if (!isHabilitado() || (vencidos.isEmpty() && proximos.isEmpty())) return;
        try {
            String host     = config.get("smtp_host", "");
            String port     = config.get("smtp_port", "587");
            String usuario  = config.get("smtp_usuario", "");
            String password = config.get("smtp_password", "");
            String destino  = config.get("alertas_correo_destino", "");

            Properties props = propiedades(host, port);

            Session session = Session.getInstance(props, new Authenticator() {
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(usuario, password);
                }
            });

            java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
            StringBuilder html = new StringBuilder("<html><body style='font-family:sans-serif'>");
            html.append("<h2 style='color:#A2232D'>&#128339; Aviso de Préstamos — SIBIM</h2>");
            if (!vencidos.isEmpty()) {
                html.append("<h3 style='color:#DC2626'>Préstamos Vencidos (").append(vencidos.size()).append(")</h3><ul>");
                for (Prestamo p : vencidos)
                    html.append("<li><b>").append(esc(p.getNumero())).append("</b> — ")
                        .append(esc(p.getProductoNombre()))
                        .append(" · Responsable: ").append(esc(p.getResponsableNombre()))
                        .append(" · Venció: ").append(p.getFechaDevolucionPrevista() != null ? p.getFechaDevolucionPrevista().format(fmt) : "—")
                        .append("</li>");
                html.append("</ul>");
            }
            if (!proximos.isEmpty()) {
                html.append("<h3 style='color:#D97706'>Próximos a Vencer (").append(proximos.size()).append(")</h3><ul>");
                for (Prestamo p : proximos)
                    html.append("<li><b>").append(esc(p.getNumero())).append("</b> — ")
                        .append(esc(p.getProductoNombre()))
                        .append(" · Responsable: ").append(esc(p.getResponsableNombre()))
                        .append(" · Vence: ").append(p.getFechaDevolucionPrevista() != null ? p.getFechaDevolucionPrevista().format(fmt) : "—")
                        .append("</li>");
                html.append("</ul>");
            }
            html.append("</body></html>");

            Message msg = new MimeMessage(session);
            msg.setFrom(new InternetAddress(usuario));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(destino));
            msg.setSubject("Aviso préstamos SIBIM — "
                + java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            msg.setContent(html.toString(), "text/html; charset=UTF-8");
            Transport.send(msg);
            log.info("Aviso de préstamos enviado a {} ({} vencidos, {} próximos)", destino, vencidos.size(), proximos.size());
        } catch (Exception e) {
            log.error("Error al enviar aviso de préstamos por email", e);
        }
    }

    public void enviarResumenSemanal(List<Producto> proximasRevisiones,
                                      List<Prestamo> prestamosVencidos, List<Prestamo> prestamosActivos,
                                      List<com.sibim.model.Resguardo> resguardosActivos,
                                      int totalMovimientos) {
        if (!isHabilitado()) return;
        try {
            String host     = config.get("smtp_host", "");
            String port     = config.get("smtp_port", "587");
            String usuario  = config.get("smtp_usuario", "");
            String password = config.get("smtp_password", "");
            String destino  = config.get("alertas_correo_destino", "");

            Properties props = propiedades(host, port);
            Session session = Session.getInstance(props, new Authenticator() {
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(usuario, password);
                }
            });

            java.time.LocalDate hoy = java.time.LocalDate.now();
            java.time.format.DateTimeFormatter fmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
            java.time.LocalDate semanaInicio = hoy.minusDays(7);

            StringBuilder html = new StringBuilder("<html><body style='font-family:sans-serif;max-width:600px;margin:0 auto'>");
            html.append("<div style='background:#A2232D;padding:20px 24px;border-radius:8px 8px 0 0'>")
                .append("<h2 style='color:white;margin:0;font-size:18px'>&#128196; Resumen Semanal — SIBIM</h2>")
                .append("<p style='color:#F0C3C3;margin:4px 0 0;font-size:13px'>")
                .append(semanaInicio.format(fmt)).append(" — ").append(hoy.format(fmt)).append("</p></div>");

            // Summary grid
            html.append("<div style='background:#F8FAFC;padding:16px 24px;display:flex;gap:12px'>")
                .append(statCell("Movimientos", String.valueOf(totalMovimientos), "#235B4E"))
                .append(statCell("Préstamos activos", String.valueOf(prestamosActivos.size()), "#059669"))
                .append(statCell("Préstamos vencidos", String.valueOf(prestamosVencidos.size()), "#DC2626"))
                .append(statCell("Resguardos activos", String.valueOf(resguardosActivos.size()), "#A2232D"))
                .append("</div>");

            html.append("<div style='padding:16px 24px'>");
            if (!prestamosVencidos.isEmpty()) {
                html.append("<h3 style='color:#DC2626;font-size:13px;margin:12px 0 6px'>PRÉSTAMOS VENCIDOS (")
                    .append(prestamosVencidos.size()).append(")</h3><ul style='margin:0;padding-left:18px'>");
                for (Prestamo p : prestamosVencidos)
                    html.append("<li style='font-size:12px;margin-bottom:3px'><b>").append(esc(p.getNumero())).append("</b> — ")
                        .append(esc(p.getProductoNombre())).append(" · ").append(esc(p.getResponsableNombre())).append("</li>");
                html.append("</ul>");
            }
            if (!proximasRevisiones.isEmpty()) {
                html.append("<h3 style='color:#0891B2;font-size:13px;margin:12px 0 6px'>MANTENIMIENTO PRÓXIMO (")
                    .append(proximasRevisiones.size()).append(")</h3><ul style='margin:0;padding-left:18px'>");
                for (Producto p : proximasRevisiones)
                    html.append("<li style='font-size:12px;margin-bottom:3px'><b>").append(esc(p.getCodigo()))
                        .append(" ").append(esc(p.getNombre())).append("</b> — ").append(p.getProximaRevision() != null
                            ? p.getProximaRevision().format(fmt) : "—")
                        .append(p.getNotasMantenimiento() != null && !p.getNotasMantenimiento().isBlank()
                            ? " · " + esc(p.getNotasMantenimiento()) : "").append("</li>");
                html.append("</ul>");
            }
            if (prestamosVencidos.isEmpty() && proximasRevisiones.isEmpty())
                html.append("<p style='color:#059669;font-size:13px'>&#10003; Sin alertas pendientes esta semana.</p>");

            html.append("</div><div style='background:#F1F5F9;padding:10px 24px;font-size:11px;color:#94A3B8;border-radius:0 0 8px 8px'>")
                .append("Generado automáticamente por SIBIM · ").append(hoy.format(fmt)).append("</div></body></html>");

            Message msg = new MimeMessage(session);
            msg.setFrom(new InternetAddress(usuario));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(destino));
            msg.setSubject("Resumen semanal SIBIM — " + hoy.format(fmt));
            msg.setContent(html.toString(), "text/html; charset=UTF-8");
            Transport.send(msg);
            log.info("Resumen semanal enviado a {}", destino);
        } catch (Exception e) {
            log.error("Error al enviar resumen semanal por email", e);
        }
    }

    private static String statCell(String label, String value, String color) {
        return "<div style='flex:1;background:white;border-radius:6px;padding:10px 12px;border-left:3px solid " + color + "'>"
            + "<div style='font-size:20px;font-weight:bold;color:" + color + "'>" + value + "</div>"
            + "<div style='font-size:10px;color:#64748B'>" + label + "</div></div>";
    }

    /** Returns null on success or an error message on failure. */
    public String probarConexion() {
        return probarConexion(config.get("smtp_host", ""), config.get("smtp_port", "587"),
            config.get("smtp_usuario", ""), config.get("smtp_password", ""), config.get("alertas_correo_destino", ""));
    }

    /** The same with what is written on the screen, saved or not: «Probar» used to try what was
     *  saved before, so after typing the data it said to configure them first (3-dic-2026). */
    public String probarConexion(String host, String port, String usuario, String pass, String dest) {
        try {
            host = host == null ? "" : host.strip();
            port = port == null || port.isBlank() ? "587" : port.strip();
            usuario = usuario == null ? "" : usuario.strip();
            dest = dest == null ? "" : dest.strip();
            final String u = usuario, pw = pass == null ? "" : pass;
            if (host.isBlank() || usuario.isBlank() || dest.isBlank())
                return "Configura el servidor SMTP, usuario y correo destino primero.";
            Properties props = propiedades(host, port);
            Session session = Session.getInstance(props, new Authenticator() {
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(u, pw);
                }
            });
            Message msg = new MimeMessage(session);
            msg.setFrom(new InternetAddress(usuario));
            msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(dest));
            msg.setSubject("SIBIM — Prueba de configuración SMTP");
            msg.setText("La configuración de correo está funcionando correctamente.");
            Transport.send(msg);
            return null;
        } catch (Exception e) {
            return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        }
    }
}
