package com.sibim.controller;

import com.sibim.model.Comodato;
import com.sibim.model.Producto;
import com.sibim.service.ComodatoService;
import com.sibim.service.ProductoService;
import com.sibim.util.DialogUtil;

import java.util.List;
import java.util.function.Consumer;

class AlertasDataLoader {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(AlertasDataLoader.class);

    record AlertasResult(
        List<Producto> garantias,
        List<Producto> mantenimiento,
        List<Comodato> comodatosVencidos,
        List<AlertasPatrimonialesSection.Pendiente> pendientesPatrimoniales
    ) {}

    private final ProductoService productoService;
    private final ComodatoService comodatoService;

    AlertasDataLoader(ProductoService productoService, ComodatoService comodatoService) {
        this.productoService = productoService;
        this.comodatoService = comodatoService;
    }

    /** The bienes in a resguardo in force; null if the resguardos could not be read. */
    private static java.util.Set<String> enResguardo() {
        try {
            java.util.Set<String> ids = new java.util.HashSet<>();
            for (com.sibim.model.Resguardo r : new com.sibim.service.ResguardoService().getAll())
                if (com.sibim.model.Resguardo.ESTADO_ACTIVO.equals(r.getEstado()) && r.getItems() != null)
                    r.getItems().forEach(it -> ids.add(it.getProductoId()));
            return ids;
        } catch (Exception e) {
            log.warn("No se pudieron leer los resguardos para los pendientes: {}", e.getMessage());
            return null;
        }
    }

    /** The bienes whose «Próxima revisión» is near, and the tasks added in their fichas (which
     *  until 3-dic-2026 showed nowhere but there); only those of the bienes this account sees. */
    private List<Producto> mantenimiento(List<Producto> todos) throws java.sql.SQLException {
        java.util.Map<String, Producto> porId = new java.util.HashMap<>();
        for (Producto p : todos) porId.put(p.getId(), p);
        return com.sibim.service.MantenimientoService.juntas(productoService.getProximasRevisiones(30),
            new com.sibim.service.MantenimientoService().comoRevisiones(30, porId));
    }

    void load(Consumer<AlertasResult> onSuccess, Consumer<Exception> onError) {
        DialogUtil.runAsync(
            () -> {
                // Marking comodatos as vencidos is a write, and Patrimonio's: an área's PC
                // connects as sibim_areas, which can't change a comodato (it left a warning in
                // the log on every visit, 11-dic-2026). getVencidos already counts the ones
                // whose end passed. If only that write fails, the screen still has what to show.
                if (com.sibim.session.Permisos.prestaBienes()) {
                    try { comodatoService.actualizarVencidos(); }
                    catch (Exception e) { log.warn("No se pudo actualizar el estado de los comodatos vencidos: {}", e.getMessage()); }
                }
                List<Producto> todos = productoService.getAll();
                return new AlertasResult(
                    productoService.getVencidosProximos(30),
                    mantenimiento(todos),
                    comodatoService.getVencidos(),
                    AlertasPatrimonialesSection.pendientes(todos, enResguardo())
                );
            },
            onSuccess,
            onError
        );
    }
}
