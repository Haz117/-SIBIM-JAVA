package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.repository.AuditLogRepository;
import com.sibim.repository.ResguardoRepository;
import com.sibim.repository.ResguardoRepository.CambioDeManos;
import com.sibim.util.NombrePersona;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * One bien (or a few) to another person of the same área: the chair that was mine is now yours. Until
 * 1-dic-2026 «Cambiar resguardante» refused every bien in a resguardo in force, and it took opening the
 * resguardo, taking the bien out and making another one. Here it leaves the resguardo of who had it and
 * goes into the one its new person already has there (or a new one), all at once; its número and its área
 * stay. Two people exchanging is two of these together. What is signed is one sheet with the change
 * ({@link ReporteCambioResguardanteService}) or the whole resguardos, as Patrimonio chooses.
 */
public class CambioDePersona {

    public static final String SOLO_ADMIN = "Solo Patrimonio (administrador) cambia de persona un bien.";
    public static final List<String> MOTIVOS = List.of("Reacomodo del área", "Se intercambiaron los bienes", "Cambio de lugar",
        "Entrega a quien lo usa", "Corrección: ya lo tenía esa persona");

    /** A bien and who holds it from now on. */
    public record Pedido(Producto bien, String aQuien) {}

    /** What will be done with one: {@code sale} and {@code entra} null when there is none (then a new one is made). */
    public record Paso(Producto bien, String de, Resguardo sale, Resguardo entra, String aQuien) {}

    /** What was done. {@code renglon} is its line as it was in {@code sale}. */
    public record Hecho(Producto bien, String de, String a, Resguardo sale, ResguardoItem renglon, boolean saleCancelado,
                        Resguardo entra, boolean entraNuevo) {}

    public record Resultado(List<Hecho> hechos, String motivo, LocalDate fecha) {
        /** The resguardos that changed and are still in force, as they were before: to print them again. */
        public List<Resguardo> paraImprimir() {
            Map<String, Resguardo> out = new LinkedHashMap<>();
            for (Hecho h : hechos) {
                if (h.sale() != null && !h.saleCancelado()) out.putIfAbsent(h.sale().getId(), h.sale());
                out.putIfAbsent(h.entra().getId(), h.entra());
            }
            return List.copyOf(out.values());
        }
    }

    /** Why a bien can't change hands now (a préstamo, a comodato), or empty. */
    interface Impedimento { Optional<String> de(String productoId) throws SQLException; }
    interface Inventario { List<Producto> todos() throws SQLException; }

    private final ResguardoRepository repo;
    private final AuditLogRepository audit;
    private final Inventario inventario;
    private final Impedimento impedimento;

    public CambioDePersona() {
        this(new ResguardoRepository(), new AuditLogRepository(), () -> new ProductoService().getAll(), ProductoService::prestamoOComodato);
    }

    CambioDePersona(ResguardoRepository repo, AuditLogRepository audit, Inventario inventario, Impedimento impedimento) {
        this.repo = repo;
        this.audit = audit;
        this.inventario = inventario;
        this.impedimento = impedimento;
    }

    /** What each one would do, without doing it: what the window says before «Cambiar».
     *  @throws IllegalArgumentException saying what is wrong with one of them */
    public static List<Paso> planear(List<Pedido> pedidos, List<Resguardo> resguardos, List<Producto> inventario) {
        if (pedidos == null || pedidos.isEmpty()) throw new IllegalArgumentException("Elige al menos un bien");
        List<Resguardo> vigentes = resguardos.stream().filter(Resguardo::isActivo).toList();
        Set<String> vehiculos = ResguardoService.vehiculos(inventario);
        Set<String> vistos = new HashSet<>();
        List<Paso> out = new ArrayList<>();
        for (Pedido p : pedidos) {
            Producto b = p.bien();
            String cual = Objects.requireNonNullElse(b.getCodigo(), "El bien");
            if (!vistos.add(b.getId())) throw new IllegalArgumentException(cual + " está dos veces");
            if (p.aQuien() == null || p.aQuien().isBlank()) throw new IllegalArgumentException("Elige a la persona que se queda con " + cual);
            if (b.getFechaBaja() != null) throw new IllegalArgumentException(cual + " está dado de baja");
            if (b.getArea() == null || b.getArea().isBlank()) throw new IllegalArgumentException(cual + " no tiene área");
            Resguardo sale = vigentes.stream().filter(r -> r.getItems() != null
                && r.getItems().stream().anyMatch(it -> b.getId().equals(it.getProductoId()))).findFirst().orElse(null);
            // The signed resguardo says who holds it.
            String de = sale != null ? sale.getResguardanteNombre() : b.getResguardante();
            Producto comoSuyo = b.copia();
            comoSuyo.setResguardante(p.aQuien());
            Resguardo entra = ResguardoService.dondeVa(comoSuyo, vigentes, vehiculos).orElse(null);
            if (entra != null && sale != null && entra.getId().equals(sale.getId())
                    || sale != null && ResguardoService.mismaPersona(de, p.aQuien()))
                throw new IllegalArgumentException(cual + " ya está en el resguardo de " + de.trim());
            String nombre = entra != null ? entra.getResguardanteNombre().trim()
                : NombrePersona.sinTitulos(p.aQuien().trim().replaceAll("\\s+", " "));
            out.add(new Paso(b, de == null || de.isBlank() ? null : de.trim(), sale, entra, nombre));
        }
        return out;
    }

