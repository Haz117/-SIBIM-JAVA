package com.sibim.service;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.pdmodel.interactive.form.*;

import java.io.ByteArrayOutputStream;
import java.util.List;

/** A small form with fields, like the ones of a trámite, made with PDFBox for the tests:
 *  «Descripcion del bien», «No_Serie», «Marca», «Estado del bien» (a list), «Funciona» (a casilla),
 *  «Fecha» and «Firma del solicitante» (a signature), top to bottom. */
public final class FormularioDePrueba {

    private FormularioDePrueba() {}

    public static byte[] crear() throws Exception {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font helv = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 14);
                cs.newLineAtOffset(50, 800);
                cs.showText("SOLICITUD DE TRAMITE DE PRUEBA");
                cs.endText();
            }
            PDAcroForm form = new PDAcroForm(doc);
            doc.getDocumentCatalog().setAcroForm(form);
            PDResources dr = new PDResources();
            dr.put(COSName.getPDFName("Helv"), helv);
            form.setDefaultResources(dr);
            form.setDefaultAppearance("/Helv 10 Tf 0 g");

            texto(form, page, "Descripcion del bien", null, 740);
            texto(form, page, "No_Serie", null, 700);
            texto(form, page, "Text3", "Marca del equipo", 660);

            PDComboBox estado = new PDComboBox(form);
            estado.setPartialName("Estado del bien");
            estado.setDefaultAppearance("/Helv 10 Tf 0 g");
            estado.setOptions(List.of("Bueno", "Regular", "Malo"));
            colocar(form, page, estado, 620);

            PDCheckBox funciona = new PDCheckBox(form);
            funciona.setPartialName("Funciona");
            PDAnnotationWidget w = colocar(form, page, funciona, 580);
            COSDictionary normal = new COSDictionary();
            normal.setItem(COSName.getPDFName("Si"), caja(doc));
            normal.setItem(COSName.Off, caja(doc));
            PDAppearanceDictionary ap = new PDAppearanceDictionary();
            ap.getCOSObject().setItem(COSName.N, normal);
            w.setAppearance(ap);
            w.getCOSObject().setItem(COSName.AS, COSName.Off);

            texto(form, page, "Fecha", null, 540);
            PDSignatureField firma = new PDSignatureField(form);
            firma.setPartialName("Firma del solicitante");
            colocar(form, page, firma, 480);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static void texto(PDAcroForm form, PDPage page, String nombre, String tooltip, float y) throws Exception {
        PDTextField t = new PDTextField(form);
        t.setPartialName(nombre);
        if (tooltip != null) t.setAlternateFieldName(tooltip);
        t.setDefaultAppearance("/Helv 10 Tf 0 g");
        colocar(form, page, t, y);
    }

    private static PDAnnotationWidget colocar(PDAcroForm form, PDPage page, PDTerminalField f, float y) throws Exception {
        form.getFields().add(f);
        PDAnnotationWidget w = f.getWidgets().get(0);
        w.setRectangle(new PDRectangle(150, y, 300, 20));
        w.setPage(page);
        page.getAnnotations().add(w);
        return w;
    }

    private static COSDictionary caja(PDDocument doc) {
        PDAppearanceStream s = new PDAppearanceStream(doc);
        s.setBBox(new PDRectangle(20, 20));
        return s.getCOSObject();
    }
}
