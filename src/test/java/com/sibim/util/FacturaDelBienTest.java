package com.sibim.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** 9-dic-2026: «un apartado para agregar la factura en formato PDF en los bienes». */
class FacturaDelBienTest {

    @TempDir Path tmp;

    @Test
    void sabeCuandoEsUnPdf_rutaOUrl() {
        assertTrue(FacturaDelBien.esPdf("C:\\Facturas\\A 667.PDF"));
        assertTrue(FacturaDelBien.esPdf("https://x.supabase.co/storage/v1/object/public/sibim-fotos/p1_factura_ab.pdf"));
        assertTrue(FacturaDelBien.esPdf("https://x.supabase.co/storage/v1/object/public/sibim-fotos/p1_factura_ab.pdf?v=2"));
        assertFalse(FacturaDelBien.esPdf("https://x.supabase.co/storage/v1/object/public/sibim-fotos/p1_factura_ab.jpg"));
        assertFalse(FacturaDelBien.esPdf("C:\\fotos\\factura.jpg"));
        assertFalse(FacturaDelBien.esPdf(""));
        assertFalse(FacturaDelBien.esPdf(null));
    }

    @Test
    void unPdfDeVerdad_sirve_yUnoQueSoloSeLlamaAsiNo() throws Exception {
        File bueno = PdfDePrueba.hacer("factura_", 1, false);
        assertNull(FacturaDelBien.problema(bueno));
        assertTrue(FacturaDelBien.pareceUnPdf(bueno));

        File falso = Files.writeString(tmp.resolve("factura.pdf"), "esto no es un PDF").toFile();
        assertEquals("El archivo dice .pdf pero no es un PDF.", FacturaDelBien.problema(falso));
        assertEquals("El archivo ya no está.", FacturaDelBien.problema(tmp.resolve("no-existe.pdf").toFile()));
        // A photo of the factura is checked by its own limit, not here.
        assertNull(FacturaDelBien.problema(Files.writeString(tmp.resolve("factura.jpg"), "jpg").toFile()));
    }

    @Test
    void enEstaPc_unaRutaEsElMismoArchivo() throws Exception {
        File f = PdfDePrueba.hacer("factura_", 1, false);
        assertEquals(f, FacturaDelBien.enEstaPc(f.getAbsolutePath()));
    }

    @Test
    void laMiniaturaEsSuPrimeraHoja_delAnchoPedido() throws Exception {
        File f = PdfDePrueba.hacer("factura_", 2, false);
        try (HojasDelPdf h = HojasDelPdf.abrir(f)) {
            assertEquals(300, h.hoja(0, 300).getWidth(), 1);
        }
    }
}