    public Resultado cambiar(List<Pedido> pedidos, String motivo) throws SQLException {
        return cambiar(pedidos, motivo, false);
    }

    /** @param temporal the new person holds them only until whoever takes the post of the one who
     *                  had them arrives (2-dic-2026): their renglones go marked «Temporal» */
    public Resultado cambiar(List<Pedido> pedidos, String motivo, boolean temporal) throws SQLException {
        com.sibim.session.Permisos.exigirGestionDeDocumentos(SOLO_ADMIN);
        if (motivo == null || motivo.isBlank()) throw new IllegalArgumentException("Escribe el motivo del cambio");
        String por = motivo.trim().replaceAll("[.\\s]+$", "");
        List<Producto> todos = inventario.todos();
        Map<String, Producto> porId = new HashMap<>();
        for (Producto p : todos) porId.put(p.getId(), p);
        // As they are now, not as the window that was open had them.
        List<Pedido> ahora = new ArrayList<>();
        for (Pedido p : pedidos) {
            Producto b = porId.get(p.bien().getId());
            if (b == null) throw new IllegalArgumentException(p.bien().getCodigo() + " ya no está en el inventario");
            ahora.add(new Pedido(b, p.aQuien()));
        }
        List<Resguardo> resguardos = repo.findAll();
        List<Paso> pasos = planear(ahora, resguardos, todos);
        if (temporal) {
            // As encargado: apart from what is theirs, in the one they already keep for that same
            // person, or a new one (2-dic-2026).
            List<Paso> comoEncargado = new ArrayList<>();
            for (Paso p : pasos) {
                String espera = p.sale() != null ? ResguardoService.temporalDe(p.sale()) : Objects.requireNonNullElse(p.de(), "");
                Resguardo ahi = espera.isBlank() ? null
                    : ResguardoService.deEncargado(resguardos, p.aQuien(), p.bien().getArea(), espera).orElse(null);
                comoEncargado.add(new Paso(p.bien(), p.de(), p.sale(), ahi, p.aQuien()));
            }
            pasos = comoEncargado;
        }
        for (Paso p : pasos) {
            Optional<String> no = impedimento.de(p.bien().getId());
            if (no.isPresent()) throw new IllegalArgumentException(p.bien().getCodigo() + " " + no.get());
        }

        String hoy = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        Map<String, Resguardo> nuevos = new LinkedHashMap<>();
        List<CambioDeManos> cambios = new ArrayList<>();
        Map<String, List<String>> quitados = new LinkedHashMap<>(), agregados = new LinkedHashMap<>();
        List<Object[]> hechos = new ArrayList<>();
        for (Paso p : pasos) {
            Producto b = p.bien();
            Resguardo entra = p.entra();
            boolean nuevo = entra == null;
            if (nuevo) {
                // One new resguardo per person and área; the vehicles, in one of their own.
                String clave = CalidadDatosService.clavePalabras(p.aQuien()) + "|" + b.getArea() + "|" + ReporteParqueVehicularService.esVehiculo(b)
                    + (temporal && p.sale() != null ? "|" + p.sale().getId() : "");
                entra = nuevos.computeIfAbsent(clave, k -> {
                    Resguardo r = new Resguardo();
                    r.setId(UUID.randomUUID().toString());
                    r.setResguardanteNombre(p.aQuien());
                    r.setResguardanteCargo(temporal && p.sale() != null ? ResguardoService.cargoDeEncargado(p.sale())
                        : cargoDe(p.aQuien(), resguardos));
                    r.setResguardanteArea(b.getArea());
                    r.setItems(new ArrayList<>());
                    return r;
                });
            }
            ResguardoItem suyo = p.sale() == null ? null : p.sale().getItems().stream()
                .filter(it -> b.getId().equals(it.getProductoId())).findFirst().orElse(null);
            ResguardoItem renglon = ResguardoService.renglon(b);
            if (temporal) {
                renglon.setTemporalDe(p.sale() != null ? ResguardoService.temporalDe(p.sale()) : p.de());
                renglon.setTemporalDesde(LocalDate.now());
            }
            if (nuevo) entra.getItems().add(renglon);
            cambios.add(new CambioDeManos(b.getId(), b.getCodigo(), b.getArea(), p.sale() == null ? null : p.sale().getId(),
                entra.getId(), renglon, p.aQuien()));
            if (p.sale() != null) quitados.computeIfAbsent(p.sale().getId(), k -> new ArrayList<>())
                .add(nombre(b) + " (pasó a " + p.aQuien() + (nuevo ? ", {" + entra.getId() + "}" : ", " + entra.getNumero()) + ")");
            agregados.computeIfAbsent(entra.getId(), k -> new ArrayList<>())
                .add(nombre(b) + (p.de() != null ? " (lo tenía " + p.de() + ")" : ""));
            hechos.add(new Object[]{p, entra, nuevo, suyo});
        }
        Map<String, String> notas = new LinkedHashMap<>();
        Set<String> todosLosIds = new java.util.LinkedHashSet<>(quitados.keySet());
        todosLosIds.addAll(agregados.keySet());
        for (String id : todosLosIds) {
            List<String> partes = new ArrayList<>();
            if (quitados.containsKey(id)) partes.add("se quitó " + String.join("; ", quitados.get(id)));
            if (agregados.containsKey(id)) partes.add("se agregó " + String.join("; ", agregados.get(id)));
            notas.put(id, hoy + ": " + String.join(", y ", partes) + ". Motivo: " + por
                + (temporal ? ", temporal: en lo que llega quien ocupe el puesto" : "") + ".");
        }
        Set<String> vacios = repo.cambiarDeManos(cambios, List.copyOf(nuevos.values()), notas, Set.of());
        ProductosEnMemoria.invalidar();   // products.resguardante follows the resguardo

        List<Hecho> out = new ArrayList<>();
        for (Object[] o : hechos) {
            Paso p = (Paso) o[0];
            out.add(new Hecho(p.bien(), p.de(), p.aQuien(), p.sale(), (ResguardoItem) o[3],
                p.sale() != null && vacios.contains(p.sale().getId()), (Resguardo) o[1], (Boolean) o[2]));
            FichaPublica.actualizarLuego(p.bien().getId());
        }
        anotar(out, por, resguardos, vacios);
        return new Resultado(out, por, LocalDate.now());
    }

