package com.sibim.service;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** RESGUARDO INDIVIDUAL · PARQUE VEHICULAR, the municipio's vehicle sheet. */
class ReporteResguardoVehicularServiceTest {

    @BeforeEach
    void entrar() {
        DatabaseConfig.setDemoMode(true);
        Usuario u = new Usuario(); u.setId("rv-admin"); u.setNombre("Administrador"); u.setRol(Rol.ADMIN);
        SessionManager.setCurrentUser(u);
    }

    @AfterEach
    void salir() {
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    private static Producto frontier() {
        Producto p = new Producto();
        p.setId("rv-1"); p.setCodigo("PRES/73"); p.setNombre("CAMIONETA NISSAN FRONTIER 2023");
        p.setArea(com.sibim.config.Areas.PRESIDENCIA); p.setResguardante("T.S.U. Persona De Ejemplo");
        p.setTipoBien("Camioneta"); p.setMarca("NISSAN"); p.setModelo("FRONTIER 2023");
        p.setNumeroSerie("3N6AD00A0XX000000"); p.setNoMotor("QR00000000X"); p.setNumeroFactura("FAC001");
        p.setDescripcion("Inventario anterior: PM-000. Placas: XX0000X. Estatus: Funcionando. Tarjeta de circulación: sí.");
        p.setEstadoFisico("BUENO"); p.setPrecioCompra(new BigDecimal("100000.00")); p.setStockActual(1);
        return p;
    }

    /** The vehicle list put submarca and año together in modelo, and placas, estatus
     *  and tarjeta in the descripción: the sheet has a box for each. */
    @Test
    void separaLoQueLaListaDeVehiculosJunto() {
        var v = ReporteResguardoVehicularService.Vehiculo.de(frontier());
        assertEquals("FRONTIER", v.submarca());
        assertEquals("2023", v.anio());
        assertEquals("XX0000X", v.placas());
        assertEquals("SÍ", v.tarjeta(), "el renglón dice TARJETA DE CIRCULACIÓN (decía DOCUMENTOS): sí o no, como la lista");
        Resguardo r = new Resguardo();
        r.setNumero("RSG-2026-000367");
        r.setCreadoEn(LocalDateTime.of(2026, 12, 7, 13, 38));
        assertEquals("ESTADO FÍSICO: BUENO / ESTATUS: FUNCIONANDO / NO. DE RESGUARDO CORREGIDO (ANTES RSG-2026-000367)", v.observaciones(frontier(), r),
            "la nota de que el número de resguardo se corrigió (7-dic-2026); « / » y no el punto medio, que un visor pintó como cuadrito");
        // 9-dic-2026: a resguardo made after the change had nothing corrected.
        Resguardo nuevo = new Resguardo();
        nuevo.setNumero("RSG-2026-000420");
        nuevo.setCreadoEn(LocalDateTime.of(2026, 12, 8, 9, 0));
        assertEquals("ESTADO FÍSICO: BUENO / ESTATUS: FUNCIONANDO", v.observaciones(frontier(), nuevo),
            "un resguardo hecho después del cambio ya nace con el número de Reglamentos: no lleva la nota");
        nuevo.setCreadoEn(null);
        assertEquals("ESTADO FÍSICO: BUENO / ESTATUS: FUNCIONANDO", v.observaciones(frontier(), nuevo),
            "uno que aún no se guarda tampoco");
        assertEquals("ESTADO FÍSICO: BUENO / ESTATUS: FUNCIONANDO", v.observaciones(frontier(), null),
            "sin resguardo registrado no hay folio anterior que nombrar");
        Producto conNumero = frontier();
        conNumero.setNoTarjetaCirculacion(" 13001436419 ");
        assertEquals("13001436419", ReporteResguardoVehicularService.Vehiculo.de(conNumero).tarjeta(), "con su número, el número");
        Producto sinAnterior = frontier();
        sinAnterior.setDescripcion("Placas: XX0000X. Estatus: Funcionando.");
        assertEquals("", ReporteResguardoVehicularService.Vehiculo.de(sinAnterior).tarjeta(), "sin dato, en blanco");
        assertEquals("ESTADO FÍSICO: BUENO / ESTATUS: FUNCIONANDO",
            ReporteResguardoVehicularService.Vehiculo.de(sinAnterior).observaciones(sinAnterior, r), "sin número anterior no hay nada que corregir");

        Producto sinPlacas = frontier();
        sinPlacas.setModelo("GRUA CHASSIS CABINA 3500 2002");
        sinPlacas.setDescripcion("Placas: NO. Estatus: Descompuesta. Tarjeta de circulación: no.");
        var w = ReporteResguardoVehicularService.Vehiculo.de(sinPlacas);
        assertEquals("GRUA CHASSIS CABINA 3500", w.submarca());
        assertEquals("2002", w.anio());
        assertEquals("SIN PLACAS", w.placas());
        assertEquals("NO", w.tarjeta());
    }

    @Test
    void laFechaYLaSecretariaComoEnElFormato() {
        assertEquals("a los 15 días del mes de Octubre de 2026",
            ReporteResguardoVehicularService.fechaEnTexto(LocalDate.of(2026, 10, 15)));
        assertEquals("a los 1 día del mes de Noviembre de 2026",
            ReporteResguardoVehicularService.fechaEnTexto(LocalDate.of(2026, 11, 1)));
        assertEquals("PRESIDENCIA MUNICIPAL",
            ReporteResguardoVehicularService.secretariaYArea(com.sibim.config.Areas.PRESIDENCIA)[0]);
    }

    /** One sheet per vehicle, with the folio and the date of the resguardo printed. */
    @Test
    void unaHojaPorVehiculo() throws Exception {
        Producto otro = frontier(); otro.setId("rv-2"); otro.setCodigo("PRES/74");
        Resguardo r = new Resguardo();
        r.setNumero("RSG-2026-000001"); r.setResguardanteNombre("T.S.U. Persona De Ejemplo");
        r.setResguardanteCargo("Directora de Ejemplo"); r.setEstado(Resguardo.ESTADO_ACTIVO);
        r.setCreadoEn(LocalDateTime.of(2026, 10, 15, 9, 0));
        File pdf = new ReporteResguardoVehicularService().exportar(List.of(frontier(), otro), r);
        try (var d = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(pdf))) {
            assertEquals(2, d.getNumberOfPages(), "cada vehículo en su hoja, sin pasarse a otra");
            String t = com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor.getTextFromPage(d.getPage(1));
            assertTrue(t.contains("RESGUARDO INDIVIDUAL") && t.contains("PARQUE VEHICULAR"), t);
            assertTrue(t.contains("15-oct-26"), t);
            assertTrue(t.contains("XX0000X") && t.contains("FRONTIER") && t.contains("DIRECTORA DE EJEMPLO"), t);
            assertTrue(t.contains("a los 15 días del mes de Octubre de 2026"), t);
            String plano = t.replaceAll("\\s+", " ");
            // The reader gives the first row as «FECHA: NO. DE RESGUARDO: 15-oct-26 000».
            assertTrue(plano.contains("NO. DE RESGUARDO: 15-oct-26 000 NO. DE INVENTARIO: PM-000 ") && !t.contains("PRES/73"),
                "el número corto en NO. DE RESGUARDO y el inventario anterior completo (7-dic-2026): " + t);
            assertTrue(plano.contains("NO. DE RESGUARDO CORREGIDO (ANTES RSG-2026-000001)"),
                "el folio de SIBIM queda en la nota, para encontrarlo: " + t);
            assertFalse(plano.contains("NO. DE INVENTARIO CORREGIDO"), t);
            assertTrue(t.contains("TARJETA DE") && t.contains("CIRCULACIÓN") && !t.contains("DOCUMENTOS") && !t.contains("·"),
                "el renglón dice TARJETA DE CIRCULACIÓN, no DOCUMENTOS, y sin punto medio: " + t);
        }
        assertNull(new ReporteResguardoVehicularService().exportar(List.of()));
    }

