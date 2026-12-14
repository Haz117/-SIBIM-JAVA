package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.util.OrdenCodigo;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Bienes in force with the same name and categoría and different vida útil (14-dic-2026: every
 * bien has one at last, and 27 names have two — 24 esposas at 10 años and 10 at 5). Each depreciates
 * at its own pace, so the same chair is worth more in one área than in another, and whoever audits
 * the inventory asks why. SIBIM doesn't know which is right: Patrimonio chooses, or says that they
 * are right so ({@link #claveDe}, kept in configuración) and it isn't asked again.
 */
public final class VidaUtilDeIguales {

    private VidaUtilDeIguales() {}

    /** In configuración: the groups left as they are. */
    public static final String ESTAN_BIEN = "vida_util_distinta_ok:";

    /** @param anios each vida útil and how many bienes have it, the most common first (with a tie, the longest) */
    public record Grupo(String nombre, String categoria, List<Producto> bienes, LinkedHashMap<Integer, Long> anios) {
        public List<Producto> cambian(int queda) {
            return bienes.stream().filter(p -> p.getVidaUtilAnios() != queda)
                .sorted(Comparator.comparing(p -> Objects.requireNonNullElse(p.getCodigo(), ""), OrdenCodigo.POR_CODIGO)).toList();
        }

        /** «24 con 10 años · 10 con 5 años». */
        public String resumen() {
            return anios.entrySet().stream().map(e -> e.getValue() + " con " + texto(e.getKey())).collect(Collectors.joining(" · "));
        }
    }

    public static String texto(int anios) { return anios + (anios == 1 ? " año" : " años"); }

    /** @param config the whole configuración, for the groups already left as they are */
    public static List<Grupo> grupos(List<Producto> todos, Map<String, String> config) {
        Map<String, List<Producto>> iguales = new LinkedHashMap<>();
        for (Producto p : todos) {
            if (p.getFechaBaja() != null || p.getVidaUtilAnios() == null || p.getVidaUtilAnios() <= 0) continue;
            String nombre = CalidadDatosService.claveTexto(p.getNombre());
            if (!nombre.isEmpty()) iguales.computeIfAbsent(p.getCategoriaId() + "|" + nombre, k -> new ArrayList<>()).add(p);
        }
        List<Grupo> out = new ArrayList<>();
        for (List<Producto> bienes : iguales.values()) {
            Map<Integer, Long> cuenta = bienes.stream().collect(Collectors.groupingBy(Producto::getVidaUtilAnios, Collectors.counting()));
            if (cuenta.size() < 2) continue;
            LinkedHashMap<Integer, Long> anios = cuenta.entrySet().stream()
                .sorted(Map.Entry.<Integer, Long>comparingByValue().reversed().thenComparing(Map.Entry.<Integer, Long>comparingByKey().reversed()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
            Grupo g = new Grupo(Objects.requireNonNullElse(bienes.get(0).getNombre(), "").trim(), bienes.get(0).getCategoriaNombre(),
                List.copyOf(bienes), anios);
            if (!config.containsKey(claveDe(g))) out.add(g);
        }
        out.sort(Comparator.comparing((Grupo g) -> -g.bienes().size()).thenComparing(Grupo::nombre));
        return out;
    }

    /** Where «están bien así» is kept: the name with the years it had, so another vida útil among
     *  them is asked about again. */
    public static String claveDe(Grupo g) {
        Producto p = g.bienes().get(0);
        return ESTAN_BIEN + p.getCategoriaId() + "|" + CalidadDatosService.claveTexto(p.getNombre()) + "|"
            + g.anios().keySet().stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
    }

    /** What to save: in each chosen group, the bienes that don't have the chosen vida útil. */
    public static List<EditarVarios.Renglon> renglones(Map<Grupo, Integer> elegidos) {
        List<EditarVarios.Renglon> out = new ArrayList<>();
        elegidos.forEach((g, queda) -> out.addAll(EditarVarios.revisar(g.cambian(queda),
            List.of(EditarVarios.Cambio.fijo(EditarVarios.Dato.VIDA_UTIL, queda)))));
        return out;
    }
}
