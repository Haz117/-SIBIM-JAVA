package com.sibim.util;

import javafx.application.Platform;
import javafx.print.Collation;
import javafx.print.JobSettings;
import javafx.print.PageRange;
import javafx.print.PrintColor;
import javafx.print.PrintSides;
import javafx.print.PrinterJob;
import javafx.stage.Window;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.printing.PDFPrintable;
import org.apache.pdfbox.printing.Scaling;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.print.PrintService;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.Chromaticity;
import javax.print.attribute.standard.Copies;
import javax.print.attribute.standard.JobName;
import javax.print.attribute.standard.MediaSize;
import javax.print.attribute.standard.MediaSizeName;
import javax.print.attribute.standard.PageRanges;
import javax.print.attribute.standard.SheetCollate;
import javax.print.attribute.standard.Sides;
import java.awt.print.PageFormat;
import java.awt.print.Pageable;
import java.awt.print.Paper;
import java.awt.print.Printable;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * «Imprimir» that prints (7-dic-2026). Before, it opened the PDF viewer again
 * and said «imprímelo con Ctrl+P». Now: Windows' own print window (printer,
 * copies, which sheets, both sides), owned by SIBIM's window, and the PDF goes
 * straight to that printer.
 *
 * <p>Two steps on purpose: JavaFX shows the print window properly over ours
 * (the AWT one can open behind it), but it prints only what's on screen;
 * PDFBox prints the PDF itself, sharp, on the paper chosen. So JavaFX asks, PDFBox prints.
 */
public final class ImprimirPdf {

    private static final Logger log = LoggerFactory.getLogger(ImprimirPdf.class);

    private ImprimirPdf() {}

    /** What the person chose in the print window. */
    public record Pedido(String impresora, int copias, boolean juntas, int[][] rangos,
                         PrintSides lados, PrintColor color, double papelAncho, double papelAlto) {
        /** Without a paper: the printer's own. */
        public Pedido(String impresora, int copias, boolean juntas, int[][] rangos, PrintSides lados, PrintColor color) {
            this(impresora, copias, juntas, rangos, lados, color, 0, 0);
        }
    }

    /**
     * Shows the print window over {@code dueno} (FX thread) and, if accepted,
     * prints in the background. {@code avisa} gets one sentence when it's
     * sent; {@code falla} one when it couldn't. Neither runs if the person
     * cancels. Without any printer installed, {@code falla} says so.
     */
    public static void imprimir(File pdf, String titulo, int hojas, Window dueno,
                                Consumer<String> avisa, Consumer<String> falla) {
        PrinterJob fx = PrinterJob.createPrinterJob();
        if (fx == null) {
            falla.accept("No hay ninguna impresora instalada en esta computadora.");
            return;
        }
        JobSettings js = fx.getJobSettings();
        js.setJobName(titulo);
        // With the sheets known, «Páginas» can be chosen in the window (all of them by default).
        if (hojas > 1) js.setPageRanges(new PageRange(1, hojas));
        boolean acepto = fx.showPrintDialog(dueno);
        javafx.print.Paper papel = js.getPageLayout() == null ? null : js.getPageLayout().getPaper();
        Pedido p = new Pedido(fx.getPrinter() == null ? null : fx.getPrinter().getName(),
            js.getCopies(), js.getCollation() == Collation.COLLATED, rangos(js.getPageRanges(), hojas),
            js.getPrintSides(), js.getPrintColor(),
            papel == null ? 0 : papel.getWidth(), papel == null ? 0 : papel.getHeight());
        fx.cancelJob();           // it only asked; nothing was sent through it
        if (!acepto) return;

        AppExecutor.submit(() -> {
            String error = mandar(pdf, titulo, p);
            Platform.runLater(() -> {
                if (error == null) avisa.accept(enPalabras(p));
                else falla.accept(error);
            });
        });
    }

