package com.sibim.config;

/**
 * Prefijo de nomenclatura de código patrimonial por área (ej. "TICS/01").
 *
 * Cada área real del municipio (ver {@link Areas}) tiene un prefijo corto y
 * único, guardado junto al área en la tabla {@code areas} ({@link AreaCatalog}).
 * El número dentro de cada prefijo es el menor que ningún bien ha usado con
 * ese prefijo (ver ProductoService#asignarCodigo): el de un bien activo, dado
 * de baja o transferido a otra área no se vuelve a dar a otro bien.
 * Reutilizarlos confundía etiquetas, resguardos y actas impresas con el número
 * viejo (decisión del 5-nov-2026). La base guarda cada código usado en la
 * tabla {@code codigos_usados} (V34).
 *
 * La excepción (12-dic-2026): un bien borrado porque se registró por error
 * nunca existió, así que su número sale de {@code codigos_usados} y lo toma el
 * siguiente bien del área. Los números de los demás no se recorren: cada quien
 * conserva el de su etiqueta y su resguardo.
 */
public final class AreaCodigos {

    private AreaCodigos() {}

    /** @throws IllegalArgumentException si el área no es una de las áreas reales del municipio. */
    public static String prefijo(String area) {
        return Areas.catalogo().buscar(area).map(AreaCatalog.Entrada::prefijo)
            .orElseThrow(() -> new IllegalArgumentException("Área sin prefijo de nomenclatura asignado: " + area));
    }

    public static boolean tienePrefijo(String area) {
        return area != null && Areas.catalogo().buscar(area).isPresent();
    }

    /** El menor número que no está en {@code codigosUsados} con el prefijo de
     *  {@code area}, formateado "PREF/NN". Como un número usado no sale de esa
     *  lista, el único hueco que se rellena es el que dejó un bien borrado por
     *  error (o uno que nadie ha tenido); sin huecos, es el que sigue al más
     *  alto. Única implementación de la regla — quien la llame solo decide de
     *  dónde salen los códigos usados (los bienes activos y dados de baja más
     *  los que ya no tiene ningún bien: una consulta dentro de su transacción,
     *  o el almacén local). Los códigos con sufijo no numérico (datos
     *  heredados) se ignoran. */
    public static String siguienteCodigo(String area, Iterable<String> codigosUsados) {
        String inicio = prefijo(area) + "/";
        java.util.Set<Integer> usados = new java.util.HashSet<>();
        for (String codigo : codigosUsados) {
            // Sin distinguir mayúsculas, como la validación de código repetido:
            // un "sgm/01" capturado a mano también ocupa el 01.
            if (codigo == null || !codigo.regionMatches(true, 0, inicio, 0, inicio.length())) continue;
            try { usados.add(Integer.parseInt(codigo.substring(inicio.length()).trim())); }
            catch (NumberFormatException ignored) { /* código heredado sin número */ }
        }
        int libre = 1;
        while (usados.contains(libre)) libre++;
        return inicio + String.format("%02d", libre);
    }

    /** {@code codigos} más todos los números por debajo del más alto de cada
     *  prefijo. Una PC sin conexión no tiene {@code codigos_usados}: un hueco
     *  en su copia puede ser el número de un bien transferido hace tiempo o el
     *  de uno borrado por error, y solo el servidor sabe cuál. Así, sin
     *  conexión el siguiente es el que sigue al más alto, como siempre. */
    public static java.util.List<String> sinHuecos(Iterable<String> codigos) {
        java.util.List<String> todos = new java.util.ArrayList<>();
        java.util.Map<String, Integer> mayor = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String codigo : codigos) {
            if (codigo == null) continue;
            todos.add(codigo);
            java.util.regex.Matcher m = NUMERADO.matcher(codigo.trim());
            if (m.matches()) mayor.merge(m.group(1), Integer.parseInt(m.group(2)), Math::max);
        }
        mayor.forEach((prefijo, hasta) -> {
            for (int n = 1; n < hasta; n++) todos.add(prefijo + "/" + String.format("%02d", n));
        });
        return todos;
    }

    private static final java.util.regex.Pattern NUMERADO = java.util.regex.Pattern.compile("([^/]+)/0*([0-9]{1,6})");

    /** {@code preferido} si ningún bien activo lo tiene, si no {@link #siguienteCodigo}:
     *  un bien cuya transferencia se deshace, o que se reactiva, recupera su
     *  propio número (no es reutilizarlo: sigue siendo el mismo bien).
     *  @param codigosActivos los de los bienes activos, para ver si otro lo tiene
     *  @param codigosUsados todos los que se han usado, para el siguiente */
    public static String codigoPreferido(String area, String preferido, Iterable<String> codigosActivos,
                                         Iterable<String> codigosUsados) {
        if (preferido == null || preferido.isBlank()) return siguienteCodigo(area, codigosUsados);
        String buscado = preferido.trim();
        for (String codigo : codigosActivos)
            if (codigo != null && codigo.trim().equalsIgnoreCase(buscado)) return siguienteCodigo(area, codigosUsados);
        return buscado;
    }

    /** {@code codigo} escrito como lo escribe {@link #siguienteCodigo}
     *  ("tics/5 " → "TICS/05"), o vacío si no es PREFIJO/número de
     *  {@code area}: un código corregido a mano no sale de la nomenclatura,
     *  y "TICS/5" no convive con "TICS/05" como si fueran dos números. */
    public static java.util.Optional<String> normalizar(String area, String codigo) {
        if (codigo == null) return java.util.Optional.empty();
        String prefijo = prefijo(area);
        java.util.regex.Matcher m = java.util.regex.Pattern
            .compile(java.util.regex.Pattern.quote(prefijo) + "\\s*/\\s*0*([0-9]{1,6})", java.util.regex.Pattern.CASE_INSENSITIVE)
            .matcher(codigo.trim());
        if (!m.matches()) return java.util.Optional.empty();
        int numero = Integer.parseInt(m.group(1));
        return numero < 1 ? java.util.Optional.empty()
                          : java.util.Optional.of(prefijo + "/" + String.format("%02d", numero));
    }
}
