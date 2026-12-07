package com.sibim.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The name a person reads for a file SIBIM made, not «sibim_resguardo_5187070986004325316.pdf». */
class NombreDelArchivoTest {

    @Test
    void sinElNumeroDeWindowsNiSibim() {
        assertEquals("Resguardo", NombreDelArchivo.titulo("sibim_resguardo_5187070986004325316.pdf"));
        assertEquals("Resguardo", NombreDelArchivo.titulo("resguardo_8812733099120.pdf"));
        assertEquals("Resguardo", NombreDelArchivo.titulo("sibim-resguardo-77123311.pdf"));
        assertEquals("Inventario", NombreDelArchivo.titulo("sibim_inventario_123456789.xlsx"));
        assertEquals("Resguardo vehicular", NombreDelArchivo.titulo("sibim_resguardo_vehicular_99887766.pdf"));
    }

    @Test
    void conSusAcentosYPalabras() {
        assertEquals("Auditoría", NombreDelArchivo.titulo("sibim_auditoria_1234567.pdf"));
        assertEquals("Inventario fotográfico", NombreDelArchivo.titulo("sibim_inventario_fotografico_1234567.pdf"));
        assertEquals("Dictamen de baja en blanco", NombreDelArchivo.titulo("sibim_dictamen_baja_en_blanco_1234567.pdf"));
        assertEquals("Saldos por cuenta CONAC", NombreDelArchivo.titulo("sibim_saldos_cuenta_conac_1234567.xlsx"));
        assertEquals("Préstamos", NombreDelArchivo.titulo("sibim_prestamos_1234567.csv"));
        assertEquals("Guía rápida", NombreDelArchivo.titulo("sibim_guia_rapida_sibim_1234567.pdf"));
        assertEquals("Panel ejecutivo", NombreDelArchivo.titulo("sibim_dashboard_1234567.pdf"));
    }

    /** «TES/12» is written «TES_12» in file names; the fecha some reports add goes too. */
    @Test
    void elNumeroDelBienYSinLaFecha() {
        assertEquals("Ficha TES/12", NombreDelArchivo.titulo("sibim_ficha_TES_12_1234567.pdf"));
        assertEquals("Ficha con QR SSPAO/104", NombreDelArchivo.titulo("sibim_ficha_qr_SSPAO_104_1234567.pdf"));
        assertEquals("Dictamen de baja PRES/07", NombreDelArchivo.titulo("sibim_dictamen_baja_PRES_07_1234567.pdf"));
        assertEquals("Organigrama", NombreDelArchivo.titulo("sibim_organigrama_20261207_1234567.pdf"));
        assertEquals("Conteo físico", NombreDelArchivo.titulo("sibim_conteo_fisico__1234567.pdf"));
    }

    @Test
    void unNombreQueAlguienEscribio_seQuedaComoEsta() {
        assertEquals("Resguardo 07-12-2026", NombreDelArchivo.titulo("Resguardo 07-12-2026.pdf"));
        assertEquals("Inventario General 2026", NombreDelArchivo.titulo("Inventario General 2026.pdf"));
        assertEquals("Archivo", NombreDelArchivo.titulo("sibim-1234567890.pdf"));
    }

    @Test
    void paraGuardar_conLaFechaYSinDiagonales() {
        LocalDate hoy = LocalDate.of(2026, 12, 7);
        assertEquals("Resguardo 07-12-2026.pdf",
            NombreDelArchivo.paraGuardar(new File("sibim_resguardo_5187070986004325316.pdf"), hoy));
        assertEquals("Ficha TES-12 07-12-2026.pdf",
            NombreDelArchivo.paraGuardar(new File("sibim_ficha_TES_12_1234567.pdf"), hoy));
        assertEquals("Inventario 07-12-2026.xlsx",
            NombreDelArchivo.paraGuardar(new File("sibim_inventario_1234567.XLSX"), hoy));
    }

    @Test
    void libre_noPisaLoQueYaEstaEnLaUsb(@TempDir Path usb) throws Exception {
        assertEquals("Resguardo 07-12-2026.pdf", NombreDelArchivo.libre(usb.toFile(), "Resguardo 07-12-2026.pdf").getName());
        Files.writeString(usb.resolve("Resguardo 07-12-2026.pdf"), "x");
        assertEquals("Resguardo 07-12-2026 (2).pdf", NombreDelArchivo.libre(usb.toFile(), "Resguardo 07-12-2026.pdf").getName());
        Files.writeString(usb.resolve("Resguardo 07-12-2026 (2).pdf"), "x");
        assertEquals("Resguardo 07-12-2026 (3).pdf", NombreDelArchivo.libre(usb.toFile(), "Resguardo 07-12-2026.pdf").getName());
    }

    @Test
    void tamanoYTipo() {
        assertEquals("900 B", NombreDelArchivo.tamano(900));
        assertEquals("58 KB", NombreDelArchivo.tamano(58 * 1024 + 300));
        assertEquals("1.5 MB", NombreDelArchivo.tamano(1024 * 1024 * 3 / 2));
        assertEquals("PDF", NombreDelArchivo.tipo(new File("a.pdf")));
        assertEquals("Excel", NombreDelArchivo.tipo(new File("a.xlsx")));
        assertEquals("CSV", NombreDelArchivo.tipo(new File("a.csv")));
    }
}
