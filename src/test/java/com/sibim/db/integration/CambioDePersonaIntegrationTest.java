package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoRepository;
import com.sibim.repository.ResguardoRepository;
import com.sibim.service.CambioDePersona;
import com.sibim.service.CambioDePersona.Pedido;
import com.sibim.service.ReporteCambioResguardanteService;
import com.sibim.service.ResguardoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** One chair to another person of the same área, and two people exchanging theirs (1-dic-2026), against PostgreSQL. */
class CambioDePersonaIntegrationTest extends IntegrationTestBase {

    private static final String AREA = "Tesorería Municipal";
    private static final String ELENA = "ELENA FICTICIA UNO", ANA = "ANA EJEMPLO DOS", LUIS = "LUIS PRUEBA TRES";

    private final ResguardoRepository repo = new ResguardoRepository();
    private final ProductoRepository productos = new ProductoRepository();
    private final CambioDePersona servicio = new CambioDePersona();

    @BeforeEach
    void categoria() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES ('cat-cdp', 'Muebles de prueba', '#6366F1')")) {
            ps.executeUpdate();
        }
    }

    private Producto bien(String id, String codigo, String quien) throws Exception {
        Producto p = new Producto();
        p.setId(id); p.setNombre("SILLA " + id); p.setCodigo(codigo); p.setCategoriaId("cat-cdp");
        p.setPrecioCompra(BigDecimal.TEN); p.setPrecioVenta(BigDecimal.TEN);
        p.setStockActual(1); p.setStockMinimo(0); p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA); p.setArea(AREA); p.setResguardante(quien);
        productos.saveOnline(p);
        return p;
    }

    private Resguardo resguardo(String quien, Producto... bienes) throws Exception {
        Resguardo r = new Resguardo();
        r.setResguardanteNombre(quien); r.setResguardanteCargo("AUXILIAR"); r.setResguardanteArea(AREA);
        r.setItems(new java.util.ArrayList<>(java.util.Arrays.stream(bienes).map(ResguardoService::renglon).toList()));
        Resguardo s = repo.saveOnline(r);
        return repo.findById(s.getId());
    }

    private List<String> codigos(Resguardo r) throws Exception {
        return repo.findById(r.getId()).getItems().stream().map(i -> i.getProductoCodigo()).sorted().toList();
    }

    private String quien(Producto p) throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT resguardante FROM products WHERE id = ?")) {
            ps.setString(1, p.getId());
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getString(1); }
        }
    }

    private String estado(Resguardo r) throws Exception { return repo.findById(r.getId()).getEstado(); }

    @Test
    void unaSilla_saleDeUnResguardoYEntraAlOtro_yDeshacerLaRegresa() throws Exception {
        Producto a = bien("a", "TES/901", null), b = bien("b", "TES/902", null), c = bien("c", "TES/903", null);
        Resguardo deElena = resguardo(ELENA, a, b), deAna = resguardo(ANA, c);

        CambioDePersona.Resultado r = servicio.cambiar(List.of(new Pedido(a, "Ejemplo Dos Ana")), "Reacomodo del área");

        assertEquals(List.of("TES/902"), codigos(deElena));
        assertEquals(List.of("TES/901", "TES/903"), codigos(deAna));
        assertEquals(ANA, quien(a), "el nombre, como está en su resguardo");
        assertEquals(1, r.hechos().size());
        assertFalse(r.hechos().get(0).entraNuevo());
        assertTrue(repo.findById(deElena.getId()).getObservaciones().contains("se quitó TES/901 SILLA a (pasó a " + ANA + ", " + deAna.getNumero() + ")"),
            repo.findById(deElena.getId()).getObservaciones());
        assertTrue(repo.findById(deAna.getId()).getObservaciones().contains("(lo tenía " + ELENA + ")"));
        assertEquals(2, r.paraImprimir().size());

        File hoja = new ReporteCambioResguardanteService().exportar(r);
        assertTrue(hoja != null && hoja.length() > 1000);

        servicio.deshacer(r);
        assertEquals(List.of("TES/901", "TES/902"), codigos(deElena));
        assertEquals(List.of("TES/903"), codigos(deAna));
        assertEquals(ELENA, quien(a));
    }

    /** Both had only that one: neither resguardo is cancelled on the way. */
    @Test
    void intercambio_dosResguardosDeUnSoloBien() throws Exception {
        Producto a = bien("a", "TES/911", null), b = bien("b", "TES/912", null);
        Resguardo deElena = resguardo(ELENA, a), deAna = resguardo(ANA, b);

        CambioDePersona.Resultado r = servicio.cambiar(List.of(new Pedido(a, ANA), new Pedido(b, ELENA)), "Se intercambiaron los bienes");

        assertEquals(List.of("TES/912"), codigos(deElena));
        assertEquals(List.of("TES/911"), codigos(deAna));
        assertEquals("ACTIVO", estado(deElena));
        assertEquals("ACTIVO", estado(deAna));
        assertEquals(ANA, quien(a));
        assertEquals(ELENA, quien(b));
        servicio.deshacer(r);
        assertEquals(List.of("TES/911"), codigos(deElena));
        assertEquals(ELENA, quien(a));
    }

    @Test
    void personaSinResguardo_seLeHaceUno_yElQueSeQuedaVacioSeCancela_yDeshacerLoReactiva() throws Exception {
        Producto a = bien("a", "TES/921", null), b = bien("b", "TES/922", "OTRA PERSONA SUELTA");
        Resguardo deElena = resguardo(ELENA, a);

        CambioDePersona.Resultado r = servicio.cambiar(List.of(new Pedido(a, "LIC. " + LUIS), new Pedido(b, LUIS)), "Entrega a quien lo usa.");

        assertEquals("CANCELADO", estado(deElena));
        assertTrue(r.hechos().get(0).saleCancelado());
        Resguardo nuevo = r.hechos().get(0).entra();
        assertTrue(r.hechos().get(0).entraNuevo() && nuevo.getNumero().startsWith("RSG-"));
        assertSame(nuevo, r.hechos().get(1).entra(), "los dos en el mismo resguardo nuevo");
        assertEquals(LUIS, repo.findById(nuevo.getId()).getResguardanteNombre(), "sin el título");
        assertEquals(List.of("TES/921", "TES/922"), codigos(nuevo));
        assertTrue(repo.findById(deElena.getId()).getObservaciones().contains(nuevo.getNumero()), "la nota dice el folio nuevo");

        servicio.deshacer(r);
        assertEquals("ACTIVO", estado(deElena));
        assertEquals(List.of("TES/921"), codigos(deElena));
        assertEquals("CANCELADO", estado(nuevo));
        assertEquals("OTRA PERSONA SUELTA", quien(b), "el que no tenía resguardo, como estaba");
    }

    /** Someone else cancelled the resguardo meanwhile: nothing changes, not even the other bien. */
    @Test
    void siUnoNoSePuede_noCambiaNinguno() throws Exception {
        Producto a = bien("a", "TES/931", null), b = bien("b", "TES/932", null);
        Resguardo deElena = resguardo(ELENA, a), deAna = resguardo(ANA, b);
        var malo = new ResguardoRepository.CambioDeManos("a", "TES/931", AREA, deElena.getId(), deAna.getId(), ResguardoService.renglon(a), ANA);
        var otraArea = new ResguardoRepository.CambioDeManos("b", "TES/932", "Contraloría Municipal", deAna.getId(), deElena.getId(), ResguardoService.renglon(b), ELENA);

        assertThrows(IllegalStateException.class, () -> repo.cambiarDeManos(List.of(malo, otraArea), List.of(), java.util.Map.of(), java.util.Set.of()));
        assertEquals(List.of("TES/931"), codigos(deElena));
        assertEquals(ELENA, quien(a));

        repo.cancelarOnline(deAna.getId());
        assertThrows(IllegalStateException.class, () -> repo.cambiarDeManos(List.of(malo), List.of(), java.util.Map.of(), java.util.Set.of()));
        assertEquals(List.of("TES/931"), codigos(deElena));
    }

    @Test
    void soloPatrimonio_yConMotivo() throws Exception {
        Producto a = bien("a", "TES/941", null);
        resguardo(ELENA, a);
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(List.of(new Pedido(a, ANA)), "  "));
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiar(List.of(new Pedido(a, ELENA)), "Reacomodo"), "ya lo tiene");
        var admin = com.sibim.session.SessionManager.getCurrentUser();
        com.sibim.model.Usuario direccion = new com.sibim.model.Usuario();
        direccion.setId("d"); direccion.setNombre("Dirección"); direccion.setRol(com.sibim.model.enums.Rol.DIRECCION); direccion.setArea(AREA);
        com.sibim.session.SessionManager.setCurrentUser(direccion);
        try {
            assertThrows(SecurityException.class, () -> servicio.cambiar(List.of(new Pedido(a, ANA)), "Reacomodo"));
        } finally {
            com.sibim.session.SessionManager.setCurrentUser(admin);
        }
    }
}
