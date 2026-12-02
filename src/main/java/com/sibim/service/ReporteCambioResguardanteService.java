package com.sibim.service;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.sibim.model.Producto;
import com.sibim.service.CambioDePersona.Hecho;
import com.sibim.util.FormatUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * «Cambio de resguardante»: one sheet for one chair (or an exchange, or the rearrangement of an office),
 * signed by who hands over and who receives, that goes with the resguardos it changes until they are
 * printed again. Reprinting and signing both whole resguardos for each chair was what took long.
 */
public class ReporteCambioResguardanteService extends ReporteService {

    private static final DeviceRgb TEXTO = new DeviceRgb(31, 41, 55);

    /** One person of the sheet: what they hand over and what they receive. */
    private static final class Firma {
        final String nombre;
        String cargo;
        final Set<String> entrega = new LinkedHashSet<>(), recibe = new LinkedHashSet<>();
        Firma(String nombre) { this.nombre = nombre; }
        String titulo(boolean conNumeros) {
            String que = !entrega.isEmpty() && !recibe.isEmpty() ? "ENTREGA Y RECIBE" : !recibe.isEmpty() ? "RECIBE" : "ENTREGA";
            if (!conNumeros) return que;
            List<String> partes = new ArrayList<>();
            if (!entrega.isEmpty()) partes.add("ENTREGA " + lista(entrega));
            if (!recibe.isEmpty()) partes.add("RECIBE " + lista(recibe));
            return String.join(" · ", partes);
        }
        private static String lista(Set<String> numeros) {
            return numeros.size() > 4 ? numeros.size() + " BIENES" : String.join(", ", numeros);
        }
    }

