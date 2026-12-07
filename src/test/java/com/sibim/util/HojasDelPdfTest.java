package com.sibim.util;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

/** The sheet drawn small in the «PDF generado» window: PDFBox reads what iText wrote. */
class HojasDelPdfTest {

    @Test
    void cuentaLasHojasYLasDibujaDelAnchoPedido() throws Exception {
        File f = PdfDePrueba.hacer("sibim_resguardo_", 3, true);
        try (HojasDelPdf h = HojasDelPdf.abrir(f)) {
            assertEquals(3, h.hojas());
            assertEquals(11.0 / 8.5, h.proporcion(0), 0.01, "carta, de pie");
            assertEquals(8.5 / 11.0, h.proporcion(2), 0.01, "la última, apaisada");
            BufferedImage img = h.hoja(0, 225);
            assertEquals(225, img.getWidth(), 1);
            assertEquals(Math.round(225 * 11.0 / 8.5), img.getHeight(), 2);
            assertTrue(hayTinta(img), "la hoja trae su texto dibujado, no sale en blanco");
        }
    }

    @Test
    void unArchivoQueNoEsPdf_avisaConUnError() throws Exception {
        File f = File.createTempFile("sibim_roto_", ".pdf");
        f.deleteOnExit();
        java.nio.file.Files.writeString(f.toPath(), "esto no es un PDF");
        assertThrows(java.io.IOException.class, () -> HojasDelPdf.abrir(f));
    }

    private static boolean hayTinta(BufferedImage img) {
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++) {
                int c = img.getRGB(x, y);
                if (((c >> 16) & 0xFF) < 128 && ((c >> 8) & 0xFF) < 128 && (c & 0xFF) < 128) return true;
            }
        return false;
    }
}
