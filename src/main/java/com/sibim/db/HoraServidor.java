package com.sibim.db;

/**
 * The columns without time zone that the database fills with NOW() (accesos_equipo, errores_equipo,
 * solicitudes, movements.recibido_en) hold the hour of the server's session: UTC in production,
 * whose pooler doesn't take the PC's time zone. Read as they were, «Equipos por cuenta» said 14:55
 * for who entered at 08:55 (1-dic-2026). What the app writes itself (a LocalDateTime) is already in
 * the PC's hour and is read as it is.
 */
public final class HoraServidor {

    private HoraServidor() {}

    /** The column (or expression) as an instant: {@code getTimestamp} gives it in this PC's hour. */
    public static String instante(String columna) {
        return columna + " AT TIME ZONE current_setting('TimeZone')";
    }
}
