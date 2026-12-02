package com.sibim.service;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;
import com.sibim.model.Prestamo;
import com.sibim.model.Producto;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ComodatoRepository;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.repository.PrestamoRepository;
import com.sibim.repository.ProductoRepository;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class PrestamoService {

    private final PrestamoRepository     repo;
    private final ProductoRepository     productoRepo;
    private final ComodatoRepository     comodatoRepo;
    private final ConfiguracionRepository cfgRepo;
    private final AuditLogRepository     auditRepo;

    public PrestamoService() { this(new PrestamoRepository(), new ProductoRepository(), new ComodatoRepository(), new ConfiguracionRepository(), new AuditLogRepository()); }
    PrestamoService(PrestamoRepository repo, ProductoRepository productoRepo, ComodatoRepository comodatoRepo, ConfiguracionRepository cfgRepo, AuditLogRepository auditRepo) {
        this.repo         = repo;
        this.productoRepo  = productoRepo;
        this.comodatoRepo  = comodatoRepo;
        this.cfgRepo      = cfgRepo;
        this.auditRepo    = auditRepo;
    }

    private static final DeviceRgb COLOR_HEADER  = new DeviceRgb(162, 35, 45);   // guinda Pantone 1805 C, like every other formato
    private static final DeviceRgb COLOR_SUBHEAD = new DeviceRgb(241, 245, 249);
    private static final DeviceRgb COLOR_MUTED   = new DeviceRgb(100, 116, 139);
    private static final DeviceRgb COLOR_WARN    = new DeviceRgb(146, 64, 14);    // amber-800
    private static final DateTimeFormatter FMT   = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public List<Prestamo> getAll() throws SQLException { return repo.findAll(); }

    public List<Prestamo> getActivos() throws SQLException { return repo.findActivos(); }

    public List<Prestamo> getVencidos() throws SQLException { return repo.findVencidos(); }

    public List<Prestamo> getProximosAVencer(int days) throws SQLException { return repo.findProximosAVencer(days); }

    public int countVencidos() throws SQLException { return repo.countVencidos(); }

    public int countActivos() throws SQLException { return repo.countActivos(); }

    public List<Prestamo> getByProductoId(String productoId) throws SQLException { return repo.findByProductoId(productoId); }

    public int actualizarVencidos() throws SQLException { return repo.updateVencidos(); }

    /** A bien de baja or with nothing in existence can't be lent (also used by comodatos). */
    static void exigirDisponible(Producto producto) {
        if (producto.isDadoDeBaja())
            throw new IllegalArgumentException("Este bien está dado de baja: no se puede prestar ni entregar");
        if (producto.getStockActual() <= 0)
            throw new IllegalArgumentException("Este bien tiene cantidad 0: no hay nada que entregar");
    }

    public Prestamo crear(String productoId, String areaDestino,
                          String responsableNombre, String responsableCargo,
                          String motivo, LocalDate fechaDevolucionPrevista) throws Exception {
        if (!com.sibim.session.Permisos.prestaBienes()) throw new SecurityException(SIN_PERMISO);
        if (productoId == null || productoId.isBlank())
            throw new IllegalArgumentException("Debe seleccionar un bien");
        if (areaDestino == null || areaDestino.isBlank())
            throw new IllegalArgumentException("El área destino es obligatoria");
        if (responsableNombre == null || responsableNombre.isBlank())
            throw new IllegalArgumentException("El nombre del responsable es obligatorio");
        if (fechaDevolucionPrevista == null)
            throw new IllegalArgumentException("La fecha de devolución prevista es obligatoria");
        if (!fechaDevolucionPrevista.isAfter(LocalDate.now()))
            throw new IllegalArgumentException("La fecha de devolución debe ser posterior a hoy");

        Producto producto = productoRepo.findById(productoId)
            .orElseThrow(() -> new IllegalArgumentException("Bien no encontrado"));
        exigirDisponible(producto);
        exigirEntreAreasPropias(producto.getArea(), areaDestino.trim());
        if (areaDestino.trim().equals(producto.getArea()))
            throw new IllegalArgumentException("El área destino debe ser distinta al área donde está el bien");
        if (repo.existeActivoPorProducto(productoId))
            throw new IllegalArgumentException("Este bien ya tiene un préstamo activo — registra la devolución primero");

        if (comodatoRepo.existsVigenteForProducto(productoId))
            throw new IllegalArgumentException("El bien ya tiene un comodato vigente — debe concluirse o rescindirse antes de crear un préstamo");

        Prestamo p = new Prestamo();
        p.setProductoId(productoId);
        p.setProductoNombre(producto.getNombre());
        p.setProductoCodigo(producto.getCodigo());
        p.setAreaOrigen(producto.getArea() != null ? producto.getArea() : "Sin área");
        p.setAreaDestino(areaDestino.trim());
        p.setResponsableNombre(com.sibim.util.NombrePersona.sinTitulos(responsableNombre.trim()));
        p.setResponsableCargo(responsableCargo != null ? responsableCargo.trim() : null);
        p.setMotivo(motivo != null ? motivo.trim() : null);
        p.setFechaPrestamo(LocalDate.now());
        p.setFechaDevolucionPrevista(fechaDevolucionPrevista);
        Prestamo saved = repo.save(p);
        auditRepo.log("prestamo", saved.getId(), saved.getProductoNombre(), "crear",
            "Préstamo " + saved.getNumero() + " · " + saved.getResponsableNombre()
                + " (" + saved.getAreaOrigen() + " → " + saved.getAreaDestino() + ")"
                + " · Dev. prevista: " + fechaDevolucionPrevista.format(FMT));
        return saved;
    }

    /** Several bienes to the same área and person, one folio each (an event's chairs).
     *  All are checked before the first is saved; if one fails on the way, the ones
     *  already saved are taken back, so it is all or nothing. */
    public List<Prestamo> crearVarios(List<String> productoIds, String areaDestino,
                                      String responsableNombre, String responsableCargo,
                                      String motivo, LocalDate fechaDevolucionPrevista) throws Exception {
        if (productoIds == null || productoIds.isEmpty())
            throw new IllegalArgumentException("Debe seleccionar un bien");
        List<Prestamo> hechos = new java.util.ArrayList<>();
        try {
            for (String id : productoIds)
                hechos.add(crear(id, areaDestino, responsableNombre, responsableCargo, motivo, fechaDevolucionPrevista));
        } catch (Exception e) {
            for (Prestamo p : hechos) {
                try { repo.eliminar(p.getId()); } catch (Exception ignorada) { /* stays; the error below says what failed */ }
            }
            if (hechos.isEmpty()) throw e;
            throw new IllegalArgumentException("No se registró ninguno: " + e.getMessage(), e);
        }
        return hechos;
    }

    /** Why {@code p} can't be lent to {@code destino}, or null when it can: the checks of
     *  crear() on what the window already has, so it says so before closing (2-dic-2026).
     *  @param ocupados open préstamo or comodato in force by bien id, its folio as value */
    public static String porQueNo(Producto p, String destino, java.util.Map<String, String> ocupados) {
        String quien = p.getCodigo() != null ? p.getCodigo() : p.getNombre();
        if (p.isDadoDeBaja()) return quien + " está dado de baja";
        if (p.getStockActual() <= 0) return quien + " tiene cantidad 0";
        String doc = ocupados.get(p.getId());
        if (doc != null) return quien + " ya está prestado (" + doc + ")";
        if (destino != null && destino.equals(p.getArea())) return quien + " ya es de " + destino;
        return null;
    }

    /** What is out now, by bien id: the folio of its open préstamo or comodato in force. */
    public static java.util.Map<String, String> ocupados(List<Prestamo> prestamos, List<com.sibim.model.Comodato> comodatos) {
        java.util.Map<String, String> m = new java.util.HashMap<>();
        for (Prestamo p : prestamos)
            if (!Prestamo.ESTADO_DEVUELTO.equals(p.getEstado()) && p.getProductoId() != null) m.put(p.getProductoId(), p.getNumero());
        for (com.sibim.model.Comodato c : comodatos)
            if (!c.isConcluido() && !c.isRescindido() && c.getProductoId() != null) m.put(c.getProductoId(), c.getNumero());
        return m;
    }

    /** Deshacer right after registering: they go away, and the bitácora says so. */
    public void quitarRecienRegistrados(List<Prestamo> prestamos) throws SQLException {
        if (!com.sibim.session.Permisos.prestaBienes()) throw new SecurityException(SIN_PERMISO);
        for (Prestamo p : prestamos) {
            repo.eliminar(p.getId());
            auditRepo.log("prestamo", p.getId(), p.getProductoNombre(), "cancelar",
                "Préstamo " + p.getNumero() + " quitado con Deshacer al registrarlo");
        }
    }

    /** Deshacer of a devolución: open again, as it was. */
    public void deshacerDevolucion(Prestamo p) throws SQLException {
        if (!com.sibim.session.Permisos.prestaBienes()) throw new SecurityException(SIN_PERMISO);
        exigirEntreAreasPropias(p.getAreaOrigen(), p.getAreaDestino());
        repo.reabrir(p.getId());
        auditRepo.log("prestamo", p.getId(), p.getProductoNombre(), "reabrir",
            "Devolución del préstamo " + p.getNumero() + " deshecha");
    }

    /** Ampliar plazo: the bien stays where it is a little longer. */
    public void ampliar(Prestamo p, LocalDate nuevaFecha) throws SQLException {
        if (!com.sibim.session.Permisos.prestaBienes()) throw new SecurityException(SIN_PERMISO);
        if (nuevaFecha == null || !nuevaFecha.isAfter(LocalDate.now()))
            throw new IllegalArgumentException("La nueva fecha de devolución debe ser posterior a hoy");
        exigirEntreAreasPropias(p.getAreaOrigen(), p.getAreaDestino());
        repo.cambiarFechaPrevista(p.getId(), nuevaFecha);
        auditRepo.log("prestamo", p.getId(), p.getProductoNombre(), "ampliar",
            "Préstamo " + p.getNumero() + " · devolución prevista "
                + (p.getFechaDevolucionPrevista() != null ? p.getFechaDevolucionPrevista().format(FMT) : "—")
                + " a " + nuevaFecha.format(FMT));
    }

    /** Deshacer of Ampliar plazo: back to the date it had. */
    public void deshacerAmpliacion(Prestamo p) throws SQLException {
        if (!com.sibim.session.Permisos.prestaBienes()) throw new SecurityException(SIN_PERMISO);
        exigirEntreAreasPropias(p.getAreaOrigen(), p.getAreaDestino());
        repo.cambiarFechaPrevista(p.getId(), p.getFechaDevolucionPrevista());
        auditRepo.log("prestamo", p.getId(), p.getProductoNombre(), "ampliar",
            "Préstamo " + p.getNumero() + " · plazo ampliado deshecho: vuelve al "
                + p.getFechaDevolucionPrevista().format(FMT));
    }

    /** A devolución can't be dated in the future, nor before the bien was lent. */
    public static String fechaDeDevolucionInvalida(Prestamo p, LocalDate fecha) {
        if (fecha == null) return "Escribe la fecha en que lo devolvieron";
        if (fecha.isAfter(LocalDate.now())) return "La fecha de devolución no puede ser posterior a hoy";
        if (p.getFechaPrestamo() != null && fecha.isBefore(p.getFechaPrestamo()))
            return "No puede ser antes del préstamo (" + p.getFechaPrestamo().format(FMT) + ")";
        return null;
    }

    static final String SIN_PERMISO = "Solo Patrimonio (administrador) registra préstamos y sus devoluciones.";
    static final String FUERA_DE_SECRETARIA =
        "Un secretario solo presta bienes de su secretaría, y solo a sus propias direcciones.";

    /** Patrimonio lends between any two áreas; a secretario only inside his
     *  secretaría — the bien must be his and so must the área that receives it. */
    private static void exigirEntreAreasPropias(String areaOrigen, String areaDestino) {
        if (!com.sibim.session.Permisos.prestaBienes()) throw new SecurityException(SIN_PERMISO);
        if (!com.sibim.session.Permisos.esAreaPropia(areaOrigen) || !com.sibim.session.Permisos.esAreaPropia(areaDestino))
            throw new SecurityException(FUERA_DE_SECRETARIA);
    }

    public void devolver(String prestamoId, LocalDate fechaDevolucionReal) throws SQLException {
        if (!com.sibim.session.Permisos.prestaBienes()) throw new SecurityException(SIN_PERMISO);
        if (fechaDevolucionReal == null) fechaDevolucionReal = LocalDate.now();
        Prestamo p = repo.findById(prestamoId);
        if (p != null) exigirEntreAreasPropias(p.getAreaOrigen(), p.getAreaDestino());
        else com.sibim.session.Permisos.exigirGestionDeDocumentos(SIN_PERMISO);
        repo.devolver(prestamoId, fechaDevolucionReal);
        if (p != null)
            auditRepo.log("prestamo", prestamoId, p.getProductoNombre(), "devolver",
                "Préstamo " + p.getNumero() + " devuelto por " + p.getResponsableNombre());
    }

    public File exportarPdf(Prestamo prestamo) throws Exception {
        return comprobante(List.of(prestamo));
    }

    /** Several at once: the ones registered together (same área, person and date) in one
     *  comprobante with all their bienes; otherwise one each, in one file to print in one go. */
    public File exportarPdf(List<Prestamo> prestamos) throws Exception {
        java.util.Map<String, List<Prestamo>> grupos = new java.util.LinkedHashMap<>();
        for (Prestamo p : prestamos)
            grupos.computeIfAbsent(p.getAreaOrigen() + "|" + p.getAreaDestino() + "|" + p.getResponsableNombre() + "|"
                + p.getFechaPrestamo() + "|" + p.getFechaDevolucionPrevista(), k -> new java.util.ArrayList<>()).add(p);
        if (grupos.size() == 1) return comprobante(prestamos);
        List<File> partes = new java.util.ArrayList<>();
        for (List<Prestamo> g : grupos.values()) partes.add(comprobante(g));
        return unirPdfs(partes, "sibim_prestamos_");
    }

    /** The comprobante in the look of the resguardo (2-dic-2026): who lends, who receives and until
     *  when, each bien with its folio and photograph, the firmas, and room for the devolución. */
    private File comprobante(List<Prestamo> ps) throws IOException {
        File file = File.createTempFile("sibim_prestamo_", ".pdf");
        file.deleteOnExit();
        Prestamo p = ps.get(0);
        boolean devueltos = ps.stream().allMatch(x -> Prestamo.ESTADO_DEVUELTO.equals(x.getEstado()));
        boolean vencido = !devueltos && ps.stream().anyMatch(x -> x.isVencidoCalc() || Prestamo.ESTADO_VENCIDO.equals(x.getEstado()));
        String estado = devueltos ? "DEVUELTO" : vencido ? "VENCIDO" : "ACTIVO";
        List<String> ids = ps.stream().map(Prestamo::getProductoId).filter(java.util.Objects::nonNull).toList();
        java.util.Map<String, Producto> bienes = new java.util.HashMap<>();
        try {
            java.util.Set<String> buscados = new java.util.HashSet<>(ids);
            for (Producto b : new ProductoService().getAll()) if (buscados.contains(b.getId())) bienes.put(b.getId(), b);
        } catch (Exception e) { /* without the inventory, no serie: the comprobante still prints */ }
        java.util.Map<String, com.itextpdf.io.image.ImageData> fotos = DocumentoPdf.fotos(ids);
        String folios = ps.size() == 1 ? p.getNumero() : ps.get(0).getNumero() + " a " + ps.get(ps.size() - 1).getNumero();
        ReporteService rs = ReporteService.getInstance();
        try (DocumentoPdf d = new DocumentoPdf(file, orgName())) {
            d.encabezado(rs.loadHeaderLogo(), "COMPROBANTE DE PRÉSTAMO", ps.size() > 1 ? ps.size() + " BIENES" : null,
                vencido ? COLOR_WARN : DocumentoPdf.GUINDA);
            d.folio(folios, p.getFechaPrestamo(), estado, vencido ? COLOR_WARN : devueltos ? COLOR_MUTED : DocumentoPdf.GUINDA);
            d.datos(new String[]{"Área que presta:", p.getAreaOrigen()},
                new String[]{"Prestado a:", p.getAreaDestino()},
                new String[]{"Quién recibe:", p.getResponsableNombre()},
                new String[]{"Cargo:", p.getResponsableCargo()},
                new String[]{"Se devuelve el:", p.getFechaDevolucionPrevista() != null ? p.getFechaDevolucionPrevista().format(FMT) : null},
                new String[]{"Motivo / uso:", p.getMotivo()});
            d.titulo(ps.size() == 1 ? "BIEN PRESTADO" : "BIENES PRESTADOS");
            Table t = d.tabla(new String[]{"#", "Folio", "Código", "Descripción", "Serie", "Fotografía"},
                new float[]{0.35f, 1.65f, 0.95f, 2.5f, 1.05f, 2.3f});
            int i = 0;
            for (Prestamo x : ps) {
                boolean alt = i % 2 == 1;
                Producto b = x.getProductoId() != null ? bienes.get(x.getProductoId()) : null;
                t.addCell(d.celda(String.valueOf(++i), alt));
                t.addCell(d.celda(x.getNumero(), alt));
                t.addCell(d.celda(orDash(x.getProductoCodigo()), alt));
                t.addCell(d.celda(x.getProductoNombre(), alt));
                t.addCell(d.celda(b != null ? orDash(b.getNumeroSerie()) : "—", alt));
                t.addCell(d.foto(x.getProductoId() != null ? fotos.get(x.getProductoId()) : null, alt));
            }
            d.doc.add(t);
            if (vencido)
                d.aviso("Este préstamo está vencido: se debía devolver el "
                    + (p.getFechaDevolucionPrevista() != null ? p.getFechaDevolucionPrevista().format(FMT) : "—") + ".");
            boolean uno = ps.size() == 1;
            d.nota("Quien recibe queda a cargo del uso, el cuidado y la conservación " + (uno ? "del bien" : "de los bienes")
                + " y " + (uno ? "lo" : "los") + " regresa en la fecha acordada en el estado en que " + (uno ? "lo" : "los")
                + " recibe. " + (uno ? "El bien conserva su número de inventario y sigue siendo" : "Los bienes conservan su número de inventario y siguen siendo")
                + " del área que " + (uno ? "lo" : "los") + " presta.");
            d.firmas(new String[]{"ENTREGA", rs.firmaElabora(), "Recursos Materiales y Patrimonio"},
                new String[]{"RECIBE", p.getResponsableNombre(), p.getResponsableCargo()});
            java.time.LocalDate real = ps.stream().map(Prestamo::getFechaDevolucionReal).filter(java.util.Objects::nonNull)
                .max(java.time.LocalDate::compareTo).orElse(null);
            d.titulo("DEVOLUCIÓN");
            d.nota("Fecha en que se devuelve: " + (devueltos && real != null ? real.format(FMT) : "____________________")
                + "      Estado en que regresa: ______________________________");
            d.firmas(new String[]{"RECIBE DE REGRESO", null, "Recursos Materiales y Patrimonio"},
                new String[]{"DEVUELVE", p.getResponsableNombre(), p.getResponsableCargo()});
            d.pie();
        }
        return file;
    }

    /** The pages of {@code partes}, in order, in a single PDF. */
    static File unirPdfs(List<File> partes, String prefijo) throws IOException {
        File file = File.createTempFile(prefijo, ".pdf");
        file.deleteOnExit();
        try (PdfDocument destino = new PdfDocument(new PdfWriter(file.getAbsolutePath()))) {
            com.itextpdf.kernel.utils.PdfMerger merger = new com.itextpdf.kernel.utils.PdfMerger(destino);
            for (File f : partes) {
                try (PdfDocument origen = new PdfDocument(new com.itextpdf.kernel.pdf.PdfReader(f.getAbsolutePath()))) {
                    merger.merge(origen, 1, origen.getNumberOfPages());
                }
            }
        }
        return file;
    }

    public File exportarExcel(java.util.List<Prestamo> prestamos) throws Exception {
        String[] headers = {"Folio", "Bien", "Código", "Área Origen", "Área Destino",
                            "Responsable", "Cargo", "Motivo", "Fecha Préstamo",
                            "Dev. Prevista", "Dev. Real", "Estado"};
        File file = File.createTempFile("sibim_prestamos_", ".xlsx");
        file.deleteOnExit();
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
            org.apache.poi.ss.usermodel.Sheet sheet = wb.createSheet("Préstamos");

            org.apache.poi.ss.usermodel.CellStyle hStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font hFont = wb.createFont();
            hFont.setBold(true);
            hFont.setColor(org.apache.poi.ss.usermodel.IndexedColors.WHITE.getIndex());
            hStyle.setFont(hFont);
            hStyle.setFillForegroundColor(new org.apache.poi.xssf.usermodel.XSSFColor(
                new byte[]{(byte)162, (byte)35, (byte)45}, null));   // guinda, like every other formato
            hStyle.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);

            org.apache.poi.ss.usermodel.Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                org.apache.poi.ss.usermodel.Cell c = headerRow.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(hStyle);
            }

            int rowNum = 1;
            for (Prestamo p : prestamos) {
                org.apache.poi.ss.usermodel.Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(p.getNumero() != null ? p.getNumero() : "");
                row.createCell(1).setCellValue(p.getProductoNombre() != null ? p.getProductoNombre() : "");
                row.createCell(2).setCellValue(p.getProductoCodigo() != null ? p.getProductoCodigo() : "");
                row.createCell(3).setCellValue(p.getAreaOrigen() != null ? p.getAreaOrigen() : "");
                row.createCell(4).setCellValue(p.getAreaDestino() != null ? p.getAreaDestino() : "");
                row.createCell(5).setCellValue(p.getResponsableNombre() != null ? p.getResponsableNombre() : "");
                row.createCell(6).setCellValue(p.getResponsableCargo() != null ? p.getResponsableCargo() : "");
                row.createCell(7).setCellValue(p.getMotivo() != null ? p.getMotivo() : "");
                row.createCell(8).setCellValue(p.getFechaPrestamo() != null ? p.getFechaPrestamo().format(FMT) : "");
                row.createCell(9).setCellValue(p.getFechaDevolucionPrevista() != null ? p.getFechaDevolucionPrevista().format(FMT) : "");
                row.createCell(10).setCellValue(p.getFechaDevolucionReal() != null ? p.getFechaDevolucionReal().format(FMT) : "");
                row.createCell(11).setCellValue(p.getEstado() != null ? p.getEstado() : "");
            }

            for (int i = 0; i < headers.length; i++) sheet.autoSizeColumn(i);
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(file)) { wb.write(fos); }
        }
        return file;
    }

    private String orgName() {
        String org = cfgRepo.get("nombre_ayuntamiento", "");
        String mun = cfgRepo.get("municipio", "");
        if (org.isBlank()) return "H. Ayuntamiento Municipal";
        return mun.isBlank() ? org : org + " · " + mun;
    }

    private String orDash(String v) { return (v != null && !v.isBlank()) ? v : "—"; }
}
