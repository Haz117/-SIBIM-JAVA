package com.sibim.service;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.VerticalAlignment;
import com.sibim.model.Producto;

import java.io.File;
import java.util.List;

/** Genera el formato oficial V.6 INVENTARIO DE PARQUE VEHICULAR.
 *  Produce una tarjeta por vehículo (una página) con los datos del bien
 *  y una lista de verificación de componentes para llenar a mano. */
public class ReporteParqueVehicularService extends ReporteService {

    private static final String[] COMPONENTES = {
        "Gato Hidráulico", "Herramientas", "Llanta de Refacción",
        "Espejo Retrovisor Lateral Izquierdo", "Espejo Retrovisor Lateral Derecho",
        "Torreta", "Sirena", "Espejo Retrovisor Interno",
        "Cable pasa Corriente", "Llave de Cruz", "Llantas", "Luces"
    };

    public ReporteParqueVehicularService() { super(); }

    /** A vehicle for the V.6: its clave armonizada is Equipo de Transporte (1.2.4.4),
     *  or it has the vehicle data the heavy machinery of the vehicle list came with —
     *  a motor number, or a vehicle or machinery tipo de bien (the field also takes
     *  "Oficina" for furniture). "Has a marca" took 1,666 bienes on 28-oct-2026
     *  (desks, computers, cameras…) for 124 vehicles, and left out the 10 without one. A motor
     *  has a figure: on 30-nov-2026 four desks and chairs were vehicles for «MUEBLE» typed there. */
    public static boolean esVehiculo(Producto p) {
        String clave = p.getClaveArmonizada();
        if (clave != null && clave.trim().startsWith("1.2.4.4")) return true;
        if (p.getNoMotor() != null && p.getNoMotor().chars().anyMatch(Character::isDigit)) return true;
        String tipo = p.getTipoBien() == null ? "" : java.text.Normalizer
            .normalize(p.getTipoBien().trim(), java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").toUpperCase(java.util.Locale.ROOT);
        return TIPOS_DE_VEHICULO.contains(tipo);
    }

    /** The NO. DE INVENTARIO a vehicle's sheets print: its number in the old inventory (the
     *  one painted on it and in its papers, "SGM-RCE-099"), not the one SIBIM generated
     *  ("RCE/82"), as Patrimonio asked on 12-nov-2026. SIBIM's when it has no old one, and
     *  for any other bien. */
    public static String numeroDeInventario(Producto p) {
        if (p == null) return null;
        if (esVehiculo(p)) {
            String anterior = com.sibim.util.ProductoUtils.inventarioAnterior(p);
            if (anterior != null) return anterior;
        }
        return p.getCodigo();
    }

    /** The tipos de bien the vehicle list uses (28-oct-2026), without accents. */
    private static final java.util.Set<String> TIPOS_DE_VEHICULO = java.util.Set.of(
        "CAMIONETA", "MOTOCICLETA", "CAMION", "AUTO", "AUTOMOVIL", "CUATRIMOTO", "MAQUINARIA");

    /** One card per vehicle, by área and número. */
    public File exportParqueVehicularPdf(List<Producto> vehiculos) throws Exception {
        if (vehiculos.isEmpty()) return null;
        List<Producto> ordenados = ordenadosPorArea(vehiculos);
        java.util.Map<String, String> folios = foliosDeResguardoVigente();
        File file = tempFile("parque_vehicular", ".pdf");
        try (PdfWriter writer = new PdfWriter(file.getAbsolutePath());
             PdfDocument pdfDoc = new PdfDocument(writer);
             Document doc = new Document(pdfDoc, PageSize.A4)) {
            doc.setMargins(32, 36, 32, 36);
            for (int i = 0; i < ordenados.size(); i++) {
                if (i > 0) doc.add(new com.itextpdf.layout.element.AreaBreak());
                addVehicleCard(doc, ordenados.get(i), folios.get(ordenados.get(i).getId()), pdfDoc);
            }
        }
        return numerarPaginas(file);
    }

    private void addVehicleCard(Document doc, Producto p, String folioResguardo, PdfDocument pdfDoc) throws Exception {
        PdfFont bold = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
        PdfFont reg  = PdfFontFactory.createFont(StandardFonts.HELVETICA);
        DeviceRgb muted   = new DeviceRgb(107, 114, 128);
        DeviceRgb labelBg = new DeviceRgb(252, 240, 241);

        // ── Encabezado del formulario ──────────────────────────────────
        Image logoImg = loadHeaderLogo();
        float[] hwCols = logoImg != null ? new float[]{1f, 5f} : new float[]{1f};
        Table headerRow = tabla(hwCols).setMarginBottom(4);
        if (logoImg != null) {
            headerRow.addCell(new Cell()
                .add(logoImg.setAutoScale(true).setMaxHeight(50).setMaxWidth(60)
                    .setHorizontalAlignment(com.itextpdf.layout.properties.HorizontalAlignment.CENTER))
                .setBorder(Border.NO_BORDER).setPadding(4)
                .setVerticalAlignment(VerticalAlignment.MIDDLE));
        }
        Cell titleCell = new Cell()
            .add(new Paragraph("ESTADOS E INFORMACIÓN FINANCIERA")
                .setFont(bold).setFontSize(8f).setFontColor(muted)
                .setTextAlignment(TextAlignment.CENTER).setMarginBottom(2))
            .add(new Paragraph("V.6   INVENTARIO DE PARQUE VEHICULAR")
                .setFont(bold).setFontSize(13f).setFontColor(COLOR_HEADER)
                .setTextAlignment(TextAlignment.CENTER).setMarginBottom(2))
            .add(new Paragraph(orgName())
                .setFont(reg).setFontSize(8f).setFontColor(muted)
                .setTextAlignment(TextAlignment.CENTER))
            .setBorder(Border.NO_BORDER).setPadding(6);
        headerRow.addCell(titleCell);
        doc.add(headerRow);

        // Barra de acento
        doc.add(new Table(new float[]{1f}).useAllAvailableWidth()
            .addCell(new Cell().setHeight(3f)
                .setBackgroundColor(new DeviceRgb(196, 165, 93))
                .setBorder(Border.NO_BORDER)));
        doc.add(spacer(6));

        // ── Tabla de datos del vehículo (4 columnas: etiqueta | valor | etiqueta | valor) ──
        Table dataTable = tabla(1.25f, 1.75f, 1.55f, 1.45f).setMarginBottom(10);

        addVRow(dataTable, "Marca:",               v(p.getMarca()),               "Unidad Administrativa:", v(p.getArea()),                  bold, reg, muted, labelBg);
        addVRow(dataTable, "Tipo:",                v(p.getTipoBien()),             "Factura:",               v(p.getFacturaParaFormato()),          bold, reg, muted, labelBg);
        addVRow(dataTable, "Modelo:",              v(p.getModelo()),               "No. Tarjeta Circulación:", v(p.getNoTarjetaCirculacion()), bold, reg, muted, labelBg);
        addVRow(dataTable, "No. De Serie:",        v(p.getNumeroSerie()),          "No. Póliza de Seguro:", v(p.getNoPolizaSeguro()),          bold, reg, muted, labelBg);
        addVRow(dataTable, "No. De Motor:",        v(p.getNoMotor()),              "Condiciones del Bien:", v(p.getEstadoFisico()),            bold, reg, muted, labelBg);
        addVRow(dataTable, "Color:",               v(p.getColor()),                "No. De Resguardo:",     folioResguardo != null ? folioResguardo : "_______________",                 bold, reg, muted, labelBg);
        addVRow(dataTable, "No. De Inventario:",   v(numeroDeInventario(p)),               "", "",                                                    bold, reg, muted, labelBg);
        addVRow(dataTable, "Clave Armonizada:",    v(p.getClaveArmonizada()),      "", "",                                                    bold, reg, muted, labelBg);
        doc.add(dataTable);

        // ── Fotografía + checklist de componentes (tabla de 2 columnas) ──
        Table bottomSection = tabla(1.4f, 1f);

        // Foto (o área en blanco)
        Cell fotoCell = buildFotoCell(p, reg);
        bottomSection.addCell(fotoCell);

        // Lista de componentes
        Table checkTable = tabla(3f, 1.1f);
        checkTable.addCell(new Cell(1, 2)
            .add(new Paragraph("COMPONENTES DEL VEHÍCULO")
                .setFont(bold).setFontSize(7.5f).setFontColor(ColorConstants.WHITE)
                .setTextAlignment(TextAlignment.CENTER))
            .setBackgroundColor(COLOR_HEADER).setPadding(5)
            .setBorder(Border.NO_BORDER));
        SolidBorder rejilla = new SolidBorder(new DeviceRgb(120, 120, 120), 0.4f);
        checkTable.addCell(new Cell()
            .add(new Paragraph("Componente").setFont(bold).setFontSize(7f).setFontColor(muted).setMargin(0))
            .setBackgroundColor(labelBg).setPadding(3).setBorder(rejilla));
        checkTable.addCell(new Cell()
            .add(new Paragraph("Sí / No").setFont(bold).setFontSize(7f).setFontColor(muted)
                .setTextAlignment(TextAlignment.CENTER).setMargin(0))
            .setBackgroundColor(labelBg).setPadding(3).setBorder(rejilla));

        for (String comp : COMPONENTES) {
            checkTable.addCell(new Cell()
                .add(new Paragraph(comp).setFont(bold).setFontSize(7.5f).setMargin(0))
                .setPadding(4).setBorder(rejilla).setVerticalAlignment(VerticalAlignment.MIDDLE));
            // An empty ruled box to write "sí" or "no" in, as on the printed card.
            checkTable.addCell(new Cell().setPadding(4).setBorder(rejilla));
        }

        bottomSection.addCell(new Cell()
            .add(checkTable).setPadding(0).setPaddingLeft(10).setBorder(Border.NO_BORDER));
        doc.add(bottomSection);

        // ── Firmas ────────────────────────────────────────────────────
        addFirmasBlock(doc,
            new String[]{"ELABORÓ", firmaElabora(), "Director de Recursos Materiales"},
            new String[]{"RECIBIÓ", null, "Resguardante / Titular"},
            new String[]{"VO.BO.", firmaVoBo(), "Secretario General Municipal"});
    }

    private Cell buildFotoCell(Producto p, PdfFont reg) {
        // Also photos kept in Supabase Storage: ImageDataFactory.create(String)
        // only read local paths, so a vehicle photographed on another PC showed
        // the empty placeholder.
        var fotos = FotosPdf.de(p, 1, 1000);
        if (!fotos.isEmpty()) {
            Image img = new Image(fotos.get(0)).scaleToFit(220, 160);
            return new Cell()
                .add(img.setHorizontalAlignment(com.itextpdf.layout.properties.HorizontalAlignment.CENTER))
                .setPadding(6).setMinHeight(170)
                .setBorder(new SolidBorder(BORDER_LIGHT, 0.8f))
                .setVerticalAlignment(VerticalAlignment.MIDDLE);
        }
        return new Cell()
            .add(new Paragraph("\n\n\n\n\n[ FOTOGRAFÍA DEL VEHÍCULO ]")
                .setFont(reg).setFontSize(9f)
                .setFontColor(new DeviceRgb(200, 200, 200))
                .setTextAlignment(TextAlignment.CENTER))
            .setMinHeight(170).setPadding(6)
            .setBorder(new SolidBorder(BORDER_LIGHT, 0.8f))
            .setVerticalAlignment(VerticalAlignment.MIDDLE);
    }

    private void addVRow(Table t,
            String lbl1, String val1, String lbl2, String val2,
            PdfFont bold, PdfFont reg, DeviceRgb muted, DeviceRgb labelBg) {
        SolidBorder rejilla = new SolidBorder(new DeviceRgb(120, 120, 120), 0.4f);
        String[][] pares = {{lbl1, val1}, {lbl2, val2}};
        for (String[] par : pares) {
            boolean vacio = par[0] == null || par[0].isBlank();
            t.addCell(new Cell()
                .add(new Paragraph(vacio ? "" : par[0]).setFont(bold).setFontSize(7.5f).setMargin(0))
                .setBackgroundColor(vacio ? ColorConstants.WHITE : labelBg).setPadding(4)
                .setVerticalAlignment(VerticalAlignment.MIDDLE)
                .setBorder(vacio ? Border.NO_BORDER : rejilla));
            t.addCell(new Cell()
                .add(new Paragraph(par[1] != null ? par[1] : "").setFont(reg).setFontSize(8f).setMargin(0))
                .setPadding(4).setVerticalAlignment(VerticalAlignment.MIDDLE)
                .setBorder(vacio ? Border.NO_BORDER : rejilla));
        }
    }

    private static String v(String s) {
        return (s != null && !s.isBlank()) ? s : "_______________";
    }
}
