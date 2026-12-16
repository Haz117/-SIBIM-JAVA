package com.sibim.service;

import com.sibim.model.Producto;
import com.sibim.service.SiacorPorPoner.Candidato;
import com.sibim.service.SiacorPorPoner.Pendiente;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The claves of SIACOR's Excel that no bien has, and the bienes that look like each one. */
class SiacorPorPonerTest {

    private static Producto bien(String id, String codigo, String nombre, String serie, String persona, String costo, String clave) {
        Producto p = new Producto();
        p.setId(id); p.setCodigo(codigo); p.setNombre(nombre); p.setNumeroSerie(serie); p.setResguardante(persona);
        p.setPrecioCompra(costo == null ? null : new BigDecimal(costo)); p.setClaveSiacor(clave);
        p.setArea("Tesorería Municipal");
        return p;
    }

    private static SiacorExcel.Renglon renglon(String clave, String desc, String serie, String costo, String persona, String interno) {
        boolean laptop = desc.startsWith("LAP");
        return new SiacorExcel.Renglon(3, clave, desc, laptop ? "DELL" : "SIN MARCA", laptop ? "INSPIRON 3520" : "SIN MODELO", serie,
            costo == null ? null : new BigDecimal(costo), LocalDate.of(2023, 12, 11), persona, interno);
    }

    private static SiacorExcel.Lectura lectura(SiacorExcel.Renglon... r) { return new SiacorExcel.Lectura(List.of(r), 0, 0); }

    @Test
    void laDeSuSerie_vaPrimero_yEsClara() {
        Producto suya = bien("a", "PRES/08", "LAPTOP DELL INSPIRON 3520", "AB12CD3", "ANA PRUEBA", "22371.76", null);
        Producto otra = bien("b", "TES/42", "LAPTOP DELL INSPIRON 3520", "EF34GH5", "LUIS PRUEBA", "22371.76", null);
        var p = SiacorPorPoner.proponer(lectura(renglon("5150010045I", "LAP TOP HP", "AB12CD3", "22371.76", "MIGUEL PRUEBA", "")),
            List.of(otra, suya)).pendientes().get(0);

        assertEquals("PRES/08", p.mejor().bien().getCodigo());
        assertTrue(p.mejor().porque().contains("misma serie"));
        assertSame(p.mejor(), p.claro(Set.of()));
    }

    @Test
    void losQueYaTienenClave_noSeOfrecen_ySuClaveCuentaComoPuesta() {
        Producto conClave = bien("a", "RAST/39", "LAPTOP DELL INSPIRON 3520", "IJ56KL7", null, "22371.76", "5150010044I");
        Producto sinClave = bien("b", "PRES/08", "LAPTOP DELL INSPIRON 3520", "AB12CD3", null, "22371.76", null);
        var r = SiacorPorPoner.proponer(lectura(
            renglon("5150010044I", "LAP TOP HP", "IJ56KL7", "22371.76", "", ""),
            renglon("5150010045I", "LAP TOP HP", "AB12CD3", "22371.76", "", ""),
            renglon("5150010045I", "LAP TOP HP", "AB12CD3", "22371.76", "", "")), List.of(conClave, sinClave));

        assertEquals(1, r.yaPuestas());
        assertEquals(1, r.pendientes().size(), "la misma clave dos veces en el Excel se ofrece una vez");
        assertTrue(r.pendientes().get(0).candidatos().stream().noneMatch(c -> c.bien() == conClave));
    }

