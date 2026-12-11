package com.sibim.db;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** 11-dic-2026: the errors the PCs sent in December were the network; a read then uses the PC's copy. */
class LecturaConCopiaTest {

    /** What HikariCP threw on 2-dic: «Connection is not available, request timed out after 9427ms». */
    private static SQLException sinConexion() {
        return new SQLTransientConnectionException("HikariPool-1 - Connection is not available, request timed out",
            "08001", new org.postgresql.util.PSQLException("This connection has been closed.",
                org.postgresql.util.PSQLState.CONNECTION_DOES_NOT_EXIST));
    }

    /** What pgjdbc threw on 9-dic: «An I/O error occurred while sending to the backend» ← Read timed out. */
    private static SQLException lecturaCortada() {
        return new org.postgresql.util.PSQLException("An I/O error occurred while sending to the backend.",
            org.postgresql.util.PSQLState.CONNECTION_FAILURE, new java.net.SocketTimeoutException("Read timed out"));
    }

    @Test
    void esFallaDeRed_reconoceLasDeLasPcs_yNoUnErrorDeLaConsulta() {
        assertTrue(DatabaseConfig.esFallaDeRed(sinConexion()));
        assertTrue(DatabaseConfig.esFallaDeRed(lecturaCortada()));
        assertTrue(DatabaseConfig.esFallaDeRed(new RuntimeException(new java.net.UnknownHostException("servidor"))));
        assertFalse(DatabaseConfig.esFallaDeRed(new SQLException("column \"x\" does not exist", "42703")));
        assertFalse(DatabaseConfig.esFallaDeRed(new SQLException("permission denied for table products", "42501")));
        assertFalse(DatabaseConfig.esFallaDeRed(null));
    }

    @Test
    void conServidor_noTocaLaCopia() throws Exception {
        AtomicInteger copia = new AtomicInteger();
        List<String> r = LecturaConCopia.leer("prueba", () -> List.of("del servidor"),
            () -> { copia.incrementAndGet(); return List.of("de la copia"); });
        assertEquals(List.of("del servidor"), r);
        assertEquals(0, copia.get());
    }

    @Test
    void siLaBaseNoContesta_usaLaCopiaDeEstaPc() throws Exception {
        AtomicInteger intentos = new AtomicInteger();
        List<String> r = LecturaConCopia.leer("prueba",
            () -> { intentos.incrementAndGet(); throw lecturaCortada(); },
            () -> List.of("de la copia"));
        assertEquals(List.of("de la copia"), r);
        assertEquals(1, intentos.get(), "con copia no se espera otra vez al servidor");
    }

    @Test
    void sinCopia_loIntentaOtraVez() throws Exception {
        AtomicInteger intentos = new AtomicInteger();
        List<String> r = LecturaConCopia.leer("prueba", () -> {
            if (intentos.incrementAndGet() == 1) throw sinConexion();
            return List.of("segundo intento");
        }, List::of);
        assertEquals(List.of("segundo intento"), r);

        // A copy that can't even open (another SIBIM holds it) counts as no copy.
        intentos.set(0);
        r = LecturaConCopia.leer("prueba", () -> {
            if (intentos.incrementAndGet() == 1) throw sinConexion();
            return List.of("segundo intento");
        }, () -> { throw new SQLException("No se pudo abrir el almacén offline local"); });
        assertEquals(List.of("segundo intento"), r);
    }

    @Test
    void sinCopiaYSinServidor_avisaComoAntes() {
        SQLException e = assertThrows(SQLException.class, () -> LecturaConCopia.leer("prueba",
            () -> { throw sinConexion(); }, null));
        assertEquals(1, e.getSuppressed().length, "la primera falla va con la segunda");
    }

    @Test
    void unErrorQueNoEsDeRed_noSeTapaConLaCopia() {
        AtomicInteger intentos = new AtomicInteger();
        SQLException e = assertThrows(SQLException.class, () -> LecturaConCopia.leer("prueba",
            () -> { intentos.incrementAndGet(); throw new SQLException("permission denied", "42501"); },
            () -> List.of("de la copia")));
        assertEquals("42501", e.getSQLState());
        assertEquals(1, intentos.get());
    }
}
