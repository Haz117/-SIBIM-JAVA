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

    /** 10-dic-2026: it left its resguardo in one transaction and the inventory in another; a
     *  connection lost between the two left it out of its resguardo and still in the inventory. */
    @Test
    void siNoSePuedeBorrar_siguePuestoEnSuResguardo() throws Exception {
        Producto a = bien("g", "TES/996"), b = bien("h", "TES/997");
        Resguardo r = new Resguardo();
        r.setResguardanteNombre("PERSONA DE PRUEBA"); r.setResguardanteArea(AREA);
        r.setItems(new java.util.ArrayList<>(List.of(ResguardoService.renglon(a), ResguardoService.renglon(b))));
        Resguardo guardado = resguardos.saveOnline(r);
        try (Connection c = getConnection(); var st = c.createStatement()) {
            // Something the erase does not clear: the database refuses at the very end.
            st.execute("CREATE TABLE prueba_lo_detiene (producto_id VARCHAR REFERENCES products(id))");
            st.execute("INSERT INTO prueba_lo_detiene VALUES ('g')");
        }
        try {
            assertThrows(Exception.class, () -> service.borrarPorError(a));
            assertTrue(productos.findById("g").isPresent(), "sigue en el inventario");
            Resguardo queda = resguardos.findById(guardado.getId());
            assertEquals(List.of("TES/996", "TES/997"), queda.getItems().stream().map(i -> i.getProductoCodigo()).sorted().toList(),
                "y sigue en su resguardo");
            assertFalse(java.util.Objects.requireNonNullElse(queda.getObservaciones(), "").contains("Se registró por error"));
            assertNotNull(productos.findById("g").orElseThrow().getResguardante(), "con su resguardante");
        } finally {
            try (Connection c = getConnection(); var st = c.createStatement()) {
                st.execute("DROP TABLE prueba_lo_detiene");
            }
        }
    }

    /** 10-dic-2026: «que se pueda borrar siempre»: a bien registered a year ago, already moved
     *  and lent, goes with its historial; one dado de baja stays. */
    @Test
    void unBienViejoConHistorial_tambienSeBorra() throws Exception {
        Producto p = bien("c", "TES/993");
        try (Connection c = getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE products SET created_at = NOW() - INTERVAL '400 days' WHERE id = 'c'")) {
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO movements (id, producto_id, tipo, cantidad, stock_anterior, stock_nuevo, usuario_nombre) "
                        + "VALUES ('m1', 'c', 'transferencia', 1, 1, 1, 'PRUEBA'), ('m2', 'c', 'ajuste', 1, 1, 1, 'PRUEBA')")) {
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO prestamos (id, numero, producto_id, producto_nombre, area_origen, area_destino, "
                        + "responsable_nombre, fecha_devolucion_prevista, estado) "
                        + "VALUES ('pr1', 'PRE-PRUEBA-1', 'c', 'BIEN c', 'Tesorería Municipal', 'Contraloría', 'PRUEBA', CURRENT_DATE, 'DEVUELTO')")) {
                ps.executeUpdate();
            }
        }
        Producto viejo = productos.findById("c").orElseThrow();
        assertTrue(viejo.getCreadoEn().isBefore(LocalDateTime.now().minusDays(300)));
        assertNull(ProductoService.porQueNoSeBorra(viejo));
        var antes = service.historialDe(viejo);
        assertEquals(2, antes.movimientos());
        assertEquals(1, antes.prestamos());
        String aviso = ProductoService.avisoDeBorrar(viejo, antes);
        assertTrue(aviso.contains("Se registró el " + com.sibim.util.FormatUtils.formatDate(viejo.getCreadoEn().toLocalDate())), aviso);
        assertTrue(aviso.contains("Se borra con él su historial: 2 movimientos, 1 préstamo."), aviso);
        assertTrue(aviso.contains("TES/993 queda libre: lo toma el siguiente bien que entre a " + AREA), aviso);
        Producto nuevo = bien("e", "TES/998");
        assertTrue(ProductoService.avisoDeBorrar(nuevo, service.historialDe(nuevo)).contains("No tiene historial."));

        var fue = service.borrarPorError(viejo);

        assertTrue(productos.findById("c").isEmpty());
        assertEquals(2, fue.movimientos());
        assertEquals(1, fue.prestamos());
        assertEquals(" · con su historial: 2 movimientos, 1 préstamo", ProductoService.historialBorrado(fue));
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT (SELECT COUNT(*) FROM movements WHERE producto_id = 'c') + (SELECT COUNT(*) FROM prestamos WHERE producto_id = 'c')");
             var rs = ps.executeQuery()) {
            rs.next();
            assertEquals(0, rs.getInt(1));
        }

        Producto deBaja = bien("d", "TES/995");
        deBaja.setFechaBaja(java.time.LocalDate.now());
        assertNotNull(ProductoService.porQueNoSeBorra(deBaja));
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
