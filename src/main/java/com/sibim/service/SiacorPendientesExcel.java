package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.service.SiacorPorPoner.Candidato;
import com.sibim.service.SiacorPorPoner.Pendiente;
import com.sibim.util.FormatUtils;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** «Claves SIACOR desde su Excel…» › «Sacar a Excel» (16-dic-2026): the claves still without a bien,
 *  to go through them on paper or with the áreas. With the real Excel, 99 had no bien that looks like
 *  them: they are in SIACOR and not in SIBIM, and someone has to go and look. Each row says what
 *  SIACOR has and, if any, the bien that looks most like it and why. */
public class SiacorPendientesExcel extends ReporteService {

    /** How each clave stands in the window. */
    public enum Situacion {
        CLARA("Clara"), POR_ELEGIR("Por elegir"), SIN_PARECIDO("Sin parecido: no se encontró en SIBIM");
        final String texto;
        Situacion(String texto) { this.texto = texto; }
    }

    public record Fila(Pendiente pendiente, Situacion situacion, List<Candidato> libres) {}

    static final String[] TITULOS = {"Situación", "Clave SIACOR", "Descripción en SIACOR", "Marca", "Modelo", "Serie",
        "Costo", "Fecha", "Resguardante en SIACOR", "Número interno", "Renglón del Excel",
        "Bien que más se parece", "Su descripción", "Su serie", "Su resguardante", "Por qué se parece", "Otros parecidos"};

    /** @return the Excel, or null when there is nothing left to put */
    public File exportar(List<Fila> filas, String archivo) throws Exception {
        if (filas.isEmpty()) return null;
        File file = tempFile("claves_siacor_pendientes", ".xlsx");
        try (Workbook wb = new XSSFWorkbook()) {
            Sheet hoja = createSheet(wb, "Claves por poner");
            writeHeader(hoja, TITULOS, wb);
            int n = 1;
            for (Fila f : filas) {
                Row row = hoja.createRow(n++);
                String[] v = valores(f);
                for (int c = 0; c < v.length; c++) {
                    if (c == 6 && f.pendiente().renglon().costo() != null) {
                        row.createCell(c).setCellValue(f.pendiente().renglon().costo().doubleValue());
                        continue;
                    }
                    if (c == 10) { row.createCell(c).setCellValue(f.pendiente().renglon().fila()); continue; }   // to sort by it
                    row.createCell(c).setCellValue(Objects.requireNonNullElse(v[c], ""));
                }
            }
            autosizeColumns(hoja, TITULOS.length);
            addExcelInfoSheet(wb, "Claves SIACOR por poner · " + archivo, null, null);
            try (FileOutputStream fos = new FileOutputStream(file)) { wb.write(fos); }
        }
        return file;
    }

    /** One row in words; the costo goes as a number apart. */
    static String[] valores(Fila f) {
        SiacorExcel.Renglon r = f.pendiente().renglon();
        Candidato mejor = f.libres().isEmpty() ? null : f.libres().get(0);
        Producto b = mejor == null ? null : mejor.bien();
        String otros = f.libres().stream().skip(1).map(c -> c.bien().getCodigo()).collect(Collectors.joining(", "));
        return new String[]{f.situacion().texto, r.clave(), r.descripcion(), r.marca(), r.modelo(), r.serie(),
            r.costo() == null ? "" : FormatUtils.formatCurrency(r.costo()),
            r.fecha() == null ? "" : FormatUtils.formatDate(r.fecha()), r.persona(), r.interno(), String.valueOf(r.fila()),
            b == null ? "" : b.getCodigo(), b == null ? "" : b.getNombre(), b == null ? "" : b.getNumeroSerie(),
            b == null ? "" : b.getResguardante(),
            mejor == null ? "" : String.join(", ", mejor.porque()),
            otros};
    }
}
