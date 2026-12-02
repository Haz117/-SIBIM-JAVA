package com.sibim.service;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageData;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.HorizontalAlignment;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * The look of the resguardo (and the resguardo con fotografías, which Patrimonio liked, 2-dic-2026)
 * for the documents SIBIM made on its own — comprobante de préstamo, comodato, cambio de
 * resguardante, conteo físico: the logo beside the guinda band with the title, the folio with its
 * QR, the data as label and value, the bienes with a guinda header (and their photograph), and the
 * firmas kept together under a line. The official formats keep their own.
 */
final class DocumentoPdf implements AutoCloseable {

    static final DeviceRgb GUINDA = new DeviceRgb(162, 35, 45);
    static final DeviceRgb SUAVE = new DeviceRgb(241, 245, 249);
    static final DeviceRgb TENUE = new DeviceRgb(100, 116, 139);
    static final DeviceRgb OSCURO = new DeviceRgb(15, 23, 42);
    static final DeviceRgb LINEA = new DeviceRgb(226, 232, 240);
    static final DeviceRgb AMBAR = new DeviceRgb(146, 64, 14);
    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    final Document doc;
    final PdfFont bold, reg;
    final String municipio;
    private final PdfDocument pdf;

    DocumentoPdf(File file, String org) throws IOException {
        this.municipio = org;
        pdf = new PdfDocument(new PdfWriter(file.getAbsolutePath()));
        doc = new Document(pdf, PageSize.A4);
        doc.setMargins(36, 36, 36, 36);
        bold = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
        reg = PdfFontFactory.createFont(StandardFonts.HELVETICA);
    }

    /** The logo and the guinda band: «RESGUARDO DE BIENES» over the name of the municipio.
     *  @param subtitulo a third line in white («CON FOTOGRAFÍAS»), or null
     *  @param color the band, guinda; amber for one overdue */
    void encabezado(Image logo, String titulo, String subtitulo, DeviceRgb color) {
        encabezado(doc, bold, reg, logo, titulo, subtitulo, color, municipio);
    }

    /** The same, on a document made elsewhere (the cambio de resguardante, the conteo). */
    static void encabezado(Document doc, PdfFont bold, PdfFont reg, Image logo, String titulo, String subtitulo,
                           DeviceRgb color, String org) {
        Table t = logo != null ? new Table(new float[]{1f, 4f}).useAllAvailableWidth() : new Table(1).useAllAvailableWidth();
        if (logo != null)
            t.addCell(new Cell().add(logo).setBackgroundColor(ColorConstants.WHITE).setPadding(6).setBorder(null)
                .setVerticalAlignment(VerticalAlignment.MIDDLE));
        Cell banda = new Cell()
            .add(new Paragraph(titulo).setFont(bold).setFontSize(16).setFontColor(ColorConstants.WHITE)
                .setTextAlignment(TextAlignment.CENTER))
            .add(new Paragraph(org).setFont(reg).setFontSize(9).setFontColor(new DeviceRgb(240, 195, 195))
                .setTextAlignment(TextAlignment.CENTER))
            .setBackgroundColor(color != null ? color : GUINDA).setPadding(14).setBorder(null);
        if (subtitulo != null)
            banda.add(new Paragraph(subtitulo).setFont(bold).setFontSize(9).setFontColor(ColorConstants.WHITE)
                .setTextAlignment(TextAlignment.CENTER).setMarginTop(2));
        t.addCell(banda);
        doc.add(t);
    }

    /** «Folio:», «Fecha:», «Estado:» on the left and the QR of the folio on the right. */
    void folio(String folio, LocalDate fecha, String estado, DeviceRgb colorEstado) {
        folio(doc, bold, reg, folio, fecha, estado, colorEstado);
    }

    static void folio(Document doc, PdfFont bold, PdfFont reg, String folio, LocalDate fecha, String estado, DeviceRgb colorEstado) {
        Table t = new Table(UnitValue.createPercentArray(new float[]{3, 1})).useAllAvailableWidth().setMarginTop(8).setMarginBottom(4);
        Cell izq = new Cell().setBorder(null).setVerticalAlignment(VerticalAlignment.MIDDLE);
        izq.add(par(bold, reg, "Folio: ", folio, null));
        izq.add(par(bold, reg, "Fecha: ", (fecha != null ? fecha : LocalDate.now()).format(FECHA), null));
        if (estado != null) izq.add(par(bold, reg, "Estado: ", estado, colorEstado));
        Cell der = new Cell().setBorder(null).setHorizontalAlignment(HorizontalAlignment.RIGHT);
        byte[] qr = com.sibim.util.QrUtils.toPngBytes(folio, 90);
        if (qr != null) der.add(new Image(ImageDataFactory.create(qr)).setWidth(60).setHeight(60)
            .setHorizontalAlignment(HorizontalAlignment.RIGHT));
        t.addCell(izq);
        t.addCell(der);
        doc.add(t);
    }

    private static Paragraph par(PdfFont bold, PdfFont reg, String etiqueta, String valor, DeviceRgb color) {
        Text v = new Text(valor != null ? valor : "—").setFont(color != null ? bold : reg);
        if (color != null) v.setFontColor(color);
        return new Paragraph().add(new Text(etiqueta).setFont(bold)).add(v).setFontSize(9).setFontColor(TENUE).setMargin(0);
    }

