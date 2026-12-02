package com.sibim.controller.dialogs;

import com.sibim.model.Resguardo;
import com.sibim.service.CambioDePersona;
import com.sibim.service.CambioDePersona.Pedido;
import com.sibim.service.CambioDePersona.Resultado;
import com.sibim.service.ReporteCambioResguardanteService;
import com.sibim.service.ReporteService;
import com.sibim.service.ResguardoService;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.MensajeError;
import com.sibim.util.NotificacionUtil;
import javafx.collections.FXCollections;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.prefs.Preferences;

/** What «Cambiar de persona» and «Reacomodo de un área» do on accepting: the change, its notice with
 *  «Deshacer», and what is printed to be signed. */
final class AplicarCambio {

    /** What is printed: the choice of each time, remembered on this PC. */
    enum Imprimir {
        HOJA("Solo la hoja del cambio"), RESGUARDOS("Los resguardos completos"), LAS_DOS("La hoja y los resguardos"), NADA("Nada por ahora");
        final String texto;
        Imprimir(String texto) { this.texto = texto; }
        @Override public String toString() { return texto; }
        boolean hoja() { return this == HOJA || this == LAS_DOS; }
        boolean resguardos() { return this == RESGUARDOS || this == LAS_DOS; }
    }

    private static final Preferences PREFS = Preferences.userRoot().node("sibim/cambio-de-persona");

    private AplicarCambio() {}

    static ComboBox<Imprimir> comboImprimir() {
        ComboBox<Imprimir> c = new ComboBox<>(FXCollections.observableArrayList(Imprimir.values()));
        Imprimir antes = Imprimir.HOJA;
        try { antes = Imprimir.valueOf(PREFS.get("imprimir", Imprimir.HOJA.name())); } catch (IllegalArgumentException ignored) { }
        c.setValue(antes);
        c.getStyleClass().add("form-input");
        c.setMaxWidth(Double.MAX_VALUE);
        c.setAccessibleText("Qué se imprime para firma");
        return c;
    }

    static ComboBox<String> comboMotivo(String inicial) {
        ComboBox<String> c = new ComboBox<>(FXCollections.observableArrayList(CambioDePersona.MOTIVOS));
        c.setEditable(true);
        c.setValue(inicial);
        c.getEditor().setText(inicial);
        c.getStyleClass().add("form-input");
        c.setMaxWidth(Double.MAX_VALUE);
        c.setPromptText("Por qué cambia de persona");
        c.setAccessibleText("Motivo");
        return c;
    }

    /** An editable list doesn't pass on what is typed until it loses the focus. */
    static String escrito(ComboBox<String> c) {
        String t = c.getEditor().getText();
        return t == null ? "" : t.trim();
    }

    /** @param alCambiar run when it was done, and again if it is undone */
    static void aplicar(Scene scene, List<Pedido> pedidos, String motivo, Imprimir que, Runnable alCambiar) {
        aplicar(scene, pedidos, motivo, que, false, alCambiar);
    }

    /** @param temporal held only until whoever takes the post arrives: marked «Temporal» */
    static void aplicar(Scene scene, List<Pedido> pedidos, String motivo, Imprimir que, boolean temporal, Runnable alCambiar) {
        PREFS.put("imprimir", que.name());
        CambioDePersona servicio = new CambioDePersona();
        DialogUtil.runAsyncWithProgress(scene, pedidos.size() == 1 ? "Cambiando de persona…" : "Cambiando de persona " + pedidos.size() + " bienes…",
            () -> servicio.cambiar(pedidos, motivo, temporal),
            r -> {
                if (alCambiar != null) alCambiar.run();
                NotificacionUtil.exitoConAccion(scene, aviso(r), "Deshacer",
                    () -> DialogUtil.runAsync(() -> { servicio.deshacer(r); return true; },
                        x -> {
                            if (alCambiar != null) alCambiar.run();
                            NotificacionUtil.info(scene, "Se deshizo: " + (r.hechos().size() == 1
                                ? r.hechos().get(0).bien().getCodigo() + " regresó a " + Objects.requireNonNullElse(r.hechos().get(0).de(), "como estaba")
                                : FormatUtils.plural(r.hechos().size(), "bien regresó", "bienes regresaron") + " con quien los tenía"));
                        },
                        ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + MensajeError.de(ex))));
                imprimir(scene, r, que);
            },
            e -> NotificacionUtil.error(scene, "No se hizo el cambio: " + MensajeError.de(e)));
    }

    static String aviso(Resultado r) {
        if (r.hechos().size() == 1) {
            var h = r.hechos().get(0);
            return h.bien().getCodigo() + " ahora lo tiene " + h.a() + " (" + (h.entraNuevo() ? "resguardo nuevo " : "") + h.entra().getNumero() + ")";
        }
        if (r.hechos().size() == 2 && ResguardoService.mismaPersona(r.hechos().get(0).a(), r.hechos().get(1).de())
                && ResguardoService.mismaPersona(r.hechos().get(1).a(), r.hechos().get(0).de()))
            return r.hechos().get(0).bien().getCodigo() + " y " + r.hechos().get(1).bien().getCodigo() + " se intercambiaron";
        return FormatUtils.plural(r.hechos().size(), "bien cambió de persona", "bienes cambiaron de persona");
    }

    private static void imprimir(Scene scene, Resultado r, Imprimir que) {
        if (que == Imprimir.NADA) return;
        DialogUtil.runAsyncWithProgress(scene, "Generando el PDF para firmar…",
            () -> {
                List<File> partes = new ArrayList<>();
                if (que.hoja()) partes.add(new ReporteCambioResguardanteService().exportar(r));
                if (que.resguardos()) {
                    ResguardoService s = new ResguardoService();
                    // Read again: with the bienes each one has now.
                    for (Resguardo x : r.paraImprimir()) partes.add(s.exportarPdf(Objects.requireNonNullElse(s.findById(x.getId()), x)));
                }
                return partes.size() == 1 ? partes.get(0) : ReporteService.unirPdfs(partes, "cambio_resguardante");
            },
            f -> DialogUtil.showExportResultDialog(scene, f),
            e -> NotificacionUtil.error(scene, "El cambio quedó hecho, pero no se pudo generar el PDF: " + MensajeError.de(e)));
    }
}