    /** Each bien back with who had it, in the resguardo it left; a new one made for the change is left
     *  empty and cancelled. All or nothing: if one was moved again since, nothing is undone. */
    public void deshacer(Resultado r) throws SQLException {
        com.sibim.session.Permisos.exigirGestionDeDocumentos(SOLO_ADMIN);
        String hoy = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        List<CambioDeManos> cambios = new ArrayList<>();
        Map<String, List<String>> vuelven = new LinkedHashMap<>(), salen = new LinkedHashMap<>();
        Set<String> reactivar = new HashSet<>();
        for (Hecho h : r.hechos()) {
            Producto b = h.bien();
            ResguardoItem renglon = h.renglon() != null ? h.renglon() : ResguardoService.renglon(b);
            cambios.add(new CambioDeManos(b.getId(), b.getCodigo(), b.getArea(), h.entra().getId(),
                h.sale() == null ? null : h.sale().getId(), renglon, h.de()));
            salen.computeIfAbsent(h.entra().getId(), k -> new ArrayList<>()).add(b.getCodigo());
            if (h.sale() != null) {
                vuelven.computeIfAbsent(h.sale().getId(), k -> new ArrayList<>()).add(b.getCodigo());
                if (h.saleCancelado()) reactivar.add(h.sale().getId());
            }
        }
        Map<String, String> notas = new LinkedHashMap<>();
        Set<String> ids = new java.util.LinkedHashSet<>(salen.keySet());
        ids.addAll(vuelven.keySet());
        for (String id : ids) {
            List<String> partes = new ArrayList<>();
            if (vuelven.containsKey(id)) partes.add("regresó " + String.join(", ", vuelven.get(id)));
            if (salen.containsKey(id)) partes.add("salió " + String.join(", ", salen.get(id)));
            notas.put(id, hoy + ": " + String.join(" y ", partes) + " (se deshizo el cambio de persona).");
        }
        repo.cambiarDeManos(cambios, List.of(), notas, reactivar);
        ProductosEnMemoria.invalidar();
        for (Hecho h : r.hechos()) {
            FichaPublica.actualizarLuego(h.bien().getId());
            audit.log("producto", h.bien().getId(), h.bien().getNombre(), "actualizar", cambioDelBien(h.bien(), h.a(), h.de())
                + " · se deshizo el cambio de persona");
        }
    }