    public File exportar(CambioDePersona.Resultado r) throws Exception {
        if (r == null || r.hechos().isEmpty()) return null;
        File file = tempFile("cambio_resguardante", ".pdf");
        PdfFont reg = PdfFontFactory.createFont(StandardFonts.HELVETICA);
        PdfFont bold = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
        List<Hecho> hechos = r.hechos();
        List<String> areas = hechos.stream().map(h -> h.bien().getArea()).filter(Objects::nonNull).distinct().toList();
        try (PdfWriter writer = new PdfWriter(file.getAbsolutePath());
             PdfDocument pdf = new PdfDocument(writer);
             Document doc = new Document(pdf, PageSize.LETTER)) {
            doc.setMargins(34, 40, 40, 40);
            String folio = generateFolio("CRS");
            // The look of the resguardo it goes with (2-dic-2026): logo, guinda band, folio with its QR.
            DocumentoPdf.encabezado(doc, bold, reg, loadHeaderLogo(), "CAMBIO DE RESGUARDANTE", null, DocumentoPdf.GUINDA, orgName());
            DocumentoPdf.folio(doc, bold, reg, folio, r.fecha(), null, null);
            boolean uno = hechos.size() == 1;
            doc.add(new Paragraph("Con fecha " + fechaLarga(r.fecha()) + " cambia" + (uno ? " de resguardante el bien" : "n de resguardante los "
                    + hechos.size() + " bienes") + " que se relaciona" + (uno ? "" : "n") + ", de "
                    + areas.stream().map(String::trim).collect(Collectors.joining(", ")) + ". Motivo: " + r.motivo() + ".")
                .setFont(reg).setFontSize(10).setFontColor(TEXTO).setMarginTop(8).setMarginBottom(2));

            Table t = createPdfTable(new String[]{"No. inventario", "Bien", "Lo entrega", "Lo recibe", "Resguardo"},
                new float[]{1.2f, 2.8f, 1.8f, 1.8f, 2.4f});
            int i = 0;
            for (Hecho h : hechos) {
                boolean alt = (i++ % 2) == 1;
                t.addCell(fila(h.bien().getCodigo(), alt));
                t.addCell(fila(descripcion(h.bien()), alt));
                t.addCell(fila(h.de() != null ? h.de() : "Sin resguardante", alt));
                t.addCell(fila(h.a(), alt));
                t.addCell(fila((h.sale() != null ? "Sale de " + h.sale().getNumero() + "\n" : "Sin resguardo antes\n") + "Entra a " + h.entra().getNumero(), alt));
            }
            doc.add(t);

            List<String> folios = new ArrayList<>();
            for (Hecho h : hechos) {
                if (h.sale() != null && !folios.contains(h.sale().getNumero())) folios.add(h.sale().getNumero());
                if (!folios.contains(h.entra().getNumero())) folios.add(h.entra().getNumero());
            }
            doc.add(new Paragraph("Quien recibe queda a cargo del uso, la custodia y la conservación " + (uno ? "del bien" : "de los bienes")
                    + " desde esta fecha, y quien entrega deja de responder por " + (uno ? "él" : "ellos") + ". " + (uno ? "El bien conserva su" : "Los bienes conservan su")
                    + " número de inventario y su área. Esta hoja se anexa " + (folios.size() == 1 ? "al resguardo " : "a los resguardos ")
                    + (folios.size() < 2 ? String.join("", folios) : String.join(", ", folios.subList(0, folios.size() - 1)) + " y " + folios.get(folios.size() - 1)) + ", y tiene validez hasta que se impriman y firmen de nuevo.")
                .setFont(reg).setFontSize(9).setFontColor(TEXTO).setTextAlignment(TextAlignment.JUSTIFIED).setMarginTop(10));

            Map<String, Firma> firmas = new LinkedHashMap<>();
            for (Hecho h : hechos) {
                if (h.de() != null) {
                    Firma f = firmas.computeIfAbsent(ResguardoService.clavePersona(h.de()), k -> new Firma(h.de()));
                    f.entrega.add(h.bien().getCodigo());
                    if (h.sale() != null && f.cargo == null) f.cargo = h.sale().getResguardanteCargo();
                }
                Firma f = firmas.computeIfAbsent(ResguardoService.clavePersona(h.a()), k -> new Firma(h.a()));
                f.recibe.add(h.bien().getCodigo());
                if (f.cargo == null) f.cargo = h.entra().getResguardanteCargo();
            }
            List<String[]> bloques = new ArrayList<>();
            for (Firma f : firmas.values())
                bloques.add(new String[]{f.titulo(hechos.size() > 1), f.nombre, f.cargo == null ? "" : f.cargo});
            int porRenglon = bloques.size() <= 2 ? 2 : 3;
            for (int k = 0; k < bloques.size(); k += porRenglon) {
                List<String[]> renglon = new ArrayList<>(bloques.subList(k, Math.min(bloques.size(), k + porRenglon)));
                addFirmasBlock(doc, renglon.toArray(new String[0][]));
            }
            Map<String, String> titulares = TitularesArea.todos(new com.sibim.repository.ConfiguracionRepository());
            String titular = areas.size() == 1 ? titulares.getOrDefault(areas.get(0), "") : "";
            addFirmasBlock(doc,
                new String[]{"TITULAR DEL ÁREA", titular, areas.size() == 1 ? areas.get(0) : ""},
                new String[]{"VO.BO.", firmaElabora(), "Director de Recursos Materiales"});
            addPdfFooter(doc, hechos.size(), folio);
        }
        return numerarPaginas(file);
    }

    private static String descripcion(Producto p) {
        List<String> mas = new ArrayList<>();
        if (p.getMarca() != null && !p.getMarca().isBlank()) mas.add(p.getMarca().trim());
        if (p.getModelo() != null && !p.getModelo().isBlank()) mas.add(p.getModelo().trim());
        if (p.getNumeroSerie() != null && !p.getNumeroSerie().isBlank()) mas.add("Serie " + p.getNumeroSerie().trim());
        String piezas = p.getStockActual() > 1 ? FormatUtils.plural(p.getStockActual(), "pieza", "piezas") + ": " : "";
        return piezas + Objects.requireNonNullElse(p.getNombre(), "").trim() + (mas.isEmpty() ? "" : "\n" + String.join(" · ", mas));
    }

    private static String fechaLarga(java.time.LocalDate d) {
        return d.format(java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-MX")));
    }
}
