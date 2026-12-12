package com.sibim.controller;

import com.sibim.controller.dialogs.ProductoDialogFactory;
import com.sibim.model.Producto;
import com.sibim.service.ProductoService;
import com.sibim.util.NotificacionUtil;
import javafx.scene.Scene;
import org.slf4j.Logger;

/** Saving a bien edited in a form, the same from every screen: the photos
 *  resized and uploaded (or kept on this PC until Storage is reachable), the
 *  record, its photo list, and the ficha its QR downloads. */
public final class GuardarBien {

    private GuardarBien() {}

    /** The network part: call it off the FX thread (DialogUtil.runAsync). */
    static Producto enFondo(ProductoService servicio, Producto p, String facturaAnterior, Logger log)
            throws Exception {
        ProductoDialogFactory.procesarArchivos(p, facturaAnterior, ProductosController.THUMBNAIL_CACHE, log);
        Producto saved = servicio.save(p);
        servicio.saveFotos(saved.getId(), p.getFotosUrls());
        // The ficha its QR downloads must say what the bien says now.
        com.sibim.util.AppExecutor.submit(() -> com.sibim.service.FichaPublica.actualizarSiPublicada(saved));
        return saved;
    }

    /** The áreas' short form (ActualizarBienDialog): opens it with the bien's
     *  photos and the known ubicaciones, saves, and hands the saved bien to
     *  {@code alGuardar}. What it answered to «¿Es de tu área?» counts in its avance
     *  as if it had answered in «Revisar mis bienes».
     *  @param seguir opens the ones still to be reviewed, offered when this one counted;
     *                null where they are already on screen */
    public static void actualizarDatos(Scene scene, ProductoService servicio, Producto bien, Logger log,
                                java.util.function.Consumer<Producto> alGuardar, Runnable seguir) {
        record Datos(java.util.List<String> fotos, java.util.List<String> ubicaciones) {}
        // Its photos come from the base, tried twice if the internet hiccups (11-dic-2026: «No se
        // pudo abrir el bien» twice in a minute). Not from this PC's copy: it only has the main
        // one, and saving the form replaces the whole gallery with what the form held.
        com.sibim.util.DialogUtil.runAsyncWithProgress(scene, "Abriendo el bien…",
            () -> new Datos(com.sibim.db.LecturaConCopia.leer("las fotos del bien",
                    () -> servicio.getFotosByProductoId(bien.getId()), null),
                servicio.getUbicaciones()),
            d -> com.sibim.controller.dialogs.ActualizarBienDialog.show(bien, d.fotos(), d.ubicaciones())
                .ifPresent(c -> com.sibim.util.DialogUtil.runAsync(
                    () -> {
                        Producto saved = enFondo(servicio, c.bien(), bien.getFacturaUrl(), log);
                        return new Guardado(saved, c.responde() ? responder(servicio, saved, c.nota(), log) : null);
                    },
                    g -> {
                        avisar(scene, c, g, seguir);
                        avisarSiFotoQuedoLocal(scene, c.bien());
                        if (alGuardar != null) alGuardar.accept(g.bien());
                    },
                    e -> {
                        log.warn("No se pudieron actualizar los datos de '{}'", bien.getNombre(), e);
                        NotificacionUtil.error(scene, e instanceof ProductoService.ValidationException
                            ? e.getMessage()
                            : "No se pudieron guardar los datos. Verifica la conexión e inténtalo de nuevo.");
                    })),
            e -> NotificacionUtil.error(scene, com.sibim.db.DatabaseConfig.esFallaDeRed(e)
                ? "No se pudo abrir el bien: la base no contesta (falla de internet). Inténtalo en un momento."
                : "No se pudo abrir el bien. Verifica la conexión."));
    }

    /** @param revision how the área's answer went; null when it gave none */
    private record Guardado(Producto bien, Revision revision) {}

    /** @param falla     why the answer couldn't be kept, or null when it was
     *  @param porRevisar how many bienes of its áreas still wait for its answer; -1 if unknown */
    private record Revision(String falla, long porRevisar) {}

    /** The data is already saved: if the answer can't be, it is said, and the rest stays saved. */
    private static Revision responder(ProductoService servicio, Producto p, String nota, Logger log) {
        try {
            servicio.revisarComoArea(java.util.List.of(p), nota);
        } catch (Exception e) {
            log.warn("No se pudo guardar si '{}' es del área", p.getNombre(), e);
            return new Revision(com.sibim.util.MensajeError.de(e), -1);
        }
        try {
            return new Revision(null, servicio.contarPorRevisar());
        } catch (Exception e) {
            return new Revision(null, -1);   // only the count for the message is missing
        }
    }

    private static void avisar(Scene scene, com.sibim.controller.dialogs.ActualizarBienDialog.Captura c, Guardado g, Runnable seguir) {
        Revision r = g.revision();
        if (r == null) { NotificacionUtil.exito(scene, "Datos del bien actualizados"); return; }
        if (r.falla() != null) {
            NotificacionUtil.advertencia(scene, "Los datos se guardaron, pero no tu respuesta de si es de tu área: " + r.falla());
            return;
        }
        String cual = g.bien().getCodigo() != null && !g.bien().getCodigo().isBlank() ? g.bien().getCodigo() : "El bien";
        String texto = c.nota() == null ? cual + " quedó revisado: sí es de tu área" : cual + ": Patrimonio ya tiene tu aviso de que no es de tu área";
        if (r.porRevisar() == 0) texto += ". ¡Ya revisaste todos!";
        else if (r.porRevisar() > 0) texto += ". Te " + (r.porRevisar() == 1 ? "falta 1" : "faltan " + r.porRevisar());
        if (seguir != null && r.porRevisar() > 0) NotificacionUtil.exitoConAccion(scene, texto, "Revisar los demás", seguir);
        else NotificacionUtil.exito(scene, texto);
    }

    /** Connected, yet a photo stayed as a file on this PC: Storage isn't
     *  configured here (or the upload failed), so no other PC will see it. */
    static void avisarSiFotoQuedoLocal(Scene scene, Producto p) {
        if (com.sibim.db.DatabaseConfig.isOfflineMode() || com.sibim.db.DatabaseConfig.isDemoMode()) return;
        if (p.getFotosUrls().stream().noneMatch(com.sibim.util.ImageUtils::soloEnEstaPc)) return;
        NotificacionUtil.advertencia(scene,
            "La foto se guardó solo en esta computadora: las demás PCs no la verán. "
            + (com.sibim.util.SupabaseStorage.isAvailable()
                ? "No se pudo subir al almacenamiento; se reintentará sola."
                : "Falta SUPABASE_ANON_KEY (la clave pública) en el .env de esta PC."));
    }
}
