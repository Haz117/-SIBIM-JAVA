package com.sibim.controller;

import com.sibim.controller.dialogs.ElegirPersonaDialog;
import com.sibim.controller.dialogs.PasarResguardoDialog;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import com.sibim.util.ConfirmacionUtil;
import com.sibim.util.DialogUtil;
import com.sibim.util.FormatUtils;
import com.sibim.util.NotificacionUtil;
import javafx.scene.Scene;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The bienes of one person go to another: from Resguardos (the ones of one área) and from the
 * ficha of the person (all they hold, and where «Corregir nombre» was going to be used for it).
 * Their resguardos are cancelled as they were signed and one new resguardo per área is made.
 */
final class PasarBienes {

    private PasarBienes() {}

    /** Who receives; empty when cancelled or when it is the same person. */
    static Optional<String> elegir(String quienEntrega, List<Producto> inventario, int bienes, Scene scene) {
        Optional<String> aQuien = ElegirPersonaDialog.show(inventario, bienes);
        if (aQuien.isPresent() && ResguardoService.mismaPersona(aQuien.get(), quienEntrega)) {
            NotificacionUtil.advertencia(scene, "Es la misma persona: elige a quien recibe los bienes");
            return Optional.empty();
        }
        return aQuien;
    }

    /** @param suyos the resguardos in force of one person in one área
     *  @param alTerminar with the new resguardo, once it is made and its PDF was offered */
    static void deUnArea(List<Resguardo> suyos, String aQuien, List<Resguardo> todos, Scene scene, Consumer<Resguardo> alTerminar) {
        String area = suyos.get(0).getResguardanteArea();
        int bienes = suyos.stream().mapToInt(r -> r.getItems() == null ? 0 : r.getItems().size()).sum();
        List<Resguardo> delQueRecibe = todos.stream()
            .filter(r -> r.isActivo() && Objects.equals(r.getResguardanteArea(), area)
                && !suyos.contains(r) && ResguardoService.mismaPersona(r.getResguardanteNombre(), aQuien))
            .toList();
        PasarResguardoDialog.pedir(suyos, aQuien, delQueRecibe).ifPresent(d ->
            DialogUtil.runAsyncWithProgress(scene, "Pasando los bienes…",
                () -> new ResguardoService().pasarAOtraPersona(suyos, aQuien, d.cargo(), d.motivo(), d.temporal()),
                nuevo -> {
                    int n = nuevo.getItems() == null ? bienes : nuevo.getItems().size();
                    NotificacionUtil.exito(scene, FormatUtils.plural(n, "bien pasó", "bienes pasaron") + " a "
                        + nuevo.getResguardanteNombre() + " en el resguardo " + nuevo.getNumero()
                        + (d.temporal() ? ", como temporales" : ""));
                    if (ConfirmacionUtil.elegir("Resguardo " + nuevo.getNumero(),
                            "¿Abrir el PDF para que " + nuevo.getResguardanteNombre() + " lo firme?", "Abrir el PDF", "Ahora no"))
                        FichaPersona.generarUno(nuevo, scene);
                    alTerminar.accept(nuevo);
                },
                e -> NotificacionUtil.error(scene, "No se pasaron los bienes: " + com.sibim.util.MensajeError.de(e))));
    }

    /** All a person holds: one área after another, then what is in their name without a resguardo.
     *  @param aQuien null to choose */
    static void deUnaPersona(ResguardoService.Resguardante persona, String aQuien, List<Producto> inventario,
                             List<Resguardo> todos, Scene scene) {
        Map<String, List<Resguardo>> porArea = new LinkedHashMap<>();
        for (Resguardo r : persona.resguardos())
            if (r.isActivo()) porArea.computeIfAbsent(Objects.requireNonNullElse(r.getResguardanteArea(), ""), k -> new ArrayList<>()).add(r);
        Optional<String> recibe = aQuien != null ? Optional.of(aQuien)
            : elegir(persona.nombre(), inventario, com.sibim.service.CalidadDatosService.bienesDe(persona), scene);
        recibe.ifPresent(quien -> siguiente(persona, quien, new ArrayList<>(porArea.values()), todos, !porArea.isEmpty(), scene));
    }

    /** @param conResguardo whether any resguardo went before: with none, declining leaves everything as it was */
    private static void siguiente(ResguardoService.Resguardante persona, String aQuien, List<List<Resguardo>> faltan,
                                  List<Resguardo> todos, boolean conResguardo, Scene scene) {
        if (!faltan.isEmpty()) {
            deUnArea(faltan.remove(0), aQuien, todos, scene, nuevo -> siguiente(persona, aQuien, faltan, todos, conResguardo, scene));
            return;
        }
        List<Producto> sueltos = persona.sinResguardo();
        if (sueltos.isEmpty() || !ConfirmacionUtil.elegir("Bienes sin resguardo",
                persona.nombre() + " tiene " + FormatUtils.plural(sueltos.size(), "bien", "bienes")
                    + " a su nombre sin resguardo registrado. ¿" + (conResguardo ? "También pasa" : "Pasa")
                    + (sueltos.size() == 1 ? "" : "n") + " a " + aQuien + "?",
                sueltos.size() == 1 ? "Sí, pasarlo" : "Sí, pasarlos", "Dejar como está")) {
            if (conResguardo) FichaPersona.abrir(aQuien, scene);
            return;
        }
        ProductoService servicio = new ProductoService();
        DialogUtil.runAsyncWithProgress(scene, "Pasando los bienes…",
            () -> {
                List<String> fallas = new ArrayList<>();
                for (Producto p : sueltos) {
                    Producto n = p.copia();
                    n.setResguardante(aQuien);
                    try { servicio.save(n); }
                    catch (Exception e) { fallas.add(p.getCodigo() + ": " + e.getMessage()); }
                }
                return fallas;
            },
            fallas -> {
                int hechos = sueltos.size() - fallas.size();
                if (hechos > 0) NotificacionUtil.exito(scene, FormatUtils.plural(hechos, "bien pasó", "bienes pasaron") + " a " + aQuien);
                if (!fallas.isEmpty()) NotificacionUtil.advertencia(scene, "No se pudo pasar "
                    + FormatUtils.plural(fallas.size(), "bien", "bienes") + ". " + fallas.get(0) + (fallas.size() > 1 ? " (y otros)" : ""));
                FichaPersona.abrir(aQuien, scene);
            },
            e -> NotificacionUtil.error(scene, "No se pasaron los bienes: " + com.sibim.util.MensajeError.de(e)));
    }
}
