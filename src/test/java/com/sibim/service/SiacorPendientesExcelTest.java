package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.service.SiacorPendientesExcel.Fila;
import com.sibim.service.SiacorPendientesExcel.Situacion;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** «Claves SIACOR desde su Excel…» › «Sacar a Excel»: the claves still without a bien, in words. */
class SiacorPendientesExcelTest {

    @org.junit.jupiter.api.BeforeAll static void demo()   { com.sibim.db.DatabaseConfig.setDemoMode(true); }
    @org.junit.jupiter.api.AfterAll  static void noDemo() { com.sibim.db.DatabaseConfig.setDemoMode(false); }

    private static SiacorExcel.Renglon renglon(String clave, String desc, String serie) {
        return new SiacorExcel.Renglon(7, clave, desc, "DELL", "INSPIRON 3520", serie, new BigDecimal("22371.76"),
            LocalDate.of(2023, 12, 11), "ANA PRUEBA", "SM-SC-100");
    }

    private static Producto bien(String codigo, String serie) {
        Producto p = new Producto();
        p.setId(codigo); p.setCodigo(codigo); p.setNombre("LAPTOP DELL INSPIRON 3520"); p.setNumeroSerie(serie);
        p.setResguardante("LUIS PRUEBA");
        return p;
    }

    @Test
    void cadaClave_conElBienQueMasSeParece_yLosOtros() {
        var mejor = new SiacorPorPoner.Candidato(bien("PRES/08", "AB12CD3"), 160, List.of("misma serie", "mismo costo"), false);
        var otro = new SiacorPorPoner.Candidato(bien("TES/42", "EF34GH5"), 40, List.of("otra serie", "mismo costo"), true);
        var p = new SiacorPorPoner.Pendiente(renglon("5150010045I", "LAP TOP HP", "AB12CD3"), List.of(mejor, otro));
        String[] v = SiacorPendientesExcel.valores(new Fila(p, Situacion.CLARA, List.of(mejor, otro)));

        assertEquals("Clara", v[0]);
        assertEquals("5150010045I", v[1]);
        assertEquals("7", v[10], "el renglón del Excel, para encontrarlo");
        assertEquals("PRES/08", v[11]);
        assertEquals("misma serie, mismo costo", v[15]);
        assertEquals("TES/42", v[16]);
    }

    @Test
    void sinParecido_vaConLoDeSiacorYNadaMas() {
        var p = new SiacorPorPoner.Pendiente(renglon("5110010068I", "ESCRITORIO EN L", "S/N"), List.of());
        String[] v = SiacorPendientesExcel.valores(new Fila(p, Situacion.SIN_PARECIDO, List.of()));

        assertTrue(v[0].startsWith("Sin parecido"));
        assertEquals("ESCRITORIO EN L", v[2]);
        assertEquals("", v[11]);
        assertEquals("", v[16]);
    }

    @Test
    void elArchivo_unRenglonPorClave_yElCostoComoNumero() throws Exception {
        var p = new SiacorPorPoner.Pendiente(renglon("5150010047I", "LAP TOP HP", "IJ56KL7"), List.of());
        SiacorPendientesExcel servicio = new SiacorPendientesExcel();
        File xlsx = servicio.exportar(List.of(new Fila(p, Situacion.SIN_PARECIDO, List.of())), "inventario.xlsx");
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook(xlsx)) {
            var hoja = wb.getSheetAt(0);
            assertEquals(1, hoja.getLastRowNum());
            assertEquals("Clave SIACOR", hoja.getRow(0).getCell(1).getStringCellValue());
            assertEquals(22371.76, hoja.getRow(1).getCell(6).getNumericCellValue(), 0.001);
        } finally {
            xlsx.delete();
        }
        assertNull(servicio.exportar(List.of(), "inventario.xlsx"));
    }
}
