package com.sibim.repository;

import com.sibim.model.enums.EstadoProducto;
import java.time.LocalDate;

/**
 * Encapsula todos los parámetros de búsqueda/paginación del inventario.
 * Reemplaza las firmas de 10+ parámetros en ProductoRepository y ProductoService.
 *
 * @param pendiente the tab of Bienes (3-dic-2026): only the bienes missing that; null is all
 */
public record ProductoFiltro(
        String busqueda,
        String categoriaId,
        String area,
        String resguardante,
        EstadoProducto estado,
        boolean incluirBaja,
        boolean soloSinEtiquetar,
        LocalDate desdeReg,
        LocalDate hastaReg,
        Pendiente pendiente
) {
    /** What a bien may be missing, one tab of Bienes each. */
    public enum Pendiente {
        /** Not in any resguardo in force: nobody has signed for it. */
        SIN_RESGUARDO,
        SIN_FOTO,
        /** No costo, or $1.00 (written so as not to leave it empty): as in Completar datos. */
        SIN_COSTO,
        /** Estado físico Malo or Deficiente. */
        MAL_ESTADO
    }

    public ProductoFiltro(String busqueda, String categoriaId, String area, String resguardante,
                          EstadoProducto estado, boolean incluirBaja, boolean soloSinEtiquetar,
                          LocalDate desdeReg, LocalDate hastaReg) {
        this(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, null);
    }

    public static ProductoFiltro vacio() {
        return new ProductoFiltro(null, null, null, null, null, false, false, null, null);
    }

    public ProductoFiltro conBusqueda(String b)           { return new ProductoFiltro(b, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente); }
    public ProductoFiltro conCategoria(String c)          { return new ProductoFiltro(busqueda, c, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente); }
    public ProductoFiltro conArea(String a)               { return new ProductoFiltro(busqueda, categoriaId, a, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente); }
    public ProductoFiltro conResguardante(String r)       { return new ProductoFiltro(busqueda, categoriaId, area, r, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente); }
    public ProductoFiltro conEstado(EstadoProducto e)     { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, e, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente); }
    public ProductoFiltro conRango(LocalDate d, LocalDate h) { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, d, h, pendiente); }
    public ProductoFiltro conSinEtiquetar(boolean v)      { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, estado, incluirBaja, v, desdeReg, hastaReg, pendiente); }
    public ProductoFiltro conPendiente(Pendiente p)       { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, p); }
}
