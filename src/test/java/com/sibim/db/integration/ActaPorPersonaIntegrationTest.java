package com.sibim.db.integration;

import com.sibim.model.ActaEntregaRecepcion;
import com.sibim.model.ActaItem;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ActaRepository;
import com.sibim.repository.ProductoRepository;
import com.sibim.repository.ResguardoRepository;
import com.sibim.service.ActaService;
import com.sibim.service.ResguardoService;
import com.sibim.service.TitularesArea;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The acta de entrega-recepción of one person, of one área and of the municipio, keeping what was
 *  handed over (V38, 2-dic-2026), against PostgreSQL. */
class ActaPorPersonaIntegrationTest extends IntegrationTestBase {

    private static final String AREA = "Tesorería Municipal";
    private static final String SE_VA = "PERSONA QUE SE VA", RECIBE = "PERSONA QUE RECIBE";
    private final ProductoRepository productos = new ProductoRepository();
    private final ResguardoRepository resguardos = new ResguardoRepository();
    private final ActaService actas = new ActaService();

    @BeforeEach
    void categoria() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES ('cat-acta', 'Muebles de prueba', '#6366F1')")) {
            ps.executeUpdate();
        }
    }

    private Producto bien(String id, String codigo, String quien) throws Exception {
        Producto p = new Producto();
        p.setId(id); p.setNombre("BIEN " + id); p.setCodigo(codigo); p.setCategoriaId("cat-acta");
        p.setPrecioCompra(new BigDecimal("100.00")); p.setPrecioVenta(new BigDecimal("100.00"));
        p.setStockActual(1); p.setStockMinimo(0); p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA); p.setArea(AREA); p.setResguardante(quien);
        productos.saveOnline(p);
        return productos.findById(id).orElseThrow();
    }

    private Resguardo resguardo(String quien, Producto... bienes) throws Exception {
        Resguardo r = new Resguardo();
        r.setResguardanteNombre(quien); r.setResguardanteCargo("ASESOR TECNICO"); r.setResguardanteArea(AREA);
        r.setItems(new java.util.ArrayList<>(java.util.Arrays.stream(bienes).map(ResguardoService::renglon).toList()));
        return resguardos.findById(resguardos.saveOnline(r).getId());
    }

    @Test
    void dePersona_guardaLoEntregado_yPasaSusResguardos() throws Exception {
        Producto a = bien("a", "TES/801", SE_VA), b = bien("b", "TES/802", SE_VA), suelto = bien("c", "TES/803", SE_VA);
        Resguardo suyo = resguardo(SE_VA, a, b);

        ActaService.Entrega e = actas.entregaDePersona(SE_VA, "ASESOR TECNICO", RECIBE, "AUXILIAR", "Renuncia",
            LocalDate.now(), null, true, false);

        ActaEntregaRecepcion acta = e.acta();
        assertEquals(ActaEntregaRecepcion.PERSONA, acta.getAlcance());
        assertEquals(3, acta.getTotalBienes());
        List<ActaItem> items = new ActaRepository().findItems(acta.getId());
        assertEquals(List.of("TES/801", "TES/802", "TES/803"), items.stream().map(ActaItem::getCodigo).toList());
        assertEquals(suyo.getNumero(), items.get(0).getResguardo(), "dice en qué resguardo estaba");
        assertNull(items.get(2).getResguardo(), "el suelto no estaba en ninguno");
        assertEquals(SE_VA, items.get(0).getResguardante());

        assertEquals("CANCELADO", resguardos.findById(suyo.getId()).getEstado());
        assertEquals(1, e.resguardos().size());
        assertEquals(1, e.sinResguardo());
        for (String id : List.of("a", "b", "c"))
            assertTrue(ResguardoService.mismaPersona(productos.findById(id).orElseThrow().getResguardante(), RECIBE));

        // Reprinted later, it says what was handed over that day, not what there is now.
        var pdf = actas.exportarPdf(new ActaService().getAll().stream().filter(x -> x.getId().equals(acta.getId())).findFirst().orElseThrow());
        try (var d = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(pdf))) {
            String texto = com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor.getTextFromPage(d.getPage(1));
            assertTrue(texto.contains("BIENES A CARGO DE " + SE_VA), texto);
            assertTrue(texto.contains(suyo.getNumero()));
            assertFalse(texto.contains("antes de que SIBIM guardara"));
        }
    }

    @Test
    void dePersona_comoEncargado() throws Exception {
        Producto a = bien("a", "TES/811", SE_VA);
        resguardo(SE_VA, a);
        resguardo(RECIBE, bien("propio", "TES/812", RECIBE));

        ActaService.Entrega e = actas.entregaDePersona(SE_VA, null, RECIBE, "SECRETARIO", "Renuncia", LocalDate.now(), null, true, true);

        Resguardo encargado = resguardos.findById(e.resguardos().get(0).getId());
        assertEquals("ENCARGADO (ASESOR TECNICO)", encargado.getResguardanteCargo());
        assertTrue(encargado.getItems().stream().allMatch(ResguardoItem::isTemporal));
        assertEquals(1, encargado.getItems().size(), "lo suyo no se junta");
    }

    @Test
    void dePersona_sinPasarResguardos_soloElActa() throws Exception {
        Producto a = bien("a", "TES/821", SE_VA);
        Resguardo suyo = resguardo(SE_VA, a);
        ActaService.Entrega e = actas.entregaDePersona(SE_VA, null, RECIBE, null, null, LocalDate.now(), null, false, false);
        assertEquals(1, e.acta().getTotalBienes());
        assertTrue(resguardos.findById(suyo.getId()).isActivo(), "sin «Pasar» nada cambia de manos");
        assertThrows(IllegalArgumentException.class,
            () -> actas.entregaDePersona("NADIE CON BIENES", null, RECIBE, null, null, LocalDate.now(), null, true, false));
        assertThrows(IllegalArgumentException.class,
            () -> actas.entregaDePersona(SE_VA, null, " persona que se va ", null, null, LocalDate.now(), null, true, false));
    }

    @Test
    void deArea_cambiaElTitular_yDelMunicipioGuardaTodo() throws Exception {
        bien("a", "TES/831", null);
        bien("b", "TES/832", SE_VA);
        ActaEntregaRecepcion area = actas.entregaDeArea(AREA, "TITULAR QUE SE VA", "TESORERO", "TITULAR QUE LLEGA", "TESORERA",
            null, LocalDate.now(), null, true);
        assertEquals(ActaEntregaRecepcion.AREA, area.getAlcance());
        assertEquals(2, area.getTotalBienes());
        assertEquals("Cambio de titular", area.getMotivo());
        assertEquals("TITULAR QUE LLEGA", TitularesArea.todos(new com.sibim.repository.ConfiguracionRepository()).get(AREA));

        ActaEntregaRecepcion todo = actas.generar("PRESIDENTE QUE SE VA", null, "PRESIDENTE QUE LLEGA", null, LocalDate.now(), null);
        assertEquals(2, new ActaRepository().findItems(todo.getId()).size());
        assertEquals("Todo el municipio", todo.deQue());
    }

    @Test
    void unaActaDeAntes_seReimprimeDiciendoloQueEs() throws Exception {
        bien("a", "TES/841", null);
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO actas_entrega_recepcion (id, numero, admin_saliente, admin_entrante, fecha_entrega, total_bienes, valor_total)"
                    + " VALUES ('vieja', 'AER-2026-000099', 'ALGUIEN', 'OTRO', CURRENT_DATE - 30, 1, 0)")) {
            ps.executeUpdate();
        }
        ActaEntregaRecepcion vieja = actas.getAll().stream().filter(x -> "vieja".equals(x.getId())).findFirst().orElseThrow();
        assertEquals(ActaEntregaRecepcion.MUNICIPIO, vieja.getAlcance());
        try (var d = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(actas.exportarPdf(vieja)))) {
            assertTrue(com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor.getTextFromPage(d.getPage(1))
                .contains("antes de que SIBIM guardara"));
        }
    }
}
