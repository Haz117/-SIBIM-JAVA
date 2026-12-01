package com.sibim.service;

import com.sibim.model.Producto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Bienes of one purchase with the same name and different costos (19-nov-2026: 23 such groups;
 * in 4 of them, 7 bienes without the IVA their twins have — the IVA was added by hand bien by
 * bien, 89 times in a week — and in others a digit typed wrong, $1,905.00 for $12,905.00).
 * Centavos of difference are the factura's unit price rounded and are left alone. What is
 * typed now is asked about before saving ({@link #alGuardar}).
 */
public final class CostoDeSuCompra {

    private CostoDeSuCompra() {}

    /** Up to this much apart, two costos are the same one rounded otherwise. */
    static final BigDecimal CENTAVOS = new BigDecimal("1.00");
    private static final BigDecimal IVA = new BigDecimal("1.16");

    /**
     * One group.
     * @param costos     each costo and how many bienes have it, the most common first
     * @param propuesto  the costo they would all take: the one with IVA, or the most common
     * @param faltaIva   the lower costo times 1.16 is the higher one
     */
    public record Grupo(String nombre, String compra, List<Producto> bienes, LinkedHashMap<BigDecimal, Long> costos,
                        BigDecimal propuesto, boolean faltaIva) {
        /** The ones that change if all take {@code costo}. */
        public List<Producto> cambian(BigDecimal costo) {
            return bienes.stream().filter(p -> p.getPrecioCompra().compareTo(costo) != 0).toList();
        }

        /** «3 × $3,180.69 · 2 × $3,689.60». */
        public String resumen() {
            return costos.entrySet().stream().map(e -> e.getValue() + " × " + com.sibim.util.FormatUtils.formatCurrency(e.getKey()))
                .collect(Collectors.joining(" · "));
        }
    }

    /** The groups, the ones missing the IVA first and then by how many bienes. */
    public static List<Grupo> grupos(List<Producto> todos) {
        List<Grupo> out = new ArrayList<>();
        for (List<Producto> compra : MismaFactura.compras(todos)) {
            Map<String, List<Producto>> porNombre = new LinkedHashMap<>();
            for (Producto p : compra) {
                if (p.getPrecioCompra() == null || p.getPrecioCompra().signum() <= 0) continue;
                String k = CalidadDatosService.claveTexto(p.getNombre());
                if (!k.isEmpty()) porNombre.computeIfAbsent(k, x -> new ArrayList<>()).add(p);
            }
            for (List<Producto> bienes : porNombre.values()) {
                Grupo g = grupo(bienes);
                if (g != null) out.add(g);
            }
            out.addAll(sinIvaConOtroNombre(compra, out));
        }
        out.sort(Comparator.comparing((Grupo g) -> !g.faltaIva()).thenComparing(g -> -g.bienes().size()));
        return out;
    }

    static Grupo grupo(List<Producto> bienes) {
        if (bienes.size() < 2) return null;
        Map<BigDecimal, Long> cuenta = new HashMap<>();
        for (Producto p : bienes) cuenta.merge(p.getPrecioCompra().setScale(2, RoundingMode.HALF_UP), 1L, Long::sum);
        if (cuenta.size() < 2) return null;
        BigDecimal min = Collections.min(cuenta.keySet()), max = Collections.max(cuenta.keySet());
        if (max.subtract(min).compareTo(CENTAVOS) <= 0) return null;
        LinkedHashMap<BigDecimal, Long> costos = cuenta.entrySet().stream()
            .sorted(Map.Entry.<BigDecimal, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
        boolean faltaIva = cuenta.size() == 2 && conIva(min).subtract(max).abs().compareTo(new BigDecimal("0.02")) <= 0;
        BigDecimal propuesto = faltaIva ? max : costos.keySet().iterator().next();
        Producto p = bienes.get(0);
        return new Grupo(Objects.requireNonNullElse(p.getNombre(), "").trim(), MismaFactura.etiqueta(p),
            List.copyOf(bienes), costos, propuesto, faltaIva);
    }

    /** The ones without the IVA whose twins have a word more or less in the name, so they were
     *  no group (1-dic-2026: 3 of the 8 in the inventory; «VENTILADOR DE TORRE…» at $1,110.40 and
     *  «VENTILADOR TORRE…» at $1,288.06 in one factura). The same kind of bien: first word alike. */
    private static List<Grupo> sinIvaConOtroNombre(List<Producto> compra, List<Grupo> yaEstan) {
        Set<Producto> vistos = Collections.newSetFromMap(new IdentityHashMap<>());
        yaEstan.stream().filter(Grupo::faltaIva).forEach(g -> vistos.addAll(g.cambian(g.propuesto())));
        Map<String, List<Producto>> sin = new LinkedHashMap<>();
        Map<String, Set<Producto>> con = new HashMap<>();
        for (Producto p : compra) {
            if (!conCosto(p) || vistos.contains(p)) continue;
            List<Producto> gemelos = compra.stream().filter(o -> o != p && conCosto(o) && leFaltaElIvaDe(p, o)).toList();
            if (gemelos.isEmpty()) continue;
            String k = CalidadDatosService.claveTexto(p.getNombre()) + "|" + p.getPrecioCompra().setScale(2, RoundingMode.HALF_UP);
            sin.computeIfAbsent(k, x -> new ArrayList<>()).add(p);
            con.computeIfAbsent(k, x -> Collections.newSetFromMap(new IdentityHashMap<>())).addAll(gemelos);
        }
        List<Grupo> out = new ArrayList<>();
        sin.forEach((k, bienes) -> {
            List<Producto> todos = new ArrayList<>(bienes);
            compra.stream().filter(con.get(k)::contains).forEach(todos::add);
            Grupo g = grupo(todos);
            if (g != null && g.faltaIva()) out.add(g);
        });
        return out;
    }

    private static boolean conCosto(Producto p) {
        return p.getPrecioCompra() != null && p.getPrecioCompra().signum() > 0;
    }

    /** {@code otro} is the same purchase and kind of bien, and costs what {@code p} does plus the IVA. */
    private static boolean leFaltaElIvaDe(Producto p, Producto otro) {
        return esElMismoCosto(conIva(p.getPrecioCompra()), otro.getPrecioCompra())
            && primeraPalabra(p).equals(primeraPalabra(otro)) && !primeraPalabra(p).isEmpty()
            && MismaFactura.mismaCompra(p, otro);
    }

    private static String primeraPalabra(Producto p) {
        return CalidadDatosService.claveTexto(p.getNombre()).split(" ")[0];
    }

    private static boolean esElMismoCosto(BigDecimal a, BigDecimal b) {
        return a.subtract(b).abs().compareTo(new BigDecimal("0.02")) <= 0;
    }

    /**
     * Before saving a bien: what those bought with it cost.
     * @param costo    the one they have
     * @param otros    the ones that have it
     * @param faltaIva it is the bien's plus the IVA
     */
    public record Aviso(BigDecimal costo, List<Producto> otros, boolean faltaIva) {}

    /** When its costo is not that of those bought with it: the same without the IVA, or another
     *  than all those of its name have. Only when this save puts it there (the costo, or the
     *  factura that says with which ones it was bought); raising all of them to the IVA from
     *  one of them is not that (MismaFactura offers it to the rest).
     *  @param antes the bien as it was, null when it is being registered */
    public static Optional<Aviso> alGuardar(Producto p, Producto antes, List<Producto> todos) {
        if (!conCosto(p) || !MismaFactura.tieneCompra(p)) return Optional.empty();
        if (antes != null && conCosto(antes) && antes.getPrecioCompra().compareTo(p.getPrecioCompra()) == 0
                && MismaFactura.etiqueta(antes).equals(MismaFactura.etiqueta(p))
                && Objects.equals(MismaFactura.uuid(antes.getFolioFiscal()), MismaFactura.uuid(p.getFolioFiscal())))
            return Optional.empty();
        List<Producto> hermanos = MismaFactura.hermanos(p, todos).stream().filter(CostoDeSuCompra::conCosto).toList();
        List<Producto> conSuIva = hermanos.stream().filter(o -> leFaltaElIvaDe(p, o)).toList();
        if (!conSuIva.isEmpty()) return Optional.of(new Aviso(conSuIva.get(0).getPrecioCompra(), conSuIva, true));
        String nombre = CalidadDatosService.claveTexto(p.getNombre());
        List<Producto> iguales = nombre.isEmpty() ? List.of()
            : hermanos.stream().filter(o -> CalidadDatosService.claveTexto(o.getNombre()).equals(nombre)).toList();
        if (iguales.isEmpty()) return Optional.empty();
        BigDecimal suyo = iguales.get(0).getPrecioCompra();
        boolean deAcuerdo = iguales.stream().allMatch(o -> o.getPrecioCompra().subtract(suyo).abs().compareTo(CENTAVOS) <= 0);
        if (!deAcuerdo || p.getPrecioCompra().subtract(suyo).abs().compareTo(CENTAVOS) <= 0) return Optional.empty();
        // It had theirs and now has another, or it is theirs plus the IVA: this one is the correction.
        if (antes != null && conCosto(antes) && antes.getPrecioCompra().subtract(suyo).abs().compareTo(CENTAVOS) <= 0) return Optional.empty();
        if (esElMismoCosto(conIva(suyo), p.getPrecioCompra())) return Optional.empty();
        return Optional.of(new Aviso(suyo, iguales, false));
    }

    static BigDecimal conIva(BigDecimal costo) {
        return costo.multiply(IVA).setScale(2, RoundingMode.HALF_UP);
    }

    /** {@code p} with {@code costo}; a valor residual that was the 15 % of the one it had follows it. */
    public static void poner(Producto p, BigDecimal costo) {
        boolean sigue = com.sibim.util.ProductoUtils.esResidualSugerido(p.getPrecioCompra(), p.getValorResidual());
        p.setPrecioCompra(costo);
        p.setPrecioVenta(costo);   // no sale price for a municipal bien, as the form saves it
        if (sigue) p.setValorResidual(com.sibim.util.ProductoUtils.residualSugerido(costo));
    }

    /** How many bienes the groups would change, each to its proposed costo. */
    public static long cuantos(List<Grupo> grupos) {
        return grupos.stream().mapToLong(g -> g.cambian(g.propuesto()).size()).sum();
    }

    /** What to save: each bien of {@code elegidos} to the costo chosen for its group. */
    public static List<EditarVarios.Renglon> renglones(Map<Grupo, BigDecimal> elegidos) {
        List<EditarVarios.Renglon> out = new ArrayList<>();
        elegidos.forEach((g, costo) -> out.addAll(EditarVarios.revisar(g.cambian(costo),
            List.of(EditarVarios.Cambio.fijo(EditarVarios.Dato.COSTO, costo)))));
        return out;
    }
}
