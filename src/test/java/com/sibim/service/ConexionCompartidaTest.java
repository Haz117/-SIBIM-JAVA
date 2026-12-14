package com.sibim.service;

import com.sibim.repository.ConexionCompartidaRepository.Cifrada;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConexionCompartidaTest {

    private static final String CONEXION = "DB_USER=sibim_app.proyecto\nDB_PASSWORD=ñandú#42\n";

    @Test
    void soloLaAbreLaContrasenaDeEsaCuenta() {
        Cifrada x = ConexionCompartida.cifrar("Jacaranda-47-azul", "u-1", CONEXION);
        assertEquals(CONEXION, ConexionCompartida.descifrar("Jacaranda-47-azul", "u-1", x));
        assertNull(ConexionCompartida.descifrar("Jacaranda-47-azuL", "u-1", x));
        assertNull(ConexionCompartida.descifrar("Jacaranda-47-azul", "u-2", x), "la fila de otra cuenta");
        assertNull(ConexionCompartida.descifrar("Jacaranda-47-azul", "u-1",
            new Cifrada(x.sal(), x.nonce(), x.iteraciones(), "AAAA" + x.datos().substring(4))), "una fila alterada");
        assertNotEquals(x.datos(), ConexionCompartida.cifrar("Jacaranda-47-azul", "u-1", CONEXION).datos());
        assertTrue(x.iteraciones() >= 600_000);
    }

    @Test
    void unaContrasenaFacilNoLaProtege() {
        assertNull(ConexionCompartida.porQueNoSirve("Jacaranda-47-azul", "superusuario"));
        assertTrue(ConexionCompartida.porQueNoSirve("corta-1", "superusuario").contains("corta"));
        assertTrue(ConexionCompartida.porQueNoSirve("solamenteletras", "superusuario").contains("números"));
        assertTrue(ConexionCompartida.porQueNoSirve("9876543210", "superusuario").contains("letras"));
        assertTrue(ConexionCompartida.porQueNoSirve("admin123456", "superusuario").contains("adivinar"));
        assertTrue(ConexionCompartida.porQueNoSirve("Superusuario2026", "superusuario").contains("adivinar"));
        assertNotNull(ConexionCompartida.porQueNoSirve(null, null));
    }
}
