package com.sibim.util;

import com.sibim.model.Producto;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The one rule of every search box (14-dic-2026). */
class BusquedaTest {

    private static Producto silla() {
        Producto p = new Producto();
        p.setCodigo("TES/12");
        p.setNombre("SILLA SECRETARIAL CON CODERAS");
        p.setColor("NEGRO");
        p.setArea("Tesorería Municipal");
        p.setResguardante("ANA HERNÁNDEZ RUIZ");
        p.setNumeroFactura("A 667");
        p.setDescripcion("Inventario anterior: TES- ADM-012. Observaciones: ninguna.");
        return p;
    }

    private static Producto camioneta() {
        Producto p = new Producto();
        p.setCodigo("SOP/170");
        p.setNombre("CAMIONETA PICK UP");
        p.setMarca("NISSAN");
        p.setNumeroSerie("3N6AD33A-9LK");
        p.setClaveSiacor("5410-123");
        p.setDescripcion("NP300 doble cabina. Placas: AB-12.345. Estatus: Funcionando. Seguro: no.");
        return p;
    }

    private static boolean halla(String q, Producto p) { return Busqueda.de(q).enBien(p); }

    @Test void sinAcentosNiMayusculas() {
        for (String q : new String[]{"hernandez", "HERNÁNDEZ", "Hernández ana", "ruiz hernandez"})
            assertTrue(halla(q, silla()), q);
        assertTrue(Busqueda.de("nunez").en("JOSÉ NÚÑEZ"));
        assertTrue(Busqueda.de("NÚÑEZ").en("jose nunez"));
    }

    @Test void lasPalabrasEnCualquierOrdenYDeVariosDatos() {
        assertTrue(halla("negro silla", silla()));
        assertTrue(halla("  silla   de  tesoreria ", silla()));
        assertTrue(halla("nissan camioneta", camioneta()));
        assertFalse(halla("silla azul", silla()));
        assertFalse(halla("silla nissan", silla()));
    }

    /** «seguridad» alone would bring nine hundred bienes by their área; it counts among others. */
    @Test void elAreaSolaNoCuenta() {
        assertFalse(halla("tesoreria", silla()));
        assertFalse(halla("negro", silla()));
    }

    @Test void unaPalabraCortaOUnNumeroNoCuentanEnMedioDeOtra() {
        assertTrue(Busqueda.de("laptop hp").en("LAPTOP 14 PULGADAS", "HP"));
        assertFalse(Busqueda.de("laptop hp").en("LAPTOP", "GRAPHPAD"));
        assertTrue(Busqueda.de("cfdi 905").en("CFDI  905"));
        assertFalse(Busqueda.de("cfdi 905").en("CFDI 1905"));
        assertTrue(Busqueda.de("cfdi 905").en("CFDI 9051"), "the number is still being written");
    }

    /** The first nine of each área have a zero nobody types. */
    @Test void elNumeroSinSuCero() {
        Producto p = silla();
        p.setCodigo("TES/05");
        for (String q : new String[]{"tes 5", "TES/5", "tes-05", "tes5", "TES/005"}) assertTrue(halla(q, p), q);
        assertNull(Busqueda.de("tes 5").porQue(p));
        assertFalse(halla("tes 5", silla()));
        assertEquals("SOP/170", ProductoUtils.claveCodigo(" sop 170 "));
        for (String no : new String[]{"silla", "silla negro 5", "A 667", "", "5"}) assertNull(ProductoUtils.claveCodigo(no), no);
    }

    @Test void laFacturaYLosNumerosSinSusSignos() {
        for (String q : new String[]{"A667", "a-667", "A 667", "tes12", "tes-adm-012", "TES-ADM"})
            assertTrue(halla(q, silla()), q);
        assertTrue(halla("3n6ad33a9lk", camioneta()));
        assertTrue(halla("5410-123", camioneta()));
    }

    /** None of the 66 vehicles with their placas written was found by them. */
    @Test void unVehiculoPorSusPlacas() {
        assertEquals("AB-12", ProductoUtils.placas(camioneta()).substring(0, 5));
        assertTrue(halla("AB12", camioneta()));
        assertTrue(halla("nissan ab-12", camioneta()));
        assertNull(ProductoUtils.placas(silla()));
    }

    @Test void diceConQueDatoLoHallo() {
        assertEquals("Placas AB-12", Busqueda.de("ab12").porQue(camioneta()));
        assertEquals("SIACOR 5410-123", Busqueda.de("5410").porQue(camioneta()));
        assertEquals("Serie 3N6AD33A-9LK", Busqueda.de("3n6ad").porQue(camioneta()));
        assertEquals("Antes TES- ADM-012", Busqueda.de("tes-adm-012").porQue(silla()));
        assertNull(Busqueda.de("silla").porQue(silla()), "its name says it");
    }

    @Test void vacioLoHallaTodoYLosSignosNoEstorban() {
        assertTrue(halla("", silla()));
        assertTrue(halla("   ", silla()));
        assertTrue(Busqueda.de(null).en((String) null));
        assertFalse(halla("(", camioneta()));
        assertTrue(Busqueda.de("c/ coderas").en("SILLA C/ CODERAS"));
        assertTrue(Busqueda.de("de la cruz").en("JUAN DE LA CRUZ"));
        assertFalse(Busqueda.de("de la cruz").en("CRUZ ROJA"));
    }
}
