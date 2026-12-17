package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.model.Solicitud;
import com.sibim.service.PropuestaDatos.Campo;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The marca, modelo, serie and color an área writes of its bienes (17-dic-2026). Made-up bienes. */
class PropuestaDatosTest {

    private static Producto bien(String marca, String serie) {
        Producto p = new Producto();
        p.setMarca(marca);
        p.setNumeroSerie(serie);
        return p;
    }

    @Test
    void soloVaLoQueCambia_comoLoEscribeElInventario() {
        Producto p = bien("HP", null);
        Map<Campo, String> c = PropuestaDatos.cambios(p, Map.of(
            Campo.MARCA, " hp ", Campo.SERIE, "8cc  1234", Campo.MODELO, "S/N", Campo.COLOR, "   "));
        assertEquals(Map.of(Campo.SERIE, "8CC 1234"), c, "la misma marca, «S/N» y lo vacío no van");
        assertEquals(Map.of(), PropuestaDatos.cambios(p, null));
        assertNull(PropuestaDatos.limpio("SIN SERIE"));
        assertNull(PropuestaDatos.limpio("N/A"));
        assertEquals("ACERO INOXIDABLE", PropuestaDatos.limpio(" acero   inoxidable "));
    }

    @Test
    void seEscribeYSeLee_unRenglonPorDato() {
        Map<Campo, String> datos = new java.util.EnumMap<>(Map.of(Campo.COLOR, "NEGRO", Campo.MARCA, "HP"));
        String motivo = PropuestaDatos.escribir(datos);
        assertEquals("Marca: HP\nColor: NEGRO", motivo, "en el orden del formulario");
        assertEquals(datos, PropuestaDatos.leer(motivo));
        assertEquals(Map.of(Campo.SERIE, "A:B:C"), PropuestaDatos.leer("Serie: A:B:C\nOtra cosa\nPlacas: X"),
            "los dos puntos de una serie se quedan, y lo que no es un dato se salta");
        assertEquals(Map.of(), PropuestaDatos.leer(null));
    }

    private static Solicitud propuesta(String motivo, String estado, int minuto) {
        return new Solicitud("s" + minuto, Solicitud.TIPO_DATOS, "b-1", "LAPTOP", "CAT/22", "Dirección de Catastro",
            "Ana", null, "Ana", null, motivo, null, estado, null, null, null, null,
            LocalDateTime.of(2026, 12, 17, 10, minuto), null, null, null);
    }

    @Test
    void variasPropuestasDelMismoBien_vaLoUltimoDeCadaDato() {
        var juntas = PropuestaDatos.juntas(List.of(
            propuesta("Marca: HP\nSerie: 8CC1235", Solicitud.ESTADO_PENDIENTE, 30),
            propuesta("Serie: 8CC1234\nColor: GRIS", Solicitud.ESTADO_PENDIENTE, 10),
            propuesta("Color: AZUL", Solicitud.ESTADO_RECHAZADA, 40)));
        assertEquals(Map.of(Campo.MARCA, "HP", Campo.SERIE, "8CC1235", Campo.COLOR, "GRIS"), juntas,
            "la de las 10:30 gana a la de las 10:10, y la rechazada no cuenta");
    }

    /** 1,059 of the 1,595 bienes without serie were furniture, which has none. */
    @Test
    void laSerieSePideALosEquipos_noALosMuebles() {
        Producto chaleco = bien(null, null);
        chaleco.setCategoriaNombre("Equipo de Defensa y Seguridad");
        Producto silla = bien(null, null);
        silla.setCategoriaNombre("Muebles de Oficina y Estantería");
        Producto pizarron = bien(null, null);
        pizarron.setCategoriaNombre("Otro Mobiliario y Equipo Educacional y Recreativo");
        Producto ventilador = bien(null, "SIN SERIE");
        ventilador.setCategoriaNombre("Otros Mobiliarios y Equipos de Administración");
        Producto laptop = bien("HP", "8CC1234");
        laptop.setCategoriaNombre("Equipo de Cómputo y de Tecnologías de la Información");
        assertTrue(PropuestaDatos.faltaSerie(chaleco));
        assertTrue(PropuestaDatos.faltaSerie(ventilador), "«SIN SERIE» es que falta, y un ventilador sí la trae");
        assertFalse(PropuestaDatos.faltaSerie(silla));
        assertFalse(PropuestaDatos.faltaSerie(pizarron));
        assertFalse(PropuestaDatos.faltaSerie(laptop), "ya la tiene");
        assertFalse(PropuestaDatos.faltaSerie(bien(null, null)), "sin categoría no se pide");
    }

    @Test
    void elResumen_diceLoQueTieneYLoQueEscribio() {
        assertEquals("Marca: HP → DELL · Serie: — → 8CC1234",
            PropuestaDatos.resumen(bien("HP", "SIN SERIE"), new java.util.EnumMap<>(Map.of(Campo.SERIE, "8CC1234", Campo.MARCA, "DELL"))));
    }
}
