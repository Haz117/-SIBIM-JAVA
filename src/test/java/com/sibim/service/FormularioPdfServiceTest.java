package com.sibim.service;

import com.sibim.db.DatabaseConfig;
import com.sibim.db.DemoDataStore;
import com.sibim.model.FormularioPdf;
import com.sibim.model.Producto;
import com.sibim.repository.FormularioPdfRepository;
import com.sibim.session.SessionManager;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 10-dic-2026: «agrega PDF con campos AcroForms (como para trámites); el objetivo es llenar los
 *  PDF desde el sistema». Demo mode: the forms live in memory. */
class FormularioPdfServiceTest {

    private final FormularioPdfService service = new FormularioPdfService();

    @BeforeEach
    void demo() {
        DatabaseConfig.setDemoMode(true);
        FormularioPdfRepository.reiniciarDemo();
        SessionManager.setCurrentUser(DemoDataStore.findUserByUsername("superusuario").orElseThrow());
    }

    @AfterEach
    void fin() {
        FormularioPdfRepository.reiniciarDemo();
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    @Test
    void leeLosCamposEnOrden_yProponeQueLlevaCadaUno() throws Exception {
        List<FormularioPdfService.Campo> campos = FormularioPdfService.leerCampos(FormularioDePrueba.crear());

        assertEquals(List.of("Descripcion del bien", "No_Serie", "Text3", "Estado del bien", "Funciona", "Fecha", "Firma del solicitante"),
            campos.stream().map(FormularioPdfService.Campo::nombre).toList(), "de arriba abajo");
        assertEquals("Marca del equipo", campos.get(2).titulo(), "su descripción cuando la tiene");
        assertEquals("No Serie", campos.get(1).titulo());
        assertEquals(FormularioPdfService.Tipo.LISTA, campos.get(3).tipo());
        assertEquals(List.of("Bueno", "Regular", "Malo"), campos.get(3).opciones());
        assertEquals(FormularioPdfService.Tipo.CASILLA, campos.get(4).tipo());
        assertFalse(campos.get(6).seLlena(), "una firma no se llena");

        Map<String, String> propuesta = FormularioPdfService.sugerir(campos);
        assertEquals("nombre", propuesta.get("Descripcion del bien"));
        assertEquals("numero_serie", propuesta.get("No_Serie"));
        assertEquals("marca", propuesta.get("Text3"), "por su descripción: el nombre no dice nada");
        assertEquals("estado_fisico", propuesta.get("Estado del bien"));
        assertEquals("", propuesta.get("Funciona"), "una casilla no se adivina");
        assertEquals("fecha_hoy", propuesta.get("Fecha"));
        assertEquals("", propuesta.get("Firma del solicitante"));
    }

    @Test
    void unPdfSinCampos_loDiceClaro(@TempDir Path dir) throws Exception {
        File sinCampos = new ReporteSolicitudBajaService().exportSolicitudBaja(List.of(bien("TES/01", "Silla", "S1")));
        var e = assertThrows(ProductoService.ValidationException.class,
            () -> FormularioPdfService.leerCampos(Files.readAllBytes(sinCampos.toPath())));
        assertTrue(e.getMessage().contains("no tiene campos para llenar"), e.getMessage());
        assertThrows(ProductoService.ValidationException.class, () -> FormularioPdfService.leerCampos("no es pdf".getBytes()));
    }

    @Test
    void llenaUnaCopiaPorBien_conSusCamposAparte(@TempDir Path dir) throws Exception {
        FormularioPdf f = service.agregar(archivo(dir), null);
        assertEquals("Tramite de prueba", f.getNombre(), "el nombre del archivo");
        f.getCampos().put("Funciona", "=Sí");
        service.guardar(f);

        Producto a = bien("TES/01", "Silla secretarial", "SER-AAA");
        a.setEstadoFisico("REGULAR");
        Producto b = bien("TES/02", "Escritorio en L", "SER-BBB");
        FormularioPdf leido = service.todos().get(0);
        assertNull(leido.getArchivo(), "la lista no trae los PDF");
        File lleno = service.llenar(leido, List.of(a, b), true);

        try (PDDocument d = Loader.loadPDF(lleno)) {
            assertEquals(2, d.getNumberOfPages());
            PDAcroForm form = d.getDocumentCatalog().getAcroForm();
            assertEquals("SER-AAA", form.getField("No_Serie_1").getValueAsString());
            assertEquals("SER-BBB", form.getField("No_Serie_2").getValueAsString());
            assertEquals("Silla secretarial", form.getField("Descripcion del bien_1").getValueAsString());
            assertEquals(List.of("Regular"), ((org.apache.pdfbox.pdmodel.interactive.form.PDChoice) form.getField("Estado del bien_1")).getValue(),
                "la opción de la lista que es");
            assertTrue(((PDCheckBox) form.getField("Funciona_2")).isChecked(), "texto fijo «Sí» marca la casilla");
            assertFalse(form.getField("Fecha_1").getValueAsString().isBlank());
            assertNull(form.getField("No_Serie"), "cada copia con sus campos");
        }
    }

    @Test
    void paraImprimir_losValoresQuedanEnLaHoja(@TempDir Path dir) throws Exception {
        FormularioPdf f = service.agregar(archivo(dir), "Solicitud de placas");
        File lleno = service.llenar(f, List.of(bien("TES/03", "Camioneta Nissan", "3N6AD33A")), false);
        try (PDDocument d = Loader.loadPDF(lleno)) {
            PDAcroForm form = d.getDocumentCatalog().getAcroForm();
            assertTrue(form == null || form.getFields().isEmpty(), "ya sin campos");
            String texto = new PDFTextStripper().getText(d);
            assertTrue(texto.contains("3N6AD33A"), texto);
            assertTrue(texto.contains("Camioneta Nissan"), texto);
        }
    }

    @Test
    void sinBienes_unaCopiaConLosDatosDelMunicipio(@TempDir Path dir) throws Exception {
        FormularioPdf f = service.agregar(archivo(dir), "Otro");
        f.getCampos().put("Descripcion del bien", "=TEXTO QUE SIEMPRE VA");
        File lleno = service.llenar(f, List.of(), true);
        try (PDDocument d = Loader.loadPDF(lleno)) {
            PDAcroForm form = d.getDocumentCatalog().getAcroForm();
            assertEquals("TEXTO QUE SIEMPRE VA", form.getField("Descripcion del bien").getValueAsString());
            assertEquals("", form.getField("No_Serie").getValueAsString(), "sin bien, sin serie");
        }
    }

    @Test
    void soloRecursosMateriales_agregaYCambia(@TempDir Path dir) throws Exception {
        FormularioPdf f = service.agregar(archivo(dir), "Uno");
        var direccion = DemoDataStore.findUserByUsername("direccion.demo").orElseThrow();
        SessionManager.setCurrentUser(direccion);
        assertThrows(ProductoService.ValidationException.class, () -> service.agregar(archivo(dir), "Dos"));
        assertThrows(ProductoService.ValidationException.class, () -> service.guardar(f));
        assertThrows(ProductoService.ValidationException.class, () -> service.quitar(f));
        assertNotNull(service.llenar(f, List.of(), true), "llenarlo sí puede");
    }

    @Test
    void dosConElMismoNombre_no(@TempDir Path dir) throws Exception {
        service.agregar(archivo(dir), "Solicitud de placas");
        var e = assertThrows(ProductoService.ValidationException.class, () -> service.agregar(archivo(dir), "solicitud  de PLACAS"));
        assertTrue(e.getMessage().contains("Ya hay un formulario"), e.getMessage());
    }

    @Test
    void elValorDeCadaRegla() {
        Producto p = bien("TES/04", "Impresora", "IMP-1");
        p.setPrecioCompra(new BigDecimal("1500")); p.setPrecioVenta(new BigDecimal("1500"));
        assertEquals("TES/04", service.valor("codigo", p));
        assertEquals("TEXTO", service.valor("=TEXTO", p));
        assertNull(service.valor("=", p));
        assertNull(service.valor("", p));
        assertNull(service.valor("numero_serie", null), "sin bien");
        assertEquals("$1,500.00", service.valor("costo", p));
        assertNull(service.valor("no-existe", p));
        assertTrue(FormularioPdfService.verdadero("Sí"));
        assertFalse(FormularioPdfService.verdadero("No"));
        assertEquals("No Serie", FormularioPdfService.legible("topmostSubform[0].Page1[0].No_Serie[0]"));
    }

    private static File archivo(Path dir) throws Exception {
        File f = dir.resolve("Tramite_de_prueba.pdf").toFile();
        Files.write(f.toPath(), FormularioDePrueba.crear());
        return f;
    }

    private static Producto bien(String codigo, String nombre, String serie) {
        Producto p = new Producto();
        p.setId("id-" + codigo); p.setCodigo(codigo); p.setNombre(nombre); p.setNumeroSerie(serie);
        p.setMarca("HP"); p.setArea("Tesorería Municipal"); p.setStockActual(1);
        return p;
    }
}
