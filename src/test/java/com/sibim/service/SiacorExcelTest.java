package com.sibim.service;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** SIACOR's inventory in Excel: sheet «INV», the headers in its second row, found by their name. */
class SiacorExcelTest {

    private static final String[] ENCABEZADOS = {"NÚM. DE INVENTARIO", "DESCRIPCIÓN DEL BIEN", "MARCA", "MODELO", "NÚM. DE SERIE",
        "COSTO DE ADQUISICIÓN", "FECHA DEL DOCUMENTO", "NOMBRE", "NÚM. INTERNO", "FECHA DE BAJA"};

    private static Workbook libro(Object[]... filas) {
        Workbook wb = new XSSFWorkbook();
        wb.createSheet("Otra");
        Sheet s = wb.createSheet("INV");
        s.createRow(0).createCell(0).setCellValue("INVENTARIO DE BIENES MUEBLES");
        Row h = s.createRow(1);
        for (int i = 0; i < ENCABEZADOS.length; i++) h.createCell(i).setCellValue(ENCABEZADOS[i]);
        CellStyle fecha = wb.createCellStyle();
        fecha.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
        for (int f = 0; f < filas.length; f++) {
            Row r = s.createRow(f + 2);
            for (int i = 0; i < filas[f].length; i++) {
                Object v = filas[f][i];
                if (v == null) continue;
                Cell c = r.createCell(i);
                if (v instanceof Double d) c.setCellValue(d);
                else if (v instanceof LocalDate d) { c.setCellValue(d); c.setCellStyle(fecha); }
                else c.setCellValue(v.toString());
            }
        }
        return wb;
    }

    @Test
    void leeCadaClaveConSusDatos() throws Exception {
        try (Workbook wb = libro(
            new Object[]{"5150010045I", "LAP TOP HP", "DELL", "INSPIRON 3520", "AB12CD3", 22371.76, LocalDate.of(2023, 12, 11),
                "ANA PRUEBA", "5150010045I", null},
            new Object[]{" 5110010032i ", "CONJUNTO DE TRABAJO", "SIN MARCA", "SIN MODELO", "SERIE 14", "$38,873.99", "01/01/2021",
                "RAUL PRUEBA", "SOP-1522", ""})) {
            SiacorExcel.Lectura l = SiacorExcel.leer(wb);

            assertEquals(2, l.renglones().size());
            SiacorExcel.Renglon a = l.renglones().get(0);
            assertEquals("5150010045I", a.clave());
            assertEquals("AB12CD3", a.serie());
            assertEquals(0, new BigDecimal("22371.76").compareTo(a.costo()));
            assertEquals(LocalDate.of(2023, 12, 11), a.fecha());
            assertEquals("", a.interno(), "el número interno que repite la clave no dice nada");
            assertEquals(3, a.fila(), "la fila como la ve el Excel");
            SiacorExcel.Renglon b = l.renglones().get(1);
            assertEquals("5110010032I", b.clave(), "en mayúsculas y sin espacios");
            assertEquals(0, new BigDecimal("38873.99").compareTo(b.costo()));
            assertEquals(LocalDate.of(2021, 1, 1), b.fecha());
            assertEquals("SOP-1522", b.interno());
        }
    }

    @Test
    void lasDadasDeBaja_yLasDeVariasClaves_seApartan() throws Exception {
        try (Workbook wb = libro(
            new Object[]{"5110010001I", "SILLA", null, null, null, 900.0, null, null, null, "15/03/2024"},
            new Object[]{"5110010002I / 5110010003I", "DOS SILLAS", null, null, null, 900.0, null, null, null, null},
            new Object[]{"5110010004I", "MESA", null, null, null, 900.0, null, null, null, null},
            new Object[]{"TOTAL", null, null, null, null, 2700.0, null, null, null, null})) {
            SiacorExcel.Lectura l = SiacorExcel.leer(wb);

            assertEquals(1, l.renglones().size());
            assertEquals("5110010004I", l.renglones().get(0).clave());
            assertEquals(1, l.deBaja());
            assertEquals(1, l.conVariasClaves());
        }
    }

    @Test
    void otroExcel_loDice() throws Exception {
        try (Workbook wb = new XSSFWorkbook()) {
            wb.createSheet("Hoja1").createRow(0).createCell(0).setCellValue("NOMBRE");
            IOException e = assertThrows(IOException.class, () -> SiacorExcel.leer(wb));
            assertTrue(e.getMessage().contains("no es el inventario de SIACOR"));
        }
    }
}
