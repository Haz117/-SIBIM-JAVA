package com.sibim.repository;

import com.sibim.model.enums.EstadoProducto;
import java.time.LocalDate;

/**
 * Encapsula todos los parámetros de búsqueda/paginación del inventario.
 * Reemplaza las firmas de 10+ parámetros en ProductoRepository y ProductoService.
 *
 * @param pendiente the tab of Bienes (3-dic-2026): only the bienes missing that; null is all
 * @param siacor    only those with their clave SIACOR, or only those without it (14-dic-2026); null is all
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
        Pendiente pendiente,
        Siacor siacor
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

    /** Whether the bien has its number of SIACOR, the accounting system; or a clave that another
     *  bien also has (15-dic-2026: three laptops with the clave of another, given by hand). */
    public enum Siacor { CON_CLAVE, SIN_CLAVE, REPETIDA }

    /** A clave SIACOR as it is compared: in capitals and without spaces; null when there is none. */
    public static String claveSiacor(String clave) {
        String s = clave == null ? "" : clave.replaceAll("\\s+", "").toUpperCase(java.util.Locale.ROOT);
        return s.isEmpty() ? null : s;
    }

    public ProductoFiltro(String busqueda, String categoriaId, String area, String resguardante,
                          EstadoProducto estado, boolean incluirBaja, boolean soloSinEtiquetar,
                          LocalDate desdeReg, LocalDate hastaReg) {
        this(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, null, null);
    }

    public ProductoFiltro(String busqueda, String categoriaId, String area, String resguardante,
                          EstadoProducto estado, boolean incluirBaja, boolean soloSinEtiquetar,
                          LocalDate desdeReg, LocalDate hastaReg, Pendiente pendiente) {
        this(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente, null);
    }

    public static ProductoFiltro vacio() {
        return new ProductoFiltro(null, null, null, null, null, false, false, null, null);
    }

    public ProductoFiltro conBusqueda(String b)           { return new ProductoFiltro(b, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente, siacor); }
    public ProductoFiltro conCategoria(String c)          { return new ProductoFiltro(busqueda, c, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente, siacor); }
    public ProductoFiltro conArea(String a)               { return new ProductoFiltro(busqueda, categoriaId, a, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente, siacor); }
    public ProductoFiltro conResguardante(String r)       { return new ProductoFiltro(busqueda, categoriaId, area, r, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente, siacor); }
    public ProductoFiltro conEstado(EstadoProducto e)     { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, e, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente, siacor); }
    public ProductoFiltro conRango(LocalDate d, LocalDate h) { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, d, h, pendiente, siacor); }
    public ProductoFiltro conSinEtiquetar(boolean v)      { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, estado, incluirBaja, v, desdeReg, hastaReg, pendiente, siacor); }
    public ProductoFiltro conPendiente(Pendiente p)       { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, p, siacor); }
    public ProductoFiltro conSiacor(Siacor s)             { return new ProductoFiltro(busqueda, categoriaId, area, resguardante, estado, incluirBaja, soloSinEtiquetar, desdeReg, hastaReg, pendiente, s); }
}
