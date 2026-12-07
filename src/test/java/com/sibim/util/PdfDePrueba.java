package com.sibim.util;

import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Paragraph;

import java.io.File;

/** A PDF like the ones SIBIM makes (iText, carta), with as many sheets as asked. */
final class PdfDePrueba {

    private PdfDePrueba() {}

    /** {@code hojas} sheets; the last one landscape if {@code ultimaApaisada}. */
    static File hacer(String prefijo, int hojas, boolean ultimaApaisada) throws Exception {
        File f = File.createTempFile(prefijo, ".pdf");
        f.deleteOnExit();
        try (PdfDocument pdf = new PdfDocument(new PdfWriter(f.getAbsolutePath()));
             Document doc = new Document(pdf, PageSize.LETTER)) {
            for (int i = 0; i < hojas; i++) {
                if (i > 0) doc.add(new AreaBreak(i == hojas - 1 && ultimaApaisada ? PageSize.LETTER.rotate() : PageSize.LETTER));
                doc.add(new Paragraph("RESGUARDO DE BIENES MUEBLES — hoja " + (i + 1)));
            }
        }
        return f;
    }
}
