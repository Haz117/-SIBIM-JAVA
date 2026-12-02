package com.sibim.db.integration;

import com.sibim.model.Producto;
import com.sibim.model.Resguardo;
import com.sibim.model.ResguardoItem;
import com.sibim.model.enums.UnidadMedida;
import com.sibim.repository.ProductoRepository;
import com.sibim.repository.ResguardoRepository;
import com.sibim.service.CambioDePersona;
import com.sibim.service.CambioDePersona.Pedido;
import com.sibim.service.ResguardoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Bienes held only until whoever takes the post of the one who left arrives (2-dic-2026), against
 * PostgreSQL: one person resigns, another of the área keeps his bienes «en lo que llega la nueva
 * persona», and when that person arrives the bienes go to them and stop being temporal.
 */
class ResguardosTemporalesIntegrationTest extends IntegrationTestBase {

    private static final String AREA = "Tesorería Municipal";
    private static final String SE_VA = "PERSONA QUE SE VA", RECIBE = "PERSONA QUE LOS GUARDA", NUEVA = "PERSONA QUE LLEGA";

    private final ResguardoRepository repo = new ResguardoRepository();
    private final ResguardoService service = new ResguardoService();
    private final ProductoRepository productos = new ProductoRepository();

    @BeforeEach
    void categoria() throws Exception {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO categories (id, nombre, color) VALUES ('cat-tmp', 'Muebles de prueba', '#6366F1')")) {
            ps.executeUpdate();
        }
    }

    private Producto bien(String id, String codigo) throws Exception {
        Producto p = new Producto();
        p.setId(id); p.setNombre("SILLA " + id); p.setCodigo(codigo); p.setCategoriaId("cat-tmp");
        p.setPrecioCompra(BigDecimal.TEN); p.setPrecioVenta(BigDecimal.TEN);
        p.setStockActual(1); p.setStockMinimo(0); p.setStockMaximo(1);
        p.setUnidad(UnidadMedida.PIEZA); p.setArea(AREA);
        productos.saveOnline(p);
        return p;
    }

    private Resguardo resguardo(String quien, String cargo, Producto... bienes) throws Exception {
        Resguardo r = new Resguardo();
        r.setResguardanteNombre(quien); r.setResguardanteCargo(cargo); r.setResguardanteArea(AREA);
        r.setItems(new java.util.ArrayList<>(java.util.Arrays.stream(bienes).map(ResguardoService::renglon).toList()));
        return repo.findById(repo.saveOnline(r).getId());
    }

    private static List<String> temporales(Resguardo r) {
        return r.getItems().stream().filter(ResguardoItem::isTemporal).map(ResguardoItem::getProductoCodigo).sorted().toList();
    }

    @Test
    void renuncia_temporal_yLlegaLaPersonaNueva() throws Exception {
        Producto a = bien("a", "TES/951"), b = bien("b", "TES/952"), c = bien("c", "TES/953"), d = bien("d", "TES/954");
        Resguardo suyo = resguardo(SE_VA, "ASESOR TECNICO", a, b);
        Resguardo delQueGuarda = resguardo(RECIBE, "SECRETARIO TECNICO", c, d);

        Resguardo nuevo = service.pasarAOtraPersona(List.of(suyo), RECIBE, null, "Renuncia", true);

        // 2-dic-2026 (11:30): «que no se fusionen, que sigan quedando como encargado».
        Resguardo aparte = repo.findById(nuevo.getId());
        assertEquals(2, aparte.getItems().size(), "va aparte: lo suyo no se junta");
        assertEquals(List.of("TES/951", "TES/952"), temporales(aparte));
        assertEquals("ENCARGADO (ASESOR TECNICO)", aparte.getResguardanteCargo());
        assertEquals(SE_VA + " · ASESOR TECNICO", aparte.getItems().get(0).getTemporalDe());
        assertTrue(aparte.getObservaciones().contains("Encargado temporal: los tiene en lo que llega quien ocupe el puesto de " + SE_VA));
        Resguardo suyoSigue = repo.findById(delQueGuarda.getId());
        assertTrue(suyoSigue.isActivo(), "su propio resguardo no se toca");
        assertEquals(2, suyoSigue.getItems().size());

        Map<String, List<ResguardoService.Temporal>> grupos = ResguardoService.temporales(service.getAll());
        assertEquals(1, grupos.size());
        assertEquals(2, grupos.values().iterator().next().size());

        // Llega la persona nueva: se le pasan los dos, y dejan de ser temporales.
        CambioDePersona cp = new CambioDePersona();
        CambioDePersona.Resultado r = cp.cambiar(List.of(new Pedido(a, NUEVA), new Pedido(b, NUEVA)), "Llegó quien ocupa el puesto");
        assertEquals("CANCELADO", repo.findById(nuevo.getId()).getEstado(), "el de encargado queda vacío y se cancela");
        assertEquals(2, repo.findById(delQueGuarda.getId()).getItems().size(), "quien los guardaba se queda con lo suyo");
        Resguardo deLaNueva = repo.findById(r.hechos().get(0).entra().getId());
        assertEquals(NUEVA, deLaNueva.getResguardanteNombre());
        assertTrue(temporales(deLaNueva).isEmpty());
        assertTrue(ResguardoService.temporales(service.getAll()).isEmpty());

        cp.deshacer(r);
        assertEquals(List.of("TES/951", "TES/952"), temporales(repo.findById(nuevo.getId())), "Deshacer los regresa temporales");
    }

    @Test
    void temporal_enUnResguardoYaJunto_seSeparaComoEncargado() throws Exception {
        Producto a = bien("a", "TES/931"), b = bien("b", "TES/932"), c = bien("c", "TES/933");
        Resguardo suyo = resguardo(SE_VA, "ASESOR TECNICO", a, b);
        resguardo(RECIBE, "SECRETARIO TECNICO", c);
        Resguardo junto = repo.findById(service.pasarAOtraPersona(List.of(suyo), RECIBE, null, "Renuncia").getId());
        assertEquals(3, junto.getItems().size(), "como pasó el 1-dic: se juntaron");

        List<ResguardoItem> deQuienSeFue = junto.getItems().stream().filter(i -> !"TES/933".equals(i.getProductoCodigo())).toList();
        Resguardo encargado = service.separarComoEncargado(junto, deQuienSeFue, SE_VA + " · ASESOR TECNICO");

        assertNotEquals(junto.getId(), encargado.getId());
        assertEquals("ENCARGADO (ASESOR TECNICO)", encargado.getResguardanteCargo());
        assertEquals(List.of("TES/931", "TES/932"), temporales(encargado));
        Resguardo queda = repo.findById(junto.getId());
        assertEquals(List.of("TES/933"), queda.getItems().stream().map(ResguardoItem::getProductoCodigo).toList());
        assertTrue(queda.getObservaciones().contains("como encargado"));
        assertTrue(ResguardoService.esDeEncargado(encargado));

        // Otro más del que se fue va al mismo de encargado, no a uno nuevo; y lo suyo nunca entra ahí.
        Producto d = bien("d", "TES/934");
        resguardo(SE_VA, "ASESOR TECNICO", d);
        CambioDePersona.Resultado r = new CambioDePersona().cambiar(List.of(new Pedido(d, RECIBE)), "Renuncia", true);
        assertEquals(encargado.getId(), r.hechos().get(0).entra().getId());
        Producto propio = bien("e", "TES/935");
        propio.setResguardante(RECIBE);
        assertEquals(queda.getId(), ResguardoService.dondeVa(propio, service.getAll().stream().filter(Resguardo::isActivo).toList(),
            java.util.Set.of()).orElseThrow().getId(), "un bien suyo va a su resguardo, no al de encargado");
    }

    @Test
    void marcarYQuitarLaMarca_enUnResguardoYaHecho() throws Exception {
        Producto a = bien("a", "TES/961"), b = bien("b", "TES/962");
        Resguardo r = resguardo(RECIBE, "AUXILIAR", a, b);
        ResguardoItem primero = r.getItems().stream().filter(i -> "TES/961".equals(i.getProductoCodigo())).findFirst().orElseThrow();

        assertEquals(1, service.marcarTemporal(r, List.of(primero), SE_VA + " · ASESOR TECNICO"));
        Resguardo marcado = repo.findById(r.getId());
        assertEquals(List.of("TES/961"), temporales(marcado));
        assertNotNull(marcado.getItems().stream().filter(ResguardoItem::isTemporal).findFirst().orElseThrow().getTemporalDesde());

        // Juntarlo con otro (sin «Temporal») no le quita la marca.
        Resguardo otro = resguardo(SE_VA, "ASESOR", bien("c", "TES/963"));
        Resguardo junto = service.pasarAOtraPersona(List.of(otro), RECIBE, null, "Cambio de adscripción");
        assertEquals(List.of("TES/961"), temporales(repo.findById(junto.getId())));

        assertEquals(1, service.marcarTemporal(repo.findById(junto.getId()), List.of(primero), null));
        assertTrue(temporales(repo.findById(junto.getId())).isEmpty());
    }

    @Test
    void cambiarDePersona_temporal() throws Exception {
        Producto a = bien("a", "TES/971");
        resguardo(SE_VA, "ASESOR TECNICO", a);
        resguardo(RECIBE, "SECRETARIA", bien("b", "TES/972"));

        CambioDePersona.Resultado r = new CambioDePersona().cambiar(List.of(new Pedido(a, RECIBE)), "Renuncia", true);

        Resguardo entra = repo.findById(r.hechos().get(0).entra().getId());
        assertEquals(List.of("TES/971"), temporales(entra));
        assertEquals(1, entra.getItems().size(), "aparte de lo suyo (TES/972)");
        assertEquals("ENCARGADO (ASESOR TECNICO)", entra.getResguardanteCargo());
        assertEquals(SE_VA + " · ASESOR TECNICO", entra.getItems().stream().filter(ResguardoItem::isTemporal)
            .findFirst().orElseThrow().getTemporalDe());
        assertTrue(entra.getObservaciones().contains("temporal: en lo que llega quien ocupe el puesto"));
    }

    @Test
    void propone_deQuienEran_porSuResguardoAnteriorOPorLaNota() throws Exception {
        Producto a = bien("a", "TES/981"), b = bien("b", "TES/982");
        Resguardo suyo = resguardo(SE_VA, "ASESOR TECNICO", a);
        Resguardo nuevo = service.pasarAOtraPersona(List.of(suyo), RECIBE, null, "Renuncia");
        Resguardo junto = repo.findById(nuevo.getId());
        assertEquals(SE_VA + " · ASESOR TECNICO", service.deQuienEran(junto, junto.getItems(), service.getAll()));

        // «Cambiar de persona» vacía el resguardo de quien lo tenía: lo dice la nota del que lo recibe.
        resguardo(SE_VA, "ASESOR TECNICO", b);
        CambioDePersona.Resultado r = new CambioDePersona().cambiar(List.of(new Pedido(b, NUEVA)), "Entrega a quien lo usa");
        Resguardo entra = repo.findById(r.hechos().get(0).entra().getId());
        assertTrue(entra.getObservaciones().contains("(lo tenía " + SE_VA + ")"), entra.getObservaciones());
        assertEquals(SE_VA + " · ASESOR TECNICO", service.deQuienEran(entra, entra.getItems(), service.getAll()));
    }
}
