package com.sibim.controller.dialogs;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.session.Permisos;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.MensajeError;
import com.sibim.util.NotificacionUtil;
import javafx.scene.Scene;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** After registering a bien (or naming who holds it): into the resguardo that person already
 *  has in that área, if there is one. Of the 77 bienes registered from 1 to 30-nov-2026, 31 had
 *  a resguardante and none of them a resguardo; ten helmets of that night, seven of people who
 *  had one. It only asks; undone from the notice. */
public final class ASuResguardo {

    private static final Logger log = LoggerFactory.getLogger(ASuResguardo.class);
    /** Folios answered «Ahora no» to since SIBIM was opened: not asked again for each bien. */
    private static final Set<String> AHORA_NO = new HashSet<>();

    private ASuResguardo() {}

    /** Where it would go, or empty: nothing to ask. */
    static Optional<Resguardo> paraOfrecer(Producto antes, Producto guardado, List<Resguardo> resguardos, List<Producto> inventario) {
        if (guardado == null || guardado.getId() == null || guardado.getResguardante() == null || guardado.getResguardante().isBlank()) return Optional.empty();
        if (antes != null && antes.getResguardante() != null
            && ResguardoService.mismaPersona(antes.getResguardante(), guardado.getResguardante())) return Optional.empty();
        List<Resguardo> vigentes = resguardos.stream().filter(Resguardo::isActivo).toList();
        if (vigentes.stream().anyMatch(r -> r.getItems() != null && r.getItems().stream().anyMatch(it -> guardado.getId().equals(it.getProductoId()))))
            return Optional.empty();
        return ResguardoService.dondeVa(guardado, vigentes, ResguardoService.vehiculos(inventario))
            .filter(r -> !AHORA_NO.contains(r.getNumero()));
    }

    /** What is asked: «ANA EJEMPLO ya tiene el resguardo RSG-2026-000901 en Tesorería, con 5 bienes…». */
    static String pregunta(Producto guardado, Resguardo r) {
        int ya = r.getItems() == null ? 0 : r.getItems().size();
        boolean otraForma = !ResguardoService.clavePersona(r.getResguardanteNombre()).equals(ResguardoService.clavePersona(guardado.getResguardante()));
        return guardado.getResguardante().trim() + " ya tiene el resguardo " + r.getNumero() + " en " + r.getResguardanteArea()
            + (ya > 0 ? ", con " + FormatUtils.plural(ya, "bien", "bienes") : "")
            + (otraForma ? ", a nombre de " + r.getResguardanteNombre().trim() : "") + ".\n\n¿Le agregas "
            + Objects.requireNonNullElse(guardado.getCodigo(), "este bien") + "? Después se imprime otra vez para que lo firme"
            + (otraForma ? ", y el bien toma el nombre como está en el resguardo." : ".");
    }

    /** Asks when there is a resguardo to go into, then runs {@code despues} (also when there isn't).
     *  @param antes the bien before the form, null if it was just registered */
    public static void ofrecer(Scene scene, Producto antes, Producto guardado, Runnable alCambiar, Runnable despues) {
        if (guardado == null || !Permisos.gestionaDocumentos() || DatabaseConfig.isDemoMode() || DatabaseConfig.isOfflineMode()
            || guardado.getResguardante() == null || guardado.getResguardante().isBlank()) {
            despues.run();
            return;
        }
        ResguardoService servicio = new ResguardoService();
        DialogUtil.runAsync(() -> paraOfrecer(antes, guardado, servicio.getAll(), new ProductoService().getAll()),
            suyo -> {
                if (suyo.isEmpty()) {
                    despues.run();
                    return;
                }
                Resguardo r = suyo.get();
                if (!ConfirmacionUtil.elegir("¿A su resguardo?", pregunta(guardado, r), "Agregarlo", "Ahora no")) {
                    AHORA_NO.add(r.getNumero());
                    despues.run();
                    return;
                }
                ResguardoItem renglon = ResguardoService.renglon(guardado);
                DialogUtil.runAsync(
                    () -> {
                        servicio.agregarBien(r, renglon, "registrado a su nombre");
                        return true;
                    },
                    x -> {
                        if (alCambiar != null) alCambiar.run();
                        NotificacionUtil.exitoConAccion(scene, Objects.requireNonNullElse(guardado.getCodigo(), "El bien") + " quedó en "
                            + r.getNumero() + ": vuelve a imprimirlo para que lo firme", "Deshacer",
                            () -> DialogUtil.runAsync(() -> servicio.quitarBien(r, renglon, "se deshizo"),
                                y -> {
                                    if (alCambiar != null) alCambiar.run();
                                    NotificacionUtil.info(scene, "El bien salió de " + r.getNumero());
                                },
                                ex -> NotificacionUtil.error(scene, "No se pudo deshacer: " + MensajeError.de(ex))));
                        despues.run();
                    },
                    ex -> {
                        NotificacionUtil.error(scene, "No se agregó al resguardo: " + MensajeError.de(ex));
                        despues.run();
                    });
            },
            e -> {
                log.warn("No se pudo buscar el resguardo de {}: {}", guardado.getCodigo(), e.getMessage());
                despues.run();
            });
    }
}
