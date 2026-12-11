package com.sibim.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.Collection;

/**
 * A read that doesn't fail just because the internet hiccuped.
 *
 * 11-dic-2026: every error the PCs reported in December was the network, not SIBIM — «Error al
 * abrir el formulario» (2-dic, the categorías didn't arrive in time), «No se pudieron cargar las
 * categorías para el filtro» (9-dic), «No se pudieron cargar las bajas» (5-nov). Each PC already
 * keeps a copy of the inventory (OfflineStore, refreshed on every successful read), and SyncService
 * only switches to offline mode after it notices the outage, so a read caught in between showed an
 * error. Now, when the server doesn't answer, the read uses this PC's copy; with no copy it tries
 * once more before giving up. Any other error (a mistake in the query, a permission) goes up as
 * before: the copy is never used to hide a real problem.
 */
public final class LecturaConCopia {

    private static final Logger log = LoggerFactory.getLogger(LecturaConCopia.class);

    private LecturaConCopia() {}

    @FunctionalInterface
    public interface Lectura<T> { T leer() throws SQLException; }

    /**
     * @param que    what is read, for the log («categorías», «bienes»)
     * @param servidor the read against PostgreSQL
     * @param copia    the same from this PC's copy; empty or null = there is no copy
     */
    public static <T extends Collection<?>> T leer(String que, Lectura<T> servidor, Lectura<T> copia)
            throws SQLException {
        try {
            return servidor.leer();
        } catch (SQLException e) {
            if (!DatabaseConfig.esFallaDeRed(e)) throw e;
            T local = deLaCopia(que, copia);
            if (local != null) {
                log.warn("La base no contestó al leer {} ({}): se usó la copia de esta PC ({} renglones)",
                    que, DatabaseConfig.describirFalla(e), local.size());
                return local;
            }
            log.warn("La base no contestó al leer {} ({}); se intenta otra vez", que, DatabaseConfig.describirFalla(e));
            try {
                return servidor.leer();
            } catch (SQLException otra) {
                otra.addSuppressed(e);
                throw otra;
            }
        }
    }

    private static <T extends Collection<?>> T deLaCopia(String que, Lectura<T> copia) {
        if (copia == null) return null;
        try {
            T local = copia.leer();
            return (local == null || local.isEmpty()) ? null : local;
        } catch (SQLException | RuntimeException e) {
            log.debug("Sin copia local de {}", que, e);
            return null;
        }
    }
}
