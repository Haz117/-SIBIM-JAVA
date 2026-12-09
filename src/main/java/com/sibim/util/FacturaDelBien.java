package com.sibim.util;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.Image;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;

/**
 * The factura of a bien as a file (9-dic-2026: «agrega un apartado para agregar la factura en
 * formato PDF en los bienes»). {@code products.factura_url} held only a photo of it, made a JPG;
 * Patrimonio has the facturas in PDF. A PDF goes as it is (it is uploaded, not redrawn) and is
 * seen with the PC's PDF viewer; a photo of one, as before.
 */
public final class FacturaDelBien {

    /** A factura of one or two sheets weighs 50–300 KB; a scanned one, a few MB. */
    public static final long MAX_PDF_BYTES = 15L * 1024 * 1024;

    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    private FacturaDelBien() {}

    /** Whether the file (a path or the URL of Storage) is a PDF. */
    public static boolean esPdf(String rutaOUrl) {
        if (rutaOUrl == null || rutaOUrl.isBlank()) return false;
        String r = rutaOUrl.trim();
        int q = r.indexOf('?');
        if (q >= 0 && SupabaseStorage.isRemoteUrl(r)) r = r.substring(0, q);
        return r.toLowerCase(Locale.ROOT).endsWith(".pdf");
    }

    /** Whether {@code archivo} starts as a PDF does («%PDF-»): a file named .pdf that isn't one
     *  would upload and then not open anywhere. */
    public static boolean pareceUnPdf(File archivo) {
        try (var in = Files.newInputStream(archivo.toPath())) {
            byte[] b = in.readNBytes(1024);
            return new String(b, java.nio.charset.StandardCharsets.ISO_8859_1).contains("%PDF-");
        } catch (IOException e) {
            return false;
        }
    }

    /** The file on this PC: itself, or the one of Storage downloaded once to the Temp folder
     *  (its name never changes: Storage never replaces a file). Off the FX thread. */
    public static File enEstaPc(String rutaOUrl) throws IOException {
        if (!SupabaseStorage.isRemoteUrl(rutaOUrl)) return new File(rutaOUrl);
        String nombre = rutaOUrl.substring(rutaOUrl.lastIndexOf('/') + 1).replaceAll("[?#].*$", "")
            .replaceAll("[^A-Za-z0-9._-]", "_");
        Path dir = Path.of(System.getProperty("java.io.tmpdir"), "sibim-facturas");
        Files.createDirectories(dir);
        Path destino = dir.resolve(nombre.isBlank() ? "factura.pdf" : nombre);
        if (Files.isRegularFile(destino) && Files.size(destino) > 0) return destino.toFile();
        try {
            HttpResponse<Path> r = HTTP.send(HttpRequest.newBuilder(URI.create(rutaOUrl))
                    .timeout(Duration.ofSeconds(60)).GET().build(),
                HttpResponse.BodyHandlers.ofFile(Files.createTempFile(dir, "bajando-", ".tmp")));
            if (r.statusCode() / 100 != 2) {
                Files.deleteIfExists(r.body());
                throw new IOException("el almacenamiento respondió " + r.statusCode());
            }
            Files.move(r.body(), destino, StandardCopyOption.REPLACE_EXISTING);
            return destino.toFile();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("descarga interrumpida", e);
        }
    }

    /** The first sheet of the PDF, or the photo, {@code ancho} pixels wide. Off the FX thread. */
    public static Image miniatura(String rutaOUrl, int ancho) throws IOException {
        if (!esPdf(rutaOUrl)) return new Image(ImageUtils.uri(rutaOUrl), ancho, 0, true, true, false);
        try (HojasDelPdf hojas = HojasDelPdf.abrir(enEstaPc(rutaOUrl))) {
            return HojasDelPdf.aFx(hojas.hoja(0, ancho));
        }
    }

    /** Opens the factura: the PDF with the PC's viewer (downloaded first if it is in Storage),
     *  a photo in SIBIM's photo viewer. */
    public static void ver(Scene scene, String rutaOUrl, String titulo) {
        if (rutaOUrl == null || rutaOUrl.isBlank()) return;
        if (!esPdf(rutaOUrl)) {
            DialogUtil.showPhotoViewer(rutaOUrl, titulo);
            return;
        }
        AppExecutor.submit(() -> {
            try {
                File f = enEstaPc(rutaOUrl);
                Platform.runLater(() -> ArchivoUtil.abrir(f, scene));
            } catch (Exception e) {
                Platform.runLater(() -> NotificacionUtil.error(scene,
                    "No se pudo abrir la factura: " + MensajeError.de(e)));
            }
        });
    }

    /** «La factura pesa 22 MB…», or null when it can be the bien's factura. */
    public static String problema(File archivo) {
        if (archivo == null || !archivo.isFile()) return "El archivo ya no está.";
        if (!archivo.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) return null;
        if (archivo.length() > MAX_PDF_BYTES)
            return "El PDF pesa " + (archivo.length() / (1024 * 1024)) + " MB; el máximo es "
                + (MAX_PDF_BYTES / (1024 * 1024)) + " MB.";
        if (!pareceUnPdf(archivo)) return "El archivo dice .pdf pero no es un PDF.";
        return null;
    }
}
