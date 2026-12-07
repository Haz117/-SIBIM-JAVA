package com.sibim.util;

import javafx.print.PageRange;
import javafx.print.PrintColor;
import javafx.print.PrintSides;
import org.junit.jupiter.api.Test;

import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.Chromaticity;
import javax.print.attribute.standard.Copies;
import javax.print.attribute.standard.PageRanges;
import javax.print.attribute.standard.SheetCollate;
import javax.print.attribute.standard.Sides;

import static org.junit.jupiter.api.Assertions.*;

/** What the person chose in Windows' print window reaches the printer as chosen. */
class ImprimirPdfTest {

    @Test
    void dosCopiasAmbosLadosYSoloLasHojas2a3() {
        var p = new ImprimirPdf.Pedido("HP LaserJet", 2, true, new int[][]{{2, 3}}, PrintSides.DUPLEX, PrintColor.MONOCHROME);
        PrintRequestAttributeSet a = ImprimirPdf.atributos(p, "Resguardo");
        assertEquals(2, ((Copies) a.get(Copies.class)).getValue());
        assertEquals(SheetCollate.COLLATED, a.get(SheetCollate.class));
        assertEquals(Sides.TWO_SIDED_LONG_EDGE, a.get(Sides.class));
        assertEquals(Chromaticity.MONOCHROME, a.get(Chromaticity.class));
        assertArrayEquals(new int[][]{{2, 3}}, ((PageRanges) a.get(PageRanges.class)).getMembers());
    }

    @Test
    void sinRangos_vanTodasLasHojas() {
        var p = new ImprimirPdf.Pedido(null, 0, false, null, null, null);
        PrintRequestAttributeSet a = ImprimirPdf.atributos(p, null);
        assertEquals(1, ((Copies) a.get(Copies.class)).getValue(), "al menos una copia");
        assertNull(a.get(PageRanges.class));
        assertNull(a.get(Sides.class));
    }

    /** «1 to the last» is the same as all of them: then no range is sent at all. */
    @Test
    void rangos_deLaVentana() {
        assertNull(ImprimirPdf.rangos(null, 3));
        assertNull(ImprimirPdf.rangos(new PageRange[]{new PageRange(1, 3)}, 3));
        assertArrayEquals(new int[][]{{2, 3}}, ImprimirPdf.rangos(new PageRange[]{new PageRange(2, 3)}, 3));
        assertArrayEquals(new int[][]{{1, 1}, {3, 3}},
            ImprimirPdf.rangos(new PageRange[]{new PageRange(1, 1), new PageRange(3, 3)}, 3));
    }

    /** The paper chosen in the window reaches the printer: carta, oficio, A4. */
    @Test
    void elPapelElegido() {
        assertEquals(javax.print.attribute.standard.MediaSizeName.NA_LETTER, ImprimirPdf.papel(612, 792));
        assertEquals(javax.print.attribute.standard.MediaSizeName.NA_LETTER, ImprimirPdf.papel(792, 612), "acostada, la misma hoja");
        assertEquals(javax.print.attribute.standard.MediaSizeName.NA_LEGAL, ImprimirPdf.papel(612, 1008));
        assertEquals(javax.print.attribute.standard.MediaSizeName.ISO_A4, ImprimirPdf.papel(595.3, 841.9));
        assertNull(ImprimirPdf.papel(0, 0));
        var p = new ImprimirPdf.Pedido("Epson", 1, true, null, null, null, 612, 792);
        assertEquals(javax.print.attribute.standard.MediaSizeName.NA_LETTER,
            ImprimirPdf.atributos(p, "x").get(javax.print.attribute.standard.Media.class));
    }

    /** A landscape sheet (Anexo V.4, tablas anchas) is printed turned, not shrunk to a strip. */
    @Test
    void lasHojasAcostadas_seImprimenAcostadas() throws Exception {
        java.io.File f = PdfDePrueba.hacer("sibim_anexo_", 2, true);
        try (var doc = org.apache.pdfbox.Loader.loadPDF(f)) {
            assertFalse(ImprimirPdf.Hojas.apaisada(doc.getPage(0)));
            assertTrue(ImprimirPdf.Hojas.apaisada(doc.getPage(1)));
        }
    }

    @Test
    void loQueDiceAlMandarlo() {
        assertEquals("Se mandó a imprimir a HP LaserJet: 2 copias.",
            ImprimirPdf.enPalabras(new ImprimirPdf.Pedido("HP LaserJet", 2, true, null, null, null)));
        assertEquals("Se mandó a imprimir a Epson.",
            ImprimirPdf.enPalabras(new ImprimirPdf.Pedido("Epson", 1, true, null, null, null)));
    }
}
