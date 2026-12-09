package com.sibim.db;

import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.*;

/** The server's door, read from the DB_URL of the .env (9-dic-2026: SyncService knocks on it while offline). */
class DatabaseConfigDireccionTest {

    private static String hostYPuerto(String url) {
        InetSocketAddress d = DatabaseConfig.direccionDe(url);
        return d == null ? null : d.getHostString() + " " + d.getPort();
    }

    @Test
    void seLeeDelDbUrl() {
        assertEquals("aws-0-us-east-1.pooler.supabase.com 5432",
            hostYPuerto("jdbc:postgresql://aws-0-us-east-1.pooler.supabase.com:5432/postgres"));
        assertEquals("localhost 5432", hostYPuerto("jdbc:postgresql://localhost/sibim"));
        assertEquals("::1 6543", hostYPuerto("jdbc:postgresql://[::1]:6543/sibim?sslmode=require"));
        assertEquals("h1 5433", hostYPuerto("jdbc:postgresql://h1:5433,h2:5434/sibim"));
        assertNull(hostYPuerto("no es una url"));
        assertNull(hostYPuerto(null));
    }
}