    /** Label and value, two columns, as «Resguardante:  JOSE …». Rows with no value are left out. */
    void datos(String[]... filas) {
        Table t = new Table(UnitValue.createPercentArray(new float[]{1, 2})).useAllAvailableWidth().setMarginTop(10);
        for (String[] f : filas) {
            if (f[1] == null || f[1].isBlank()) continue;
            t.addCell(new Cell().add(new Paragraph(f[0]).setFont(bold).setFontSize(9)).setBorder(null).setPaddingBottom(4));
            t.addCell(new Cell().add(new Paragraph(f[1]).setFont(reg).setFontSize(9)).setBorder(null).setPaddingBottom(4));
        }
        doc.add(t);
    }

    void titulo(String texto) {
        doc.add(new Paragraph(texto).setFont(bold).setFontSize(9).setFontColor(OSCURO).setMarginTop(14).setMarginBottom(4));
    }

    Table tabla(String[] encabezados, float[] anchos) {
        // As proportions of the page (as point widths a long column ended up narrow and «RSG-2026-000213» broke).
        Table t = new Table(UnitValue.createPercentArray(anchos)).useAllAvailableWidth();
        for (String h : encabezados)
            t.addHeaderCell(new Cell().add(new Paragraph(h).setFont(bold).setFontSize(8).setFontColor(ColorConstants.WHITE))
                .setBackgroundColor(GUINDA).setPadding(5).setBorder(null));
        return t;
    }

    Cell celda(String texto, boolean alterna) {
        Cell c = new Cell().add(new Paragraph(texto != null ? texto : "—").setFont(reg).setFontSize(8)).setPadding(4)
            .setBorderTop(new SolidBorder(LINEA, 0.3f)).setBorderBottom(null).setBorderLeft(null).setBorderRight(null)
            .setVerticalAlignment(VerticalAlignment.MIDDLE);
        if (alterna) c.setBackgroundColor(SUAVE);
        return c;
    }

    /** The photograph of a bien in its renglón, or «Sin fotografía registrada». */
    Cell foto(ImageData img, boolean alterna) {
        Cell c = new Cell().setPadding(4).setHeight(104).setKeepTogether(true).setVerticalAlignment(VerticalAlignment.MIDDLE)
            .setBorderTop(new SolidBorder(LINEA, 0.3f)).setBorderBottom(null).setBorderLeft(null).setBorderRight(null);
        if (alterna) c.setBackgroundColor(SUAVE);
        if (img != null) c.add(new Image(img).scaleToFit(122, 96).setHorizontalAlignment(HorizontalAlignment.CENTER));
        else c.add(new Paragraph("Sin fotografía registrada").setFont(reg).setFontSize(7).setFontColor(TENUE)
            .setTextAlignment(TextAlignment.CENTER));
        return c;
    }

    /** A paragraph in small grey (the observaciones, what the document means). */
    void nota(String texto) {
        doc.add(new Paragraph(texto).setFont(reg).setFontSize(8).setFontColor(TENUE).setMarginTop(8)
            .setTextAlignment(TextAlignment.JUSTIFIED));
    }

    /** An amber box: what is overdue. */
    void aviso(String texto) {
        doc.add(new Paragraph(texto).setFont(bold).setFontSize(8).setFontColor(AMBAR)
            .setBackgroundColor(new DeviceRgb(254, 243, 199)).setPadding(8).setMarginTop(10));
    }

    /** The firmas in one row, kept together: each {rol, nombre, cargo}; with no name it says «Nombre y firma». */
    void firmas(String[]... quienes) {
        float[] anchos = new float[quienes.length * 2 - 1];
        for (int i = 0; i < anchos.length; i++) anchos[i] = i % 2 == 0 ? 1f : 0.22f;
        Table t = new Table(UnitValue.createPercentArray(anchos)).useAllAvailableWidth().setMarginTop(24).setKeepTogether(true);
        for (int i = 0; i < quienes.length; i++) {
            if (i > 0) t.addCell(new Cell().setBorder(null));
            String[] q = quienes[i];
            boolean conNombre = q[1] != null && !q[1].isBlank();
            t.addCell(new Cell().setBorder(null)
                .add(new Paragraph(q[0]).setFont(bold).setFontSize(8).setTextAlignment(TextAlignment.CENTER).setMargin(0))
                .add(new Paragraph("\n\n").setBorderBottom(new SolidBorder(OSCURO, 1)))
                .add(new Paragraph(conNombre ? q[1].trim() : "Nombre y firma").setFont(conNombre ? bold : reg)
                    .setFontSize(conNombre ? 8 : 7).setFontColor(conNombre ? OSCURO : TENUE)
                    .setTextAlignment(TextAlignment.CENTER).setMarginTop(4).setMarginBottom(0))
                .add(new Paragraph(q[2] != null ? q[2] : "").setFont(reg).setFontSize(7).setFontColor(TENUE)
                    .setTextAlignment(TextAlignment.CENTER).setMargin(0)));
        }
        doc.add(t);
    }

    void pie() {
        doc.add(new Paragraph("Generado por SIBIM · " + municipio + " · " + LocalDate.now().format(FECHA))
            .setFont(reg).setFontSize(7).setFontColor(TENUE).setTextAlignment(TextAlignment.CENTER).setMarginTop(12));
    }

    /** The main photograph of each bien by id (empty when none, or when they can't be read). */
    static Map<String, ImageData> fotos(List<String> productoIds) {
        try {
            java.util.Set<String> ids = new java.util.HashSet<>(productoIds);
            List<com.sibim.model.Producto> bienes = new ProductoService().getAll().stream().filter(p -> ids.contains(p.getId())).toList();
            return FotosPdf.principales(bienes, 600);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(DocumentoPdf.class).warn("Sin fotos para el documento: {}", e.getMessage());
            return Map.of();
        }
    }

    @Override public void close() {
        doc.close();
    }
}
