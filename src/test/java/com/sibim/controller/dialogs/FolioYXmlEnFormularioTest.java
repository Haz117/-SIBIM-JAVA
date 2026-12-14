package com.sibim.controller.dialogs;

import com.sibim.model.Producto;
import com.sibim.util.FacturaXml;
import javafx.scene.Scene;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.testfx.framework.junit5.ApplicationTest;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The folio fiscal in the bien's form: an O is a zero as it is typed, and the factura's XML
 *  fills what the bien lacks (13 to 17-nov-2026: 34 of 308 folios typed by hand were left wrong). */
class FolioYXmlEnFormularioTest extends ApplicationTest {

    @Override
    public void start(Stage stage) {
        stage.setScene(new Scene(new StackPane(), 200, 100));
        stage.show();
    }

    private ProductoTabPatrimonioFields campos(Producto p) {
        ProductoTabPatrimonioFields[] f = new ProductoTabPatrimonioFields[1];
        interact(() -> f[0] = new ProductoTabPatrimonioFields(p, List.of(), List.of(), List.of(), List.of(), null));
        return f[0];
    }

    private static FacturaXml.Factura factura() throws Exception {
        return FacturaXml.leer(new ByteArrayInputStream(com.sibim.util.FacturaXmlTest.CFDI_40.strip().getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void alEscribir_laOEsCero_yLaIoLaLSonUno() {
        ProductoTabPatrimonioFields f = campos(null);
        interact(() -> f.fFolioFiscal.appendText("aaa1ec97-00b3-4co7-b2e2-e1a11491d3el"));
        assertEquals("AAA1EC97-00B3-4C07-B2E2-E1A11491D3E1", f.fFolioFiscal.getText());
    }

    @Test
    void elXml_llenaLoQueFalta_cambiaElFolioMalEscrito_yDiceLoQueDejo() throws Exception {
        Producto p = new Producto();
        p.setId("x"); p.setCodigo("TES/90"); p.setNombre("SILLA SEMI EJECUTIVA");
        p.setFolioFiscal("AAA1EC97-00B3-4C07-B2E2-E1A11491D3E");   // a character short
        p.setProveedor("OTRO PROVEEDOR");
        ProductoTabPatrimonioFields f = campos(p);
        TextField costo = new TextField("");

        interact(() -> f.aplicarFactura(unchecked(), costo, "SILLA SEMI EJECUTIVA", false));

        assertEquals("A1B2C3D4-0000-4000-8000-000000000001", f.fFolioFiscal.getText());
        assertEquals("A 667", f.fNumeroFactura.getText());
        assertEquals(LocalDate.of(2023, 12, 11), f.fFechaAdq.getValue());
        assertEquals("OTRO PROVEEDOR", f.fProveedor.getText(), "lo que ya tenía, se queda");
        assertEquals("2400.01", costo.getText(), "el concepto de la silla, con su IVA");
        assertTrue(f.lblXml.isVisible());
        assertTrue(f.lblXml.getText().startsWith("Del XML: folio fiscal, factura A 667, fecha 11/12/2023 y costo $2,400.01 con IVA."),
            f.lblXml.getText());
        assertTrue(f.lblXml.getText().contains("Se dejó como estaba el proveedor (la factura dice PAPELERÍA DE EJEMPLO SA DE CV)"),
            f.lblXml.getText());
    }

    @Test
    void sinSaberCualConcepto_noPoneCosto_niConOtraMoneda() throws Exception {
        assertNull(ProductoTabPatrimonioFields.conceptoDelBien(factura().conceptos(), "VENTILADOR DE TORRE"));
        assertEquals("ESCRITORIO EJECUTIVO EN L",
            ProductoTabPatrimonioFields.conceptoDelBien(factura().conceptos(), "Escritorio ejecutivo en L").descripcion());

        ProductoTabPatrimonioFields f = campos(null);
        TextField costo = new TextField("");
        var usd = FacturaXml.leer(new ByteArrayInputStream(com.sibim.util.FacturaXmlTest.CFDI_40.strip()
            .replace("Moneda=\"MXN\"", "Moneda=\"USD\"").getBytes(StandardCharsets.UTF_8)));
        interact(() -> f.aplicarFactura(usd, costo, "SILLA SEMI EJECUTIVA", false));
        assertEquals("", costo.getText());
        assertTrue(f.lblXml.getText().contains("el costo: la factura está en USD"), f.lblXml.getText());
    }

    @Test
    void alGuardar_soloPreguntaPorUnFolioMalEscritoNuevo() {
        assertTrue(ProductoDialogFactory.folioConfirmado("A1B2C3D4-0000-4000-8000-000000000001", null), "uno bien, no pregunta");
        assertTrue(ProductoDialogFactory.folioConfirmado("", null), "vacío, no pregunta");
        Producto p = new Producto();
        p.setFolioFiscal("AAA1EC97-00B3-4C07-B2E2-E1A11491D3E");
        assertTrue(ProductoDialogFactory.folioConfirmado("aaa1ec97-00b3-4c07-b2e2-e1a11491d3e", p), "el que ya tenía no se pregunta otra vez");
    }

    private static FacturaXml.Factura unchecked() {
        try { return factura(); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** 19-nov-2026: the facturas are in PDF. The folio, the fecha and the proveedor come from it;
     *  the costo per piece is typed, with the factura's total said as a reference. */
    @Test
    void elPdf_llenaFolioFechaYProveedor_yDiceElTotalParaElCosto() throws Exception {
        String texto = "Nombre emisor: PAPELERIA FICTICIA SA DE CV\nRFC emisor: PFI010101AB1\n"
            + "Folio fiscal: A0000000-0000-4000-8000-0000000000C1\nFecha de emisión: 2025-03-14T11:20:05\nTotal $1,160.00\n";
        FacturaXml.Factura pdf = com.sibim.util.FacturaPdf.leerTexto(texto, List.of(), List.of("PRUEBA"));
        ProductoTabPatrimonioFields f = campos(null);
        TextField costo = new TextField("");

        interact(() -> f.aplicarFactura(pdf, costo, "SILLA", false, "PDF"));

        assertEquals("A0000000-0000-4000-8000-0000000000C1", f.fFolioFiscal.getText());
        assertEquals(LocalDate.of(2025, 3, 14), f.fFechaAdq.getValue());
        assertEquals("PAPELERIA FICTICIA SA DE CV", f.fProveedor.getText());
        assertEquals("", costo.getText(), "el costo por pieza no sale del PDF");
        assertTrue(f.lblXml.getText().startsWith("Del PDF: folio fiscal, fecha 14/03/2025 y proveedor."), f.lblXml.getText());
        assertTrue(f.lblXml.getText().endsWith("El costo por pieza va a mano (el total de la factura es $1,160.00)."), f.lblXml.getText());
    }

    /** 14-dic-2026: the PDF was chosen twice, to read it and again in «Factura» to keep it. */
    @Test
    void elPdfLeido_quedaComoFacturaDelBien_yLoDice() throws Exception {
        String texto = "Nombre emisor: PAPELERIA FICTICIA SA DE CV\nRFC emisor: PFI010101AB1\n"
            + "Folio fiscal: A0000000-0000-4000-8000-0000000000C1\nFecha de emisión: 2025-03-14T11:20:05\nTotal $1,160.00\n";
        FacturaXml.Factura pdf = com.sibim.util.FacturaPdf.leerTexto(texto, List.of(), List.of("PRUEBA"));
        ProductoTabPatrimonioFields f = campos(null);

        interact(() -> f.aplicarPdf(pdf, new TextField("580"), "SILLA", false, true));
        assertTrue(f.lblXml.getText().endsWith("El PDF queda guardado en el bien."), f.lblXml.getText());

        interact(() -> f.aplicarPdf(pdf, new TextField("580"), "SILLA", false, false));
        assertFalse(f.lblXml.getText().contains("guardado"), "el bien ya tenía su factura: se queda la que tenía");
    }

    /** 6 to 18-nov-2026: 246 folios fiscales moved by hand from «Factura» to «Folio fiscal». */
    @Test
    void elFolioEnFactura_sePasaASuLugarConUnClic() {
        Producto p = new Producto();
        p.setId("p-folio"); p.setNombre("SILLA"); p.setCodigo("PRU/1");
        p.setNumeroFactura("a0000000-0000-4000-8000-000000000001");
        ProductoTabPatrimonioFields f = campos(p);
        assertTrue(f.lnkFolioALugar.isVisible());

        interact(f.lnkFolioALugar::fire);
        assertEquals("A0000000-0000-4000-8000-000000000001", f.fFolioFiscal.getText());
        assertEquals("", f.fNumeroFactura.getText());
        assertFalse(f.lnkFolioALugar.isVisible(), "ya está en su lugar");

        Producto conAmbos = new Producto();
        conAmbos.setId("p-ambos"); conAmbos.setNombre("SILLA"); conAmbos.setCodigo("PRU/2");
        conAmbos.setNumeroFactura("B 5630");
        assertFalse(campos(conAmbos).lnkFolioALugar.isVisible(), "un número de factura se queda");
    }

    /** 29-nov-2026: «A667» typed and, two minutes later, corrected to «A 667». */
    @Test
    void laFacturaTecleada_seEscribeConSuEspacio_yLaQueYaTeniaSeQueda() {
        Producto p = new Producto();
        p.setId("p-fac"); p.setNombre("SILLA"); p.setCodigo("PRU/3"); p.setNumeroFactura("CFDI905");
        ProductoTabPatrimonioFields f = campos(p);
        interact(f::escribirFactura);
        assertEquals("CFDI905", f.fNumeroFactura.getText(), "sin tocarla no cambia");
        interact(() -> { f.fNumeroFactura.setText("a667"); f.escribirFactura(); });
        assertEquals("A 667", f.fNumeroFactura.getText());
        interact(() -> { f.fNumeroFactura.setText("F-PRU-000001"); f.escribirFactura(); });
        assertEquals("F-PRU-000001", f.fNumeroFactura.getText());
    }

    /** 29-nov-2026: the papers of 29 vehicles were lost when their descripción was typed again. */
    @Test
    void elVehiculo_suPlacaYSusPapelesEnSuCampo_yLaDescripcionCompletaAlGuardar() {
        Producto p = new Producto();
        p.setId("p-veh"); p.setNombre("CAMIONETA"); p.setCodigo("PRU/4"); p.setTipoBien("Camioneta");
        p.setDescripcion("Inventario anterior: PRU-9. Placas: PRU0009. Estatus: Funcionando. Seguro: no. Tenencia pagada: no.");
        ProductoTabPatrimonioFields f = campos(p);
        assertTrue(f.vehiculo.fPlacas.isVisible());
        assertEquals("PRU0009", f.vehiculo.fPlacas.getText());
        assertEquals(com.sibim.service.SituacionVehiculos.Tiene.NO, f.vehiculo.fTenencia.getValue());
        assertEquals(com.sibim.service.SituacionVehiculos.Tiene.SIN_DATO, f.vehiculo.fVerificacion.getValue());
        assertSame(p.getDescripcion(), f.vehiculo.descripcion(p.getDescripcion(), "Inventario anterior: PRU-9."), "sin cambios, igual");

        interact(() -> {
            f.vehiculo.fTenencia.setValue(com.sibim.service.SituacionVehiculos.Tiene.SI);
            f.fNoPoliza.setText("POL-1");
        });
        assertTrue(f.vehiculo.fSeguro.isDisabled(), "con su póliza, tiene seguro");
        assertEquals("Inventario anterior: PRU-9. PICK UP. Placas: PRU0009. Estatus: Funcionando. Tenencia pagada: si. Seguro: si.",
            f.vehiculo.descripcion(p.getDescripcion(), "Inventario anterior: PRU-9. PICK UP"));

        Producto silla = new Producto();
        silla.setId("p-silla"); silla.setNombre("SILLA"); silla.setCodigo("PRU/5"); silla.setClaveArmonizada("1.2.4.1.1.511");
        ProductoTabPatrimonioFields g = campos(silla);
        assertFalse(g.vehiculo.fPlacas.isVisible(), "una silla no tiene placas");
        assertEquals("CON RUEDAS", g.vehiculo.descripcion(null, " CON RUEDAS "));
        interact(() -> g.fClaveArm.setText("1.2.4.4.1.541"));
        assertTrue(g.vehiculo.fPlacas.isVisible(), "al elegir la categoría de vehículos");
    }
}