    /** 16-dic-2026: RMP/52, 40 sillas with their 40 claves; none of them is still «por poner». */
    @Test
    void lasClavesDeUnBienDeVariasPiezas_yaEstanPuestas() {
        Producto sillas = bien("a", "RMP/52", "SILLA PLEGABLE", null, null, "450.00", "5110130109I 5110130110I 5110130111I");
        Producto otra = bien("b", "RMP/53", "SILLA PLEGABLE", null, null, "450.00", null);
        var r = SiacorPorPoner.proponer(lectura(
            renglon("5110130109I", "SILLA PLEGABLE", "", "450.00", "", ""),
            renglon("5110130110I", "SILLA PLEGABLE", "", "450.00", "", ""),
            renglon("5110130111I", "SILLA PLEGABLE", "", "450.00", "", ""),
            renglon("5110130112I", "SILLA PLEGABLE", "", "450.00", "", "")), List.of(sillas, otra));

        assertEquals(3, r.yaPuestas());
        assertEquals(List.of("5110130112I"), r.pendientes().stream().map(x -> x.renglon().clave()).toList());
        assertTrue(r.pendientes().get(0).candidatos().stream().noneMatch(c -> c.bien() == sillas), "ya tiene las suyas");
    }

    @Test
    void soloPorPersonaYCosto_unaSillaNoEsUnEscritorio() {
        Producto silla = bien("a", "SOP/01", "SILLA OPERATIVA", null, "DAVID PRUEBA RUIZ", "9499.99", null);
        var p = SiacorPorPoner.proponer(lectura(renglon("5110010068I", "ESCRITORIO EN L CON UN ARCHIVERO", "SERIE 55", "9499.99",
            "DAVID PRUEBA RUIZ", "")), List.of(silla)).pendientes().get(0);

        assertTrue(p.candidatos().isEmpty());
        assertNull(p.claro(Set.of()));
    }

    @Test
    void suNumeroDeAntes_cuentaComoLaSerie() {
        Producto mesa = bien("a", "DCAT/11", "MESA DE 12 PIEZAS EN FORMA OVALADA", null, "MARTA PRUEBA", "9209", null);
        mesa.setDescripcion("Inventario anterior: SM-SC-100.");
        Producto otra = bien("b", "CCAN/13", "MESA DE 12 PIEZAS EN FORMA OVALADA", null, "MARIO PRUEBA", "1534", null);
        otra.setDescripcion("Inventario anterior: SM-CC-013.");
        var p = SiacorPorPoner.proponer(lectura(renglon("5110010022I", "MESA DE 12 PIEZAS EN FORMA OVALADA DE MADERA", "SERIE 04", "9209",
            "SOFIA PRUEBA", "SM-SC-100")), List.of(otra, mesa)).pendientes().get(0);

        assertEquals("DCAT/11", p.mejor().bien().getCodigo());
        assertTrue(p.mejor().porque().contains("su número de antes"));
        assertSame(p.mejor(), p.claro(Set.of()));
    }

    /** 15-dic-2026: four «CONJUNTO DE TRABAJO» alike got the same clave by hand; nothing tells them apart. */
    @Test
    void dosIguales_noHayClara_yHayQueElegir() {
        Producto a = bien("a", "DOP/88", "CONJUNTO DE TRABAJO PARA 4 PERSONAS", null, "ROSA PRUEBA", "38873.99", null);
        Producto b = bien("b", "DOP/100", "CONJUNTO DE TRABAJO PARA 4 PERSONAS", null, "LAURA PRUEBA", "38873.99", null);
        var p = SiacorPorPoner.proponer(lectura(renglon("5110010032I", "CONJUNTO DE TRABAJO PARA 4 PERSONAS", "SERIE 14", "38873.99",
            "RAUL PRUEBA", "SOP-1522")), List.of(a, b)).pendientes().get(0);

        assertEquals(2, p.candidatos().size());
        assertNull(p.claro(Set.of()), "dos iguales no se distinguen");
        assertTrue(SiacorPorPoner.claras(List.of(p), Set.of()).isEmpty());
    }

