package com.sibim.service;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Smoke tests for ReporteEtiquetasService's QR and official physical labels.
 *
 * ReporteEtiquetasService has a public no-arg constructor and never touches
 * the product/movimiento repos for this export, so no mocking is needed. Demo
 * mode is enabled so orgName() (used in the PDF header) reads from
 * ConfiguracionRepository's in-memory demo values instead of a real Postgres
 * connection, which isn't available in this test environment.
 */
class ReporteEtiquetasServiceTest {

    private ReporteEtiquetasService service;
    private Producto activo;
    private Producto agotado;
    private Producto bajoStock;

    @BeforeAll
    static void enableDemoMode() { DatabaseConfig.setDemoMode(true); }

    @AfterAll
    static void disableDemoMode() { DatabaseConfig.setDemoMode(false); }

    @BeforeEach
    void setUp() {
        activo = new Producto();
        activo.setId("p-01"); activo.setNombre("Laptop HP Elite"); activo.setCodigo("INF-001");
        activo.setArea("Sala de cómputo");

        agotado = new Producto();
        agotado.setId("p-ag"); agotado.setNombre("Cartuchos de Tinta"); agotado.setCodigo("INF-002");
        agotado.setArea("Secretaria General Municipal");

        bajoStock = new Producto();
        bajoStock.setId("p-bs"); bajoStock.setNombre("Papel Bond"); bajoStock.setCodigo("PAP-001");
        bajoStock.setArea("Secretaria General Municipal");

        service = new ReporteEtiquetasService();
    }

    // ── exportEtiquetasQrPdf(List<Producto>) ──────────────────────────────────

    @Test void exportEtiquetasQrPdf_withData_createsNonEmptyFile() throws Exception {
        assertFileProduced(service.exportEtiquetasQrPdf(List.of(activo, agotado, bajoStock)), ".pdf");
    }

    /** 27-nov-2026: each column took the width its text asked for (one label 560 px wide beside two
     *  of 180) and a long name made its row taller. They are cut and stuck: the same size all of them.
     *  15-dic-2026: «se desperdicia mucho espacio»: twenty per letter sheet (four columns), not twelve. */
    @Test void exportEtiquetasQrPdf_veinteIgualesPorHoja() throws Exception {
        assertEquals(1, paginas(service.exportEtiquetasQrPdf(bienes(20))), "veinte caben en una hoja");
        assertEquals(2, paginas(service.exportEtiquetasQrPdf(bienes(21))), "la 21 va en la segunda");
    }

    /** The official label (its format is not touched): twelve per letter sheet, three across, instead of eight. */
    @Test void exportEtiquetaFisicaPdf_docePorHoja() throws Exception {
        assertEquals(1, paginas(service.exportEtiquetaFisicaPdf(bienes(12))), "doce caben en una hoja");
        assertEquals(2, paginas(service.exportEtiquetaFisicaPdf(bienes(13))), "la 13 va en la segunda");
    }

    /** On the sheet that was left with free places: the first ones are skipped, and the rest go on. */
    @Test void empezarEnLaHojaQueSobro_saltaLosLugaresUsados() throws Exception {
        assertEquals(1, paginas(service.exportEtiquetaFisicaPdf(bienes(3), 9)), "lugares 10 a 12");
        assertEquals(2, paginas(service.exportEtiquetaFisicaPdf(bienes(4), 9)), "la cuarta, en una hoja nueva");
        assertEquals(1, paginas(service.exportEtiquetasQrPdf(bienes(5), 15)), "lugares 16 a 20");
        assertEquals(2, paginas(service.exportEtiquetasQrPdf(bienes(6), 15)));
        assertEquals(1, paginas(service.exportEtiquetaFisicaPdf(bienes(12), 0)), "0 es una hoja nueva");
    }

    private static List<Producto> bienes(int n) {
        List<Producto> out = new java.util.ArrayList<>();
        for (int i = 1; i <= n; i++) {
            Producto p = new Producto();
            p.setId("q-" + i); p.setCodigo("QR/" + i); p.setArea("Seguridad Pública — Área Operativa");
            p.setNombre(i % 3 == 0 ? "SILLA" : "CAMARA DE VIDEO BODY CAM MODELO SCW7 RESOLUCIÓN DE VIDEO 2560X1440@30FPS,"
                + "2304X1296@30FPS,1920X1080@30FPS EN CÁMARA ADICIONAL, RESOLUCIÓN DE IMAGEN 36 MEGAPIXELES");
            p.setMarca("LENOVO"); p.setModelo("IDEACENTRE 24IRH9 ALL IN ONE"); p.setNumeroSerie("AB12CD3EF45");
            p.setResguardante("ANA EJEMPLO FICTICIA"); p.setPrecioCompra(new java.math.BigDecimal("18999.00"));
            out.add(p);
        }
        return out;
    }

