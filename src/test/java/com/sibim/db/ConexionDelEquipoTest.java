package com.sibim.db;

import com.sibim.db.ConexionDelEquipo.Tipo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** 11-dic-2026: the installer carries the áreas' connection; a Patrimonio PC gets its own from a file
 *  on a USB (Configuración › Conexión de esta PC). Files with made-up passwords only. */
class ConexionDelEquipoTest {

    @TempDir Path dir;

    private static final String URL = "DB_URL=jdbc:postgresql://servidor.ejemplo:5432/postgres\n";

    private Path archivo(String nombre, String contenido) throws Exception {
        Path p = dir.resolve(nombre);
        Files.createDirectories(p.getParent());
        Files.writeString(p, contenido, StandardCharsets.UTF_8);
        return p;
    }

    private static String conexion(String usuario) {
        return "# comentario\n" + URL + "DB_USER=" + usuario + ".proyecto\nDB_PASSWORD=clave-de-prueba\n"
            + "DB_SSL_MODE=require\nDB_MIGRATE=false\n";
    }

    @Test
    void elTipoSaleDelUsuarioDeLaBase() {
        assertEquals(Tipo.AREAS, ConexionDelEquipo.tipo("sibim_areas.proyecto"));
        assertEquals(Tipo.PATRIMONIO, ConexionDelEquipo.tipo("sibim_app.proyecto"));
        assertEquals(Tipo.ADMINISTRACION, ConexionDelEquipo.tipo("postgres.proyecto"));
        assertEquals(Tipo.ADMINISTRACION, ConexionDelEquipo.tipo(null));
        assertEquals(Tipo.PATRIMONIO, Tipo.deClave("patrimonio"));
        assertNull(Tipo.deClave(null), "una PC antes de 1.0.54");
        assertNull(Tipo.deClave("otra"));
    }

    @Test
    void leeElArchivoComoLoEscribeElScript_conBomYComillas() throws Exception {
        Path p = archivo("a.env", "﻿# SIBIM\n" + URL + "DB_USER=\"sibim_app.proyecto\"\n\nDB_PASSWORD='x=y'\nsin igual\n");
        var v = ConexionDelEquipo.leer(p);
        assertEquals("jdbc:postgresql://servidor.ejemplo:5432/postgres", v.get("DB_URL"));
        assertEquals("sibim_app.proyecto", v.get("DB_USER"));
        assertEquals("x=y", v.get("DB_PASSWORD"));
        assertEquals(3, v.size());
    }

    @Test
    void soloAceptaLaConexionDePatrimonio() throws Exception {
        assertNull(ConexionDelEquipo.porQueNoEsDePatrimonio(ConexionDelEquipo.leer(archivo("p.env", conexion("sibim_app")))));
        assertTrue(ConexionDelEquipo.porQueNoEsDePatrimonio(ConexionDelEquipo.leer(archivo("ar.env", conexion("sibim_areas"))))
            .contains("de las áreas"));
        assertTrue(ConexionDelEquipo.porQueNoEsDePatrimonio(ConexionDelEquipo.leer(archivo("ad.env", conexion("postgres"))))
            .contains("administración"));
        assertTrue(ConexionDelEquipo.porQueNoEsDePatrimonio(ConexionDelEquipo.leer(archivo("s.env", "DB_USER=sibim_app.p\n")))
            .contains("DB_URL"));
        assertTrue(ConexionDelEquipo.porQueNoEsDePatrimonio(ConexionDelEquipo.leer(
            archivo("sc.env", URL + "DB_USER=sibim_app.p\n"))).contains("contraseña"));
    }

    @Test
    void usarLaDePatrimonio_laCopiaComoArchivoPropio_yReemplazaLaAnterior() throws Exception {
        Path propio = dir.resolve("appdata").resolve("SIBIM").resolve(".env");
        Path usb = archivo("usb/conexion-patrimonio.env", conexion("sibim_app"));
        assertFalse(ConexionDelEquipo.tieneArchivoPropio(propio));

        ConexionDelEquipo.usarDePatrimonio(usb, propio);
        assertTrue(ConexionDelEquipo.tieneArchivoPropio(propio));
        assertEquals(Files.readString(usb), Files.readString(propio));

        // After the password changed: the new file replaces it.
        Path nueva = archivo("usb2/conexion-patrimonio.env", conexion("sibim_app").replace("clave-de-prueba", "otra-clave"));
        ConexionDelEquipo.usarDePatrimonio(nueva, propio);
        assertEquals("otra-clave", ConexionDelEquipo.leer(propio).get("DB_PASSWORD"));
        try (var archivos = Files.list(propio.getParent())) {
            assertEquals(1, archivos.count(), "sin temporales olvidados");
        }
    }

    @Test
    void laPcDeAdministracion_noCambiaSuConexion_yUnArchivoQueNoEsDePatrimonioSeRechaza() throws Exception {
        Path propio = archivo("admin/SIBIM/.env", conexion("postgres"));
        Path usb = archivo("usb/conexion-patrimonio.env", conexion("sibim_app"));
        assertThrows(IllegalStateException.class, () -> ConexionDelEquipo.usarDePatrimonio(usb, propio));
        assertTrue(Files.readString(propio).contains("postgres"), "no se tocó");

        Path otroPropio = dir.resolve("area/SIBIM/.env");
        Path deAreas = archivo("usb/sibim.env", conexion("sibim_areas"));
        var e = assertThrows(IllegalArgumentException.class, () -> ConexionDelEquipo.usarDePatrimonio(deAreas, otroPropio));
        assertTrue(e.getMessage().startsWith("Ese archivo es la conexión de las áreas"));
        assertFalse(Files.exists(otroPropio));
    }

    @Test
    void volverAlDelInstalador_soloQuitaLaDePatrimonio() throws Exception {
        Path instalador = archivo("app/sibim.env", conexion("sibim_areas"));
        Path propio = archivo("pc/SIBIM/.env", conexion("sibim_app"));
        ConexionDelEquipo.volverAlDelInstalador(propio, instalador);
        assertFalse(Files.exists(propio));
        assertThrows(IllegalStateException.class, () -> ConexionDelEquipo.volverAlDelInstalador(propio, instalador),
            "ya usa la del instalador");

        Path admin = archivo("adm/SIBIM/.env", conexion("postgres"));
        assertThrows(IllegalStateException.class, () -> ConexionDelEquipo.volverAlDelInstalador(admin, instalador));
        assertTrue(Files.exists(admin));
        assertThrows(IllegalStateException.class, () -> ConexionDelEquipo.volverAlDelInstalador(propio, null),
            "sin instalador (desarrollo) no hay a qué volver");
    }

    @Test
    void probar_diceLaRazonSinEsperarDeMas() {
        var v = new java.util.HashMap<String, String>();
        v.put("DB_URL", "jdbc:postgresql://127.0.0.1:1/postgres");   // nobody listens on port 1
        v.put("DB_USER", "sibim_app.proyecto");
        v.put("DB_PASSWORD", "x");
        String falla = ConexionDelEquipo.probar(v);
        assertNotNull(falla);
        assertFalse(falla.isBlank());
    }
}
