package com.sibim.service;

import com.sibim.service.AvanceAreasService.Avance;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 14-dic-2026: the reminder for the áreas, which were 52 of 58 without entering. */
class MensajeAvanceTest {

    private static final LocalTime TARDE = LocalTime.of(13, 0);
    private static final LocalDateTime AYER = LocalDateTime.now().minusDays(1);

    @Test
    void laQueNoHaEntrado_leDiceSuUsuarioYDondeDarClic_peroNoLaContrasena() {
        String m = MensajeAvance.para(new Avance("Dirección de Catastro", null, 56, 0, 0, 54, 0, true), "catastro", TARDE);
        assertTrue(m.startsWith("Buenas tardes."), m);
        assertTrue(m.contains("*Dirección de Catastro* tiene 56 bienes en SIBIM"), m);
        assertTrue(m.contains("entren con el usuario *catastro*"), m);
        assertTrue(m.contains("*Revisar mis bienes*"), m);
        assertTrue(m.contains("La contraseña viene en la hoja de su cuenta"), m);
        assertTrue(MensajeAvance.para(new Avance("X", null, 1, 0, 0, 0, 0, true), null, TARDE).contains("usuario *de su área*"));
    }

    @Test
    void laQueYaEntro_leDiceCuantosLeFaltan() {
        assertTrue(MensajeAvance.para(new Avance("Dirección Jurídica", AYER, 34, 0, 0, 34, 0, true), "juridica", TARDE)
            .contains("Ahora falta revisar sus 34 bienes."));
        assertTrue(MensajeAvance.para(new Avance("Dirección Jurídica", AYER, 34, 30, 0, 34, 0, true), "juridica", TARDE)
            .contains("Lleva 30 bienes revisados de 34 y faltan 4."));
        assertTrue(MensajeAvance.para(new Avance("Dirección Jurídica", AYER, 34, 33, 0, 34, 0, true), "juridica", TARDE)
            .contains("y falta 1."));
        String etiquetas = MensajeAvance.para(new Avance("Dirección Jurídica", AYER, 34, 34, 0, 34, 33, true), "juridica", TARDE);
        assertTrue(etiquetas.contains("Solo falta 1 etiqueta por confirmar") && etiquetas.contains("*Ya la tiene*"), etiquetas);
    }

    @Test
    void aVarias_cadaUnaEnSuPaso_sinLasQueNoTienenNadaQueHacer() {
        List<Avance> areas = List.of(
            new Avance("Catastro", null, 56, 0, 0, 0, 0, true),
            new Avance("Sin cuenta", null, 9, 0, 0, 0, 0, false),
            new Avance("Sin bienes", null, 0, 0, 0, 0, 0, true),
            new Avance("Jurídica", AYER, 34, 3, 0, 34, 0, true),
            new Avance("Archivo", AYER, 5, 5, 0, 5, 2, true),
            new Avance("DIF", AYER, 5, 5, 0, 5, 5, true));
        String m = MensajeAvance.paraVarias(areas, LocalTime.of(9, 0));
        assertTrue(m.startsWith("Buenos días."), m);
        assertTrue(m.contains("*Todavía no entran (1)*\n• Catastro: 56 bienes"), m);
        assertTrue(m.contains("*Ya entraron y les falta revisar (1)*\n• Jurídica: 3 de 34"), m);
        assertTrue(m.contains("*Ya revisaron y les faltan etiquetas (1)*\n• Archivo: 2 de 5"), m);
        for (String no : List.of("Sin cuenta", "Sin bienes", "DIF")) assertFalse(m.contains(no), no);
        assertEquals("", MensajeAvance.paraVarias(List.of(areas.get(5)), TARDE));
    }

    @Test
    void saludo_segunLaHora() {
        assertEquals("Buenos días.", MensajeAvance.saludo(LocalTime.of(11, 59)));
        assertEquals("Buenas tardes.", MensajeAvance.saludo(LocalTime.NOON));
        assertEquals("Buenas noches.", MensajeAvance.saludo(LocalTime.of(19, 0)));
    }

    /** 14-dic-2026: 63 bienes of 17 áreas waited to be confirmed, some since October. */
    @Test void leRecuerdaLoQueNoHaConfirmado() {
        Avance a = new Avance("Contraloría Municipal", null, 20, 0, 0, 0, 0, true);
        String m = MensajeAvance.para(a, "contraloria", TARDE, 12);
        assertTrue(m.endsWith("También les pasamos 12 bienes que no han confirmado: en Inicio, den clic en *12 bienes por recibir* y confirmen los que ya tengan."), m);
        assertTrue(MensajeAvance.para(a, "contraloria", TARDE, 1).contains("*1 bien por recibir* y confirmen cuando ya lo tengan."));
        assertFalse(MensajeAvance.para(a, "contraloria", TARDE).contains("por recibir"));
    }
}
