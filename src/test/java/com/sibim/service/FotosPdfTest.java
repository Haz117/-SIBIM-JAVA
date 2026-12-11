package com.sibim.service;

import com.itextpdf.io.image.ImageData;
import com.sibim.model.Producto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FotosPdfTest {

    @TempDir Path dir;

    static Path imagen(Path dir, String nombre, int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < w; x += 7) for (int y = 0; y < h; y += 5) img.setRGB(x, y, (x * 31 + y * 17) & 0xFFFFFF);
        Path f = dir.resolve(nombre);
        ImageIO.write(img, nombre.endsWith(".png") ? "png" : "jpg", f.toFile());
        return f;
    }

    @Test void reducir_escalaAlLadoMaximo() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(3000, 2000, BufferedImage.TYPE_INT_RGB), "png", out);
        BufferedImage r = ImageIO.read(new ByteArrayInputStream(FotosPdf.reducir(out.toByteArray(), 600)));
        assertEquals(600, r.getWidth());
        assertEquals(400, r.getHeight());
    }

    @Test void reducir_dejaIgualUnaFotoChica() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB), "jpg", out);
        byte[] original = out.toByteArray();
        assertArrayEquals(original, FotosPdf.reducir(original, 600));
    }

    @Test void de_principalPrimero_sinRepetidas_ySinRutasInexistentes() throws Exception {
        Path principal = imagen(dir, "principal.jpg", 800, 400);
        Path galeria = imagen(dir, "galeria.png", 300, 600);
        Producto p = new Producto();
        p.setCodigo("X-1");
        p.setFotoUrl(principal.toString());
        p.setFotosUrls(new ArrayList<>(List.of(principal.toString(), "C:/no/existe.jpg", galeria.toString())));

        List<ImageData> fotos = FotosPdf.de(p, 4, 500);
        assertEquals(2, fotos.size());
        assertEquals(500, fotos.get(0).getWidth(), 0.5);    // the main one, scaled to 500 wide
        assertEquals(500, fotos.get(1).getHeight(), 0.5);   // then the gallery one, 500 high
    }

    // ── Photos in Storage, through a server of this test ──────────────────

    /** Answers each request with the next status of {@code respuestas} (200 = a JPEG): a few
     *  lines of HTTP/1.1, one request per connection (jdk.httpserver isn't in SIBIM's module). */
    private record Servidor(java.net.ServerSocket socket, java.util.concurrent.atomic.AtomicInteger pedidos) implements AutoCloseable {
        static Servidor con(Path dir, int... respuestas) throws Exception {
            byte[] jpg = java.nio.file.Files.readAllBytes(imagen(dir, "remota.jpg", 120, 80));
            var pedidos = new java.util.concurrent.atomic.AtomicInteger();
            var socket = new java.net.ServerSocket(0, 10, java.net.InetAddress.getLoopbackAddress());
            Thread.ofVirtual().start(() -> {
                while (!socket.isClosed()) {
                    try (java.net.Socket c = socket.accept()) {
                        var entrada = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), java.nio.charset.StandardCharsets.ISO_8859_1));
                        String linea;
                        while ((linea = entrada.readLine()) != null && !linea.isEmpty()) { /* the request's headers */ }
                        int n = pedidos.getAndIncrement();
                        int status = respuestas[Math.min(n, respuestas.length - 1)];
                        byte[] cuerpo = status == 200 ? jpg : new byte[0];
                        var salida = c.getOutputStream();
                        salida.write(("HTTP/1.1 " + status + " X\r\nContent-Type: image/jpeg\r\nContent-Length: " + cuerpo.length
                            + "\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
                        salida.write(cuerpo);
                        salida.flush();
                    } catch (java.io.IOException cerrado) {
                        return;
                    }
                }
            });
            return new Servidor(socket, pedidos);
        }
        String url() { return "http://127.0.0.1:" + socket.getLocalPort() + "/sibim-fotos/foto.jpg"; }
        @Override public void close() throws java.io.IOException { socket.close(); }
    }

    private static Producto remoto(String codigo, String url) {
        Producto p = new Producto();
        p.setCodigo(codigo);
        p.setFotoUrl(url);
        return p;
    }

    @Test void unaFotoQueNoBajaALaPrimera_seIntentaOtraVez_yNoSeAvisaNada() throws Exception {
        FotosQueFaltaron.olvidar();
        try (Servidor s = Servidor.con(dir, 503, 200)) {
            assertEquals(1, FotosPdf.de(remoto("DIF/03", s.url()), 1, 500).size());
            assertEquals(2, s.pedidos().get());
        }
        assertNull(FotosQueFaltaron.tomar());
    }

    @Test void unaFotoQueNoBajaDosVeces_seAnotaParaAvisar() throws Exception {
        FotosQueFaltaron.olvidar();
        try (Servidor s = Servidor.con(dir, 503)) {
            assertTrue(FotosPdf.de(remoto("DIF/03", s.url()), 1, 500).isEmpty());
            assertEquals(2, s.pedidos().get());
        }
        FotosQueFaltaron.Faltantes f = FotosQueFaltaron.tomar();
        assertNotNull(f);
        assertEquals(1, f.fotos());
        assertEquals(List.of("DIF/03"), f.bienes());
        assertNull(FotosQueFaltaron.tomar(), "se avisa una vez");
    }

    @Test void sinInternet_seAnota_yLaFichaDelQrNoAvisa() throws Exception {
        FotosQueFaltaron.olvidar();
        int puerto;
        try (var libre = new java.net.ServerSocket(0)) { puerto = libre.getLocalPort(); }
        String nadie = "http://127.0.0.1:" + puerto + "/sibim-fotos/foto.jpg";
        assertTrue(FotosPdf.deSinAvisar(remoto("DIF/04", nadie), 1, 500).isEmpty());
        assertNull(FotosQueFaltaron.tomar(), "la ficha del QR se publica sola: nadie ve su ventana");
        assertTrue(FotosPdf.de(remoto("DIF/04", nadie), 1, 500).isEmpty());
        assertEquals(List.of("DIF/04"), FotosQueFaltaron.tomar().bienes());
    }

    @Test void unaFotoQueYaNoExiste_noSeReintentaNiSeAvisa() throws Exception {
        FotosQueFaltaron.olvidar();
        try (Servidor s = Servidor.con(dir, 404)) {
            assertTrue(FotosPdf.de(remoto("DIF/03", s.url()), 1, 500).isEmpty());
            assertEquals(1, s.pedidos().get(), "otro intento no la traería");
        }
        assertNull(FotosQueFaltaron.tomar());
    }

    @Test void principales_soloLosQueTienenFoto() throws Exception {
        Producto con = new Producto(); con.setId("a"); con.setFotoUrl(imagen(dir, "a.jpg", 100, 100).toString());
        Producto sin = new Producto(); sin.setId("b");
        Producto rota = new Producto(); rota.setId("c"); rota.setFotoUrl(dir.resolve("no-esta.jpg").toString());
        Map<String, ImageData> m = FotosPdf.principales(List.of(con, sin, rota), 300);
        assertEquals(java.util.Set.of("a"), m.keySet());
    }
}
