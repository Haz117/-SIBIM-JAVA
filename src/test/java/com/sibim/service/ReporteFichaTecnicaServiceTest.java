package com.sibim.service;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Movimiento;
import com.sibim.model.Producto;
import com.sibim.model.enums.TipoMovimiento;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.MovimientoRepository;
import com.sibim.repository.ProductoRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Smoke tests for ReporteFichaTecnicaService — the class ReporteService.exportFichaTecnica
 * and exportFichasTecnicasMasivas actually delegate to (see ReporteService lines ~621-628).
 * These tests exercise the same implementation ReporteServiceExportTest reaches indirectly,
 * but call it directly and cover exportFichasTecnicasMasivas, which had no prior coverage.
 *
 * exportFichasTecnicasMasivas needs a MovimientoService; we use its package-private
 * constructor to inject mock repos, same idea as ReporteService's package-private
 * (ProductoRepository, MovimientoRepository) constructor used elsewhere in this package.
 * ReporteFichaTecnicaService itself only has a no-arg constructor though, which builds real
 * repositories including ConfiguracionRepository — demo mode is enabled so orgName() (used in
 * the PDF header) reads from its in-memory demo values instead of a real Postgres connection,
 * which isn't available in this test environment.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReporteFichaTecnicaServiceTest {

    @Mock MovimientoRepository mockMovimientoRepo;
    @Mock ProductoRepository   mockProductoRepo;
    @Mock AuditLogRepository   mockAuditRepo;

    private ReporteFichaTecnicaService service;
    private MovimientoService movimientoService;

    @BeforeAll
    static void enableDemoMode() { DatabaseConfig.setDemoMode(true); }

    @AfterAll
    static void disableDemoMode() { DatabaseConfig.setDemoMode(false); }
    private Producto activo;
    private Producto agotado;
    private Producto bajoStock;

    @BeforeEach
    void setUp() {
        activo = new Producto();
        activo.setId("p-01"); activo.setNombre("Laptop HP Elite"); activo.setCodigo("INF-001");
        activo.setCategoriaNombre("Equipo de Cómputo"); activo.setArea("Sala de cómputo");
        activo.setResguardante("Juan Pérez");
        activo.setPrecioCompra(BigDecimal.valueOf(15000)); activo.setPrecioVenta(BigDecimal.valueOf(18000));
        activo.setStockActual(5); activo.setStockMinimo(2); activo.setStockMaximo(10);

        // cantidad 0
        agotado = new Producto();
        agotado.setId("p-ag"); agotado.setNombre("Cartuchos de Tinta"); agotado.setCodigo("INF-002");
        agotado.setArea("Secretaria General Municipal");
        agotado.setPrecioVenta(BigDecimal.valueOf(500));
        agotado.setStockActual(0); agotado.setStockMinimo(5); agotado.setStockMaximo(20);

        // cantidad por debajo del antiguo mínimo
        bajoStock = new Producto();
        bajoStock.setId("p-bs"); bajoStock.setNombre("Papel Bond"); bajoStock.setCodigo("PAP-001");
        bajoStock.setArea("Secretaria General Municipal");
        bajoStock.setPrecioVenta(BigDecimal.valueOf(300));
        bajoStock.setStockActual(2); bajoStock.setStockMinimo(10); bajoStock.setStockMaximo(50);

        service = new ReporteFichaTecnicaService();
        movimientoService = new MovimientoService(mockMovimientoRepo, mockProductoRepo, mockAuditRepo);
    }

    // ── exportFichaTecnica(Producto, List<Movimiento>) ────────────────────────

    @Test void exportFichaTecnica_noMovimientos_createsNonEmptyFile() throws Exception {
        assertFileProduced(service.exportFichaTecnica(activo, List.of()), ".pdf");
    }

    @Test void exportFichaTecnica_conMovimientos_createsNonEmptyFile() throws Exception {
        assertFileProduced(service.exportFichaTecnica(activo, List.of(buildMovimiento())), ".pdf");
    }

    /** 18-nov-2026: 1,080 bienes have 0 saved as their costo: the ficha said «$0.00». */
    @Test void sinCostoCapturado_laFichaNoDiceCeroPesos() throws Exception {
        Producto sinCosto = new Producto();
        sinCosto.setId("p-sc"); sinCosto.setNombre("Silla de prueba"); sinCosto.setCodigo("PRU-001");
        sinCosto.setArea("Secretaria General Municipal");
        sinCosto.setPrecioCompra(BigDecimal.ZERO);
        sinCosto.setVidaUtilAnios(10);
        sinCosto.setFechaAdquisicion(java.time.LocalDate.of(2024, 3, 1));
        sinCosto.setStockActual(1);
        String texto = textoDe(service.exportFichaTecnica(sinCosto, List.of()));
        assertTrue(texto.contains("COSTO DE ADQUISICIÓN —"), texto);
        assertTrue(texto.contains("VALOR EN LIBROS —"), texto);
        assertFalse(texto.contains("$0.00"), texto);
    }

    /** 9-dic-2026: «en la ficha técnica, abajo de la otra clave»: the next row, same column. */
    @Test void laClaveSiacor_vaAbajoDeLaClaveArmonizada() throws Exception {
        activo.setClaveArmonizada("1.2.4.1.1.511");
        activo.setTipoBien("OFICINA");
        activo.setClaveSiacor("5110010049I");
        File f = service.exportFichaTecnica(activo, List.of());
        float[] arm = dondeEsta(f, "CLAVE ARMONIZADA"), sia = dondeEsta(f, "CLAVE SIACOR"),
                valor = dondeEsta(f, "5110010049I"), serie = dondeEsta(f, "NO. DE SERIE");
        assertEquals(arm[0], sia[0], 0.5f, "en la misma columna");
        float renglon = serie[1] - arm[1];
        assertTrue(renglon > 5, "los renglones van hacia abajo");
        assertEquals(arm[1] - renglon, sia[1], 1.5f, "el renglón de abajo");
        assertEquals(sia[1], valor[1], 2f, "con su valor a un lado");
        assertTrue(valor[0] > sia[0] && valor[0] < dondeEsta(f, "TIPO DE BIEN")[0]);
    }

    @Test void sinClaveSiacor_laFichaDiceRaya() throws Exception {
        assertTrue(textoDe(service.exportFichaTecnica(activo, List.of())).contains("CLAVE SIACOR —"));
    }

    /** All the text, one space between pieces: the extractor puts a label and its value, a point
     *  apart in height, on one line or on two depending on where the row falls on the sheet. */
    private static String textoDe(File f) throws Exception {
        StringBuilder texto = new StringBuilder();
        try (var pdf = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(f))) {
            for (int i = 1; i <= pdf.getNumberOfPages(); i++)
                texto.append(com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor.getTextFromPage(pdf.getPage(i))).append('\n');
        }
        return texto.toString().replaceAll("\\s+", " ");
    }

    /** x and y (from the bottom) where {@code buscado} is written on the first page. */
    private static float[] dondeEsta(File f, String buscado) throws Exception {
        float[][] hallado = {null};
        try (var pdf = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(f))) {
            new com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor(new com.itextpdf.kernel.pdf.canvas.parser.listener.IEventListener() {
                @Override public void eventOccurred(com.itextpdf.kernel.pdf.canvas.parser.data.IEventData data,
                                                    com.itextpdf.kernel.pdf.canvas.parser.EventType type) {
                    var t = (com.itextpdf.kernel.pdf.canvas.parser.data.TextRenderInfo) data;
                    if (hallado[0] == null && t.getText().trim().equals(buscado)) {
                        var v = t.getBaseline().getStartPoint();
                        hallado[0] = new float[]{v.get(0), v.get(1)};
                    }
                }
                @Override public java.util.Set<com.itextpdf.kernel.pdf.canvas.parser.EventType> getSupportedEvents() {
                    return java.util.Set.of(com.itextpdf.kernel.pdf.canvas.parser.EventType.RENDER_TEXT);
                }
            }).processPageContent(pdf.getFirstPage());
        }
        assertNotNull(hallado[0], "no está «" + buscado + "» en la ficha");
        return hallado[0];
    }

    // ── exportFichasTecnicasMasivas(List<Producto>, MovimientoService) ────────

    @Test void exportFichasTecnicasMasivas_conVariosBienes_createsNonEmptyFile() throws Exception {
        when(mockMovimientoRepo.findByProductoIds(anyList())).thenReturn(Map.of(
            "p-01", List.of(buildMovimiento())
        ));

        File file = service.exportFichasTecnicasMasivas(
            List.of(activo, agotado, bajoStock), movimientoService);

        assertFileProduced(file, ".pdf");
    }

    @Test void exportFichasTecnicasMasivas_sinMovimientos_createsNonEmptyFile() throws Exception {
        when(mockMovimientoRepo.findByProductoIds(anyList())).thenReturn(Map.of());

        File file = service.exportFichasTecnicasMasivas(List.of(activo, agotado), movimientoService);

        assertFileProduced(file, ".pdf");
    }

    @Test void exportFichasTecnicasMasivas_listaVacia_lanzaIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
            () -> service.exportFichasTecnicasMasivas(List.of(), movimientoService));
    }

    @Test void exportFichasTecnicasMasivas_listaNull_lanzaIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
            () -> service.exportFichasTecnicasMasivas(null, movimientoService));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static Movimiento buildMovimiento() {
        Movimiento m = new Movimiento();
        m.setTipo(TipoMovimiento.ENTRADA); m.setCantidad(5);
        m.setStockAnterior(0); m.setStockNuevo(5);
        m.setMotivo("Compra inicial"); m.setProductoNombre("Laptop HP Elite");
        m.setUsuarioNombre("Admin Test"); m.setCreadoEn(LocalDateTime.now());
        return m;
    }

    private static void assertFileProduced(File file, String expectedExtension) {
        assertNotNull(file);
        assertTrue(file.exists(), "El archivo debe existir: " + file.getAbsolutePath());
        assertTrue(file.length() > 0, "El archivo no debe estar vacío");
        assertTrue(file.getName().endsWith(expectedExtension),
            "Se esperaba extensión " + expectedExtension + " pero fue: " + file.getName());
    }
}