    /** 12-nov-2026: a vehicle's sheets carry its old number; SIBIM's only without one, and
     *  any other bien keeps SIBIM's. */
    @Test
    void elVehiculoLlevaSuNumeroAnterior() {
        assertEquals("PM-000", ReporteParqueVehicularService.numeroDeInventario(frontier()));
        Producto sinAnterior = frontier();
        sinAnterior.setDescripcion("Placas: XX0000X.");
        assertEquals("PRES/73", ReporteParqueVehicularService.numeroDeInventario(sinAnterior));
        Producto escritorio = new Producto();
        escritorio.setCodigo("RCE/38");
        escritorio.setClaveArmonizada("1.2.4.1.1.511");
        escritorio.setDescripcion("Inventario anterior: SGM-RCE-01.");
        assertEquals("RCE/38", ReporteParqueVehicularService.numeroDeInventario(escritorio), "solo los vehículos");
    }

    /** 7-dic-2026: «era modificar el número de resguardo, no el de inventario»: the NO. DE
     *  RESGUARDO is the number Reglamentos gives the vehicle (the end of its old inventory
     *  number); the NO. DE INVENTARIO, the ficha and the V.6 keep the old number whole. */
    @Test
    void elNumeroDeReglamentosVaEnElResguardo() {
        Resguardo r = new Resguardo();
        r.setNumero("RSG-2026-000367");
        Producto cuatrimoto = frontier();
        cuatrimoto.setDescripcion("Inventario anterior: SGM-RCE-148. CUATRIMOTO HONDA TRX250 TM. Estatus: Funcionando.");
        assertEquals("148", ReporteResguardoVehicularService.numeroDeResguardo(cuatrimoto, r));
        assertEquals("148", ReporteResguardoVehicularService.numeroDeResguardo(cuatrimoto, null), "es del vehículo, aun sin resguardo registrado");
        assertEquals("SGM-RCE-148", ReporteParqueVehicularService.numeroDeInventario(cuatrimoto), "el inventario, completo");
        cuatrimoto.setDescripcion("Inventario anterior: SOP-SPL-029. Placas: HT00000.");
        assertEquals("029", ReporteResguardoVehicularService.numeroDeResguardo(cuatrimoto, r), "con sus ceros, como está escrito");
        cuatrimoto.setDescripcion("Inventario anterior: SSP- 161. Placas: HGO00A0.");
        assertEquals("161", ReporteResguardoVehicularService.numeroDeResguardo(cuatrimoto, r));
        cuatrimoto.setDescripcion("Inventario anterior: S/N. Placas: XX0000X.");
        assertEquals("RSG-2026-000367", ReporteResguardoVehicularService.numeroDeResguardo(cuatrimoto, r), "sin número al final, el folio de SIBIM");
        cuatrimoto.setDescripcion("Placas: XX0000X.");
        assertEquals("RSG-2026-000367", ReporteResguardoVehicularService.numeroDeResguardo(cuatrimoto, r), "sin número anterior, el folio de SIBIM");
        assertEquals("", ReporteResguardoVehicularService.numeroDeResguardo(cuatrimoto, null), "ni uno ni otro: en blanco");
    }

    /** 7-nov-2026: printing the parque vehicular logged "Element does not fit current area"
     *  131 times, once per vehicle — the government logo was wider than its cell and iText
     *  forced it in. Whatever doesn't fit gets forced or dropped: none may. */
    @Test
    void cadaHoja_cabeEnSuPagina_sinQueITextFuerceNada() throws Exception {
        ch.qos.logback.classic.Logger itext = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger("com.itextpdf");
        ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent> avisos = new ch.qos.logback.core.read.ListAppender<>();
        avisos.start();
        itext.addAppender(avisos);
        try {
            Producto otro = frontier();
            otro.setId("rv-2"); otro.setCodigo("PRES/74");
            File pdf = new ReporteResguardoVehicularService().exportar(List.of(frontier(), otro));
            try (var doc = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(pdf))) {
                assertEquals(2, doc.getNumberOfPages(), "una hoja por vehículo");
            }
            List<String> malos = avisos.list.stream().map(e -> e.getFormattedMessage())
                .filter(m -> m.contains("does not fit") || m.contains("clipped")).toList();
            assertTrue(malos.isEmpty(), "iText tuvo que forzar o recortar: " + malos);
        } finally {
            itext.detachAppender(avisos);
        }
    }
}