    private static int paginas(File f) throws Exception {
        try (var d = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(f))) {
            return d.getNumberOfPages();
        } finally {
            f.delete();
        }
    }

    /** Asked for 200 px, ZXing left what didn't divide evenly as white border, so the same square
     *  held QRs of different sizes: now only one module of margin, and whole pixels per module. */
    @Test void elQr_soloUnModuloDeMargen() throws Exception {
        for (String contenido : List.of("SSP/02", "https://x.supabase.co/storage/v1/object/public/sibim-fotos/fichas/"
                + "0b7f1e6a-1c2d-4e5f-8a9b-0c1d2e3f4a5b.pdf#SSP/02")) {
            var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(
                ReporteEtiquetasService.qrToPngBytes(contenido, 200)));
            assertEquals(img.getWidth(), img.getHeight());
            assertTrue(img.getWidth() >= 200, contenido);
            int k = 0;
            while ((img.getRGB(k, k) & 0xFFFFFF) != 0) k++;   // the finder pattern starts after one module
            assertEquals(0, img.getWidth() % k, "módulos de " + k + " px enteros: " + contenido);
        }
    }

    @Test void exportEtiquetasQrPdf_emptyList_returnsNull() throws Exception {
        assertNull(service.exportEtiquetasQrPdf(List.of()));
    }

    @Test void exportEtiquetasQrPdf_faltaCodigoYArea_noArrojaExcepcion() throws Exception {
        Producto sinCodigo = new Producto();
        sinCodigo.setId("p-sc"); sinCodigo.setNombre("Silla Ejecutiva");
        // codigo null → QR cae al nombre; area null → se omite la línea de área

        assertFileProduced(service.exportEtiquetasQrPdf(List.of(sinCodigo, activo)), ".pdf");
    }

    @Test void exportEtiquetasQrPdf_sinCodigoNiNombre_noArrojaExcepcion() throws Exception {
        Producto vacio = new Producto();
        vacio.setId("p-vacio");
        // codigo y nombre null → contenido de QR es null; qrToPngBytes lo captura y
        // devuelve null; el bloque de imagen se omite y las etiquetas caen en "—"

        assertFileProduced(service.exportEtiquetasQrPdf(List.of(vacio)), ".pdf");
    }

    @Test void exportEtiquetasQrPdf_areaEnBlanco_seOmite() throws Exception {
        Producto areaBlanco = new Producto();
        areaBlanco.setId("p-ab"); areaBlanco.setNombre("Escritorio"); areaBlanco.setCodigo("MOB-001");
        areaBlanco.setArea("   ");

        assertFileProduced(service.exportEtiquetasQrPdf(List.of(areaBlanco)), ".pdf");
    }

    // ── exportEtiquetaFisicaPdf(List<Producto>) — formato oficial ─────────────

    @Test void exportEtiquetaFisicaPdf_withData_createsNonEmptyFile() throws Exception {
        Producto completo = new Producto();
        completo.setId("p-cm"); completo.setNombre("Cinta métrica de fibra de vidrio 50 mts.");
        completo.setCodigo("SF-DC-2561"); completo.setArea("Dirección de Catastro");
        completo.setMarca("Truper"); completo.setModelo("TFV-50"); completo.setNumeroSerie("A1B2C3");
        Producto largo = new Producto();
        largo.setId("p-lg"); largo.setCodigo("SGM-MM-3261-BIS-2024");
        largo.setNombre("Archivero metálico ".repeat(20));   // longer than the label holds
        Producto vacio = new Producto();
        vacio.setId("p-vc");

        assertFileProduced(service.exportEtiquetaFisicaPdf(List.of(completo, largo, vacio)), ".pdf");
    }

    @Test void exportEtiquetaFisicaPdf_emptyList_returnsNull() throws Exception {
        assertNull(service.exportEtiquetaFisicaPdf(List.of()));
    }

    @Test void departamentoEsLaSecretariaYResguardoLaDireccion() {
        assertArrayEquals(new String[]{"TESORERÍA MUNICIPAL", "DIRECCIÓN DE CATASTRO"},
            ReporteEtiquetasService.departamentoYResguardo("Dirección de Catastro"));
    }

    @Test void areaSinPadreVaEnAmbos() {
        assertArrayEquals(new String[]{"TESORERÍA MUNICIPAL", "TESORERÍA MUNICIPAL"},
            ReporteEtiquetasService.departamentoYResguardo("Tesorería Municipal"));
        assertArrayEquals(new String[]{"SIN ÁREA", "SIN ÁREA"},
            ReporteEtiquetasService.departamentoYResguardo("  "));
    }

    @Test void municipioComoEnElFormatoImpreso() {
        assertEquals("IXMIQUILPAN, HGO.", ReporteEtiquetasService.municipioEtiqueta("Ixmiquilpan, Hidalgo"));
        assertEquals("PACHUCA", ReporteEtiquetasService.municipioEtiqueta("Pachuca"));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static void assertFileProduced(File file, String expectedExtension) {
        assertNotNull(file);
        assertTrue(file.exists(), "El archivo debe existir: " + file.getAbsolutePath());
        assertTrue(file.length() > 0, "El archivo no debe estar vacío");
        assertTrue(file.getName().endsWith(expectedExtension),
            "Se esperaba extensión " + expectedExtension + " pero fue: " + file.getName());
    }
}
