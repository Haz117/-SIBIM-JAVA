package com.sibim.service;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.sibim.db.DatabaseConfig;
import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import com.sibim.session.SessionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The Guía rápida of 1.0.41: each topic with its steps and an example; Patrimonio's part only for Patrimonio. */
class GuiaRapidaTest {

    @BeforeEach
    void demo() {
        DatabaseConfig.setDemoMode(true);
    }

    @AfterEach
    void limpiar() {
        SessionManager.logout();
        DatabaseConfig.setDemoMode(false);
    }

    @Test
    void cadaTema_traeSusPasosYUnEjemplo() {
        for (List<ReporteGuiaRapidaService.Tema> temas : List.of(ReporteGuiaRapidaService.TEMAS, ReporteGuiaRapidaService.TEMAS_PATRIMONIO))
            for (ReporteGuiaRapidaService.Tema t : temas) {
                assertTrue(t.pasos().length >= 3, t.titulo() + ": menos de 3 pasos");
                assertNotNull(t.ejemplo(), t.titulo() + ": sin ejemplo");
                assertFalse(t.paraQue().isBlank(), t.titulo() + ": sin para qué");
            }
    }

    @Test
    void lasMarcas_seLeenComoBotonTeclaEscritoYNegritas() {
        List<ReporteGuiaRapidaService.Trozo> t = ReporteGuiaRapidaService.trozos(
            "Pulsa «Guardar» [Ctrl+E] y escribe “Primer piso”, *sin falta*.");
        assertEquals(List.of(ReporteGuiaRapidaService.Tipo.TEXTO, ReporteGuiaRapidaService.Tipo.BOTON,
                ReporteGuiaRapidaService.Tipo.TEXTO, ReporteGuiaRapidaService.Tipo.TECLA,
                ReporteGuiaRapidaService.Tipo.TEXTO, ReporteGuiaRapidaService.Tipo.ESCRITO,
                ReporteGuiaRapidaService.Tipo.TEXTO, ReporteGuiaRapidaService.Tipo.NEGRITA,
                ReporteGuiaRapidaService.Tipo.TEXTO),
            t.stream().map(ReporteGuiaRapidaService.Trozo::tipo).toList());
        assertEquals("Guardar", t.get(1).texto().replace((char) 0xA0, ' ').trim());
        assertEquals("“Primer piso”", t.get(5).texto());
        // A mark that never closes stays as it was written.
        assertEquals("Abre «Bienes y sigue", String.join("",
            ReporteGuiaRapidaService.trozos("Abre «Bienes y sigue").stream().map(ReporteGuiaRapidaService.Trozo::texto).toList()));
    }

    @Test
    void elArea_noRecibeLaPartePatrimonio() throws Exception {
        SessionManager.setCurrentUser(usuario("u-area", Rol.DIRECCION, "CATASTRO"));
        String t = texto(new ReporteGuiaRapidaService().exportGuia());
        assertTrue(t.contains("ENTRAR AL SISTEMA") && t.contains("TUS TRES PASOS") && t.contains("ATAJOS DEL TECLADO"), t);
        assertFalse(t.contains("SOLO PARA PATRIMONIO"));
        assertFalse(t.contains("REGISTRAR UN RESGUARDO"));
        assertEquals(ReporteGuiaRapidaService.TEMAS.size(), veces(t, "EJEMPLO\n"), "un ejemplo por tema");
    }

    @Test
    void patrimonio_recibeSuParteDespues() throws Exception {
        SessionManager.setCurrentUser(usuario("u-admin", Rol.ADMIN, null));
        String t = texto(new ReporteGuiaRapidaService().exportGuia());
        assertTrue(t.indexOf("SOLO PARA PATRIMONIO") > t.indexOf("SI ALGO NO SALE"));
        assertTrue(t.contains("ACTA DE ENTREGA DE QUIEN SE VA"));
        assertEquals(ReporteGuiaRapidaService.TEMAS.size() + ReporteGuiaRapidaService.TEMAS_PATRIMONIO.size(),
            veces(t, "EJEMPLO\n"));
    }

    private static String texto(File pdf) throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfReader(pdf))) {
            StringBuilder t = new StringBuilder();
            for (int i = 1; i <= doc.getNumberOfPages(); i++) t.append(PdfTextExtractor.getTextFromPage(doc.getPage(i))).append('\n');
            return t.toString();
        } finally {
            pdf.delete();
        }
    }

    private static int veces(String t, String s) {
        int n = 0;
        for (int i = t.indexOf(s); i >= 0; i = t.indexOf(s, i + 1)) n++;
        return n;
    }

    private static Usuario usuario(String id, Rol rol, String area) {
        Usuario u = new Usuario();
        u.setId(id); u.setRol(rol); u.setArea(area); u.setNombre(id); u.setActivo(true);
        return u;
    }
}
