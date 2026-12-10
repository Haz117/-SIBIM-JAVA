package com.sibim.service;

import com.sibim.config.Areas;
import com.sibim.model.FormularioPdf;
import com.sibim.model.Producto;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.FormularioPdfRepository;
import com.sibim.session.Permisos;
import com.sibim.session.SessionManager;
import com.sibim.util.FormatUtils;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.form.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.SQLException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.BiFunction;

/**
 * Forms with fields to fill (AcroForm PDFs, like the ones of a trámite) filled from SIBIM
 * (10-dic-2026: «agrega PDF con campos AcroForms, son como para trámites de visa o formularios;
 * el objetivo es llenar los PDF desde el sistema»).
 *
 * <p>Patrimonio uploads the PDF once; SIBIM reads its fields and proposes, by their names, what
 * fills each one ({@link #sugerir}); Patrimonio checks it and saves. Then anyone fills it with the
 * bienes they choose: one copy per bien, all in one PDF, its fields still editable to finish by
 * hand (or fixed, to print). PDFBox does it: iText writes SIBIM's own PDFs.
 */
public class FormularioPdfService extends ReporteService {

    private static final Logger log = LoggerFactory.getLogger(FormularioPdfService.class);

    /** What a field of the PDF is. Signatures and buttons are not filled. */
    public enum Tipo {
        TEXTO("Texto"), CASILLA("Casilla"), OPCION("Opción"), LISTA("Lista"), FIRMA("Firma"), BOTON("Botón");
        public final String nombre;
        Tipo(String nombre) { this.nombre = nombre; }
    }

    /** A field of the PDF: its full name (the key of the regla), what it says (its tooltip or its
     *  name, readable), its kind, its options (casilla, opción, lista) and its page (1, 2…). */
    public record Campo(String nombre, String titulo, Tipo tipo, List<String> opciones, int pagina) {
        public boolean seLlena() { return tipo != Tipo.FIRMA && tipo != Tipo.BOTON; }
    }

    /** A dato of SIBIM a field can take: its key (kept in the regla), what it is called, its group. */
    public record Dato(String clave, String etiqueta, String grupo, BiFunction<FormularioPdfService, Producto, String> valor) {}

    public static final String DEL_BIEN = "Del bien", DONDE_ESTA = "Dónde está", DEL_VEHICULO = "Del vehículo",
        GENERALES = "Del municipio y la fecha";

