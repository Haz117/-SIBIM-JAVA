package com.sibim.session;

import com.sibim.model.Usuario;
import com.sibim.model.enums.Rol;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A shared área account asks who uses it once per PC, and the person can
 *  change during the session without the names piling up in the records. */
class OperadorRecordadoTest {

    private static final String NODO = "sibim/test/operador-" + java.util.UUID.randomUUID();

    @org.junit.jupiter.api.BeforeEach
    void aparte() { System.setProperty(OperadorRecordado.PREFS_NODE_PROPERTY, NODO); }

    @AfterEach
    void salir() throws Exception {
        SessionManager.logout();
        System.clearProperty(OperadorRecordado.PREFS_NODE_PROPERTY);
        java.util.prefs.Preferences.userRoot().node(NODO).removeNode();
    }

    private static Usuario cuenta() {
        Usuario u = new Usuario();
        u.setId("cuenta-catastro-" + System.nanoTime());
        u.setNombre("Dirección de Catastro");
        u.setRol(Rol.DIRECCION);
        u.setArea("Dirección de Catastro");
        return u;
    }

    @Test
    void cambiarDeOperador_reemplaza_noAcumulaNombres() {
        Usuario u = cuenta();
        SessionManager.setCurrentUser(u);
        assertNull(SessionManager.getOperador());

        SessionManager.setOperador("Juan Pérez");
        assertEquals("Juan Pérez · Dirección de Catastro", u.getNombre());
        assertEquals("Juan Pérez", SessionManager.getOperador());

        SessionManager.setOperador("Ana López");
        assertEquals("Ana López · Dirección de Catastro", u.getNombre(), "no \"Ana · Juan · Catastro\"");
        assertEquals("Ana López", SessionManager.getOperador());
        assertEquals("Dirección de Catastro", SessionManager.getNombreCuenta());
    }

    @Test
    void elNombreSeRecuerdaPorCuenta() {
        Usuario u = cuenta();
        assertNull(OperadorRecordado.de(u.getId()), "la primera vez en esta PC se pregunta");
        OperadorRecordado.recordar(u.getId(), "  Juan Pérez ");
        assertEquals("Juan Pérez", OperadorRecordado.de(u.getId()));
        assertNull(OperadorRecordado.de(cuenta().getId()), "otra cuenta no lo hereda");
        OperadorRecordado.recordar(u.getId(), "J");
        assertEquals("Juan Pérez", OperadorRecordado.de(u.getId()), "un nombre de menos de 3 letras no se guarda");
    }

    /** 15-dic-2026: at Tesorería one person went through four shared accounts and wrote
     *  «RAUL PRUEBA» in some and «RAÚL PRUEBA» in others. */
    @Test
    void otraCuentaEnLaMismaPcOfreceElUltimoNombre() {
        Usuario administracion = cuenta(), nomina = cuenta();
        OperadorRecordado.recordar(administracion.getId(), "RAÚL PRUEBA");
        assertEquals("RAÚL PRUEBA", OperadorRecordado.paraOfrecer(nomina.getId()),
            "la cuenta nueva ofrece a quien está sentado en la PC");
        assertNull(OperadorRecordado.de(nomina.getId()), "pero no lo da por dicho: se confirma");
        assertEquals("RAÚL PRUEBA", OperadorRecordado.recientes().get(0));

        OperadorRecordado.recordar(nomina.getId(), "Ana López");
        assertEquals("Ana López", OperadorRecordado.paraOfrecer(cuenta().getId()));
        assertEquals("RAÚL PRUEBA", OperadorRecordado.paraOfrecer(administracion.getId()),
            "la cuenta que ya tiene nombre ofrece el suyo");
    }

    @Test
    void unaPersonaEscritaDeOtraFormaQuedaUnaVez() {
        var lista = OperadorRecordado.conPrimero(java.util.List.of("RAUL PRUEBA", "Ana López"), "RAÚL PRUEBA");
        assertEquals(java.util.List.of("RAÚL PRUEBA", "Ana López"), lista, "la corrección se queda y no se repite");
        var muchas = new java.util.ArrayList<String>();
        for (int i = 0; i < 20; i++) muchas.add("Persona " + i);
        assertEquals(OperadorRecordado.MAXIMO, OperadorRecordado.conPrimero(muchas, "Nueva").size());
    }
}
