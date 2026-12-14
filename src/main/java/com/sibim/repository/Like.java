package com.sibim.repository;

import com.sibim.util.Busqueda;

import java.util.List;

/** A LIKE pattern for "contains {@code texto}": a % or _ the user typed is
 *  searched as that character, not as a wildcard ("50%" used to find every
 *  bien, and offline the same search found only the literal text). Relies on
 *  PostgreSQL's default LIKE escape character, the backslash. */
final class Like {

    private static final String CON_ACENTO = "ÁÀÄÂÃÉÈËÊÍÌÏÎÓÒÖÔÕÚÙÜÛÑÇáàäâãéèëêíìïîóòöôõúùüûñç";
    private static final String SIN_ACENTO = "AAAAAEEEEIIIIOOOOOUUUUNCaaaaaeeeeiiiiooooouuuunc";

    private Like() {}

    static String contiene(String texto) {
        return "%" + texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** {@link Busqueda#plana} in SQL. The accents are taken off before the capitals: a server
     *  without a Spanish locale leaves «Á» as it is. */
    static String plano(String expresion) {
        return "LOWER(TRANSLATE(" + expresion + ", '" + CON_ACENTO + "', '" + SIN_ACENTO + "'))";
    }

    /** Several columns as one text, each on its line so what was written doesn't match across two. */
    static String unidos(String... columnas) {
        return "CONCAT_WS(CHR(10), " + String.join(", ", columnas) + ")";
    }

    /**
     * The rule of {@link Busqueda#en} in SQL: what was written as it was written, or all its words.
     * @param texto the columns to look in ({@link #unidos})
     * @param paraPalabras the same and those that count only among several words
     */
    static String busca(Busqueda b, String texto, String paraPalabras, List<Object> params) {
        params.add(contiene(b.frase()));
        if (b.palabras().isEmpty()) return plano(texto) + " LIKE ?";
        // Taking the accents off is what costs: once per row (OFFSET 0 keeps it apart) and not
        // once per word, which took twice as long over the nine thousand lines of Auditoría.
        StringBuilder sql = new StringBuilder("EXISTS (SELECT 1 FROM (SELECT ").append(plano(paraPalabras))
            .append(" AS t OFFSET 0) b WHERE b.t LIKE ? OR (");
        for (int i = 0; i < b.palabras().size(); i++) {
            Busqueda.Palabra p = b.palabras().get(i);
            sql.append(i == 0 ? "" : " AND ").append(p.regex() != null ? "b.t ~ ?" : "b.t LIKE ?");
            params.add(p.regex() != null ? p.regex() : contiene(p.texto()));
        }
        return sql.append("))").toString();
    }

    static String busca(Busqueda b, String texto, List<Object> params) { return busca(b, texto, texto, params); }
}
