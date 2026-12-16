package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoFiltro;
import com.sibim.repository.ProductoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 9-dic-2026: «mete la clave SIACOR a los bienes» (V40), against PostgreSQL. */
class ClaveSiacorIntegrationTest extends IntegrationTestBase {

    private final ProductoRepository productos = new ProductoRepository();

    @BeforeEach
    void categoria() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES ('cat-sia', 'Muebles de prueba', '#6366F1')")) {
            ps.executeUpdate();
        }
    }

    private Producto bien(String id, String codigo, String siacor) throws Exception {
        Producto p = new Producto();
        p.setId(id); p.setNombre("ESCRITORIO " + id); p.setCodigo(codigo); p.setCategoriaId("cat-sia");
        p.setPrecioCompra(BigDecimal.TEN); p.setPrecioVenta(BigDecimal.TEN);
        p.setStockActual(1); p.setStockMinimo(0); p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA); p.setArea("Tesorería Municipal");
        p.setClaveSiacor(siacor);
        productos.saveOnline(p);
        return productos.findById(id).orElseThrow();
    }

    @Test
    void laClaveSiacorSeGuardaYSeLee() throws Exception {
        Producto p = bien("s1", "TES/980", "5110010049I");
        assertEquals("5110010049I", p.getClaveSiacor());
        p.setNombre("ESCRITORIO EJECUTIVO");
        productos.saveOnline(p);
        assertEquals("5110010049I", productos.findById("s1").orElseThrow().getClaveSiacor());
    }

    /** An older SIBIM saves the bien without the column: what it doesn't name, it doesn't erase. */
    @Test
    void guardarSinTocarlaNoLaBorra() throws Exception {
        bien("s2", "TES/981", "5110020002I");
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO products (id, nombre, codigo, categoria_id, precio_compra, precio_venta, stock_actual,"
                + " stock_minimo, stock_maximo, unidad, area) VALUES ('s2','ARCHIVERO','TES/981','cat-sia',10,10,1,0,1,'pieza',"
                + "'Tesorería Municipal') ON CONFLICT (id) DO UPDATE SET nombre = EXCLUDED.nombre")) {
            ps.executeUpdate();
        }
        assertEquals("5110020002I", productos.findById("s2").orElseThrow().getClaveSiacor());
    }

    /** 12-dic-2026: «poder modificar el número de SIACOR»: only that dato changes, and it is told in the Auditoría. */
    @Test
    void cambiarSoloLaClaveSiacor() throws Exception {
        com.sibim.model.Usuario deLaBase = com.sibim.session.SessionManager.getCurrentUser();
        com.sibim.model.Usuario direccion = new com.sibim.model.Usuario();
        direccion.setId(deLaBase.getId()); direccion.setNombre("DIRECCIÓN"); direccion.setUsername("dir-sia");
        direccion.setRol(com.sibim.model.enums.Rol.DIRECCION);
        direccion.setArea("Tesorería Municipal");
        try {
            var servicio = new com.sibim.service.ProductoService();
            Producto p = bien("s5", "TES/984", "5110010049I");
            servicio.cambiarClaveSiacor("s5", "5110010050I");
            Producto q = productos.findById("s5").orElseThrow();
            assertEquals("5110010050I", q.getClaveSiacor());
            assertEquals(List.of(p.getCodigo(), p.getNombre(), p.getArea()), List.of(q.getCodigo(), q.getNombre(), q.getArea()));
            try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                    "SELECT detalle FROM audit_log WHERE entidad_id = 's5' ORDER BY created_at DESC LIMIT 1");
                 var rs = ps.executeQuery()) {
                assertTrue(rs.next());
                assertTrue(rs.getString(1).contains("clave SIACOR (5110010049I → 5110010050I)"), rs.getString(1));
            }
            servicio.cambiarClaveSiacor("s5", " ");
            assertNull(productos.findById("s5").orElseThrow().getClaveSiacor(), "vacía: se queda sin clave");

            com.sibim.session.SessionManager.setCurrentUser(direccion);
            assertThrows(com.sibim.service.ProductoService.ValidationException.class,
                () -> servicio.cambiarClaveSiacor("s5", "5110010049I"), "solo Patrimonio");
        } finally {
            com.sibim.session.SessionManager.setCurrentUser(deLaBase);
        }
    }

    @Test
    void enBienesSeBuscaPorLaClaveSiacor() throws Exception {
        bien("s3", "TES/982", "5150010088I");
        bien("s4", "TES/983", null);
        List<Producto> hallados = productos.findPaginated(ProductoFiltro.vacio().conBusqueda("5150010088i"), 50, 0);
        assertEquals(List.of("s3"), hallados.stream().map(Producto::getId).toList());
        assertEquals(1, productos.countFiltrado(ProductoFiltro.vacio().conBusqueda("0010088")));
    }

    /** 14-dic-2026: «agrega un filtro para filtrar por los que tienen los de SIACOR». */
    @Test
    void filtrarLosQueTienenSuClaveYLosQueNo() throws Exception {
        bien("f1", "TES/990", "5110010091I");
        bien("f2", "TES/991", null);
        bien("f3", "TES/992", "  ");   // a blank one is none
        ProductoFiltro con = ProductoFiltro.vacio().conSiacor(ProductoFiltro.Siacor.CON_CLAVE);
        ProductoFiltro sin = ProductoFiltro.vacio().conSiacor(ProductoFiltro.Siacor.SIN_CLAVE);
        assertEquals(List.of("f1"), productos.findAllFiltrado(con).stream().map(Producto::getId).toList());
        assertEquals(List.of("f2", "f3"), productos.findAllFiltrado(sin).stream().map(Producto::getId).sorted().toList());
        assertEquals(1, productos.countFiltrado(con));
        assertEquals(2, productos.countFiltrado(sin));
        assertEquals(3, productos.countFiltrado(ProductoFiltro.vacio()));
        // With the other filters, and the numbers of the tabs are of those on screen.
        assertEquals(0, productos.countFiltrado(con.conBusqueda("TES/991")));
        assertEquals(1, productos.countFiltrado(sin.conBusqueda("TES/991").conArea("Tesorería Municipal")));
        assertEquals(1, productos.contarPendientes(con).de(null));
        assertEquals(1, productos.contarPendientes(con).de(ProductoFiltro.Pendiente.SIN_FOTO));
        assertEquals(2, productos.contarPendientes(sin).de(null));
    }

    /** 15-dic-2026: three laptops got, by hand, the clave of another; the filter shows the pairs. */
    @Test
    void lasRepetidasSeFiltran() throws Exception {
        bien("r1", "TES/993", "5150010041I");
        bien("r2", "TES/994", "5150010041 i");   // the same, written otherwise
        bien("r3", "TES/995", "5150010042I");
        bien("r4", "TES/996", null);
        ProductoFiltro rep = ProductoFiltro.vacio().conSiacor(ProductoFiltro.Siacor.REPETIDA);
        assertEquals(List.of("r1", "r2"), productos.findAllFiltrado(rep).stream().map(Producto::getId).sorted().toList());
        bien("r5", "TES/989", "5150010042I");
        assertEquals(List.of("r1", "r2", "r5", "r3"), productos.findPaginated(rep, 25, 0).stream().map(Producto::getId).toList(),
            "las dos de cada clave juntas");
        assertEquals(4, productos.countFiltrado(rep));
        assertEquals(java.util.Set.of("5150010041I", "5150010042I"), ProductoRepository.siacorRepetidas(productos.findAll(false)));
        assertEquals("TES/993", productos.quienTieneClaveSiacor("5150010041i", "r2").orElseThrow().codigo());
        assertTrue(productos.quienTieneClaveSiacor("5150010099I", "r3").isEmpty());
        assertEquals("r3", productos.quienTieneClaveSiacor("5150010042I", "r5").orElseThrow().id(), "la suya no cuenta");
    }

    /** One clave, one bien: putting it where another has it is refused with whose it is; «pasarla»
     *  takes it away from the other first; Deshacer leaves both as they were. */
    @Test
    void unaClaveEsDeUnSoloBien() throws Exception {
        var servicio = new com.sibim.service.ProductoService();
        Producto dj = bien("u1", "TES/997", "5150010041I");
        dj.setNumeroSerie("AB12CD3");
        productos.saveOnline(dj);
        bien("u2", "TES/998", "5150010047I");
        var e = assertThrows(com.sibim.service.ProductoService.ValidationException.class,
            () -> servicio.cambiarClaveSiacor("u2", "5150010041I"));
        assertTrue(e.getMessage().contains("ya la tiene TES/997") && e.getMessage().contains("serie AB12CD3"), e.getMessage());
        assertEquals("5150010047I", productos.findById("u2").orElseThrow().getClaveSiacor(), "no cambió");

        // The same through the whole form.
        Producto desdeElForm = productos.findById("u2").orElseThrow();
        desdeElForm.setClaveSiacor("5150010041I");
        assertThrows(com.sibim.service.ProductoService.ValidationException.class, () -> servicio.save(desdeElForm));

        servicio.pasarClaveSiacor("u2", "5150010041I", "u1");
        assertEquals("5150010041I", productos.findById("u2").orElseThrow().getClaveSiacor());
        assertNull(productos.findById("u1").orElseThrow().getClaveSiacor(), "el otro se quedó sin ella");

        var como = new java.util.LinkedHashMap<String, String>();
        como.put("u2", "5150010047I");
        como.put("u1", "5150010041I");
        servicio.volverClavesSiacor(como);
        assertEquals("5150010047I", productos.findById("u2").orElseThrow().getClaveSiacor());
        assertEquals("5150010041I", productos.findById("u1").orElseThrow().getClaveSiacor());

        // A bien that already shares one is saved with its other data as always.
        bien("u3", "TES/999", "5150010041I");
        Producto otroDato = productos.findById("u3").orElseThrow();
        otroDato.setNombre("LAPTOP DELL");
        assertDoesNotThrow(() -> servicio.save(otroDato));
    }

    /** 16-dic-2026: RMP/52 is 40 sillas plegables with 40 claves SIACOR. Each one counts: it is found,
     *  it repeats with another bien, it can't be put on another, and passing one leaves it the rest. */
    @Test
    void unBienDeVariasPiezas_tieneUnaClavePorPieza() throws Exception {
        var servicio = new com.sibim.service.ProductoService();
        bien("v1", "RMP/952", "5110130109I 5110130110I 5110130111I");
        assertEquals("RMP/952", productos.quienTieneClaveSiacor("5110130110i", "otro").orElseThrow().codigo());
        assertTrue(productos.quienTieneClaveSiacor("5110130112I", "otro").isEmpty());
        assertTrue(productos.quienTieneClaveSiacor("5110130110I", "v1").isEmpty(), "las suyas no cuentan");

        // One of its claves on another bien: both come out as repeated.
        bien("v2", "RMP/953", "5110130110I");
        ProductoFiltro rep = ProductoFiltro.vacio().conSiacor(ProductoFiltro.Siacor.REPETIDA);
        assertEquals(List.of("v1", "v2"), productos.findAllFiltrado(rep).stream().map(Producto::getId).sorted().toList());
        assertEquals(2, productos.countFiltrado(rep));
        assertEquals(java.util.Set.of("5110130110I"), ProductoRepository.siacorRepetidas(productos.findAll(false)));
        servicio.cambiarClaveSiacor("v2", null);
        assertEquals(0, productos.countFiltrado(rep));

        // Not on another one, alone or among others.
        bien("v3", "RMP/954", null);
        var e = assertThrows(com.sibim.service.ProductoService.ValidationException.class,
            () -> servicio.cambiarClaveSiacor("v3", "5110130120I 5110130111I"));
        assertTrue(e.getMessage().contains("La clave SIACOR 5110130111I ya la tiene RMP/952"), e.getMessage());

        // The first and the last: all of them, saved one space apart.
        servicio.cambiarClaveSiacor("v3", "5110130112i a 5110130114i");
        assertEquals("5110130112I 5110130113I 5110130114I", productos.findById("v3").orElseThrow().getClaveSiacor());

        // Run together through the form: saved separated.
        Producto delForm = productos.findById("v2").orElseThrow();
        delForm.setClaveSiacor("5110130115I5110130116I");
        servicio.save(delForm);
        assertEquals("5110130115I 5110130116I", productos.findById("v2").orElseThrow().getClaveSiacor());

        // «Pasársela a este»: RMP/952 keeps the other two.
        bien("v4", "RMP/955", null);
        servicio.pasarClaveSiacor("v4", "5110130109I", "v1");
        assertEquals("5110130109I", productos.findById("v4").orElseThrow().getClaveSiacor());
        assertEquals("5110130110I 5110130111I", productos.findById("v1").orElseThrow().getClaveSiacor());
    }
}
