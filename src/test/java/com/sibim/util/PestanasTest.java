package com.sibim.util;

import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 4-dic-2026: the tabs over every list («Todos 2,981 · Sin foto 267 · …»). */
class PestanasTest {

    @BeforeAll
    static void arrancarFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException yaArrancado) { /* ok */ }
    }

    private static <T> T enFx(Callable<T> c) throws Exception {
        var listo = new CompletableFuture<T>();
        Platform.runLater(() -> {
            try { listo.complete(c.call()); } catch (Throwable t) { listo.completeExceptionally(t); }
        });
        return listo.get(10, TimeUnit.SECONDS);
    }

    private static String numero(ToggleButton t) {
        return ((Label) t.getGraphic().lookup(".pestana-numero")).getText();
    }

    @Test
    void laPrimeraElegida_siempreUna_yAvisaSoloAlHacerClic() throws Exception {
        List<String> avisos = enFx(() -> {
            List<String> a = new ArrayList<>();
            Pestanas<String> p = new Pestanas<>(new HBox());
            p.agregar(null, "mdi2v-view-list", "Todos", null, Pestanas.Tono.NORMAL)
             .agregar("POR_RECIBIR", "mdi2c-clock-outline", "Por recibir", "Lo que falta recibir", Pestanas.Tono.AVISO)
             .agregar("CANCELADOS", "mdi2c-cancel", "Cancelados", null, Pestanas.Tono.GRIS);
            p.alCambiar(a::add);
            assertNull(p.elegida(), "la primera («Todos») elegida al empezar");
            assertTrue(p.pestana(null).isSelected());
            assertEquals(List.of("pestanas"), p.caja().getStyleClass());
            assertTrue(p.pestana("POR_RECIBIR").getStyleClass().contains("pestana-aviso"));
            assertTrue(p.pestana("CANCELADOS").getStyleClass().contains("pestana-gris"));
            assertEquals("Lo que falta recibir", p.pestana("POR_RECIBIR").getTooltip().getText());

            p.pestana("POR_RECIBIR").setSelected(true);
            assertEquals("POR_RECIBIR", p.elegida());
            p.pestana("POR_RECIBIR").setSelected(false);
            assertTrue(p.pestana("POR_RECIBIR").isSelected(), "un clic en la elegida no deja ninguna");
            p.elegir("CANCELADOS");
            assertEquals("CANCELADOS", p.elegida());
            p.elegir("NO_EXISTE");
            assertEquals("CANCELADOS", p.elegida());
            return a;
        });
        assertEquals(List.of("POR_RECIBIR"), avisos, "elegir() desde el código no avisa");
    }

    @Test
    void elNumero_conSusMiles_yLaQueNoTieneSeVa() throws Exception {
        enFx(() -> {
            List<String> a = new ArrayList<>();
            Pestanas<String> p = new Pestanas<>(new HBox());
            p.agregar("TODOS", "mdi2v-view-list", "Todos", null, Pestanas.Tono.NORMAL)
             .agregar("SIN_FOTO", "mdi2c-camera-off", "Sin foto", null, Pestanas.Tono.AVISO);
            p.alCambiar(a::add);
            p.numero("TODOS", 2981);
            p.numero("SIN_FOTO", 0);
            assertEquals("2,981", numero(p.pestana("TODOS")));
            assertEquals("0", numero(p.pestana("SIN_FOTO")), "en cero sigue a la vista");
            assertEquals("Todos: 2,981", p.pestana("TODOS").getAccessibleText());

            p.pestana("SIN_FOTO").setSelected(true);
            p.numero("SIN_FOTO", null);
            assertFalse(p.pestana("SIN_FOTO").isVisible());
            assertFalse(p.pestana("SIN_FOTO").isManaged());
            assertEquals("TODOS", p.elegida(), "si se va la elegida, vuelve a la primera");
            assertEquals(List.of("SIN_FOTO", "TODOS"), a);
            return null;
        });
    }
}
