package com.sibim.service;

import com.sibim.service.AvanceAreasService.Avance;
import com.sibim.util.FormatUtils;

import java.time.LocalTime;
import java.util.List;

/**
 * What Patrimonio sends an área by WhatsApp so it moves on with its three steps (14-dic-2026:
 * with their accounts made since 8-dic, 52 of the 58 áreas had never entered and none had
 * reviewed a bien, and each reminder was written by hand). Only text: SIBIM sends nothing, it is
 * copied and pasted. The password is never in it — each área has it on the sheet of its account.
 */
public final class MensajeAvance {

    private MensajeAvance() {}

    /** Whether there is anything to ask of it: without an account it can't do it yet, and one that
     *  entered and has no bienes, or finished, has nothing left. */
    public static boolean hayQueAvisar(Avance a) {
        return !a.sinCuenta() && a.faseActual() < 4 && a.bienes() > 0;
    }

    /** The message for one área, about the step it is on.
     *  @param usuario the user name of its shared account, or null when it isn't known */
    public static String para(Avance a, String usuario, LocalTime hora) { return para(a, usuario, hora, 0); }

    /** @param porRecibir bienes transferred to it that it has not confirmed (14-dic-2026: 63 of 17
     *  áreas, some since October, and only the área that enters sees them in its Inicio) */
    public static String para(Avance a, String usuario, LocalTime hora, int porRecibir) {
        StringBuilder m = new StringBuilder(saludo(hora)).append(" Les escribe Recursos Materiales y Patrimonio.\n\n");
        String entrar = "entren con el usuario *" + (usuario != null ? usuario : "de su área") + "*";
        switch (a.faseActual()) {
            case 1 -> m.append("*").append(a.area()).append("* tiene ").append(bienes(a.bienes()))
                .append(" en SIBIM y falta que ").append(a.bienes() == 1 ? "lo" : "los").append(" revisen. Son tres pasos:\n\n")
                .append("1. Abran SIBIM y ").append(entrar).append(". La contraseña viene en la hoja de su cuenta.\n")
                .append("2. En Inicio, den clic en *Revisar mis bienes*.\n")
                .append("3. Digan de cada bien si es de su área o no. Se puede hacer en varios días: lo que contesten se queda guardado.\n\n")
                .append("Si no tienen SIBIM instalado o no encuentran su contraseña, avísennos.");
            case 2 -> {
                int faltan = a.bienes() - a.revisados();
                m.append("*").append(a.area()).append("* ya entró a SIBIM, gracias. ")
                    .append(a.revisados() == 0 ? "Ahora falta revisar " + (a.bienes() == 1 ? "su bien" : "sus " + bienes(a.bienes()))
                        : (a.revisados() == 1 ? "Lleva 1 bien revisado" : "Lleva " + FormatUtils.miles(a.revisados()) + " bienes revisados")
                            + " de " + FormatUtils.miles(a.bienes()) + (faltan == 1 ? " y falta 1" : " y faltan " + FormatUtils.miles(faltan)))
                    .append(".\n\n")
                    .append("En Inicio, den clic en *Revisar mis bienes* y digan de cada uno si es de su área o no. ")
                    .append("Si varios sí son suyos, márquenlos con su casilla y contéstenlos juntos.\n\n")
                    .append("Cualquier duda, avísennos.");
            }
            case 3 -> {
                int faltan = a.bienes() - a.etiquetados();
                m.append("*").append(a.area()).append("* ya revisó todos sus bienes, gracias. Solo ")
                    .append(faltan == 1 ? "falta 1 etiqueta" : "faltan " + FormatUtils.miles(faltan) + " etiquetas").append(" por confirmar.\n\n")
                    .append("Cuando la etiqueta ya esté pegada en el bien, en Inicio den clic en *Confirmar etiquetas* ")
                    .append("y contesten *Ya la tiene*.\n\n")
                    .append("Si no les han llegado las etiquetas, avísennos.");
            }
            default -> m.append("*").append(a.area()).append("* ya terminó de revisar sus bienes en SIBIM. Muchas gracias.");
        }
        if (porRecibir > 0) m.append("\n\nTambién les pasamos ").append(bienes(porRecibir)).append(" que ")
            .append(porRecibir == 1 ? "no ha" : "no han").append(" confirmado: en Inicio, den clic en *")
            .append(bienes(porRecibir)).append(" por recibir* y confirmen ")
            .append(porRecibir == 1 ? "cuando ya lo tengan." : "los que ya tengan.");
        return m.toString();
    }

    /** One message for several áreas (a group chat, a circular): each under the step it is on, with
     *  what it has left, and how it is done. Empty when none has anything to do. */
    public static String paraVarias(List<Avance> areas, LocalTime hora) {
        List<Avance> pendientes = areas.stream().filter(MensajeAvance::hayQueAvisar).toList();
        if (pendientes.isEmpty()) return "";
        StringBuilder m = new StringBuilder(saludo(hora)).append(" Recursos Materiales y Patrimonio les recuerda que cada área revisa sus bienes en SIBIM.\n");
        seccion(m, "Todavía no entran", pendientes, 1);
        seccion(m, "Ya entraron y les falta revisar", pendientes, 2);
        seccion(m, "Ya revisaron y les faltan etiquetas", pendientes, 3);
        return m.append("\nAbran SIBIM, entren con la cuenta de su área y en Inicio den clic en *Revisar mis bienes*. ")
            .append("Se puede hacer en varios días: lo que contesten se queda guardado.\n\n")
            .append("Si no tienen SIBIM instalado o no encuentran su contraseña, avísennos.").toString();
    }

    private static void seccion(StringBuilder m, String titulo, List<Avance> todas, int fase) {
        List<Avance> deEsta = todas.stream().filter(a -> a.faseActual() == fase).toList();
        if (deEsta.isEmpty()) return;
        m.append("\n*").append(titulo).append(" (").append(deEsta.size()).append(")*\n");
        for (Avance a : deEsta)
            m.append("• ").append(a.area()).append(": ").append(switch (fase) {
                case 1 -> bienes(a.bienes());
                case 2 -> FormatUtils.miles(a.revisados()) + " de " + FormatUtils.miles(a.bienes());
                default -> FormatUtils.miles(a.etiquetados()) + " de " + FormatUtils.miles(a.bienes());
            }).append("\n");
    }

    private static String bienes(int n) { return FormatUtils.plural(n, "bien", "bienes"); }

    static String saludo(LocalTime hora) {
        int h = hora.getHour();
        return h < 12 ? "Buenos días." : h < 19 ? "Buenas tardes." : "Buenas noches.";
    }
}
