package com.sibim.controller;

import com.sibim.repository.ProductoRepository.CategoriaValor;
import com.sibim.util.EscalaTexto;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Reportes › Gráficas del período as Patrimonio chose them (7-dic-2026, sample C). */
class GraficasDelPeriodoTest {

    private static final PseudoClass FOCO = PseudoClass.getPseudoClass("foco");

    @BeforeAll
    static void arrancarFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException yaArrancado) { /* ok */ }
    }

    private static <T> T enFx(Callable<T> c) throws Exception {
        var listo = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try { listo.complete(c.call()); } catch (Throwable t) { listo.completeExceptionally(t); }
        });
        return listo.get(60, TimeUnit.SECONDS);
    }

    private static CategoriaValor cat(String nombre, double valor) {
        return new CategoriaValor(nombre, BigDecimal.valueOf(valor));
    }

    private static final List<CategoriaValor> NUEVE = List.of(
        cat("Vehículos y Equipo Terrestre", 71_200_000), cat("Maquinaria y Equipo de Construcción", 13_400_000),
        cat("Cámaras Fotográficas y de Video", 9_300_000), cat("Equipo de Cómputo y TI", 6_000_000),
        cat("Muebles de Oficina y Estantería", 4_200_000), cat("Otros Mobiliarios", 2_600_000),
        cat("Equipo de Defensa y Seguridad", 2_300_000), cat("Herramientas", 1_600_000), cat("Otros Equipos", 1_300_000));

    /** Twelve áreas, the last one without área, largest first as the query returns them. */
    private static GraficasDelPeriodo.Datos datos() {
        LinkedHashMap<String, Long> areas = new LinkedHashMap<>();
        String[] nombres = {"Seguridad Pública — C-2", "Obras Públicas", "Archivo Municipal", "Bibliotecas", "Parque Municipal",
            "Patrimonio", "Presidencia", "Cultura", "Servicios Municipales", "Catastro", "Tesorería Municipal", "Sin área"};
        long[] cuantos = {317, 177, 134, 117, 103, 77, 73, 71, 62, 56, 57, 5};
        for (int i = 0; i < nombres.length; i++) areas.put(nombres[i], cuantos[i]);
        return new GraficasDelPeriodo.Datos(areas, NUEVE);
    }

    private static GraficasDelPeriodo armada(boolean veValores, double ancho, List<String> areasVistas, List<String> categoriasVistas) {
        GraficasDelPeriodo g = new GraficasDelPeriodo(veValores, areasVistas::add, categoriasVistas::add);
        Scene s = new Scene(g, ancho, 900);
        s.getStylesheets().addAll(EscalaTexto.hojas());
        g.resize(ancho, 900);
        g.mostrar(datos());
        g.applyCss();
        g.layout();
        return g;
    }

    private static void enter(Node n) {
        n.fireEvent(new KeyEvent(n, n, KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
    }

    private static List<Node> todos(Node raiz, String selector) {
        return new ArrayList<>(raiz.lookupAll(selector));
    }

    private static String texto(Node raiz, String selector) {
        return ((Label) raiz.lookup(selector)).getText();
    }

    // ── Numbers ───────────────────────────────────────────────────────────────

    @Test
    void laDona_tieneLasCincoMayoresYLasDemasEnOtras() {
        List<GraficasDelPeriodo.Rebanada> r = GraficasDelPeriodo.rebanadas(NUEVE, 5);
        assertEquals(6, r.size());
        assertEquals("Vehículos y Equipo Terrestre", r.get(0).nombre());
        GraficasDelPeriodo.Rebanada otras = r.get(5);
        assertEquals("Otras 4 categorías", otras.nombre());
        assertTrue(otras.esOtras());
        assertEquals(0, otras.valor().compareTo(BigDecimal.valueOf(7_800_000)), "2.6 + 2.3 + 1.6 + 1.3 millones");
    }

    @Test
    void conSeisCategorias_noHayOtrasDeUna_niRebanadasEnCero_niSinNombre() {
        List<CategoriaValor> seis = new ArrayList<>(NUEVE.subList(0, 5));
        seis.add(new CategoriaValor(null, BigDecimal.valueOf(500_000)));
        seis.add(cat("Sin costo", 0));
        List<GraficasDelPeriodo.Rebanada> r = GraficasDelPeriodo.rebanadas(seis, 5);
        assertEquals(6, r.size(), "seis categorías caben: «Otras 1 categorías» no dice nada");
        assertFalse(r.stream().anyMatch(GraficasDelPeriodo.Rebanada::esOtras));
        assertEquals("Sin categoría", r.get(5).nombre());
    }

    @Test
    void porcentajesEImportes_comoSeLeen() {
        assertEquals("15.3 %", GraficasDelPeriodo.porcentaje(317, 2077));
        assertEquals("64 %", GraficasDelPeriodo.porcentaje(64, 100));
        assertEquals("menos de 0.1 %", GraficasDelPeriodo.porcentaje(1, 5000));
        assertEquals("0 %", GraficasDelPeriodo.porcentaje(0, 0));
        assertEquals("$71.2 M", GraficasDelPeriodo.montoCorto(BigDecimal.valueOf(71_200_000)));
        assertEquals("$850 mil", GraficasDelPeriodo.montoCorto(BigDecimal.valueOf(850_000)));
    }

    @Test
    void unaBarraNuncaDesaparece() {
        assertEquals(1.0, GraficasDelPeriodo.proporcion(317, 317));
        assertEquals(0.012, GraficasDelPeriodo.proporcion(1, 317), "un bien junto a 317 se sigue viendo");
        assertEquals(0.0, GraficasDelPeriodo.proporcion(0, 317));
    }

    @Test
    void elSubtitulo_diceCuantasSeVen() {
        assertEquals("Las 10 con más, de 58 · clic para verlas en Bienes", GraficasDelPeriodo.subtituloAreas(58, false));
        assertEquals("Las 58, de más a menos · clic para verlas en Bienes", GraficasDelPeriodo.subtituloAreas(58, true));
        assertEquals("Las 4, de más a menos · clic para verlas en Bienes", GraficasDelPeriodo.subtituloAreas(4, false));
        assertEquals("La única con bienes · clic para verlos en Bienes", GraficasDelPeriodo.subtituloAreas(1, false));
    }

    // ── On screen ─────────────────────────────────────────────────────────────

    @Test
    void tresCifras_conElTotalDeTodasLasAreas() throws Exception {
        enFx(() -> {
            GraficasDelPeriodo g = armada(true, 1320, new ArrayList<>(), new ArrayList<>());
            List<Node> cifras = todos(g, ".graf-cifra");
            assertEquals(3, cifras.size());
            List<String> valores = cifras.stream().map(c -> ((Label) c.lookup(".graf-cifra-valor")).getText()).toList();
            assertEquals(List.of("1,249", "Seguridad Pública — C-2", "$111.9 M"), valores,
                "el total suma las 12 áreas, no solo las 10 de la lista");
            return null;
        });
    }

    @Test
    void diezAreas_yVerLasDemas_yEnterLaAbreEnBienes() throws Exception {
        List<String> abiertas = new ArrayList<>();
        enFx(() -> {
            GraficasDelPeriodo g = armada(true, 1320, abiertas, new ArrayList<>());
            assertEquals(10, todos(g, ".graf-renglon").size());
            Button ver = (Button) g.lookup(".graf-ver-todas");
            assertTrue(ver.isVisible());
            assertEquals("Ver las 12 áreas", ver.getText());
            ver.fire();
            List<Node> renglones = todos(g, ".graf-renglon");
            assertEquals(12, renglones.size());
            assertEquals("Ver solo las 10 primeras", ver.getText());

            Node primera = renglones.get(0);
            assertEquals(AccessibleRole.BUTTON, primera.getAccessibleRole());
            assertTrue(primera.isFocusTraversable(), "se llega con Tab");
            enter(primera);
            assertEquals(List.of("Seguridad Pública — C-2"), abiertas);

            Node sinArea = renglones.get(11);
            assertNotEquals(AccessibleRole.BUTTON, sinArea.getAccessibleRole(), "«Sin área» no es un filtro de Bienes");
            assertNull(sinArea.getOnMouseClicked());
            return null;
        });
    }

    @Test
    void laDona_marcaLaMayor_yElFocoSigueAlMouseYAlTeclado() throws Exception {
        List<String> abiertas = new ArrayList<>();
        enFx(() -> {
            GraficasDelPeriodo g = armada(true, 1320, new ArrayList<>(), abiertas);
            List<Node> leyenda = todos(g, ".graf-leyenda-renglon");
            assertEquals(6, leyenda.size());
            List<Node> arcos = todos(g, ".graf-rebanada");
            assertEquals(6, arcos.size());
            assertTrue(leyenda.get(0).getPseudoClassStates().contains(FOCO));
            assertTrue(arcos.get(0).getPseudoClassStates().contains(FOCO));
            assertEquals("Vehículos y Equipo Terrestre", texto(g, ".graf-dona-nombre"));
            assertEquals("63.6 %", texto(g, ".graf-dona-pct"));

            leyenda.get(1).getOnMouseEntered().handle(null);
            assertEquals("Maquinaria y Equipo de Construcción", texto(g, ".graf-dona-nombre"));
            assertEquals("12 %", texto(g, ".graf-dona-pct"));
            assertTrue(arcos.get(1).getPseudoClassStates().contains(FOCO));
            assertFalse(arcos.get(0).getPseudoClassStates().contains(FOCO), "una sola en guinda");

            arcos.get(2).getOnMouseEntered().handle(null);
            assertTrue(leyenda.get(2).getPseudoClassStates().contains(FOCO), "la rebanada marca su renglón");

            enter(leyenda.get(3));
            assertEquals(List.of("Equipo de Cómputo y TI"), abiertas);
            Node otras = leyenda.get(5);
            assertNull(otras.getOnMouseClicked(), "«Otras 4 categorías» no es una categoría de Bienes");
            assertTrue(otras.isFocusTraversable(), "pero se alcanza con Tab y dice cuáles junta");
            assertTrue(otras.getAccessibleText().contains("Otros Equipos"));
            return null;
        });
    }

    @Test
    void unArea_noVeElValor() throws Exception {
        enFx(() -> {
            GraficasDelPeriodo g = armada(false, 1320, new ArrayList<>(), new ArrayList<>());
            Node card = g.lookup("#categoriaCard");
            assertFalse(card.isVisible());
            assertFalse(card.isManaged());
            assertEquals(2, todos(g, ".graf-cifra").size(), "sin la cifra del valor");
            assertFalse(g.ladoALado(), "las áreas a todo lo ancho");
            return null;
        });
    }

    @Test
    void ladoALado_soloSiCaben() throws Exception {
        enFx(() -> {
            assertTrue(armada(true, 1320, new ArrayList<>(), new ArrayList<>()).ladoALado());
            assertFalse(armada(true, 900, new ArrayList<>(), new ArrayList<>()).ladoALado(), "a 900 una debajo de la otra");
            return null;
        });
    }

    @Test
    void sinCostos_loDiceEnVezDeUnaDonaVacia() throws Exception {
        enFx(() -> {
            GraficasDelPeriodo g = new GraficasDelPeriodo(true, x -> {}, x -> {});
            new Scene(g, 1320, 900);
            LinkedHashMap<String, Long> areas = new LinkedHashMap<>();
            areas.put("Tesorería Municipal", 4L);
            g.mostrar(new GraficasDelPeriodo.Datos(areas, List.of()));
            assertTrue(g.lookup(".graf-sin-valor").isVisible());
            assertTrue(g.lookupAll(".graf-leyenda-renglon").isEmpty());
            return null;
        });
    }
}