    private static final DateTimeFormatter LARGA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.of("es", "MX"));

    public static final List<Dato> DATOS = List.of(
        new Dato("codigo", "Número de inventario", DEL_BIEN, (s, p) -> p != null ? p.getCodigo() : null),
        new Dato("nombre", "Nombre / descripción del bien", DEL_BIEN, (s, p) -> p != null ? p.getNombre() : null),
        new Dato("descripcion", "Descripción completa", DEL_BIEN, (s, p) -> p != null ? p.getDescripcion() : null),
        new Dato("categoria", "Categoría", DEL_BIEN, (s, p) -> p != null ? p.getCategoriaNombre() : null),
        new Dato("marca", "Marca", DEL_BIEN, (s, p) -> p != null ? p.getMarca() : null),
        new Dato("modelo", "Modelo", DEL_BIEN, (s, p) -> p != null ? p.getModelo() : null),
        new Dato("numero_serie", "Número de serie", DEL_BIEN, (s, p) -> p != null ? p.getNumeroSerie() : null),
        new Dato("estado_fisico", "Estado físico", DEL_BIEN, (s, p) -> p != null ? p.getEstadoFisico() : null),
        new Dato("cantidad", "Cantidad", DEL_BIEN, (s, p) -> p != null ? String.valueOf(p.getStockActual()) : null),
        new Dato("costo", "Costo de adquisición", DEL_BIEN,
            (s, p) -> p != null && p.getValorTotal() != null ? Permisos.pesos(p.getValorTotal()) : null),
        new Dato("valor_libros", "Valor en libros (depreciado)", DEL_BIEN,
            (s, p) -> p != null && p.getValorDepreciadoTotal() != null ? Permisos.pesos(p.getValorDepreciadoTotal()) : null),
        new Dato("fecha_adquisicion", "Fecha de adquisición", DEL_BIEN,
            (s, p) -> p != null && p.getFechaAdquisicion() != null ? FormatUtils.formatDate(p.getFechaAdquisicion()) : null),
        new Dato("proveedor", "Proveedor", DEL_BIEN, (s, p) -> p != null ? p.getProveedor() : null),
        new Dato("numero_factura", "Número de factura", DEL_BIEN, (s, p) -> p != null ? p.getNumeroFactura() : null),
        new Dato("folio_fiscal", "Folio fiscal (UUID) de la factura", DEL_BIEN, (s, p) -> p != null ? p.getFolioFiscal() : null),
        new Dato("clave_armonizada", "Clave armonizada (CONAC)", DEL_BIEN, (s, p) -> p != null ? p.getClaveArmonizada() : null),
        new Dato("clave_siacor", "Clave SIACOR", DEL_BIEN, (s, p) -> p != null ? p.getClaveSiacor() : null),

        new Dato("area", "Área", DONDE_ESTA, (s, p) -> p != null ? p.getArea() : null),
        new Dato("dependencia", "Secretaría (dependencia del área)", DONDE_ESTA,
            (s, p) -> p != null && p.getArea() != null ? Areas.dependenciaDe(p.getArea()) : null),
        new Dato("titular_area", "Titular del área", DONDE_ESTA,
            (s, p) -> p != null && p.getArea() != null ? s.config(TitularesArea.clave(p.getArea()), "") : null),
        new Dato("ubicacion", "Ubicación", DONDE_ESTA, (s, p) -> p != null ? p.getUbicacion() : null),
        new Dato("resguardante", "Resguardante", DONDE_ESTA, (s, p) -> p != null ? p.getResguardante() : null),

        new Dato("tipo_bien", "Tipo de vehículo", DEL_VEHICULO, (s, p) -> p != null ? p.getTipoBien() : null),
        new Dato("color", "Color", DEL_VEHICULO, (s, p) -> p != null ? p.getColor() : null),
        new Dato("no_motor", "Número de motor", DEL_VEHICULO, (s, p) -> p != null ? p.getNoMotor() : null),
        new Dato("cilindraje", "Cilindraje", DEL_VEHICULO, (s, p) -> p != null ? p.getCilindraje() : null),
        new Dato("tarjeta_circulacion", "Tarjeta de circulación", DEL_VEHICULO, (s, p) -> p != null ? p.getNoTarjetaCirculacion() : null),
        new Dato("poliza", "Póliza de seguro", DEL_VEHICULO, (s, p) -> p != null ? p.getNoPolizaSeguro() : null),

        new Dato("ayuntamiento", "Nombre del ayuntamiento", GENERALES, (s, p) -> s.config("nombre_ayuntamiento", "")),
        new Dato("municipio", "Municipio", GENERALES, (s, p) -> s.config("municipio", "")),
        new Dato("rfc", "RFC del municipio", GENERALES, (s, p) -> s.config(ReporteResguardoVehicularService.CLAVE_RFC, "")),
        new Dato("domicilio", "Domicilio del municipio", GENERALES,
            (s, p) -> s.config(ReporteResguardoVehicularService.CLAVE_DOMICILIO, "")),
        new Dato("elabora", "Quien elabora (Patrimonio)", GENERALES, (s, p) -> s.firmaElabora()),
        new Dato("fecha_hoy", "Fecha de hoy (" + FormatUtils.formatDate(LocalDate.now()) + ")", GENERALES,
            (s, p) -> FormatUtils.formatDate(s.hoy)),
        new Dato("fecha_hoy_larga", "Fecha de hoy, con letra (" + LocalDate.now().format(LARGA) + ")", GENERALES,
            (s, p) -> s.hoy.format(LARGA)),
        // A date in three boxes (día, mes, año), as many forms of trámites have it.
        new Dato("fecha_dia", "Día de hoy (" + LocalDate.now().format(DateTimeFormatter.ofPattern("dd")) + ")", GENERALES,
            (s, p) -> s.hoy.format(DateTimeFormatter.ofPattern("dd"))),
        new Dato("fecha_mes", "Mes de hoy (" + LocalDate.now().format(DateTimeFormatter.ofPattern("MM")) + ")", GENERALES,
            (s, p) -> s.hoy.format(DateTimeFormatter.ofPattern("MM"))),
        new Dato("fecha_anio", "Año de hoy (" + LocalDate.now().getYear() + ")", GENERALES,
            (s, p) -> String.valueOf(s.hoy.getYear())));

    private static final Map<String, Dato> POR_CLAVE = new LinkedHashMap<>();
    static { for (Dato d : DATOS) POR_CLAVE.put(d.clave(), d); }

    public static Dato dato(String clave) { return clave == null ? null : POR_CLAVE.get(clave); }

    private final FormularioPdfRepository repo;
    private final AuditLogRepository audit = new AuditLogRepository();
    LocalDate hoy = LocalDate.now();

    public FormularioPdfService() { this(new FormularioPdfRepository()); }
    public FormularioPdfService(FormularioPdfRepository repo) { super(); this.repo = repo; }

    // ── The forms ──────────────────────────────────────────────────────────────

    public List<FormularioPdf> todos() throws SQLException { return repo.findAll(); }

    /** A new form from {@code pdf}: its fields read and what fills each one proposed, saved.
     *  Patrimonio only. */
    public FormularioPdf agregar(File pdf, String nombre) throws Exception {
        soloRecursosMateriales();
        if (pdf.length() > FormularioPdfRepository.MAX_BYTES)
            throw new ProductoService.ValidationException("El PDF pesa más de 10 MB: un formulario pesa mucho menos");
        byte[] bytes = Files.readAllBytes(pdf.toPath());
        List<Campo> campos = leerCampos(bytes);
        String n = nombre == null || nombre.isBlank() ? nombreDeArchivo(pdf.getName()) : nombre.trim().replaceAll("\\s+", " ");
        if (repo.existeNombre(n, null))
            throw new ProductoService.ValidationException("Ya hay un formulario llamado «" + n + "»: ponle otro nombre");
        FormularioPdf f = new FormularioPdf();
        f.setNombre(n);
        f.setArchivoNombre(pdf.getName());
        f.setArchivo(bytes);
        f.setCampos(sugerir(campos));
        f.setCreadoPor(SessionManager.getCurrentUser() != null ? SessionManager.getCurrentUser().getNombre() : null);
        repo.save(f);
        audit.log("formulario_pdf", f.getId(), f.getNombre(), "crear",
            "Formulario PDF agregado: " + pdf.getName() + " · " + FormatUtils.plural(campos.size(), "campo", "campos")
                + " · SIBIM llena " + f.camposQueLlena());
        return f;
    }

    /** Its name and what fills each field. Patrimonio only. */
    public void guardar(FormularioPdf f) throws Exception {
        soloRecursosMateriales();
        if (f.getNombre() == null || f.getNombre().isBlank())
            throw new ProductoService.ValidationException("Escribe el nombre del formulario");
        f.setNombre(f.getNombre().trim().replaceAll("\\s+", " "));
        if (repo.existeNombre(f.getNombre(), f.getId()))
            throw new ProductoService.ValidationException("Ya hay otro formulario llamado «" + f.getNombre() + "»");
        repo.save(f);
        audit.log("formulario_pdf", f.getId(), f.getNombre(), "actualizar",
            "Formulario PDF: qué lleva cada campo · SIBIM llena " + f.camposQueLlena());
    }

    public void quitar(FormularioPdf f) throws Exception {
        soloRecursosMateriales();
        repo.delete(f.getId());
        audit.log("formulario_pdf", f.getId(), f.getNombre(), "eliminar", "Formulario PDF quitado");
    }

    private static void soloRecursosMateriales() throws ProductoService.ValidationException {
        if (!SessionManager.isAdmin())
            throw new ProductoService.ValidationException("Solo Recursos Materiales y Patrimonio agrega o cambia los formularios");
    }

    /** The PDF of {@code f}, read once. */
    public byte[] archivo(FormularioPdf f) throws SQLException {
        if (f.getArchivo() == null) f.setArchivo(repo.archivo(f.getId()));
        return f.getArchivo();
    }

    /** The fields of {@code f}, in the order they are read on its pages. */
    public List<Campo> campos(FormularioPdf f) throws Exception {
        return leerCampos(archivo(f));
    }

    /** The PDF as it was uploaded, to look at it. */
    public File original(FormularioPdf f) throws Exception {
        File out = tempFile("formulario_" + limpio(f.getNombre()) + "_original", ".pdf");
        Files.write(out.toPath(), archivo(f));
        return out;
    }

    // ── Reading the fields ─────────────────────────────────────────────────────

    /** The fields of a PDF, top to bottom on each page. Refuses, saying why, a PDF without
     *  fields, one with a password to open it and a dynamic (XFA) form. */
    public static List<Campo> leerCampos(byte[] pdf) throws ProductoService.ValidationException {
        try (PDDocument doc = abrir(pdf)) {
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            if (form == null || !form.getFieldTree().iterator().hasNext()) {
                if (form != null && form.xfaIsDynamic()) throw new ProductoService.ValidationException(XFA);
                throw new ProductoService.ValidationException("Este PDF no tiene campos para llenar. Sirven los formularios "
                    + "que se pueden escribir en el lector de PDF (los que tienen cuadros para escribir y casillas)");
            }
            if (form.xfaIsDynamic()) throw new ProductoService.ValidationException(XFA);
            Map<COSDictionary, double[]> lugar = lugares(doc);
            List<Object[]> leidos = new ArrayList<>();
            for (PDField f : form.getFieldTree()) {
                if (!(f instanceof PDTerminalField t)) continue;
                double[] donde = t.getWidgets().stream().map(w -> lugar.get(w.getCOSObject())).filter(Objects::nonNull).findFirst()
                    .orElse(new double[]{9999, 0, 0});
                leidos.add(new Object[]{new Campo(f.getFullyQualifiedName(), titulo(f), tipo(f), opciones(f), (int) donde[0] + 1), donde});
            }
            leidos.sort(Comparator.comparingDouble((Object[] o) -> ((double[]) o[1])[0])
                .thenComparingDouble(o -> -Math.round(((double[]) o[1])[1] / 4.0))
                .thenComparingDouble(o -> ((double[]) o[1])[2]));
            return leidos.stream().map(o -> (Campo) o[0]).toList();
        } catch (InvalidPasswordException e) {
            throw new ProductoService.ValidationException("Este PDF tiene contraseña para abrirlo: pide el formulario sin contraseña");
        } catch (IOException e) {
            throw new ProductoService.ValidationException("No se pudo leer el PDF: " + e.getMessage());
        }
    }

    private static final String XFA = "Este PDF es un formulario dinámico (XFA), de los que solo llena Adobe Reader: "
        + "SIBIM no puede llenarlo. Pide la versión del formulario con campos normales o guárdalo desde Adobe como PDF con campos";

    /** Where each widget is, by its dictionary (the field's widget and the page's annotation are
     *  two objects over the same one): {page index, top, left}. */
    private static Map<COSDictionary, double[]> lugares(PDDocument doc) throws IOException {
        Map<COSDictionary, double[]> out = new IdentityHashMap<>();
        int i = 0;
        for (PDPage pagina : doc.getPages()) {
            for (PDAnnotation a : pagina.getAnnotations())
                if (a instanceof PDAnnotationWidget && a.getRectangle() != null)
                    out.put(a.getCOSObject(), new double[]{i, a.getRectangle().getUpperRightY(), a.getRectangle().getLowerLeftX()});
            i++;
        }
        return out;
    }

    private static Tipo tipo(PDField f) {
        if (f instanceof PDCheckBox) return Tipo.CASILLA;
        if (f instanceof PDRadioButton) return Tipo.OPCION;
        if (f instanceof PDChoice) return Tipo.LISTA;
        if (f instanceof PDSignatureField) return Tipo.FIRMA;
        if (f instanceof PDPushButton) return Tipo.BOTON;
        return Tipo.TEXTO;
    }

    private static List<String> opciones(PDField f) {
        if (f instanceof PDCheckBox c) return List.of(c.getOnValue());
        if (f instanceof PDRadioButton r) return new ArrayList<>(r.getOnValues());
        if (f instanceof PDChoice c) return c.getOptionsDisplayValues();
        return List.of();
    }

    /** Its tooltip when it has one («Nombre del solicitante»); otherwise its name, readable:
     *  «topmostSubform[0].Page1[0].No_Serie[0]» → «No Serie». */
    static String titulo(PDField f) {
        String tu = f.getAlternateFieldName();
        if (tu != null && !tu.isBlank()) return tu.trim().replaceAll("\\s+", " ");
        return legible(f.getPartialName() != null ? f.getPartialName() : f.getFullyQualifiedName());
    }

    public static String legible(String nombre) {
        if (nombre == null) return "";
        String s = nombre.replaceAll("\\[\\d+]", "");
        int punto = s.lastIndexOf('.');
        if (punto >= 0 && punto < s.length() - 1) s = s.substring(punto + 1);
        s = s.replace('_', ' ').replace('-', ' ').replaceAll("([a-záéíóúñ])([A-ZÁÉÍÓÚÑ])", "$1 $2");
        return s.trim().replaceAll("\\s+", " ");
    }

    // ── What fills each field ──────────────────────────────────────────────────

    /** By the words of each field, which dato fills it; the ones it does not recognize stay
     *  empty. Patrimonio checks them before using the form. */
    public static Map<String, String> sugerir(List<Campo> campos) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Campo c : campos) out.put(c.nombre(), c.seLlena() ? Objects.requireNonNullElse(sugerencia(c), "") : "");
        return out;
    }

    /** The words of a field and the dato they mean, the more precise first. An empty dato: words
     *  of a person's form (CURP, código postal, apellidos…) that no dato of SIBIM fills. */
    private static final List<String[]> REGLAS = List.of(
        new String[]{"nacimiento|curp|codigo postal|\\bc ?p\\b|telefono|celular|correo|e ?mail|apellido|\\bsexo\\b|genero"
            + "|nacionalidad|colonia|\\bcalle\\b|numero (exterior|interior)|\\bpais\\b|porcentaje|participacion|seudonimo"
            + "|tramite|\\bedad\\b|estado civil|ocupacion|pasaporte|\\bine\\b|clave de elector", ""},
        new String[]{"^dia\\b|\\bdia de (la )?(solicitud|elaboracion|emision|presentacion|hoy|llenado)", "fecha_dia"},
        new String[]{"^mes\\b|\\bmes de (la )?(solicitud|elaboracion|emision|presentacion|hoy|llenado)", "fecha_mes"},
        new String[]{"^anio\\b|^ano\\b|\\ban(i)?o de (la )?(solicitud|elaboracion|emision|presentacion|hoy|llenado)", "fecha_anio"},
        new String[]{"tarjeta circulacion", "tarjeta_circulacion"},
        new String[]{"poliza|aseguradora", "poliza"},
        new String[]{"siacor", "clave_siacor"},
        new String[]{"armonizad|conac|cuenta contable|cog", "clave_armonizada"},
        new String[]{"folio fiscal|uuid", "folio_fiscal"},
        new String[]{"factura|cfdi", "numero_factura"},
        new String[]{"proveedor|vendedor", "proveedor"},
        new String[]{"fecha (de )?(adquisicion|compra|factura)|adquirido", "fecha_adquisicion"},
        new String[]{"valor (en )?libros|valor actual|depreciad", "valor_libros"},
        new String[]{"costo|valor|importe|precio|monto", "costo"},
        new String[]{"serie|serial|no ser|num ser|n s\\b", "numero_serie"},
        new String[]{"motor", "no_motor"},
        new String[]{"cilindr", "cilindraje"},
        new String[]{"marca", "marca"},
        new String[]{"modelo", "modelo"},
        new String[]{"color", "color"},
        new String[]{"tipo de vehiculo|tipo vehiculo|clase de vehiculo", "tipo_bien"},
        new String[]{"titular", "titular_area"},
        new String[]{"resguard|responsable|usuario del bien", "resguardante"},
        new String[]{"ubicacion|lugar donde", "ubicacion"},
        new String[]{"secretaria|dependencia", "dependencia"},
        new String[]{"\\barea\\b|departamento|unidad administrativa|adscripcion", "area"},
        new String[]{"estado fisico|estado del bien|condicion", "estado_fisico"},
        new String[]{"categoria|tipo de bien", "categoria"},
        new String[]{"inventario|codigo|no de bien|numero de bien|num inv|no inv", "codigo"},
        new String[]{"descripcion completa|caracteristicas|observaciones del bien", "descripcion"},
        new String[]{"descripcion|nombre del bien|bien mueble|articulo|concepto|\\bbien\\b", "nombre"},
        new String[]{"cantidad|piezas|unidades", "cantidad"},
        new String[]{"\\brfc\\b", "rfc"},
        new String[]{"domicilio", "domicilio"},
        new String[]{"ayuntamiento|ente publico|entidad", "ayuntamiento"},
        new String[]{"municipio", "municipio"},
        new String[]{"elabor", "elabora"},
        new String[]{"^fecha$|fecha (de )?(la )?(solicitud|elaboracion|emision|presentacion|hoy|llenado|captura)", "fecha_hoy"});

    /** By the field's name first and then by its tooltip: in real forms the tooltip is often of
     *  another field («CURP» says «Datos Generales»), while «Text3» says nothing and its tooltip does. */
    static String sugerencia(Campo c) {
        // A casilla or an opción is not guessed: «Marca» there is «márquelo», not the marca of the bien.
        if (c.tipo() == Tipo.CASILLA || c.tipo() == Tipo.OPCION || !c.seLlena()) return null;
        for (String texto : List.of(plano(legible(c.nombre())), plano(c.titulo())))
            for (String[] r : REGLAS)
                if (java.util.regex.Pattern.compile("(" + r[0] + ")").matcher(texto).find())
                    return r[1].isEmpty() ? null : r[1];
        return null;
    }

    /** «Número_de Serie» → «numero de serie»: lower case, no accents, words with one space. */
    public static String plano(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        return t.replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** What {@code regla} writes for {@code bien} (null: the bien of a form filled without one).
     *  Null when it writes nothing. */
    public String valor(String regla, Producto bien) {
        if (regla == null || regla.isBlank()) return null;
        String v;
        if (regla.startsWith(FormularioPdf.TEXTO_FIJO)) v = regla.substring(1);
        else {
            Dato d = dato(regla);
            v = d == null ? null : d.valor().apply(this, bien);
        }
        return v == null || v.isBlank() ? null : v.trim();
    }

    // ── Filling ────────────────────────────────────────────────────────────────

    /** {@code f} filled once per bien, all in one PDF; with no bienes, once with the datos of the
     *  municipio and the fecha. {@code editable}: its fields can still be corrected by hand;
     *  otherwise they are printed into the page. */
    public File llenar(FormularioPdf f, List<Producto> bienes, boolean editable) throws Exception {
        byte[] pdf = archivo(f);
        List<Producto> lista = bienes == null || bienes.isEmpty() ? Collections.singletonList(null) : bienes;
        File out = tempFile("formulario_" + limpio(f.getNombre()), ".pdf");
        List<PDDocument> abiertos = new ArrayList<>();
        try {
            PDDocument destino = llenarUno(pdf, f.getCampos(), lista.get(0), editable, lista.size() > 1 ? 1 : 0);
            abiertos.add(destino);
            PDFMergerUtility unir = new PDFMergerUtility();
            for (int i = 1; i < lista.size(); i++) {
                PDDocument copia = llenarUno(pdf, f.getCampos(), lista.get(i), editable, i + 1);
                abiertos.add(copia);
                unir.appendDocument(destino, copia);
            }
            destino.save(out);
        } finally {
            for (PDDocument d : abiertos) try { d.close(); } catch (IOException ignorado) { }
        }
        log.info("Formulario PDF «{}» llenado: {} copia(s), editable={}", f.getNombre(), lista.size(), editable);
        return out;
    }

    /** One copy. {@code copia} > 0 renames its fields («Serie» → «Serie_2») so the copies of one
     *  PDF don't share them: the same name is the same field, with the same value, in all. */
    PDDocument llenarUno(byte[] pdf, Map<String, String> reglas, Producto bien, boolean editable, int copia) throws IOException {
        PDDocument doc = abrir(pdf);
        try {
            if (doc.isEncrypted()) doc.setAllSecurityToBeRemoved(true);
            PDAcroForm form = doc.getDocumentCatalog().getAcroForm();
            if (form == null) return doc;
            if (form.hasXFA()) form.setXFA(null);   // a reader would show the XFA, not what SIBIM wrote
            for (PDField campo : form.getFieldTree()) {
                if (!(campo instanceof PDTerminalField)) continue;
                String v = valor(reglas.get(campo.getFullyQualifiedName()), bien);
                if (v != null) poner(form, campo, v);
            }
            if (!editable) {
                form.flatten();
            } else if (copia > 0) {
                for (PDField raiz : form.getFields())
                    raiz.setPartialName(raiz.getPartialName() + "_" + copia);
            }
            return doc;
        } catch (IOException | RuntimeException e) {
            doc.close();
            throw e;
        }
    }

    /** Writes {@code v} in {@code campo} as its kind takes it. A letter its font lacks goes
     *  without its accent; a field whose look can't be drawn gets the value and the reader draws it. */
    static void poner(PDAcroForm form, PDField campo, String v) throws IOException {
        try {
            if (campo instanceof PDTextField t) {
                String s = t.isMultiline() ? v : v.replaceAll("\\s*\\R\\s*", " ");
                if (t.getMaxLen() > 0 && s.length() > t.getMaxLen()) s = s.substring(0, t.getMaxLen());
                try {
                    t.setValue(s);
                } catch (IllegalArgumentException sinLetra) {
                    t.setValue(Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                        .replaceAll("[^\\x20-\\x7E\\n]", "?"));
                }
            } else if (campo instanceof PDCheckBox c) {
                if (verdadero(v)) c.check(); else c.unCheck();
            } else if (campo instanceof PDRadioButton r) {
                String opcion = igual(r.getOnValues(), v);
                if (opcion != null) r.setValue(opcion);
            } else if (campo instanceof PDChoice c) {
                String opcion = igual(c.getOptionsExportValues(), v);
                if (opcion == null) {
                    int i = indice(c.getOptionsDisplayValues(), v);
                    if (i >= 0 && i < c.getOptionsExportValues().size()) opcion = c.getOptionsExportValues().get(i);
                }
                if (opcion != null) c.setValue(opcion);
                else if (c instanceof PDComboBox combo && combo.isEdit()) combo.setValue(v);
            }
        } catch (IOException | RuntimeException e) {
            log.debug("Campo «{}» sin apariencia propia: {}", campo.getFullyQualifiedName(), e.getMessage());
            campo.getCOSObject().setString(COSName.V, v);
            form.setNeedAppearances(true);
        }
    }

    /** A casilla is marked by any value but «no», «0», «falso», «—». */
    static boolean verdadero(String v) {
        String p = plano(v);
        return !p.isEmpty() && !Set.of("no", "0", "false", "falso", "n").contains(p);
    }

    private static String igual(Collection<String> opciones, String v) {
        String p = plano(v);
        for (String o : opciones) if (plano(o).equals(p)) return o;
        return null;
    }

    private static int indice(List<String> opciones, String v) {
        String p = plano(v);
        for (int i = 0; i < opciones.size(); i++) if (plano(opciones.get(i)).equals(p)) return i;
        return -1;
    }

    private static PDDocument abrir(byte[] pdf) throws IOException {
        return Loader.loadPDF(pdf);
    }

    /** «Solicitud de placas.pdf» → «Solicitud de placas». */
    static String nombreDeArchivo(String archivo) {
        String n = archivo == null ? "Formulario" : archivo.replaceAll("(?i)\\.pdf$", "").replace('_', ' ').trim();
        return n.isEmpty() ? "Formulario" : n.replaceAll("\\s+", " ");
    }

    private static String limpio(String s) {
        String t = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
            .replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return t.isEmpty() ? "formulario" : t.length() > 40 ? t.substring(0, 40) : t;
    }
}
