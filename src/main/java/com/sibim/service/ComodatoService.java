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
import com.sibim.model.Comodato;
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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class ComodatoService {

    private final ComodatoRepository      repo;
    private final ProductoRepository      productoRepo;
    private final PrestamoRepository      prestamoRepo;
    private final ConfiguracionRepository cfgRepo;
    private final AuditLogRepository      auditRepo;
    private final ReporteService          reporteService = new ReporteService();

    public ComodatoService() {
        this(new ComodatoRepository(), new ProductoRepository(), new PrestamoRepository(),
             new ConfiguracionRepository(), new AuditLogRepository());
    }

    ComodatoService(ComodatoRepository repo, ProductoRepository productoRepo,
                    PrestamoRepository prestamoRepo,
                    ConfiguracionRepository cfgRepo, AuditLogRepository auditRepo) {
        this.repo         = repo;
        this.productoRepo  = productoRepo;
        this.prestamoRepo  = prestamoRepo;
        this.cfgRepo      = cfgRepo;
        this.auditRepo    = auditRepo;
    }

    // Guinda header — rgb(162, 35, 45) = Pantone 1805 C
    private static final DeviceRgb COLOR_HEADER  = new DeviceRgb(162, 35, 45);
    private static final DeviceRgb COLOR_SUBHEAD = new DeviceRgb(252, 240, 241);  // guinda-50
    private static final DeviceRgb COLOR_MUTED   = new DeviceRgb(100, 116, 139);
    private static final DeviceRgb COLOR_WARN    = new DeviceRgb(146, 64, 14);    // amber-800
    private static final DateTimeFormatter FMT   = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    // ── Public API ────────────────────────────────────────────────────────────

    public List<Comodato> getAll() throws SQLException     { return repo.findAll(); }
    public List<Comodato> getVigentes() throws SQLException { return repo.findVigentes(); }
    public List<Comodato> getVencidos() throws SQLException { return repo.findVencidos(); }

    public int actualizarVencidos() throws SQLException    { return repo.updateVencidos(); }

    public Comodato crear(String productoId, String entidadReceptora,
                          String contactoNombre, String contactoCargo,
                          String domicilio, String motivo, String condiciones,
                          LocalDate fechaInicio, LocalDate fechaFin) throws Exception {
        soloAdministrador();
        if (productoId == null || productoId.isBlank())
            throw new IllegalArgumentException("Debe seleccionar un bien");
        if (entidadReceptora == null || entidadReceptora.isBlank())
            throw new IllegalArgumentException("La entidad receptora es obligatoria");
        if (contactoNombre == null || contactoNombre.isBlank())
            throw new IllegalArgumentException("El nombre del contacto es obligatorio");
        if (fechaInicio == null)
            throw new IllegalArgumentException("La fecha de inicio es obligatoria");
        if (fechaFin != null && !fechaFin.isAfter(fechaInicio))
            throw new IllegalArgumentException("La fecha de fin debe ser posterior a la fecha de inicio");

        Producto producto = productoRepo.findById(productoId)
            .orElseThrow(() -> new IllegalArgumentException("Bien no encontrado"));
        PrestamoService.exigirDisponible(producto);
        if (repo.existeVigentePorProducto(productoId))
            throw new IllegalArgumentException("Este bien ya tiene un comodato vigente — concluye o rescinde el anterior primero");

        if (prestamoRepo.existsActivoForProducto(productoId))
            throw new IllegalArgumentException("El bien ya tiene un préstamo activo — debe devolverse antes de crear un comodato");

        Comodato c = new Comodato();
        c.setProductoId(productoId);
        c.setProductoNombre(producto.getNombre());
        c.setProductoCodigo(producto.getCodigo());
        c.setEntidadReceptora(entidadReceptora.trim());
        c.setContactoNombre(com.sibim.util.NombrePersona.sinTitulos(contactoNombre.trim()));
        c.setContactoCargo(contactoCargo != null ? contactoCargo.trim() : null);
        c.setDomicilio(domicilio != null ? domicilio.trim() : null);
        c.setMotivo(motivo != null ? motivo.trim() : null);
        c.setCondiciones(condiciones != null ? condiciones.trim() : null);
        c.setFechaInicio(fechaInicio);
        c.setFechaFin(fechaFin);

        Comodato saved = repo.save(c);
        auditRepo.log("comodato", saved.getId(), saved.getProductoNombre(), "crear",
            "Comodato " + saved.getNumero() + " · " + saved.getEntidadReceptora()
                + " · Inicio: " + fechaInicio.format(FMT)
                + (fechaFin != null ? " · Fin: " + fechaFin.format(FMT) : ""));
        return saved;
    }

    /** A comodato lends a bien to an outside entity: only the administrator
     *  (Patrimonio) creates, concludes or rescinds one; áreas only see them. */
    static final String SOLO_ADMIN = "Solo el administrador (Patrimonio) gestiona los comodatos.";

    private static void soloAdministrador() {
        com.sibim.session.Permisos.exigirGestionDeDocumentos(SOLO_ADMIN);
    }

    public void concluir(String id, LocalDate fechaDevolucionReal) throws SQLException {
        soloAdministrador();
        if (fechaDevolucionReal == null) fechaDevolucionReal = LocalDate.now();
        Comodato c = repo.findById(id);
        repo.concluir(id, fechaDevolucionReal);
        if (c != null)
            auditRepo.log("comodato", id, c.getProductoNombre(), "concluir",
                "Comodato " + c.getNumero() + " concluido — devolución: " + fechaDevolucionReal.format(FMT));
    }

    public void rescindir(String id, String motivo) throws SQLException {
        soloAdministrador();
        Comodato c = repo.findById(id);
        repo.rescindir(id);
        if (c != null)
            auditRepo.log("comodato", id, c.getProductoNombre(), "rescindir",
                "Comodato " + c.getNumero() + " rescindido" + (motivo != null && !motivo.isBlank() ? " · " + motivo : ""));
    }

    /** Several bienes to the same entity, one folio each; all or nothing, as in préstamos. */
    public List<Comodato> crearVarios(List<String> productoIds, String entidadReceptora,
                                      String contactoNombre, String contactoCargo,
                                      String domicilio, String motivo, String condiciones,
                                      LocalDate fechaInicio, LocalDate fechaFin) throws Exception {
        if (productoIds == null || productoIds.isEmpty())
            throw new IllegalArgumentException("Debe seleccionar un bien");
        List<Comodato> hechos = new java.util.ArrayList<>();
        try {
            for (String id : productoIds)
                hechos.add(crear(id, entidadReceptora, contactoNombre, contactoCargo, domicilio, motivo, condiciones,
                    fechaInicio, fechaFin));
        } catch (Exception e) {
            for (Comodato c : hechos) {
                try { repo.eliminar(c.getId()); } catch (Exception ignorada) { /* stays; the error says what failed */ }
            }
            if (hechos.isEmpty()) throw e;
            throw new IllegalArgumentException("No se registró ninguno: " + e.getMessage(), e);
        }
        return hechos;
    }

    /** Deshacer right after registering. */
    public void quitarRecienRegistrados(List<Comodato> comodatos) throws SQLException {
        soloAdministrador();
        for (Comodato c : comodatos) {
            repo.eliminar(c.getId());
            auditRepo.log("comodato", c.getId(), c.getProductoNombre(), "cancelar",
                "Comodato " + c.getNumero() + " quitado con Deshacer al registrarlo");
        }
    }

    /** Deshacer of Concluir or Rescindir: in force again. */
    public void deshacerCierre(Comodato c) throws SQLException {
        soloAdministrador();
        repo.reabrir(c.getId());
        auditRepo.log("comodato", c.getId(), c.getProductoNombre(), "reabrir",
            "Comodato " + c.getNumero() + " · cierre deshecho, sigue vigente");
    }

    /** Ampliar plazo; {@code nuevaFin} null = sin fecha de término. */
    public void ampliar(Comodato c, LocalDate nuevaFin) throws SQLException {
        soloAdministrador();
        if (nuevaFin != null && !nuevaFin.isAfter(LocalDate.now()))
            throw new IllegalArgumentException("La nueva fecha de fin debe ser posterior a hoy");
        repo.cambiarFechaFin(c.getId(), nuevaFin);
        auditRepo.log("comodato", c.getId(), c.getProductoNombre(), "ampliar",
            "Comodato " + c.getNumero() + " · fin " + (c.getFechaFin() != null ? c.getFechaFin().format(FMT) : "sin fecha")
                + " a " + (nuevaFin != null ? nuevaFin.format(FMT) : "sin fecha de término"));
    }

    /** Deshacer of Ampliar plazo. */
    public void deshacerAmpliacion(Comodato c) throws SQLException {
        soloAdministrador();
        repo.cambiarFechaFin(c.getId(), c.getFechaFin());
        auditRepo.log("comodato", c.getId(), c.getProductoNombre(), "ampliar",
            "Comodato " + c.getNumero() + " · plazo ampliado deshecho");
    }

    /** It can't come back in the future, nor before it started. */
    public static String fechaDeDevolucionInvalida(Comodato c, LocalDate fecha) {
        if (fecha == null) return "Escribe la fecha en que lo devolvieron";
        if (fecha.isAfter(LocalDate.now())) return "La fecha de devolución no puede ser posterior a hoy";
        if (c.getFechaInicio() != null && fecha.isBefore(c.getFechaInicio()))
            return "No puede ser antes del inicio (" + c.getFechaInicio().format(FMT) + ")";
        return null;
    }

    public File exportarPdf(Comodato c) throws Exception {
        return documento(List.of(c));
    }

    /** Several at once: the ones of the same entity and dates in one document with all their
     *  bienes; otherwise one each, in one file. */
    public File exportarPdf(List<Comodato> comodatos) throws Exception {
        java.util.Map<String, List<Comodato>> grupos = new java.util.LinkedHashMap<>();
        for (Comodato c : comodatos)
            grupos.computeIfAbsent(c.getEntidadReceptora() + "|" + c.getContactoNombre() + "|" + c.getFechaInicio() + "|" + c.getFechaFin(),
                k -> new java.util.ArrayList<>()).add(c);
        if (grupos.size() == 1) return documento(comodatos);
        List<File> partes = new java.util.ArrayList<>();
        for (List<Comodato> g : grupos.values()) partes.add(documento(g));
        return PrestamoService.unirPdfs(partes, "sibim_comodatos_");
    }

    /** The comodato in the look of the resguardo (2-dic-2026): the entity and its contact, the
     *  plazo, each bien with its folio and photograph, the condiciones and both firmas. */
    private File documento(List<Comodato> cs) throws IOException {
        File file = File.createTempFile("sibim_comodato_", ".pdf");
        file.deleteOnExit();
        Comodato c = cs.get(0);
        boolean vencido = cs.stream().anyMatch(x -> x.isVencido() || Comodato.ESTADO_VENCIDO.equals(x.getEstado()));
        String estado = c.isConcluido() ? "CONCLUIDO" : c.isRescindido() ? "RESCINDIDO" : vencido ? "VENCIDO" : "VIGENTE";
        DeviceRgb color = c.isRescindido() ? new DeviceRgb(127, 29, 29) : vencido ? COLOR_WARN
            : c.isConcluido() ? COLOR_MUTED : DocumentoPdf.GUINDA;
        List<String> ids = cs.stream().map(Comodato::getProductoId).filter(java.util.Objects::nonNull).toList();
        java.util.Map<String, Producto> bienes = new java.util.HashMap<>();
        try {
            java.util.Set<String> buscados = new java.util.HashSet<>(ids);
            for (Producto b : new ProductoService().getAll()) if (buscados.contains(b.getId())) bienes.put(b.getId(), b);
        } catch (Exception e) { /* without the inventory, no serie */ }
        java.util.Map<String, com.itextpdf.io.image.ImageData> fotos = DocumentoPdf.fotos(ids);
        String folios = cs.size() == 1 ? java.util.Objects.requireNonNullElse(c.getNumero(), "CDT")
            : cs.get(0).getNumero() + " a " + cs.get(cs.size() - 1).getNumero();
        try (DocumentoPdf d = new DocumentoPdf(file, orgName())) {
            d.encabezado(reporteService.loadHeaderLogo(), "COMODATO DE BIENES MUNICIPALES",
                cs.size() > 1 ? cs.size() + " BIENES" : null, vencido ? COLOR_WARN : DocumentoPdf.GUINDA);
            d.folio(folios, c.getFechaInicio(), estado, color);
            d.datos(new String[]{"Entidad que recibe:", c.getEntidadReceptora()},
                new String[]{"Representante:", c.getContactoNombre()},
                new String[]{"Cargo:", c.getContactoCargo()},
                new String[]{"Domicilio:", c.getDomicilio()},
                new String[]{"Del:", c.getFechaInicio() != null ? c.getFechaInicio().format(FMT) : null},
                new String[]{"Al:", c.getFechaFin() != null ? c.getFechaFin().format(FMT) : "Sin fecha de término"},
                new String[]{"Devuelto el:", c.getFechaDevolucionReal() != null ? c.getFechaDevolucionReal().format(FMT) : null},
                new String[]{"Para qué:", c.getMotivo()});
            d.titulo(cs.size() == 1 ? "BIEN EN COMODATO" : "BIENES EN COMODATO");
            Table t = d.tabla(new String[]{"#", "Folio", "Código", "Descripción", "Serie", "Fotografía"},
                new float[]{0.35f, 1.65f, 0.95f, 2.5f, 1.05f, 2.3f});
            int i = 0;
            for (Comodato x : cs) {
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
                d.aviso("Este comodato está vencido: terminaba el " + (c.getFechaFin() != null ? c.getFechaFin().format(FMT) : "—") + ".");
            boolean uno = cs.size() == 1;
            d.titulo("CONDICIONES");
            d.nota((c.getCondiciones() != null && !c.getCondiciones().isBlank() ? c.getCondiciones().trim() + " " : "")
                + (uno ? "El bien sigue siendo" : "Los bienes siguen siendo") + " patrimonio del municipio. La entidad " + (uno ? "lo" : "los")
                + " usa para lo aquí dicho, " + (uno ? "lo" : "los") + " cuida, responde por su pérdida o daño y " + (uno ? "lo" : "los")
                + " devuelve al terminar el plazo o cuando el municipio " + (uno ? "lo" : "los") + " requiera.");
            d.firmas(new String[]{"POR EL MUNICIPIO", reporteService.firmaElabora(), "Recursos Materiales y Patrimonio"},
                new String[]{"POR LA ENTIDAD", c.getContactoNombre(),
                    (c.getContactoCargo() != null && !c.getContactoCargo().isBlank() ? c.getContactoCargo().trim() + " · " : "") + c.getEntidadReceptora()});
            d.pie();
        }
        return file;
    }

    // ── PDF generation ────────────────────────────────────────────────────────

    private String orgName() {
        String org = cfgRepo.get("nombre_ayuntamiento", "");
        String mun = cfgRepo.get("municipio", "");
        if (org.isBlank()) return "H. Ayuntamiento Municipal";
        return mun.isBlank() ? org : org + " · " + mun;
    }

    private String orDash(String v) { return (v != null && !v.isBlank()) ? v : "—"; }
}
