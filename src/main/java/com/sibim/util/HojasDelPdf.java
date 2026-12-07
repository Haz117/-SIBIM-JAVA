package com.sibim.util;

import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

/**
 * A PDF SIBIM made, open to look at its pages small (7-dic-2026): the sheet in
 * the «PDF generado» window. iText writes our PDFs but can't draw them; PDFBox
 * reads and draws them. One per window; closed when the window closes.
 * Synchronized: PDFBox's renderer is not safe from two threads at once.
 */
public final class HojasDelPdf implements AutoCloseable {

    private final PDDocument doc;
    private final PDFRenderer pintor;

    private HojasDelPdf(PDDocument doc) {
        this.doc = doc;
        this.pintor = new PDFRenderer(doc);
        // A page with a big photo: drawing it small doesn't need every pixel of the photo.
        this.pintor.setSubsamplingAllowed(true);
    }

    public static HojasDelPdf abrir(File pdf) throws IOException {
        return new HojasDelPdf(Loader.loadPDF(pdf));
    }

    public synchronized int hojas() {
        return doc.getNumberOfPages();
    }

    /** Height ÷ width of sheet {@code i} as it is seen (a landscape sheet is wider than tall). */
    public synchronized double proporcion(int i) {
        PDPage p = doc.getPage(i);
        PDRectangle r = p.getCropBox();
        boolean girada = p.getRotation() % 180 != 0;
        double ancho = girada ? r.getHeight() : r.getWidth();
        double alto  = girada ? r.getWidth()  : r.getHeight();
        return ancho <= 0 ? 1.294 : alto / ancho;
    }

    /** Sheet {@code i} (from 0) drawn {@code anchoPx} pixels wide. */
    public synchronized BufferedImage hoja(int i, int anchoPx) throws IOException {
        PDPage p = doc.getPage(i);
        PDRectangle r = p.getCropBox();
        boolean girada = p.getRotation() % 180 != 0;
        double anchoPt = girada ? r.getHeight() : r.getWidth();
        float escala = (float) (anchoPx / Math.max(1, anchoPt));
        return pintor.renderImage(i, escala, ImageType.RGB);
    }

    /** The drawing as a JavaFX image (no javafx.swing needed). */
    public static WritableImage aFx(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        WritableImage fx = new WritableImage(w, h);
        fx.getPixelWriter().setPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), px, 0, w);
        return fx;
    }

    @Override
    public synchronized void close() {
        try {
            doc.close();
        } catch (IOException ignored) {
            // the file is temporary: nothing to save
        }
    }
}
