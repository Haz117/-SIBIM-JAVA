package com.sibim.db.integration;

import com.sibim.model.Comodato;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoRepository;
import com.sibim.service.ComodatoService;
import com.sibim.service.PrestamoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Préstamos y comodatos de varios bienes a la vez, Ampliar plazo y Deshacer (2-dic-2026),
 *  against a real database. */
class PrestamosVariosIntegrationTest extends IntegrationTestBase {

    private static final String TESORERIA = "Tesorería Municipal";
    private static final String DESPACHO  = "Despacho de Presidencia";
    private final ProductoRepository productos = new ProductoRepository();
    private final PrestamoService prestamos = new PrestamoService();
    private final ComodatoService comodatos = new ComodatoService();

    @BeforeEach
    void tresSillas() throws SQLException {
        try (Connection c = getConnection();
             PreparedStatement ps = c.prepareStatement(
                 "INSERT INTO categories (id, nombre, color) VALUES ('cat-sillas', 'Mobiliario', '#3B82F6')")) {
            ps.executeUpdate();
        }
        for (int i = 1; i <= 3; i++) productos.saveOnline(silla("silla-" + i, "TES/7" + i, "SILLA DE VISITA " + i));
    }

    private static Producto silla(String id, String codigo, String nombre) {
        Producto p = new Producto();
        p.setId(id);
        p.setNombre(nombre);
        p.setCodigo(codigo);
        p.setCategoriaId("cat-sillas");
        p.setPrecioCompra(new BigDecimal("950.00"));
        p.setPrecioVenta(new BigDecimal("950.00"));
        p.setStockActual(1);
        p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.fromCodigo("pieza"));
        p.setArea(TESORERIA);
        return p;
    }

    private Prestamo de(String id) throws SQLException {
        return prestamos.getAll().stream().filter(p -> p.getId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void variosBienes_unFolioCadaUno_yUnSoloPdf() throws Exception {
        List<Prestamo> hechos = prestamos.crearVarios(List.of("silla-1", "silla-2", "silla-3"), DESPACHO,
            "Persona de prueba", "Auxiliar", "Evento", LocalDate.now().plusWeeks(1));
        assertEquals(3, hechos.size());
        assertEquals(3, hechos.stream().map(Prestamo::getNumero).distinct().count());
        var pdf = prestamos.exportarPdf(hechos);
        // Registered together: one comprobante with the three bienes, each with its folio (2-dic-2026).
        try (var doc = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(pdf.getAbsolutePath()))) {
            StringBuilder texto = new StringBuilder();
            for (int i = 1; i <= doc.getNumberOfPages(); i++)
                texto.append(com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor.getTextFromPage(doc.getPage(i)));
            for (Prestamo p : hechos) assertTrue(texto.toString().contains(p.getNumero()), p.getNumero());
            assertTrue(texto.toString().contains("3 BIENES"));
            assertTrue(texto.toString().contains("RECIBE DE REGRESO"), "con su lugar para la devolución");
        }
        // Registered apart (another person): one comprobante each, in one file.
        productos.saveOnline(silla("silla-4", "TES/74", "SILLA DE VISITA 4"));
        List<Prestamo> otro = prestamos.crearVarios(List.of("silla-4"), DESPACHO, "Otra persona", null, null, LocalDate.now().plusWeeks(2));
        java.util.List<Prestamo> mezcla = new java.util.ArrayList<>(hechos);
        mezcla.addAll(otro);
        try (var doc = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(prestamos.exportarPdf(mezcla).getAbsolutePath()))) {
            assertTrue(doc.getNumberOfPages() >= 2);
        }
        assertTrue(Files.size(pdf.toPath()) > 1000);
    }

    @Test
    void siUnoNoSePuede_noSeRegistraNinguno() throws Exception {
        prestamos.crear("silla-2", DESPACHO, "Otra persona", null, null, LocalDate.now().plusDays(3));
        Exception e = assertThrows(Exception.class, () -> prestamos.crearVarios(List.of("silla-1", "silla-2", "silla-3"),
            DESPACHO, "Persona de prueba", null, null, LocalDate.now().plusWeeks(1)));
        assertTrue(e.getMessage().contains("préstamo activo"), e.getMessage());
        assertEquals(1, prestamos.getAll().size(), "silla-1 no se quedó prestada a medias");
    }

    @Test
    void deshacerElRegistro_lasQuita() throws Exception {
        List<Prestamo> hechos = prestamos.crearVarios(List.of("silla-1", "silla-2"), DESPACHO, "Persona de prueba", null, null,
            LocalDate.now().plusWeeks(1));
        prestamos.quitarRecienRegistrados(hechos);
        assertTrue(prestamos.getAll().isEmpty());
        assertNotNull(prestamos.crear("silla-1", DESPACHO, "Persona de prueba", null, null, LocalDate.now().plusDays(2)),
            "quitado, el bien se puede volver a prestar");
    }

    @Test
    void ampliarPlazo_vuelveActivoAUnVencido_yDeshacerLoRegresa() throws Exception {
        Prestamo p = prestamos.crear("silla-1", DESPACHO, "Persona de prueba", null, null, LocalDate.now().plusDays(2));
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE prestamos SET fecha_prestamo = CURRENT_DATE - 10, fecha_devolucion_prevista = CURRENT_DATE - 3 WHERE id = ?")) {
            ps.setString(1, p.getId());
            ps.executeUpdate();
        }
        prestamos.actualizarVencidos();
        Prestamo vencido = de(p.getId());
        assertEquals(Prestamo.ESTADO_VENCIDO, vencido.getEstado());

        prestamos.ampliar(vencido, LocalDate.now().plusWeeks(2));
        assertEquals(Prestamo.ESTADO_ACTIVO, de(p.getId()).getEstado());
        assertEquals(LocalDate.now().plusWeeks(2), de(p.getId()).getFechaDevolucionPrevista());

        prestamos.deshacerAmpliacion(vencido);
        assertEquals(Prestamo.ESTADO_VENCIDO, de(p.getId()).getEstado(), "vuelve a su fecha, que ya pasó");
        assertThrows(IllegalArgumentException.class, () -> prestamos.ampliar(vencido, LocalDate.now()));
    }

    @Test
    void deshacerLaDevolucion_loAbreOtraVez() throws Exception {
        Prestamo p = prestamos.crear("silla-1", DESPACHO, "Persona de prueba", null, null, LocalDate.now().plusDays(2));
        prestamos.devolver(p.getId(), LocalDate.now());
        assertEquals(Prestamo.ESTADO_DEVUELTO, de(p.getId()).getEstado());
        prestamos.deshacerDevolucion(de(p.getId()));
        Prestamo otraVez = de(p.getId());
        assertEquals(Prestamo.ESTADO_ACTIVO, otraVez.getEstado());
        assertNull(otraVez.getFechaDevolucionReal());
    }

    @Test
    void comodato_varios_ampliar_concluir_yDeshacer() throws Exception {
        List<Comodato> hechos = comodatos.crearVarios(List.of("silla-1", "silla-2"), "Escuela de prueba", "Director de prueba",
            null, null, null, null, LocalDate.now(), LocalDate.now().plusMonths(1));
        assertEquals(2, hechos.size());
        Comodato c = hechos.get(0);

        comodatos.ampliar(c, LocalDate.now().plusMonths(6));
        Comodato ampliado = comodatos.getAll().stream().filter(x -> x.getId().equals(c.getId())).findFirst().orElseThrow();
        assertEquals(LocalDate.now().plusMonths(6), ampliado.getFechaFin());
        comodatos.deshacerAmpliacion(c);

        comodatos.concluir(c.getId(), LocalDate.now());
        comodatos.deshacerCierre(c);
        Comodato reabierto = comodatos.getAll().stream().filter(x -> x.getId().equals(c.getId())).findFirst().orElseThrow();
        assertEquals(Comodato.ESTADO_VIGENTE, reabierto.getEstado());
        assertNull(reabierto.getFechaDevolucionReal());
        assertEquals(LocalDate.now().plusMonths(1), reabierto.getFechaFin(), "Deshacer regresó la fecha de antes");

        comodatos.quitarRecienRegistrados(hechos);
        assertTrue(comodatos.getAll().isEmpty());
    }

    @Test
    void comodato_deUnBienConNombreDeMasDe200Letras() throws Exception {
        productos.saveOnline(silla("largo", "TES/99", "MODULO ".repeat(70).trim()));
        Comodato c = comodatos.crear("largo", "Escuela de prueba", "Director de prueba", null, null, null, null,
            LocalDate.now(), null);
        Comodato guardado = comodatos.getAll().stream().filter(x -> x.getId().equals(c.getId())).findFirst().orElseThrow();
        assertEquals(200, guardado.getProductoNombre().length());
        assertTrue(guardado.getProductoNombre().endsWith("…"));
    }
}
