package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoRepository;
import com.sibim.repository.ResguardoRepository;
import com.sibim.service.ProductoService;
import com.sibim.service.ResguardoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** What Patrimonio asked on 2-dic-2026 (11:30): the cilindraje of the vehicles, erasing a bien
 *  registered by mistake and the resguardo with photographs, against PostgreSQL. */
class PedidosDePatrimonioIntegrationTest extends IntegrationTestBase {

    private static final String AREA = "Tesorería Municipal";
    private final ProductoRepository productos = new ProductoRepository();
    private final ProductoService service = new ProductoService();
    private final ResguardoRepository resguardos = new ResguardoRepository();

    @BeforeEach
    void categoria() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES ('cat-pp', 'Muebles de prueba', '#6366F1')")) {
            ps.executeUpdate();
        }
    }

    private Producto bien(String id, String codigo) throws Exception {
        Producto p = new Producto();
        p.setId(id); p.setNombre("BIEN " + id); p.setCodigo(codigo); p.setCategoriaId("cat-pp");
        p.setPrecioCompra(BigDecimal.TEN); p.setPrecioVenta(BigDecimal.TEN);
        p.setStockActual(1); p.setStockMinimo(0); p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA); p.setArea(AREA);
        productos.saveOnline(p);
        return productos.findById(id).orElseThrow();
    }

    @Test
    void elCilindrajeSeGuardaYSeLee() throws Exception {
        Producto p = bien("v1", "TES/990");
        p.setCilindraje("6 CIL.");
        productos.saveOnline(p);
        assertEquals("6 CIL.", productos.findById("v1").orElseThrow().getCilindraje());
    }

    @Test
    void borrarUnBienRegistradoPorError_loSacaDeSuResguardo() throws Exception {
        Producto a = bien("a", "TES/991"), b = bien("b", "TES/992");
        Resguardo r = new Resguardo();
        r.setResguardanteNombre("PERSONA DE PRUEBA"); r.setResguardanteArea(AREA);
        r.setItems(new java.util.ArrayList<>(List.of(ResguardoService.renglon(a), ResguardoService.renglon(b))));
        Resguardo guardado = resguardos.saveOnline(r);

        service.borrarPorError(a);

        assertTrue(productos.findById("a").isEmpty());
        Resguardo queda = resguardos.findById(guardado.getId());
        assertEquals(List.of("TES/992"), queda.getItems().stream().map(i -> i.getProductoCodigo()).toList());
        assertTrue(queda.getObservaciones().contains("Se registró por error"), queda.getObservaciones());
    }

    @Test
    void unBienViejoNoSeBorra_seDaDeBaja() throws Exception {
        Producto p = bien("c", "TES/993");
        assertNull(ProductoService.porQueNoSeBorra(p, LocalDateTime.now()));
        assertNotNull(ProductoService.porQueNoSeBorra(p, LocalDateTime.now().plusDays(ProductoService.DIAS_PARA_BORRAR + 1)));
        p.setFechaBaja(java.time.LocalDate.now());
        assertNotNull(ProductoService.porQueNoSeBorra(p, LocalDateTime.now()));
    }

    @Test
    void elResguardoConFotografias_sinFotoLoDice() throws Exception {
        Producto a = bien("f", "TES/994");
        Resguardo r = new Resguardo();
        r.setResguardanteNombre("PERSONA DE PRUEBA"); r.setResguardanteArea(AREA);
        r.setItems(new java.util.ArrayList<>(List.of(ResguardoService.renglon(a))));
        Resguardo guardado = resguardos.saveOnline(r);

        File pdf = new ResguardoService().exportarPdfConFotos(resguardos.findById(guardado.getId()));
        try (var d = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(pdf))) {
            String texto = com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor.getTextFromPage(d.getPage(1));
            assertTrue(texto.contains("CON FOTOGRAFÍAS"), texto);
            assertTrue(texto.contains("Sin fotografía registrada"));
            assertTrue(texto.contains("RECIBE / RESGUARDANTE"), "con sus firmas");
        }
    }
}