    /** 16-dic-2026, with the real Excel: radios alike in all (persona, costo, fecha) came out clear,
     *  though each had its own serie and SIACOR's was another. */
    @Test
    void conOtraSerie_nuncaEsClara_yVaDespues() {
        Producto otro = bien("a", "SSP/89", "LAPTOP DELL INSPIRON 3520", "RA0000CAG00000000001", "PEDRO PRUEBA LOPEZ", "22371.76", null);
        otro.setFechaAdquisicion(LocalDate.of(2023, 12, 11));
        Producto sinSerie = bien("b", "SSP/12", "LAPTOP DELL INSPIRON 3520", null, null, "22371.76", null);
        var p = SiacorPorPoner.proponer(lectura(renglon("5650140001I", "LAP TOP", "RA0000CAE11111111112", "22371.76",
            "PEDRO PRUEBA LOPEZ", "")), List.of(otro, sinSerie)).pendientes().get(0);

        Candidato c = p.candidatos().stream().filter(x -> x.bien() == otro).findFirst().orElseThrow();
        assertTrue(c.otraSerie());
        assertTrue(c.porque().contains("otra serie"));
        assertFalse(c.seguro(), "persona, costo y fecha iguales, pero su serie es otra");
        assertEquals("SSP/12", p.mejor().bien().getCodigo(), "el que no tiene serie va antes que el de otra serie");
        assertNull(p.claro(Set.of()));
    }

    @Test
    void conLaSerieCasiIgual_loDice_peroNoEsClara() {
        Producto b = bien("a", "SSPAO/286", "LAPTOP DELL INSPIRON 3520", "1C2D0000AB", "JOSE PRUEBA", "22371.76", null);
        var p = SiacorPorPoner.proponer(lectura(renglon("5150020004I", "LAP TOP", "1CZ00000AB", "22371.76", "JOSE PRUEBA", "")),
            List.of(b)).pendientes().get(0);

        assertTrue(p.mejor().porque().contains("serie casi igual"));
        assertNull(p.claro(Set.of()), "Patrimonio la compara");
        assertTrue(SiacorPorPoner.casiIgual("8CC0000BBC", "8CC0000BBD"));
        assertFalse(SiacorPorPoner.casiIgual("RA0000CAE11111111112", "RA0000CAG00000000001"));
        assertFalse(SiacorPorPoner.casiIgual("AB12CD3", "FB82SW4"), "las cortas no");
    }

    @Test
    void unBienQueYaTomoOtraClave_yaNoSeOfrece() {
        Producto a = bien("a", "PRES/08", "LAPTOP DELL INSPIRON 3520", "AB12CD3", null, "22371.76", null);
        Producto b = bien("b", "TES/42", "LAPTOP DELL INSPIRON 3520", "EF34GH5", null, "22371.76", null);
        var p = SiacorPorPoner.proponer(lectura(renglon("5150010045I", "LAP TOP HP", "AB12CD3", "22371.76", "", "")),
            List.of(a, b)).pendientes().get(0);

        List<Candidato> libres = p.libres(Set.of("a"));
        assertEquals(List.of("TES/42"), libres.stream().map(c -> c.bien().getCodigo()).toList());
        assertNull(p.claro(Set.of("a")), "la que queda no tiene su serie");
    }

    @Test
    void unBienClaroDeDosClaves_seDejaParaElegir() {
        Producto a = bien("a", "PRES/08", "LAPTOP DELL INSPIRON 3520", "AB12CD3", null, "22371.76", null);
        Pendiente una = SiacorPorPoner.proponer(lectura(renglon("5150010045I", "LAP TOP HP", "AB12CD3", "22371.76", "", "")),
            List.of(a)).pendientes().get(0);
        Pendiente otra = SiacorPorPoner.proponer(lectura(renglon("5150010099I", "LAP TOP HP", "AB12CD3", "22371.76", "", "")),
            List.of(a)).pendientes().get(0);
        Producto b = bien("b", "DJ/18", "LAPTOP DELL INSPIRON 3520", "MN78OP9", null, "22371.76", null);
        Pendiente tercera = SiacorPorPoner.proponer(lectura(renglon("5150010041I", "LAP TOP HP", "MN78OP9", "22371.76", "", "")),
            List.of(b)).pendientes().get(0);

        var claras = SiacorPorPoner.claras(List.of(una, otra, tercera), Set.of());

        assertEquals(List.of("5150010041I"), claras.stream().map(c -> c.pendiente().renglon().clave()).toList());
    }
}
