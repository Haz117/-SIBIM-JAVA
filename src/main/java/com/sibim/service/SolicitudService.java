package com.sibim.service;

import com.sibim.db.DatabaseConfig;
import com.sibim.model.Producto;
import com.sibim.model.ResguardoItem;
import com.sibim.model.Solicitud;
import com.sibim.model.Usuario;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ProductoRepository;
import com.sibim.repository.SolicitudRepository;
import com.sibim.session.SessionManager;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Préstamos and resguardos are registered only by the administrator
 * (Patrimonio). An área asked for one here; the administrator approves it —
 * which creates the document through {@link PrestamoService} or
 * {@link ResguardoService}, with all their rules — or rejects it with a reason.
 *
 * <p>Bajas (5-nov-2026): an área asks Patrimonio to dar de baja a bien
 * ({@link #solicitarBaja}); the administrator gets the notice, looks at the
 * bien and either gives it de baja — from the inbox or straight from Bienes,
 * which closes the request ({@link #bajaRegistrada}) — or says it doesn't
 * proceed, with the reason the área sees. The área still hands in the signed
 * formato at Recursos Materiales y Patrimonio: Patrimonio marks it received
 * with its folio ({@link #recibirFormato}), and the baja asks for that folio.
 *
 * <p>Altas (8-dic-2026): a secretaría gives de alta a bien in its áreas and it
 * is in the inventory at once; Patrimonio gets the notice ({@link #altaRegistrada})
 * to look it over and marks it «Revisado» ({@link #revisarAlta}). Nothing to approve.
 */
public class SolicitudService {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(SolicitudService.class);

    /** Why a bien is asked to be written off: the same boxes as the printed formato. */
    public static final List<String> MOTIVOS_BAJA = List.of("Inservible / descompuesto", "Obsoleto",
        "Desgaste por uso", "Extravío", "Robo (anexar denuncia)", "Siniestro", "Otro");

    private final SolicitudRepository repo;
    private final ProductoRepository  productoRepo;
    private final PrestamoService     prestamos;
    private final ResguardoService    resguardos;
    private final AuditLogRepository  auditRepo;

    public SolicitudService() {
        this(new SolicitudRepository(), new ProductoRepository(), new PrestamoService(), new ResguardoService(),
             new AuditLogRepository());
    }

    SolicitudService(SolicitudRepository repo, ProductoRepository productoRepo, PrestamoService prestamos,
                     ResguardoService resguardos, AuditLogRepository auditRepo) {
        this.repo         = repo;
        this.productoRepo = productoRepo;
        this.prestamos    = prestamos;
        this.resguardos   = resguardos;
        this.auditRepo    = auditRepo;
    }

    /** Requests need the server; in demo or offline mode there are none. */
    public static boolean disponible() {
        return !DatabaseConfig.isDemoMode() && !DatabaseConfig.isOfflineMode();
    }

    /** The administrator's inbox (empty for everyone else and without a connection). */
    public List<Solicitud> pendientes() throws SQLException {
        if (!disponible() || !com.sibim.session.Permisos.atiendeSolicitudes()) return List.of();
        return repo.findPendientes();
    }

    /** The préstamos and resguardos the áreas asked for before they stopped asking (bajas and
     *  altas are counted on their own: {@link #countPendientes(String)}). */
    public int countPendientes() throws SQLException {
        if (!disponible() || !com.sibim.session.Permisos.atiendeSolicitudes()) return 0;
        return repo.countPendientes(Solicitud.TIPO_PRESTAMO) + repo.countPendientes(Solicitud.TIPO_RESGUARDO);
    }

    /** Waiting requests of one kind ({@link Solicitud#TIPO_BAJA}…) in the administrator's inbox. */
    public int countPendientes(String tipo) throws SQLException {
        if (!disponible() || !com.sibim.session.Permisos.atiendeSolicitudes()) return 0;
        return repo.countPendientes(tipo);
    }

    // ── Solicitudes de baja ──────────────────────────────────────────────────

    /** What {@link #solicitarBaja} did: the requests sent, and the bienes that
     *  already had one in wait (nothing new is sent for those). */
    public record EnvioBaja(List<Solicitud> enviadas, List<Producto> yaEnEspera) {}

    /** "Obsoleto: ya no enciende", or just the motivo when nothing else was written. */
    public static String textoMotivo(String motivo, String detalle) {
        String m = motivo == null ? "" : motivo.trim();
        String d = detalle == null ? "" : detalle.trim();
        if (d.isEmpty()) return m;
        return "Otro".equals(m) || m.isEmpty() ? d : m + ": " + d;
    }

    /**
     * An área asks Patrimonio to dar de baja these bienes of its own, one
     * request per bien. Nothing is sent if one of them can't be asked for (not
     * the caller's, or already de baja); a bien that already has a request in
     * wait is skipped and returned in {@link EnvioBaja#yaEnEspera()}.
     */
    public EnvioBaja solicitarBaja(List<Producto> bienes, String motivo, String detalle) throws SQLException {
        if (!disponible())
            throw new IllegalStateException("La solicitud de baja necesita conexión con el servidor: "
                + "imprime el formato y entrégalo firmado a Patrimonio");
        if (com.sibim.session.Permisos.atiendeSolicitudes())
            throw new IllegalStateException("Patrimonio no se pide la baja a sí mismo: usa «Dar de baja»");
        if (bienes == null || bienes.isEmpty()) throw new IllegalArgumentException("Elige el bien que quieres dar de baja");
        if (motivo == null || motivo.isBlank()) throw new IllegalArgumentException("Elige el motivo de la baja");
        if ("Otro".equals(motivo.trim()) && (detalle == null || detalle.isBlank()))
            throw new IllegalArgumentException("Escribe cuál es el motivo de la baja");
        if (detalle != null && detalle.trim().length() > 500)
            throw new IllegalArgumentException("La descripción no puede pasar de 500 caracteres");

        // The bienes as they are now, and only the caller's (findById is scoped to its áreas).
        List<Producto> actuales = new java.util.ArrayList<>();
        for (Producto b : bienes) {
            Producto p = productoRepo.findById(b.getId()).orElse(null);
            if (p == null || !com.sibim.session.Permisos.esAreaPropia(p.getArea()))
                throw new SecurityException("Solo puedes pedir la baja de los bienes de tu área: «" + b.getNombre() + "» no es de ella");
            if (p.isDadoDeBaja())
                throw new IllegalArgumentException("«" + p.getNombre() + "» ya está dado de baja");
            actuales.add(p);
        }

        String texto = textoMotivo(motivo, detalle);
        List<Solicitud> enviadas = new java.util.ArrayList<>();
        List<Producto> yaEnEspera = new java.util.ArrayList<>();
        for (Producto p : actuales) {
            if (repo.existePendiente(p.getId(), Solicitud.TIPO_BAJA)) { yaEnEspera.add(p); continue; }
            String quien = yo();
            String responsable = p.getResguardante() != null && !p.getResguardante().isBlank() ? p.getResguardante()
                : quien != null ? quien : p.getArea();
            Solicitud s;
            try {
                s = repo.save(new Solicitud(null, Solicitud.TIPO_BAJA, p.getId(), p.getNombre(), p.getCodigo(),
                    p.getArea(), quien, null, responsable, null, texto, null,
                    Solicitud.ESTADO_PENDIENTE, null, null, null, null, null));
            } catch (SQLException e) {
                // Someone else of the área sent it at the same moment (V35's unique index).
                if ("23505".equals(e.getSQLState())) { yaEnEspera.add(p); continue; }
                throw e;
            }
            enviadas.add(s);
            auditRepo.log("solicitud", s.id(), s.productoNombre(), "crear",
                "Solicitud de baja de " + (p.getCodigo() != null ? p.getCodigo() : p.getNombre()) + " · " + texto);
        }
        return new EnvioBaja(enviadas, yaEnEspera);
    }

    /** How the baja form appends the signed formato's folio to the motivo
     *  (ProductoBajasDialog; read back in Bajas as "Solicitud"). */
    public static final String SEPARADOR_FOLIO = " · Solicitud de baja: ";

    /** The signed formato's folio written in a baja's motivo, or null. */
    public static String folioDelFormato(String motivoBaja) {
        if (motivoBaja == null) return null;
        int i = motivoBaja.indexOf(SEPARADOR_FOLIO);
        if (i < 0) return null;
        String folio = motivoBaja.substring(i + SEPARADOR_FOLIO.length()).trim();
        return folio.isEmpty() ? null : folio;
    }

    /**
     * Patrimonio received the área's signed formato de baja at Recursos
     * Materiales y Patrimonio, with this folio (or oficio). The request stays
     * in wait until the bien is given de baja or it doesn't proceed.
     */
    public void recibirFormato(String solicitudId, String folio) throws SQLException {
        if (folio == null || folio.isBlank()) throw new IllegalArgumentException("Anota el folio u oficio del formato firmado");
        if (folio.trim().length() > 100) throw new IllegalArgumentException("El folio no puede pasar de 100 caracteres");
        Solicitud s = pendiente(solicitudId);
        if (!s.esBaja()) throw new IllegalArgumentException("Solo las solicitudes de baja llevan formato firmado");
        if (!repo.recibirFormato(s.id(), folio.trim(), yo()))
            throw new IllegalStateException("Esta solicitud ya fue atendida");
        auditRepo.log("solicitud", s.id(), s.productoNombre(), "actualizar",
            "Formato de solicitud de baja recibido · folio " + folio.trim());
    }

    /**
     * The bien was given de baja (from the inbox, or straight from Bienes):
     * the área's request in wait, if there was one, is closed as attended so
     * the área sees it, and its formato counts as received with the folio the
     * baja asked for. Never fails the baja — at worst the request stays open.
     */
    public static void bajaRegistrada(String productoId, String motivoBaja, String numeroActa) {
        if (productoId == null || !disponible()) return;
        try {
            String documento = numeroActa != null && !numeroActa.isBlank() ? "Acta de baja " + numeroActa.trim()
                : "Baja registrada el " + com.sibim.util.FormatUtils.formatDate(LocalDate.now());
            new SolicitudRepository().resolverBajaDe(productoId, documento, yo(), folioDelFormato(motivoBaja));
        } catch (Exception e) {
            log.warn("No se pudo cerrar la solicitud de baja del bien {}: {}", productoId, e.getMessage());
        }
    }

    // ── Avisos de alta (8-dic-2026) ──────────────────────────────────────────

    /** What Patrimonio writes when it has looked over a bien a secretaría gave de alta. */
    public static final String REVISADO = "Revisado";

    /**
     * A secretaría gave de alta this bien: Patrimonio gets the notice, in the bell and in Bienes,
     * to look it over. Never fails the alta (the bien is already saved): at worst there is no
     * notice, and the Auditoría still says who registered it.
     */
    public static void altaRegistrada(Producto p) {
        if (p == null || p.getId() == null || !disponible() || SessionManager.isAdmin()) return;
        try {
            String quien = yo();
            String responsable = p.getResguardante() != null && !p.getResguardante().isBlank() ? p.getResguardante().trim()
                : quien != null ? quien : p.getArea();
            new SolicitudRepository().save(new Solicitud(null, Solicitud.TIPO_ALTA, p.getId(), p.getNombre(), p.getCodigo(),
                p.getArea(), quien, null, responsable, null, resumenDeAlta(p), null,
                Solicitud.ESTADO_PENDIENTE, null, null, null, null, null));
        } catch (Exception e) {
            log.warn("No se pudo avisar a Patrimonio del alta del bien {}: {}", p.getId(), e.getMessage());
        }
    }

    /** "Costo $2,320.00 · Factura A 667 · Serie SN-4471": what Patrimonio checks first. */
    static String resumenDeAlta(Producto p) {
        List<String> partes = new java.util.ArrayList<>();
        if (p.getPrecioCompra() != null) partes.add("Costo " + com.sibim.util.FormatUtils.formatCurrency(p.getPrecioCompra()));
        if (p.getNumeroFactura() != null && !p.getNumeroFactura().isBlank()) partes.add("Factura " + p.getNumeroFactura().trim());
        if (p.getNumeroSerie() != null && !p.getNumeroSerie().isBlank()) partes.add("Serie " + p.getNumeroSerie().trim());
        return partes.isEmpty() ? null : String.join(" · ", partes);
    }

    /** Patrimonio looked over the bien a secretaría gave de alta: the notice leaves the bell. */
    public void revisarAlta(String solicitudId) throws SQLException {
        Solicitud s = pendiente(solicitudId);
        if (!s.esAlta()) throw new IllegalArgumentException("Solo los avisos de alta se marcan como revisados");
        if (!repo.resolver(s.id(), Solicitud.ESTADO_APROBADA, null, REVISADO, yo()))
            throw new IllegalStateException("Este aviso ya fue revisado");
        auditRepo.log("solicitud", s.id(), s.productoNombre(), "aprobar",
            "Alta revisada · " + (s.productoCodigo() != null ? s.productoCodigo() : s.productoNombre()) + " · " + s.area());
    }

    /** All the notices of alta in wait, as revisados at once; returns how many. */
    public int revisarAltas(List<Solicitud> avisos) throws SQLException {
        int n = 0;
        for (Solicitud s : avisos) {
            if (!s.esAlta()) continue;
            try {
                revisarAlta(s.id());
                n++;
            } catch (IllegalStateException yaRevisado) {
                // Someone else marked it in the meantime.
            }
        }
        return n;
    }

    // ── Datos que proponen las áreas (V46, 17-dic-2026) ──────────────────────

    /** «Datos puestos»: what a proposal says once Patrimonio put it on the bien. */
    public static final String DATOS_PUESTOS = "Datos puestos";

    /**
     * An área writes marca, modelo, serie or color of one of its bienes: what differs from what the
     * bien has goes to Patrimonio as one solicitud. The bien doesn't change until Patrimonio puts them.
     * @return what was sent; empty when nothing differs (nothing is sent)
     */
    public Map<PropuestaDatos.Campo, String> proponerDatos(Producto bien, Map<PropuestaDatos.Campo, String> escritos)
            throws SQLException {
        if (bien == null || bien.getId() == null || escritos == null || escritos.isEmpty()) return Map.of();
        if (SessionManager.isAdmin())
            throw new IllegalStateException("Patrimonio cambia esos datos en el formulario del bien");
        DatabaseConfig.exigirServidor("Enviar datos a Patrimonio");
        Producto actual = productoRepo.findById(bien.getId()).orElse(bien);
        if (!com.sibim.session.Permisos.esAreaPropia(actual.getArea()))
            throw new SecurityException("Solo se proponen datos de los bienes de tu área");
        Map<PropuestaDatos.Campo, String> cambios = PropuestaDatos.cambios(actual, escritos);
        if (cambios.isEmpty()) return Map.of();
        String quien = yo();
        repo.save(new Solicitud(null, Solicitud.TIPO_DATOS, actual.getId(), actual.getNombre(), actual.getCodigo(),
            actual.getArea(), quien, null, quien != null ? quien : actual.getArea(), null,
            PropuestaDatos.escribir(cambios), null, Solicitud.ESTADO_PENDIENTE, null, null, null, null, null));
        auditRepo.log("solicitud", actual.getId(), actual.getNombre(), "crear",
            "Datos propuestos a Patrimonio · " + (actual.getCodigo() != null ? actual.getCodigo() : actual.getNombre())
                + " · " + PropuestaDatos.escribir(cambios).replace('\n', ' ').replace(": ", " ").trim());
        return cambios;
    }

    /** One bien with the datos its área wrote, still waiting: {@code bien} null when it is no longer
     *  in the inventory (only «No» is left). */
    public record DatosDeArea(Producto bien, List<Solicitud> propuestas) {
        public Map<PropuestaDatos.Campo, String> datos() { return PropuestaDatos.juntas(propuestas); }
        public Solicitud primera() { return propuestas.get(0); }
    }

    /** Patrimonio's list: each bien once, with all its proposals still waiting, oldest first. */
    public List<DatosDeArea> datosPorPoner() throws SQLException {
        if (!disponible() || !com.sibim.session.Permisos.atiendeSolicitudes()) return List.of();
        Map<String, List<Solicitud>> porBien = new java.util.LinkedHashMap<>();
        for (Solicitud s : repo.findPendientes())
            if (s.esDatos() && s.productoId() != null)
                porBien.computeIfAbsent(s.productoId(), k -> new java.util.ArrayList<>()).add(s);
        List<DatosDeArea> out = new java.util.ArrayList<>();
        for (var e : porBien.entrySet())
            out.add(new DatosDeArea(productoRepo.findById(e.getKey()).orElse(null), List.copyOf(e.getValue())));
        return out;
    }

    /** How many bienes have datos from their área waiting for Patrimonio (one card, however many
     *  times the área saved); 0 for an área or without connection. */
    public int bienesConDatosPorPoner() throws SQLException {
        if (!disponible() || !com.sibim.session.Permisos.atiendeSolicitudes()) return 0;
        return repo.countBienesConDatosPendientes();
    }

    /** For an área: how many of the datos it wrote Patrimonio didn't put in the last {@code dias} days (its
     *  bell lists them, with why); 0 for Patrimonio or without connection. */
    public int datosNoPuestos(int dias) throws SQLException {
        if (!disponible() || SessionManager.isAdmin()) return 0;
        java.util.Set<String> areas = SessionManager.getAccessibleAreas();
        if (areas == null || areas.isEmpty()) return 0;
        return repo.countDatosNoPuestos(areas.toArray(new String[0]), dias);
    }

    /** The datos proposed for one bien, newest first, waiting or answered; empty without connection. */
    public List<Solicitud> datosDelBien(String productoId) throws SQLException {
        if (!disponible() || productoId == null) return List.of();
        return repo.findDatosDelBien(productoId);
    }

    /**
     * Patrimonio puts on the bien what its área proposed — all its proposals still waiting, the
     * newest of each dato — through the usual save (its line in the Auditoría says what changed), and
     * every one of them is closed as «Datos puestos».
     * @return the bien as it was saved
     */
    public Producto ponerDatos(List<Solicitud> delBien) throws Exception {
        List<Solicitud> esperan = delBien.stream().filter(s -> s.esDatos() && s.isPendiente()).toList();
        if (esperan.isEmpty()) throw new IllegalStateException("Esos datos ya se atendieron");
        Solicitud una = pendiente(esperan.get(0).id());
        Producto p = productoRepo.findById(una.productoId())
            .orElseThrow(() -> new IllegalArgumentException("El bien ya no está en el inventario")).copia();
        Map<PropuestaDatos.Campo, String> datos = PropuestaDatos.juntas(esperan);
        datos.forEach((campo, valor) -> campo.poner(p, valor));
        Producto guardado = new ProductoService().save(p);
        for (Solicitud s : esperan) repo.resolver(s.id(), Solicitud.ESTADO_APROBADA, null, DATOS_PUESTOS, yo());
        auditRepo.log("solicitud", una.id(), una.productoNombre(), "aprobar",
            "Datos de " + una.area() + " puestos · " + (una.productoCodigo() != null ? una.productoCodigo() : una.productoNombre())
                + " · " + PropuestaDatos.escribir(datos).replace('\n', ' ').replace(": ", " ").trim());
        return guardado;
    }

    /** Patrimonio doesn't put them, and says why: the área reads it next to the bien. */
    public void rechazarDatos(List<Solicitud> delBien, String motivo) throws SQLException {
        if (motivo == null || motivo.isBlank())
            throw new IllegalArgumentException("Escribe por qué no: el área lo verá");
        List<Solicitud> esperan = delBien.stream().filter(s -> s.esDatos() && s.isPendiente()).toList();
        if (esperan.isEmpty()) throw new IllegalStateException("Esos datos ya se atendieron");
        Solicitud una = pendiente(esperan.get(0).id());
        for (Solicitud s : esperan) repo.resolver(s.id(), Solicitud.ESTADO_RECHAZADA, motivo.trim(), null, yo());
        auditRepo.log("solicitud", una.id(), una.productoNombre(), "rechazar",
            "Datos de " + una.area() + " no puestos · " + (una.productoCodigo() != null ? una.productoCodigo() : una.productoNombre())
                + " · " + motivo.trim());
    }

    /** What the caller's áreas have asked for, with Patrimonio's answer. */
    public List<Solicitud> deMisAreas() throws SQLException {
        if (!disponible()) return List.of();
        return repo.findDeMisAreas();
    }

    /** The áreas no longer send requests through SIBIM (see Permisos): what
     *  they need they ask of Patrimonio outside the system. What is left of
     *  this service is the inbox of requests sent before that. */
    static final String SIN_SOLICITUDES =
        "Las áreas ya no envían solicitudes por SIBIM: los préstamos y resguardos los registra "
        + "Patrimonio (administrador). Pídelos directamente a Patrimonio.";

    public Solicitud solicitarPrestamo(String productoId, String areaDestino, String responsable, String cargo,
                                       String motivo, LocalDate fechaDevolucion) throws SQLException {
        throw new SecurityException(SIN_SOLICITUDES);
    }

    public Solicitud solicitarResguardo(String productoId, String resguardante, String cargo, String observaciones)
            throws SQLException {
        throw new SecurityException(SIN_SOLICITUDES);
    }

    /** Creates the préstamo or resguardo that was asked for and returns its folio. */
    public String aprobar(String solicitudId) throws Exception {
        Solicitud s = pendiente(solicitudId);
        if (s.esBaja())
            throw new IllegalStateException("Una baja se registra con «Dar de baja»: pide el folio de la solicitud firmada");
        if (s.esAlta())
            throw new IllegalStateException("El bien ya está dado de alta: el aviso se marca «Revisado»");
        String folio;
        if (s.esPrestamo()) {
            folio = prestamos.crear(s.productoId(), s.areaDestino(), s.responsable(), s.cargo(), s.motivo(),
                s.fechaDevolucion()).getNumero();
        } else {
            Producto p = productoRepo.findById(s.productoId())
                .orElseThrow(() -> new IllegalArgumentException("El bien de la solicitud ya no existe"));
            ResguardoItem item = new ResguardoItem();
            item.setProductoId(p.getId());
            item.setProductoNombre(p.getNombre());
            item.setProductoCodigo(p.getCodigo());
            item.setArea(p.getArea());
            item.setValorUnitario(p.getValorUnitario());
            item.setNumeroSerie(p.getNumeroSerie());
            folio = resguardos.crear(s.responsable(), s.cargo(), p.getArea(), List.of(item), s.motivo()).getNumero();
        }
        repo.resolver(s.id(), Solicitud.ESTADO_APROBADA, null, folio, yo());
        auditRepo.log("solicitud", s.id(), s.productoNombre(), "aprobar",
            "Solicitud de " + s.tipoTexto().toLowerCase() + " aprobada · " + folio);
        return folio;
    }

    public void rechazar(String solicitudId, String motivo) throws SQLException {
        if (motivo == null || motivo.isBlank())
            throw new IllegalArgumentException("Escribe el motivo del rechazo: el área lo verá");
        Solicitud s = pendiente(solicitudId);
        if (!repo.resolver(s.id(), Solicitud.ESTADO_RECHAZADA, motivo.trim(), null, yo()))
            throw new IllegalStateException("Esta solicitud ya fue atendida");
        auditRepo.log("solicitud", s.id(), s.productoNombre(), "rechazar",
            "Solicitud de " + s.tipoTexto().toLowerCase() + " rechazada · " + motivo.trim());
    }

    private Solicitud pendiente(String id) throws SQLException {
        if (!com.sibim.session.Permisos.atiendeSolicitudes())
            throw new SecurityException("Solo el administrador (Patrimonio) atiende las solicitudes.");
        DatabaseConfig.exigirServidor("Atender solicitudes");
        Solicitud s = repo.findById(id);
        if (s == null) throw new IllegalArgumentException("Solicitud no encontrada");
        if (!s.isPendiente()) throw new IllegalStateException("Esta solicitud ya fue atendida");
        return s;
    }

    private static String yo() {
        Usuario u = SessionManager.getCurrentUser();
        return u != null ? u.getNombre() : null;
    }
}
