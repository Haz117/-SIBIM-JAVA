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
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.layout.element.Image;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ConfiguracionRepository;
import com.sibim.repository.ResguardoRepository;
import com.sibim.util.QrUtils;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class ResguardoService {

    private final ResguardoRepository repo;
    private final ConfiguracionRepository configRepo;
    private final AuditLogRepository auditRepo;
    private final ReporteService reporteService = new ReporteService();

    public ResguardoService() { this(new ResguardoRepository(), new ConfiguracionRepository(), new AuditLogRepository()); }
    ResguardoService(ResguardoRepository repo, ConfiguracionRepository configRepo, AuditLogRepository auditRepo) {
        this.repo = repo;
        this.configRepo = configRepo;
        this.auditRepo = auditRepo;
    }

    private static final DeviceRgb COLOR_HEADER  = new DeviceRgb(162, 35, 45);  // guinda Pantone 1805 C
    private static final DeviceRgb COLOR_SUBHEAD = new DeviceRgb(241, 245, 249);
    private static final DeviceRgb COLOR_MUTED   = new DeviceRgb(100, 116, 139);
    private static final DateTimeFormatter FMT   = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public List<Resguardo> getAll() throws SQLException { return repo.findAll(); }

    public int countActivos() throws SQLException { return repo.countActivos(); }

    public Resguardo findById(String id) throws SQLException { return repo.findById(id); }

    private static String nombreDe(ResguardoItem it) {
        return it.getProductoCodigo() != null ? it.getProductoCodigo()
            : it.getProductoNombre() != null ? "\"" + it.getProductoNombre() + "\"" : "seleccionado";
    }

    public Resguardo crear(String resguardanteNombre, String resguardanteCargo,
                           String resguardanteArea, List<ResguardoItem> items,
                           String observaciones) throws SQLException {
        if (!com.sibim.session.Permisos.creaResguardos()) throw new SecurityException(SIN_PERMISO);
        exigirBienesPropios(resguardanteArea, items);
        if (resguardanteNombre == null || resguardanteNombre.isBlank())
            throw new IllegalArgumentException("El nombre del resguardante es obligatorio");
        if (items == null || items.isEmpty())
            throw new IllegalArgumentException("Debe agregar al menos un bien al resguardo");
        // A signed resguardo says who holds the bien; two at once would contradict each other.
        java.util.Set<String> vistos = new java.util.LinkedHashSet<>();
        for (ResguardoItem it : items) {
            String pid = it.getProductoId();
            if (pid == null) continue;
            if (!vistos.add(pid))
                throw new IllegalArgumentException("El bien " + nombreDe(it) + " está repetido en el resguardo");
        }
        // One query for every bien (asking one by one took ~85 ms each).
        java.util.Map<String, String> vigentes = repo.foliosActivos(vistos);
        for (ResguardoItem it : items) {
            String folio = it.getProductoId() != null && vigentes != null ? vigentes.get(it.getProductoId()) : null;
            if (folio != null)
                throw new IllegalArgumentException("El bien " + nombreDe(it) + " ya está en el resguardo vigente "
                    + folio + "; quítalo primero de ese resguardo para reasignarlo");
        }
        Resguardo r = new Resguardo();
        r.setResguardanteNombre(com.sibim.util.NombrePersona.sinTitulos(resguardanteNombre.trim()));
        r.setResguardanteCargo(resguardanteCargo != null ? resguardanteCargo.trim() : null);
        r.setResguardanteArea(resguardanteArea != null ? resguardanteArea.trim() : null);
        r.setObservaciones(observaciones != null ? observaciones.trim() : null);
        r.setItems(items);
        Resguardo saved = repo.save(r);
        ProductosEnMemoria.invalidar();   // products.resguardante follows the resguardo
        actualizarFichas(items);
        auditRepo.log("resguardo", saved.getId(), saved.getResguardanteNombre(), "crear",
            "Resguardo " + saved.getNumero() + " · " + items.size()
                + (items.size() == 1 ? " bien" : " bienes")
                + (resguardanteArea != null && !resguardanteArea.isBlank() ? " · Área: " + resguardanteArea.trim() : ""));
        return saved;
    }

    static final String SIN_PERMISO = "Solo Patrimonio (administrador) asigna resguardos.";
    static final String FUERA_DE_AREA = "Solo puedes asignar resguardos de los bienes de tus áreas, a personas de tus áreas.";

    /** Patrimonio assigns any bien; a secretaría or dirección only its own, to its own people. */
    private void exigirBienesPropios(String resguardanteArea, List<ResguardoItem> items) throws SQLException {
        if (com.sibim.session.SessionManager.isAdmin() || items == null) return;
        if (resguardanteArea != null && !resguardanteArea.isBlank()
                && !com.sibim.session.Permisos.esAreaPropia(resguardanteArea))
            throw new SecurityException(FUERA_DE_AREA);
        // The área's own bienes, from the list the dialog just loaded (kept in memory),
        // instead of one query per bien; a bien of another área isn't in it.
        java.util.Map<String, String> areaDe = new java.util.HashMap<>();
        for (com.sibim.model.Producto p : new ProductoService().getAll()) areaDe.put(p.getId(), p.getArea());
        for (ResguardoItem it : items) {
            if (it.getProductoId() == null) continue;
            if (!com.sibim.session.Permisos.esAreaPropia(areaDe.get(it.getProductoId()))) throw new SecurityException(FUERA_DE_AREA);
        }
    }

    /** Cancelling frees the bien for someone else: only Patrimonio does it. */
    static final String SOLO_ADMIN = "Solo el administrador (Patrimonio) cancela los resguardos.";

    private static void soloAdministrador() {
        com.sibim.session.Permisos.exigirGestionDeDocumentos(SOLO_ADMIN);
    }

    public void cancelar(String id) throws SQLException {
        soloAdministrador();
        Resguardo r = repo.findById(id);
        repo.cancelar(id);
        ProductosEnMemoria.invalidar();
        if (r != null) {
            actualizarFichas(r.getItems());
            auditRepo.log("resguardo", id, r.getResguardanteNombre(), "cancelar",
                "Resguardo " + r.getNumero() + " cancelado");
        }
    }

    /** Takes one bien out of an active resguardo (Patrimonio only) so it can be
     *  dado de baja or transferred while the rest stays covered. The resguardo
     *  records what was taken out, when and why, since the signed paper still
     *  lists it; one left without bienes is cancelled.
     *  @return true if the resguardo was cancelled because nothing was left */
    public boolean quitarBien(Resguardo r, ResguardoItem item, String motivo) throws SQLException {
        soloAdministrador();
        if (motivo == null || motivo.isBlank())
            throw new IllegalArgumentException("Escribe por qué se quita el bien del resguardo");
        if (item.getProductoId() == null)
            throw new IllegalArgumentException("Ese renglón ya no corresponde a un bien del inventario");
        String nota = notaAlQuitar(item, motivo);
        boolean cancelado = repo.quitarBien(r.getId(), item.getProductoId(), nota);
        actualizarFichas(List.of(item));
        anotarQuitado(r, nota, cancelado);
        return cancelado;
    }

    /** «10/12/2026: se quitó TES/12 SILLA (motivo).»: what {@link #quitarBien} adds to the resguardo. */
    static String notaAlQuitar(ResguardoItem item, String motivo) {
        return LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            + ": se quitó " + nombreDe(item)
            + (item.getProductoCodigo() != null && item.getProductoNombre() != null ? " " + item.getProductoNombre() : "")
            + " (" + motivo.trim() + ").";
    }

    /** After a bien left {@code r} with {@code nota}: the inventory read again and the Auditoría. */
    void anotarQuitado(Resguardo r, String nota, boolean cancelado) {
        ProductosEnMemoria.invalidar();   // products.resguardante follows the resguardo
        auditRepo.log("resguardo", r.getId(), r.getResguardanteNombre(), cancelado ? "cancelar" : "actualizar",
            "Resguardo " + r.getNumero() + ": " + nota.substring(nota.indexOf(':') + 2)
                + (cancelado ? " Era su último bien: el resguardo quedó cancelado." : ""));
    }

    /** Puts back a bien {@link #quitarBien} took out, when its transfer is undone.
     *  @param reactivar taking it out had left the resguardo empty and cancelled */
    public void regresarBien(Resguardo r, ResguardoItem item, String motivo, boolean reactivar) throws SQLException {
        soloAdministrador();
        String nota = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            + ": regresó " + nombreDe(item)
            + (item.getProductoCodigo() != null && item.getProductoNombre() != null ? " " + item.getProductoNombre() : "")
            + " (" + motivo.trim() + ").";
        repo.regresarBien(r.getId(), item, nota, reactivar);
        ProductosEnMemoria.invalidar();   // products.resguardante follows the resguardo
        actualizarFichas(List.of(item));
        auditRepo.log("resguardo", r.getId(), r.getResguardanteNombre(), reactivar ? "reactivar" : "actualizar",
            "Resguardo " + r.getNumero() + ": " + nota.substring(nota.indexOf(':') + 2)
                + (reactivar ? " El resguardo vuelve a estar vigente." : ""));
    }

    /** Adds a bien to a resguardo in force, as when it reaches someone who already holds
     *  one in that área: one resguardo per person instead of one per transfer (one person
     *  got 7 resguardos of one bien each by 2-nov-2026). The resguardo records what was
     *  added and why; its PDF has to be printed and signed again. */
    public void agregarBien(Resguardo r, ResguardoItem item, String motivo) throws SQLException {
        soloAdministrador();
        if (item.getProductoId() == null)
            throw new IllegalArgumentException("Ese renglón no corresponde a un bien del inventario");
        String nota = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
            + ": se agregó " + nombreDe(item)
            + (item.getProductoCodigo() != null && item.getProductoNombre() != null ? " " + item.getProductoNombre() : "")
            + " (" + motivo.trim() + ").";
        repo.regresarBien(r.getId(), item, nota, false);
        ProductosEnMemoria.invalidar();   // products.resguardante follows the resguardo
        actualizarFichas(List.of(item));
        auditRepo.log("resguardo", r.getId(), r.getResguardanteNombre(), "actualizar",
            "Resguardo " + r.getNumero() + ": " + nota.substring(nota.indexOf(':') + 2));
    }

    /** One resguardo instead of several of the same person in the same área (one
     *  person had 15 by 3-nov-2026, most of one bien each, from transfers made one at a
     *  time). The old ones are cancelled — they keep their bienes listed, as they were
     *  signed — and a new one holds all their bienes; its PDF is the one to sign.
     *  The name and cargo are those of the newest. */
    public Resguardo juntar(List<Resguardo> suyos) throws SQLException {
        soloAdministrador();
        if (suyos == null || suyos.size() < 2)
            throw new IllegalArgumentException("Elige al menos dos resguardos para juntarlos");
        Resguardo uno = suyos.get(0);
        String clave = clavePersona(java.util.Objects.requireNonNullElse(uno.getResguardanteNombre(), ""));
        for (Resguardo r : suyos) {
            if (!r.isActivo())
                throw new IllegalArgumentException("El resguardo " + r.getNumero() + " ya no está vigente");
            if (r.getResguardanteNombre() == null || !clavePersona(r.getResguardanteNombre()).equals(clave)
                    || !java.util.Objects.equals(r.getResguardanteArea(), uno.getResguardanteArea()))
                throw new IllegalArgumentException("Solo se juntan resguardos de la misma persona en la misma área");
        }
        List<Resguardo> enOrden = new java.util.ArrayList<>(suyos);
        enOrden.sort(java.util.Comparator.comparing(Resguardo::getCreadoEn,
            java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())));
        Resguardo nuevoMas = enOrden.get(enOrden.size() - 1);
        List<ResguardoItem> items = renglonesDe(enOrden);
        if (items.isEmpty()) throw new IllegalArgumentException("Esos resguardos no tienen bienes que juntar");
        String folios = enOrden.stream().map(Resguardo::getNumero).collect(java.util.stream.Collectors.joining(", "));
        String hoy = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String cargo = enOrden.stream().map(Resguardo::getResguardanteCargo)
            .filter(c -> c != null && !c.isBlank()).reduce((a, b) -> b).orElse(null);
        Resguardo nuevo = new Resguardo();
        nuevo.setResguardanteNombre(com.sibim.util.NombrePersona.sinTitulos(nuevoMas.getResguardanteNombre().trim()));
        nuevo.setResguardanteCargo(cargo != null ? cargo.trim() : null);
        nuevo.setResguardanteArea(uno.getResguardanteArea());
        nuevo.setObservaciones("Junta los resguardos " + folios + " de la misma persona (" + hoy + ").");
        nuevo.setItems(items);
        Resguardo saved = repo.juntar(nuevo, enOrden.stream().map(Resguardo::getId).toList(),
            hoy + ": se juntó en el resguardo {folio} con los demás de esta persona.");
        ProductosEnMemoria.invalidar();
        actualizarFichas(items);
        for (Resguardo r : enOrden)
            auditRepo.log("resguardo", r.getId(), r.getResguardanteNombre(), "cancelar",
                "Resguardo " + r.getNumero() + " cancelado: se juntó en " + saved.getNumero());
        auditRepo.log("resguardo", saved.getId(), saved.getResguardanteNombre(), "crear",
            "Resguardo " + saved.getNumero() + " · " + items.size() + (items.size() == 1 ? " bien" : " bienes")
                + (saved.getResguardanteArea() != null ? " · Área: " + saved.getResguardanteArea() : "")
                + " · junta " + folios);
        return saved;
    }

    /** Fresh renglones (no id: the old ones stay with their signed paper) for every
     *  bien of {@code enOrden}, each bien once, in that order. */
    private List<ResguardoItem> renglonesDe(List<Resguardo> enOrden) throws SQLException {
        List<ResguardoItem> items = new java.util.ArrayList<>();
        java.util.Set<String> vistos = new java.util.HashSet<>();
        for (Resguardo r : enOrden) {
            Resguardo completo = r.getItems() != null ? r : repo.findById(r.getId());
            if (completo == null || completo.getItems() == null) continue;
            for (ResguardoItem it : completo.getItems()) {
                if (it.getProductoId() == null || !vistos.add(it.getProductoId())) continue;
                ResguardoItem copia = new ResguardoItem();
                copia.setProductoId(it.getProductoId());
                copia.setProductoNombre(it.getProductoNombre());
                copia.setProductoCodigo(it.getProductoCodigo());
                copia.setArea(it.getArea());
                copia.setCantidad(it.getCantidad());
                copia.setDescripcion(it.getDescripcion());
                copia.setNumeroSerie(it.getNumeroSerie());
                copia.setValorUnitario(it.getValorUnitario());
                // A bien held only until somebody arrives stays so in the new paper.
                copia.setTemporalDe(it.getTemporalDe());
                copia.setTemporalDesde(it.getTemporalDesde());
                items.add(copia);
            }
        }
        return items;
    }

    /**
     * Somebody leaves (dado de baja, renuncia, otro puesto) and their bienes stay in
     * the área with somebody else (7-nov-2026). Their resguardos in force there are
     * cancelled — as they were signed, with a note saying to whom and in which folio
     * the bienes went — and one new resguardo for the new person holds them, to sign.
     * If the new person already has resguardos in force in that área, theirs go into
     * the new one too: one document per person and área, as Juntar leaves it.
     *
     * @param suyos   the resguardos of the person who leaves: same person, same área, in force
     * @param cargo   of whoever receives; blank takes the one of their own resguardo there
     * @param motivo  why ("Se dio de baja"), written on the cancelled ones and the new one
     * @return the new resguardo
     */
    public Resguardo pasarAOtraPersona(List<Resguardo> suyos, String nuevoNombre, String cargo, String motivo)
            throws SQLException {
        return pasarAOtraPersona(suyos, nuevoNombre, cargo, motivo, false);
    }

    /** «Whose it was · cargo»: what a temporal renglón says it waits for. */
    public static String temporalDe(Resguardo deQuien) {
        String nombre = deQuien.getResguardanteNombre() == null ? "" : deQuien.getResguardanteNombre().trim();
        String cargo = deQuien.getResguardanteCargo();
        return cargo != null && !cargo.isBlank() ? nombre + " · " + cargo.trim() : nombre;
    }

    /** @param temporal the bienes are held only until whoever takes the post of the one who
     *                  leaves arrives (2-dic-2026): they go marked «Temporal» in the new resguardo,
     *                  and Por hacer reminds to pass them on */
    public Resguardo pasarAOtraPersona(List<Resguardo> suyos, String nuevoNombre, String cargo, String motivo,
                                       boolean temporal) throws SQLException {
        soloAdministrador();
        if (suyos == null || suyos.isEmpty())
            throw new IllegalArgumentException("Elige el resguardo de la persona que entrega los bienes");
        if (nuevoNombre == null || nuevoNombre.isBlank())
            throw new IllegalArgumentException("Elige a la persona que recibe los bienes");
        if (motivo == null || motivo.isBlank())
            throw new IllegalArgumentException("Escribe el motivo del cambio (por ejemplo, se dio de baja)");
        Resguardo uno = suyos.get(0);
        String area = uno.getResguardanteArea();
        for (Resguardo r : suyos) {
            if (!r.isActivo())
                throw new IllegalArgumentException("El resguardo " + r.getNumero() + " ya no está vigente");
            if (!mismaPersona(r.getResguardanteNombre(), uno.getResguardanteNombre())
                    || !java.util.Objects.equals(r.getResguardanteArea(), area))
                throw new IllegalArgumentException("Solo se pasan juntos resguardos de la misma persona en la misma área");
        }
        String nombre = com.sibim.util.NombrePersona.sinTitulos(nuevoNombre.trim().replaceAll("\\s+", " "));
        if (mismaPersona(nombre, uno.getResguardanteNombre()))
            throw new IllegalArgumentException("Es la misma persona: elige a quien recibe los bienes");

        java.util.Set<String> ids = new java.util.HashSet<>();
        suyos.forEach(r -> ids.add(r.getId()));
        // As encargado (temporal) it goes apart: what is theirs is not touched (2-dic-2026: «que no se
        // fusionen, que sigan quedando como encargado»).
        List<Resguardo> delQueRecibe = temporal ? List.of() : repo.findAll().stream()
            .filter(r -> r.isActivo() && !ids.contains(r.getId()) && java.util.Objects.equals(r.getResguardanteArea(), area)
                && mismaPersona(r.getResguardanteNombre(), nombre) && !esDeEncargado(r))
            .sorted(java.util.Comparator.comparing(Resguardo::getCreadoEn,
                java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())))
            .toList();
        List<Resguardo> deEl = new java.util.ArrayList<>(suyos);
        deEl.sort(java.util.Comparator.comparing(Resguardo::getCreadoEn,
            java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())));
        List<Resguardo> todos = new java.util.ArrayList<>(deEl);
        todos.addAll(delQueRecibe);
        List<ResguardoItem> items = renglonesDe(todos);
        if (items.isEmpty()) throw new IllegalArgumentException("Ese resguardo no tiene bienes que pasar");
        String esperaA = temporalDe(deEl.get(deEl.size() - 1));
        if (temporal) {
            java.util.Set<String> deQuienSeVa = new java.util.HashSet<>();
            for (ResguardoItem it : renglonesDe(deEl)) deQuienSeVa.add(it.getProductoId());
            for (ResguardoItem it : items)
                if (deQuienSeVa.contains(it.getProductoId())) { it.setTemporalDe(esperaA); it.setTemporalDesde(LocalDate.now()); }
        }

        String hoy = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String quienEntrega = deEl.get(deEl.size() - 1).getResguardanteNombre().trim();
        String folios = deEl.stream().map(Resguardo::getNumero).collect(java.util.stream.Collectors.joining(", "));
        String suCargo = cargo != null && !cargo.isBlank() ? cargo.trim()
            : temporal ? cargoDeEncargado(deEl.get(deEl.size() - 1))
            : delQueRecibe.stream().map(Resguardo::getResguardanteCargo).filter(c -> c != null && !c.isBlank())
                .reduce((a, b) -> b).map(String::trim).orElse(null);
        Resguardo nuevo = new Resguardo();
        nuevo.setResguardanteNombre(nombre);
        nuevo.setResguardanteCargo(suCargo);
        nuevo.setResguardanteArea(area);
        nuevo.setObservaciones("Recibe los bienes de " + quienEntrega + " (" + folios + ") el " + hoy + ". Motivo: "
            + motivo.trim() + "."
            + (delQueRecibe.isEmpty() ? "" : " Junta también "
                + delQueRecibe.stream().map(Resguardo::getNumero).collect(java.util.stream.Collectors.joining(", "))
                + ", que ya tenía en esta área.")
            + (temporal ? " Encargado temporal: los tiene en lo que llega quien ocupe el puesto de " + esperaA + "." : ""));
        nuevo.setItems(items);
        // The note goes on every cancelled one, also the receiver's own: said so that it doesn't
        // read as if the one who receives had left (1-dic-2026: «Motivo: Renuncia» on his own paper).
        String nota = delQueRecibe.isEmpty()
            ? hoy + ": sus bienes pasaron a " + nombre + " en el resguardo {folio}. Motivo: " + motivo.trim() + "."
            : hoy + ": se juntó en el resguardo {folio} de " + nombre + ", que recibe los bienes de " + quienEntrega
                + " (" + folios + "). Motivo: " + motivo.trim() + (temporal ? ", temporal" : "") + ".";
        Resguardo saved = repo.juntar(nuevo, todos.stream().map(Resguardo::getId).toList(), nota);
        ProductosEnMemoria.invalidar();
        actualizarFichas(items);
        for (Resguardo r : todos)
            auditRepo.log("resguardo", r.getId(), r.getResguardanteNombre(), "cancelar",
                delQueRecibe.contains(r)
                    ? "Resguardo " + r.getNumero() + " cancelado: se juntó en " + saved.getNumero() + " al recibir los bienes de "
                        + quienEntrega + " · " + motivo.trim()
                    : "Resguardo " + r.getNumero() + " cancelado: sus bienes pasaron a " + nombre + " en " + saved.getNumero()
                        + " · " + motivo.trim() + (temporal ? " · temporal" : ""));
        auditRepo.log("resguardo", saved.getId(), saved.getResguardanteNombre(), "crear",
            "Resguardo " + saved.getNumero() + " · " + items.size() + (items.size() == 1 ? " bien" : " bienes")
                + (area != null ? " · Área: " + area : "") + " · recibe de " + quienEntrega + " (" + folios + ")"
                + " · " + motivo.trim());
        return saved;
    }

    /** «ENCARGADO (ASESOR TECNICO)»: the cargo of whoever keeps the bienes of {@code deQuien}. */
    public static String cargoDeEncargado(Resguardo deQuien) {
        String cargo = deQuien.getResguardanteCargo();
        return cargo != null && !cargo.isBlank() ? "ENCARGADO (" + cargo.trim() + ")" : "ENCARGADO";
    }

    /** A resguardo in force whose bienes are all temporal: somebody keeps them as encargado. */
    public static boolean esDeEncargado(Resguardo r) {
        return r.getItems() != null && !r.getItems().isEmpty() && r.getItems().stream().allMatch(ResguardoItem::isTemporal);
    }

    /** The resguardo in force where {@code nombre} keeps, as encargado in {@code area}, the bienes of
     *  whoever {@code esperaA} names («NOMBRE · CARGO»): to put more of them there, not a second one. */
    public static java.util.Optional<Resguardo> deEncargado(List<Resguardo> resguardos, String nombre, String area, String esperaA) {
        String de = clavePersona(esperaA.split(" · ")[0]);
        return resguardos.stream()
            .filter(r -> r.isActivo() && java.util.Objects.equals(r.getResguardanteArea(), area)
                && mismaPersona(r.getResguardanteNombre(), nombre) && esDeEncargado(r)
                && clavePersona(r.getItems().get(0).getTemporalDe().split(" · ")[0]).equals(de))
            .findFirst();
    }

    /** «Temporal…» on bienes of a resguardo that also has what is the person's own: they leave it and
     *  go, marked, into the person's resguardo as encargado (the one already there, or a new one with
     *  cargo «ENCARGADO (…)»), in one transaction. With all of them chosen they are just marked there.
     *  @return the resguardo they are in now */
    public Resguardo separarComoEncargado(Resguardo r, List<ResguardoItem> sel, String esperaA) throws SQLException {
        soloAdministrador();
        if (sel == null || sel.isEmpty()) throw new IllegalArgumentException("Elige los bienes");
        if (esperaA == null || esperaA.isBlank()) throw new IllegalArgumentException("Escribe de quién eran");
        String quien = esperaA.trim().replaceAll("\\s+", " ");
        Resguardo actual = repo.findById(r.getId());
        if (actual == null || !actual.isActivo()) throw new IllegalArgumentException("El resguardo " + r.getNumero() + " ya no está vigente");
        java.util.Set<String> ids = new java.util.HashSet<>();
        sel.forEach(it -> ids.add(it.getProductoId()));
        boolean todos = actual.getItems().stream().allMatch(it -> ids.contains(it.getProductoId()));
        if (todos) {
            marcarTemporal(actual, sel, quien);
            return repo.findById(actual.getId());
        }
        List<Resguardo> vigentes = repo.findAll().stream().filter(Resguardo::isActivo).toList();
        Resguardo destino = deEncargado(vigentes, actual.getResguardanteNombre(), actual.getResguardanteArea(), quien).orElse(null);
        List<Resguardo> nuevos = new java.util.ArrayList<>();
        if (destino == null) {
            destino = new Resguardo();
            destino.setId(java.util.UUID.randomUUID().toString());
            destino.setResguardanteNombre(actual.getResguardanteNombre());
            String cargo = quien.contains(" · ") ? quien.substring(quien.indexOf(" · ") + 3).trim() : "";
            destino.setResguardanteCargo(cargo.isEmpty() ? "ENCARGADO" : "ENCARGADO (" + cargo + ")");
            destino.setResguardanteArea(actual.getResguardanteArea());
            destino.setItems(new java.util.ArrayList<>());
            nuevos.add(destino);
        }
        String hoy = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String enCual = nuevos.isEmpty() ? destino.getNumero() : "{" + destino.getId() + "}";
        List<com.sibim.repository.ResguardoRepository.CambioDeManos> cambios = new java.util.ArrayList<>();
        List<String> codigos = new java.util.ArrayList<>();
        for (ResguardoItem it : actual.getItems()) {
            if (!ids.contains(it.getProductoId())) continue;
            ResguardoItem renglon = new ResguardoItem();
            renglon.setProductoId(it.getProductoId());
            renglon.setProductoNombre(it.getProductoNombre());
            renglon.setProductoCodigo(it.getProductoCodigo());
            renglon.setArea(it.getArea());
            renglon.setCantidad(it.getCantidad());
            renglon.setDescripcion(it.getDescripcion());
            renglon.setNumeroSerie(it.getNumeroSerie());
            renglon.setValorUnitario(it.getValorUnitario());
            renglon.setTemporalDe(quien);
            renglon.setTemporalDesde(LocalDate.now());
            if (!nuevos.isEmpty()) destino.getItems().add(renglon);
            cambios.add(new com.sibim.repository.ResguardoRepository.CambioDeManos(it.getProductoId(), it.getProductoCodigo(),
                it.getArea(), actual.getId(), destino.getId(), renglon, actual.getResguardanteNombre()));
            codigos.add(it.getProductoCodigo());
        }
        String lista = String.join(", ", codigos);
        java.util.Map<String, String> notas = new java.util.LinkedHashMap<>();
        notas.put(actual.getId(), hoy + ": se quitó " + lista + " (sigue con " + actual.getResguardanteNombre().trim()
            + " como encargado, en " + enCual + ").");
        notas.put(destino.getId(), hoy + ": " + lista + (codigos.size() == 1 ? " lo tiene" : " los tiene") + " como encargado, en lo que llega"
            + " quien ocupe el puesto de " + quien + " (estaba" + (codigos.size() == 1 ? "" : "n") + " en " + actual.getNumero() + ").");
        repo.cambiarDeManos(cambios, nuevos, notas, java.util.Set.of());
        ProductosEnMemoria.invalidar();
        Resguardo queda = repo.findById(destino.getId());
        auditRepo.log("resguardo", actual.getId(), actual.getResguardanteNombre(), "actualizar",
            "Resguardo " + actual.getNumero() + ": " + lista + " pasan a " + queda.getNumero() + " como encargado (temporales): "
                + "en lo que llega quien ocupe el puesto de " + quien);
        if (!nuevos.isEmpty())
            auditRepo.log("resguardo", queda.getId(), queda.getResguardanteNombre(), "crear",
                "Resguardo " + queda.getNumero() + " · " + codigos.size() + (codigos.size() == 1 ? " bien" : " bienes")
                    + " · Área: " + queda.getResguardanteArea() + " · encargado temporal de los bienes de " + quien);
        return queda;
    }

    /** A temporal renglón with the resguardo in force it is in. */
    public record Temporal(Resguardo resguardo, ResguardoItem renglon) {}

    /** The bienes held only until somebody arrives, in the resguardos in force, grouped by
     *  whose they were (the post they wait for), the oldest first. */
    public static java.util.Map<String, List<Temporal>> temporales(List<Resguardo> resguardos) {
        List<Temporal> todos = new java.util.ArrayList<>();
        for (Resguardo r : resguardos) {
            if (!r.isActivo() || r.getItems() == null) continue;
            for (ResguardoItem it : r.getItems()) if (it.isTemporal()) todos.add(new Temporal(r, it));
        }
        todos.sort(java.util.Comparator.comparing((Temporal t) -> t.renglon().getTemporalDesde(),
            java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())));
        // By the person, not the exact text: one who left can have his cargo written two ways in his
        // resguardos («ASESOR TECNICO», «ASESOR TECNIC0»). The group says it as its first one.
        java.util.Map<String, String> nombreDe = new java.util.HashMap<>();
        java.util.Map<String, List<Temporal>> porClave = new java.util.LinkedHashMap<>();
        for (Temporal t : todos) {
            String clave = clavePersona(t.renglon().getTemporalDe().split(" · ")[0]);
            nombreDe.putIfAbsent(clave, t.renglon().getTemporalDe().trim());
            porClave.computeIfAbsent(clave, k -> new java.util.ArrayList<>()).add(t);
        }
        java.util.Map<String, List<Temporal>> enOrden = new java.util.LinkedHashMap<>();
        porClave.forEach((k, v) -> enOrden.put(nombreDe.get(k), v));
        return enOrden;
    }

    /** Whose the bienes of {@code r} were before («NOMBRE · CARGO»), to propose it when marking them
     *  temporal: the last other person's resguardo that still lists them (Pasar a otra persona keeps
     *  them on the cancelled paper) or, when that one was emptied by «Cambiar de persona», the
     *  «(lo tenía …)» that the note of {@code r} says, with that person's cargo from {@code todos}.
     *  Empty when nothing says it. */
    public String deQuienEran(Resguardo r, List<ResguardoItem> sel, List<Resguardo> todos) throws SQLException {
        java.util.Map<String, Integer> votos = new java.util.LinkedHashMap<>();
        for (ResguardoItem it : sel) {
            if (it.getProductoId() == null) continue;
            java.util.Optional<Resguardo> antes = repo.findByProductoId(it.getProductoId()).stream()
                .filter(o -> !o.getId().equals(r.getId()) && !mismaPersona(o.getResguardanteNombre(), r.getResguardanteNombre()))
                .max(java.util.Comparator.comparing(Resguardo::getCreadoEn,
                    java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())));
            String quien = antes.map(ResguardoService::temporalDe).orElse(null);
            if (quien == null) {
                String nombre = nombreEnNota(r.getObservaciones(), it.getProductoCodigo());
                if (nombre != null) {
                    String cargo = todos.stream()
                        .filter(o -> mismaPersona(o.getResguardanteNombre(), nombre) && o.getResguardanteCargo() != null
                            && !o.getResguardanteCargo().isBlank())
                        .max(java.util.Comparator.comparing(Resguardo::getCreadoEn,
                            java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())))
                        .map(o -> o.getResguardanteCargo().trim()).orElse(null);
                    quien = cargo != null ? nombre + " · " + cargo : nombre;
                }
            }
            if (quien != null) votos.merge(quien, 1, Integer::sum);
        }
        return votos.entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse("");
    }

    /** The «(lo tenía NOMBRE)» that a resguardo's note says for {@code codigo}, or null. */
    static String nombreEnNota(String observaciones, String codigo) {
        if (observaciones == null || codigo == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
            java.util.regex.Pattern.quote(codigo) + "\\b[^;]*?\\(lo tenía ([^)]+)\\)").matcher(observaciones);
        String ultimo = null;
        while (m.find()) ultimo = m.group(1).trim();
        return ultimo;
    }

    /** Marks bienes of a resguardo in force as held only until whoever takes the post of
     *  {@code esperaA} («NOMBRE · CARGO») arrives; with it null, they stop being temporal. */
    public int marcarTemporal(Resguardo r, List<ResguardoItem> renglones, String esperaA) throws SQLException {
        soloAdministrador();
        if (renglones == null || renglones.isEmpty()) throw new IllegalArgumentException("Elige los bienes");
        String quien = esperaA == null || esperaA.isBlank() ? null : esperaA.trim().replaceAll("\\s+", " ");
        int n = repo.marcarTemporal(r.getId(), renglones.stream().map(ResguardoItem::getProductoId).toList(), quien);
        String codigos = renglones.stream().map(ResguardoItem::getProductoCodigo).collect(java.util.stream.Collectors.joining(", "));
        auditRepo.log("resguardo", r.getId(), r.getResguardanteNombre(), "actualizar",
            "Resguardo " + r.getNumero() + ": " + codigos + (quien != null
                ? (renglones.size() == 1 ? " queda temporal" : " quedan temporales") + ": los tiene en lo que llega quien ocupe el puesto de " + quien
                : (renglones.size() == 1 ? " ya no es temporal" : " ya no son temporales")));
        return n;
    }

    /** The ficha a bien's QR downloads names its resguardante. */
    private static void actualizarFichas(List<ResguardoItem> items) {
        if (items == null) return;
        for (ResguardoItem it : items) FichaPublica.actualizarLuego(it.getProductoId());
    }

    public java.util.List<Resguardo> getByProductoId(String productoId) throws java.sql.SQLException {
        return repo.findByProductoId(productoId);
    }

    public File exportarPdf(Resguardo resguardo) throws Exception {
        return exportarPdf(resguardo, orgName());
    }

    /** @param org the name in the header, read once by whoever prints several in a row */
    private File exportarPdf(Resguardo resguardo, String org) throws Exception {
        if (resguardo.getItems() == null || resguardo.getItems().isEmpty()) {
            Resguardo full = repo.findById(resguardo.getId());
            if (full != null) resguardo = full;
        }
        // One just made comes in the order its bienes were chosen or dropped.
        com.sibim.repository.ResguardoRepository.ordenar(resguardo);
        // The vehicle sheet names who holds the vehicle today and has no room for an
        // Estado: a cancelled resguardo goes on the general one, which says CANCELADO.
        List<com.sibim.model.Producto> vehiculos = resguardo.isActivo() ? soloVehiculos(resguardo) : List.of();
        if (!vehiculos.isEmpty()) return new ReporteResguardoVehicularService().exportar(vehiculos, resguardo);
        return generarPdf(resguardo, org);
    }

    /** The resguardo with the photograph of each bien beside its renglón, and the same firmas: the
     *  «resguardo digital con fotografías» Patrimonio asked for (2-dic-2026). Vehicles too, on the
     *  general sheet. A bien without a photo says so in its box. */
    public File exportarPdfConFotos(Resguardo resguardo) throws Exception {
        if (resguardo.getItems() == null || resguardo.getItems().isEmpty()) {
            Resguardo full = repo.findById(resguardo.getId());
            if (full != null) resguardo = full;
        }
        com.sibim.repository.ResguardoRepository.ordenar(resguardo);
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ResguardoItem it : resguardo.getItems()) if (it.getProductoId() != null) ids.add(it.getProductoId());
        List<com.sibim.model.Producto> bienes = new ProductoService().getAll().stream()
            .filter(p -> ids.contains(p.getId())).toList();
        java.util.Map<String, com.itextpdf.io.image.ImageData> fotos = FotosPdf.principales(bienes, 600);
        return generarPdf(resguardo, orgName(), fotos);
    }

    /** The bienes of {@code r} when every one is a vehicle (Parque Vehicular rule):
     *  those print on the municipio's own vehicle sheet, one each. Empty otherwise,
     *  or when the inventory can't be read (the general sheet is printed then). */
    private static List<com.sibim.model.Producto> soloVehiculos(Resguardo r) {
        if (r.getItems() == null || r.getItems().isEmpty()) return List.of();
        try {
            java.util.Map<String, com.sibim.model.Producto> porId = new java.util.HashMap<>();
            // The list kept in memory: a person's 33 resguardos print in one go.
            for (com.sibim.model.Producto p : new ProductoService().getAll()) porId.put(p.getId(), p);
            List<com.sibim.model.Producto> out = new java.util.ArrayList<>();
            for (ResguardoItem it : r.getItems()) {
                com.sibim.model.Producto p = it.getProductoId() != null ? porId.get(it.getProductoId()) : null;
                if (p == null || !ReporteParqueVehicularService.esVehiculo(p)) return List.of();
                out.add(p);
            }
            return out;
        } catch (Exception e) {
            return List.of();
        }
    }

    /** What Reportes › Resguardos por resguardante prints, in one PDF: the chosen
     *  resguardos as Resguardos prints them and, if asked, the bienes in the person's
     *  name that are in no resguardo in force, from the inventory (as Bienes ›
     *  Resguardo PDF does, with its own RSP folio). */
    public File exportarDePersona(Resguardante persona, List<Resguardo> elegidos, boolean conSinResguardo)
            throws Exception {
        boolean sueltos = conSinResguardo && !persona.sinResguardo().isEmpty();
        if (elegidos.isEmpty() && !sueltos)
            throw new IllegalArgumentException("Elige al menos un resguardo");
        List<File> partes = new java.util.ArrayList<>();
        try {
            // Two queries each time: 5 s of the 33 resguardos one person has.
            String org = orgName();
            for (Resguardo r : elegidos) partes.add(exportarPdf(r, org));
            if (sueltos) {
                String area = persona.sinResguardo().stream().map(com.sibim.model.Producto::getArea)
                    .filter(a -> a != null && !a.isBlank()).findFirst().orElse("");
                partes.add(reporteService.exportarResguardoPdf(persona.nombre(), area, persona.sinResguardo()));
            }
        } catch (Exception e) {
            partes.forEach(File::delete);
            throw e;
        }
        return partes.size() == 1 ? partes.get(0) : ReporteService.unirPdfs(partes, "resguardos");
    }

    /** One person: every resguardo in their name (newest first) and the active bienes
     *  that name them as resguardante but are in no resguardo in force — loaded with
     *  the inventory, most of them never had one registered. */
    public record Resguardante(String nombre, List<Resguardo> resguardos, List<com.sibim.model.Producto> sinResguardo) {
        public List<String> areas() {
            return java.util.stream.Stream.concat(
                    resguardos.stream().map(Resguardo::getResguardanteArea),
                    sinResguardo.stream().map(com.sibim.model.Producto::getArea))
                .filter(a -> a != null && !a.isBlank()).distinct().toList();
        }
        public long activos() { return resguardos.stream().filter(Resguardo::isActivo).count(); }
        /** What the person search shows and matches: the name, and the área when there is one. */
        public String texto() {
            List<String> areas = areas();
            return nombre + (areas.size() == 1 ? " · " + areas.get(0)
                : areas.size() > 1 ? " · " + areas.size() + " áreas" : "");
        }
    }

    /** The people, alphabetically, from the resguardos and from the inventory.
     *  "Juan Pérez" and "JUAN  PEREZ" are the same person (the name is typed by
     *  hand); the name shown is how their newest resguardo spells it ({@link #getAll}
     *  comes newest first), or the inventory when they have none. */
    public static List<Resguardante> porResguardante(List<Resguardo> resguardos, List<com.sibim.model.Producto> bienes) {
        java.util.Map<String, String> nombres = new java.util.HashMap<>();
        java.util.Map<String, List<Resguardo>> deResguardos = new java.util.HashMap<>();
        java.util.Set<String> resguardados = new java.util.HashSet<>();
        for (Resguardo r : resguardos) {
            String nombre = r.getResguardanteNombre();
            if (nombre == null || nombre.isBlank()) continue;
            String clave = clavePersona(nombre);
            nombres.putIfAbsent(clave, nombre.trim().replaceAll("\\s+", " "));
            deResguardos.computeIfAbsent(clave, k -> new java.util.ArrayList<>()).add(r);
            if (r.isActivo() && r.getItems() != null)
                r.getItems().forEach(it -> resguardados.add(it.getProductoId()));
        }
        java.util.Map<String, List<com.sibim.model.Producto>> sueltos = new java.util.HashMap<>();
        for (com.sibim.model.Producto p : bienes) {
            String nombre = p.getResguardante();
            if (nombre == null || nombre.isBlank() || p.getFechaBaja() != null || resguardados.contains(p.getId())) continue;
            String clave = clavePersona(nombre);
            nombres.putIfAbsent(clave, nombre.trim().replaceAll("\\s+", " "));
            sueltos.computeIfAbsent(clave, k -> new java.util.ArrayList<>()).add(p);
        }
        java.text.Collator orden = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("es-MX"));
        orden.setStrength(java.text.Collator.PRIMARY);
        return nombres.entrySet().stream()
            .map(e -> new Resguardante(e.getValue(),
                List.copyOf(deResguardos.getOrDefault(e.getKey(), List.of())),
                sueltos.getOrDefault(e.getKey(), List.of()).stream()
                    .sorted(java.util.Comparator.comparing(
                        p -> java.util.Objects.requireNonNullElse(p.getCodigo(), ""), ReporteService.POR_CODIGO))
                    .toList()))
            .sorted(java.util.Comparator.comparing(Resguardante::nombre, orden))
            .toList();
    }

    /** The resguardos in force of {@code persona} in {@code area}: written the same but for
     *  a title, accents or the order of the words ("LIC. ANA RUIZ" holds "L.D. ANA RUIZ"'s). */
    public static List<Resguardo> suyosVigentes(List<Resguardo> vigentes, String persona, String area) {
        if (persona == null || persona.isBlank()) return List.of();
        String clave = CalidadDatosService.clavePalabras(persona);
        if (clave.isBlank()) return List.of();
        return vigentes.stream()
            .filter(r -> r.isActivo() && java.util.Objects.equals(area, r.getResguardanteArea()) && r.getResguardanteNombre() != null
                && CalidadDatosService.clavePalabras(r.getResguardanteNombre()).equals(clave))
            .toList();
    }

    /** Of {@link #suyosVigentes}, the one the bienes go into: the one with the most bienes,
     *  the newest of equals. One person had 15 in one área on 3-nov-2026, most of one bien
     *  from transfers made one at a time; going into the newest kept adding to those. */
    public static java.util.Optional<Resguardo> suyoVigente(List<Resguardo> vigentes, String persona, String area) {
        return suyosVigentes(vigentes, persona, area).stream()
            .max(java.util.Comparator.comparingInt((Resguardo r) -> r.getItems() == null ? 0 : r.getItems().size())
                .thenComparing(Resguardo::getCreadoEn, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder())));
    }

    /** The resguardo in force a bien with none goes into: the one its resguardante already
     *  holds in its área. On 1-dic-2026, 43 of the 265 bienes with a resguardante and no
     *  resguardo had one to go into, and none of the 31 registered since 1-nov was in any.
     *  Vehicles keep theirs apart: one of vehicles only prints the municipio's vehicle sheet,
     *  and so it would no longer.
     *  @param vehiculos the ids of the bienes that are vehicles */
    public static java.util.Optional<Resguardo> dondeVa(com.sibim.model.Producto bien, List<Resguardo> vigentes, java.util.Set<String> vehiculos) {
        if (bien == null || bien.getFechaBaja() != null || bien.getArea() == null || vehiculos.contains(bien.getId())
            || ReporteParqueVehicularService.esVehiculo(bien)) return java.util.Optional.empty();
        List<Resguardo> otros = vigentes.stream()
            .filter(r -> r.getItems() == null || r.getItems().isEmpty()
                || !r.getItems().stream().allMatch(it -> vehiculos.contains(it.getProductoId())))
            // What somebody keeps as encargado is apart from what is theirs (2-dic-2026).
            .filter(r -> !esDeEncargado(r))
            .toList();
        return suyoVigente(otros, bien.getResguardante(), bien.getArea());
    }

    /** The ids of the vehicles in {@code inventario}, for {@link #dondeVa}. */
    public static java.util.Set<String> vehiculos(List<com.sibim.model.Producto> inventario) {
        return inventario.stream().filter(ReporteParqueVehicularService::esVehiculo)
            .map(com.sibim.model.Producto::getId).collect(java.util.stream.Collectors.toSet());
    }

    /** A bien as it goes into a resguardo. */
    public static ResguardoItem renglon(com.sibim.model.Producto p) {
        ResguardoItem it = new ResguardoItem();
        it.setProductoId(p.getId());
        it.setProductoNombre(p.getNombre());
        it.setProductoCodigo(p.getCodigo());
        it.setArea(p.getArea());
        it.setNumeroSerie(p.getNumeroSerie());
        it.setCantidad(Math.max(1, p.getStockActual()));
        it.setValorUnitario(p.getValorUnitario());
        return it;
    }

    /** One person however written: with or without title, accents, extra spaces, or
     *  the same words in another order ("LIC. ANA RUIZ" and "Ruiz Ana"). */
    public static boolean mismaPersona(String a, String b) {
        if (a == null || b == null || a.isBlank() || b.isBlank()) return false;
        String x = com.sibim.util.NombrePersona.sinTitulos(a), y = com.sibim.util.NombrePersona.sinTitulos(b);
        return clavePersona(x).equals(clavePersona(y)) || mismasPalabras(x, y);
    }

    public static String clavePersona(String nombre) {
        return java.text.Normalizer.normalize(nombre.trim(), java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").replaceAll("\\s+", " ").toUpperCase(java.util.Locale.ROOT);
    }

    /** The same words in another order: "ANA RUIZ SOTO" and "RUIZ SOTO ANA".
     *  Probably one person under two spellings; only someone who knows them can tell. */
    public static boolean mismasPalabras(String a, String b) {
        List<String> pa = new java.util.ArrayList<>(List.of(clavePersona(a).split(" ")));
        List<String> pb = new java.util.ArrayList<>(List.of(clavePersona(b).split(" ")));
        java.util.Collections.sort(pa);
        java.util.Collections.sort(pb);
        return pa.equals(pb);
    }

    private String orgName() {
        String org = configRepo.get("nombre_ayuntamiento", "");
        String mun = configRepo.get("municipio", "");
        if (org.isBlank()) return "H. Ayuntamiento Municipal";
        return mun.isBlank() ? org : org + " · " + mun;
    }

    private File generarPdf(Resguardo r, String org) throws IOException {
        return generarPdf(r, org, null);
    }

    /** @param fotos the photograph of each bien by its id, or null for the resguardo without them */
    private File generarPdf(Resguardo r, String org, java.util.Map<String, com.itextpdf.io.image.ImageData> fotos) throws IOException {
        boolean conFotos = fotos != null;
        File file = File.createTempFile(conFotos ? "sibim_resguardo_fotos_" : "sibim_resguardo_", ".pdf");
        file.deleteOnExit();

        PdfFont bold    = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
        PdfFont regular = PdfFontFactory.createFont(StandardFonts.HELVETICA);
        DeviceRgb dark  = new DeviceRgb(15, 23, 42);
        DeviceRgb muted = COLOR_MUTED;

        try (PdfWriter writer = new PdfWriter(file.getAbsolutePath());
             PdfDocument pdfDoc = new PdfDocument(writer);
             Document doc = new Document(pdfDoc, PageSize.A4)) {

            doc.setMargins(36, 36, 36, 36);

            // ── Header institucional ──
            Image headerLogo = reporteService.loadHeaderLogo();
            Table headerTable;
            if (headerLogo != null) {
                headerTable = new Table(new float[]{1f, 4f}).useAllAvailableWidth();
                com.itextpdf.layout.element.Cell logoCell = new com.itextpdf.layout.element.Cell()
                    .add(headerLogo)
                    .setBackgroundColor(ColorConstants.WHITE)
                    .setPadding(6).setBorder(null)
                    .setVerticalAlignment(com.itextpdf.layout.properties.VerticalAlignment.MIDDLE);
                headerTable.addCell(logoCell);
            } else {
                headerTable = new Table(1).useAllAvailableWidth();
            }
            com.itextpdf.layout.element.Cell hCell = new com.itextpdf.layout.element.Cell()
                .add(new Paragraph("RESGUARDO DE BIENES").setFont(bold).setFontSize(16)
                    .setFontColor(ColorConstants.WHITE).setTextAlignment(TextAlignment.CENTER))
                .add(new Paragraph(org).setFont(regular).setFontSize(9)
                    .setFontColor(new DeviceRgb(240, 195, 195)).setTextAlignment(TextAlignment.CENTER))
                .setBackgroundColor(COLOR_HEADER).setPadding(14).setBorder(null);
            if (conFotos)
                hCell.add(new Paragraph("CON FOTOGRAFÍAS").setFont(bold).setFontSize(9)
                    .setFontColor(ColorConstants.WHITE).setTextAlignment(TextAlignment.CENTER).setMarginTop(2));
            headerTable.addCell(hCell);
            doc.add(headerTable);

            // ── Número + Fecha + QR ──
            Table folioQrRow = new Table(UnitValue.createPercentArray(new float[]{3, 1}))
                .useAllAvailableWidth().setMarginTop(8).setMarginBottom(4);
            com.itextpdf.layout.element.Cell folioCell = new com.itextpdf.layout.element.Cell()
                .add(new Paragraph()
                    .add(new com.itextpdf.layout.element.Text("Folio: ").setFont(bold))
                    .add(new com.itextpdf.layout.element.Text(r.getNumero()).setFont(regular))
                    .setFontSize(9).setFontColor(muted))
                .add(new Paragraph()
                    .add(new com.itextpdf.layout.element.Text("Fecha: ").setFont(bold))
                    .add(new com.itextpdf.layout.element.Text(
                        r.getCreadoEn() != null ? r.getCreadoEn().toLocalDate().format(FMT)
                        : LocalDate.now().format(FMT)).setFont(regular))
                    .setFontSize(9).setFontColor(muted))
                .add(new Paragraph()
                    .add(new com.itextpdf.layout.element.Text("Estado: ").setFont(bold))
                    .add(new com.itextpdf.layout.element.Text(r.getEstado()).setFont(regular))
                    .setFontSize(9).setFontColor(muted))
                .setBorder(null)
                .setVerticalAlignment(com.itextpdf.layout.properties.VerticalAlignment.MIDDLE);
            com.itextpdf.layout.element.Cell qrCell = new com.itextpdf.layout.element.Cell()
                .setBorder(null)
                .setHorizontalAlignment(com.itextpdf.layout.properties.HorizontalAlignment.RIGHT);
            byte[] qrBytes = QrUtils.toPngBytes(r.getNumero(), 90);
            if (qrBytes != null) {
                Image qrImg = new Image(ImageDataFactory.create(qrBytes));
                qrImg.setWidth(60).setHeight(60);
                qrCell.add(qrImg);
            }
            folioQrRow.addCell(folioCell);
            folioQrRow.addCell(qrCell);
            doc.add(folioQrRow);

            // ── Datos del resguardante ──
            Table infoTable = new Table(UnitValue.createPercentArray(new float[]{1, 2}))
                .useAllAvailableWidth().setMarginTop(10);
            addInfoRow(infoTable, "Resguardante:", r.getResguardanteNombre(), bold, regular);
            addInfoRow(infoTable, "Cargo:", orDash(r.getResguardanteCargo()), bold, regular);
            addInfoRow(infoTable, "Área / Dirección:", orDash(r.getResguardanteArea()), bold, regular);
            doc.add(infoTable);

            // ── Tabla de bienes ──
            doc.add(new Paragraph("BIENES ENTREGADOS EN RESGUARDO")
                .setFont(bold).setFontSize(9).setFontColor(dark)
                .setMarginTop(14).setMarginBottom(4));

            String[] headers = conFotos ? new String[]{"#", "Código", "Descripción / Nombre", "Serie", "Valor Unitario", "Fotografía"}
                : new String[]{"#", "Código", "Descripción / Nombre", "Área", "Serie", "Valor Unitario"};
            float[] widths   = conFotos ? new float[]{0.4f, 1.1f, 2.6f, 1.2f, 1.1f, 2.4f}
                : new float[]{0.4f, 1.2f, 3f, 1.8f, 1.4f, 1.2f};
            Table bienesTable = new Table(widths).useAllAvailableWidth();
            for (String h : headers) {
                bienesTable.addHeaderCell(new com.itextpdf.layout.element.Cell()
                    .add(new Paragraph(h).setFont(bold).setFontSize(8).setFontColor(ColorConstants.WHITE))
                    .setBackgroundColor(COLOR_HEADER).setPadding(5).setBorder(null));
            }
            BigDecimal totalValor = BigDecimal.ZERO;
            boolean faltaPrecio = false;
            int idx = 1;
            for (ResguardoItem item : r.getItems()) {
                boolean alt = idx % 2 == 0;
                DeviceRgb rowBg = alt ? COLOR_SUBHEAD : null;
                // A lote is one renglón of several pieces: it says how many, and the
                // total counts all of them (it used to add the price of one).
                int piezas = Math.max(1, item.getCantidad());
                // No price captured is not a price of $0 (13-nov-2026: 30 of the 35 bienes of
                // RSG-2026-000355 said «$0.00»): «—», as the official resguardo says it.
                boolean conPrecio = item.getValorUnitario() != null && item.getValorUnitario().signum() > 0;
                if (!conPrecio) faltaPrecio = true;
                if (conFotos) {
                    addTableRow(bienesTable, bold, regular, rowBg,
                        String.valueOf(idx++),
                        orDash(item.getProductoCodigo()),
                        (piezas > 1 ? piezas + " piezas: " : "") + item.getProductoNombre(),
                        orDash(item.getNumeroSerie()),
                        conPrecio ? com.sibim.session.Permisos.pesos(item.getValorUnitario()) : "—");
                    com.itextpdf.io.image.ImageData img = item.getProductoId() != null ? fotos.get(item.getProductoId()) : null;
                    com.itextpdf.layout.element.Cell foto = new com.itextpdf.layout.element.Cell()
                        .setPadding(4).setHeight(110).setKeepTogether(true)
                        .setVerticalAlignment(com.itextpdf.layout.properties.VerticalAlignment.MIDDLE)
                        .setBorderTop(new SolidBorder(new DeviceRgb(226, 232, 240), 0.3f))
                        .setBorderBottom(null).setBorderLeft(null).setBorderRight(null);
                    if (rowBg != null) foto.setBackgroundColor(rowBg);
                    if (img != null)
                        foto.add(new Image(img).scaleToFit(128, 100)
                            .setHorizontalAlignment(com.itextpdf.layout.properties.HorizontalAlignment.CENTER));
                    else
                        foto.add(new Paragraph("Sin fotografía registrada").setFont(regular).setFontSize(7)
                            .setFontColor(muted).setTextAlignment(TextAlignment.CENTER));
                    bienesTable.addCell(foto);
                } else
                addTableRow(bienesTable, bold, regular, rowBg,
                    String.valueOf(idx++),
                    orDash(item.getProductoCodigo()),
                    (piezas > 1 ? piezas + " piezas: " : "") + item.getProductoNombre(),
                    orDash(item.getArea()),
                    orDash(item.getNumeroSerie()),
                    conPrecio ? com.sibim.session.Permisos.pesos(item.getValorUnitario()) : "—");
                if (conPrecio)
                    totalValor = totalValor.add(item.getValorUnitario().multiply(BigDecimal.valueOf(piezas)));
            }
            // Total row
            com.itextpdf.layout.element.Cell totalLbl = new com.itextpdf.layout.element.Cell(1, conFotos ? 4 : 5)
                .add(new Paragraph("VALOR TOTAL" + (faltaPrecio && com.sibim.session.Permisos.veValores()
                        ? "  (hay bienes sin precio capturado)" : "")).setFont(bold).setFontSize(8)
                    .setTextAlignment(TextAlignment.RIGHT))
                .setBackgroundColor(COLOR_SUBHEAD).setPadding(5).setBorder(null);
            com.itextpdf.layout.element.Cell totalVal = new com.itextpdf.layout.element.Cell()
                .add(new Paragraph(com.sibim.session.Permisos.pesos(totalValor))
                    .setFont(bold).setFontSize(8))
                .setBackgroundColor(COLOR_SUBHEAD).setPadding(5).setBorder(null);
            bienesTable.addCell(totalLbl);
            bienesTable.addCell(totalVal);
            if (conFotos) bienesTable.addCell(new com.itextpdf.layout.element.Cell().setBackgroundColor(COLOR_SUBHEAD).setBorder(null));
            doc.add(bienesTable);

            // ── Observaciones ──
            if (r.getObservaciones() != null && !r.getObservaciones().isBlank()) {
                doc.add(new Paragraph("Observaciones: " + r.getObservaciones())
                    .setFont(regular).setFontSize(8).setFontColor(muted).setMarginTop(8));
            }

            // ── Firmas ── (never alone on a page of their own, cut from the bienes they sign for)
            doc.add(new Paragraph("\n\n"));
            Table firmasTable = new Table(UnitValue.createPercentArray(new float[]{1, 0.3f, 1}))
                .useAllAvailableWidth().setMarginTop(20).setKeepTogether(true);
            addFirmaCol(firmasTable, bold, regular, "ENTREGA", null, "Recursos Materiales y Patrimonio");
            firmasTable.addCell(new com.itextpdf.layout.element.Cell().setBorder(null));
            addFirmaCol(firmasTable, bold, regular, "RECIBE / RESGUARDANTE",
                r.getResguardanteNombre(), r.getResguardanteCargo());
            doc.add(firmasTable);

            // ── Footer ──
            doc.add(new Paragraph(
                "Generado por SIBIM · " + org + " · " + LocalDate.now().format(FMT))
                .setFont(regular).setFontSize(7).setFontColor(muted)
                .setTextAlignment(TextAlignment.CENTER).setMarginTop(20));
        }
        return file;
    }

    private void addInfoRow(Table t, String label, String value,
                            PdfFont bold, PdfFont regular) {
        t.addCell(new com.itextpdf.layout.element.Cell()
            .add(new Paragraph(label).setFont(bold).setFontSize(9))
            .setBorder(null).setPaddingBottom(4));
        t.addCell(new com.itextpdf.layout.element.Cell()
            .add(new Paragraph(value).setFont(regular).setFontSize(9))
            .setBorder(null).setPaddingBottom(4));
    }

    private void addTableRow(Table t, PdfFont bold, PdfFont regular, DeviceRgb bg,
                             String... vals) {
        for (String v : vals) {
            com.itextpdf.layout.element.Cell cell = new com.itextpdf.layout.element.Cell()
                .add(new Paragraph(v != null ? v : "").setFont(regular).setFontSize(8))
                .setPadding(4)
                .setBorderTop(new SolidBorder(new DeviceRgb(226, 232, 240), 0.3f))
                .setBorderBottom(null).setBorderLeft(null).setBorderRight(null);
            if (bg != null) cell.setBackgroundColor(bg);
            t.addCell(cell);
        }
    }

    /** One signature: the rol over the space to sign, the line, the name and the cargo
     *  under it — always the name first and the cargo below (6-nov-2026). Without a
     *  name it says "Nombre y firma", to write it by hand. */
    private void addFirmaCol(Table t, PdfFont bold, PdfFont regular, String rol, String nombre, String cargo) {
        boolean conNombre = nombre != null && !nombre.isBlank();
        com.itextpdf.layout.element.Cell c = new com.itextpdf.layout.element.Cell()
            .add(new Paragraph(rol).setFont(bold).setFontSize(8)
                .setTextAlignment(TextAlignment.CENTER).setMargin(0))
            .add(new Paragraph("\n\n")
                .setBorderBottom(new SolidBorder(new DeviceRgb(15, 23, 42), 1)))
            .add(new Paragraph(conNombre ? nombre.trim() : "Nombre y firma").setFont(conNombre ? bold : regular)
                .setFontSize(conNombre ? 8 : 7).setFontColor(conNombre ? new DeviceRgb(15, 23, 42) : COLOR_MUTED)
                .setTextAlignment(TextAlignment.CENTER).setMarginTop(4).setMarginBottom(0))
            .add(new Paragraph(cargo != null ? cargo : "").setFont(regular).setFontSize(7)
                .setFontColor(COLOR_MUTED).setTextAlignment(TextAlignment.CENTER).setMargin(0))
            .setBorder(null);
        t.addCell(c);
    }

    private String orDash(String v) { return (v != null && !v.isBlank()) ? v : "—"; }
}