    private void anotar(List<Hecho> hechos, String motivo, List<Resguardo> resguardos, Set<String> vacios) {
        Map<String, List<String>> quita = new LinkedHashMap<>(), agrega = new LinkedHashMap<>();
        Map<String, Resguardo> cual = new LinkedHashMap<>();
        Set<String> nuevos = new HashSet<>();
        for (Hecho h : hechos) {
            String b = nombre(h.bien());
            if (h.sale() != null) {
                cual.put(h.sale().getId(), h.sale());
                quita.computeIfAbsent(h.sale().getId(), k -> new ArrayList<>()).add(b + " (pasó a " + h.a() + ")");
            }
            cual.put(h.entra().getId(), h.entra());
            agrega.computeIfAbsent(h.entra().getId(), k -> new ArrayList<>()).add(b + (h.de() != null ? " (lo tenía " + h.de() + ")" : ""));
            if (h.entraNuevo()) nuevos.add(h.entra().getId());
            audit.log("producto", h.bien().getId(), h.bien().getNombre(), "actualizar", cambioDelBien(h.bien(), h.de(), h.a()));
        }
        for (Resguardo r : cual.values()) {
            List<String> partes = new ArrayList<>();
            if (quita.containsKey(r.getId())) partes.add("se quitó " + String.join("; ", quita.get(r.getId())));
            if (agrega.containsKey(r.getId())) partes.add("se agregó " + String.join("; ", agrega.get(r.getId())));
            boolean vacio = vacios.contains(r.getId());
            audit.log("resguardo", r.getId(), r.getResguardanteNombre(),
                vacio ? "cancelar" : nuevos.contains(r.getId()) ? "crear" : "actualizar",
                "Resguardo " + r.getNumero() + ": " + String.join(", y ", partes) + " · " + motivo
                    + (vacio ? ". Era su último bien: el resguardo quedó cancelado." : ""));
        }
    }

    /** As {@link ProductoService} writes what changed in a bien: it reads in its historial. */
    private static String cambioDelBien(Producto b, String de, String a) {
        return "Datos del bien actualizados · número " + b.getCodigo() + " · " + b.getArea() + " · Cambió: resguardante ("
            + (de == null ? "sin dato" : de) + " → " + (a == null ? "sin dato" : a) + ")";
    }

    /** «TES/12 SILLA SECRETARIAL». */
    private static String nombre(Producto b) {
        return Objects.requireNonNullElse(b.getCodigo(), "") + (b.getNombre() != null ? " " + b.getNombre().trim() : "");
    }

    /** What their newest resguardo says of their cargo. */
    private static String cargoDe(String persona, List<Resguardo> resguardos) {
        return resguardos.stream()
            .filter(r -> r.getResguardanteCargo() != null && !r.getResguardanteCargo().isBlank()
                && ResguardoService.mismaPersona(r.getResguardanteNombre(), persona))
            .max(Comparator.comparing(Resguardo::getCreadoEn, Comparator.nullsFirst(Comparator.naturalOrder())))
            .map(r -> r.getResguardanteCargo().trim()).orElse(null);
    }
}
