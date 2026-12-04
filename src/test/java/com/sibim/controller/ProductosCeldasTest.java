package com.sibim.controller;

import com.sibim.model.Producto;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** What the cells of Bienes «A» say (4-dic-2026), without opening the screen. */
class ProductosCeldasTest {

    @Test
    void iniciales_lasDosPrimerasPalabras() {
        assertEquals("JI", ProductosCeldas.iniciales("JUANA ISABEL FICTICIA PRUEBA"));
        assertEquals("MV", ProductosCeldas.iniciales("  mateo   villa prueba"));
        assertEquals("A", ProductosCeldas.iniciales("ANA"));
        assertEquals("ÁB", ProductosCeldas.iniciales("Ángel Bueno Ficticio"));
        assertEquals("", ProductosCeldas.iniciales(null));
        assertEquals("LP", ProductosCeldas.iniciales("(LIC.) LUIS PRUEBA"), "lo que no es letra no cuenta");
    }

    @Test
    void estadoFisico_conSuPalabraYSuColor() {
        assertEquals("Bueno", ProductosCeldas.estado("BUENO"));
        assertEquals("Deficiente", ProductosCeldas.estado(" DEFICIENTE "));
        assertEquals("", ProductosCeldas.estado(null));
        assertEquals("", ProductosCeldas.estado("  "));
        assertEquals("bien-estado-bueno", ProductosCeldas.claseDeEstado("Bueno"));
        assertEquals("bien-estado-regular", ProductosCeldas.claseDeEstado("Regular"));
        assertEquals("bien-estado-malo", ProductosCeldas.claseDeEstado("Malo"));
        assertEquals("bien-estado-malo", ProductosCeldas.claseDeEstado("Deficiente"));
        assertEquals("bien-estado-otro", ProductosCeldas.claseDeEstado("Para reparar"));
    }

    @Test
    void sinCosto_comoLaPestana_yLosLotesSinPiezasBajoElNombre() {
        Producto p = new Producto();
        assertTrue(ProductosCeldas.sinCosto(p));
        p.setPrecioCompra(BigDecimal.ONE);
        assertTrue(ProductosCeldas.sinCosto(p), "$1.00 se escribió para no dejarlo vacío");
        p.setPrecioCompra(new BigDecimal("1.50"));
        assertFalse(ProductosCeldas.sinCosto(p));

        p.setMarca("REQUIEZ");
        p.setNumeroSerie("SN-4471");
        p.setStockActual(4);
        // With a Costo column the pieces go under the costo, not under the name.
        assertEquals("REQUIEZ · serie SN-4471", ProductosCeldas.detalle(p, false));
        assertEquals("4 piezas · REQUIEZ · serie SN-4471", ProductosCeldas.detalle(p, true));
        p.setMarca(null);
        p.setNumeroSerie(null);
        assertEquals("", ProductosCeldas.detalle(p, false));
    }

    @Test
    void sinResguardo_porElResguardoVigente_oPorLaPersonaCuandoNoSeSabe() {
        Producto p = new Producto();
        p.setId("b1");
        p.setResguardante("ANA EJEMPLO");
        assertTrue(ProductosCeldas.sinResguardo(p, Set.of("b2")), "tiene nombre pero nadie firmó");
        assertFalse(ProductosCeldas.sinResguardo(p, Set.of("b1")));
        assertFalse(ProductosCeldas.sinResguardo(p, null), "sin saberlo, con persona no se marca");
        p.setResguardante(" ");
        assertTrue(ProductosCeldas.sinResguardo(p, null));
    }

    @Test
    void colorConTransparencia_paraCualquierColor() {
        assertEquals("rgba(159,34,65,0.080)", ProductosCeldas.rgba(Color.web("#9F2241"), 0.08));
        assertEquals("rgba(255,0,0,0.170)", ProductosCeldas.rgba(ProductosCeldas.color("#f00"), 0.17), "«#f00» + «14» no era un color");
        assertEquals(Color.web(ProductosCeldas.SIN_COLOR), ProductosCeldas.color("no es color"));
    }
}
