package com.sibim.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 16-dic-2026: what the áreas wrote in «No es de mi área», against the organigrama. */
class AreaNombradaTest {

    private static final List<String> AREAS = List.of("Archivo Municipal", "Dirección de Catastro", "Dirección de Cultura",
        "Dirección de Gobierno", "Dirección de Obras Públicas", "Dirección de Tecnologías de la Información", "Dirección del Deporte",
        "Instancia Municipal de la Mujer", "Mercado Municipal", "Secretaría de Obras Públicas", "Secretaría de Planeación",
        "Secretaría de Seguridad Pública y Tránsito", "Seguridad Pública — C-2", "Seguridad Pública — Área Operativa",
        "Tesorería Municipal", "Tesorería — Egresos", "SIPINNA");

    @Test
    void loQueEscribieronLasAreas() {
        assertEquals("Dirección del Deporte", AreaNombrada.en("Lo tiene otra área: DEPORTES", AREAS));
        assertEquals("Secretaría de Planeación", AreaNombrada.en("Lo tiene otra área: Planeacion", AREAS));
        assertNull(AreaNombrada.en("No lo encuentro en la oficina", AREAS));
        assertNull(AreaNombrada.en("No esta en la oficina, se dio de baja", AREAS));
        assertNull(AreaNombrada.en("Lo tienen en las oficinas de TICŚ por percance con la lluvia", AREAS));
    }

    @Test
    void suNombreCompleto() {
        assertEquals("Tesorería Municipal", AreaNombrada.en("Lo tiene otra área: Tesorería Municipal", AREAS));
        assertEquals("Seguridad Pública — Área Operativa", AreaNombrada.en("Lo tiene otra área: Seguridad Pública — Área Operativa", AREAS));
        assertEquals("Mercado Municipal", AreaNombrada.en("lo tiene el mercado municipal desde 2024", AREAS));
        assertEquals("SIPINNA", AreaNombrada.en("Lo tiene otra área: sipinna", AREAS));
    }

    @Test
    void siPuedenSerVarias_ninguna() {
        assertNull(AreaNombrada.en("Lo tiene otra área: Obras Públicas", AREAS), "secretaría y dirección");
        assertEquals("Dirección de Obras Públicas", AreaNombrada.en("Lo tiene otra área: dirección de obras", AREAS));
        assertEquals("Secretaría de Obras Públicas", AreaNombrada.en("Lo tiene otra área: la secretaria de obras", AREAS));
        assertNull(AreaNombrada.en("Lo tiene otra área: Seguridad Pública", AREAS));
        assertNull(AreaNombrada.en("Lo tiene otra área: Tesorería", AREAS));
        assertNull(AreaNombrada.en("Lo tiene otra área", AREAS));
        assertNull(AreaNombrada.en(null, AREAS));
    }
}
