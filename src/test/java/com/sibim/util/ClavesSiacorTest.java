package com.sibim.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 16-dic-2026: RMP/52, 40 sillas plegables, with its 40 claves SIACOR in one field. */
class ClavesSiacorTest {

    @Test
    void unaClave_comoSiempre() {
        assertEquals(List.of("5110010049I"), ClavesSiacor.lista("5110010049I"));
        assertEquals(List.of("5110010049I"), ClavesSiacor.lista(" 5110 010049i "), "con espacios dentro sigue siendo una");
        assertEquals("5110010049I", ClavesSiacor.texto("5110010049i"));
        assertNull(ClavesSiacor.texto("   "));
        assertNull(ClavesSiacor.texto(null));
        assertEquals(List.of(), ClavesSiacor.lista(""));
        assertEquals("5110010049I", ClavesSiacor.resumen("5110010049I"));
    }

    @Test
    void variasClaves_separadasOJuntas() {
        List<String> tres = List.of("5110130109I", "5110130110I", "5110130111I");
        assertEquals(tres, ClavesSiacor.lista("5110130109I 5110130110I 5110130111I"));
        assertEquals(tres, ClavesSiacor.lista("5110130109I5110130110I5110130111I"), "todas juntas, como se escribieron primero");
        assertEquals(tres, ClavesSiacor.lista("5110130109i, 5110130110I; 5110130111I"));
        assertEquals(tres, ClavesSiacor.lista("5110130109I 5110130110I 5110130110I 5110130111I"), "una repetida cuenta una vez");
        assertEquals("5110130109I 5110130110I 5110130111I", ClavesSiacor.texto("5110130109I5110130110I  5110130111I"));
        assertEquals(3, ClavesSiacor.cuantas("5110130109I5110130110I5110130111I"));
    }

    @Test
    void laPrimeraYLaUltima_seEscribenTodas() {
        List<String> cuarenta = ClavesSiacor.lista("5110130109I a 5110130148I");
        assertEquals(40, cuarenta.size());
        assertEquals("5110130109I", cuarenta.get(0));
        assertEquals("5110130148I", cuarenta.get(39));
        assertEquals(cuarenta, ClavesSiacor.lista("5110130109i al 5110130148i"));
        assertEquals(cuarenta, ClavesSiacor.lista("5110130109I-5110130148I"));
        assertEquals(cuarenta, ClavesSiacor.lista("5110130109I hasta 5110130148I"));
        assertEquals("5110130109I a 5110130148I (40 claves)", ClavesSiacor.resumen("5110130109I a 5110130148I"));
        // With another one after it.
        assertEquals(4, ClavesSiacor.cuantas("5110130109I a 5110130111I 5150010041I"));
    }

    @Test
    void unRangoQueNoEs_dejaSusDosClaves() {
        assertEquals(List.of("5110130148I", "5110130109I"), ClavesSiacor.lista("5110130148I a 5110130109I"), "al revés");
        assertEquals(List.of("5110130109I", "5110130148J"), ClavesSiacor.lista("5110130109I a 5110130148J"), "otra letra");
        assertEquals(List.of("5110130109I", "5150010041I"), ClavesSiacor.lista("5110130109I a 5150010041I"), "otra cuenta");
        assertEquals(2, ClavesSiacor.cuantas("5110130109I a 5110139999I"), "más de " + ClavesSiacor.MAX_RANGO + " piezas");
    }

    @Test
    void comparar() {
        String rmp52 = "5110130109I 5110130110I 5110130111I";
        assertTrue(ClavesSiacor.mismas(rmp52, "5110130109I5110130110I5110130111I"));
        assertTrue(ClavesSiacor.mismas("5110010049I", "5110010049i"));
        assertFalse(ClavesSiacor.mismas(rmp52, "5110130109I"));
        assertEquals("5110130110I", ClavesSiacor.enComun("5110130110I", rmp52));
        assertEquals("5110130110I", ClavesSiacor.enComun("5150010041I 5110130110I", rmp52));
        assertNull(ClavesSiacor.enComun("5150010041I", rmp52));
        assertNull(ClavesSiacor.enComun("5150010041I", null));
        assertEquals("5110130109I 5110130111I", ClavesSiacor.sin(rmp52, "5110130110I"));
        assertNull(ClavesSiacor.sin("5110130110I", "5110130110i"), "si era la única, se queda sin clave");
    }

    @Test
    void resumen_enUnRenglon() {
        assertEquals("5110130109I y 5150010041I", ClavesSiacor.resumen("5110130109I 5150010041I"));
        assertEquals("5110130109I y 2 más", ClavesSiacor.resumen("5110130109I 5150010041I 5110010049I"));
        assertEquals("5110130109I a 5110130111I (3 claves)", ClavesSiacor.resumen("5110130109I 5110130110I 5110130111I"));
        assertEquals("5110130111I y 2 más", ClavesSiacor.resumen("5110130111I 5110130109I 5110130110I"), "seguidas, pero en otro orden");
        assertEquals("", ClavesSiacor.resumen(null));
    }

    @Test
    void lasQueNoSonDeSiacor_seSeparanDondeSeSeparan() {
        assertEquals(List.of("ABC-12", "XY9"), ClavesSiacor.lista("abc-12, xy9"));
        assertEquals("ABC-12", ClavesSiacor.texto(" abc-12 "));
    }
}
