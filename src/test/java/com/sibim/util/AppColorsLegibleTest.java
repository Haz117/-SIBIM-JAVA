package com.sibim.util;

import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 18-nov-2026: three category icons in Categorías were 2.15:1 to 2.43:1 on white. */
class AppColorsLegibleTest {

    @Test
    void unColorClaro_seOscureceHasta3a1_conSuTono() {
        for (String claro : new String[]{"#F59E0B", "#06B6D4", "#10B981"}) {
            String legible = AppColors.legibleSobreBlanco(claro);
            assertNotEquals(claro, legible);
            assertTrue(AppColors.contrasteConBlanco(Color.web(legible)) >= 3.3, claro + " → " + legible);
            assertEquals(Color.web(claro).getHue(), Color.web(legible).getHue(), 3, "el mismo tono");
        }
    }

    @Test
    void unColorQueYaSeLee_seQuedaComoEstaba() {
        assertEquals("#4338CA", AppColors.legibleSobreBlanco("#4338CA"));
        assertEquals("#9F2241", AppColors.legibleSobreBlanco("#9F2241"));
        assertEquals("rojo raro", AppColors.legibleSobreBlanco("rojo raro"));
    }

    /** 11-dic-2026: measured on white, «Cómputo» read 3.23:1 on its pill and some icons 2.84:1 in their circle. */
    @Test
    void sobreSuPropioTinte_elTextoLlegaA4_5yElIconoA3() {
        for (String hex : new String[]{"#3B82F6", "#059669", "#0EA070", "#D946EF", "#0592AB", "#CA6F06", "#8B5CF6", "#D76313"}) {
            Color c = Color.web(hex);
            Color pastilla = Color.WHITE.interpolate(c, 0.08), circulo = Color.WHITE.interpolate(c, 0.17);
            String texto = AppColors.legibleSobreTinte(hex, 0.08, AppColors.CONTRASTE_TEXTO);
            String icono = AppColors.legibleSobreTinte(hex, 0.17, AppColors.CONTRASTE_ICONO);
            assertTrue(AppColors.contraste(Color.web(texto), pastilla) >= 4.5, hex + " → " + texto);
            assertTrue(AppColors.contraste(Color.web(icono), circulo) >= 3.0, hex + " → " + icono);
            assertEquals(c.getHue(), Color.web(texto).getHue(), 3, "el mismo tono");
        }
        assertEquals("#691C32", AppColors.legibleSobreTinte("#691C32", 0.08, AppColors.CONTRASTE_TEXTO), "el que ya se lee no cambia");
        assertEquals(21.0, AppColors.contraste(Color.BLACK, Color.WHITE), 0.01);
    }
}
