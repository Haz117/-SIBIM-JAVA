package com.sibim.repository;

import com.sibim.model.Producto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The tabs of Bienes (4-dic-2026): what each one looks for, in memory as in SQL. */
class PendientesTest {

    private static Producto bien(String id, String foto, BigDecimal costo, String estado) {
        Producto p = new Producto();
        p.setId(id);
        p.setFotoUrl(foto);
        p.setPrecioCompra(costo);
        p.setEstadoFisico(estado);
        return p;
    }

    @Test
    void falta_cadaPestana() {
        Producto bueno = bien("a", "http://x/a.jpg", new BigDecimal("1000"), "BUENO");
        Producto malo = bien("b", "  ", BigDecimal.ONE, "malo");
        Set<String> en = Set.of("a");
        assertFalse(ProductoRepository.falta(bueno, ProductoFiltro.Pendiente.SIN_RESGUARDO, en));
        assertTrue(ProductoRepository.falta(malo, ProductoFiltro.Pendiente.SIN_RESGUARDO, en));
        assertFalse(ProductoRepository.falta(malo, ProductoFiltro.Pendiente.SIN_RESGUARDO, null), "el demo no tiene resguardos");
        assertFalse(ProductoRepository.falta(bueno, ProductoFiltro.Pendiente.SIN_FOTO, en));
        assertTrue(ProductoRepository.falta(malo, ProductoFiltro.Pendiente.SIN_FOTO, en));
        assertFalse(ProductoRepository.falta(bueno, ProductoFiltro.Pendiente.SIN_COSTO, en));
        assertTrue(ProductoRepository.falta(malo, ProductoFiltro.Pendiente.SIN_COSTO, en));
        assertTrue(ProductoRepository.falta(bien("c", null, null, null), ProductoFiltro.Pendiente.SIN_COSTO, en));
        assertFalse(ProductoRepository.falta(bueno, ProductoFiltro.Pendiente.MAL_ESTADO, en));
        assertTrue(ProductoRepository.falta(malo, ProductoFiltro.Pendiente.MAL_ESTADO, en));
        assertTrue(ProductoRepository.malEstado(" Deficiente "));
        assertFalse(ProductoRepository.malEstado("REGULAR"));
    }

    @Test
    void elNumeroDeCadaPestana() {
        ProductoRepository.Pendientes p = new ProductoRepository.Pendientes(10, null, 3, 4, 1);
        assertEquals(10, p.de(null));
        assertNull(p.de(ProductoFiltro.Pendiente.SIN_RESGUARDO), "sin saberlo, la pestaña no sale");
        assertEquals(3, p.de(ProductoFiltro.Pendiente.SIN_FOTO));
        assertEquals(4, p.de(ProductoFiltro.Pendiente.SIN_COSTO));
        assertEquals(1, p.de(ProductoFiltro.Pendiente.MAL_ESTADO));
    }

    @Test
    void laPestanaSeConservaAlCambiarOtroFiltro() {
        ProductoFiltro f = ProductoFiltro.vacio().conPendiente(ProductoFiltro.Pendiente.SIN_FOTO);
        assertEquals(ProductoFiltro.Pendiente.SIN_FOTO, f.conArea("TI").conBusqueda("silla").conSinEtiquetar(true).pendiente());
        assertNull(ProductoFiltro.vacio().pendiente());
        assertNull(new ProductoFiltro(null, null, null, null, null, false, false, null, null).pendiente());
    }
}
