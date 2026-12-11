package com.sibim.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FotosQueFaltaronTest {

    @BeforeEach void deCero() { FotosQueFaltaron.olvidar(); }

    @Test void nada_esNull() {
        assertNull(FotosQueFaltaron.tomar());
    }

    @Test void cuentaLasFotos_yNombraCadaBienUnaVez() {
        FotosQueFaltaron.anotar("DIF/03");
        FotosQueFaltaron.anotar("DIF/03");
        FotosQueFaltaron.anotar("DIF/03");
        FotosQueFaltaron.anotar("DIF/04");
        FotosQueFaltaron.anotar("DIF/04");
        FotosQueFaltaron.Faltantes f = FotosQueFaltaron.tomar();
        assertEquals(5, f.fotos());
        assertEquals(List.of("DIF/03", "DIF/04"), f.bienes());
        assertEquals("Salió sin 5 fotos de DIF/03 y DIF/04: no se pudieron descargar porque falló el internet. "
            + "Vuelve a generarlo antes de imprimirlo o guardarlo.", f.texto());
        assertNull(FotosQueFaltaron.tomar(), "después de avisar se olvida");
    }

    @Test void unaSola() {
        FotosQueFaltaron.anotar("SP/120");
        assertEquals("Salió sin 1 foto de SP/120: no se pudo descargar porque falló el internet. "
            + "Vuelve a generarlo antes de imprimirlo o guardarlo.", FotosQueFaltaron.tomar().texto());
    }

    @Test void muchosBienes_nombraTresYCuentaLosDemas() {
        for (String c : List.of("A/1", "A/2", "A/3", "A/4", "A/5")) FotosQueFaltaron.anotar(c);
        assertTrue(FotosQueFaltaron.tomar().texto().startsWith("Salió sin 5 fotos de A/1, A/2, A/3 y 2 bienes más:"));
        FotosQueFaltaron.anotar("A/1"); FotosQueFaltaron.anotar("A/2"); FotosQueFaltaron.anotar("A/3"); FotosQueFaltaron.anotar("A/4");
        assertTrue(FotosQueFaltaron.tomar().texto().contains("de A/1, A/2, A/3 y 1 bien más:"));
    }

    @Test void unBienSinNumero() {
        FotosQueFaltaron.anotar(null);
        assertEquals(List.of("un bien sin número"), FotosQueFaltaron.tomar().bienes());
    }
}
