package com.sibim.service;

import com.sibim.util.Busqueda;
import org.apache.poi.ss.usermodel.*;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The inventory that SIACOR exports to Excel (sheet «INV», its headers in the second row): each
 * clave with what SIACOR says of its bien. Read to put the claves that no bien has yet (15-dic-2026:
 * Patrimonio was looking for each bien and writing its clave by hand, one every minute and a half).
 * The columns are found by their header, not by their place.
 */
public final class SiacorExcel {

    private SiacorExcel() {}

    /** A row of SIACOR with one clave and no baja. {@code fila} is the Excel's (1 = first row). */
    public record Renglon(int fila, String clave, String descripcion, String marca, String modelo, String serie,
                          BigDecimal costo, LocalDate fecha, String persona, String interno) {}

    /** The rows to put, and the ones left out: given de baja in SIACOR, or with more than one clave
     *  in the cell (no way to know which is each bien's). */
    public record Lectura(List<Renglon> renglones, int deBaja, int conVariasClaves) {}

    /** «5110010049I»: ten digits and the letter of its posesión. */
    static final Pattern CLAVE = Pattern.compile("\\d{10}[A-Z]");

    private enum Col { CLAVE, DESCRIPCION, MARCA, MODELO, SERIE, COSTO, FECHA, ALTA, PERSONA, BAJA, INTERNO }

    public static Lectura leer(File archivo) throws IOException {
        try (Workbook wb = WorkbookFactory.create(archivo, null, true)) {
            return leer(wb);
        }
    }

    static Lectura leer(Workbook wb) throws IOException {
        Sheet inv = wb.getSheet("INV");
        List<Sheet> hojas = new ArrayList<>();
        if (inv != null) hojas.add(inv);
        for (Sheet s : wb) if (s != inv) hojas.add(s);
        for (Sheet s : hojas) {
            for (int i = s.getFirstRowNum(); i <= Math.min(s.getFirstRowNum() + 6, s.getLastRowNum()); i++) {
                Map<Col, Integer> cols = columnas(s.getRow(i));
                if (cols.containsKey(Col.CLAVE) && cols.containsKey(Col.DESCRIPCION)) return leer(s, i, cols);
            }
        }
        throw new IOException("Este Excel no es el inventario de SIACOR: no tiene las columnas «NÚM. DE INVENTARIO» y «DESCRIPCIÓN DEL BIEN»");
    }

    private static Map<Col, Integer> columnas(Row r) {
        Map<Col, Integer> m = new EnumMap<>(Col.class);
        if (r == null) return m;
        for (Cell c : r) {
            if (c.getCellType() != CellType.STRING) continue;
            String h = Busqueda.plana(c.getStringCellValue()).replaceAll("\\s+", " ").trim();
            Col col = h.startsWith("num. de inventario") || h.startsWith("num de inventario") ? Col.CLAVE
                : h.startsWith("descripcion del bien") ? Col.DESCRIPCION
                : h.equals("marca") ? Col.MARCA
                : h.equals("modelo") ? Col.MODELO
                : h.startsWith("num. de serie") || h.startsWith("num de serie") ? Col.SERIE
                : h.startsWith("costo de adquisicion") ? Col.COSTO
                : h.startsWith("fecha del documento") ? Col.FECHA
                : h.startsWith("fecha de adquisicion") ? Col.ALTA
                : h.startsWith("nombre") ? Col.PERSONA
                : h.startsWith("fecha de baja") ? Col.BAJA
                : h.startsWith("num. interno") || h.startsWith("num interno") ? Col.INTERNO
                : null;
            if (col != null) m.putIfAbsent(col, c.getColumnIndex());
        }
        return m;
    }

    private static Lectura leer(Sheet s, int encabezado, Map<Col, Integer> cols) {
        DataFormatter fmt = new DataFormatter(Locale.ROOT);
        List<Renglon> out = new ArrayList<>();
        int baja = 0, varias = 0;
        for (int i = encabezado + 1; i <= s.getLastRowNum(); i++) {
            Row r = s.getRow(i);
            if (r == null) continue;
            String celda = texto(r, cols.get(Col.CLAVE), fmt).toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
            List<String> claves = new ArrayList<>();
            Matcher m = CLAVE.matcher(celda);
            while (m.find()) claves.add(m.group());
            if (claves.isEmpty()) continue;
            if (claves.size() > 1) { varias++; continue; }
            if (!texto(r, cols.get(Col.BAJA), fmt).isBlank()) { baja++; continue; }
            LocalDate fecha = fecha(r, cols.get(Col.FECHA), fmt);
            if (fecha == null) fecha = fecha(r, cols.get(Col.ALTA), fmt);
            String interno = texto(r, cols.get(Col.INTERNO), fmt);
            out.add(new Renglon(i + 1, claves.get(0), texto(r, cols.get(Col.DESCRIPCION), fmt),
                texto(r, cols.get(Col.MARCA), fmt), texto(r, cols.get(Col.MODELO), fmt), texto(r, cols.get(Col.SERIE), fmt),
                costo(r, cols.get(Col.COSTO), fmt), fecha, texto(r, cols.get(Col.PERSONA), fmt),
                interno.equalsIgnoreCase(claves.get(0)) ? "" : interno));
        }
        return new Lectura(out, baja, varias);
    }

    private static Cell celda(Row r, Integer col) {
        return col == null ? null : r.getCell(col, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
    }

    private static String texto(Row r, Integer col, DataFormatter fmt) {
        Cell c = celda(r, col);
        if (c == null) return "";
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (t == CellType.NUMERIC && !DateUtil.isCellDateFormatted(c)) {
            double d = c.getNumericCellValue();
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return String.valueOf((long) d);
        }
        return fmt.formatCellValue(c).trim();
    }

    private static BigDecimal costo(Row r, Integer col, DataFormatter fmt) {
        Cell c = celda(r, col);
        if (c == null) return null;
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (t == CellType.NUMERIC) return BigDecimal.valueOf(c.getNumericCellValue());
        String s = fmt.formatCellValue(c).replaceAll("[$,\\s]", "");
        try { return s.isEmpty() ? null : new BigDecimal(s); }
        catch (NumberFormatException e) { return null; }
    }

    private static final DateTimeFormatter[] FECHAS = {
        DateTimeFormatter.ofPattern("d/M/yyyy"), DateTimeFormatter.ofPattern("yyyy-MM-dd"), DateTimeFormatter.ofPattern("d-M-yyyy") };

    private static LocalDate fecha(Row r, Integer col, DataFormatter fmt) {
        Cell c = celda(r, col);
        if (c == null) return null;
        CellType t = c.getCellType() == CellType.FORMULA ? c.getCachedFormulaResultType() : c.getCellType();
        if (t == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            Date d = c.getDateCellValue();
            return d == null ? null : c.getLocalDateTimeCellValue().toLocalDate();
        }
        String s = fmt.formatCellValue(c).trim();
        for (DateTimeFormatter f : FECHAS) {
            try { return LocalDate.parse(s, f); } catch (RuntimeException ignored) { }
        }
        return null;
    }
}