    /** Sends the PDF; null when it went, otherwise what to tell the person. */
    static String mandar(File pdf, String titulo, Pedido p) {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            java.awt.print.PrinterJob job = java.awt.print.PrinterJob.getPrinterJob();
            PrintService destino = buscar(p.impresora());
            if (destino != null) job.setPrintService(destino);
            job.setJobName(titulo);
            job.setPageable(new Hojas(doc, job, p.papelAncho(), p.papelAlto()));
            job.print(atributos(p, titulo));
            return null;
        } catch (Exception e) {
            log.warn("No se pudo imprimir {}", pdf, e);
            return "No se pudo imprimir: revisa que la impresora esté prendida y conectada.";
        }
    }

    private static PrintService buscar(String nombre) {
        if (nombre == null) return null;
        for (PrintService s : java.awt.print.PrinterJob.lookupPrintServices()) {
            if (nombre.equals(s.getName())) return s;
        }
        return null;
    }

    /** The choices as the printer understands them. */
    static PrintRequestAttributeSet atributos(Pedido p, String titulo) {
        PrintRequestAttributeSet a = new HashPrintRequestAttributeSet();
        a.add(new Copies(Math.max(1, p.copias())));
        a.add(p.juntas() ? SheetCollate.COLLATED : SheetCollate.UNCOLLATED);
        if (titulo != null) a.add(new JobName(titulo, null));
        if (p.rangos() != null && p.rangos().length > 0) a.add(new PageRanges(p.rangos()));
        if (p.lados() == PrintSides.DUPLEX) a.add(Sides.TWO_SIDED_LONG_EDGE);
        else if (p.lados() == PrintSides.TUMBLE) a.add(Sides.TWO_SIDED_SHORT_EDGE);
        else if (p.lados() == PrintSides.ONE_SIDED) a.add(Sides.ONE_SIDED);
        if (p.color() == PrintColor.MONOCHROME) a.add(Chromaticity.MONOCHROME);
        else if (p.color() == PrintColor.COLOR) a.add(Chromaticity.COLOR);
        MediaSizeName hoja = papel(p.papelAncho(), p.papelAlto());
        if (hoja != null) a.add(hoja);
        return a;
    }

    /** The paper chosen (in points) as the printer names it: carta, oficio, A4… */
    static MediaSizeName papel(double anchoPt, double altoPt) {
        if (anchoPt <= 0 || altoPt <= 0) return null;
        return MediaSize.findMedia((float) (Math.min(anchoPt, altoPt) / 72), (float) (Math.max(anchoPt, altoPt) / 72), MediaSize.INCH);
    }

    /**
     * Every sheet of the PDF on the paper chosen, turned if it's landscape, and
     * made a little smaller if it doesn't fit inside what the printer can reach
     * (an A4 PDF on carta paper used to lose its foot) — what a PDF viewer does
     * with «Ajustar». Never made bigger.
     */
    static final class Hojas implements Pageable {
        private final PDDocument doc;
        private final PageFormat vertical;
        private final PageFormat horizontal;
        private final Printable pintor;

        Hojas(PDDocument doc, java.awt.print.PrinterJob job, double anchoPt, double altoPt) {
            this.doc = doc;
            PageFormat base = job.defaultPage();
            Paper papel = base.getPaper();
            if (anchoPt > 0 && altoPt > 0) papel.setSize(Math.min(anchoPt, altoPt), Math.max(anchoPt, altoPt));
            // All of the sheet; validatePage brings it in to what this printer reaches.
            papel.setImageableArea(0, 0, papel.getWidth(), papel.getHeight());
            base.setPaper(papel);
            base.setOrientation(PageFormat.PORTRAIT);
            this.vertical = job.validatePage(base);
            PageFormat acostada = (PageFormat) base.clone();
            acostada.setOrientation(PageFormat.LANDSCAPE);
            this.horizontal = job.validatePage(acostada);
            this.pintor = new PDFPrintable(doc, Scaling.SHRINK_TO_FIT, false, 0, true);
        }

        @Override public int getNumberOfPages() { return doc.getNumberOfPages(); }

        @Override public PageFormat getPageFormat(int i) { return apaisada(doc.getPage(i)) ? horizontal : vertical; }

        @Override public Printable getPrintable(int i) { return pintor; }

        static boolean apaisada(PDPage page) {
            PDRectangle r = page.getCropBox();
            boolean girada = page.getRotation() % 180 != 0;
            double ancho = girada ? r.getHeight() : r.getWidth();
            double alto = girada ? r.getWidth() : r.getHeight();
            return ancho > alto;
        }
    }

    /** The window's ranges as {{1,2},{5,5}}; null = every sheet (also when it's 1..all). */
    static int[][] rangos(PageRange[] r, int hojas) {
        if (r == null || r.length == 0) return null;
        List<int[]> l = new ArrayList<>();
        for (PageRange x : r) {
            if (x == null) continue;
            l.add(new int[]{ x.getStartPage(), x.getEndPage() });
        }
        if (l.isEmpty()) return null;
        if (l.size() == 1 && l.get(0)[0] <= 1 && hojas > 0 && l.get(0)[1] >= hojas) return null;
        return l.toArray(new int[0][]);
    }

    /** «Se mandó a imprimir a HP LaserJet: 2 copias.» */
    static String enPalabras(Pedido p) {
        String a = p.impresora() == null ? "" : " a " + p.impresora();
        String copias = p.copias() > 1 ? ": " + p.copias() + " copias." : ".";
        return "Se mandó a imprimir" + a + copias;
    }
}
