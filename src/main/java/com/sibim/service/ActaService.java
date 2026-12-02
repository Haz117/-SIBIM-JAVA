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
import com.sibim.model.ActaEntregaRecepcion;
import com.sibim.model.ActaItem;
import com.sibim.model.Producto;
import com.sibim.repository.ActaRepository;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.repository.ProductoRepository;
import com.sibim.util.FormatUtils;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class ActaService {

    private final ActaRepository actaRepo;
    private final ProductoRepository productoRepo;
    private final ConfiguracionRepository cfgRepo;
    private final ReporteService reporteService = new ReporteService();

    public ActaService() { this(new ActaRepository(), new ProductoRepository(), new ConfiguracionRepository()); }
    ActaService(ActaRepository actaRepo, ProductoRepository productoRepo, ConfiguracionRepository cfgRepo) {
        this.actaRepo = actaRepo;
        this.productoRepo = productoRepo;
        this.cfgRepo = cfgRepo;
    }

    private static final DeviceRgb COLOR_HEADER  = new DeviceRgb(162, 35, 45);   // guinda Pantone 1805 C
    private static final DeviceRgb COLOR_SUBHEAD = new DeviceRgb(252, 240, 241); // guinda claro tint
    private static final DeviceRgb COLOR_AREA_BG = new DeviceRgb(252, 240, 241);
    private static final DeviceRgb COLOR_MUTED   = new DeviceRgb(100, 116, 139);
    private static final DateTimeFormatter FMT   = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    static final String SOLO_ADMIN = "Solo Patrimonio (administrador) genera actas de entrega-recepción.";

    public List<ActaEntregaRecepcion> getAll() throws SQLException { return actaRepo.findAll(); }

    public ActaEntregaRecepcion generar(String adminSaliente, String cargoSaliente,
                                       String adminEntrante, String cargoEntrante,
                                       LocalDate fechaEntrega, String observaciones) throws Exception {
        // The Actas screen is Patrimonio's; the rule is enforced here, not only
        // by hiding the screen from the áreas.
        com.sibim.session.Permisos.exigirGestionDeDocumentos(SOLO_ADMIN);
        validar(adminSaliente, adminEntrante, fechaEntrega);
        List<Producto> inventario = productoRepo.findAll();
        ActaEntregaRecepcion acta = nueva(ActaEntregaRecepcion.MUNICIPIO, null, adminSaliente, cargoSaliente,
            adminEntrante, cargoEntrante, null, fechaEntrega, observaciones, inventario);
        return actaRepo.save(acta);
    }

    /** What was done with an acta of a person: the acta, the resguardos made for who receives
     *  and how many bienes without a resguardo went to them too. */
    public record Entrega(ActaEntregaRecepcion acta, List<com.sibim.model.Resguardo> resguardos, int sinResguardo) {}

    /**
     * Somebody leaves (renuncia, cambio de adscripción…) and hands over what they have (2-dic-2026,
     * after the asesor técnico of Presidencia): the acta keeps their bienes as they were, and — when
     * {@code pasarResguardos} — their resguardos go to who receives in the same step, one per área
     * («Pasar a otra persona»), and what was in their name without a resguardo too. With {@code
     * temporal}, who receives keeps them as encargado until whoever takes the post arrives.
     */
    public Entrega entregaDePersona(String saliente, String cargoSaliente, String entrante, String cargoEntrante,
                                    String motivo, LocalDate fecha, String observaciones,
                                    boolean pasarResguardos, boolean temporal) throws Exception {
        com.sibim.session.Permisos.exigirGestionDeDocumentos(SOLO_ADMIN);
        validar(saliente, entrante, fecha);
        if (ResguardoService.mismaPersona(saliente, entrante))
            throw new IllegalArgumentException("Quien entrega y quien recibe son la misma persona");
        String por = motivo == null || motivo.isBlank() ? "Entrega-recepción" : motivo.trim();
        List<Producto> suyos = productoRepo.findAll().stream()
            .filter(p -> ResguardoService.mismaPersona(p.getResguardante(), saliente)).toList();
        if (suyos.isEmpty()) throw new IllegalArgumentException(saliente.trim() + " no tiene bienes a su nombre");
        List<String> areas = suyos.stream().map(Producto::getArea).filter(java.util.Objects::nonNull).distinct().sorted().toList();
        ActaEntregaRecepcion acta = nueva(ActaEntregaRecepcion.PERSONA, String.join(", ", areas), saliente, cargoSaliente,
            entrante, cargoEntrante, por, fecha, observaciones, suyos);

        List<com.sibim.model.Resguardo> nuevos = new java.util.ArrayList<>();
        int sueltos = 0;
        if (pasarResguardos) {
            ResguardoService rs = new ResguardoService();
            java.util.Map<String, List<com.sibim.model.Resguardo>> porArea = new java.util.LinkedHashMap<>();
            for (com.sibim.model.Resguardo r : rs.getAll())
                if (r.isActivo() && ResguardoService.mismaPersona(r.getResguardanteNombre(), saliente))
                    porArea.computeIfAbsent(java.util.Objects.requireNonNullElse(r.getResguardanteArea(), ""), k -> new java.util.ArrayList<>()).add(r);
            // As encargado the cargo of the resguardo says so («ENCARGADO (…)»); otherwise theirs.
            for (List<com.sibim.model.Resguardo> grupo : porArea.values())
                nuevos.add(rs.pasarAOtraPersona(grupo, entrante, temporal ? null : cargoEntrante, por, temporal));
            java.util.Set<String> enResguardo = new java.util.HashSet<>();
            for (ActaItem it : acta.getItems()) if (it.getResguardo() != null) enResguardo.add(it.getProductoId());
            List<CambioDePersona.Pedido> pedidos = suyos.stream().filter(p -> !enResguardo.contains(p.getId()))
                .map(p -> new CambioDePersona.Pedido(p, entrante.trim())).toList();
            if (!pedidos.isEmpty()) {
                new CambioDePersona().cambiar(pedidos, por, temporal);
                sueltos = pedidos.size();
            }
        }
        return new Entrega(actaRepo.save(acta), nuevos, sueltos);
    }

    /** The titular of an área changes: the acta keeps its bienes as they were; with {@code
     *  cambiarTitular}, the titular of the área in Configuración becomes who receives. */
    public ActaEntregaRecepcion entregaDeArea(String area, String saliente, String cargoSaliente, String entrante,
                                              String cargoEntrante, String motivo, LocalDate fecha, String observaciones,
                                              boolean cambiarTitular) throws Exception {
        com.sibim.session.Permisos.exigirGestionDeDocumentos(SOLO_ADMIN);
        validar(saliente, entrante, fecha);
        if (area == null || area.isBlank()) throw new IllegalArgumentException("Elige el área que se entrega");
        List<Producto> deArea = productoRepo.findAll().stream().filter(p -> area.equals(p.getArea())).toList();
        if (deArea.isEmpty()) throw new IllegalArgumentException(area + " no tiene bienes");
        ActaEntregaRecepcion acta = nueva(ActaEntregaRecepcion.AREA, area, saliente, cargoSaliente, entrante, cargoEntrante,
            motivo == null || motivo.isBlank() ? "Cambio de titular" : motivo.trim(), fecha, observaciones, deArea);
        ActaEntregaRecepcion guardada = actaRepo.save(acta);
        if (cambiarTitular) TitularesArea.guardar(cfgRepo, area, entrante.trim());
        return guardada;
    }

    private static void validar(String saliente, String entrante, LocalDate fecha) {
        if (saliente == null || saliente.isBlank())
            throw new IllegalArgumentException("Escribe quién entrega (el funcionario saliente)");
        if (entrante == null || entrante.isBlank())
            throw new IllegalArgumentException("Escribe quién recibe (el funcionario entrante)");
        if (fecha == null)
            throw new IllegalArgumentException("La fecha de entrega es obligatoria");
    }

    /** An acta with its bienes as they are now, by área and número, each with the folio of its resguardo. */
    private static ActaEntregaRecepcion nueva(String alcance, String area, String saliente, String cargoSaliente,
                                              String entrante, String cargoEntrante, String motivo, LocalDate fecha,
                                              String observaciones, List<Producto> bienes) {
        // The folio of each one's resguardo is a help, not a must: without it the acta still goes.
        java.util.Map<String, String> folios;
        try {
            folios = new com.sibim.repository.ResguardoRepository().foliosActivos(bienes.stream().map(Producto::getId).toList());
        } catch (Exception sinFolios) {
            folios = java.util.Map.of();
        }
        List<Producto> orden = bienes.stream().sorted(java.util.Comparator
            .comparing((Producto p) -> java.util.Objects.requireNonNullElse(p.getArea(), ""))
            .thenComparing(p -> java.util.Objects.requireNonNullElse(p.getCodigo(), ""), ReporteService.POR_CODIGO)).toList();
        ActaEntregaRecepcion acta = new ActaEntregaRecepcion();
        acta.setAlcance(alcance);
        acta.setArea(area);
        acta.setMotivo(motivo);
        acta.setAdminSaliente(com.sibim.util.NombrePersona.sinTitulos(saliente.trim()));
        acta.setCargoSaliente(cargoSaliente != null && !cargoSaliente.isBlank() ? cargoSaliente.trim() : null);
        acta.setAdminEntrante(com.sibim.util.NombrePersona.sinTitulos(entrante.trim()));
        acta.setCargoEntrante(cargoEntrante != null && !cargoEntrante.isBlank() ? cargoEntrante.trim() : null);
        acta.setFechaEntrega(fecha);
        acta.setObservaciones(observaciones != null && !observaciones.isBlank() ? observaciones.trim() : null);
        List<ActaItem> items = new java.util.ArrayList<>();
        for (Producto p : orden) items.add(ActaItem.de(p, folios.get(p.getId())));
        acta.setItems(items);
        acta.setTotalBienes(items.size());
        acta.setValorTotal(items.stream().map(ActaItem::getValor).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        return acta;
    }

    /** The acta with what was handed over that day; one made before V38 kept no list, and prints the
     *  inventory of today saying so. */
    public File exportarPdf(ActaEntregaRecepcion acta) throws Exception {
        List<ActaItem> items = !acta.getItems().isEmpty() ? acta.getItems()
            : acta.getId() != null ? actaRepo.findItems(acta.getId()) : List.of();
        boolean deHoy = items.isEmpty();
        if (deHoy) {
            java.util.Map<String, String> folios = java.util.Map.of();
            List<Producto> hoy = productoRepo.findAll();
            items = hoy.stream().map(p -> ActaItem.de(p, folios.get(p.getId()))).toList();
        }
        return generarPdf(acta, items, deHoy);
    }

    private String orgName() {
        String org = cfgRepo.get("nombre_ayuntamiento", "");
        String mun = cfgRepo.get("municipio", "");
        if (org.isBlank()) return "H. Ayuntamiento Municipal";
        return mun.isBlank() ? org : org + " · " + mun;
    }

    /** In the look of the resguardo (2-dic-2026): who hands over and who receives, what it is about,
     *  the summary by área when there are several, every bien with its resguardo, and the firmas. */
    private File generarPdf(ActaEntregaRecepcion a, List<ActaItem> items, boolean deHoy) throws IOException {
        File file = File.createTempFile("sibim_acta_", ".pdf");
        file.deleteOnExit();
        boolean valores = com.sibim.session.Permisos.veValores();
        List<String> areas = items.stream().map(i -> java.util.Objects.requireNonNullElse(i.getArea(), "Sin área")).distinct().toList();
        String subtitulo = switch (a.getAlcance()) {
            case ActaEntregaRecepcion.PERSONA -> "BIENES A CARGO DE " + a.getAdminSaliente().toUpperCase();
            case ActaEntregaRecepcion.AREA -> java.util.Objects.requireNonNullElse(a.getArea(), "").toUpperCase();
            default -> "INVENTARIO PATRIMONIAL";
        };
        BigDecimal total = items.stream().map(ActaItem::getValor).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        try (DocumentoPdf d = new DocumentoPdf(file, orgName())) {
            d.encabezado(reporteService.loadHeaderLogo(), "ACTA DE ENTREGA-RECEPCIÓN", subtitulo, DocumentoPdf.GUINDA);
            d.folio(a.getNumero() != null ? a.getNumero() : "AER", a.getFechaEntrega(), null, null);
            d.datos(new String[]{"Entrega:", a.getAdminSaliente()},
                new String[]{"Cargo:", a.getCargoSaliente()},
                new String[]{"Recibe:", a.getAdminEntrante()},
                new String[]{"Cargo:", a.getCargoEntrante()},
                new String[]{areas.size() == 1 ? "Área:" : "Áreas:", areas.size() <= 3 ? String.join(", ", areas) : areas.size() + " áreas"},
                new String[]{"Motivo:", a.getMotivo()},
                new String[]{"Bienes:", FormatUtils.plural(items.size(), "bien", "bienes")},
                new String[]{"Valor total:", valores ? FormatUtils.formatCurrency(total) : null});
            String municipio = cfgRepo.get("municipio", "");
            String fecha = (a.getFechaEntrega() != null ? a.getFechaEntrega() : LocalDate.now())
                .format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", java.util.Locale.forLanguageTag("es-MX")));
            boolean persona = ActaEntregaRecepcion.PERSONA.equals(a.getAlcance());
            d.nota((municipio.isBlank() ? "El " : "En " + municipio + ", el ") + fecha + ", " + a.getAdminSaliente()
                + (a.getCargoSaliente() != null ? ", " + a.getCargoSaliente() + "," : "") + " entrega a " + a.getAdminEntrante()
                + (a.getCargoEntrante() != null ? ", " + a.getCargoEntrante() + "," : "") + " " + (items.size() == 1 ? "el bien mueble que se relaciona" : "los "
                + items.size() + " bienes muebles que se relacionan") + (persona ? (items.size() == 1 ? ", que tenía a su cargo" : ", que tenía a su cargo") : "")
                + ". Quien recibe " + (items.size() == 1 ? "lo revisa y queda a cargo de su" : "los revisa y queda a cargo de su")
                + " uso, custodia y conservación desde esta fecha. Cada bien conserva su número de inventario.");
            if (deHoy)
                d.aviso("Esta acta se hizo antes de que SIBIM guardara lo que se entregó: el detalle es el inventario del "
                    + LocalDate.now().format(FMT) + ", el día en que se imprime.");
            if (areas.size() > 1) {
                d.titulo("RESUMEN POR ÁREA");
                Table r = d.tabla(valores ? new String[]{"Área", "Bienes", "Valor"} : new String[]{"Área", "Bienes"},
                    valores ? new float[]{4f, 1f, 1.4f} : new float[]{4f, 1f});
                int k = 0;
                for (String area : areas) {
                    List<ActaItem> de = items.stream().filter(i -> area.equals(java.util.Objects.requireNonNullElse(i.getArea(), "Sin área"))).toList();
                    boolean alt = k++ % 2 == 1;
                    r.addCell(d.celda(area, alt));
                    r.addCell(d.celda(String.valueOf(de.size()), alt));
                    if (valores) r.addCell(d.celda(FormatUtils.formatCurrency(de.stream().map(ActaItem::getValor)
                        .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)), alt));
                }
                d.doc.add(r);
            }
            d.titulo(items.size() == 1 ? "BIEN QUE SE ENTREGA" : "BIENES QUE SE ENTREGAN");
            boolean conArea = areas.size() > 1;
            List<String> enc = new java.util.ArrayList<>(List.of("#", "Número", "Descripción", "Serie"));
            List<Float> anchos = new java.util.ArrayList<>(List.of(0.45f, 1.1f, 3.0f, 1.2f));
            if (conArea) { enc.add("Área"); anchos.add(1.8f); }
            enc.add("Resguardo"); anchos.add(1.75f);
            if (valores) { enc.add("Valor"); anchos.add(1.1f); }
            float[] w = new float[anchos.size()];
            for (int i = 0; i < w.length; i++) w[i] = anchos.get(i);
            Table t = d.tabla(enc.toArray(new String[0]), w);
            int i = 0;
            for (ActaItem it : items) {
                boolean alt = i % 2 == 1;
                t.addCell(d.celda(String.valueOf(++i), alt));
                t.addCell(d.celda(orDash(it.getCodigo()), alt));
                t.addCell(d.celda(it.getNombre(), alt));
                t.addCell(d.celda(orDash(it.getNumeroSerie()), alt));
                if (conArea) t.addCell(d.celda(orDash(it.getArea()), alt));
                t.addCell(d.celda(orDash(it.getResguardo()), alt));
                if (valores) t.addCell(d.celda(it.getValor() != null && it.getValor().signum() > 0
                    ? FormatUtils.formatCurrency(it.getValor()) : "—", alt));
            }
            d.doc.add(t);
            if (a.getObservaciones() != null && !a.getObservaciones().isBlank())
                d.nota("Observaciones: " + a.getObservaciones());
            d.firmas(new String[]{"ENTREGA", a.getAdminSaliente(), a.getCargoSaliente()},
                new String[]{"RECIBE", a.getAdminEntrante(), a.getCargoEntrante()});
            String titular = persona && areas.size() == 1 ? TitularesArea.todos(cfgRepo).getOrDefault(areas.get(0), "") : null;
            // When who leaves is the titular himself, the área signs by whoever is in charge now.
            if (titular != null && ResguardoService.mismaPersona(titular, a.getAdminSaliente())) titular = null;
            d.firmas(persona ? new String[]{"TITULAR DEL ÁREA", titular, areas.size() == 1 ? areas.get(0) : ""}
                    : new String[]{"TESTIGO", null, ""},
                new String[]{"VO.BO.", reporteService.firmaElabora(), "Recursos Materiales y Patrimonio"});
            if (persona) d.firmas(new String[]{"TESTIGO", null, ""}, new String[]{"TESTIGO", null, ""});
            d.pie();
        }
        return file;
    }

    private String orDash(String v) { return (v != null && !v.isBlank()) ? v : "—"; }
}
