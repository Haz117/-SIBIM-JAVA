package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.model.Solicitud;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Marca, modelo, serie and color an área proposes for one of its bienes (17-dic-2026). On that day
 * 1,292 bienes had no marca, 1,437 no modelo, 1,595 no serie and 666 no color, Patrimonio typed them
 * one at a time, and the áreas, who have the bien in front of them, could not write them. The área
 * writes them in «Actualizar datos»; Patrimonio gets a solicitud de tipo «datos» and puts them with
 * one click. The bien doesn't change until then.
 *
 * <p>In the solicitud they go in {@code motivo}, one per line, as people read them: «Marca: HP».
 */
public final class PropuestaDatos {

    /** What an área may propose. */
    public enum Campo {
        MARCA("Marca", Producto::getMarca, Producto::setMarca),
        MODELO("Modelo", Producto::getModelo, Producto::setModelo),
        SERIE("Serie", Producto::getNumeroSerie, Producto::setNumeroSerie),
        COLOR("Color", Producto::getColor, Producto::setColor);

        public final String etiqueta;
        private final Function<Producto, String> leer;
        private final BiConsumer<Producto, String> poner;

        Campo(String etiqueta, Function<Producto, String> leer, BiConsumer<Producto, String> poner) {
            this.etiqueta = etiqueta;
            this.leer = leer;
            this.poner = poner;
        }

        public String de(Producto p) { return leer.apply(p); }
        public void poner(Producto p, String valor) { poner.accept(p, valor); }
    }

    private PropuestaDatos() {}

    /** As the inventory writes it: capitals, one space, nothing for «SIN SERIE», «S/N», «N/A». */
    public static String limpio(String texto) {
        String t = com.sibim.util.ProductoUtils.dato(texto);
        return t == null ? null : t.replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Whether a bien of this kind is expected to have a serie: an equipo, a vehicle, a tool — not a desk,
     *  a chair or a shelf (17-dic-2026: of the 1,595 bienes without serie, 1,059 were furniture, which has
     *  none). Unknown category: no, so nobody is asked for what may not exist. */
    public static boolean llevaSerie(Producto p) {
        String c = p == null ? null : p.getCategoriaNombre();
        if (c == null || c.isBlank()) return false;
        String n = java.text.Normalizer.normalize(c, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
            .toUpperCase(Locale.ROOT);
        return !n.startsWith("MUEBLES") && !n.contains("MOBILIARIO Y EQUIPO EDUCACIONAL") && !n.contains("ACTIVOS BIOLOGICOS");
    }

    /** An equipo without its serie: what «Sin serie» lists, in «Revisar mis bienes». */
    public static boolean faltaSerie(Producto p) {
        return llevaSerie(p) && limpio(p.getNumeroSerie()) == null;
    }

    /** What {@code escritos} changes of {@code bien}: only what was written and differs (capitals and
     *  spaces aside), in the order of {@link Campo}. */
    public static Map<Campo, String> cambios(Producto bien, Map<Campo, String> escritos) {
        Map<Campo, String> out = new EnumMap<>(Campo.class);
        if (escritos == null) return out;
        for (Campo c : Campo.values()) {
            String nuevo = limpio(escritos.get(c));
            if (nuevo == null) continue;
            String ahora = limpio(c.de(bien));
            if (!nuevo.equals(ahora)) out.put(c, nuevo);
        }
        return out;
    }

    /** «Marca: HP\nSerie: 8CC1234»: what goes in the solicitud. */
    public static String escribir(Map<Campo, String> datos) {
        StringBuilder sb = new StringBuilder();
        for (Campo c : Campo.values()) {
            String v = datos.get(c);
            if (v == null || v.isBlank()) continue;
            if (!sb.isEmpty()) sb.append('\n');
            sb.append(c.etiqueta).append(": ").append(v.trim());
        }
        return sb.toString();
    }

    /** Back from {@link #escribir}; a line it doesn't know is skipped. */
    public static Map<Campo, String> leer(String motivo) {
        Map<Campo, String> out = new EnumMap<>(Campo.class);
        if (motivo == null) return out;
        for (String linea : motivo.split("\\R")) {
            int dos = linea.indexOf(':');
            if (dos <= 0) continue;
            String nombre = linea.substring(0, dos).trim();
            String valor = linea.substring(dos + 1).trim();
            for (Campo c : Campo.values())
                if (c.etiqueta.equalsIgnoreCase(nombre) && !valor.isEmpty()) out.put(c, valor);
        }
        return out;
    }

    /** All the proposals of one bien still waiting, as one: for each dato, the newest. */
    public static Map<Campo, String> juntas(List<Solicitud> delBien) {
        Map<Campo, String> out = new EnumMap<>(Campo.class);
        delBien.stream()
            .filter(s -> s.esDatos() && s.isPendiente())
            .sorted(Comparator.comparing(Solicitud::creadoEn, Comparator.nullsFirst(Comparator.naturalOrder())))
            .forEach(s -> out.putAll(leer(s.motivo())));
        return out;
    }

    /** «Marca: — → HP · Serie: 8CC → 8CC1234»: what changes, for Patrimonio's list. */
    public static String resumen(Producto bien, Map<Campo, String> datos) {
        Map<String, String> partes = new LinkedHashMap<>();
        for (var e : datos.entrySet()) {
            String ahora = bien == null ? null : limpio(e.getKey().de(bien));
            partes.put(e.getKey().etiqueta, (ahora == null ? "—" : ahora) + " → " + e.getValue());
        }
        StringBuilder sb = new StringBuilder();
        partes.forEach((k, v) -> { if (!sb.isEmpty()) sb.append(" · "); sb.append(k).append(": ").append(v); });
        return sb.toString();
    }
}
