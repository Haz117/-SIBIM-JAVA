package com.sibim.util;

import com.sibim.util.HojaDeEtiquetas.Tipo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 15-dic-2026: «se desperdicia mucho espacio». The sheet that was left with free places is offered
 *  for the next labels of its kind, on this PC. */
class HojaDeEtiquetasTest {

    private static final String NODO = "sibim/test/etiquetas-" + java.util.UUID.randomUUID();

    @BeforeEach
    void aparte() { System.setProperty(HojaDeEtiquetas.PREFS_NODE_PROPERTY, NODO); }

    @AfterEach
    void salir() throws Exception {
        System.clearProperty(HojaDeEtiquetas.PREFS_NODE_PROPERTY);
        java.util.prefs.Preferences.userRoot().node(NODO).removeNode();
    }

    @Test
    void sinNadaImpreso_hojaNueva() {
        assertEquals(0, HojaDeEtiquetas.libreDesde(Tipo.OFICIAL));
        assertEquals(0, HojaDeEtiquetas.libreDesde(Tipo.QR));
    }

    @Test
    void recuerdaDondeSeQuedo_cadaTipoConSuHoja() {
        HojaDeEtiquetas.recordar(Tipo.OFICIAL, 0, 5);
        assertEquals(5, HojaDeEtiquetas.libreDesde(Tipo.OFICIAL), "cinco de doce: libres del sexto lugar");
        assertEquals(0, HojaDeEtiquetas.libreDesde(Tipo.QR), "la hoja de QR es otra");
        HojaDeEtiquetas.recordar(Tipo.OFICIAL, 5, 3);
        assertEquals(8, HojaDeEtiquetas.libreDesde(Tipo.OFICIAL));
        HojaDeEtiquetas.recordar(Tipo.OFICIAL, 8, 4);
        assertEquals(0, HojaDeEtiquetas.libreDesde(Tipo.OFICIAL), "se llenó: la próxima, en hoja nueva");
        HojaDeEtiquetas.recordar(Tipo.QR, 0, 47);
        assertEquals(7, HojaDeEtiquetas.libreDesde(Tipo.QR), "dos hojas llenas y siete de la tercera");
    }

    @Test
    void cuantasVanEnEsaHoja_yCuantasHojas() {
        assertEquals(3, HojaDeEtiquetas.enEsaHoja(Tipo.OFICIAL, 9, 8));
        assertEquals(2, HojaDeEtiquetas.enEsaHoja(Tipo.OFICIAL, 9, 2));
        assertEquals(2, HojaDeEtiquetas.hojas(Tipo.OFICIAL, 9, 8), "3 en esa y 5 en una nueva");
        assertEquals(1, HojaDeEtiquetas.hojas(Tipo.QR, 0, 20));
        assertEquals(2, HojaDeEtiquetas.hojas(Tipo.QR, 0, 21));
        assertEquals(0, HojaDeEtiquetas.hojas(Tipo.QR, 0, 0));
    }

    @Test
    void masDeLasQueCabenEnUnPdf_cuentaSoloLasImpresas() {
        // The PDF takes 300 official labels at most: the 301st is not printed and does not move the sheet.
        assertEquals(HojaDeEtiquetas.siguiente(Tipo.OFICIAL, 0, Tipo.OFICIAL.maximo),
            HojaDeEtiquetas.siguiente(Tipo.OFICIAL, 0, Tipo.OFICIAL.maximo + 7));
    }
}
