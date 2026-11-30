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
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.HorizontalAlignment;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.model.Usuario;
import com.sibim.session.SessionManager;

import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class ReporteResguardoService extends ReporteService {

    private static final DeviceRgb PURPLE        = new DeviceRgb(162, 35, 45);  // guinda Pantone 1805 C
    private static final DeviceRgb PURPLE_DARK   = new DeviceRgb(120, 25, 33); // guinda oscuro
    private static final DeviceRgb GRAY_100      = new DeviceRgb(243, 244, 246);
    private static final DeviceRgb GRAY_300      = new DeviceRgb(209, 213, 219);
    private static final DeviceRgb GRAY_500      = new DeviceRgb(107, 114, 128);
    private static final DeviceRgb GRAY_700      = new DeviceRgb(55,  65,  81);
    private static final DeviceRgb AMBER_200     = new DeviceRgb(253, 230, 138);
    private static final DeviceRgb AMBER_800     = new DeviceRgb(146, 64,  14);
    private static final DeviceRgb GREEN_100     = new DeviceRgb(220, 252, 231);
    private static final DeviceRgb GREEN_800     = new DeviceRgb(22,  101, 52);
    private static final DeviceRgb ROW_ALT       = new DeviceRgb(249, 250, 251);
    private static final DeviceRgb GOLD         = new DeviceRgb(196, 165, 93);
    private static final DeviceRgb GUINDA_LIGHT = new DeviceRgb(252, 240, 241);

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public ReporteResguardoService() { super(); }

    /** Export rápido desde selección masiva de productos. */
    public File exportarResguardoPdf(String resguardante, String area, List<Producto> bienes) throws Exception {
        Resguardo r = new Resguardo();
        // Its own series: printed without registering a resguardo, it used to take the
        // next RSG folio, and the next registered resguardo skipped that número.
        r.setNumero(generateFolio("RSP"));
        r.setResguardanteNombre(resguardante != null ? resguardante : "—");
        r.setResguardanteCargo("");
        r.setResguardanteArea(area != null ? area : "—");
        r.setEstado("PENDIENTE");
        r.setCreadoEn(LocalDateTime.now());

        Usuario u = SessionManager.getCurrentUser();
        r.setCreadoPorNombre(u != null ? u.getNombre() : "");

        List<ResguardoItem> items = new ArrayList<>();
        for (Producto p : bienes) {
            ResguardoItem it = new ResguardoItem();
            it.setProductoNombre(p.getNombre());
            it.setProductoCodigo(p.getCodigo());
            it.setDescripcion(SituacionVehiculos.sinPapeles(p.getDescripcion()));
            it.setNumeroSerie(p.getNumeroSerie());
            it.setArea(p.getArea() != null ? p.getArea() : area);
            it.setCantidad(p.getStockActual());
            it.setValorUnitario(p.getPrecioCompra());
            items.add(it);
        }
        r.setItems(items);

        return generarPdf(r, bienes, false);
    }

    /** Export formal desde entidad Resguardo completa. */
    public File exportarResguardoPdf(Resguardo r) throws Exception {
        return generarPdf(r, null, false);
    }

    /** Resguardo general del área: every active bien of {@code area}, signed by its
     *  titular, with the person each bien is individually assigned to — what the
     *  municipio's books keep as the GENERAL sheet next to the individual ones.
     *  Printed from the current inventory, never saved: it doesn't hold the bienes
     *  (each still belongs to its individual resguardo) nor add any row, so the
     *  inventory can't count a bien twice the way the reloaded Excel did. Its own
     *  folio series (RGA) leaves the numbering of the registered resguardos alone. */
    public File exportarResguardoGeneralArea(String area, String titular, String cargo,
                                             List<Producto> bienes) throws Exception {
        Resguardo r = new Resguardo();
        r.setNumero(generateFolio("RGA"));
        r.setResguardanteNombre(titular);
        r.setResguardanteCargo(cargo);
        r.setResguardanteArea(area);
        r.setEstado(Resguardo.ESTADO_ACTIVO);
        r.setCreadoEn(LocalDateTime.now());
        Usuario u = SessionManager.getCurrentUser();
        r.setCreadoPorNombre(u != null ? u.getNombre() : "");
        List<ResguardoItem> items = new ArrayList<>();
        for (Producto p : bienes) {
            ResguardoItem it = new ResguardoItem();
            it.setProductoNombre(p.getNombre());
            it.setProductoCodigo(p.getCodigo());
            it.setNumeroSerie(p.getNumeroSerie());
            it.setArea(area);
            it.setCantidad(p.getStockActual());
            items.add(it);
        }
        r.setItems(items);
        return generarPdf(r, bienes, true);
    }

    // ─────────────────────────────────────────────────────────────────────────

    /** The bien in a renglón. The name loaded from the Excel files is the description cut
     *  with "…" (149 bienes on 30-oct-2026): printing both said everything twice. */
    static String concepto(String nombre, String descripcion) {
        String n = upper(nombre);
        if (descripcion == null || descripcion.isBlank()) return n;
        String d = upper(descripcion);
        String raiz = n.replaceAll("(…|\\.\\.\\.)\\s*$", "").trim();
        return d.contains(raiz) ? d : n + " - " + d;
    }

    private File generarPdf(Resguardo r, List<Producto> productosExtra, boolean general) throws Exception {
        File out = File.createTempFile("resguardo_", ".pdf");
        out.deleteOnExit();

        try (PdfWriter writer = new PdfWriter(out);
             PdfDocument pdf   = new PdfDocument(writer);
             Document    doc   = new Document(pdf, PageSize.LETTER)) {

            doc.setMargins(34, 40, 36, 40);
            PdfFont bold = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
            PdfFont reg  = PdfFontFactory.createFont(StandardFonts.HELVETICA);

            LocalDateTime ts   = r.getCreadoEn() != null ? r.getCreadoEn() : LocalDateTime.now();
            String fechaStr    = ts.toLocalDate().format(DATE_FMT);
            String horaStr     = ts.format(TIME_FMT);
            String numero      = r.getNumero() != null ? r.getNumero() : generateFolio("RSG");
            String estado      = r.getEstado() != null ? r.getEstado() : "PENDIENTE";
            boolean pendiente  = !"ACTIVO".equalsIgnoreCase(estado);

            seccionHeader(doc, bold, reg, numero, fechaStr, general);
            seccionInfoGeneral(doc, bold, reg, r, fechaStr, pendiente, numero);
            seccionBienes(doc, bold, reg, r, productosExtra, fechaStr, general);
            seccionNota(doc, reg, r.getItems().size());
            seccionFundamento(doc, reg);
            seccionFirmas(doc, bold, reg, r, numero, fechaStr, horaStr);
        }
        return numerarPaginas(out);
    }

    // ── Sección 1: Encabezado ────────────────────────────────────────────────

    private void seccionHeader(Document doc, PdfFont bold, PdfFont reg, String numero, String fechaStr, boolean general) {
        Table t = new Table(UnitValue.createPercentArray(new float[]{1.1f, 3.5f, 1.4f}))
            .useAllAvailableWidth().setMarginBottom(0);

        // Izquierda — logo municipal (si está configurado) o identificador de texto
        Cell left = cell().setBorder(brd(GRAY_300)).setPadding(8).setVerticalAlignment(VerticalAlignment.MIDDLE);
        String lp = logoPath();
        boolean logoLoaded = false;
        if (lp != null) {
            try {
                ImageData imgData = ImageDataFactory.create(lp);
                Image logoImg = new Image(imgData);
                logoImg.setMaxHeight(50).setMaxWidth(65).setAutoScale(false);
                logoImg.setHorizontalAlignment(HorizontalAlignment.CENTER);
                left.add(logoImg);
                logoLoaded = true;
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger(ReporteResguardoService.class)
                    .warn("No se pudo cargar el logo municipal '{}': {}", lp, e.getMessage());
            }
        }
        if (!logoLoaded) {
            left.add(para("H. AYUNTAMIENTO\nMUNICIPAL", bold, 7).setTextAlignment(TextAlignment.CENTER).setFontColor(GRAY_700));
        }
        t.addCell(left);

        // Centro — título principal
        Cell mid = cell().setBackgroundColor(PURPLE).setBorder(brd(PURPLE_DARK)).setPadding(12)
            .setVerticalAlignment(VerticalAlignment.MIDDLE);
        mid.add(para(orgName(), bold, 9).setTextAlignment(TextAlignment.CENTER).setFontColor(ColorConstants.WHITE));
        mid.add(para(general ? "RESGUARDO GENERAL DEL ÁREA" : "RESGUARDO DE BIENES", bold, 15).setTextAlignment(TextAlignment.CENTER)
            .setFontColor(ColorConstants.WHITE).setMarginTop(3));
        t.addCell(mid);

        // Derecha — folio + fecha
        Cell right = cell().setBorder(brd(GRAY_300)).setPadding(8).setVerticalAlignment(VerticalAlignment.MIDDLE);
        right.add(para("RESGUARDO", bold, 7).setTextAlignment(TextAlignment.CENTER).setFontColor(GRAY_500));
        right.add(para(numero, bold, 12).setTextAlignment(TextAlignment.CENTER).setFontColor(PURPLE));
        right.add(para("FECHA", bold, 7).setTextAlignment(TextAlignment.CENTER).setFontColor(GRAY_500).setMarginTop(6));
        right.add(para(fechaStr, reg, 8).setTextAlignment(TextAlignment.CENTER));
        t.addCell(right);

        doc.add(t);
        doc.add(new Table(new float[]{1f}).useAllAvailableWidth()
            .addCell(new Cell().setHeight(3f).setBackgroundColor(GOLD).setBorder(Border.NO_BORDER)));
    }

    // ── Sección 2: Información general ──────────────────────────────────────

    private void seccionInfoGeneral(Document doc, PdfFont bold, PdfFont reg,
                                    Resguardo r, String fechaStr, boolean pendiente, String numero) {
        doc.add(new Table(UnitValue.createPercentArray(new float[]{1f})).useAllAvailableWidth()
            .setMarginTop(10).setMarginBottom(4)
            .addCell(new Cell()
                .add(para("INFORMACIÓN GENERAL DEL RESGUARDO " + numero, bold, 8f).setFontColor(PURPLE))
                .setBackgroundColor(GUINDA_LIGHT)
                .setBorderLeft(new SolidBorder(PURPLE, 3f))
                .setBorderTop(Border.NO_BORDER).setBorderRight(Border.NO_BORDER).setBorderBottom(Border.NO_BORDER)
                .setPadding(6).setPaddingLeft(10)));

        Table t = new Table(UnitValue.createPercentArray(new float[]{4f, 1.3f})).useAllAvailableWidth();

        // Columna izquierda: campos
        Cell leftCol = cell().setBorder(Border.NO_BORDER).setPadding(0);
        Table fields = new Table(UnitValue.createPercentArray(new float[]{1.2f, 3.8f})).useAllAvailableWidth();

        String cargo = r.getResguardanteCargo() != null && !r.getResguardanteCargo().isBlank()
            ? r.getResguardanteCargo() : "Servidor Público Municipal";
        String ubicacion = r.getResguardanteArea() != null ? r.getResguardanteArea() : "—";

        String[][] filas = {
            {"NOMBRE",      r.getResguardanteNombre() != null ? r.getResguardanteNombre() : "—"},
            {"PUESTO",      cargo},
            {"AREA",        r.getResguardanteArea() != null ? r.getResguardanteArea() : "—"},
            {"DESCRIPCION", "CON FUNDAMENTO EN LAS FACULTADES QUE SE ESTABLECEN EN EL ART. 98 " +
                            "INCISO VII DE LA LEY ORGANICA MUNICIPAL PARA EL ESTADO DE HIDALGO"},
            {"UBICACION",   ubicacion},
        };
        for (String[] fila : filas) {
            fields.addCell(cell().add(para(fila[0], bold, 8).setFontColor(PURPLE))
                .setBackgroundColor(GUINDA_LIGHT).setBorder(brd(GRAY_300)).setPadding(4));
            fields.addCell(cell().add(para(fila[1], reg, 8))
                .setBorder(brd(GRAY_300)).setPadding(4));
        }
        leftCol.add(fields);
        t.addCell(leftCol);

        // Columna derecha: badge estado
        DeviceRgb badgeBg = pendiente ? AMBER_200 : GREEN_100;
        DeviceRgb badgeFg = pendiente ? AMBER_800 : GREEN_800;
        Cell rightCol = cell().setBackgroundColor(badgeBg).setBorder(brd(GRAY_300))
            .setPadding(12).setVerticalAlignment(VerticalAlignment.MIDDLE);
        rightCol.add(para(pendiente ? "PENDIENTE" : "ACTIVO", bold, 13)
            .setTextAlignment(TextAlignment.CENTER).setFontColor(badgeFg));
        if (r.getObservaciones() != null && !r.getObservaciones().isBlank()) {
            rightCol.add(para(r.getObservaciones(), reg, 7)
                .setTextAlignment(TextAlignment.CENTER).setFontColor(badgeFg).setMarginTop(4));
        }
        t.addCell(rightCol);

        doc.add(t);
    }

    // ── Sección 3: Lista de bienes ───────────────────────────────────────────

    private void seccionBienes(Document doc, PdfFont bold, PdfFont reg,
                               Resguardo r, List<Producto> extra, String fechaResguardo, boolean general) {
        doc.add(new Table(UnitValue.createPercentArray(new float[]{1f})).useAllAvailableWidth()
            .setMarginTop(10).setMarginBottom(4)
            .addCell(new Cell()
                .add(para(general ? "LISTA DE BIENES DEL ÁREA" : "LISTA DE BIENES ASIGNADOS", bold, 8f).setFontColor(PURPLE).setTextAlignment(TextAlignment.CENTER))
                .setBackgroundColor(GUINDA_LIGHT)
                .setBorder(new SolidBorder(GRAY_300, 0.5f))
                .setPadding(6)));

        // 6-nov-2026: no TIPO BIEN, ASIGNACIÓN or COLOR; MARCA, SERIE and PRECIO instead.
        // The áreas (direcciones) don't see amounts, so for them PRECIO isn't there at all.
        // The general one keeps who holds each bien (its individual resguardo).
        boolean conPrecio = com.sibim.session.Permisos.veValores();
        List<String> hdrs = new ArrayList<>(List.of("NO.", "INVENTARIO", "CONCEPTO"));
        List<Float> anchos = new ArrayList<>(List.of(0.55f, 1.35f, general ? 2.6f : 3.6f));
        if (general) { hdrs.add("RESGUARDANTE"); anchos.add(1.9f); }
        hdrs.add("MARCA"); anchos.add(1.3f);
        hdrs.add("SERIE"); anchos.add(1.5f);
        if (conPrecio) { hdrs.add("PRECIO"); anchos.add(1.5f); }
        float[] cw = new float[anchos.size()];
        for (int k = 0; k < cw.length; k++) cw[k] = anchos.get(k);
        // Fixed: a long word in a column ("ADMINISTRACIÓN") pushed the table past the margin.
        Table t = new Table(UnitValue.createPercentArray(cw)).useAllAvailableWidth().setFixedLayout();
        for (String h : hdrs) {
            t.addHeaderCell(cell()
                .add(para(h, bold, 8).setFontColor(ColorConstants.WHITE).setTextAlignment(TextAlignment.CENTER))
                .setBackgroundColor(PURPLE).setBorder(brd(PURPLE_DARK)).setPadding(5));
        }

        List<ResguardoItem> items = r.getItems();
        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        boolean faltaPrecio = false;
        for (int i = 0; i < items.size(); i++) {
            ResguardoItem item = items.get(i);
            DeviceRgb rowBg = (i % 2 == 1) ? ROW_ALT : new DeviceRgb(255, 255, 255);

            Producto p = buscarProducto(extra, item.getProductoCodigo());

            String concepto = (item.getCantidad() > 1 ? item.getCantidad() + " PIEZAS: " : "")
                + concepto(item.getProductoNombre(), item.getDescripcion());

            List<String> vals = new ArrayList<>(List.of(String.valueOf(i + 1), nvl(item.getProductoCodigo()), concepto));
            if (general)
                vals.add(p != null && p.getResguardante() != null && !p.getResguardante().isBlank()
                    ? upper(p.getResguardante()) : "SIN RESGUARDO INDIVIDUAL");
            vals.add(p != null && p.getMarca() != null && !p.getMarca().isBlank() ? upper(p.getMarca().trim()) : "—");
            String serie = p != null && p.getNumeroSerie() != null && !p.getNumeroSerie().isBlank()
                ? p.getNumeroSerie() : item.getNumeroSerie();
            vals.add(serie != null && !serie.isBlank() ? upper(serie.trim()) : "—");
            if (conPrecio) {
                // The bien's cost as it is now (a lote's cost may have been corrected since).
                java.math.BigDecimal pieza = p != null && p.getPrecioCompra() != null ? p.getPrecioCompra() : item.getValorUnitario();
                if (pieza == null || pieza.signum() <= 0) {
                    vals.add("—");
                    faltaPrecio = true;
                } else {
                    int n = Math.max(1, item.getCantidad());
                    java.math.BigDecimal renglon = pieza.multiply(java.math.BigDecimal.valueOf(n));
                    total = total.add(renglon);
                    vals.add(com.sibim.util.FormatUtils.formatCurrency(renglon)
                        + (n > 1 ? "\n" + n + " × " + com.sibim.util.FormatUtils.formatCurrency(pieza) : ""));
                }
            }
            for (int c = 0; c < vals.size(); c++) {
                boolean precio = conPrecio && c == vals.size() - 1;
                t.addCell(cell().add(para(vals.get(c), reg, 7.5f)
                        .setTextAlignment(c == 2 ? TextAlignment.LEFT : precio ? TextAlignment.RIGHT : TextAlignment.CENTER))
                    .setBackgroundColor(rowBg).setBorder(brd(GRAY_300)).setPadding(3.5f)
                    .setVerticalAlignment(VerticalAlignment.MIDDLE));
            }
        }
        if (conPrecio && !items.isEmpty()) {
            t.addCell(new Cell(1, cw.length - 1)
                .add(para("TOTAL" + (faltaPrecio ? "  (hay bienes sin precio capturado)" : ""), bold, 8)
                    .setTextAlignment(TextAlignment.RIGHT))
                .setBackgroundColor(GUINDA_LIGHT).setBorder(brd(GRAY_300)).setPadding(4));
            t.addCell(cell().add(para(com.sibim.util.FormatUtils.formatCurrency(total), bold, 8)
                    .setTextAlignment(TextAlignment.RIGHT))
                .setBackgroundColor(GUINDA_LIGHT).setBorder(brd(GRAY_300)).setPadding(4));
        }
        doc.add(t);
    }

    // ── Sección 4: Nota ─────────────────────────────────────────────────────

    private void seccionNota(Document doc, PdfFont reg, int total) {
        doc.add(para("NOTA: " + total + " Número(s) de inventarios impresos Respecto al Total de " + total,
            reg, 8).setFontColor(GRAY_700).setMarginTop(6).setKeepWithNext(true));
    }

    // ── Sección 5: Fundamento legal ──────────────────────────────────────────

    private void seccionFundamento(Document doc, PdfFont reg) {
        doc.add(para(
            "En cumplimiento a lo dispuesto por el Artículo 98 fracción VII, de la Ley Orgánica Municipal " +
            "para el Estado de Hidalgo, con el propósito de controlar y salvaguardar los bienes muebles que " +
            "conforman el patrimonio del municipio, se integra la presente responsiva de resguardo de bienes muebles.",
            reg, 7).setFontColor(GRAY_500).setMarginTop(8).setKeepWithNext(true));
    }

    // ── Sección 6: Firmas ────────────────────────────────────────────────────

    private void seccionFirmas(Document doc, PdfFont bold, PdfFont reg, Resguardo r,
                               String numero, String fechaStr, String horaStr) {
        Table t = new Table(UnitValue.createPercentArray(new float[]{1f, 1f, 1f, 1f}))
            .useAllAvailableWidth().setFixedLayout().setMarginTop(16).setKeepTogether(true);

        // «Elaboró»: the name typed in Configuración (as the vehicle resguardo), else who made it.
        String elaboro = nombreDirectorPatrimonio() != null ? nombreDirectorPatrimonio()
            : r.getCreadoPorNombre() != null && !r.getCreadoPorNombre().isBlank() ? r.getCreadoPorNombre() : null;
        String resguardante = r.getResguardanteNombre() != null && !r.getResguardanteNombre().isBlank()
            && !"—".equals(r.getResguardanteNombre()) ? r.getResguardanteNombre() : null;
        String cargo        = r.getResguardanteCargo()  != null && !r.getResguardanteCargo().isBlank()
            ? r.getResguardanteCargo() : "Resguardante";

        String[][] firmas = {
            {"RECIBÍ DE CONFORMIDAD", resguardante, cargo},
            {"ELABORÓ",               elaboro,      "Director de Recursos Materiales"},
            {"VO.BO.",                firmaVoBo(),  "Secretario General Municipal"},
            {"SUPERVISÓ",             firma(FIRMA_SINDICO), "Síndico Hacendario"},
        };

        for (String[] f : firmas) {
            Cell c = cell().setBorder(Border.NO_BORDER).setPaddingLeft(10).setPaddingRight(10)
                .setTextAlignment(TextAlignment.CENTER);
            c.add(para(f[0], bold, 8).setFontColor(GRAY_700).setMargin(0).setMarginBottom(30));
            // A ruled line to sign on, the width of the column.
            c.add(new Table(1).useAllAvailableWidth().addCell(new Cell().setHeight(1).setPadding(0)
                .setBorder(Border.NO_BORDER).setBorderTop(new SolidBorder(GRAY_700, 0.7f))));
            c.add(para(f[1] != null ? f[1] : "Nombre y firma", f[1] != null ? bold : reg, 7.5f)
                .setFontColor(f[1] != null ? GRAY_700 : GRAY_500).setMargin(0).setMarginTop(3));
            c.add(para(f[2], reg, 7).setFontColor(GRAY_500).setMargin(0));
            t.addCell(c);
        }
        t.addCell(new Cell(1, 4).setBorder(Border.NO_BORDER).setPadding(0).add(pie(reg, numero, fechaStr, horaStr)));
        doc.add(t);
    }

    // ── Sección 7: Pie de página ─────────────────────────────────────────────

    /** Closing line of the document, under the signatures; the page count is
     *  stamped on every page afterwards. */
    private static Paragraph pie(PdfFont reg, String numero, String fechaStr, String horaStr) {
        String digits = numero.replaceAll("[^0-9]", "");
        String reporteId = "RESG" + (digits.isEmpty() ? numero : digits);
        return para("REPORTE: " + reporteId + "     FECHA: " + fechaStr + "     HORA: " + horaStr, reg, 7)
            .setTextAlignment(TextAlignment.CENTER)
            .setFontColor(GRAY_500)
            .setMarginTop(12)
            .setBorderTop(new SolidBorder(GRAY_300, 0.5f))
            .setPaddingTop(4);
    }

    // ── Utilidades ───────────────────────────────────────────────────────────

    private static Cell cell() { return new Cell(); }

    private static Paragraph para(String text, PdfFont font, float size) {
        return new Paragraph(text != null ? text : "").setFont(font).setFontSize(size);
    }

    private static SolidBorder brd(DeviceRgb color) { return new SolidBorder(color, 0.5f); }

    private static String nvl(String s) { return s != null ? s : "—"; }

    private static String upper(String s) { return s != null ? s.toUpperCase() : "—"; }

    private static String join(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    private static Producto buscarProducto(List<Producto> lista, String codigo) {
        if (lista == null || codigo == null) return null;
        for (Producto p : lista) {
            if (codigo.equals(p.getCodigo())) return p;
        }
        return null;
    }


}
